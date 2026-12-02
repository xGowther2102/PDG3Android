/*
 * Cheats (the launcher's Cheats tab), after the PS3 code list for the
 * Japanese release (NetCheat/Artemis, BLJM61043 1.01; games24.blog.fc2.com),
 * found again in the 1.01 EBOOT by their byte patterns. Those codes rewrite
 * instructions; lifted code is not patched in memory, so here each is the
 * function the code patches, wrapped -- all three are reached only through a
 * vtable, so the function registry replaces them without a re-lift:
 *
 *   DOD3_CHEAT_HEALTH=1   the player's health stays full.
 *   DOD3_CHEAT_INTONER=1  the player's Intoner (blood) gauge stays full.
 *       A pawn's gauges are set through func_0095B0CC (r4 the gauge, 0-6;
 *       r5 the value, which it clamps to the gauge's range and stores at
 *       +0x7EC..+0x80C): gauge 0 is health (soldiers 210, Zero 300 in the
 *       prologue), gauge 5 the blood that fills the Intoner gauge as she
 *       fights. For the player's pawn it is asked for the largest value, so
 *       the game's own clamp makes it the maximum. The codes ("SP gauge does
 *       not decrease", "Intoner gauge max when changed") changed the store
 *       for every pawn, the enemies too; here only the pawn the player's
 *       controller holds (APawn::Controller, whose Pawn is this one): Zero,
 *       or the dragon in the sky.
 *   DOD3_CHEAT_ITEMS=1    items are not used up: RemoveItem(id, count)
 *       (func_00A6C560) takes a count of 0 -- the code nopped the subtraction.
 *   DOD3_CHEAT_TIME=1     a mission's time limit stands still: its tick
 *       (func_009F3ED8), which takes the frame's time from the limit at +0xD4
 *       and uses it for nothing else, gets 0 -- the code nopped that fsubs.
 *
 * The list's other codes -- jump higher, the camera's pitch limit -- patch
 * functions with direct callers: those would need a re-lift (--insn-patches).
 * DOD3_CHEAT_LOG=1 says what each wrapped call was asked for.
 */
