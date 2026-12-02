#ifdef __ANDROID__

#include "kernel/android_vk_driver.h"

#include <adrenotools/driver.h>
#include <android/log.h>
#include <dlfcn.h>
#include <jni.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <unistd.h>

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
bool s_turbo = false;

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
    bool turbo = false;
    {
        std::lock_guard<std::mutex> lk(s_drv_mu);
        turbo = s_turbo;
    }
    if (turbo) {
        adrenotools_set_turbo(true);
        __android_log_print(ANDROID_LOG_INFO, "DOD3_VK", "Adreno Turbo KGSL power hint applied");
    }
}

void dod3_vk_set_active_info(const char* dev_name, uint32_t vendor_id, uint32_t driver_ver,
                             int is_custom, const char* fallback_reason) {
    char buf[512];
    const uint32_t maj = (driver_ver >> 22) & 0x3ffu;
    const uint32_t min = (driver_ver >> 12) & 0x3ffu;
    const uint32_t pat = driver_ver & 0xfffu;
    std::string label;
    {
        std::lock_guard<std::mutex> lk(s_drv_mu);
        label = is_custom ? s_driver_label : "System";
        snprintf(buf, sizeof(buf), "%s | %s (0x%04X, drv %u.%u.%u / 0x%08X)%s%s",
                 label.c_str(),
                 dev_name ? dev_name : "Vulkan GPU",
                 vendor_id, maj, min, pat, driver_ver,
                 (fallback_reason && *fallback_reason) ? " [fallback: " : "",
                 (fallback_reason && *fallback_reason) ? fallback_reason : "");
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
        jstring probeLockPath, jboolean turbo, jboolean turnipSysmem) {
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

    if (has_custom && turnipSysmem == JNI_TRUE) {
        setenv("TU_DEBUG", "sysmem", 1);
    } else {
        unsetenv("TU_DEBUG");
    }

    __android_log_print(ANDROID_LOG_INFO, "DOD3_VK",
                        "Configured Vulkan driver: id=%s custom=%d turbo=%d sysmem=%d",
                        id.c_str(), has_custom ? 1 : 0,
                        turbo == JNI_TRUE ? 1 : 0,
                        (has_custom && turnipSysmem == JNI_TRUE) ? 1 : 0);
}

JNIEXPORT jstring JNICALL Java_com_pdg3android_xgowther2102_Dod3Activity_nativeGetVulkanDriverInfo(
        JNIEnv* env, jclass cls) {
    (void)cls;
    std::lock_guard<std::mutex> lk(s_drv_mu);
    return env->NewStringUTF(s_active_info.c_str());
}

} // extern "C"

#endif // __ANDROID__
