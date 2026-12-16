/*
 * Android Performance Hint API (ADPF / APerformanceHintManager):
 * runtime-loaded from libandroid.so (API 33+, setThreads API 34+) so
 * older Android NDK/platform levels build cleanly and Android 12 loads
 * without missing symbol errors.
 */
#pragma once

#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

/* Register a long-lived frame thread TID for the ADPF hint session
 * (deduplicated, up to 16 threads). If the session already exists and
 * APerformanceHint_setThreads is available (API 34+), updates it immediately. */
void dod3_adpf_register_thread(int32_t tid);

/* Lazily initialize ADPF and report the active frame's target and actual
 * durations (in nanoseconds). Thread-safe; respects DOD3_ADPF and the
 * platform's preferred update rate. */
void dod3_adpf_frame(int64_t target_ns, int64_t actual_ns);

/* Reset the frame-reporting baseline across pauses / warmup. */
void dod3_adpf_reset_clock(void);

/* Close the ADPF hint session idempotently. */
void dod3_adpf_shutdown(void);

/* Pin the calling thread to non-LITTLE (Big/Prime) CPU cores based on cpuinfo_max_freq. */
void dod3_android_pin_big_cores(const char* role);

#ifdef __cplusplus
}
#endif