#include "cpu/ppu.h"
#include "cpu/eboot.h"   /* the EBOOT version's addresses */
#include "ppu_vm_page.h"
#include <atomic>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#ifdef DOD3_FN_GAUGE_SET
namespace {

enum { kHealth = 0, kStamina = 1, kBlood = 5, kGauges = 7 };
/* Where each gauge is kept (the setter's switch). */
const uint32_t kGaugeField[kGauges] = { 0x7EC, 0x7F4, 0x7FC, 0x800, 0x804, 0x808, 0x80C };

std::atomic<unsigned> s_full{ 0 };      /* bit n: the player's gauge n is kept full */
std::atomic<bool>     s_cheat_ohk{ false };
std::atomic<bool>     s_cheat_allies{ false };
std::atomic<bool>     s_cheat_items{ false };
std::atomic<bool>     s_cheat_time{ false };
std::atomic<bool>     s_cheat_air_step{ false };
std::atomic<int>      s_cheat_exp_mult{ 1 };
std::atomic<bool>     s_cheat_materials{ false };
std::atomic<bool>     s_cheat_gold{ false };

bool cheat_log()
{
    static int on = -1;
    if (on < 0) on = getenv("DOD3_CHEAT_LOG") ? 1 : 0;
    return on != 0;
}

bool cheat_on(const char* name)
{
    const char* e = getenv(name);
    return e && atoi(e) == 1;
}

bool readable(uint32_t a, uint32_t n)
{
    if (!a || a + n < a) return false;
    for (uint32_t p = a >> 16; p <= (a + n - 1) >> 16; p++)
        if (!(__atomic_load_n(&g_ppu_vm_page[p], __ATOMIC_RELAXED) & PPU_VM_PAGE_RD)) return false;
    return true;
}

/* Is this the pawn the player's controller holds? */
bool player_pawn(uint32_t pawn)
{
    if (!readable(pawn + DOD3_O_PAWN_CONTROLLER, 4)) return false;
    const uint32_t ctl = vm_read32(pawn + DOD3_O_PAWN_CONTROLLER);
    return readable(ctl, DOD3_O_CONTROLLER_PAWN + 4) && vm_read32(ctl) == DOD3_A_PLAYER_CONTROLLER_VTABLE &&
           vm_read32(ctl + DOD3_O_CONTROLLER_PAWN) == pawn;
}

bool npc_pawn(uint32_t pawn)
{
    if (!readable(pawn + DOD3_O_PAWN_TYPE, 2)) return false;
    const uint8_t t = vm_read8(pawn + DOD3_O_PAWN_TYPE);
    return t == 7 || t == 8 || t == 9;
}

void apply_max_gold_from_gameinfo(uint32_t gi)
{
    if (!s_cheat_gold.load(std::memory_order_relaxed) || !gi || !readable(gi + DOD3_O_GAMEINFO_GOLD, 4)) return;
    if ((int32_t)vm_read32(gi + DOD3_O_GAMEINFO_GOLD) < 9999999)
        vm_write32(gi + DOD3_O_GAMEINFO_GOLD, 9999999u);
}

void hook_gauge_set(ppu_context* ctx)
{
    const uint32_t pawn = (uint32_t)ctx->gpr[3];
    const unsigned type = (unsigned)(ctx->gpr[4] & 0xFF);
    const int32_t asked = (int32_t)ctx->gpr[5];
    const unsigned full_mask = s_full.load(std::memory_order_relaxed);
    const bool ohk = s_cheat_ohk.load(std::memory_order_relaxed);
    const bool allies = s_cheat_allies.load(std::memory_order_relaxed);
    const bool log = cheat_log();
    const bool is_pl = pawn && player_pawn(pawn);
    const bool full = type < kGauges && ((full_mask >> type) & 1u) && is_pl;
    const bool has_before = type < kGauges && readable(pawn + kGaugeField[type], 4);
    const int32_t before = (has_before && (log || (type == kHealth && ohk)))
                               ? (int32_t)vm_read32(pawn + kGaugeField[type])
                               : 0;
    const char* act = "";
    if (full) {
        ctx->gpr[5] = 0x7FFFFFFF;
        act = " (kept full)";
    } else if (type == kHealth && !is_pl && npc_pawn(pawn)) {
        const uint8_t faction = vm_read8(pawn + DOD3_O_PAWN_FACTION);
        if (allies && faction == 1) {
            ctx->gpr[5] = 0x7FFFFFFF;
            act = " (ally kept full)";
        } else if (ohk && faction == 2 && has_before && before > 0 && asked < before) {
            /* Clamp target to 0 so GetBaseStatusMin (+0x2A74) protects scripted boss gates. */
            ctx->gpr[5] = 0;
            act = " (ohk)";
        }
    }
    DOD3_FN_GAUGE_SET(ctx);
    dod3_drain(ctx);
    if (is_pl && readable(pawn + DOD3_O_PAWN_GAMEINFO, 4))
        apply_max_gold_from_gameinfo(vm_read32(pawn + DOD3_O_PAWN_GAMEINFO));
    if (log && has_before) {
        const int32_t after = (int32_t)vm_read32(pawn + kGaugeField[type]);
        if (after != before || *act)
            fprintf(stderr, "[cheat] %s %08X gauge %u: %d, asked %d -> %d%s\n",
                    is_pl ? "player" : "pawn", pawn, type, before, asked, after, act);
    }
}

void hook_item_remove(ppu_context* ctx)
{
    const uint32_t mgr = (uint32_t)ctx->gpr[3];
    if (mgr && readable(mgr + DOD3_O_ITEMMGR_GAMEINFO, 4))
        apply_max_gold_from_gameinfo(vm_read32(mgr + DOD3_O_ITEMMGR_GAMEINFO));
    if (s_cheat_items.load(std::memory_order_relaxed)) {
        if (cheat_log())
            fprintf(stderr, "[cheat] RemoveItem(%08X, %d)%s\n", (uint32_t)ctx->gpr[4], (int32_t)ctx->gpr[5],
                    (int32_t)ctx->gpr[5] > 0 ? ": none taken" : "");
        if ((int32_t)ctx->gpr[5] > 0) ctx->gpr[5] = 0;
    }
    DOD3_FN_ITEM_REMOVE(ctx);
    dod3_drain(ctx);
}

void hook_time_limit_tick(ppu_context* ctx)
{
    if (s_cheat_time.load(std::memory_order_relaxed)) {
        if (cheat_log()) {
            static unsigned n;
            const uint32_t w = vm_read32((uint32_t)ctx->gpr[3] + 0xD4u);
            float left;
            memcpy(&left, &w, 4);
            if (++n % 300 == 1)
                fprintf(stderr, "[cheat] time limit %08X: %.1f s left, held\n", (uint32_t)ctx->gpr[3], left);
        }
        ctx->fpr[1] = 0.0;
    }
    DOD3_FN_TIME_LIMIT_TICK(ctx);
    dod3_drain(ctx);
}

void hook_is_enable_air_step(ppu_context* ctx)
{
    const uint32_t pawn = (uint32_t)ctx->gpr[3];
    if (s_cheat_air_step.load(std::memory_order_relaxed) && pawn && player_pawn(pawn) &&
        readable(pawn + DOD3_O_PAWN_AIR_STEPS, 4)) {
        vm_write32(pawn + DOD3_O_PAWN_AIR_STEPS, 0);
    }
    DOD3_FN_IS_ENABLE_AIR_STEP(ctx);
    dod3_drain(ctx);
}

uint32_t scale_exp(int32_t raw, const char* tag)
{
    const int mult = s_cheat_exp_mult.load(std::memory_order_relaxed);
    if (mult <= 1 || raw <= 0) return (uint32_t)raw;
    const int64_t scaled = (int64_t)raw * (int64_t)mult;
    const int32_t clamped = scaled > 0x7FFFFFFF ? 0x7FFFFFFF : (int32_t)scaled;
    if (cheat_log()) fprintf(stderr, "[cheat] %s %d x%d -> %d\n", tag, raw, mult, clamped);
    return (uint32_t)clamped;
}

void hook_add_pawn_exp(ppu_context* ctx)
{
    ctx->gpr[5] = scale_exp((int32_t)ctx->gpr[5], "AddPawnExp");
    DOD3_FN_ADD_PAWN_EXP(ctx);
    dod3_drain(ctx);
}

void hook_pawn_add_exp(ppu_context* ctx)
{
    ctx->gpr[4] = scale_exp((int32_t)ctx->gpr[4], "PawnAddExp");
    DOD3_FN_PAWN_ADD_EXP(ctx);
    dod3_drain(ctx);
}

void hook_add_evo_item(ppu_context* ctx)
{
    const uint32_t mgr = (uint32_t)ctx->gpr[3];
    if (mgr && readable(mgr + DOD3_O_ITEMMGR_GAMEINFO, 4))
        apply_max_gold_from_gameinfo(vm_read32(mgr + DOD3_O_ITEMMGR_GAMEINFO));
    if (s_cheat_materials.load(std::memory_order_relaxed) && (int32_t)ctx->gpr[5] < 0) {
        if (cheat_log())
            fprintf(stderr, "[cheat] AddEvoItem(%u, %d): kept (0 taken)\n",
                    (unsigned)ctx->gpr[4], (int32_t)ctx->gpr[5]);
        ctx->gpr[5] = 0;
    }
    DOD3_FN_ADD_EVO_ITEM(ctx);
    dod3_drain(ctx);
}

}  // namespace
#endif

