/*
 * Android Performance Hint API (ADPF / APerformanceHintManager):
 * runtime-loaded from libandroid.so (API 33+, setThreads API 34+) so
 * older NDK platform levels build cleanly and Android 12 loads without
 * missing symbol errors.
 */
#ifdef __ANDROID__

#include "kernel/android_adpf.h"

#include <android/log.h>
#include <dlfcn.h>
#include <sched.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <strings.h>
#include <sys/syscall.h>
#include <time.h>
#include <unistd.h>

#include <mutex>

struct APerformanceHintManager;
struct APerformanceHintSession;

namespace {

constexpr int kMaxTids = 16;
constexpr int64_t kMinTargetNs = 4000000LL;
constexpr int64_t kMaxTargetNs = 100000000LL;
constexpr int64_t kMinActualNs = 100000LL;
constexpr int64_t kMaxActualNs = 250000000LL;
constexpr int64_t kDefaultUpdateRateNs = 16666667LL;

struct AdpfApi {
    APerformanceHintManager* (*getManager)(void) = nullptr;
    APerformanceHintSession* (*createSession)(APerformanceHintManager* manager, const int32_t* threadIds,
                                              size_t size, int64_t initialTargetWorkDurationNanos) = nullptr;
    int64_t (*getPreferredUpdateRateNanos)(APerformanceHintManager* manager) = nullptr;
    int (*updateTargetWorkDuration)(APerformanceHintSession* session, int64_t targetDurationNanos) = nullptr;
    int (*reportActualWorkDuration)(APerformanceHintSession* session, int64_t actualDurationNanos) = nullptr;
    void (*closeSession)(APerformanceHintSession* session) = nullptr;
    int (*setThreads)(APerformanceHintSession* session, const pid_t* threadIds, size_t size) = nullptr;
};

std::mutex s_mu;
void* s_lib = nullptr;
AdpfApi s_api;
APerformanceHintManager* s_manager = nullptr;
APerformanceHintSession* s_session = nullptr;
int32_t s_tids[kMaxTids];
int s_tid_count = 0;
bool s_init_attempted = false;
bool s_unavailable_logged = false;
int64_t s_pref_rate_ns = kDefaultUpdateRateNs;
int64_t s_cur_target_ns = 0;
int64_t s_last_report_mono_ns = 0;

int64_t monotonic_ns(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (int64_t)ts.tv_sec * 1000000000LL + (int64_t)ts.tv_nsec;
}

bool adpf_enabled_env(void) {
    const char* v = getenv("DOD3_ADPF");
    if (!v || !*v) return true;
    if (strcmp(v, "0") == 0 || strcasecmp(v, "false") == 0 ||
        strcasecmp(v, "off") == 0 || strcasecmp(v, "no") == 0) {
        return false;
    }
    return true;
}

int64_t clamp_target(int64_t ns) {
    if (ns < kMinTargetNs) return kMinTargetNs;
    if (ns > kMaxTargetNs) return kMaxTargetNs;
    return ns;
}

int64_t clamp_actual(int64_t ns) {
    if (ns < kMinActualNs) return kMinActualNs;
    if (ns > kMaxActualNs) return kMaxActualNs;
    return ns;
}

bool ensure_session_locked(int64_t initial_target_ns) {
    if (s_session) return true;
    if (s_init_attempted) return false;
    s_init_attempted = true;

    s_lib = dlopen("libandroid.so", RTLD_NOW | RTLD_LOCAL);
    if (!s_lib) {
        if (!s_unavailable_logged) {
            s_unavailable_logged = true;
            __android_log_print(ANDROID_LOG_INFO, "DOD3_ADPF", "ADPF unavailable: dlopen(libandroid.so) failed");
        }
        return false;
    }

    s_api.getManager = reinterpret_cast<decltype(s_api.getManager)>(
            dlsym(s_lib, "APerformanceHint_getManager"));
    s_api.createSession = reinterpret_cast<decltype(s_api.createSession)>(
            dlsym(s_lib, "APerformanceHint_createSession"));
    s_api.getPreferredUpdateRateNanos = reinterpret_cast<decltype(s_api.getPreferredUpdateRateNanos)>(
            dlsym(s_lib, "APerformanceHint_getPreferredUpdateRateNanos"));
    s_api.updateTargetWorkDuration = reinterpret_cast<decltype(s_api.updateTargetWorkDuration)>(
            dlsym(s_lib, "APerformanceHint_updateTargetWorkDuration"));
    s_api.reportActualWorkDuration = reinterpret_cast<decltype(s_api.reportActualWorkDuration)>(
            dlsym(s_lib, "APerformanceHint_reportActualWorkDuration"));
    s_api.closeSession = reinterpret_cast<decltype(s_api.closeSession)>(
            dlsym(s_lib, "APerformanceHint_closeSession"));
    s_api.setThreads = reinterpret_cast<decltype(s_api.setThreads)>(
            dlsym(s_lib, "APerformanceHint_setThreads"));

    if (!s_api.getManager || !s_api.createSession ||
        !s_api.updateTargetWorkDuration || !s_api.reportActualWorkDuration ||
        !s_api.closeSession) {
        if (!s_unavailable_logged) {
            s_unavailable_logged = true;
            __android_log_print(ANDROID_LOG_INFO, "DOD3_ADPF",
                                "ADPF unavailable on this Android API level (<33)");
        }
        return false;
    }

    s_manager = s_api.getManager();
    if (!s_manager) {
        if (!s_unavailable_logged) {
            s_unavailable_logged = true;
            __android_log_print(ANDROID_LOG_INFO, "DOD3_ADPF",
                                "ADPF unavailable: APerformanceHint_getManager returned null");
        }
        return false;
    }

    if (s_tid_count == 0) {
        s_tids[0] = (int32_t)syscall(SYS_gettid);
        s_tid_count = 1;
    }

    if (s_api.getPreferredUpdateRateNanos) {
        int64_t r = s_api.getPreferredUpdateRateNanos(s_manager);
        if (r > 0) s_pref_rate_ns = r;
    }

    s_cur_target_ns = clamp_target(initial_target_ns);
    s_session = s_api.createSession(s_manager, s_tids, (size_t)s_tid_count, s_cur_target_ns);
    if (!s_session) {
        if (!s_unavailable_logged) {
            s_unavailable_logged = true;
            __android_log_print(ANDROID_LOG_WARN, "DOD3_ADPF",
                                "ADPF session creation failed (tids=%d target=%lld ns)",
                                s_tid_count, (long long)s_cur_target_ns);
        }
        return false;
    }

    __android_log_print(ANDROID_LOG_INFO, "DOD3_ADPF",
                        "ADPF session active: tids=%d target=%lld ns prefRate=%lld ns setThreads=%d",
                        s_tid_count, (long long)s_cur_target_ns, (long long)s_pref_rate_ns,
                        s_api.setThreads ? 1 : 0);
    return true;
}

} // namespace

