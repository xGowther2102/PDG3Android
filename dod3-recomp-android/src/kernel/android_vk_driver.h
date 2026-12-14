#pragma once

#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

int dod3_vk_has_custom_driver(void);
const char* dod3_vk_custom_driver_name(void);
const char* dod3_vk_custom_driver_id(void);
void dod3_vk_write_probe_lock(void);
void dod3_vk_clear_probe_lock(void);
void* dod3_vk_open_custom_libvulkan(void);
void dod3_vk_force_system_pipeline_cache(void);
void dod3_vk_apply_turbo_if_wanted(void);
void dod3_vk_boost_turbo_reapply(void);
void dod3_vk_tick_turbo(uint64_t now_us);
void dod3_vk_suspend_turbo(void);
void dod3_vk_release_turbo(void);
void dod3_vk_set_device_id(uint32_t device_id);
void dod3_vk_set_active_info(const char* dev_name, uint32_t vendor_id, uint32_t driver_ver,
                             int is_custom, const char* fallback_reason);

#ifdef __cplusplus
}
#endif