extern "C" void ppu_register_function(uint64_t addr, void (*fn)(ppu_context*));

void dod3_cheats_install()
{
#ifdef DOD3_FN_GAUGE_SET
    unsigned full = 0;
    if (cheat_on("DOD3_CHEAT_HEALTH")) full |= 1u << kHealth;
    if (cheat_on("DOD3_CHEAT_STAMINA")) full |= 1u << kStamina;
    if (cheat_on("DOD3_CHEAT_INTONER")) full |= 1u << kBlood;
    s_full.store(full, std::memory_order_relaxed);
    const bool ohk = cheat_on("DOD3_CHEAT_OHK");
    const bool allies = cheat_on("DOD3_CHEAT_ALLIES");
    const bool items = cheat_on("DOD3_CHEAT_ITEMS");
    const bool time = cheat_on("DOD3_CHEAT_TIME");
    const bool air = cheat_on("DOD3_CHEAT_AIR_STEP");
    const bool mats = cheat_on("DOD3_CHEAT_MATERIALS");
    const bool gold = cheat_on("DOD3_CHEAT_GOLD");
    int exp_mult = 1;
    if (const char* e = getenv("DOD3_CHEAT_EXP")) {
        const int v = atoi(e);
        if (v >= 2 && v <= 10) exp_mult = v;
    }
    s_cheat_ohk.store(ohk, std::memory_order_relaxed);
    s_cheat_allies.store(allies, std::memory_order_relaxed);
    s_cheat_items.store(items, std::memory_order_relaxed);
    s_cheat_time.store(time, std::memory_order_relaxed);
    s_cheat_air_step.store(air, std::memory_order_relaxed);
    s_cheat_exp_mult.store(exp_mult, std::memory_order_relaxed);
    s_cheat_materials.store(mats, std::memory_order_relaxed);
    s_cheat_gold.store(gold, std::memory_order_relaxed);

    ppu_register_function(DOD3_A_GAUGE_SET, hook_gauge_set);
    ppu_register_function(DOD3_A_ITEM_REMOVE, hook_item_remove);
    ppu_register_function(DOD3_A_TIME_LIMIT_TICK, hook_time_limit_tick);
    ppu_register_function(DOD3_A_IS_ENABLE_AIR_STEP, hook_is_enable_air_step);
    ppu_register_function(DOD3_A_ADD_PAWN_EXP, hook_add_pawn_exp);
    ppu_register_function(DOD3_A_PAWN_ADD_EXP, hook_pawn_add_exp);
    ppu_register_function(DOD3_A_ADD_EVO_ITEM, hook_add_evo_item);

    if (full || ohk || allies || items || time || air || exp_mult > 1 || mats || gold) {
        fprintf(stderr, "[cheat] on:%s%s%s%s%s%s%s%s%s",
                (full >> kHealth & 1) ? " health" : "",
                (full >> kStamina & 1) ? " stamina" : "",
                (full >> kBlood & 1) ? " intoner" : "",
                ohk ? " ohk" : "",
                allies ? " allies" : "",
                items ? " items" : "",
                time ? " time" : "",
                air ? " air-step" : "",
                mats ? " materials" : "");
        if (gold) fprintf(stderr, " gold");
        if (exp_mult > 1) fprintf(stderr, " exp-x%d", exp_mult);
        fprintf(stderr, "\n");
    }
#endif
}

