#ifdef __ANDROID__

#include "kernel/android_vk_driver.h"

#include <adrenotools/driver.h>
#include <android/log.h>
#include <dlfcn.h>
#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include <unistd.h>

#include <atomic>
#include <mutex>
#include <string>

namespace {

std::mutex s_drv_mu;
std::string s_hook_dir;
std::string s_tmp_dir;
std::string s_driver_dir;
std::string s_driver_lib;
std::string s_driver_id = "system";
std::string s_driver_label = "System";
std::string s_probe_lock;
std::string s_active_info = "System";
uint32_t s_device_id = 0;
bool s_turbo = false;
std::atomic<bool> s_turbo_active{ false };
std::atomic<bool> s_turbo_suspended{ false };
std::atomic<uint64_t> s_turbo_next_reapply_us{ 0 };
uint64_t s_turbo_burst_base_us = 0;
int s_turbo_burst_step = 0;

constexpr uint64_t kTurboBurstOffsetsUs[] = { 450000ULL, 1000000ULL, 1600000ULL };
constexpr int kTurboBurstSteps = (int)(sizeof(kTurboBurstOffsetsUs) / sizeof(kTurboBurstOffsetsUs[0]));
constexpr uint64_t kTurboKeepaliveIntervalUs = 2000000ULL;

uint64_t monotonic_us() {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (uint64_t)ts.tv_sec * 1000000ULL + (uint64_t)ts.tv_nsec / 1000ULL;
}

void arm_turbo_schedule_locked(uint64_t now_us) {
    s_turbo_burst_base_us = now_us;
    s_turbo_burst_step = 0;
    s_turbo_next_reapply_us.store(now_us + kTurboBurstOffsetsUs[0], std::memory_order_release);
}

void ensure_trailing_slash(std::string& s) {
    if (!s.empty() && s.back() != '/') s.push_back('/');
}

std::string jstr_to_std(JNIEnv* env, jstring js) {
    if (!js) return {};
    const char* p = env->GetStringUTFChars(js, nullptr);
    if (!p) return {};
    std::string out(p);
    env->ReleaseStringUTFChars(js, p);
    return out;
}

std::string sanitize_id(const std::string& raw) {
    std::string out;
    out.reserve(raw.size());
    for (unsigned char c : raw) {
        if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') ||
            (c >= '0' && c <= '9') || c == '_' || c == '-') {
            out.push_back(static_cast<char>(c));
        } else {
            out.push_back('_');
        }
    }
    if (out.empty()) out = "custom";
    return out;
}

} // namespace