extern "C" {

void dod3_adpf_register_thread(int32_t tid) {
    if (tid <= 0 || !adpf_enabled_env()) return;
    std::lock_guard<std::mutex> lk(s_mu);
    for (int i = 0; i < s_tid_count; i++) {
        if (s_tids[i] == tid) return;
    }
    if (s_tid_count >= kMaxTids) return;
    s_tids[s_tid_count++] = tid;

    if (s_session && s_api.setThreads) {
        pid_t pids[kMaxTids];
        for (int i = 0; i < s_tid_count; i++) {
            pids[i] = (pid_t)s_tids[i];
        }
        s_api.setThreads(s_session, pids, (size_t)s_tid_count);
    }
}

void dod3_adpf_frame(int64_t target_ns, int64_t actual_ns) {
    if (!adpf_enabled_env()) return;
    std::lock_guard<std::mutex> lk(s_mu);
    if (!ensure_session_locked(target_ns)) return;

    const int64_t clamped_target = clamp_target(target_ns);
    const int64_t diff = clamped_target > s_cur_target_ns
                         ? (clamped_target - s_cur_target_ns)
                         : (s_cur_target_ns - clamped_target);
    if (s_cur_target_ns <= 0 || diff * 50 > s_cur_target_ns) {
        if (s_api.updateTargetWorkDuration(s_session, clamped_target) == 0) {
            s_cur_target_ns = clamped_target;
        }
    }

    const int64_t now_ns = monotonic_ns();
    if (s_last_report_mono_ns != 0 && (now_ns - s_last_report_mono_ns) < s_pref_rate_ns) {
        return;
    }
    s_last_report_mono_ns = now_ns;
    s_api.reportActualWorkDuration(s_session, clamp_actual(actual_ns));
}

void dod3_adpf_reset_clock(void) {
    std::lock_guard<std::mutex> lk(s_mu);
    s_last_report_mono_ns = 0;
}

void dod3_adpf_shutdown(void) {
    std::lock_guard<std::mutex> lk(s_mu);
    if (s_session && s_api.closeSession) {
        s_api.closeSession(s_session);
    }
    s_session = nullptr;
    s_manager = nullptr;
    s_init_attempted = false;
    s_cur_target_ns = 0;
    s_last_report_mono_ns = 0;
}

void dod3_android_pin_big_cores(const char* role) {
    const char* env = getenv("DOD3_CPU_AFFINITY");
    if (env && env[0] == '0') return;

    static std::mutex s_aff_mu;
    static bool s_probed = false;
    static bool s_has_big = false;
    static cpu_set_t s_big_mask;
    static unsigned s_mask_bits = 0;
    static int s_big_count = 0;

    {
        std::lock_guard<std::mutex> lk(s_aff_mu);
        if (!s_probed) {
            s_probed = true;
            long ncpu = sysconf(_SC_NPROCESSORS_CONF);
            if (ncpu > 32) ncpu = 32;
            long khz[32] = {0};
            long min_khz = 0, max_khz = 0;
            int valid = 0;
            for (int c = 0; c < (int)ncpu; c++) {
                char path[96];
                snprintf(path, sizeof(path),
                         "/sys/devices/system/cpu/cpu%d/cpufreq/cpuinfo_max_freq", c);
                FILE* f = fopen(path, "rb");
                if (!f) continue;
                long v = 0;
                if (fscanf(f, "%ld", &v) == 1 && v > 0) {
                    khz[c] = v;
                    if (!valid || v < min_khz) min_khz = v;
                    if (!valid || v > max_khz) max_khz = v;
                    valid++;
                }
                fclose(f);
            }
            if (valid >= 2 && max_khz > min_khz) {
                CPU_ZERO(&s_big_mask);
                for (int c = 0; c < (int)ncpu; c++) {
                    if (khz[c] > min_khz) {
                        CPU_SET(c, &s_big_mask);
                        s_mask_bits |= (1u << c);
                        s_big_count++;
                    }
                }
                if (s_big_count >= 2) s_has_big = true;
            }
        }
    }

    if (!s_has_big) return;
    if (sched_setaffinity(0, sizeof(s_big_mask), &s_big_mask) == 0) {
        __android_log_print(ANDROID_LOG_INFO, "DOD3_ADPF",
                            "Pinned %s (tid=%d) to big/prime cores mask=0x%x (n=%d)",
                            role ? role : "thread",
                            (int)syscall(SYS_gettid),
                            s_mask_bits,
                            s_big_count);
    }
}

} // extern "C"

#endif // __ANDROID__