void dod3_cheat_set_live(const char* key, const char* val)
{
#ifdef DOD3_FN_GAUGE_SET
    if (!key) return;
    const bool on = val && atoi(val) == 1;
    auto set_bit = [&](unsigned bit, bool en) {
        unsigned cur = s_full.load(std::memory_order_relaxed);
        while (!s_full.compare_exchange_weak(cur, en ? (cur | (1u << bit)) : (cur & ~(1u << bit)),
                                             std::memory_order_relaxed)) {}
    };
    if (!strcmp(key, "DOD3_CHEAT_HEALTH")) set_bit(kHealth, on);
    else if (!strcmp(key, "DOD3_CHEAT_STAMINA")) set_bit(kStamina, on);
    else if (!strcmp(key, "DOD3_CHEAT_INTONER")) set_bit(kBlood, on);
    else if (!strcmp(key, "DOD3_CHEAT_OHK")) s_cheat_ohk.store(on, std::memory_order_relaxed);
    else if (!strcmp(key, "DOD3_CHEAT_ALLIES")) s_cheat_allies.store(on, std::memory_order_relaxed);
    else if (!strcmp(key, "DOD3_CHEAT_ITEMS")) s_cheat_items.store(on, std::memory_order_relaxed);
    else if (!strcmp(key, "DOD3_CHEAT_TIME")) s_cheat_time.store(on, std::memory_order_relaxed);
    else if (!strcmp(key, "DOD3_CHEAT_AIR_STEP")) s_cheat_air_step.store(on, std::memory_order_relaxed);
    else if (!strcmp(key, "DOD3_CHEAT_MATERIALS")) s_cheat_materials.store(on, std::memory_order_relaxed);
    else if (!strcmp(key, "DOD3_CHEAT_GOLD")) s_cheat_gold.store(on, std::memory_order_relaxed);
    else if (!strcmp(key, "DOD3_CHEAT_EXP")) {
        int mult = (val && *val) ? atoi(val) : 1;
        if (mult < 2 || mult > 10) mult = 1;
        s_cheat_exp_mult.store(mult, std::memory_order_relaxed);
    }
#else
    (void)key; (void)val;
#endif
}