extern "C" {

int dod3_vk_has_custom_driver(void) {
    std::lock_guard<std::mutex> lk(s_drv_mu);
    return (!s_driver_dir.empty() && !s_driver_lib.empty()) ? 1 : 0;
}

const char* dod3_vk_custom_driver_name(void) {
    std::lock_guard<std::mutex> lk(s_drv_mu);
    return s_driver_lib.c_str();
}

const char* dod3_vk_custom_driver_id(void) {
    std::lock_guard<std::mutex> lk(s_drv_mu);
    return s_driver_id.c_str();
}

void dod3_vk_write_probe_lock(void) {
    std::lock_guard<std::mutex> lk(s_drv_mu);
    if (s_probe_lock.empty()) return;
    FILE* f = fopen(s_probe_lock.c_str(), "wb");
    if (f) {
        fprintf(f, "%s|%s\n", s_driver_id.c_str(), s_driver_label.c_str());
        fflush(f);
        fclose(f);
    }
}

void dod3_vk_clear_probe_lock(void) {
    std::lock_guard<std::mutex> lk(s_drv_mu);
    if (!s_probe_lock.empty()) {
        unlink(s_probe_lock.c_str());
    }
}

void* dod3_vk_open_custom_libvulkan(void) {
    std::string hook_dir, tmp_dir, drv_dir, drv_lib;
    {
        std::lock_guard<std::mutex> lk(s_drv_mu);
        hook_dir = s_hook_dir;
        tmp_dir = s_tmp_dir;
        drv_dir = s_driver_dir;
        drv_lib = s_driver_lib;
    }
    if (hook_dir.empty() || drv_dir.empty() || drv_lib.empty()) {
        __android_log_print(ANDROID_LOG_WARN, "DOD3_VK",
                            "adrenotools skipped: incomplete paths (hook='%s' dir='%s' lib='%s')",
                            hook_dir.c_str(), drv_dir.c_str(), drv_lib.c_str());
        return nullptr;
    }
    void* handle = adrenotools_open_libvulkan(
            RTLD_NOW | RTLD_LOCAL,
            ADRENOTOOLS_DRIVER_CUSTOM,
            tmp_dir.empty() ? nullptr : tmp_dir.c_str(),
            hook_dir.c_str(),
            drv_dir.c_str(),
            drv_lib.c_str(),
            nullptr,
            nullptr);
    __android_log_print(ANDROID_LOG_INFO, "DOD3_VK",
                        "adrenotools_open_libvulkan(%s%s) -> %p",
                        drv_dir.c_str(), drv_lib.c_str(), handle);
    return handle;
}

void dod3_vk_force_system_pipeline_cache(void) {
    const char* base = getenv("DOD3_INSTALL_BASE");
    if (!base || !*base) base = "/sdcard/Drakengard3";
    std::string pc = std::string(base) + "/cache/vk_pipeline.bin";
    setenv("PS3RECOMP_VK_PIPELINE_CACHE", pc.c_str(), 1);
}

void dod3_vk_apply_turbo_if_wanted(void) {
    bool applied = false;
    {
        std::lock_guard<std::mutex> lk(s_drv_mu);
        if (s_turbo) {
            s_turbo_suspended.store(false, std::memory_order_release);
            adrenotools_set_turbo(true);
            s_turbo_active.store(true, std::memory_order_release);
            arm_turbo_schedule_locked(monotonic_us());
            applied = true;
        }
    }
    if (applied) {
        __android_log_print(ANDROID_LOG_INFO, "DOD3_VK", "Adreno Turbo KGSL power hint applied");
    }
}

void dod3_vk_boost_turbo_reapply(void) {
    bool applied = false;
    {
        std::lock_guard<std::mutex> lk(s_drv_mu);
        if (s_turbo && !s_turbo_suspended.load(std::memory_order_acquire)) {
            adrenotools_set_turbo(true);
            s_turbo_active.store(true, std::memory_order_release);
            arm_turbo_schedule_locked(monotonic_us());
            applied = true;
        }
    }
    if (applied) {
        __android_log_print(ANDROID_LOG_INFO, "DOD3_VK", "Adreno Turbo boost re-applied");
    }
}

void dod3_vk_tick_turbo(uint64_t now_us) {
    if (!s_turbo_active.load(std::memory_order_acquire) ||
        s_turbo_suspended.load(std::memory_order_acquire)) {
        return;
    }
    const uint64_t next_us = s_turbo_next_reapply_us.load(std::memory_order_acquire);
    if (next_us == 0 || now_us < next_us) {
        return;
    }
    const uint64_t mono_now = monotonic_us();
    std::lock_guard<std::mutex> lk(s_drv_mu);
    if (!s_turbo || !s_turbo_active.load(std::memory_order_acquire) ||
        s_turbo_suspended.load(std::memory_order_acquire)) {
        return;
    }
    adrenotools_set_turbo(true);
    if (s_turbo_burst_step < kTurboBurstSteps - 1) {
        s_turbo_burst_step++;
        const uint64_t elapsed = (mono_now >= s_turbo_burst_base_us) ? (mono_now - s_turbo_burst_base_us) : 0;
        const uint64_t target_off = kTurboBurstOffsetsUs[s_turbo_burst_step];
        const uint64_t delta = (target_off > elapsed) ? (target_off - elapsed) : kTurboKeepaliveIntervalUs;
        s_turbo_next_reapply_us.store(now_us + delta, std::memory_order_release);
    } else {
        s_turbo_next_reapply_us.store(now_us + kTurboKeepaliveIntervalUs, std::memory_order_release);
    }
}

void dod3_vk_suspend_turbo(void) {
    bool was_active = false;
    {
        std::lock_guard<std::mutex> lk(s_drv_mu);
        s_turbo_suspended.store(true, std::memory_order_release);
        s_turbo_next_reapply_us.store(0, std::memory_order_release);
        if (s_turbo_active.exchange(false, std::memory_order_acq_rel)) {
            adrenotools_set_turbo(false);
            was_active = true;
        }
    }
    if (was_active) {
        __android_log_print(ANDROID_LOG_INFO, "DOD3_VK", "Adreno Turbo suspended");
    }
}

void dod3_vk_release_turbo(void) {
    std::lock_guard<std::mutex> lk(s_drv_mu);
    s_turbo_suspended.store(true, std::memory_order_release);
    s_turbo_next_reapply_us.store(0, std::memory_order_release);
    if (s_turbo_active.exchange(false, std::memory_order_acq_rel)) {
        adrenotools_set_turbo(false);
    }
}

void dod3_vk_set_device_id(uint32_t device_id) {
    std::lock_guard<std::mutex> lk(s_drv_mu);
    s_device_id = device_id;
}

void dod3_vk_set_active_info(const char* dev_name, uint32_t vendor_id, uint32_t driver_ver,
                             int is_custom, const char* fallback_reason) {
    char buf[512];
    const uint32_t maj = (driver_ver >> 22) & 0x3ffu;
    const uint32_t min = (driver_ver >> 12) & 0x3ffu;
    const uint32_t pat = driver_ver & 0xfffu;
    std::string label;
    uint32_t dev_id = 0;
    {
        std::lock_guard<std::mutex> lk(s_drv_mu);
        label = is_custom ? s_driver_label : "System";
        dev_id = s_device_id;
        if (dev_id != 0) {
            snprintf(buf, sizeof(buf), "%s | %s (0x%04X:0x%08X, drv %u.%u.%u / 0x%08X)%s%s",
                     label.c_str(),
                     dev_name ? dev_name : "Vulkan GPU",
                     vendor_id, dev_id, maj, min, pat, driver_ver,
                     (fallback_reason && *fallback_reason) ? " [fallback: " : "",
                     (fallback_reason && *fallback_reason) ? fallback_reason : "");
        } else {
            snprintf(buf, sizeof(buf), "%s | %s (0x%04X, drv %u.%u.%u / 0x%08X)%s%s",
                     label.c_str(),
                     dev_name ? dev_name : "Vulkan GPU",
                     vendor_id, maj, min, pat, driver_ver,
                     (fallback_reason && *fallback_reason) ? " [fallback: " : "",
                     (fallback_reason && *fallback_reason) ? fallback_reason : "");
        }
        s_active_info = buf;
        if (fallback_reason && *fallback_reason) s_active_info.push_back(']');
    }
    __android_log_print(ANDROID_LOG_INFO, "DOD3_VK", "Active GPU/Driver: %s", s_active_info.c_str());

    const char* base = getenv("DOD3_INSTALL_BASE");
    if (!base || !*base) base = "/sdcard/Drakengard3";
    std::string path = std::string(base) + "/cache/last_vk_driver.txt";
    FILE* f = fopen(path.c_str(), "wb");
    if (f) {
        fprintf(f, "%s\n", s_active_info.c_str());
        fclose(f);
    }
}

JNIEXPORT void JNICALL Java_com_pdg3android_xgowther2102_Dod3Activity_nativeConfigureVulkanDriver(
        JNIEnv* env, jclass cls,
        jstring hookLibDir, jstring tmpLibDir,
        jstring driverDir, jstring driverLib,
        jstring driverId, jstring driverLabel,
        jstring probeLockPath, jboolean turbo, jboolean turnipSysmem, jboolean turnipNoUbwc) {
    (void)cls;
    std::string h = jstr_to_std(env, hookLibDir);
    std::string t = jstr_to_std(env, tmpLibDir);
    std::string d = jstr_to_std(env, driverDir);
    std::string l = jstr_to_std(env, driverLib);
    std::string id = jstr_to_std(env, driverId);
    std::string lbl = jstr_to_std(env, driverLabel);
    std::string p = jstr_to_std(env, probeLockPath);

    ensure_trailing_slash(h);
    ensure_trailing_slash(t);
    ensure_trailing_slash(d);
    if (id.empty()) id = "system";
    if (lbl.empty()) lbl = "System";

    {
        std::lock_guard<std::mutex> lk(s_drv_mu);
        s_hook_dir = std::move(h);
        s_tmp_dir = std::move(t);
        s_driver_dir = std::move(d);
        s_driver_lib = std::move(l);
        s_driver_id = id;
        s_driver_label = std::move(lbl);
        s_probe_lock = std::move(p);
        s_turbo = (turbo == JNI_TRUE);
    }

    const bool has_custom = (!s_driver_dir.empty() && !s_driver_lib.empty() && id != "system");
    if (has_custom) {
        const char* base = getenv("DOD3_INSTALL_BASE");
        if (!base || !*base) base = "/sdcard/Drakengard3";
        std::string pc = std::string(base) + "/cache/vk_pipeline_" + sanitize_id(id) + ".bin";
        setenv("PS3RECOMP_VK_PIPELINE_CACHE", pc.c_str(), 1);
    } else {
        dod3_vk_force_system_pipeline_cache();
    }

    std::string tuDebug;
    if (has_custom) {
        if (turnipSysmem == JNI_TRUE) tuDebug = "sysmem";
        if (turnipNoUbwc == JNI_TRUE) {
            if (!tuDebug.empty()) tuDebug += ",";
            tuDebug += "noubwc";
        }
    }
    if (!tuDebug.empty()) {
        setenv("TU_DEBUG", tuDebug.c_str(), 1);
    } else {
        unsetenv("TU_DEBUG");
    }

    __android_log_print(ANDROID_LOG_INFO, "DOD3_VK",
                        "Configured Vulkan driver: id=%s custom=%d turbo=%d tu_debug=%s",
                        id.c_str(), has_custom ? 1 : 0,
                        turbo == JNI_TRUE ? 1 : 0,
                        tuDebug.empty() ? "none" : tuDebug.c_str());
}

JNIEXPORT jstring JNICALL Java_com_pdg3android_xgowther2102_Dod3Activity_nativeGetVulkanDriverInfo(
        JNIEnv* env, jclass cls) {
    (void)cls;
    std::lock_guard<std::mutex> lk(s_drv_mu);
    return env->NewStringUTF(s_active_info.c_str());
}

JNIEXPORT void JNICALL Java_com_pdg3android_xgowther2102_Dod3Activity_nativeSetAdrenoTurbo(
        JNIEnv* env, jclass cls, jboolean enabled) {
    (void)env;
    (void)cls;
    const bool on = (enabled == JNI_TRUE);
    {
        std::lock_guard<std::mutex> lk(s_drv_mu);
        s_turbo = on;
    }
    if (on) {
        dod3_vk_apply_turbo_if_wanted();
    } else {
        dod3_vk_suspend_turbo();
    }
    __android_log_print(ANDROID_LOG_INFO, "DOD3_VK", "Adreno Turbo live toggle -> %d", on ? 1 : 0);
}

} // extern "C"

#endif // __ANDROID__
