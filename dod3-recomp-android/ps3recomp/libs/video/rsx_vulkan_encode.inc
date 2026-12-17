/* ps3recomp - Vulkan backend, second half: encoding, submit, present, device.
 * Included by rsx_vulkan_engine.c (one translation unit). */

/* ---- barriers ---------------------------------------------------------------------- */

static VkImageMemoryBarrier s_bar[64]; static u32 s_nbar; static int s_bar_global;
static int s_submit_uses_vtex;

/* Layout-specific image dependencies for the feedback-copy path. Global
 * dependencies and unfamiliar layouts retain the original broad barrier.
 * So does an image that arrives UNDEFINED: that is a swap chain image fresh
 * from its acquire, and its change has to stay behind the semaphore the
 * submit waits for at the transfer stage; from the top of the pipe it did
 * not (WRITE_AFTER_READ against vkAcquireNextImageKHR in the validation
 * layer's synchronisation checks). */
static int snap_layout_scope(VkImageLayout layout, VkPipelineStageFlags* stage, VkAccessFlags* access)
{
    switch (layout) {
    case VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL:
        *stage = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
        *access = VK_ACCESS_COLOR_ATTACHMENT_READ_BIT | VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT; return 1;
    case VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL:
        *stage = VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT | VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT;
        *access = VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_READ_BIT | VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT; return 1;
    case VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL:
        *stage = VK_PIPELINE_STAGE_TRANSFER_BIT; *access = VK_ACCESS_TRANSFER_READ_BIT; return 1;
    case VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL:
        *stage = VK_PIPELINE_STAGE_TRANSFER_BIT; *access = VK_ACCESS_TRANSFER_WRITE_BIT; return 1;
    case VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL:
        *stage = s_submit_uses_vtex
               ? (VK_PIPELINE_STAGE_VERTEX_SHADER_BIT | VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT)
               : VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT;
        *access = VK_ACCESS_SHADER_READ_BIT; return 1;
    default: return 0;
    }
}

static void bar_flush(void)
{
    if (!s_nbar && !s_bar_global) return;
    VkMemoryBarrier mb = { VK_STRUCTURE_TYPE_MEMORY_BARRIER };
#ifdef __ANDROID__
    mb.srcAccessMask = VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT | VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT | VK_ACCESS_TRANSFER_WRITE_BIT;
    mb.dstAccessMask = VK_ACCESS_SHADER_READ_BIT | VK_ACCESS_COLOR_ATTACHMENT_READ_BIT | VK_ACCESS_COLOR_ATTACHMENT_WRITE_BIT |
                       VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_READ_BIT | VK_ACCESS_DEPTH_STENCIL_ATTACHMENT_WRITE_BIT |
                       VK_ACCESS_TRANSFER_READ_BIT | VK_ACCESS_TRANSFER_WRITE_BIT;
    VkPipelineStageFlags src_stage = VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT |
                                     VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT |
                                     VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT |
                                     VK_PIPELINE_STAGE_TRANSFER_BIT;
    VkPipelineStageFlags dst_stage = (s_submit_uses_vtex ? VK_PIPELINE_STAGE_VERTEX_SHADER_BIT : 0) |
                                     VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT |
                                     VK_PIPELINE_STAGE_EARLY_FRAGMENT_TESTS_BIT |
                                     VK_PIPELINE_STAGE_LATE_FRAGMENT_TESTS_BIT |
                                     VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT |
                                     VK_PIPELINE_STAGE_TRANSFER_BIT;
#else
    mb.srcAccessMask = VK_ACCESS_MEMORY_WRITE_BIT;
    mb.dstAccessMask = VK_ACCESS_MEMORY_READ_BIT | VK_ACCESS_MEMORY_WRITE_BIT;
    VkPipelineStageFlags src_stage = VK_PIPELINE_STAGE_ALL_COMMANDS_BIT, dst_stage = VK_PIPELINE_STAGE_ALL_COMMANDS_BIT;
#endif
    static int images = -1;
    if (images < 0) { const char* e = getenv("RSX_SNAPSHOT_IMAGE_BARRIERS"); images = e && !strcmp(e, "1"); }
    int scoped = 0;
    if (images && !s_bar_global && s_nbar && s_ms_n <= 1 && !s_hdr_on) {
        VkPipelineStageFlags ss = 0, ds = 0; VkAccessFlags sa[64], da[64]; int known = 1;
        for (u32 i = 0; i < s_nbar; i++) {
            VkPipelineStageFlags a, b;
            if (!snap_layout_scope(s_bar[i].oldLayout, &a, &sa[i]) ||
                !snap_layout_scope(s_bar[i].newLayout, &b, &da[i])) { known = 0; break; }
            ss |= a; ds |= b;
        }
        if (known) {
            src_stage = ss; dst_stage = ds;
            for (u32 i = 0; i < s_nbar; i++) { s_bar[i].srcAccessMask = sa[i]; s_bar[i].dstAccessMask = da[i]; }
            scoped = 1;
        }
    }
#ifdef __ANDROID__
    if (!scoped && s_nbar) {
        VkPipelineStageFlags nss = 0, nds = 0;
        int narrow_ok = !s_bar_global;
        for (u32 i = 0; i < s_nbar; i++) {
            VkPipelineStageFlags a = 0, b = 0; VkAccessFlags sa = 0, da = 0;
            if (s_bar[i].oldLayout == VK_IMAGE_LAYOUT_UNDEFINED) {
                s_bar[i].srcAccessMask = 0;
                nss |= VK_PIPELINE_STAGE_TRANSFER_BIT;
            } else if (s_bar[i].oldLayout == VK_IMAGE_LAYOUT_PRESENT_SRC_KHR) {
                s_bar[i].srcAccessMask = 0;
                nss |= VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT;
            } else if (snap_layout_scope(s_bar[i].oldLayout, &a, &sa)) {
                s_bar[i].srcAccessMask = sa;
                nss |= a;
            } else {
                narrow_ok = 0;
            }
            if (s_bar[i].newLayout == VK_IMAGE_LAYOUT_PRESENT_SRC_KHR) {
                s_bar[i].dstAccessMask = 0;
                nds |= VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT;
            } else if (snap_layout_scope(s_bar[i].newLayout, &b, &da)) {
                s_bar[i].dstAccessMask = da;
                nds |= b;
            } else {
                narrow_ok = 0;
            }
        }
        if (narrow_ok) {
            src_stage = nss ? nss : VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT;
            dst_stage = nds ? nds : VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT;
        } else {
            src_stage |= nss;
            dst_stage |= nds;
        }
    }
#endif
    (void)scoped;
    vkCmdPipelineBarrier(s_cmd, src_stage, dst_stage, 0,
                         s_bar_global ? 1 : 0, &mb, 0, NULL, s_nbar, s_bar);
    s_nbar = 0; s_bar_global = 0;
}

/* Queue a layout change for an image (whole image). */
static void img_layout(VkImage img, VkImageLayout* cur, VkImageAspectFlags aspect, VkImageLayout to)
{
    if (*cur == to) return;
    if (s_nbar == 64) bar_flush();
    VkImageMemoryBarrier* b = &s_bar[s_nbar++];
    memset(b, 0, sizeof *b);
    b->sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
    b->srcAccessMask = VK_ACCESS_MEMORY_WRITE_BIT;
    b->dstAccessMask = VK_ACCESS_MEMORY_READ_BIT | VK_ACCESS_MEMORY_WRITE_BIT;
    b->oldLayout = *cur; b->newLayout = to;
    b->srcQueueFamilyIndex = b->dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    b->image = img;
    b->subresourceRange.aspectMask = aspect;
    b->subresourceRange.levelCount = VK_REMAINING_MIP_LEVELS;
    b->subresourceRange.layerCount = VK_REMAINING_ARRAY_LAYERS;
    *cur = to;
}
static void obj_layout(EngObj* o, VkImageLayout to) { if (o) img_layout(o->img, &o->layout, obj_aspect(o), to); }
/* Does the object need a change to be in `to`? */
static int obj_needs(const EngObj* o, VkImageLayout to) { return o && o->layout != to; }
/* A memory dependency on an object that keeps its layout: what was written
 * to it is there for what reads or writes it next. */
static void obj_depend(EngObj* o)
{
    if (!o || !o->img) return;
    if (s_nbar == 64) bar_flush();
    VkImageMemoryBarrier* b = &s_bar[s_nbar++];
    memset(b, 0, sizeof *b);
    b->sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER;
    b->srcAccessMask = VK_ACCESS_MEMORY_WRITE_BIT;
    b->dstAccessMask = VK_ACCESS_MEMORY_READ_BIT | VK_ACCESS_MEMORY_WRITE_BIT;
    b->oldLayout = b->newLayout = o->layout;
    b->srcQueueFamilyIndex = b->dstQueueFamilyIndex = VK_QUEUE_FAMILY_IGNORED;
    b->image = o->img;
    b->subresourceRange.aspectMask = obj_aspect(o);
    b->subresourceRange.levelCount = VK_REMAINING_MIP_LEVELS;
    b->subresourceRange.layerCount = VK_REMAINING_ARRAY_LAYERS;
}

/* ---- rendering instances -------------------------------------------------------------- */

static int s_in_render;
static u32 s_cur_rt[RSX_BE_MAX_COLOR_TARGETS], s_cur_nrt, s_cur_depth, s_cur_tw, s_cur_th;
static VkPipeline s_cur_pso;
static VkDescriptorSet s_cur_set;
static u64 s_cur_set_key;
static VkDescriptorSet s_cur_bound_set;
static u32 s_cur_dyn0, s_cur_dyn1;
static VkBuffer s_cur_vb, s_cur_ib;
static VkDeviceSize s_cur_vb_off, s_cur_ib_off;

static VkPrimitiveTopology s_cur_topo;
static int s_cur_vp_valid;
static VkViewport s_cur_vp;
static VkRect2D s_cur_sc;
static u32 s_cur_stencil;
static u8 s_cur_s_cmask, s_cur_s_wmask, s_cur_eds_cull, s_cur_eds_front, s_cur_eds_dtest, s_cur_eds_dwrite, s_cur_eds_dfunc;
static float s_cur_db_min, s_cur_db_max;

static void eng_set_helper_dyn_states(void)
{
    vkCmdSetStencilReference(s_cmd, VK_STENCIL_FACE_FRONT_AND_BACK, 0);
    vkCmdSetStencilCompareMask(s_cmd, VK_STENCIL_FACE_FRONT_AND_BACK, 0xFFu);
    vkCmdSetStencilWriteMask(s_cmd, VK_STENCIL_FACE_FRONT_AND_BACK, 0xFFu);
    if (s_has_dyn_topo) vkCmdSetPrimitiveTopology(s_cmd, VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST);
    if (s_has_eds) {
        s_vkCmdSetCullMode(s_cmd, VK_CULL_MODE_NONE);
        s_vkCmdSetFrontFace(s_cmd, VK_FRONT_FACE_CLOCKWISE);
        s_vkCmdSetDepthTestEnable(s_cmd, VK_FALSE);
        s_vkCmdSetDepthWriteEnable(s_cmd, VK_FALSE);
        s_vkCmdSetDepthCompareOp(s_cmd, VK_COMPARE_OP_ALWAYS);
    }
    s_cur_vp_valid = 0;
}

static void render_end(void)
{
    if (!s_in_render) return;
    if (s_has_dyn_rendering) vkCmdEndRendering(s_cmd);
    else vkCmdEndRenderPass(s_cmd);
    s_in_render = 0;
    s_cur_pso = VK_NULL_HANDLE;
    s_cur_bound_set = VK_NULL_HANDLE;
    s_cur_vb = VK_NULL_HANDLE;
    s_cur_ib = VK_NULL_HANDLE;
    s_cur_topo = VK_PRIMITIVE_TOPOLOGY_MAX_ENUM;
    {
        static int strict_bar = -1;
        if (strict_bar < 0) { const char* e = getenv("RSX_VK_STRICT_BARRIERS"); strict_bar = (e && !strcmp(e, "1")); }
        if (s_has_dyn_rendering || strict_bar) s_bar_global = 1;
    }
}

static EngObj* s_pend_clears[64];
static u32 s_pend_clears_n;

static void flush_pending_clear(EngObj* o)
{
    if (!o || o->retired || !o->img || (!o->pend_clear_color && !o->pend_clear_ds)) return;
    render_end();
    if (o->pend_clear_color) {
        VkClearColorValue cv;
        memcpy(cv.float32, o->pend_rgba, sizeof cv.float32);
        o->pend_clear_color = 0;
        obj_layout(o, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
        bar_flush();
        VkImageSubresourceRange rg = { VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1 };
        vkCmdClearColorImage(s_cmd, o->img, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, &cv, 1, &rg);
        s_bar_global = 1;
    }
    if (o->pend_clear_ds) {
        VkImageAspectFlags asp = 0;
        if (o->pend_clear_ds & RSX_BE_CLEAR_DEPTH)   asp |= VK_IMAGE_ASPECT_DEPTH_BIT;
        if (o->pend_clear_ds & RSX_BE_CLEAR_STENCIL) asp |= VK_IMAGE_ASPECT_STENCIL_BIT;
        o->pend_clear_ds = 0;
        if (asp) {
            VkClearDepthStencilValue dv = { o->pend_depth, o->pend_stencil };
            obj_layout(o, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
            bar_flush();
            VkImageSubresourceRange rg = { asp, 0, 1, 0, 1 };
            vkCmdClearDepthStencilImage(s_cmd, o->img, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, &dv, 1, &rg);
            s_bar_global = 1;
        }
    }
}

static void flush_all_pending_clears(void)
{
    for (u32 i = 0; i < s_pend_clears_n; i++) flush_pending_clear(s_pend_clears[i]);
    s_pend_clears_n = 0;
}

static void pend_clear_track(EngObj* o)
{
    if (!o) return;
    for (u32 i = 0; i < s_pend_clears_n; i++) {
        if (s_pend_clears[i] == o) return;
    }
    if (s_pend_clears_n >= 64u) {
        u32 w = 0;
        for (u32 i = 0; i < s_pend_clears_n; i++) {
            if (s_pend_clears[i] && (s_pend_clears[i]->pend_clear_color || s_pend_clears[i]->pend_clear_ds))
                s_pend_clears[w++] = s_pend_clears[i];
        }
        s_pend_clears_n = w;
        if (s_pend_clears_n >= 64u) flush_all_pending_clears();
    }
    s_pend_clears[s_pend_clears_n++] = o;
}

/* Begin rendering into the given (already transitioned) attachments. ms:
 * into their MSAA twins (transitioned too), each resolved into the target
 * when the pass ends -- colour averaged, depth and stencil sample 0 -- so
 * the targets are always what every read sees. */
static int s_cur_ms;
static u32 s_prof_rp_begins, s_prof_clears, s_prof_copies, s_prof_resolves, s_prof_uploads;
static void render_begin_ex(const u32* rt, u32 nrt, u32 depth, u32 tw, u32 th, int ms, int dont_care, int depth_discard)
{
    s_prof_rp_begins++;
    s_cur_vp_valid = 0;
    s_cur_bound_set = VK_NULL_HANDLE;
    s_cur_vb = VK_NULL_HANDLE;
    s_cur_ib = VK_NULL_HANDLE;
    bar_flush();
    EngObj* z = eng_owner(depth);
    u32 clear_mask = 0;
    VkClearValue clear_vals[RSX_BE_MAX_COLOR_TARGETS + 1];
    memset(clear_vals, 0, sizeof clear_vals);
    if (!ms) {
        for (u32 k = 0; k < nrt; k++) {
            EngObj* o = eng_owner(rt[k]);
            if (o && o->pend_clear_color) {
                clear_mask |= (1u << k);
                memcpy(clear_vals[k].color.float32, o->pend_rgba, sizeof o->pend_rgba);
                o->pend_clear_color = 0;
            }
        }
        if (z && z->pend_clear_ds) {
            if (z->pend_clear_ds & RSX_BE_CLEAR_DEPTH)   clear_mask |= (1u << 4);
            if (z->pend_clear_ds & RSX_BE_CLEAR_STENCIL) clear_mask |= (1u << 5);
            clear_vals[nrt].depthStencil.depth   = z->pend_depth;
            clear_vals[nrt].depthStencil.stencil = z->pend_stencil;
            z->pend_clear_ds = 0;
        }
    }
    if (!s_has_dyn_rendering) {
        VkFormat fmts[RSX_BE_MAX_COLOR_TARGETS];
        VkImageView views[RSX_BE_MAX_COLOR_TARGETS + 1];
        u32 natt = 0;
        for (u32 k = 0; k < nrt; k++) {
            EngObj* o = eng_owner(rt[k]);
            fmts[k] = o->fmt;
            views[natt++] = o->att ? o->att : o->view;
        }
        VkFormat dfmt = VK_FORMAT_UNDEFINED;
        if (z) { dfmt = z->fmt; views[natt++] = z->att; }
        VkRenderPass rp = eng_get_renderpass(nrt, fmts, dfmt, VK_SAMPLE_COUNT_1_BIT, dont_care, clear_mask, depth_discard);
        VkFramebuffer fb = rp ? eng_get_framebuffer(rp, tw, th, natt, views) : VK_NULL_HANDLE;
        if (rp && fb) {
            VkRenderPassBeginInfo rbi = { VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO };
            rbi.renderPass = rp; rbi.framebuffer = fb;
            rbi.renderArea.extent.width = tw; rbi.renderArea.extent.height = th;
            if (clear_mask) {
                rbi.clearValueCount = natt;
                rbi.pClearValues = clear_vals;
            }
            vkCmdBeginRenderPass(s_cmd, &rbi, VK_SUBPASS_CONTENTS_INLINE);
            s_in_render = 1;
        }
        s_cur_ms = 0;
        for (u32 k = 0; k < RSX_BE_MAX_COLOR_TARGETS; k++) s_cur_rt[k] = k < nrt ? rt[k] : 0;
        s_cur_nrt = nrt; s_cur_depth = depth; s_cur_tw = tw; s_cur_th = th;
        return;
    }
    VkRenderingAttachmentInfo ca[RSX_BE_MAX_COLOR_TARGETS];
    for (u32 k = 0; k < nrt; k++) {
        EngObj* o = eng_owner(rt[k]);
        memset(&ca[k], 0, sizeof ca[k]);
        ca[k].sType = VK_STRUCTURE_TYPE_RENDERING_ATTACHMENT_INFO;
        ca[k].imageView = o->att ? o->att : o->view;
        ca[k].imageLayout = VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;
        if (!ms && (clear_mask & (1u << k))) {
            ca[k].loadOp = VK_ATTACHMENT_LOAD_OP_CLEAR;
            ca[k].clearValue = clear_vals[k];
        } else {
            ca[k].loadOp = dont_care ? VK_ATTACHMENT_LOAD_OP_DONT_CARE : VK_ATTACHMENT_LOAD_OP_LOAD;
        }
        ca[k].storeOp = VK_ATTACHMENT_STORE_OP_STORE;
        if (ms && o->ms_att) {
            ca[k].resolveMode = VK_RESOLVE_MODE_AVERAGE_BIT;
            ca[k].resolveImageView = ca[k].imageView;
            ca[k].resolveImageLayout = VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;
            ca[k].imageView = o->ms_att;
        }
    }
    VkRenderingAttachmentInfo da = { VK_STRUCTURE_TYPE_RENDERING_ATTACHMENT_INFO };
    VkRenderingAttachmentInfo sa = { VK_STRUCTURE_TYPE_RENDERING_ATTACHMENT_INFO };
    if (z) {
        da.imageView = z->att; da.imageLayout = VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL;
        da.loadOp = (!ms && (clear_mask & (1u << 4))) ? VK_ATTACHMENT_LOAD_OP_CLEAR
                  : (depth_discard ? VK_ATTACHMENT_LOAD_OP_DONT_CARE : VK_ATTACHMENT_LOAD_OP_LOAD);
        da.storeOp = depth_discard ? VK_ATTACHMENT_STORE_OP_DONT_CARE : VK_ATTACHMENT_STORE_OP_STORE;
        da.clearValue = clear_vals[nrt];

        sa.imageView = z->att; sa.imageLayout = VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL;
        sa.loadOp = (!ms && (clear_mask & (1u << 5))) ? VK_ATTACHMENT_LOAD_OP_CLEAR
                  : (depth_discard ? VK_ATTACHMENT_LOAD_OP_DONT_CARE : VK_ATTACHMENT_LOAD_OP_LOAD);
        sa.storeOp = depth_discard ? VK_ATTACHMENT_STORE_OP_DONT_CARE : VK_ATTACHMENT_STORE_OP_STORE;
        sa.clearValue = clear_vals[nrt];

        if (ms && z->ms_att) {
            da.resolveMode = VK_RESOLVE_MODE_SAMPLE_ZERO_BIT;
            da.resolveImageView = z->att;
            da.resolveImageLayout = VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL;
            da.imageView = z->ms_att;
            sa.resolveMode = VK_RESOLVE_MODE_SAMPLE_ZERO_BIT;
            sa.resolveImageView = z->att;
            sa.resolveImageLayout = VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL;
            sa.imageView = z->ms_att;
        }
    }
    s_cur_ms = ms;
    VkRenderingInfo ri = { VK_STRUCTURE_TYPE_RENDERING_INFO };
    ri.renderArea.extent.width = tw; ri.renderArea.extent.height = th;
    ri.layerCount = 1;
    ri.colorAttachmentCount = nrt; ri.pColorAttachments = ca;
    ri.pDepthAttachment = z ? &da : NULL; ri.pStencilAttachment = z ? &sa : NULL;
    vkCmdBeginRendering(s_cmd, &ri);
    s_in_render = 1;
    for (u32 k = 0; k < RSX_BE_MAX_COLOR_TARGETS; k++) s_cur_rt[k] = k < nrt ? rt[k] : 0;
    s_cur_nrt = nrt; s_cur_depth = depth; s_cur_tw = tw; s_cur_th = th;
}
static void render_begin(const u32* rt, u32 nrt, u32 depth, u32 tw, u32 th, int ms)
{
    render_begin_ex(rt, nrt, depth, tw, th, ms, 0, 0);
}

/* ---- descriptor sets ----------------------------------------------------------------- */

typedef struct {
    VkImageView fs_view[16]; VkSampler fs_smp[16];
    VkImageView vs_view[4];  VkSampler vs_smp[4];
    VkBuffer vs_buf, fs_buf;
} EngSetDesc;

typedef struct {
    VkDescriptorBufferInfo vs_cb;
    VkDescriptorBufferInfo fs_cb;
    VkDescriptorImageInfo fs_tex[16];
    VkDescriptorImageInfo vs_tex[4];
    VkDescriptorImageInfo fs_smp[16];
    VkDescriptorImageInfo vs_smp[4];
} EngSetTemplateData;

#define ENG_SET_CACHE_SIZE 1024u
typedef struct { u64 key; u32 gen; VkDescriptorSet set; EngSetDesc desc; } EngSetCacheEntry;
static EngSetCacheEntry s_set_cache[ENG_FRAMES][ENG_SET_CACHE_SIZE];
static u32 s_set_gen[ENG_FRAMES] = { 1, 1, 1, 1 };
static u32 s_dpool_gen[ENG_FRAMES];
static u32 s_dpool_used[ENG_FRAMES];
static EngSetDesc s_cur_set_desc;

static inline u64 eng_set_hash(const EngSetDesc* d)
{
    _Static_assert(sizeof(EngSetDesc) % 8 == 0, "EngSetDesc u64 aligned");
    const u64* w = (const u64*)d;
    const size_t nw = sizeof(*d) / 8u;
    u64 h0 = 14695981039346656037ull, h1 = h0 ^ 0x9e3779b97f4a7c15ull;
    u64 h2 = h0 ^ 0xbf58476d1ce4e5b9ull, h3 = h0 ^ 0x94d049bb133111ebull;
    size_t i = 0;
    for (; i + 4 <= nw; i += 4) {
        h0 = (h0 ^ w[i + 0]) * 1099511628211ull;
        h1 = (h1 ^ w[i + 1]) * 1099511628211ull;
        h2 = (h2 ^ w[i + 2]) * 1099511628211ull;
        h3 = (h3 ^ w[i + 3]) * 1099511628211ull;
    }
    for (; i < nw; i++) {
        h0 ^= w[i];
        h0 *= 1099511628211ull;
    }
    const u64 h = h0 ^ (h1 * 0x9e3779b97f4a7c15ull) ^ (h2 * 0xbf58476d1ce4e5b9ull) ^ (h3 * 0x94d049bb133111ebull);
    return h ^ (h >> 30);
}

static VkDescriptorSet eng_set(const EngSetDesc* d)
{
    const u64 key = eng_set_hash(d);
    if (s_cur_set && key == s_cur_set_key && memcmp(&s_cur_set_desc, d, sizeof *d) == 0) return s_cur_set;
    EngSetCacheEntry* const cache = s_set_cache[s_slot];
    const u32 cur_gen = s_set_gen[s_slot];
    const u32 h0 = (u32)(key ^ (key >> 32)) & (ENG_SET_CACHE_SIZE - 1u);
    for (u32 p = 0; p < 4u; p++) {
        const EngSetCacheEntry* e = &cache[(h0 + p) & (ENG_SET_CACHE_SIZE - 1u)];
        if (e->gen == cur_gen && e->key == key && memcmp(&e->desc, d, sizeof *d) == 0) {
            s_cur_set = e->set; s_cur_set_key = key; s_cur_set_desc = *d;
            return e->set;
        }
    }
    VkDescriptorSetAllocateInfo ai = { VK_STRUCTURE_TYPE_DESCRIPTOR_SET_ALLOCATE_INFO };
    ai.descriptorPool = s_dpool[s_slot]; ai.descriptorSetCount = 1; ai.pSetLayouts = &s_dsl;
    VkDescriptorSet set = VK_NULL_HANDLE;
    if (vkAllocateDescriptorSets(s_dev, &ai, &set) != VK_SUCCESS) {
        static int n = 0;
        if (n < 4 && ++n) fprintf(stderr, "[rsx engine/vulkan] descriptor pool exhausted\n");
        return VK_NULL_HANDLE;
    }
    s_dpool_used[s_slot]++;
    if (s_dut && vkUpdateDescriptorSetWithTemplate) {
        EngSetTemplateData td;
        td.vs_cb.buffer = d->vs_buf; td.vs_cb.offset = 0; td.vs_cb.range = ENG_UBO_RANGE;
        td.fs_cb.buffer = d->fs_buf; td.fs_cb.offset = 0; td.fs_cb.range = ENG_UBO_RANGE;
        for (u32 u = 0; u < 16; u++) {
            td.fs_tex[u].sampler = VK_NULL_HANDLE; td.fs_tex[u].imageView = d->fs_view[u]; td.fs_tex[u].imageLayout = VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
            td.fs_smp[u].sampler = d->fs_smp[u]; td.fs_smp[u].imageView = VK_NULL_HANDLE; td.fs_smp[u].imageLayout = VK_IMAGE_LAYOUT_UNDEFINED;
        }
        for (u32 u = 0; u < 4; u++) {
            td.vs_tex[u].sampler = VK_NULL_HANDLE; td.vs_tex[u].imageView = d->vs_view[u]; td.vs_tex[u].imageLayout = VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
            td.vs_smp[u].sampler = d->vs_smp[u]; td.vs_smp[u].imageView = VK_NULL_HANDLE; td.vs_smp[u].imageLayout = VK_IMAGE_LAYOUT_UNDEFINED;
        }
        vkUpdateDescriptorSetWithTemplate(s_dev, set, s_dut, &td);
    } else {
        VkDescriptorBufferInfo bvs = { d->vs_buf, 0, ENG_UBO_RANGE }, bfs = { d->fs_buf, 0, ENG_UBO_RANGE };
        VkDescriptorImageInfo fsi[16], fsi1[15], vsi[4], fss[16], vss[4];
        for (u32 u = 0; u < 16; u++) {
            fsi[u].sampler = VK_NULL_HANDLE; fsi[u].imageView = d->fs_view[u]; fsi[u].imageLayout = VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
            fss[u].sampler = d->fs_smp[u]; fss[u].imageView = VK_NULL_HANDLE; fss[u].imageLayout = VK_IMAGE_LAYOUT_UNDEFINED;
            if (u) fsi1[u - 1] = fsi[u];
        }
        for (u32 u = 0; u < 4; u++) {
            vsi[u].sampler = VK_NULL_HANDLE; vsi[u].imageView = d->vs_view[u]; vsi[u].imageLayout = VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL;
            vss[u].sampler = d->vs_smp[u]; vss[u].imageView = VK_NULL_HANDLE; vss[u].imageLayout = VK_IMAGE_LAYOUT_UNDEFINED;
        }
        VkWriteDescriptorSet w[2 + 1 + 15 + 4 + 1 + 4 + 1];
        u32 n = 0;
#define WR(bind, elem, cnt, type, img, buf) do { VkWriteDescriptorSet* x = &w[n++]; memset(x, 0, sizeof *x); \
        x->sType = VK_STRUCTURE_TYPE_WRITE_DESCRIPTOR_SET; x->dstSet = set; x->dstBinding = (bind); \
        x->dstArrayElement = (elem); x->descriptorCount = (cnt); x->descriptorType = (type); \
        x->pImageInfo = (img); x->pBufferInfo = (buf); } while (0)
        WR(RSX_SPV_BIND_VS_CB, 0, 1, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER_DYNAMIC, NULL, &bvs);
        WR(RSX_SPV_BIND_FS_CB, 0, 1, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER_DYNAMIC, NULL, &bfs);
        WR(RSX_SPV_BIND_FS_TEX, 0, 16, VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE, fsi, NULL);
        for (u32 u = 1; u < 16; u++) WR(RSX_SPV_BIND_FS_TEX + u, 0, 1, VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE, &fsi1[u - 1], NULL);
        for (u32 u = 0; u < 4; u++) WR(RSX_SPV_BIND_VS_TEX + u, 0, 1, VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE, &vsi[u], NULL);
        WR(RSX_SPV_BIND_FS_SAMP, 0, 16, VK_DESCRIPTOR_TYPE_SAMPLER, fss, NULL);
        for (u32 u = 0; u < 4; u++) WR(RSX_SPV_BIND_VS_SAMP + u, 0, 1, VK_DESCRIPTOR_TYPE_SAMPLER, &vss[u], NULL);
        if (s_hw_shadow_ok) WR(RSX_SPV_BIND_FS_CSAMP, 0, 16, VK_DESCRIPTOR_TYPE_SAMPLER, fss, NULL);
#undef WR
        vkUpdateDescriptorSets(s_dev, n, w, 0, NULL);
    }
    {
        EngSetCacheEntry* slot = &cache[h0];
        for (u32 p = 0; p < 4u; p++) {
            EngSetCacheEntry* c = &cache[(h0 + p) & (ENG_SET_CACHE_SIZE - 1u)];
            if (c->gen != cur_gen) { slot = c; break; }
        }
        slot->key = key; slot->gen = cur_gen; slot->set = set; slot->desc = *d;
    }
    s_cur_set = set; s_cur_set_key = key; s_cur_set_desc = *d;
    return set;
}

/* ---- encoding ------------------------------------------------------------------------- */

static void eng_vp_sc(const EngRecord* r, int scaled, u32 tw, u32 th, VkViewport* vp, VkRect2D* sc)
{
    const float f = scaled ? s_scale : 1.0f;
    float x = r->vp[0] * f, y = r->vp[1] * f, w = r->vp[2] * f, h = r->vp[3] * f;
    if (w <= 0.0f || h <= 0.0f) { x = 0.0f; y = 0.0f; w = (float)tw; h = (float)th; }
    /* D3D's clip space: y up, flipped by a negative height. */
    vp->x = x; vp->y = y + h; vp->width = w; vp->height = -h; vp->minDepth = 0.0f; vp->maxDepth = 1.0f;
    u32 sx = r->sc[0], sy = r->sc[1], sw = r->sc[2], sh = r->sc[3];
    if (sw && sh && scaled) sc_rect(&sx, &sy, &sw, &sh);
    if (sw && sh) { sc->offset.x = (int32_t)sx; sc->offset.y = (int32_t)sy; sc->extent.width = sw; sc->extent.height = sh; }
    else { sc->offset.x = 0; sc->offset.y = 0; sc->extent.width = tw; sc->extent.height = th; }
    /* Vulkan wants the scissor inside the render area. */
    if ((u32)sc->offset.x > tw) sc->offset.x = (int32_t)tw;
    if ((u32)sc->offset.y > th) sc->offset.y = (int32_t)th;
    if (sc->offset.x + sc->extent.width > tw) sc->extent.width = tw - (u32)sc->offset.x;
    if (sc->offset.y + sc->extent.height > th) sc->extent.height = th - (u32)sc->offset.y;
}

static inline VkImageView null_view(int cube) { return cube ? s_null_view_cube : s_null_view_2d; }

#include "rsx_vulkan_snapshot_rect.inc"
#include "rsx_vulkan_snapshot_channels.inc"

/* RSX_SNAPSHOT_STATS=1: once a second, what the scene-feedback copies came
 * to -- the copies asked for a frame, how many of them were not made (the
 * snapshot reused), came to nothing, were made in part and were made whole,
 * and the megapixels copied a frame. */
static struct { u32 frames, asked, reused, empty, part, whole, narrow; u64 pixels; double t0; } s_snap_stat;
static int eng_snap_stats_enabled(void)
{
    static int enabled = -1;
    if (enabled < 0) { const char* e = getenv("RSX_SNAPSHOT_STATS"); enabled = e && !strcmp(e, "1"); }
    return enabled;
}
static void eng_snap_stats_frame(void)
{
    if (!eng_snap_stats_enabled()) return;
    struct timespec ts;
#ifdef _WIN32
    timespec_get(&ts, TIME_UTC);
#else
    clock_gettime(CLOCK_MONOTONIC, &ts);
#endif
    const double now = (double)ts.tv_sec + ts.tv_nsec * 1e-9;
    if (!s_snap_stat.frames && !s_snap_stat.t0) s_snap_stat.t0 = now;
    s_snap_stat.frames++;
    if (now - s_snap_stat.t0 < 1.0) return;
    const double f = s_snap_stat.frames;
    fprintf(stderr, "[snapshot-stats] %.1f fps; a frame: %.1f copies asked, %.1f reused, %.1f empty, %.1f in part, "
                    "%.1f whole, %.2f MP copied; %.1f behind the source's own barrier\n",
            f / (now - s_snap_stat.t0), s_snap_stat.asked / f, s_snap_stat.reused / f, s_snap_stat.empty / f, s_snap_stat.part / f,
            s_snap_stat.whole / f, (double)s_snap_stat.pixels / f * 1e-6, s_snap_stat.narrow / f);
    memset(&s_snap_stat, 0, sizeof s_snap_stat);
    s_snap_stat.t0 = now;
}

/* ---- MSAA --------------------------------------------------------------------------
 *
 * RSX_AA=msaa2|msaa4|msaa8, as the D3D12 engine: a pass with a real depth
 * target whose attachments are all full-size targets (guest 960x540 or
 * more) draws into multisampled twins of them, made at that first pass.
 * Here the pass resolves them itself as it ends (render_begin), so every
 * read keeps reading the targets. A target written outside such a pass has
 * a stale twin: refreshed from it (a depth twin cleared) before its next. */
static VkPipeline eng_helper_pso(VkShaderModule ps, VkFormat rt, VkSampleCountFlagBits samples);   /* below */
static int eng_ms_want(void)
{
    const int m = rsx_aa_mode();
    return m == 2 || m == 4 || m == 8 ? m : 1;
}
static int eng_ms_ok(const EngObj* o)
{
    return s_ms_n > 1 && o && !o->retired && o->img && (o->kind == OBJ_COLOR || o->kind == OBJ_DEPTH) &&
           o->gw >= 960 && o->gh >= 540;
}
static int eng_ms_make(u32 h)
{
    EngObj* o = eng_obj(h);
    if (!o) return 0;
    if (o->ms_img) return 1;
    const int depth = o->kind == OBJ_DEPTH;
    VkImageCreateInfo ii = { VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO };
    ii.imageType = VK_IMAGE_TYPE_2D; ii.format = o->fmt;
    ii.extent.width = o->w; ii.extent.height = o->h; ii.extent.depth = 1;
    ii.mipLevels = 1; ii.arrayLayers = 1; ii.samples = (VkSampleCountFlagBits)s_ms_n;
    ii.tiling = VK_IMAGE_TILING_OPTIMAL; ii.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
    ii.usage = (depth ? VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT : VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT) |
               VK_IMAGE_USAGE_TRANSFER_DST_BIT;
    VkImage img = VK_NULL_HANDLE;
    if (vkCreateImage(s_dev, &ii, NULL, &img) != VK_SUCCESS) return 0;
    VkMemoryRequirements req; vkGetImageMemoryRequirements(s_dev, img, &req);
    MemAlloc mem;
    if (!mem_alloc(&req, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT, 1, &mem)) { vkDestroyImage(s_dev, img, NULL); return 0; }
    vkBindImageMemory(s_dev, img, s_blk[mem.block].mem, mem.off);
    o->ms_img = img; o->ms_mem = mem; o->ms_layout = VK_IMAGE_LAYOUT_UNDEFINED;
    o->ms_att = make_view(img, o->fmt, VK_IMAGE_VIEW_TYPE_2D,
                          depth ? VK_IMAGE_ASPECT_DEPTH_BIT | VK_IMAGE_ASPECT_STENCIL_BIT : VK_IMAGE_ASPECT_COLOR_BIT,
                          1, 1, k_identity);
    o->ms_stale = 1;
    return 1;
}
static void eng_ms_drop(EngObj* o)
{
    if (o->ms_att) { eng_fb_invalidate_view(o->ms_att); vkDestroyImageView(s_dev, o->ms_att, NULL); }
    if (o->ms_img) { vkDestroyImage(s_dev, o->ms_img, NULL); mem_free(&o->ms_mem); }
    o->ms_att = VK_NULL_HANDLE; o->ms_img = VK_NULL_HANDLE; o->ms_stale = 0;
    memset(&o->ms_mem, 0, sizeof o->ms_mem);
}
static VkImageAspectFlags eng_ms_aspect(const EngObj* o)
{
    return o->kind == OBJ_DEPTH ? VK_IMAGE_ASPECT_DEPTH_BIT | VK_IMAGE_ASPECT_STENCIL_BIT : VK_IMAGE_ASPECT_COLOR_BIT;
}
static VkPipeline eng_ms_refresh_pso(VkFormat f)
{
    static struct { VkFormat f; u32 n; VkPipeline pso; } cache[16]; static u32 nc;
    for (u32 i = 0; i < nc; i++) if (cache[i].f == f && cache[i].n == s_ms_n) return cache[i].pso;
    const VkPipeline pso = eng_helper_pso(s_helper_ps_copy, f, (VkSampleCountFlagBits)s_ms_n);
    if (nc < 16) { cache[nc].f = f; cache[nc].n = s_ms_n; cache[nc].pso = pso; nc++; }
    return pso;
}
/* A stale twin: a colour one drawn over with its target, a depth one cleared. */
static void eng_ms_refresh(u32 h)
{
    EngObj* o = eng_obj(h);
    if (!o || !o->ms_img || !o->ms_stale) return;
    o->ms_stale = 0;
    render_end();
    if (o->kind == OBJ_DEPTH) {
        img_layout(o->ms_img, &o->ms_layout, eng_ms_aspect(o), VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
        bar_flush();
        const VkClearDepthStencilValue dv = { 1.0f, 0 };
        VkImageSubresourceRange rg = { eng_ms_aspect(o), 0, 1, 0, 1 };
        vkCmdClearDepthStencilImage(s_cmd, o->ms_img, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, &dv, 1, &rg);
        s_bar_global = 1;
        return;
    }
    const VkPipeline pso = eng_ms_refresh_pso(o->fmt);
    if (!pso) return;
    obj_layout(o, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
    img_layout(o->ms_img, &o->ms_layout, VK_IMAGE_ASPECT_COLOR_BIT, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
    bar_flush();
    if (!s_has_dyn_rendering) return;
    VkRenderingAttachmentInfo ca = { VK_STRUCTURE_TYPE_RENDERING_ATTACHMENT_INFO };
    ca.imageView = o->ms_att; ca.imageLayout = VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;
    ca.loadOp = VK_ATTACHMENT_LOAD_OP_DONT_CARE; ca.storeOp = VK_ATTACHMENT_STORE_OP_STORE;
    VkRenderingInfo ri = { VK_STRUCTURE_TYPE_RENDERING_INFO };
    ri.renderArea.extent.width = o->w; ri.renderArea.extent.height = o->h;
    ri.layerCount = 1; ri.colorAttachmentCount = 1; ri.pColorAttachments = &ca;
    vkCmdBeginRendering(s_cmd, &ri);
    vkCmdBindPipeline(s_cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, pso);
    VkViewport vp = { 0.0f, (float)o->h, (float)o->w, -(float)o->h, 0.0f, 1.0f };
    VkRect2D sc = { { 0, 0 }, { o->w, o->h } };
    vkCmdSetViewport(s_cmd, 0, 1, &vp);
    vkCmdSetScissor(s_cmd, 0, 1, &sc);
    eng_set_helper_dyn_states();
    EngSetDesc d; memset(&d, 0, sizeof d);
    for (u32 u = 0; u < 16; u++) { d.fs_view[u] = null_view(0); d.fs_smp[u] = s_point_sampler; }
    for (u32 u = 0; u < 4; u++) { d.vs_view[u] = null_view(0); d.vs_smp[u] = s_point_sampler; }
    d.fs_view[0] = o->view;
    d.vs_buf = d.fs_buf = s_zero_buf;
    const VkDescriptorSet set = eng_set(&d);
    if (set) {
        const u32 dyn[2] = { 0, 0 };
        vkCmdBindDescriptorSets(s_cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, s_pl, 0, 1, &set, 2, dyn);
        vkCmdDraw(s_cmd, 3, 1, 0, 0);
    }
    vkCmdEndRendering(s_cmd);
    s_bar_global = 1;
    s_cur_pso = VK_NULL_HANDLE; s_cur_topo = VK_PRIMITIVE_TOPOLOGY_MAX_ENUM;
}
static VkPipeline eng_pso_ms(u32 pipeline, int cls)
{
    if (!pipeline || pipeline > s_pipe_count) return VK_NULL_HANDLE;
    EngPipeline* p = &s_pipe[pipeline - 1];
    VkPipeline cached = __atomic_load_n(&p->psoms[cls], __ATOMIC_ACQUIRE);
    if (cached) return cached;
    if (__atomic_load_n(&p->failedms[cls], __ATOMIC_ACQUIRE) || !p->vs) return VK_NULL_HANDLE;
    const VkSampleCountFlagBits samples = (VkSampleCountFlagBits)s_ms_n;
    VkPipeline built = p->fs ? eng_build_pso(p, cls, p->fs, samples, 0) : VK_NULL_HANDLE;
    AcquireSRWLockExclusive(&s_pipe_lock);
    if (!p->psoms[cls] && !p->failedms[cls]) {
        if (built) __atomic_store_n(&p->psoms[cls], built, __ATOMIC_RELEASE);
        else __atomic_store_n(&p->failedms[cls], 1, __ATOMIC_RELEASE);
        cached = built;
    } else {
        cached = p->psoms[cls];
        if (built && built != cached) vkDestroyPipeline(s_dev, built, NULL);
    }
    ReleaseSRWLockExclusive(&s_pipe_lock);
    return cached;
}
/* A new sample count (or off): twins and MSAA builds dropped, the device idle. */
static void eng_ms_apply(int want)
{
#ifdef __ANDROID__
    fence_wait(s_fence_value);
#else
    vkDeviceWaitIdle(s_dev);
#endif
    for (u32 i = 0; i < s_obj_count; i++) eng_ms_drop(&s_obj[i]);
    AcquireSRWLockExclusive(&s_pipe_lock);
    for (u32 i = 0; i < s_pipe_count; i++)
        for (int k = 0; k < 5; k++) {
            if (s_pipe[i].psoms[k]) vkDestroyPipeline(s_dev, s_pipe[i].psoms[k], NULL);
            s_pipe[i].psoms[k] = VK_NULL_HANDLE; s_pipe[i].failedms[k] = 0;
        }
    ReleaseSRWLockExclusive(&s_pipe_lock);
    const VkSampleCountFlags ok = s_props.limits.framebufferColorSampleCounts & s_props.limits.framebufferDepthSampleCounts &
                                  s_props.limits.framebufferStencilSampleCounts;
    u32 n = (u32)want;
    while (n > 1 && !(ok & n)) n >>= 1;
    s_ms_n = n ? n : 1;
    fprintf(stderr, "[RSX vulkan] MSAA %s\n", s_ms_n > 1 ? (s_ms_n == 2 ? "x2" : s_ms_n == 4 ? "x4" : "x8") : "off");
}

/* ---- the HDR plane (RSX_HDR) -----------------------------------------------------
 * As the D3D12 engine's: a host-only target the size of the frame a
 * highlight-plane pipeline (EngPipeline.hdr_plane: a title's own composite,
 * through RSX_FP_OVERRIDE_DIR) draws into, at its second output, while HDR is
 * on -- per pixel, packed in R32G32 uint (rsx_draw_backend.hdr_plane_packed),
 * its HDR colour (RGB9E5) and the 8-bit colour it wrote to the frame. The HDR
 * present reads it for the frame it was drawn beside (s_plane_surface) and
 * shows the HDR colour of the pixels that still show what the plane says.
 * RSX_HDR_HIGHLIGHTS=0 leaves it out. */
static u32 s_plane_obj, s_plane_surface;
/* The plane at w x h (made or made again), for the frame `surface`; 0 if it cannot be. */
static int eng_hdr_plane_ready(u32 surface, u32 w, u32 h)
{
    EngObj* o = eng_obj(s_plane_obj);
    if (!o || o->w != w || o->h != h) {
        if (o) eng_obj_release(NULL, s_plane_obj);   /* freed once the submits that name it have run */
        s_plane_obj = eng_image(OBJ_COLOR, VK_FORMAT_R32G32_UINT, w, h, 1, 1,
                                VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT | VK_IMAGE_USAGE_SAMPLED_BIT);
        o = eng_obj(s_plane_obj);
        if (!o) { s_plane_obj = 0; return 0; }
        o->gw = o->gh = 0;   /* no guest size: eng_rescale leaves it alone */
        o->view = make_view(o->img, o->fmt, VK_IMAGE_VIEW_TYPE_2D, VK_IMAGE_ASPECT_COLOR_BIT, 1, 1, k_identity);
        o->att = make_view(o->img, o->fmt, VK_IMAGE_VIEW_TYPE_2D, VK_IMAGE_ASPECT_COLOR_BIT, 1, 1, k_identity);
        fprintf(stderr, "[rsx engine/vulkan] HDR: plane %ux%u\n", w, h);
    }
    s_plane_surface = surface;
    return 1;
}
/* The pipeline's build with the plane as its second attachment. Not for a
 * pass that needs WPOS undivided (eng_pso_for's other build). */
static VkPipeline eng_pso_plane(u32 pipeline, int cls, int unscaled)
{
    if (!s_has_independent_blend) return VK_NULL_HANDLE;
    if (!pipeline || pipeline > s_pipe_count) return VK_NULL_HANDLE;
    EngPipeline* p = &s_pipe[pipeline - 1];
    if (!p->vs || !p->hdr_plane || p->rt_count != 1 || (unscaled && p->ps_plain && s_scale != 1.0f)) return VK_NULL_HANDLE;
    VkPipeline cached = __atomic_load_n(&p->psoh[cls], __ATOMIC_ACQUIRE);
    if (cached) return cached;
    if (__atomic_load_n(&p->failedh[cls], __ATOMIC_ACQUIRE)) return VK_NULL_HANDLE;
    VkPipeline built = p->fs ? eng_build_pso(p, cls, p->fs, VK_SAMPLE_COUNT_1_BIT, 1) : VK_NULL_HANDLE;
    AcquireSRWLockExclusive(&s_pipe_lock);
    if (!p->psoh[cls] && !p->failedh[cls]) {
        if (built) {
            __atomic_store_n(&p->psoh[cls], built, __ATOMIC_RELEASE);
        } else {
            __atomic_store_n(&p->failedh[cls], 1, __ATOMIC_RELEASE);
            fprintf(stderr, "[rsx engine/vulkan] HDR: highlight-plane pipeline failed (pipeline %u)\n", pipeline);
        }
        cached = built;
    } else {
        cached = p->psoh[cls];
        if (built && built != cached) vkDestroyPipeline(s_dev, built, NULL);
    }
    ReleaseSRWLockExclusive(&s_pipe_lock);
    return cached;
}

static void eng_encode_draw(const EngRecord* r)
{
    /* Attachments: target A's size rules, as the D3D12 backend. */
    u32 nrt = 0, tw = 0, th = 0;
    EngObj* rt_obj[RSX_BE_MAX_COLOR_TARGETS] = {0};
    for (u32 k = 0; k < r->nrt && k < RSX_BE_MAX_COLOR_TARGETS; k++) {
        EngObj* o = eng_owner(r->rt[k]);
        if (!o || o->kind == OBJ_DEPTH) break;
        if (nrt && (o->w != tw || o->h != th)) break;
        if (!nrt) { tw = o->w; th = o->h; }
        rt_obj[nrt++] = o;
    }
    if (nrt != r->nrt) return;
    u32 depth = r->depth;
    EngObj* z = eng_owner(depth);
    if (z && z->kind != OBJ_DEPTH) { z = NULL; depth = 0; }
    if (!nrt && !z) return;
    const int real_depth = z != NULL;
    if (!z) { depth = eng_fallback_depth(tw, th); z = eng_owner(depth); if (!z) return; }
    if (!nrt) { tw = z->w; th = z->h; }
    else { if (z->w < tw) tw = z->w; if (z->h < th) th = z->h; }

    const int scaled = eng_obj_scaled(nrt ? r->rt[0] : depth);
    /* MSAA: a 3D pass whose attachments are all full-size, with equal sizes. */
    int ms = s_has_dyn_rendering && s_ms_n > 1 && real_depth && eng_ms_ok(z) && z->w == tw && z->h == th;
    for (u32 k = 0; ms && k < nrt; k++) ms = eng_ms_ok(rt_obj[k]);
    if (ms) {
        ms = eng_ms_make(depth);
        for (u32 k = 0; ms && k < nrt; k++) ms = eng_ms_make(r->rt[k]);
    }
    VkPipeline pso = ms ? eng_pso_ms(r->pipeline, topo_class(r->topology))
                        : eng_pso_for(r->pipeline, topo_class(r->topology), !scaled);
    if (!pso) return;
    /* A highlight-plane pipeline into one target while HDR is on: the plane
     * as its second attachment, in a rendering instance of its own. */
    u32 plane = 0;
    if (!ms && nrt == 1 && s_hdr_on && s_hdr_highlights && s_pipe[r->pipeline - 1].hdr_plane) {
        EngObj* t0 = rt_obj[0];
        const VkPipeline ph = t0 ? eng_pso_plane(r->pipeline, topo_class(r->topology), !scaled) : VK_NULL_HANDLE;
        if (ph && t0->w >= tw && t0->h >= th && eng_hdr_plane_ready((u32)(t0 - s_obj) + 1, t0->w, t0->h)) {
            pso = ph; plane = 1;
        }
    }
    if (ms) {
        int st = z->ms_stale;
        for (u32 k = 0; k < nrt; k++) st |= rt_obj[k]->ms_stale;
        if (st) {
            for (u32 k = 0; k < nrt; k++) eng_ms_refresh(r->rt[k]);
            eng_ms_refresh(depth);
        }
    } else {
        for (u32 k = 0; k < nrt; k++) { EngObj* o = rt_obj[k]; if (o->ms_img) o->ms_stale = 1; }
    }
    const EngPipeline* pp = &s_pipe[r->pipeline - 1];

    /* Textures; a unit naming one of this draw's targets reads the null. */
    EngSetDesc d;
    EngObj* tex_obj[20] = {0};
    for (u32 u = 0; u < 20; u++) {
        const u32 h = u < 16 ? r->tex[u] : r->vtex[u - 16];
        const int cube = u < 16 && ((pp->cube_mask >> u) & 1u);
        if (!h) {
            if (u < 16) d.fs_view[u] = null_view(cube);
            else d.vs_view[u - 16] = null_view(cube);
            continue;
        }
        EngObj* v = eng_obj(h);
        EngObj* o = eng_owner(h);
        int hazard = 0;
        if (o) {
            for (u32 k = 0; k < nrt; k++) if (rt_obj[k] == o) hazard = 1;
            if (z == o) hazard = 1;
        }
        VkImageView view = (!o || hazard || !v || !v->view) ? null_view(cube) : v->view;
        if (o && !hazard && v && v->view) {
            tex_obj[u] = o;
            if (o->pend_clear_color || o->pend_clear_ds) flush_pending_clear(o);
        }
        if (u < 16) { d.fs_view[u] = view; }
        else d.vs_view[u - 16] = view;
    }
    if (ms) {
        for (u32 k = 0; k < nrt; k++) flush_pending_clear(rt_obj[k]);
        flush_pending_clear(z);
    }
    for (u32 u = 0; u < 16; u++) d.fs_smp[u] = r->samp[u] >= 0 ? s_samp[r->samp[u]].smp : s_point_sampler;
    for (u32 u = 0; u < 4; u++) d.vs_smp[u] = r->vsamp[u] >= 0 ? s_samp[r->vsamp[u]].smp : s_point_sampler;
    const EngStage* vs_st = r->vs_cb_bytes ? eng_stage_at(r->vs_cb_off) : NULL;
    const EngStage* fs_st = r->ps_cb_bytes ? eng_stage_at(r->ps_cb_off) : NULL;
    d.vs_buf = vs_st ? vs_st->buf : s_zero_buf;
    d.fs_buf = fs_st ? fs_st->buf : s_zero_buf;

    /* Layouts: anything to change ends the pass. */
    int same = s_in_render && s_cur_nrt == nrt + plane && s_cur_depth == depth && s_cur_tw == tw && s_cur_th == th && s_cur_ms == ms;
    for (u32 k = 0; same && k < nrt; k++) same = s_cur_rt[k] == r->rt[k];
    int change = 0;
    for (u32 k = 0; k < nrt; k++) change |= obj_needs(rt_obj[k], VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
    if (plane) change |= obj_needs(eng_obj(s_plane_obj), VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
    change |= obj_needs(z, VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL);
    for (u32 u = 0; u < 20; u++) if (tex_obj[u]) change |= obj_needs(tex_obj[u], VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
    if (ms) {
        for (u32 k = 0; k < nrt; k++) change |= rt_obj[k]->ms_layout != VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;
        change |= z->ms_layout != VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL;
    }
    if (!same || change) {
        render_end();
        for (u32 k = 0; k < nrt; k++) obj_layout(rt_obj[k], VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
        if (plane) obj_layout(eng_obj(s_plane_obj), VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
        obj_layout(z, VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL);
        if (ms) {
            for (u32 k = 0; k < nrt; k++) { EngObj* o = rt_obj[k];
                img_layout(o->ms_img, &o->ms_layout, VK_IMAGE_ASPECT_COLOR_BIT, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL); }
            img_layout(z->ms_img, &z->ms_layout, eng_ms_aspect(z), VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL);
        }
        for (u32 u = 0; u < 20; u++) if (tex_obj[u]) obj_layout(tex_obj[u], VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
        u32 rts[RSX_BE_MAX_COLOR_TARGETS];
        for (u32 k = 0; k < nrt; k++) rts[k] = r->rt[k];
        if (plane) rts[nrt] = s_plane_obj;   /* the next draw that has no plane begins again */
        render_begin_ex(rts, nrt + plane, depth, tw, th, ms, 0, !real_depth);
        s_cur_pso = VK_NULL_HANDLE;
    }

    if (pso != s_cur_pso) { vkCmdBindPipeline(s_cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, pso); s_cur_pso = pso; s_cur_topo = VK_PRIMITIVE_TOPOLOGY_MAX_ENUM; }
    const VkPrimitiveTopology topo = topo_vk(r->topology);
    if (s_has_dyn_topo && topo != s_cur_topo) { vkCmdSetPrimitiveTopology(s_cmd, topo); s_cur_topo = topo; }
    VkViewport vp; VkRect2D sc;
    eng_vp_sc(r, scaled, tw, th, &vp, &sc);
    if (!s_cur_vp_valid || memcmp(&vp, &s_cur_vp, sizeof vp) != 0) {
        vkCmdSetViewport(s_cmd, 0, 1, &vp);
        s_cur_vp = vp;
    }
    if (!s_cur_vp_valid || memcmp(&sc, &s_cur_sc, sizeof sc) != 0) {
        vkCmdSetScissor(s_cmd, 0, 1, &sc);
        s_cur_sc = sc;
    }
    if (!s_cur_vp_valid || r->stencil_ref != s_cur_stencil) {
        vkCmdSetStencilReference(s_cmd, VK_STENCIL_FACE_FRONT_AND_BACK, r->stencil_ref);
        s_cur_stencil = r->stencil_ref;
    }
    if (!s_cur_vp_valid || r->s_func_mask != s_cur_s_cmask) {
        vkCmdSetStencilCompareMask(s_cmd, VK_STENCIL_FACE_FRONT_AND_BACK, r->s_func_mask);
        s_cur_s_cmask = r->s_func_mask;
    }
    if (!s_cur_vp_valid || r->s_write_mask != s_cur_s_wmask) {
        vkCmdSetStencilWriteMask(s_cmd, VK_STENCIL_FACE_FRONT_AND_BACK, r->s_write_mask);
        s_cur_s_wmask = r->s_write_mask;
    }
    if (s_has_eds) {
        if (!s_cur_vp_valid || r->eds_cull != s_cur_eds_cull) {
            s_vkCmdSetCullMode(s_cmd, (VkCullModeFlags)r->eds_cull);
            s_cur_eds_cull = r->eds_cull;
        }
        if (!s_cur_vp_valid || r->eds_front != s_cur_eds_front) {
            s_vkCmdSetFrontFace(s_cmd, (VkFrontFace)r->eds_front);
            s_cur_eds_front = r->eds_front;
        }
        if (!s_cur_vp_valid || r->eds_depth_test != s_cur_eds_dtest) {
            s_vkCmdSetDepthTestEnable(s_cmd, r->eds_depth_test ? VK_TRUE : VK_FALSE);
            s_cur_eds_dtest = r->eds_depth_test;
        }
        if (!s_cur_vp_valid || r->eds_depth_write != s_cur_eds_dwrite) {
            s_vkCmdSetDepthWriteEnable(s_cmd, r->eds_depth_write ? VK_TRUE : VK_FALSE);
            s_cur_eds_dwrite = r->eds_depth_write;
        }
        if (!s_cur_vp_valid || r->eds_depth_func != s_cur_eds_dfunc) {
            s_vkCmdSetDepthCompareOp(s_cmd, (VkCompareOp)r->eds_depth_func);
            s_cur_eds_dfunc = r->eds_depth_func;
        }
    }
    if (s_has_depth_bounds && (!s_cur_vp_valid || r->depth_bounds_min != s_cur_db_min || r->depth_bounds_max != s_cur_db_max)) {
        float mn = r->depth_bounds_min, mx = r->depth_bounds_max;
        if (!(mn >= 0.0f)) mn = 0.0f; else if (mn > 1.0f) mn = 1.0f;
        if (!(mx >= 0.0f)) mx = 0.0f; else if (mx > 1.0f) mx = 1.0f;
        vkCmdSetDepthBounds(s_cmd, mn, mx);
        s_cur_db_min = r->depth_bounds_min;
        s_cur_db_max = r->depth_bounds_max;
    }
    s_cur_vp_valid = 1;

    const VkDescriptorSet set = eng_set(&d);
    if (!set) return;
    const u32 dyn[2] = { vs_st ? r->vs_cb_off - vs_st->base : 0u, fs_st ? r->ps_cb_off - fs_st->base : 0u };
    if (set != s_cur_bound_set || dyn[0] != s_cur_dyn0 || dyn[1] != s_cur_dyn1) {
        vkCmdBindDescriptorSets(s_cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, s_pl, 0, 1, &set, 2, dyn);
        s_cur_bound_set = set; s_cur_dyn0 = dyn[0]; s_cur_dyn1 = dyn[1];
    }

    /* Vertices and indices: in a buffer of their own, or staged. */
    VkBuffer vbuf, ibuf; VkDeviceSize voff, ioff;
    if (r->vbuf) { vbuf = ibuf = s_buf[r->vbuf - 1]; voff = r->vb_off; ioff = r->ib_off; }
    else {
        const EngStage* vst = eng_stage_at(r->vb_off);
        const EngStage* ist = r->index_count ? eng_stage_at(r->ib_off) : vst;
        if (!vst || !ist) return;
        vbuf = vst->buf; voff = r->vb_off - vst->base;
        ibuf = ist->buf; ioff = r->ib_off - ist->base;
    }
    if (!vbuf) return;
    if (vbuf != s_cur_vb || voff != s_cur_vb_off) {
        vkCmdBindVertexBuffers(s_cmd, 0, 1, &vbuf, &voff);
        s_cur_vb = vbuf; s_cur_vb_off = voff;
    }
    const u32 marker_seq = ++s_marker_seq;
    {
        EngMarkerRec* mr = &s_marker_ring[marker_seq & (ENG_MARKER_RING - 1)];
        mr->seq = marker_seq;
        mr->pipe_id = r->pipeline;
        mr->vcount = r->vertex_count;
        mr->icount = r->index_count;
        mr->tw = tw;
        mr->th = th;
        mr->rt0 = nrt ? r->rt[0] : 0;
        mr->depth = depth;
        mr->vs_hash = pp->vs_hash;
        mr->ps_hash = pp->ps_hash;
    }
    const int query = r->vis && s_q_used < ENG_QUERIES_PER_SLOT;
    if (query) vkCmdBeginQuery(s_cmd, s_qpool[s_slot], s_q_used, s_query_precise ? VK_QUERY_CONTROL_PRECISE_BIT : 0);
#ifdef VK_AMD_BUFFER_MARKER_EXTENSION_NAME
    if (s_gpu_markers_on && s_vkCmdWriteBufferMarkerAMD && s_marker_buf)
        s_vkCmdWriteBufferMarkerAMD(s_cmd, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, s_marker_buf, 0, marker_seq);
#endif
    if (r->index_count) {
        if (ibuf != s_cur_ib || ioff != s_cur_ib_off) {
            vkCmdBindIndexBuffer(s_cmd, ibuf, ioff, VK_INDEX_TYPE_UINT32);
            s_cur_ib = ibuf; s_cur_ib_off = ioff;
        }
        vkCmdDrawIndexed(s_cmd, r->index_count, 1, 0, 0, 0);
    } else {
        vkCmdDraw(s_cmd, r->vertex_count, 1, 0, 0);
    }
#ifdef VK_AMD_BUFFER_MARKER_EXTENSION_NAME
    if (s_gpu_markers_on && s_vkCmdWriteBufferMarkerAMD && s_marker_buf)
        s_vkCmdWriteBufferMarkerAMD(s_cmd, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, s_marker_buf, 4, marker_seq);
#endif
    if (query) {
        vkCmdEndQuery(s_cmd, s_qpool[s_slot], s_q_used);
        const u32 lg = !ms ? 0u : s_ms_n == 2 ? 1u : s_ms_n == 4 ? 2u : 3u;
        s_q_vis[s_q_used++] = (r->vis - 1) | (scaled ? ENG_Q_SCALED : 0u) | (lg << ENG_Q_MS_SHIFT);
    }
}

/* The next present pass's t1 (an engine object; the null texture otherwise)
 * and its constants at b1 (n of 8 floats; zeros otherwise). */
static u32 s_helper_t1; static int s_helper_cb;
static void eng_helper_t1(u32 handle) { s_helper_t1 = handle; }
static void eng_helper_constants(const float* v, u32 n)
{
    u8* base = s_hdr_cb ? mem_ptr(&s_hdr_cb_mem) : NULL;
    if (!base) return;
    float* dst = (float*)(base + s_slot * 512u);   /* this slot's: its last submit has run */
    memset(dst, 0, 32);
    memcpy(dst, v, (n < 8 ? n : 8) * sizeof(float));
    s_helper_cb = 1;
}

/* A present pass: the whole of `src` through `pso` into `dst` (engine
 * objects; `src` RGBA8), linear sampler. */
static void eng_present_pass(VkPipeline pso, u32 src_h, u32 dst_h)
{
    EngObj* src = eng_owner(src_h); EngObj* dst = eng_obj(dst_h);
    EngObj* t1 = eng_obj(s_helper_t1);
    const int cb = s_helper_cb;
    s_helper_t1 = 0; s_helper_cb = 0;
    if (!src || !dst || !pso) return;
    render_end();
    obj_layout(src, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
    if (t1) obj_layout(t1, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
    obj_layout(dst, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
    const u32 rt[1] = { dst_h };
    render_begin_ex(rt, 1, 0, dst->w, dst->h, 0, 1, 0);
    vkCmdBindPipeline(s_cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, pso);
    s_cur_pso = pso;
    VkViewport vp = { 0.0f, (float)dst->h, (float)dst->w, -(float)dst->h, 0.0f, 1.0f };
    VkRect2D sc = { { 0, 0 }, { dst->w, dst->h } };
    vkCmdSetViewport(s_cmd, 0, 1, &vp);
    vkCmdSetScissor(s_cmd, 0, 1, &sc);
    eng_set_helper_dyn_states();
    s_cur_topo = VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST;
    EngSetDesc d; memset(&d, 0, sizeof d);
    for (u32 u = 0; u < 16; u++) { d.fs_view[u] = null_view(0); d.fs_smp[u] = s_linear_sampler; }
    for (u32 u = 0; u < 4; u++) { d.vs_view[u] = null_view(0); d.vs_smp[u] = s_point_sampler; }
    d.fs_view[0] = eng_obj(src_h) && eng_obj(src_h)->kind == OBJ_VIEW ? eng_obj(src_h)->view : src->view;
    if (t1) d.fs_view[1] = t1->view;
    d.vs_buf = d.fs_buf = s_zero_buf;
    if (cb) d.fs_buf = s_hdr_cb;
    const VkDescriptorSet set = eng_set(&d);
    if (!set) { render_end(); return; }
    const u32 dyn[2] = { 0, cb ? s_slot * 512u : 0u };
    vkCmdBindDescriptorSets(s_cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, s_pl, 0, 1, &set, 2, dyn);
    vkCmdDraw(s_cmd, 3, 1, 0, 0);
    render_end();
}

/* A target for a present pass (RGBA8, or the HDR pass's the swap chain's
 * format), remade when the size or format changes. No guest size: nothing
 * treats it as scaled, and eng_rescale leaves it alone. */
static u32 eng_present_target_fmt(u32* slot, u32 w, u32 h, VkFormat fmt)
{
    EngObj* o = eng_obj(*slot);
    if (o && o->w == w && o->h == h && o->fmt == fmt) return *slot;
    if (o) eng_obj_release(NULL, *slot);
    *slot = eng_image(OBJ_COLOR, fmt, w, h, 1, 1,
                      VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT | VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT);
    o = eng_obj(*slot);
    if (!o) return 0;
    o->gw = o->gh = 0;
    o->view = make_view(o->img, fmt, VK_IMAGE_VIEW_TYPE_2D, VK_IMAGE_ASPECT_COLOR_BIT, 1, 1, k_identity);
    o->att = make_view(o->img, fmt, VK_IMAGE_VIEW_TYPE_2D, VK_IMAGE_ASPECT_COLOR_BIT, 1, 1, k_identity);
    return *slot;
}
static u32 eng_present_target(u32* slot, u32 w, u32 h) { return eng_present_target_fmt(slot, w, h, VK_FORMAT_R8G8B8A8_UNORM); }
static u32 eng_present_target_2slot(u32 slots[2], u32 w, u32 h)
{
    for (int i = 0; i < 2; i++) {
        EngObj* o = eng_obj(slots[i]);
        if (o && o->w == w && o->h == h) return slots[i];
    }
    const int pick = !slots[0] ? 0 : 1;
    const u32 r = eng_present_target(&slots[pick], w, h);
    if (r && pick == 1) {
        const u32 tmp = slots[0]; slots[0] = slots[1]; slots[1] = tmp;
        return slots[0];
    }
    return r;
}

/* The depth resolve passes: the depth plane drawn into a colour snapshot. */
static void eng_encode_depth_resolve(const EngRecord* r)
{
    EngObj* src = eng_owner(r->depth); EngObj* dst = eng_owner(r->resolve_dst);
    const VkPipeline pso = r->resolve_packed ? s_depth_pack_pso : s_depth_pso;
    if (!src || !dst || !pso) return;
    flush_pending_clear(src);
    flush_pending_clear(dst);
    render_end();
    obj_layout(src, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
    obj_layout(dst, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
    const u32 rt[1] = { r->resolve_dst };
    render_begin_ex(rt, 1, 0, dst->w, dst->h, 0, 1, 0);
    vkCmdBindPipeline(s_cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, pso);
    s_cur_pso = pso;
    VkViewport vp = { 0.0f, (float)dst->h, (float)dst->w, -(float)dst->h, 0.0f, 1.0f };
    VkRect2D sc = { { 0, 0 }, { dst->w, dst->h } };
    vkCmdSetViewport(s_cmd, 0, 1, &vp);
    vkCmdSetScissor(s_cmd, 0, 1, &sc);
    eng_set_helper_dyn_states();
    s_cur_topo = VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST;
    EngSetDesc d; memset(&d, 0, sizeof d);
    for (u32 u = 0; u < 16; u++) { d.fs_view[u] = null_view(0); d.fs_smp[u] = s_point_sampler; }
    for (u32 u = 0; u < 4; u++) { d.vs_view[u] = null_view(0); d.vs_smp[u] = s_point_sampler; }
    d.fs_view[0] = src->view;
    d.vs_buf = d.fs_buf = s_zero_buf;
    const VkDescriptorSet set = eng_set(&d);
    if (!set) return;
    const u32 dyn[2] = { 0, 0 };
    vkCmdBindDescriptorSets(s_cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, s_pl, 0, 1, &set, 2, dyn);
    vkCmdDraw(s_cmd, 3, 1, 0, 0);
    render_end();
}

static void eng_encode_records(void)
{
    int last_encoded_color_copy = -1;
    eng_snap_channels_prepare();
    s_in_render = 0; s_cur_pso = VK_NULL_HANDLE; s_cur_set = VK_NULL_HANDLE; s_cur_set_key = 0;
    s_cur_bound_set = VK_NULL_HANDLE; s_cur_vb = VK_NULL_HANDLE; s_cur_ib = VK_NULL_HANDLE;
    s_cur_topo = VK_PRIMITIVE_TOPOLOGY_MAX_ENUM;
    s_pend_clears_n = 0;
    for (u32 i = 0; i < s_clear_new_n; i++) {
        EngObj* o = eng_obj(s_clear_new[i]);
        if (!o || !o->img) continue;
        obj_layout(o, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
        bar_flush();
        if (o->kind == OBJ_DEPTH) {
            const VkClearDepthStencilValue dv = { 0.0f, 0 };
            VkImageSubresourceRange rg = { VK_IMAGE_ASPECT_DEPTH_BIT | VK_IMAGE_ASPECT_STENCIL_BIT, 0, 1, 0, 1 };
            vkCmdClearDepthStencilImage(s_cmd, o->img, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, &dv, 1, &rg);
        } else {
            const VkClearColorValue cv = { { 0.0f, 0.0f, 0.0f, 0.0f } };
            VkImageSubresourceRange rg = { VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1 };
            vkCmdClearColorImage(s_cmd, o->img, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, &cv, 1, &rg);
        }
        s_bar_global = 1;
    }
    s_clear_new_n = 0;
    s_submit_uses_vtex = s_rec_uses_vtex;
    s_rec_uses_vtex = 0;
    const u32 has_uploads = s_rec_uploads;
    s_rec_uploads = 0;
    static u8 s_hoisted_upload[ENG_MAX_RECORDS];
    u32 n_hoisted = 0;
    if (has_uploads && s_rec_count) {
        static int hoist_on = -1;
        if (hoist_on < 0) { const char* e = getenv("RSX_VK_HOIST_UPLOADS"); hoist_on = !(e && e[0] == '0'); }
        if (hoist_on) {
            u8 touched[ENG_MAX_OBJECTS];
            memset(touched, 0, sizeof touched);
            for (u32 i = 0; i < s_rec_count; i++) {
                const EngRecord* r = &s_rec[i];
                s_hoisted_upload[i] = 0;
                if (r->kind == ENG_REC_UPLOAD) {
                    EngObj* o = eng_owner(r->depth);
                    if (o && o >= s_obj && o < s_obj + ENG_MAX_OBJECTS && !touched[(u32)(o - s_obj)]) {
                        s_hoisted_upload[i] = 1;
                        n_hoisted++;
                    }
                    continue;
                }
                #define MARK_OBJ(h) do { EngObj* _mo = eng_owner(h); \
                    if (_mo && _mo >= s_obj && _mo < s_obj + ENG_MAX_OBJECTS) touched[(u32)(_mo - s_obj)] = 1; } while (0)
                switch (r->kind) {
                case ENG_REC_DRAW: {
                    const u32 dnrt = r->nrt <= RSX_BE_MAX_COLOR_TARGETS ? r->nrt : RSX_BE_MAX_COLOR_TARGETS;
                    for (u32 k = 0; k < dnrt; k++) MARK_OBJ(r->rt[k]);
                    MARK_OBJ(r->depth);
                    for (u32 u = 0; u < RSX_BE_MAX_TEXTURES; u++) if (r->tex[u]) MARK_OBJ(r->tex[u]);
                    for (u32 u = 0; u < RSX_BE_MAX_VERTEX_TEXTURES; u++) if (r->vtex[u]) MARK_OBJ(r->vtex[u]);
                    break; }
                case ENG_REC_CLEAR_COLOR:
                    MARK_OBJ(r->rt[0]);
                    break;
                case ENG_REC_CLEAR_DS:
                case ENG_REC_CLEAR_DS_RECT:
                    MARK_OBJ(r->depth);
                    break;
                case ENG_REC_COLOR_COPY:
                case ENG_REC_DEPTH_RESOLVE:
                case ENG_REC_DEPTH_CROP:
                    MARK_OBJ(r->depth);
                    MARK_OBJ(r->resolve_dst);
                    break;
                default: break;
                }
                #undef MARK_OBJ
            }
            if (n_hoisted) {
                for (u32 i = 0; i < s_rec_count; i++) {
                    if (!s_hoisted_upload[i]) continue;
                    EngObj* o = eng_owner(s_rec[i].depth);
                    if (!o) continue;
                    if (o->ms_img) o->ms_stale = 1;
                    obj_layout(o, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
                }
                bar_flush();
                for (u32 i = 0; i < s_rec_count; i++) {
                    if (!s_hoisted_upload[i]) continue;
                    const EngRecord* ur = &s_rec[i];
                    EngObj* o = eng_owner(ur->depth);
                    const EngStage* stage = eng_stage_at(ur->up_off);
                    if (!o || !stage || !stage->buf) continue;
                    VkBufferImageCopy c = {0};
                    c.bufferOffset = ur->up_off - stage->base; c.bufferRowLength = ur->up_row_texels; c.bufferImageHeight = ur->up_rows_texels;
                    c.imageSubresource.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
                    c.imageSubresource.mipLevel = ur->up_mip; c.imageSubresource.baseArrayLayer = ur->up_layer;
                    c.imageSubresource.layerCount = 1;
                    c.imageExtent.width = ur->up_w; c.imageExtent.height = ur->up_h; c.imageExtent.depth = 1;
                    vkCmdCopyBufferToImage(s_cmd, stage->buf, o->img, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, 1, &c);
                }
                for (u32 i = 0; i < s_rec_count; i++) {
                    if (!s_hoisted_upload[i]) continue;
                    EngObj* o = eng_owner(s_rec[i].depth);
                    if (!o || o->kind != OBJ_TEXTURE) continue;
                    obj_layout(o, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
                }
                bar_flush();
            }
        }
    }
    for (u32 i = 0; i < s_rec_count; i++) {
        const EngRecord* r = &s_rec[i];
        eng_snap_channels_note_write(r);
        switch (r->kind) {
        case ENG_REC_DRAW:
            eng_encode_draw(r);
            break;
        case ENG_REC_UPLOAD: {
            if (n_hoisted && s_hoisted_upload[i]) break;
            u32 end = i + 1;
            const u32 batch_cap = (i + 32u < s_rec_count) ? (i + 32u) : s_rec_count;
            while (end < batch_cap && s_rec[end].kind == ENG_REC_UPLOAD &&
                   !(n_hoisted && s_hoisted_upload[end])) end++;
            render_end();
            for (u32 k = i; k < end; k++) {
                EngObj* o = eng_owner(s_rec[k].depth);
                if (!o) continue;
                if (o->pend_clear_color || o->pend_clear_ds) flush_pending_clear(o);
                if (o->ms_img) o->ms_stale = 1;
                obj_layout(o, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
            }
            bar_flush();
            for (u32 k = i; k < end; k++) {
                const EngRecord* ur = &s_rec[k];
                EngObj* o = eng_owner(ur->depth);
                const EngStage* stage = eng_stage_at(ur->up_off);
                if (!o || !stage || !stage->buf) continue;
                VkBufferImageCopy c = {0};
                c.bufferOffset = ur->up_off - stage->base; c.bufferRowLength = ur->up_row_texels; c.bufferImageHeight = ur->up_rows_texels;
                c.imageSubresource.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
                c.imageSubresource.mipLevel = ur->up_mip; c.imageSubresource.baseArrayLayer = ur->up_layer;
                c.imageSubresource.layerCount = 1;
                c.imageExtent.width = ur->up_w; c.imageExtent.height = ur->up_h; c.imageExtent.depth = 1;
                vkCmdCopyBufferToImage(s_cmd, stage->buf, o->img, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, 1, &c);
            }
            for (u32 k = i; k < end; k++) {
                EngObj* o = eng_owner(s_rec[k].depth);
                if (!o || o->kind != OBJ_TEXTURE) continue;
                int more = 0;
                for (u32 m = k + 1; m < end; m++) {
                    if (eng_owner(s_rec[m].depth) == o) { more = 1; break; }
                }
                if (!more) obj_layout(o, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
            }
            s_bar_global = 1;
#ifdef __ANDROID__
            bar_flush();
#endif
            i = end - 1;
            break; }
        case ENG_REC_CLEAR_COLOR: {
            EngObj* o = eng_owner(r->rt[0]);
            if (!o || o->kind == OBJ_DEPTH) break;
            int att = -1;
            if (s_in_render) for (u32 k = 0; k < s_cur_nrt; k++) if (eng_owner(s_cur_rt[k]) == o) att = (int)k;
            VkClearColorValue cv; memcpy(cv.float32, r->clear_rgba, sizeof cv.float32);
            if (att >= 0 && o->w == s_cur_tw && o->h == s_cur_th) {
                VkClearAttachment ca = { VK_IMAGE_ASPECT_COLOR_BIT, (u32)att };
                ca.clearValue.color = cv;
                VkClearRect rc = { { { 0, 0 }, { s_cur_tw, s_cur_th } }, 0, 1 };
                vkCmdClearAttachments(s_cmd, 1, &ca, 1, &rc);
                if (o->ms_img && !s_cur_ms) o->ms_stale = 1;
                break;
            }
            if (att < 0 && !o->ms_img) {
                o->pend_clear_color = 1;
                memcpy(o->pend_rgba, r->clear_rgba, sizeof o->pend_rgba);
                pend_clear_track(o);
                break;
            }
            render_end();
            o->pend_clear_color = 0;
            if (o->ms_img) {   /* the twin too: both cleared */
                img_layout(o->ms_img, &o->ms_layout, VK_IMAGE_ASPECT_COLOR_BIT, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
                bar_flush();
                VkImageSubresourceRange mrg = { VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1 };
                vkCmdClearColorImage(s_cmd, o->ms_img, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, &cv, 1, &mrg);
                o->ms_stale = 0;
            }
            obj_layout(o, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
            bar_flush();
            VkImageSubresourceRange rg = { VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1 };
            vkCmdClearColorImage(s_cmd, o->img, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, &cv, 1, &rg);
            s_bar_global = 1;
            break; }
        case ENG_REC_CLEAR_DS:
        case ENG_REC_CLEAR_DS_RECT: {
            EngObj* z = eng_owner(r->depth);
            if (!z || z->kind != OBJ_DEPTH) break;
            VkImageAspectFlags asp = 0;
            if (r->clear_flags & RSX_BE_CLEAR_DEPTH)   asp |= VK_IMAGE_ASPECT_DEPTH_BIT;
            if (r->clear_flags & RSX_BE_CLEAR_STENCIL) asp |= VK_IMAGE_ASPECT_STENCIL_BIT;
            if (!asp) break;
            if (r->kind == ENG_REC_CLEAR_DS_RECT) flush_pending_clear(z);
            VkClearDepthStencilValue dv = { r->clear_depth, r->clear_stencil };
            if (r->kind == ENG_REC_CLEAR_DS_RECT || (s_in_render && eng_owner(s_cur_depth) == z)) {
                u32 x = 0, y = 0, w = z->w, h = z->h;
                if (r->kind == ENG_REC_CLEAR_DS_RECT) {
                    x = r->clear_rect[0]; y = r->clear_rect[1]; w = r->clear_rect[2]; h = r->clear_rect[3];
                    if (x >= z->w || y >= z->h) break;
                    if (x + w > z->w) w = z->w - x;
                    if (y + h > z->h) h = z->h - y;
                }
                if (!(s_in_render && eng_owner(s_cur_depth) == z)) {
                    render_end();
                    obj_layout(z, VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL);
                    /* With a twin: a pass on the twin, whose end resolves the
                     * clear into the target as well. */
                    const int zms = z->ms_img && !z->ms_stale;
                    if (zms) img_layout(z->ms_img, &z->ms_layout, eng_ms_aspect(z), VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL);
                    render_begin(NULL, 0, r->depth, z->w, z->h, zms);
                    s_cur_pso = VK_NULL_HANDLE;
                }
                if (z->ms_img && !s_cur_ms) z->ms_stale = 1;
                if (x + w > s_cur_tw) w = s_cur_tw > x ? s_cur_tw - x : 0;
                if (y + h > s_cur_th) h = s_cur_th > y ? s_cur_th - y : 0;
                if (!w || !h) break;
                VkClearAttachment ca = { asp, 0 };
                ca.clearValue.depthStencil = dv;
                VkClearRect rc = { { { (int32_t)x, (int32_t)y }, { w, h } }, 0, 1 };
                vkCmdClearAttachments(s_cmd, 1, &ca, 1, &rc);
                break;
            }
            if (!z->ms_img) {
                z->pend_clear_ds |= (u8)(r->clear_flags & (RSX_BE_CLEAR_DEPTH | RSX_BE_CLEAR_STENCIL));
                if (r->clear_flags & RSX_BE_CLEAR_DEPTH)   z->pend_depth   = r->clear_depth;
                if (r->clear_flags & RSX_BE_CLEAR_STENCIL) z->pend_stencil = r->clear_stencil;
                pend_clear_track(z);
                break;
            }
            render_end();
            z->pend_clear_ds = 0;
            obj_layout(z, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
            bar_flush();
            VkImageSubresourceRange rg = { asp, 0, 1, 0, 1 };
            vkCmdClearDepthStencilImage(s_cmd, z->img, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, &dv, 1, &rg);
            if (z->ms_img) {
                img_layout(z->ms_img, &z->ms_layout, eng_ms_aspect(z), VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
                bar_flush();
                vkCmdClearDepthStencilImage(s_cmd, z->ms_img, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, &dv, 1, &rg);
            }
            s_bar_global = 1;
            break; }
        case ENG_REC_COLOR_COPY: {
            EngObj* src = eng_owner(r->depth); EngObj* dst = eng_owner(r->resolve_dst);
            if (!src || !dst) break;
            s_snap_stat.asked++;
            if (eng_snap_channels_can_skip(i, src, dst)) { s_snap_skipped[i] = 1; s_ch_skipped++; s_snap_stat.reused++; break; }
            VkRect2D dirty = { { 0, 0 }, { src->w < dst->w ? src->w : dst->w, src->h < dst->h ? src->h : dst->h } };
            const u64 whole_px = (u64)dirty.extent.width * dirty.extent.height;
            const u32 whole_w = dirty.extent.width, whole_h = dirty.extent.height;
            if (!eng_snap_any_reuse_enabled() || s_ch_valid[(u32)(dst - s_obj)]) eng_snap_copy_rect(i, src, &dirty);
            /* The rectangle is the source's (its scissors): the copy has to
             * fit the snapshot as well, as the whole copy always did. */
            if ((u32)dirty.offset.x >= whole_w || (u32)dirty.offset.y >= whole_h) dirty.extent.width = dirty.extent.height = 0;
            else {
                if ((u32)dirty.offset.x + dirty.extent.width > whole_w) dirty.extent.width = whole_w - (u32)dirty.offset.x;
                if ((u32)dirty.offset.y + dirty.extent.height > whole_h) dirty.extent.height = whole_h - (u32)dirty.offset.y;
            }
            if (!dirty.extent.width || !dirty.extent.height) { eng_snap_channels_mark_copy(src, dst, 0); s_snap_stat.empty++; break; }
            { const u64 px = (u64)dirty.extent.width * dirty.extent.height;
              s_snap_stat.pixels += px; if (px < whole_px) s_snap_stat.part++; else s_snap_stat.whole++; }
            const int had_pend = (src->pend_clear_color || dst->pend_clear_color);
            flush_pending_clear(src);
            flush_pending_clear(dst);
            static int scoped = -1;
            if (scoped < 0) { const char* e = getenv("RSX_SNAPSHOT_SCOPED_BARRIERS"); scoped = e && !strcmp(e, "1"); }
            const int narrow = scoped && !had_pend && s_ms_n <= 1 && !s_hdr_on;
            /* The feedback chain's preceding pass contains exactly one
             * reviewed draw: one colour target, no depth/stencil writes.
             * Its only write is synchronized by src's image barrier.
             * The copy's only write is dst, transitioned before sampling.
             * Keep the general memory barrier for every other case. */
            int only_source = 0;
            if (narrow && i >= 2 && last_encoded_color_copy == (int)i - 2 && s_in_render && s_cur_nrt == 1 &&
                eng_owner(s_cur_rt[0]) == src) {
                const EngRecord* d = &s_rec[i - 1]; const EngRecord* c0 = &s_rec[i - 2];
                if (d->kind == ENG_REC_DRAW && d->pipeline && d->pipeline <= s_pipe_count &&
                    d->nrt == 1 && eng_owner(d->rt[0]) == src &&
                    s_pipe[d->pipeline - 1].snapshot_linear_position &&
                    !s_pipe[d->pipeline - 1].rs.depth_write && !s_pipe[d->pipeline - 1].rs.stencil_enable &&
                    c0->kind == ENG_REC_COLOR_COPY && eng_owner(c0->depth) == src) only_source = 1;
            }
            /* The pass that ends here also stored its depth and stencil
             * (render_begin loads and stores them every pass), and the next
             * loads them: with the general barrier gone, that image gets a
             * dependency of its own. */
            EngObj* pass_depth = only_source ? eng_owner(s_cur_depth) : NULL;
            render_end();
            /* A snapshot still in the copy's layout was written by a copy
             * nothing has read since (its draw was dropped): this copy waits
             * for that one. */
            const int after_copy = dst->layout == VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL;
            obj_layout(src, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL);
            obj_layout(dst, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
            if (had_pend || after_copy) s_bar_global = 1;
            else if (only_source) { s_bar_global = 0; obj_depend(pass_depth); s_snap_stat.narrow++; }
            bar_flush();
            VkImageCopy c = {0};
            c.srcSubresource.aspectMask = c.dstSubresource.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
            c.srcSubresource.layerCount = c.dstSubresource.layerCount = 1;
            c.srcOffset.x = c.dstOffset.x = dirty.offset.x;
            c.srcOffset.y = c.dstOffset.y = dirty.offset.y;
            c.extent.width = dirty.extent.width;
            c.extent.height = dirty.extent.height;
            c.extent.depth = 1;
            vkCmdCopyImage(s_cmd, src->img, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, dst->img, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, 1, &c);
            eng_snap_channels_mark_copy(src, dst, 1);
            last_encoded_color_copy = (int)i;
            s_bar_global = narrow ? 0 : 1;
            break; }
        case ENG_REC_DEPTH_RESOLVE:
            eng_encode_depth_resolve(r);
            break;
        case ENG_REC_DEPTH_CROP: {
            EngObj* src = eng_owner(r->depth); EngObj* dst = eng_owner(r->resolve_dst);
            if (!src || !dst || !src->img || !dst->img) break;
            flush_pending_clear(src);
            flush_pending_clear(dst);
            render_end();
            obj_layout(src, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL);
            obj_layout(dst, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
            bar_flush();
            VkImageCopy c = {0};
            c.srcSubresource.aspectMask = c.dstSubresource.aspectMask = VK_IMAGE_ASPECT_DEPTH_BIT | VK_IMAGE_ASPECT_STENCIL_BIT;
            c.srcSubresource.layerCount = c.dstSubresource.layerCount = 1;
            c.extent.width = dst->w < src->w ? dst->w : src->w;
            c.extent.height = dst->h < src->h ? dst->h : src->h;
            c.extent.depth = 1;
            vkCmdCopyImage(s_cmd, src->img, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                           dst->img, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, 1, &c);
            s_bar_global = 1;
            break; }
        }
    }
    flush_all_pending_clears();
    render_end();
    bar_flush();
    eng_snap_channels_finish();
}

/* ---- submit ------------------------------------------------------------------------- */

#ifdef __ANDROID__
static _Atomic u32 s_hud_fps_x10 = 0;
static _Atomic u32 s_hud_gpu_x10 = 0;
#endif

static const char* eng_pso_cache_path(char* buf, size_t cap)
{
    const char* raw = getenv("PS3RECOMP_VK_PIPELINE_CACHE");
    if (!raw || !*raw) return NULL;
    const int add_eds = s_has_eds && strstr(raw, "_eds1") == NULL;
    const int add_gpl = s_has_gpl && strstr(raw, "_gpl") == NULL;
    if (!add_eds && !add_gpl) return raw;
    char sfx[16] = "";
    if (add_eds) strcat(sfx, "_eds1");
    if (add_gpl) strcat(sfx, "_gpl");
    const size_t len = strlen(raw);
    const size_t slen = strlen(sfx);
    if (len + slen + 1u > cap) return raw;
    if (len > 4u && strcmp(raw + len - 4u, ".bin") == 0) {
        memcpy(buf, raw, len - 4u);
        memcpy(buf + len - 4u, sfx, slen);
        memcpy(buf + len - 4u + slen, ".bin", 5u);
    } else {
        snprintf(buf, cap, "%s%s", raw, sfx);
    }
    return buf;
}

static void eng_pso_cache_init(void)
{
    s_pso_cache = VK_NULL_HANDLE;
    s_pso_built_since_save = 0;
    s_pso_last_save_ms = 0;
    char pc_buf[512];
    const char* path = eng_pso_cache_path(pc_buf, sizeof pc_buf);
    void* blob = NULL;
    size_t blob_sz = 0;
    if (path && *path) {
        FILE* f = fopen(path, "rb");
        if (f) {
            if (fseek(f, 0, SEEK_END) == 0) {
                long sz = ftell(f);
                if (sz > 16 && sz <= (64L * 1024L * 1024L) && fseek(f, 0, SEEK_SET) == 0) {
                    blob = malloc((size_t)sz);
                    if (blob && fread(blob, 1, (size_t)sz, f) == (size_t)sz) {
                        blob_sz = (size_t)sz;
                    } else {
                        free(blob); blob = NULL; blob_sz = 0;
                    }
                }
            }
            fclose(f);
        }
    }
    VkPipelineCacheCreateInfo pci = { VK_STRUCTURE_TYPE_PIPELINE_CACHE_CREATE_INFO };
    pci.initialDataSize = blob_sz;
    pci.pInitialData = blob;
    VkResult r = vkCreatePipelineCache(s_dev, &pci, NULL, &s_pso_cache);
    if (r != VK_SUCCESS && blob) {
        free(blob); blob = NULL; blob_sz = 0;
        pci.initialDataSize = 0; pci.pInitialData = NULL;
        r = vkCreatePipelineCache(s_dev, &pci, NULL, &s_pso_cache);
    }
    if (blob) free(blob);
    if (r == VK_SUCCESS) {
        fprintf(stderr, "[rsx engine/vulkan] pipeline cache ready (%zu bytes loaded from %s)\n",
                blob_sz, (path && *path) ? path : "(memory)");
#ifdef __ANDROID__
        if (dod3_boot_set_stage) {
            char detail[144];
            if (blob_sz > 0) {
                snprintf(detail, sizeof detail, "%.72s · %.1f MB", s_props.deviceName, (double)blob_sz / (1024.0 * 1024.0));
            } else {
                snprintf(detail, sizeof detail, "%.72s · Nueva caché", s_props.deviceName);
            }
            dod3_boot_set_stage(85, detail);
        }
#endif
    } else {
        s_pso_cache = VK_NULL_HANDLE;
        fprintf(stderr, "[rsx engine/vulkan] vkCreatePipelineCache failed (%d)\n", (int)r);
    }
}

#ifdef __ANDROID__
typedef struct {
    char* path;
} EngPsoSaveJob;

static int s_pso_save_busy = 0;

static void* eng_pso_save_thread(void* arg)
{
    EngPsoSaveJob* job = (EngPsoSaveJob*)arg;
    if (job && job->path && s_dev && s_pso_cache) {
        size_t sz = 0;
        void* buf = NULL;
        VkResult cache_r = VK_ERROR_INITIALIZATION_FAILED;
        AcquireSRWLockShared(&s_pso_lock);
        if (vkGetPipelineCacheData(s_dev, s_pso_cache, &sz, NULL) == VK_SUCCESS && sz > 0) {
            buf = malloc(sz);
            if (buf) cache_r = vkGetPipelineCacheData(s_dev, s_pso_cache, &sz, buf);
        }
        ReleaseSRWLockShared(&s_pso_lock);
        if (cache_r == VK_SUCCESS && buf && sz > 0) {
            size_t plen = strlen(job->path);
            char* tmp = (char*)malloc(plen + 8);
            if (tmp) {
                snprintf(tmp, plen + 8, "%s.tmp", job->path);
                FILE* f = fopen(tmp, "wb");
                if (f) {
                    const size_t wr = fwrite(buf, 1, sz, f);
                    fflush(f);
                    fclose(f);
                    if (wr == sz && rename(tmp, job->path) == 0) {
                        fprintf(stderr, "[rsx engine/vulkan] pipeline cache saved (%zu bytes -> %s, async)\n",
                                sz, job->path);
                    } else {
                        remove(tmp);
                    }
                }
                free(tmp);
            }
        }
        free(buf);
    }
    if (job) {
        free(job->path);
        free(job);
    }
    __atomic_store_n(&s_pso_save_busy, 0, __ATOMIC_RELEASE);
    return NULL;
}
#endif

static void eng_pso_cache_save(int force)
{
    if (!s_dev || !s_pso_cache || !__atomic_load_n(&s_pso_built_since_save, __ATOMIC_RELAXED)) return;
    char pc_buf[512];
    const char* path = eng_pso_cache_path(pc_buf, sizeof pc_buf);
    if (!path || !*path) return;
    const ULONGLONG now_ms = GetTickCount64();
#ifdef __ANDROID__
    if (!force && ((s_pso_last_save_ms && (now_ms - s_pso_last_save_ms) < 45000ull) ||
                   __atomic_load_n(&s_pso_built_since_save, __ATOMIC_RELAXED) < 24)) return;
    if (!force && __atomic_exchange_n(&s_pso_save_busy, 1, __ATOMIC_ACQ_REL) != 0) return;
    if (force) {
        for (int w = 0; w < 100 && __atomic_load_n(&s_pso_save_busy, __ATOMIC_ACQUIRE) != 0; w++) {
            usleep(10000);
        }
    } else {
        EngPsoSaveJob* job = (EngPsoSaveJob*)malloc(sizeof *job);
        char* path_copy = _strdup(path);
        if (job && path_copy) {
            job->path = path_copy;
            pthread_attr_t at;
            pthread_attr_init(&at);
            pthread_attr_setdetachstate(&at, PTHREAD_CREATE_DETACHED);
            pthread_t th;
            int rc = pthread_create(&th, &at, eng_pso_save_thread, job);
            pthread_attr_destroy(&at);
            if (rc == 0) {
                __atomic_store_n(&s_pso_built_since_save, 0, __ATOMIC_RELAXED);
                s_pso_last_save_ms = now_ms;
                return;
            }
        }
        free(path_copy);
        free(job);
        __atomic_store_n(&s_pso_save_busy, 0, __ATOMIC_RELEASE);
        return;
    }
#else
    if (!force && ((s_pso_last_save_ms && (now_ms - s_pso_last_save_ms) < 30000ull) ||
                   __atomic_load_n(&s_pso_built_since_save, __ATOMIC_RELAXED) < 4)) return;
#endif
    size_t sz = 0;
    void* buf = NULL;
    VkResult cache_r = VK_ERROR_INITIALIZATION_FAILED;
    AcquireSRWLockShared(&s_pso_lock);
    if (vkGetPipelineCacheData(s_dev, s_pso_cache, &sz, NULL) == VK_SUCCESS && sz > 0) {
        buf = malloc(sz);
        if (buf) {
            cache_r = vkGetPipelineCacheData(s_dev, s_pso_cache, &sz, buf);
        }
    }
    ReleaseSRWLockShared(&s_pso_lock);
    if (cache_r != VK_SUCCESS || !buf || sz == 0) {
        free(buf);
        return;
    }
    if (sz > 0) {
        size_t plen = strlen(path);
        char* tmp = (char*)malloc(plen + 8);
        if (tmp) {
            snprintf(tmp, plen + 8, "%s.tmp", path);
            FILE* f = fopen(tmp, "wb");
            if (f) {
                const size_t wr = fwrite(buf, 1, sz, f);
                fclose(f);
                if (wr == sz) {
                    rename(tmp, path);
                    s_pso_built_since_save = 0;
                    s_pso_last_save_ms = now_ms;
                    fprintf(stderr, "[rsx engine/vulkan] pipeline cache saved (%zu bytes -> %s)\n", sz, path);
                } else {
                    remove(tmp);
                }
            }
            free(tmp);
        }
    }
#ifdef __ANDROID__
    else if (!force) {
        __atomic_store_n(&s_pso_save_busy, 0, __ATOMIC_RELEASE);
    }
#endif
    free(buf);
}

static int s_gpu_hang_dumped = 0;

void rsx_vulkan_dump_gpu_hang(const char* reason)
{
    if (__atomic_exchange_n(&s_gpu_hang_dumped, 1, __ATOMIC_ACQ_REL)) return;
    const u32 begun = s_marker_map ? s_marker_map[0] : 0u;
    const u32 ended = s_marker_map ? s_marker_map[1] : 0u;
    const char* base = getenv("DOD3_INSTALL_BASE");
    if (!base || !*base) base = "/sdcard/Drakengard3";
    char path[512];
    snprintf(path, sizeof path, "%s/logs/gpu_hang.txt", base);
    FILE* f = fopen(path, "w");
    const u32 cur = s_marker_seq;
    fprintf(stderr, "[rsx engine/vulkan] GPU hang/lost (%s): dev=%s drv_id=%u seq=%u amd_markers(begun=%u ended=%u)\n",
            reason ? reason : "unknown", s_props.deviceName, s_driver_id, cur, begun, ended);
    if (f) {
        fprintf(f, "reason=%s\ndevice=%s\nvendor=0x%04X driverVersion=0x%08X driverID=%u turnip=%d\n",
                reason ? reason : "unknown", s_props.deviceName,
                (unsigned)s_props.vendorID, (unsigned)s_props.driverVersion, s_driver_id, s_is_turnip);
        fprintf(f, "marker_seq=%u amd_begun=%u amd_ended=%u vk_stage=%d submit_seq=%u\n\nLast draws (newest last):\n",
                cur, begun, ended, VK_STAGE_GET(), s_submit_seq);
    }
    const u32 count = cur < 24u ? cur : 24u;
    for (u32 back = count; back > 0; back--) {
        const u32 s = cur - back + 1u;
        const EngMarkerRec* mr = &s_marker_ring[s & (ENG_MARKER_RING - 1)];
        if (mr->seq != s) continue;
        if (back <= 4u) {
            fprintf(stderr, "[rsx-marker] seq=%u pipe=%u %ux%u v=%u i=%u rt0=%u z=%u vs=%016llx ps=%016llx\n",
                    mr->seq, mr->pipe_id, mr->tw, mr->th, mr->vcount, mr->icount,
                    mr->rt0, mr->depth, (unsigned long long)mr->vs_hash, (unsigned long long)mr->ps_hash);
        }
        if (f) {
            fprintf(f, "seq=%u pipe=%u %ux%u v=%u i=%u rt0=%u z=%u vs=%016llx ps=%016llx\n",
                    mr->seq, mr->pipe_id, mr->tw, mr->th, mr->vcount, mr->icount,
                    mr->rt0, mr->depth, (unsigned long long)mr->vs_hash, (unsigned long long)mr->ps_hash);
        }
    }
    if (f) fclose(f);
    fflush(stderr);
}

static void eng_handle_device_lost(const char* where)
{
    s_ready = 0;
    rsx_vulkan_dump_gpu_hang(where);
#ifdef __ANDROID__
    if (dod3_android_on_gpu_lost) dod3_android_on_gpu_lost(where);
#endif
}

static void eng_poll_gpu_profile_slot(u32 slot)
{
    if (!s_gpu_profile_on || !s_t_armed[slot] || !s_tpool[slot] || !vkGetQueryPoolResults) return;
    s_t_armed[slot] = 0;
    u64 ts[2] = { 0, 0 };
    if (vkGetQueryPoolResults(s_dev, s_tpool[slot], 0, 2, sizeof ts, ts, sizeof(u64),
                              VK_QUERY_RESULT_64_BIT) != VK_SUCCESS)
        return;
    if (ts[1] <= ts[0] || s_props.limits.timestampPeriod <= 0.0f) return;
    const double dt_ns = (double)(ts[1] - ts[0]) * (double)s_props.limits.timestampPeriod;
    if (dt_ns > 0.0 && dt_ns < 5e8) {
        const u64 ns = (u64)dt_ns;
        s_t_accum_ns += ns;
        if (ns > s_t_max_ns) s_t_max_ns = ns;
        s_t_frames++;
        const ULONGLONG now_ms = GetTickCount64();
        if (!s_t_rep_ms) s_t_rep_ms = now_ms;
        else if (now_ms - s_t_rep_ms >= 5000ull && s_t_frames > 0) {
            const double mean_ms = ((double)s_t_accum_ns / (double)s_t_frames) * 1e-6;
            const double max_ms = (double)s_t_max_ns * 1e-6;
            fprintf(stderr, "[gpu-profile] gpu_mean=%.2f ms gpu_max=%.2f ms (%u submits/5s)\n",
                    mean_ms, max_ms, s_t_frames);
            s_t_accum_ns = 0; s_t_max_ns = 0; s_t_frames = 0; s_t_rep_ms = now_ms;
        }
    }
}

static void eng_poll_submits(void)
{
    for (;;) {
        EngSubmit* s = NULL;
        for (int i = 0; i < ENG_MAX_SUBMITS; i++)
            if (s_sub[i].live && (!s || s_sub[i].fence < s->fence)) s = &s_sub[i];
        if (!s || !fence_done(s->fence)) break;
        if (s->q_count) {
            const u64* p = s_qmap[s->q_slot];
            for (u32 k = 0; k < s->q_count; k++)
                s_vis_count[s->q_vis[k] & ENG_Q_INDEX] += eng_q_count(s->q_vis[k], p[k]);
        }
        for (u32 k = 0; k < s->n_reports; k++)
            rsx_draw_engine_query_result(s->reports[k].index, s_vis_count[s->reports[k].slot]);
        free(s->q_vis); free(s->reports);
        memset(s, 0, sizeof *s);
    }
}

static int eng_swapchain_create(void);
static void eng_dump_frame(u32 surface);

#ifdef __ANDROID__
static void eng_destroy_swap_views(void)
{
    for (u32 i = 0; i < 8; i++) {
        if (s_swap_view[i]) {
            eng_fb_invalidate_view(s_swap_view[i]);
            vkDestroyImageView(s_dev, s_swap_view[i], NULL);
            s_swap_view[i] = VK_NULL_HANDLE;
        }
    }
}
static void eng_android_drop_surface(void)
{
    if (s_dev && (s_swap || s_surface)) {
        fence_wait(s_fence_value);
        eng_destroy_swap_views();
        if (s_swap) { vkDestroySwapchainKHR(s_dev, s_swap, NULL); s_swap = VK_NULL_HANDLE; }
        if (s_surface) { vkDestroySurfaceKHR(s_inst, s_surface, NULL); s_surface = VK_NULL_HANDLE; }
    }
    atomic_store_explicit(&s_android_surface_dirty, 1, memory_order_release);
}
static int eng_android_create_surface(SDL_Window* win, VkInstance inst, VkSurfaceKHR* out)
{
    if (!win || !inst || !out || !vkCreateAndroidSurfaceKHR) {
        fprintf(stderr, "[RSX vulkan] android_surface: bad arg win=%p inst=%p fn=%p\n",
                (void*)win, (void*)inst, (void*)vkCreateAndroidSurfaceKHR);
        return 0;
    }
    SDL_SysWMinfo wm;
    SDL_VERSION(&wm.version);
    if (!SDL_GetWindowWMInfo(win, &wm)) {
        fprintf(stderr, "[RSX vulkan] SDL_GetWindowWMInfo failed: %s\n", SDL_GetError());
        return 0;
    }
    if (!wm.info.android.window) {
        fprintf(stderr, "[RSX vulkan] SDL_GetWindowWMInfo: null ANativeWindow (subsys=%d)\n", (int)wm.subsystem);
        return 0;
    }
    VkAndroidSurfaceCreateInfoKHR sci = { VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR };
    sci.window = wm.info.android.window;
    VkResult r = vkCreateAndroidSurfaceKHR(inst, &sci, NULL, out);
    if (r != VK_SUCCESS) {
        fprintf(stderr, "[RSX vulkan] vkCreateAndroidSurfaceKHR failed: %d\n", (int)r);
        *out = VK_NULL_HANDLE;
        return 0;
    }
    return 1;
}
#endif

static u32 s_q_max_used[ENG_FRAMES];
static u8  s_q_inited[ENG_FRAMES];

static VkPipeline eng_swap_pso(VkFormat fmt)
{
    static VkFormat built;
    if (s_swap_pso && built == fmt) return s_swap_pso;
    if (s_swap_pso) { vkDestroyPipeline(s_dev, s_swap_pso, NULL); s_swap_pso = VK_NULL_HANDLE; }
    built = fmt;
    if (s_helper_ps_swap) s_swap_pso = eng_helper_pso(s_helper_ps_swap, fmt, VK_SAMPLE_COUNT_1_BIT);
    return s_swap_pso;
}

static VkPipeline eng_swap_rcas_pso(VkFormat fmt)
{
    static VkFormat built;
    if (s_swap_rcas_pso && built == fmt) return s_swap_rcas_pso;
    if (s_swap_rcas_pso) { vkDestroyPipeline(s_dev, s_swap_rcas_pso, NULL); s_swap_rcas_pso = VK_NULL_HANDLE; }
    built = fmt;
    if (s_helper_ps_swap_rcas) s_swap_rcas_pso = eng_helper_pso(s_helper_ps_swap_rcas, fmt, VK_SAMPLE_COUNT_1_BIT);
    return s_swap_rcas_pso;
}

static void eng_swap_present_pass(u32 shown_h, u32 img_index, const float lvp[4], const int lrect[4], int part, float rcas_scale)
{
    EngObj* src = eng_owner(shown_h);
    const VkPipeline pso = (rcas_scale >= 0.0f) ? eng_swap_rcas_pso(s_swap_fmt) : eng_swap_pso(s_swap_fmt);
    if (!src || !pso || !s_swap_view[img_index]) return;
    render_end();
    obj_layout(src, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);

    const float u0 = (float)(lrect[0] - lvp[0]) / lvp[2];
    const float v0 = (float)(lrect[1] - lvp[1]) / lvp[3];
    const float du = (float)lrect[2] / lvp[2];
    const float dv = (float)lrect[3] / lvp[3];
    const u32 lw = s_swap_log_ext.width ? s_swap_log_ext.width : s_swap_ext.width;
    const u32 lh = s_swap_log_ext.height ? s_swap_log_ext.height : s_swap_ext.height;
    int px = lrect[0], py = lrect[1], pw = lrect[2], ph = lrect[3];
    float k[8] = { u0, du, 0.0f, (rcas_scale >= 0.0f) ? rcas_scale : 0.0f, v0, 0.0f, dv, 0.0f };
    if (s_swap_transform == VK_SURFACE_TRANSFORM_ROTATE_90_BIT_KHR) {
        px = (int)lh - (lrect[1] + lrect[3]); py = lrect[0]; pw = lrect[3]; ph = lrect[2];
        k[0] = u0;      k[1] = 0.0f; k[2] = du;
        k[4] = v0 + dv; k[5] = -dv;  k[6] = 0.0f;
    } else if (s_swap_transform == VK_SURFACE_TRANSFORM_ROTATE_180_BIT_KHR) {
        px = (int)lw - (lrect[0] + lrect[2]); py = (int)lh - (lrect[1] + lrect[3]);
        k[0] = u0 + du; k[1] = -du;  k[2] = 0.0f;
        k[4] = v0 + dv; k[5] = 0.0f; k[6] = -dv;
    } else if (s_swap_transform == VK_SURFACE_TRANSFORM_ROTATE_270_BIT_KHR) {
        px = lrect[1]; py = (int)lw - (lrect[0] + lrect[2]); pw = lrect[3]; ph = lrect[2];
        k[0] = u0 + du; k[1] = 0.0f; k[2] = -du;
        k[4] = v0;      k[5] = dv;   k[6] = 0.0f;
    }
    if (px < 0) { pw += px; px = 0; }
    if (py < 0) { ph += py; py = 0; }
    if (px + pw > (int)s_swap_ext.width)  pw = (int)s_swap_ext.width - px;
    if (py + ph > (int)s_swap_ext.height) ph = (int)s_swap_ext.height - py;
    if (pw < 1) pw = 1;
    if (ph < 1) ph = 1;
    if (s_hdr_cb) {
        u8* base = mem_ptr(&s_hdr_cb_mem);
        memcpy(base + s_slot * 512u + 256u, k, sizeof k);
    }

    if (s_has_dyn_rendering) {
        VkImageLayout sl = VK_IMAGE_LAYOUT_UNDEFINED;
        img_layout(s_swap_img[img_index], &sl, VK_IMAGE_ASPECT_COLOR_BIT, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL);
        bar_flush();
        VkRenderingAttachmentInfo ca = { VK_STRUCTURE_TYPE_RENDERING_ATTACHMENT_INFO };
        ca.imageView = s_swap_view[img_index];
        ca.imageLayout = VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;
        ca.loadOp = part ? VK_ATTACHMENT_LOAD_OP_CLEAR : VK_ATTACHMENT_LOAD_OP_DONT_CARE;
        ca.storeOp = VK_ATTACHMENT_STORE_OP_STORE;
        ca.clearValue.color.float32[3] = 1.0f;
        VkRenderingInfo ri = { VK_STRUCTURE_TYPE_RENDERING_INFO };
        ri.renderArea.extent = s_swap_ext; ri.layerCount = 1;
        ri.colorAttachmentCount = 1; ri.pColorAttachments = &ca;
        vkCmdBeginRendering(s_cmd, &ri);
    } else {
        bar_flush();
        VkRenderPass rp = eng_swap_renderpass(s_swap_fmt, part);
        VkFramebuffer fb = eng_get_framebuffer(rp, s_swap_ext.width, s_swap_ext.height, 1, &s_swap_view[img_index]);
        VkRenderPassBeginInfo rbi = { VK_STRUCTURE_TYPE_RENDER_PASS_BEGIN_INFO };
        rbi.renderPass = rp; rbi.framebuffer = fb;
        rbi.renderArea.extent = s_swap_ext;
        VkClearValue cv = {0}; cv.color.float32[3] = 1.0f;
        rbi.clearValueCount = part ? 1 : 0; rbi.pClearValues = part ? &cv : NULL;
        vkCmdBeginRenderPass(s_cmd, &rbi, VK_SUBPASS_CONTENTS_INLINE);
    }

    vkCmdBindPipeline(s_cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, pso);
    VkViewport vp = { (float)px, (float)(py + ph), (float)pw, -(float)ph, 0.0f, 1.0f };
    VkRect2D sc = { { px, py }, { (u32)pw, (u32)ph } };
    vkCmdSetViewport(s_cmd, 0, 1, &vp);
    vkCmdSetScissor(s_cmd, 0, 1, &sc);
    eng_set_helper_dyn_states();

    EngSetDesc d; memset(&d, 0, sizeof d);
    for (u32 u = 0; u < 16; u++) { d.fs_view[u] = null_view(0); d.fs_smp[u] = s_linear_sampler; }
    for (u32 u = 0; u < 4; u++)  { d.vs_view[u] = null_view(0); d.vs_smp[u] = s_point_sampler; }
    d.fs_view[0] = (eng_obj(shown_h) && eng_obj(shown_h)->kind == OBJ_VIEW) ? eng_obj(shown_h)->view : src->view;
    d.vs_buf = s_zero_buf;
    d.fs_buf = s_hdr_cb ? s_hdr_cb : s_zero_buf;
    const VkDescriptorSet set = eng_set(&d);
    if (set) {
        const u32 dyn[2] = { 0, s_hdr_cb ? (s_slot * 512u + 256u) : 0u };
        vkCmdBindDescriptorSets(s_cmd, VK_PIPELINE_BIND_POINT_GRAPHICS, s_pl, 0, 1, &set, 2, dyn);
        vkCmdDraw(s_cmd, 3, 1, 0, 0);
    }

    if (s_has_dyn_rendering) {
        vkCmdEndRendering(s_cmd);
        VkImageLayout sl = VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;
        img_layout(s_swap_img[img_index], &sl, VK_IMAGE_ASPECT_COLOR_BIT, VK_IMAGE_LAYOUT_PRESENT_SRC_KHR);
        bar_flush();
    } else {
        vkCmdEndRenderPass(s_cmd);
    }
    s_in_render = 0;
    s_cur_pso = VK_NULL_HANDLE; s_cur_bound_set = VK_NULL_HANDLE;
    s_cur_vb = VK_NULL_HANDLE; s_cur_ib = VK_NULL_HANDLE;
    s_cur_topo = VK_PRIMITIVE_TOPOLOGY_MAX_ENUM; s_cur_vp_valid = 0;
    s_bar_global = 1;
}

static void eng_submit(u32 present_surface, int wait)
{
    if (!s_walker_tid) s_walker_tid = GetCurrentThreadId();
    if (!s_ready) { s_rec_count = 0; eng_stage_submitted(0); s_vis_npending = 0; return; }
    if (!s_rec_count && !present_surface) return;
    if (present_surface) eng_snap_stats_frame();
#ifdef __ANDROID__
    struct timespec _pt0, _pt1, _pt2, _pt4;
    clock_gettime(CLOCK_MONOTONIC, &_pt0);
    const u32 _recs = s_rec_count;
#endif
    eng_poll_submits();

    s_slot = s_submit_seq % ENG_FRAMES;
    VK_STAGE_SET(1);
    if (!fence_wait_slot(s_slot) || !s_ready) {
        s_rec_count = 0; eng_stage_submitted(0); s_vis_npending = 0;
        return;
    }
    eng_poll_gpu_profile_slot(s_slot);
    eng_poll_submits();   /* the slot's query results are read before its pool is reset */
    eng_fb_drain_slot(s_slot);
    vkResetCommandPool(s_dev, s_pool[s_slot], 0);
    if (s_dpool_gen[s_slot] != s_desc_inval_gen || s_dpool_used[s_slot] >= ENG_SETS_PER_SLOT / 2u) {
        vkResetDescriptorPool(s_dev, s_dpool[s_slot], 0);
        s_dpool_gen[s_slot] = s_desc_inval_gen;
        s_dpool_used[s_slot] = 0;
        if (!++s_set_gen[s_slot]) {
            memset(s_set_cache[s_slot], 0, sizeof s_set_cache[s_slot]);
            s_set_gen[s_slot] = 1;
        }
    }
    s_cur_set = VK_NULL_HANDLE; s_cur_set_key = 0;
    s_cmd = s_cmdbuf[s_slot];
    VkCommandBufferBeginInfo bi = { VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO };
    bi.flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
    vkBeginCommandBuffer(s_cmd, &bi);
    if (s_gpu_profile_on && s_tpool[s_slot] && vkCmdWriteTimestamp) {
        vkCmdResetQueryPool(s_cmd, s_tpool[s_slot], 0, 2);
        vkCmdWriteTimestamp(s_cmd, VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, s_tpool[s_slot], 0);
    }
    if (!s_q_inited[s_slot]) {
        vkCmdResetQueryPool(s_cmd, s_qpool[s_slot], 0, ENG_QUERIES_PER_SLOT);
        s_q_inited[s_slot] = 1;
    } else if (s_q_max_used[s_slot] > 0) {
        vkCmdResetQueryPool(s_cmd, s_qpool[s_slot], 0, s_q_max_used[s_slot]);
    }
    s_q_used = 0;

    VK_STAGE_SET(2);
    eng_encode_records();
    s_q_max_used[s_slot] = s_q_used;
#ifdef __ANDROID__
    clock_gettime(CLOCK_MONOTONIC, &_pt1);
#endif

    /* Query results into the slot's readback buffer. */
    if (s_q_used) {
        vkCmdCopyQueryPoolResults(s_cmd, s_qpool[s_slot], 0, s_q_used, s_qbuf[s_slot], 0, 8,
                                  VK_QUERY_RESULT_64_BIT | VK_QUERY_RESULT_WAIT_BIT);
    }

    /* Present: the surface blitted to the swap chain image. */
    u32 img_index = 0; int presenting = 0;
#ifdef __ANDROID__
    if (present_surface && !s_headless) {
        VK_STAGE_SET(3);
        atomic_store_explicit(&s_android_in_present, 1, memory_order_release);
        if (atomic_load_explicit(&s_android_bg, memory_order_acquire)) {
            if (s_swap || s_surface) eng_android_drop_surface();
        } else if ((atomic_load_explicit(&s_android_surface_dirty, memory_order_acquire) || !s_surface || !s_swap)
                   && s_hwnd && s_inst && GetTickCount64() >= s_android_swap_retry_ms) {
            VK_STAGE_SET(6);
            eng_android_drop_surface();
            if (eng_android_create_surface(s_hwnd, s_inst, &s_surface) && eng_swapchain_create() == 0) {
                atomic_store_explicit(&s_android_surface_dirty, 0, memory_order_release);
                atomic_store_explicit(&s_android_swapchain_dirty, 0, memory_order_release);
                s_android_swap_retry_ms = 0;
                if (atomic_exchange_explicit(&s_fg_turbo_pending, 0, memory_order_acq_rel) &&
                    dod3_android_on_foreground) {
                    dod3_android_on_foreground();
                }
            } else {
                eng_android_drop_surface();
                s_android_swap_retry_ms = GetTickCount64() + 100ull;
            }
        } else if (s_swap && atomic_exchange_explicit(&s_android_swapchain_dirty, 0, memory_order_acq_rel)) {
            VK_STAGE_SET(6);
            fence_wait(s_fence_value);
            if (eng_swapchain_create() != 0) {
                eng_android_drop_surface();
                s_android_swap_retry_ms = GetTickCount64() + 100ull;
            } else {
                s_android_swap_retry_ms = 0;
            }
        }
    }
    if (present_surface && !s_headless && s_swap && !atomic_load_explicit(&s_android_bg, memory_order_acquire)) {
        if (atomic_exchange_explicit(&s_fg_turbo_pending, 0, memory_order_acq_rel) &&
            dod3_android_on_foreground) {
            dod3_android_on_foreground();
        }
#else
    if (present_surface && !s_headless && s_swap) {
#endif
        EngObj* src = eng_owner(present_surface);
        if (src) {
            VK_STAGE_SET(3);
            VkResult ar = vkAcquireNextImageKHR(s_dev, s_swap, 2000000000ull, s_sem_acq[s_slot], VK_NULL_HANDLE, &img_index);
            if (ar == VK_ERROR_OUT_OF_DATE_KHR) {
                static int ood_n = 0;
                if (ood_n < 16 && ++ood_n)
                    fprintf(stderr, "[rsx engine/vulkan] acquire: VK_ERROR_OUT_OF_DATE_KHR\n");
#ifdef __ANDROID__
            } else if (ar == VK_ERROR_SURFACE_LOST_KHR) {
                static int sl_n = 0;
                if (sl_n < 16 && ++sl_n)
                    fprintf(stderr, "[rsx engine/vulkan] acquire: VK_ERROR_SURFACE_LOST_KHR\n");
                eng_android_drop_surface();
            } else if (ar == VK_TIMEOUT) {
                static int to_n = 0;
                if (to_n < 16 && ++to_n)
                    fprintf(stderr, "[rsx engine/vulkan] acquire: VK_TIMEOUT\n");
#endif
            } else if (ar == VK_ERROR_DEVICE_LOST) {
                fprintf(stderr, "[rsx engine/vulkan] acquire: VK_ERROR_DEVICE_LOST\n");
                eng_handle_device_lost("acquire");
            } else if (ar == VK_SUCCESS || ar == VK_SUBOPTIMAL_KHR) {
                presenting = 1;
                /* RSX_AA=fxaa first, at the frame's size; then, scaling
                 * down, the area-filtered pass at the window's size
                 * (rsx_present_passes.h), so the blit is 1:1. */
                u32 shown = present_surface;
                if (rsx_aa_mode() == 1 && s_fxaa_pso) {
                    const u32 aa = eng_present_target(&s_aa_obj, src->w, src->h);
                    if (aa) { eng_present_pass(s_fxaa_pso, shown, aa); shown = aa; }
                }
                /* Where the frame goes (rsx_present_layout): the whole of it
                 * at lvp's size, the part in lrect shown. Scaling down, the
                 * area-filtered pass makes it at that size first. */
                float lvp[4]; int lrect[4];
                const u32 log_w = s_swap_log_ext.width ? s_swap_log_ext.width : s_swap_ext.width;
                const u32 log_h = s_swap_log_ext.height ? s_swap_log_ext.height : s_swap_ext.height;
                const int part = rsx_present_layout(src->w, src->h, log_w, log_h, lvp, lrect);
                u32 vw = (u32)(lvp[2] + 0.5f), vh = (u32)(lvp[3] + 0.5f);
                if (vw < 1) vw = 1;
                if (vh < 1) vh = 1;
                float rcas_scale = -1.0f;
                if (s_hdr_on && s_present_hdr_pso && vw <= 16384 && vh <= 16384) {
                    /* RSX_HDR: the HDR pass -- decoded, area-averaged, the
                     * highlights -- at that size in the swap chain's format,
                     * then the same blit. */
                    const u32 ho = eng_present_target_fmt(&s_hdr_obj, vw, vh, s_swap_fmt);
                    if (ho) {
                        const EngObj* pl = eng_obj(s_plane_obj);
                        const int hl = s_hdr_highlights && pl && s_plane_surface &&
                                       eng_owner(s_plane_surface) == src && pl->w == src->w && pl->h == src->h;
                        static int dbg = -1;   /* RSX_HDR_DEBUG=1: the plane shown (kPresentHdrHLSL) */
                        if (dbg < 0) { const char* e = getenv("RSX_HDR_DEBUG"); dbg = e && *e && *e != '0'; }
                        const float k[8] = { s_hdr_white / 80.0f, s_hdr_peak / 80.0f, s_hdr_srgb ? 1.0f : 0.0f,
                                             hl ? (dbg ? 2.0f : 1.0f) : 0.0f, s_hdr_pq ? 1.0f : 0.0f, s_hdr_hue, 0.0f, 0.0f };
                        eng_helper_constants(k, 8);
                        if (hl) eng_helper_t1(s_plane_obj);
                        eng_present_pass(s_present_hdr_pso, shown, ho);
                        shown = ho;
                    }
                } else if (vw <= 16384 && vh <= 16384) {
                    int fsr_m = rsx_fsr_mode();
                    if (fsr_m == 3 && s_props.vendorID != 0x5143u) {
                        static int s_sgsr2_fb_logged = 0;
                        if (!s_sgsr2_fb_logged) {
                            s_sgsr2_fb_logged = 1;
                            fprintf(stderr, "[rsx engine/vulkan] SGSR2 is Adreno-only (vendor 0x%04x); falling back to FSR 1.0\n",
                                    (unsigned)s_props.vendorID);
                        }
                        fsr_m = 1;
                    }
                    {
                        static int s_fsr_logged_m = -1;
                        static u32 s_fsr_logged_sw, s_fsr_logged_sh, s_fsr_logged_dw, s_fsr_logged_dh;
                        if (fsr_m > 0 && (fsr_m != s_fsr_logged_m || src->w != s_fsr_logged_sw ||
                                          src->h != s_fsr_logged_sh || vw != s_fsr_logged_dw || vh != s_fsr_logged_dh)) {
                            const char* label = (fsr_m == 3) ? "SGSR2"
                                              : (fsr_m == 1 && (src->w < vw || src->h < vh)) ? "EASU+RCAS" : "RCAS";
                            fprintf(stderr, "[rsx engine/vulkan] Upscaler active: mode=%d (%s) %ux%u -> %ux%u (sharp=%.2f)\n",
                                    fsr_m, label,
                                    src->w, src->h, vw, vh, rsx_fsr_sharpness());
                            s_fsr_logged_m = fsr_m;
                            s_fsr_logged_sw = src->w; s_fsr_logged_sh = src->h;
                            s_fsr_logged_dw = vw; s_fsr_logged_dh = vh;
                        }
                    }
                    if (s_area_pso && (src->w > vw + vw / 4 || src->h > vh + vh / 4)) {
                        const u32 ar2 = eng_present_target(&s_area_obj, vw, vh);
                        if (ar2) { eng_present_pass(s_area_pso, shown, ar2); shown = ar2; }
                    } else if (fsr_m == 3 && s_sgsr2_pso && (src->w < vw || src->h < vh)) {
                        const u32 sgsr_t = eng_present_target_2slot(s_fsr_easu_obj, vw, vh);
                        if (sgsr_t) {
                            const float k[8] = { rsx_fsr_sharpness(), 1.0f / (float)src->w, 1.0f / (float)src->h,
                                                 0.0f, 0.0f, 0.0f, 0.0f, 0.0f };
                            eng_helper_constants(k, 8);
                            eng_present_pass(s_sgsr2_pso, shown, sgsr_t);
                            shown = sgsr_t;
                        }
                    } else if (fsr_m == 1 && s_fsr_easu_pso && (src->w < vw || src->h < vh)) {
                        const u32 easu = eng_present_target_2slot(s_fsr_easu_obj, vw, vh);
                        if (easu) { eng_present_pass(s_fsr_easu_pso, shown, easu); shown = easu; }
                    }
                    if ((fsr_m == 1 || fsr_m == 2) && s_fsr_rcas_pso) {
                        EngObj* cur = eng_owner(shown);
                        if (cur && cur->w <= 16384 && cur->h <= 16384) {
                            const float sharp = rsx_fsr_sharpness();
                            const float stops = (1.0f - sharp) * 2.0f;
                            const float scale = exp2f(-stops);
                            if (s_pretransform_on && s_swap_view[img_index] &&
                                cur->w == vw && cur->h == vh &&
                                eng_swap_rcas_pso(s_swap_fmt)) {
                                rcas_scale = scale;
                            } else {
                                const u32 rcas_t = eng_present_target(&s_fsr_rcas_obj, cur->w, cur->h);
                                if (rcas_t) {
                                    const float k[8] = { scale, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f };
                                    eng_helper_constants(k, 8);
                                    eng_present_pass(s_fsr_rcas_pso, shown, rcas_t);
                                    shown = rcas_t;
                                }
                            }
                        }
                    }
                }
                if (s_pretransform_on && s_swap_view[img_index] &&
                    ((rcas_scale >= 0.0f && eng_swap_rcas_pso(s_swap_fmt)) || eng_swap_pso(s_swap_fmt))) {
                    eng_swap_present_pass(shown, img_index, lvp, lrect, part, rcas_scale);
                } else {
                    if (shown != present_surface) src = eng_owner(shown);
                    obj_layout(src, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL);
                    VkImageLayout sl = VK_IMAGE_LAYOUT_UNDEFINED;
                    img_layout(s_swap_img[img_index], &sl, VK_IMAGE_ASPECT_COLOR_BIT, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL);
                    bar_flush();
                    if (part) {
                        const VkClearColorValue black = { { 0.0f, 0.0f, 0.0f, 1.0f } };
                        const VkImageSubresourceRange all = { VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, 1 };
                        vkCmdClearColorImage(s_cmd, s_swap_img[img_index], VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, &black, 1, &all);
                    }
                    /* lrect, in the source's pixels */
                    const float kx = (float)src->w / lvp[2], ky = (float)src->h / lvp[3];
                    VkImageBlit bl = {0};
                    bl.srcSubresource.aspectMask = bl.dstSubresource.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT;
                    bl.srcSubresource.layerCount = bl.dstSubresource.layerCount = 1;
                    bl.srcOffsets[0].x = (int32_t)((lrect[0] - lvp[0]) * kx + 0.5f);
                    bl.srcOffsets[0].y = (int32_t)((lrect[1] - lvp[1]) * ky + 0.5f);
                    bl.srcOffsets[1].x = (int32_t)((lrect[0] + lrect[2] - lvp[0]) * kx + 0.5f);
                    bl.srcOffsets[1].y = (int32_t)((lrect[1] + lrect[3] - lvp[1]) * ky + 0.5f);
                    bl.srcOffsets[1].z = 1;
                    bl.dstOffsets[0].x = lrect[0]; bl.dstOffsets[0].y = lrect[1];
                    bl.dstOffsets[1].x = lrect[0] + lrect[2]; bl.dstOffsets[1].y = lrect[1] + lrect[3]; bl.dstOffsets[1].z = 1;
                    vkCmdBlitImage(s_cmd, src->img, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, s_swap_img[img_index],
                                   VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, 1, &bl, VK_FILTER_LINEAR);
                    img_layout(s_swap_img[img_index], &sl, VK_IMAGE_ASPECT_COLOR_BIT, VK_IMAGE_LAYOUT_PRESENT_SRC_KHR);
                    bar_flush();
                }
            }
        }
    }
    if (s_gpu_profile_on && s_tpool[s_slot] && vkCmdWriteTimestamp) {
        vkCmdWriteTimestamp(s_cmd, VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, s_tpool[s_slot], 1);
        s_t_armed[s_slot] = 1;
    }
    vkEndCommandBuffer(s_cmd);

    EngSubmit* sub = NULL;
    for (int i = 0; i < ENG_MAX_SUBMITS && !sub; i++) if (!s_sub[i].live) sub = &s_sub[i];
    if (!sub) {
        int oldest = 0;
        for (int i = 1; i < ENG_MAX_SUBMITS; i++) if (s_sub[i].fence < s_sub[oldest].fence) oldest = i;
        fence_wait(s_sub[oldest].fence);
        eng_poll_submits();
        sub = &s_sub[oldest];
    }
    memset(sub, 0, sizeof *sub);
    sub->q_slot = s_slot; sub->q_count = s_q_used;
    if (s_q_used) { sub->q_vis = (u32*)malloc(s_q_used * sizeof(u32)); if (sub->q_vis) memcpy(sub->q_vis, s_q_vis, s_q_used * sizeof(u32)); else sub->q_count = 0; }
    if (s_vis_npending) {
        sub->reports = (EngVisReport*)malloc(s_vis_npending * sizeof(EngVisReport));
        if (sub->reports) { memcpy(sub->reports, s_vis_pending, s_vis_npending * sizeof(EngVisReport)); sub->n_reports = s_vis_npending; }
        s_vis_npending = 0;
    }

    VK_STAGE_SET(4);
    const u64 f = ++s_fence_value;
    VkPipelineStageFlags wstage = VK_PIPELINE_STAGE_TRANSFER_BIT | VK_PIPELINE_STAGE_COLOR_ATTACHMENT_OUTPUT_BIT;
    VkSubmitInfo si = { VK_STRUCTURE_TYPE_SUBMIT_INFO };
    si.waitSemaphoreCount = presenting ? 1 : 0; si.pWaitSemaphores = &s_sem_acq[s_slot]; si.pWaitDstStageMask = &wstage;
    si.commandBufferCount = 1; si.pCommandBuffers = &s_cmd;
    VkResult sr;
    if (s_has_timeline) {
        VkSemaphore sig[2] = { s_timeline, presenting ? s_sem_done[img_index] : VK_NULL_HANDLE };
        const u64 sigv[2] = { f, 0 };
        VkTimelineSemaphoreSubmitInfo ts = { VK_STRUCTURE_TYPE_TIMELINE_SEMAPHORE_SUBMIT_INFO };
        ts.signalSemaphoreValueCount = presenting ? 2 : 1; ts.pSignalSemaphoreValues = sigv;
        const u64 waitv = 0;
        ts.waitSemaphoreValueCount = presenting ? 1 : 0; ts.pWaitSemaphoreValues = &waitv;
        si.pNext = &ts;
        si.signalSemaphoreCount = presenting ? 2 : 1; si.pSignalSemaphores = sig;
        sr = vkQueueSubmit(s_queue, 1, &si, VK_NULL_HANDLE);
    } else {
        if (presenting) { si.signalSemaphoreCount = 1; si.pSignalSemaphores = &s_sem_done[img_index]; }
        vkResetFences(s_dev, 1, &s_vk_fence[s_slot]);
        sr = vkQueueSubmit(s_queue, 1, &si, s_vk_fence[s_slot]);
    }
    if (sr != VK_SUCCESS) {
        static int n = 0;
        if (n < 8 && ++n)
            fprintf(stderr, "[rsx engine/vulkan] submit failed: %d (slot=%u recs=%u queries=%u dsets=%u presenting=%d)\n",
                    (int)sr, s_slot, s_rec_count, s_q_used, s_dpool_used[s_slot], presenting);
        if (sr == VK_ERROR_DEVICE_LOST) eng_handle_device_lost("submit");
    }
    s_slot_fence[s_slot] = f;
    s_slot_fence_armed[s_slot] = (!s_has_timeline && sr == VK_SUCCESS) ? 1 : 0;
    sub->fence = f; sub->live = 1;
    eng_stage_submitted(f);
    s_rec_count = 0;
    s_submit_seq++;

    if (presenting && sr == VK_SUCCESS) {
#ifdef __ANDROID__
        clock_gettime(CLOCK_MONOTONIC, &_pt2);
        struct timespec _pt_pace0, _pt_pace1;
#endif
        VkPresentInfoKHR pi = { VK_STRUCTURE_TYPE_PRESENT_INFO_KHR };
        pi.waitSemaphoreCount = 1; pi.pWaitSemaphores = &s_sem_done[img_index];
        pi.swapchainCount = 1; pi.pSwapchains = &s_swap; pi.pImageIndices = &img_index;
#ifdef __ANDROID__
        VK_STAGE_SET(5);
        clock_gettime(CLOCK_MONOTONIC, &_pt_pace0);
        rsx_present_pace();   /* shown when its turn comes (rsx_present_pace.h) */
        clock_gettime(CLOCK_MONOTONIC, &_pt_pace1);
#else
        VK_STAGE_SET(5);
        rsx_present_pace();   /* shown when its turn comes (rsx_present_pace.h) */
#endif
        const VkResult pr = vkQueuePresentKHR(s_queue, &pi);
#ifdef __ANDROID__
        if ((pr == VK_SUCCESS || pr == VK_SUBOPTIMAL_KHR) && !s_boot_presented_sent) {
            s_boot_presented_sent = 1;
            if (dod3_boot_set_stage) dod3_boot_set_stage(100, NULL);
        }
        if ((pr == VK_SUCCESS || pr == VK_SUBOPTIMAL_KHR) && !s_probe_cleared && ++s_present_frames >= 3) {
            s_probe_cleared = 1;
            if (dod3_vk_clear_probe_lock) dod3_vk_clear_probe_lock();
        }
        if (pr == VK_ERROR_SURFACE_LOST_KHR) {
            static int psl_n = 0;
            if (psl_n < 16 && ++psl_n)
                fprintf(stderr, "[rsx engine/vulkan] present: VK_ERROR_SURFACE_LOST_KHR\n");
            eng_android_drop_surface();
        } else if (pr == VK_ERROR_DEVICE_LOST) {
            fprintf(stderr, "[rsx engine/vulkan] present: VK_ERROR_DEVICE_LOST\n");
            eng_handle_device_lost("present");
        } else if (pr == VK_ERROR_OUT_OF_DATE_KHR || (s_pretransform_on && pr == VK_SUBOPTIMAL_KHR)) {
            static int poo_n = 0;
            if (poo_n < 16 && ++poo_n)
                fprintf(stderr, "[rsx engine/vulkan] present: %s -> rebuilding swapchain\n",
                        pr == VK_ERROR_OUT_OF_DATE_KHR ? "OUT_OF_DATE" : "SUBOPTIMAL");
            VK_STAGE_SET(6);
            fence_wait(s_fence_value);
            if (eng_swapchain_create() != 0) {
                eng_android_drop_surface();
                s_android_swap_retry_ms = GetTickCount64() + 100ull;
            }
        }
#else
        if (pr == VK_ERROR_OUT_OF_DATE_KHR || pr == VK_SUBOPTIMAL_KHR) {
            vkDeviceWaitIdle(s_dev);
            eng_swapchain_create();
        }
#endif
        VK_STAGE_SET(7);
        if (f > ENG_INFLIGHT) fence_wait(f - ENG_INFLIGHT);
#ifdef __ANDROID__
        {
            const double d_pace = (_pt_pace1.tv_sec - _pt_pace0.tv_sec) * 1e3 + (_pt_pace1.tv_nsec - _pt_pace0.tv_nsec) * 1e-6;
            struct timespec _pt_end;
            clock_gettime(CLOCK_MONOTONIC, &_pt_end);
            const double d_work = (_pt_end.tv_sec - _pt0.tv_sec) * 1e3 + (_pt_end.tv_nsec - _pt0.tv_nsec) * 1e-6 - d_pace;
            static struct timespec s_hud_t0;
            static u32 s_hud_frames;
            static double s_hud_work_acc;
            if (s_hud_t0.tv_sec == 0) s_hud_t0 = _pt_end;
            s_hud_frames++;
            if (d_work > 0.0) s_hud_work_acc += d_work;
            const double hud_dt = (_pt_end.tv_sec - s_hud_t0.tv_sec) + (_pt_end.tv_nsec - s_hud_t0.tv_nsec) * 1e-9;
            if (hud_dt >= 0.5 && s_hud_frames > 0) {
                const double fps = s_hud_frames / hud_dt;
                const double avg_ms = s_hud_work_acc / s_hud_frames;
                atomic_store_explicit(&s_hud_fps_x10, (u32)(fps * 10.0 + 0.5), memory_order_relaxed);
                atomic_store_explicit(&s_hud_gpu_x10, (u32)(avg_ms * 10.0 + 0.5), memory_order_relaxed);
                s_hud_frames = 0;
                s_hud_work_acc = 0.0;
                s_hud_t0 = _pt_end;
            }
        }
#endif
        if (s_pso_built_since_save > 0) eng_pso_cache_save(0);
#ifdef __ANDROID__
    } else if (present_surface && !s_headless && s_swap && s_ready &&
               !atomic_load_explicit(&s_android_bg, memory_order_acquire) &&
               GetTickCount64() >= s_android_swap_retry_ms) {
        VK_STAGE_SET(6);
        fence_wait(s_fence_value);
        if (eng_swapchain_create() != 0) {
            eng_android_drop_surface();
            s_android_swap_retry_ms = GetTickCount64() + 100ull;
        }
    }
#else
    } else if (present_surface && !s_headless && s_swap && s_ready) {
        vkDeviceWaitIdle(s_dev);
        eng_swapchain_create();
    }
#endif
#ifdef __ANDROID__
    if (present_surface && !s_headless) {
        atomic_store_explicit(&s_android_in_present, 0, memory_order_release);
    }
#endif
    VK_STAGE_SET(7);
    if (wait || (present_surface && s_headless)) fence_wait(f);
    VK_STAGE_SET(0);
    if (s_dropped) {
        fprintf(stderr, "[rsx engine/vulkan] dropped %u record(s) (cap %d)\n", s_dropped, ENG_MAX_RECORDS);
        s_dropped = 0;
    }
    eng_poll_submits();
    eng_collect_retired();
    eng_collect_retired_buffers();
#ifdef __ANDROID__
    clock_gettime(CLOCK_MONOTONIC, &_pt4);
    {
        static double s_sum_enc, s_sum_sub, s_sum_all;
        static u32 s_n_sub, s_n_pres, s_sum_recs;
        static struct timespec s_last_log;
        double d_enc = (_pt1.tv_sec - _pt0.tv_sec) * 1e3 + (_pt1.tv_nsec - _pt0.tv_nsec) * 1e-6;
        double d_all = (_pt4.tv_sec - _pt0.tv_sec) * 1e3 + (_pt4.tv_nsec - _pt0.tv_nsec) * 1e-6;
        s_sum_enc += d_enc; s_sum_all += d_all; s_n_sub++; s_sum_recs += _recs;
        if (presenting) s_n_pres++;
        if (s_last_log.tv_sec == 0) s_last_log = _pt4;
        double dt = (_pt4.tv_sec - s_last_log.tv_sec) + (_pt4.tv_nsec - s_last_log.tv_nsec) * 1e-9;
        if (dt >= 3.0) {
            static int vk_prof_on = -1;
            if (vk_prof_on < 0) { const char* e = getenv("DOD3_VK_PROF"); vk_prof_on = (e && e[0] == '1') ? 1 : 0; }
            if (vk_prof_on)
                fprintf(stderr, "[vk-prof] %.1fs: sub=%u pres=%u recs=%u rp_beg=%u enc=%.1fms all=%.1fms (%.1fms/sub) rp=%u fb=%u\n",
                        dt, s_n_sub, s_n_pres, s_sum_recs, s_prof_rp_begins, s_sum_enc, s_sum_all,
                        s_n_sub ? s_sum_all / s_n_sub : 0.0, s_rp_count, s_fb_count);
            s_sum_enc = s_sum_sub = s_sum_all = 0; s_n_sub = s_n_pres = s_sum_recs = s_prof_rp_begins = 0;
            s_last_log = _pt4;
        }
    }
#endif
}

static void eng_submit_and_wait(void* user, u32 reason) { (void)user; (void)reason; eng_submit(0, 1); }

/* ---- readback and present ------------------------------------------------------------- */

static VkBuffer s_rb_buf; static MemAlloc s_rb_mem; static u32 s_rb_cap;

static void eng_readback(void* user, u32 surface, u32 x, u32 y, u32 w, u32 h, void* out, u32 out_pitch)
{
    (void)user;
    EngObj* o = eng_owner(surface);
    if (!o || !out || !out_pitch || !w || !h || !s_ready || o->kind == OBJ_DEPTH) return;
    const u32 gw = w, gh = h;
    const int scaled = o->gw && o->gh && (o->gw != o->w || o->gh != o->h);
    if (scaled) {
        if (x + w > o->gw || y + h > o->gh) return;
        const u32 x0 = (u32)((u64)x * o->w / o->gw), x1 = (u32)((u64)(x + w) * o->w / o->gw);
        const u32 y0 = (u32)((u64)y * o->h / o->gh), y1 = (u32)((u64)(y + h) * o->h / o->gh);
        x = x0; y = y0; w = x1 > x0 ? x1 - x0 : 1u; h = y1 > y0 ? y1 - y0 : 1u;
    }
    if (x + w > o->w || y + h > o->h) return;
    const u32 bpp = eng_bpp(o->fmt);
    const u32 pitch = w * bpp;
    const u32 need = pitch * h;
    if (need > s_rb_cap) {
        if (s_rb_buf) { vkDestroyBuffer(s_dev, s_rb_buf, NULL); mem_free(&s_rb_mem); }
        s_rb_buf = make_buffer(need, VK_BUFFER_USAGE_TRANSFER_DST_BIT,
                               HOST_MEM | VK_MEMORY_PROPERTY_HOST_CACHED_BIT, &s_rb_mem);
        if (!s_rb_buf) s_rb_buf = make_buffer(need, VK_BUFFER_USAGE_TRANSFER_DST_BIT, HOST_MEM, &s_rb_mem);
        s_rb_cap = s_rb_buf ? need : 0;
        if (!s_rb_buf) return;
    }
    fence_wait(s_fence_value);
    vkResetCommandPool(s_dev, s_aux_pool, 0);
    VkCommandBufferBeginInfo bi = { VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO };
    bi.flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT;
    vkBeginCommandBuffer(s_aux_cmd, &bi);
    VkCommandBuffer saved = s_cmd; s_cmd = s_aux_cmd;
    obj_layout(o, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL);
    s_bar_global = 1;
    bar_flush();
    VkBufferImageCopy c = {0};
    c.imageSubresource.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT; c.imageSubresource.layerCount = 1;
    c.imageOffset.x = (int32_t)x; c.imageOffset.y = (int32_t)y;
    c.imageExtent.width = w; c.imageExtent.height = h; c.imageExtent.depth = 1;
    vkCmdCopyImageToBuffer(s_cmd, o->img, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, s_rb_buf, 1, &c);
    s_bar_global = 1; bar_flush();
    s_cmd = saved;
    vkEndCommandBuffer(s_aux_cmd);
    VK_STAGE_SET(4);
    const u64 f = ++s_fence_value;
    VkSubmitInfo si = { VK_STRUCTURE_TYPE_SUBMIT_INFO };
    si.commandBufferCount = 1; si.pCommandBuffers = &s_aux_cmd;
    memset(s_slot_fence, 0, sizeof s_slot_fence);
    memset(s_slot_fence_armed, 0, sizeof s_slot_fence_armed);
    s_fence_value = 0;
    s_fence_done = 0;
    if (s_has_timeline) {
        VkTimelineSemaphoreSubmitInfo ts = { VK_STRUCTURE_TYPE_TIMELINE_SEMAPHORE_SUBMIT_INFO };
        ts.signalSemaphoreValueCount = 1; ts.pSignalSemaphoreValues = &f;
        si.pNext = &ts;
        si.signalSemaphoreCount = 1; si.pSignalSemaphores = &s_timeline;
        vkQueueSubmit(s_queue, 1, &si, VK_NULL_HANDLE);
        fence_wait(f);
    } else {
        vkResetFences(s_dev, 1, &s_aux_fence);
        vkQueueSubmit(s_queue, 1, &si, s_aux_fence);
        vkWaitForFences(s_dev, 1, &s_aux_fence, VK_TRUE, 2000000000ull);
        if (f > s_fence_done) s_fence_done = f;
    }
    const u8* p = mem_ptr(&s_rb_mem);
    if (!p) return;
    if (!scaled) {
        for (u32 r = 0; r < h; r++) memcpy((u8*)out + (size_t)r * out_pitch, p + (size_t)r * pitch, (size_t)w * bpp);
    } else {
        for (u32 r = 0; r < gh; r++) {
            const u8* srow = p + (size_t)(((u64)r * h + h / 2) / gh) * pitch;
            u8* drow = (u8*)out + (size_t)r * out_pitch;
            for (u32 c2 = 0; c2 < gw; c2++)
                memcpy(drow + (size_t)c2 * bpp, srow + (size_t)(((u64)c2 * w + w / 2) / gw) * bpp, bpp);
        }
    }
}

static const char* env2(const char* a, const char* b)
{
    const char* v = getenv(a);
    if (!v || !*v) v = getenv(b);
    return (v && *v) ? v : NULL;
}
/* RSX_REPLAY_DUMP_PATH, PS3RECOMP_FRAME_GRAB and PS3RECOMP_FRAME_DUMP, as the
 * D3D12 backend's eng_dump_frame. */
static void eng_dump_frame(u32 surface)
{
    EngObj* o = eng_owner(surface);
    if (!o || o->fmt != VK_FORMAT_R8G8B8A8_UNORM) return;
    const char* path = getenv("RSX_REPLAY_DUMP_PATH");
    if (path && !*path) path = NULL;
    char seqpath[1024], grab_req[1024], grab_tmp[1024], grab_out[1024];
    int grabbing = 0;
    static const char* grab = (const char*)1;
    if (grab == (const char*)1) grab = env2("PS3RECOMP_FRAME_GRAB", "PS3RECOMP_METAL_FRAME_GRAB");
    if (!path && grab) {
        snprintf(grab_req, sizeof grab_req, "%s.req", grab);
        if (_access(grab_req, 0) == 0) {
            snprintf(grab_tmp, sizeof grab_tmp, "%s.ppm.tmp", grab);
            snprintf(grab_out, sizeof grab_out, "%s.ppm", grab);
            path = grab_tmp; grabbing = 1;
        }
    }
    if (!path) {
        static const char* dump = (const char*)1;
        if (dump == (const char*)1) dump = env2("PS3RECOMP_FRAME_DUMP", "PS3RECOMP_METAL_FRAME_DUMP");
        if (!dump) return;
        static unsigned frame, every; static int seq = -1;
        if (!every) { const char* e = env2("PS3RECOMP_FRAME_EVERY", "PS3RECOMP_METAL_FRAME_EVERY"); every = e ? (unsigned)atoi(e) : 120u; if (!every) every = 120u; }
        if (seq < 0) seq = env2("PS3RECOMP_FRAME_SEQ", "PS3RECOMP_METAL_FRAME_SEQ") ? 1 : 0;
        if ((++frame % every) != 0) return;
        path = dump;
        if (seq) { snprintf(seqpath, sizeof seqpath, "%s.%06u.ppm", dump, frame); path = seqpath; }
    }
    const u32 w = o->gw ? o->gw : o->w, h = o->gh ? o->gh : o->h;
    if (!w || !h || w > 16384 || h > 16384) return;
    u8* rgba = (u8*)malloc((size_t)w * h * 4);
    u8* rgb = (u8*)malloc((size_t)w * h * 3);
    if (!rgba || !rgb) { free(rgba); free(rgb); return; }
    eng_readback(NULL, surface, 0, 0, w, h, rgba, w * 4);
    for (size_t p = 0; p < (size_t)w * h; p++) { rgb[p*3] = rgba[p*4]; rgb[p*3+1] = rgba[p*4+1]; rgb[p*3+2] = rgba[p*4+2]; }
    FILE* f = fopen(path, "wb");
    if (f) {
        fprintf(f, "P6\n%u %u\n255\n", w, h);
        fwrite(rgb, 1, (size_t)w * h * 3, f);
        fclose(f);
        if (grabbing) { remove(grab_out); rename(grab_tmp, grab_out); remove(grab_req); }
        else fprintf(stderr, "[rsx engine/vulkan] captured frame to %s\n", path);
    }
    free(rgba); free(rgb);
}

static void eng_present(void* user, u32 surface)
{
    (void)user;
    if (!eng_owner(surface)) { eng_submit(0, 0); return; }
    eng_submit(surface, 0);
    /* The frame grab shows what was presented: after FXAA when it is on. */
    eng_dump_frame(rsx_aa_mode() == 1 && s_aa_obj && !s_headless ? s_aa_obj : surface);
}

static int eng_init(void* user, u32 width, u32 height) { (void)user; (void)width; (void)height; return s_dev ? 0 : -1; }
static void eng_shutdown(void* user);

static rsx_draw_backend s_engine_backend = {
    .user                 = NULL,
    .init                 = eng_init,
    .shutdown             = eng_shutdown,
    .submit_and_wait      = eng_submit_and_wait,
    .texture_create       = eng_texture_create,
    .texture_upload       = eng_texture_upload,
    .texture_release      = eng_obj_release,
    .color_target_create  = eng_color_target_create,
    .color_target_release = eng_obj_release,
    .surface_view         = eng_surface_view,
    .depth_target_create  = eng_depth_target_create,
    .depth_target_release = eng_obj_release,
    .depth_snapshot       = eng_depth_snapshot,
    .depth_snapshot_rgba8 = eng_depth_snapshot_rgba8,
    .color_snapshot       = eng_color_snapshot,
    .query_begin          = eng_query_begin,
    .query_set            = eng_query_set,
    .query_report         = eng_query_report,
    .pipeline_create      = eng_pipeline_create,
    .pipeline_release     = eng_pipeline_release,
    .bind_targets         = eng_bind_targets,
    .bind_pipeline        = eng_bind_pipeline,
    .bind_vs_constants    = eng_bind_vs_constants,
    .bind_vs_constants_split = eng_bind_vs_constants_split,
    .reuse_vs_constants   = eng_reuse_vs_constants,
    .bind_ps_constants    = eng_bind_ps_constants,
    .bind_textures        = eng_bind_textures,
    .bind_vertex_textures = eng_bind_vertex_textures,
    .set_viewport         = eng_set_viewport,
    .set_scissor          = eng_set_scissor,
    .set_stencil_ref      = eng_set_stencil_ref,
    .draw                 = eng_draw,
    .buffer_wrap          = eng_buffer_wrap,
    .buffer_release       = eng_buffer_release,
    .draw_buffer          = eng_draw_buffer,
    .clear_color          = eng_clear_color,
    .clear_depth_stencil  = eng_clear_depth_stencil,
    .clear_depth_stencil_rect = eng_clear_depth_stencil_rect,
    .present              = eng_present,
    .readback             = eng_readback,
    .hdr_plane_packed     = 1,
    .texture_upload_ordered = 1,
    .depth_crop           = eng_depth_crop,
    .hw_shadow_compare    = eng_hw_shadow_compare,
    .hw_srgb_textures     = eng_hw_srgb_textures,
};

/* ---- device ---------------------------------------------------------------------------- */

static VKAPI_ATTR VkBool32 VKAPI_CALL eng_debug_cb(VkDebugUtilsMessageSeverityFlagBitsEXT sev, VkDebugUtilsMessageTypeFlagsEXT type,
                                                   const VkDebugUtilsMessengerCallbackDataEXT* data, void* user)
{
    (void)type; (void)user;
    static int n = 0;
    if (n < 200 && (sev & (VK_DEBUG_UTILS_MESSAGE_SEVERITY_ERROR_BIT_EXT | VK_DEBUG_UTILS_MESSAGE_SEVERITY_WARNING_BIT_EXT))) {
        n++;
        fprintf(stderr, "[vk-validation] %s\n", data && data->pMessage ? data->pMessage : "?");
    }
    return VK_FALSE;
}

static void eng_unload_vulkan(void)
{
#ifdef _WIN32
    if (s_vk_dll) { FreeLibrary(s_vk_dll); s_vk_dll = NULL; }
#else
    if (s_vk_dll) { dlclose(s_vk_dll); s_vk_dll = NULL; }
#endif
    vkGetInstanceProcAddr = NULL;
    vkCreateDebugUtilsMessengerEXT = NULL;
    vkDestroyDebugUtilsMessengerEXT = NULL;
#define VK_ZERO(n) n = NULL;
    VK_GLOBAL_FNS(VK_ZERO) VK_INSTANCE_FNS(VK_ZERO) VK_DEVICE_FNS(VK_ZERO)
#undef VK_ZERO
}

static int eng_load_vulkan(int use_custom)
{
#ifdef _WIN32
    (void)use_custom;
    s_vk_dll = LoadLibraryA("vulkan-1.dll");
    if (!s_vk_dll) { fprintf(stderr, "[RSX vulkan] vulkan-1.dll not found (no Vulkan driver)\n"); return -1; }
    vkGetInstanceProcAddr = (PFN_vkGetInstanceProcAddr)(void*)GetProcAddress(s_vk_dll, "vkGetInstanceProcAddr");
#else
#ifdef __ANDROID__
    if (use_custom && dod3_vk_open_custom_libvulkan) {
        s_vk_dll = dod3_vk_open_custom_libvulkan();
        if (!s_vk_dll) {
            fprintf(stderr, "[RSX vulkan] adrenotools failed to load custom driver '%s'\n",
                    dod3_vk_custom_driver_name ? dod3_vk_custom_driver_name() : "?");
            return -1;
        }
    } else
#else
    (void)use_custom;
#endif
    {
        s_vk_dll = dlopen("libvulkan.so.1", RTLD_NOW | RTLD_LOCAL);
        if (!s_vk_dll) s_vk_dll = dlopen("libvulkan.so", RTLD_NOW | RTLD_LOCAL);
        if (!s_vk_dll) { fprintf(stderr, "[RSX vulkan] libvulkan.so.1 not found (no Vulkan loader): %s\n", dlerror()); return -1; }
    }
    vkGetInstanceProcAddr = (PFN_vkGetInstanceProcAddr)dlsym(s_vk_dll, "vkGetInstanceProcAddr");
#endif
    if (!vkGetInstanceProcAddr) return -1;
#define VK_LOAD_G(n) n = (PFN_##n)vkGetInstanceProcAddr(VK_NULL_HANDLE, #n);
    VK_GLOBAL_FNS(VK_LOAD_G)
#undef VK_LOAD_G
    return vkCreateInstance ? 0 : -1;
}

static int has_ext(const VkExtensionProperties* e, u32 n, const char* name)
{
    for (u32 i = 0; i < n; i++) if (!strcmp(e[i].extensionName, name)) return 1;
    return 0;
}

/* The HDR present pass into `fmt` (the swap chain's), kept for the last
 * format asked. */
static VkPipeline eng_hdr_pso(VkFormat fmt)
{
    static VkFormat built;
    if (s_present_hdr_pso && built == fmt) return s_present_hdr_pso;
#ifdef __ANDROID__
    if (s_present_hdr_pso) { fence_wait(s_fence_value); vkDestroyPipeline(s_dev, s_present_hdr_pso, NULL); s_present_hdr_pso = VK_NULL_HANDLE; }
#else
    if (s_present_hdr_pso) { vkDeviceWaitIdle(s_dev); vkDestroyPipeline(s_dev, s_present_hdr_pso, NULL); s_present_hdr_pso = VK_NULL_HANDLE; }
#endif
    s_present_hdr_pso = eng_helper_pso(s_present_hdr_ps, fmt, VK_SAMPLE_COUNT_1_BIT);
    built = fmt;
    return s_present_hdr_pso;
}
/* A format the HDR pass can draw into and blit from to the swap chain's image. */
static int eng_hdr_format_ok(VkFormat f)
{
    VkFormatProperties fp; vkGetPhysicalDeviceFormatProperties(s_phys, f, &fp);
    const VkFormatFeatureFlags need = VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT | VK_FORMAT_FEATURE_BLIT_SRC_BIT |
                                      VK_FORMAT_FEATURE_BLIT_DST_BIT | VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT;
    return (fp.optimalTilingFeatures & need) == need;
}

static int eng_swapchain_create(void)
{
    VkSurfaceCapabilitiesKHR caps;
    if (vkGetPhysicalDeviceSurfaceCapabilitiesKHR(s_phys, s_surface, &caps) != VK_SUCCESS) return -1;
    if (caps.currentExtent.width == 0xFFFFFFFFu) {
        /* The surface leaves the size to the swap chain (Wayland): the window's, in pixels. */
        int w = (int)s_win_w, h = (int)s_win_h;
#ifndef _WIN32
#ifdef __ANDROID__
        if (s_hwnd) SDL_GetWindowSizeInPixels(s_hwnd, &w, &h);
#else
        if (s_hwnd) SDL_Vulkan_GetDrawableSize(s_hwnd, &w, &h);
#endif
#endif
        if (w < (int)caps.minImageExtent.width) w = (int)caps.minImageExtent.width;
        if (h < (int)caps.minImageExtent.height) h = (int)caps.minImageExtent.height;
        if (w > (int)caps.maxImageExtent.width) w = (int)caps.maxImageExtent.width;
        if (h > (int)caps.maxImageExtent.height) h = (int)caps.maxImageExtent.height;
        caps.currentExtent.width = (u32)w; caps.currentExtent.height = (u32)h;
    }
    if (caps.currentExtent.width == 0 || caps.currentExtent.height == 0) return -1;   /* minimised */
    u32 nf = 0; vkGetPhysicalDeviceSurfaceFormatsKHR(s_phys, s_surface, &nf, NULL);
    VkSurfaceFormatKHR fmts[64]; if (nf > 64) nf = 64;
    vkGetPhysicalDeviceSurfaceFormatsKHR(s_phys, s_surface, &nf, fmts);
    VkSurfaceFormatKHR sf = fmts[0];
    for (u32 i = 0; i < nf; i++)
        if ((fmts[i].format == VK_FORMAT_B8G8R8A8_UNORM || fmts[i].format == VK_FORMAT_R8G8B8A8_UNORM) &&
            fmts[i].colorSpace == VK_COLOR_SPACE_SRGB_NONLINEAR_KHR) { sf = fmts[i]; break; }
    /* RSX_HDR: scRGB, else HDR10, where the display has HDR on (with no
     * display found, what the surface offers decides). */
    s_hdr_on = s_hdr_pq = 0;
    if (s_hdr_want && s_present_hdr_ps) {
        const rsx_hdr_display hd = rsx_hdr_display_query(s_hwnd);
        eng_hdr_levels(&hd);
        int pick = -1;
        if (hd.hdr || !hd.found) {
            for (u32 i = 0; i < nf && pick < 0; i++)
                if (fmts[i].format == VK_FORMAT_R16G16B16A16_SFLOAT &&
                    fmts[i].colorSpace == VK_COLOR_SPACE_EXTENDED_SRGB_LINEAR_EXT && eng_hdr_format_ok(fmts[i].format)) pick = (int)i;
            for (u32 i = 0; i < nf && pick < 0; i++)
                if ((fmts[i].format == VK_FORMAT_A2B10G10R10_UNORM_PACK32 || fmts[i].format == VK_FORMAT_A2R10G10B10_UNORM_PACK32) &&
                    fmts[i].colorSpace == VK_COLOR_SPACE_HDR10_ST2084_EXT && eng_hdr_format_ok(fmts[i].format)) pick = (int)i;
        }
        if (pick >= 0 && eng_hdr_pso(fmts[pick].format)) {
            sf = fmts[pick];
            s_hdr_on = 1;
            s_hdr_pq = sf.colorSpace == VK_COLOR_SPACE_HDR10_ST2084_EXT;
            fprintf(stderr, "[rsx engine/vulkan] HDR: %s, paper white %.0f nits (%s), peak %.0f nits (%s), %s decode, highlight hue %.2f\n",
                    s_hdr_pq ? "HDR10 (10-bit PQ)" : "scRGB FP16",
                    s_hdr_white, s_hdr_white_set > 0.0f ? "RSX_HDR_WHITE"
                               : s_hdr_white_set < 0.0f && hd.white > 0.0f ? "Windows' SDR white level" : "default",
                    s_hdr_peak, s_hdr_peak_set > 0.0f ? "RSX_HDR_PEAK" : hd.peak > 0.0f ? "the display's" : "default",
                    s_hdr_srgb ? "sRGB" : "2.2", s_hdr_hue);
        } else {
            fprintf(stderr, "[rsx engine/vulkan] HDR: %s; the picture stays SDR\n",
                    hd.found && !hd.hdr ? "Windows has HDR off for this display (Settings > Display > Use HDR)"
                                        : "the driver offers no HDR swap chain here");
        }
    }
    u32 npm = 0; vkGetPhysicalDeviceSurfacePresentModesKHR(s_phys, s_surface, &npm, NULL);
    VkPresentModeKHR pms[16]; if (npm > 16) npm = 16;
    vkGetPhysicalDeviceSurfacePresentModesKHR(s_phys, s_surface, &npm, pms);
    VkPresentModeKHR pm = VK_PRESENT_MODE_FIFO_KHR;
#ifdef __ANDROID__
    {
        const char* fifo_e = getenv("RSX_VK_FIFO");
        int force_fifo = (fifo_e && fifo_e[0] == '1') ? 1 : 0;
        if (!force_fifo) {
            /* Prefer tear-free MAILBOX on Android SurfaceFlinger to avoid 60->30 FPS FIFO drops */
            for (u32 i = 0; i < npm; i++) if (pms[i] == VK_PRESENT_MODE_MAILBOX_KHR) pm = pms[i];
            if (pm == VK_PRESENT_MODE_FIFO_KHR && !s_vsync) {
                for (u32 i = 0; i < npm; i++) if (pms[i] == VK_PRESENT_MODE_IMMEDIATE_KHR) pm = pms[i];
            }
        }
    }
#else
    if (!s_vsync) {
        for (u32 i = 0; i < npm; i++) if (pms[i] == VK_PRESENT_MODE_IMMEDIATE_KHR) pm = pms[i];
        if (pm == VK_PRESENT_MODE_FIFO_KHR) for (u32 i = 0; i < npm; i++) if (pms[i] == VK_PRESENT_MODE_MAILBOX_KHR) pm = pms[i];
    }
#endif
    if (!(caps.supportedUsageFlags & VK_IMAGE_USAGE_TRANSFER_DST_BIT)) {
        fprintf(stderr, "[RSX vulkan] the swap chain cannot be a blit destination\n");
        return -1;
    }
    VkSwapchainCreateInfoKHR ci = { VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR };
    ci.surface = s_surface;
    ci.minImageCount = caps.minImageCount < 3 ? 3 : caps.minImageCount;
    if (caps.maxImageCount && ci.minImageCount > caps.maxImageCount) ci.minImageCount = caps.maxImageCount;
    ci.imageFormat = sf.format; ci.imageColorSpace = sf.colorSpace;
    VkSurfaceTransformFlagBitsKHR xform = caps.currentTransform;
    VkExtent2D log_ext = caps.currentExtent;
    VkExtent2D img_ext = log_ext;
#ifdef __ANDROID__
    {
        static int use_pt = -1;
        if (use_pt < 0) { const char* e = getenv("RSX_VK_PRETRANSFORM"); use_pt = !(e && e[0] == '0'); }
        const VkSurfaceTransformFlagsKHR pure_rot =
            VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR | VK_SURFACE_TRANSFORM_ROTATE_90_BIT_KHR |
            VK_SURFACE_TRANSFORM_ROTATE_180_BIT_KHR | VK_SURFACE_TRANSFORM_ROTATE_270_BIT_KHR;
        if (use_pt && (caps.supportedUsageFlags & VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT) && (xform & pure_rot)) {
            s_pretransform_on = 1;
            if (xform == VK_SURFACE_TRANSFORM_ROTATE_90_BIT_KHR ||
                xform == VK_SURFACE_TRANSFORM_ROTATE_270_BIT_KHR) {
                img_ext.width = log_ext.height;
                img_ext.height = log_ext.width;
            }
        } else {
            s_pretransform_on = 0;
            xform = (caps.supportedTransforms & VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR)
                        ? VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR : caps.currentTransform;
        }
    }
#else
    s_pretransform_on = 0;
#endif
    ci.imageExtent = img_ext;
    ci.imageArrayLayers = 1;
    ci.imageUsage = VK_IMAGE_USAGE_TRANSFER_DST_BIT | (caps.supportedUsageFlags & VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT);
    ci.imageSharingMode = VK_SHARING_MODE_EXCLUSIVE;
    ci.preTransform = xform;
    ci.compositeAlpha = VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR;
    if (!(caps.supportedCompositeAlpha & VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR)) {
        if (caps.supportedCompositeAlpha & VK_COMPOSITE_ALPHA_INHERIT_BIT_KHR)
            ci.compositeAlpha = VK_COMPOSITE_ALPHA_INHERIT_BIT_KHR;
        else if (caps.supportedCompositeAlpha & VK_COMPOSITE_ALPHA_PRE_MULTIPLIED_BIT_KHR)
            ci.compositeAlpha = VK_COMPOSITE_ALPHA_PRE_MULTIPLIED_BIT_KHR;
        else if (caps.supportedCompositeAlpha & VK_COMPOSITE_ALPHA_POST_MULTIPLIED_BIT_KHR)
            ci.compositeAlpha = VK_COMPOSITE_ALPHA_POST_MULTIPLIED_BIT_KHR;
    }
    ci.presentMode = pm; ci.clipped = VK_TRUE;
    ci.oldSwapchain = s_swap;
    VkSwapchainKHR sw = VK_NULL_HANDLE;
    if (vkCreateSwapchainKHR(s_dev, &ci, NULL, &sw) != VK_SUCCESS) {
#ifdef __ANDROID__
        eng_destroy_swap_views();
#endif
        if (s_swap) { vkDestroySwapchainKHR(s_dev, s_swap, NULL); s_swap = VK_NULL_HANDLE; }
        s_swap_n = 0;
        return -1;
    }
#ifdef __ANDROID__
    eng_destroy_swap_views();
#endif
    if (s_swap) vkDestroySwapchainKHR(s_dev, s_swap, NULL);
    s_swap = sw;
    s_swap_fmt = sf.format; s_swap_ext = img_ext; s_swap_log_ext = log_ext; s_swap_transform = xform;
    s_swap_n = 8;
    vkGetSwapchainImagesKHR(s_dev, s_swap, &s_swap_n, s_swap_img);
    for (u32 i = 0; i < s_swap_n; i++) {
        s_swap_layout[i] = VK_IMAGE_LAYOUT_UNDEFINED;
#ifdef __ANDROID__
        if (caps.supportedUsageFlags & VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT)
            s_swap_view[i] = make_view(s_swap_img[i], s_swap_fmt, VK_IMAGE_VIEW_TYPE_2D, VK_IMAGE_ASPECT_COLOR_BIT, 1, 1, k_identity);
#endif
        if (!s_sem_done[i]) {
            VkSemaphoreCreateInfo si = { VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO };
            vkCreateSemaphore(s_dev, &si, NULL, &s_sem_done[i]);
        }
    }
    fprintf(stderr, "[rsx engine/vulkan] swapchain: %ux%u (logical %ux%u, xform=0x%x, pretransform=%d, hw_shadow=%d)\n",
            s_swap_ext.width, s_swap_ext.height, s_swap_log_ext.width, s_swap_log_ext.height,
            (unsigned)s_swap_transform, s_pretransform_on, s_hw_shadow_ok);
    return 0;
}

static const char kHelperVS[] =
    "struct VSOut { float4 pos : SV_Position; float2 uv : TEXCOORD0; };\n"
    "VSOut main(uint vid : SV_VertexID) {\n"
    "    float2 p = float2((vid << 1) & 2, vid & 2);\n"
    "    VSOut o; o.pos = float4(p * 2.0 - 1.0, 0.0, 1.0); o.uv = float2(p.x, 1.0 - p.y); return o;\n"
    "}\n";
static const char kHelperDepthPS[] =
    "Texture2D<float> dsrc : register(t0);\n"
    "struct VSOut { float4 pos : SV_Position; float2 uv : TEXCOORD0; };\n"
    "float main(VSOut i) : SV_Target { return dsrc.Load(int3(i.pos.xy, 0)); }\n";
static const char kHelperPackPS[] =
    "Texture2D<float> dsrc : register(t0);\n"
    "struct VSOut { float4 pos : SV_Position; float2 uv : TEXCOORD0; };\n"
    "float4 main(VSOut i) : SV_Target {\n"
    "    uint v = uint(saturate(dsrc.Load(int3(i.pos.xy, 0))) * 16777215.0 + 0.5);\n"
    "    return float4(float((v >> 8) & 255u), float(v & 255u), 0.0, float((v >> 16) & 255u)) / 255.0;\n"
    "}\n";

static const char kHelperCopyPS[] =
    "Texture2D<float4> src : register(t0);\n"
    "struct VSOut { float4 pos : SV_Position; float2 uv : TEXCOORD0; };\n"
    "float4 main(VSOut i) : SV_Target { return src.Load(int3(i.pos.xy, 0)); }\n";
static const char kHelperSwapPS[] =
    "Texture2D<float4> src : register(t0);\n"
    "SamplerState smp : register(s0);\n"
    "cbuffer SwapConst : register(b1) { float4 c0; float4 c1; };\n"
    "struct VSOut { float4 pos : SV_Position; float2 uv : TEXCOORD0; };\n"
    "float4 main(VSOut i) : SV_Target {\n"
    "    float2 u = float2(c0.x + c0.y * i.uv.x + c0.z * i.uv.y,\n"
    "                      c1.x + c1.y * i.uv.x + c1.z * i.uv.y);\n"
    "    return src.SampleLevel(smp, u, 0);\n"
    "}\n";
static const char kHelperSwapRcasPS[] =
    "Texture2D<float4> src : register(t0);\n"
    "SamplerState smp : register(s0);\n"
    "cbuffer SwapConst : register(b1) { float4 c0; float4 c1; };\n"
    "struct VSOut { float4 pos : SV_Position; float2 uv : TEXCOORD0; };\n"
    "float3 rcas_tex(int2 p, int2 last) {\n"
    "    return saturate(src.Load(int3(clamp(p, int2(0, 0), last), 0)).rgb);\n"
    "}\n"
    "float4 main(VSOut i) : SV_Target {\n"
    "    float2 u = float2(c0.x + c0.y * i.uv.x + c0.z * i.uv.y,\n"
    "                      c1.x + c1.y * i.uv.x + c1.z * i.uv.y);\n"
    "    uint w, h; src.GetDimensions(w, h);\n"
    "    const int2 last = int2((int)w - 1, (int)h - 1);\n"
    "    const int2 sp = clamp((int2)floor(u * float2((float)w, (float)h)), int2(0, 0), last);\n"
    "    const float3 b = rcas_tex(sp + int2( 0, -1), last);\n"
    "    const float3 d = rcas_tex(sp + int2(-1,  0), last);\n"
    "    const float3 e = rcas_tex(sp, last);\n"
    "    const float3 f = rcas_tex(sp + int2( 1,  0), last);\n"
    "    const float3 h4 = rcas_tex(sp + int2( 0,  1), last);\n"
    "    const float3 mn4 = min(min(b, d), min(f, h4));\n"
    "    const float3 mx4 = max(max(b, d), max(f, h4));\n"
    "    const float3 hitMin = min(mn4, e) / max(4.0 * mx4, float3(1e-5, 1e-5, 1e-5));\n"
    "    const float3 hitMax = (1.0 - max(mx4, e)) / min(4.0 * mn4 - 4.0, float3(-1e-5, -1e-5, -1e-5));\n"
    "    const float3 lobe3 = max(-hitMin, hitMax);\n"
    "    const float lobe = max(-0.1875, min(max(lobe3.r, max(lobe3.g, lobe3.b)), 0.0)) * c0.w;\n"
    "    const float3 c = saturate((lobe * (b + d + f + h4) + e) / (4.0 * lobe + 1.0));\n"
    "    return float4(c, 1.0);\n"
    "}\n";

static VkPipeline eng_helper_pso(VkShaderModule ps, VkFormat rt, VkSampleCountFlagBits samples)
{
    if (!s_helper_vs || !ps) return VK_NULL_HANDLE;
    EngPipeline p; memset(&p, 0, sizeof p);
    p.vs = s_helper_vs; p.fs = ps; p.nattr = 0; p.stride = 16; p.rt_count = 1; p.rt_fmt = rt;
    p.rs.color_mask = 0xFFFFFFFFu;
    p.no_depth = 1;
    return eng_build_pso(&p, 2, ps, samples, 0);
}

static void eng_release_device_inner(int destroy_window);

static int eng_init_device_once(int try_custom)
{
    __atomic_store_n(&s_gpu_hang_dumped, 0, __ATOMIC_RELEASE);
    if (eng_load_vulkan(try_custom) != 0) return -1;
    u32 api = VK_API_VERSION_1_0;
    if (vkEnumerateInstanceVersion) vkEnumerateInstanceVersion(&api);
    if (api < VK_API_VERSION_1_1) { fprintf(stderr, "[RSX vulkan] the loader is Vulkan %u.%u; 1.1+ is needed\n", VK_API_VERSION_MAJOR(api), VK_API_VERSION_MINOR(api)); return -1; }

    const char* exts[8]; u32 next = 0;
#ifdef _WIN32
    if (!s_headless) { exts[next++] = VK_KHR_SURFACE_EXTENSION_NAME; exts[next++] = VK_KHR_WIN32_SURFACE_EXTENSION_NAME; }
#elif defined(__ANDROID__)
    if (!s_headless) { exts[next++] = VK_KHR_SURFACE_EXTENSION_NAME; exts[next++] = VK_KHR_ANDROID_SURFACE_EXTENSION_NAME; }
#else
    /* the surface extensions SDL needs for this window (X11 or Wayland) */
    if (!s_headless) {
        unsigned n = 0;
        if (!SDL_Vulkan_GetInstanceExtensions(s_hwnd, &n, NULL) || n > 6 ||
            !SDL_Vulkan_GetInstanceExtensions(s_hwnd, &n, exts)) {
            fprintf(stderr, "[RSX vulkan] SDL_Vulkan_GetInstanceExtensions: %s\n", SDL_GetError());
            return -1;
        }
        next = n;
    }
#endif
    /* The HDR colour spaces (RSX_HDR): offered by the surface only with this. */
    if (!s_headless) {
        u32 n = 0; vkEnumerateInstanceExtensionProperties(NULL, &n, NULL);
        VkExtensionProperties* ep = (VkExtensionProperties*)calloc(n ? n : 1, sizeof *ep);
        if (ep && vkEnumerateInstanceExtensionProperties(NULL, &n, ep) == VK_SUCCESS &&
            has_ext(ep, n, VK_EXT_SWAPCHAIN_COLOR_SPACE_EXTENSION_NAME))
            exts[next++] = VK_EXT_SWAPCHAIN_COLOR_SPACE_EXTENSION_NAME;
        free(ep);
    }
    const char* layers[1]; u32 nlay = 0;
    const int validate = getenv("RSX_VK_VALIDATION") && getenv("RSX_VK_VALIDATION")[0] == '1';
    if (validate) {
        u32 n = 0; vkEnumerateInstanceLayerProperties(&n, NULL);
        VkLayerProperties* lp = (VkLayerProperties*)calloc(n ? n : 1, sizeof *lp);
        vkEnumerateInstanceLayerProperties(&n, lp);
        for (u32 i = 0; i < n; i++) if (!strcmp(lp[i].layerName, "VK_LAYER_KHRONOS_validation")) layers[nlay++] = lp[i].layerName, i = n;
        if (nlay) layers[0] = "VK_LAYER_KHRONOS_validation";
        free(lp);
        exts[next++] = VK_EXT_DEBUG_UTILS_EXTENSION_NAME;
        if (!nlay) fprintf(stderr, "[RSX vulkan] RSX_VK_VALIDATION: the validation layer is not installed\n");
    }
    VkApplicationInfo app = { VK_STRUCTURE_TYPE_APPLICATION_INFO };
    app.pApplicationName = "ps3recomp"; app.pEngineName = "ps3recomp";
    app.apiVersion = api >= VK_API_VERSION_1_3 ? VK_API_VERSION_1_3 : (api >= VK_API_VERSION_1_2 ? VK_API_VERSION_1_2 : VK_API_VERSION_1_1);
    VkInstanceCreateInfo ici = { VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO };
    ici.pApplicationInfo = &app;
    ici.enabledExtensionCount = next; ici.ppEnabledExtensionNames = exts;
    ici.enabledLayerCount = nlay; ici.ppEnabledLayerNames = layers;
    VKCHECK(vkCreateInstance(&ici, NULL, &s_inst), "vkCreateInstance");
#define VK_LOAD_I(n) n = (PFN_##n)vkGetInstanceProcAddr(s_inst, #n);
    VK_INSTANCE_FNS(VK_LOAD_I)
#undef VK_LOAD_I
    if (validate) {
        vkCreateDebugUtilsMessengerEXT = (PFN_vkCreateDebugUtilsMessengerEXT)vkGetInstanceProcAddr(s_inst, "vkCreateDebugUtilsMessengerEXT");
        vkDestroyDebugUtilsMessengerEXT = (PFN_vkDestroyDebugUtilsMessengerEXT)vkGetInstanceProcAddr(s_inst, "vkDestroyDebugUtilsMessengerEXT");
        if (vkCreateDebugUtilsMessengerEXT) {
            VkDebugUtilsMessengerCreateInfoEXT di = { VK_STRUCTURE_TYPE_DEBUG_UTILS_MESSENGER_CREATE_INFO_EXT };
            di.messageSeverity = VK_DEBUG_UTILS_MESSAGE_SEVERITY_WARNING_BIT_EXT | VK_DEBUG_UTILS_MESSAGE_SEVERITY_ERROR_BIT_EXT;
            di.messageType = VK_DEBUG_UTILS_MESSAGE_TYPE_GENERAL_BIT_EXT | VK_DEBUG_UTILS_MESSAGE_TYPE_VALIDATION_BIT_EXT |
                             VK_DEBUG_UTILS_MESSAGE_TYPE_PERFORMANCE_BIT_EXT;
            di.pfnUserCallback = eng_debug_cb;
            vkCreateDebugUtilsMessengerEXT(s_inst, &di, NULL, &s_dbg);
        }
    }
    if (!s_headless) {
#ifdef _WIN32
        VkWin32SurfaceCreateInfoKHR si = { VK_STRUCTURE_TYPE_WIN32_SURFACE_CREATE_INFO_KHR };
        si.hinstance = GetModuleHandle(NULL); si.hwnd = s_hwnd;
        VKCHECK(vkCreateWin32SurfaceKHR(s_inst, &si, NULL, &s_surface), "vkCreateWin32SurfaceKHR");
#elif defined(__ANDROID__)
        if (!eng_android_create_surface(s_hwnd, s_inst, &s_surface)) {
            fprintf(stderr, "[RSX vulkan] eng_android_create_surface failed\n");
            return -1;
        }
#else
        if (!SDL_Vulkan_CreateSurface(s_hwnd, s_inst, &s_surface)) {
            fprintf(stderr, "[RSX vulkan] SDL_Vulkan_CreateSurface: %s\n", SDL_GetError());
            return -1;
        }
#endif
    }

    /* A device with Vulkan 1.3 and a graphics queue that can present; a
     * discrete GPU first. */
    u32 nd = 0; vkEnumeratePhysicalDevices(s_inst, &nd, NULL);
    VkPhysicalDevice devs[16]; if (nd > 16) nd = 16;
    vkEnumeratePhysicalDevices(s_inst, &nd, devs);
    int best = -1, best_score = -1; u32 best_q = 0;
    for (u32 i = 0; i < nd; i++) {
        VkPhysicalDeviceProperties pr; vkGetPhysicalDeviceProperties(devs[i], &pr);
        if (pr.apiVersion < VK_API_VERSION_1_1) continue;
        u32 nq = 0; vkGetPhysicalDeviceQueueFamilyProperties(devs[i], &nq, NULL);
        VkQueueFamilyProperties qp[16]; if (nq > 16) nq = 16;
        vkGetPhysicalDeviceQueueFamilyProperties(devs[i], &nq, qp);
        for (u32 q = 0; q < nq; q++) {
            if (!(qp[q].queueFlags & VK_QUEUE_GRAPHICS_BIT)) continue;
            VkBool32 pres = VK_TRUE;
            if (s_surface) vkGetPhysicalDeviceSurfaceSupportKHR(devs[i], q, s_surface, &pres);
            if (!pres) continue;
            const int score = pr.deviceType == VK_PHYSICAL_DEVICE_TYPE_DISCRETE_GPU ? 2 :
                              pr.deviceType == VK_PHYSICAL_DEVICE_TYPE_INTEGRATED_GPU ? 1 : 0;
            if (score > best_score) { best = (int)i; best_score = score; best_q = q; }
            break;
        }
    }
    if (best < 0) { fprintf(stderr, "[RSX vulkan] no Vulkan 1.3 device with a graphics queue\n"); return -1; }
    s_phys = devs[best]; s_qfam = best_q;
    vkGetPhysicalDeviceProperties(s_phys, &s_props);
    vkGetPhysicalDeviceMemoryProperties(s_phys, &s_memprops);
    s_driver_id = 0;
    if (s_props.apiVersion >= VK_API_VERSION_1_1 && vkGetPhysicalDeviceProperties2) {
        VkPhysicalDeviceDriverProperties dp = { VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_DRIVER_PROPERTIES };
        VkPhysicalDeviceProperties2 p2 = { VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_PROPERTIES_2 };
        p2.pNext = &dp;
        vkGetPhysicalDeviceProperties2(s_phys, &p2);
        s_driver_id = (u32)dp.driverID;
    }
    s_is_turnip = (s_driver_id == 18u /* VK_DRIVER_ID_MESA_TURNIP */) ||
                  (strstr(s_props.deviceName, "Turnip") != NULL) ||
                  (s_props.vendorID == 0x5143u && strstr(s_props.deviceName, "(git-") != NULL);
    u32 q_ts_bits = 0;
    {
        u32 nqf = 0; vkGetPhysicalDeviceQueueFamilyProperties(s_phys, &nqf, NULL);
        VkQueueFamilyProperties qfp[16]; if (nqf > 16) nqf = 16;
        vkGetPhysicalDeviceQueueFamilyProperties(s_phys, &nqf, qfp);
        if (s_qfam < nqf) q_ts_bits = qfp[s_qfam].timestampValidBits;
    }
    fprintf(stderr, "[rsx engine/vulkan] device: %s (Vulkan %u.%u.%u, drv_id=%u, turnip=%d)\n", s_props.deviceName,
            VK_API_VERSION_MAJOR(s_props.apiVersion), VK_API_VERSION_MINOR(s_props.apiVersion), VK_API_VERSION_PATCH(s_props.apiVersion),
            s_driver_id, s_is_turnip);
#ifdef __ANDROID__
    if (dod3_boot_set_stage) dod3_boot_set_stage(75, s_props.deviceName);
#endif
#ifdef __ANDROID__
    const int is_adreno8_stock = (s_props.vendorID == 0x5143u) && !s_is_turnip &&
        (strstr(s_props.deviceName, "Adreno (TM) 8") != NULL ||
         strstr(s_props.deviceName, "Adreno 8") != NULL);
#endif
    {
#ifdef __ANDROID__
        const VkFormat pref_d = VK_FORMAT_D24_UNORM_S8_UINT;
        const VkFormat alt_d  = VK_FORMAT_D32_SFLOAT_S8_UINT;
#else
        const VkFormat pref_d = VK_FORMAT_D32_SFLOAT_S8_UINT;
        const VkFormat alt_d  = VK_FORMAT_D24_UNORM_S8_UINT;
#endif
        const VkFormatFeatureFlags need_both =
            VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT | VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT;
        const VkFormatFeatureFlags need_att = VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT;
        VkFormatProperties fp_pref = {0}, fp_alt = {0};
        vkGetPhysicalDeviceFormatProperties(s_phys, pref_d, &fp_pref);
        vkGetPhysicalDeviceFormatProperties(s_phys, alt_d, &fp_alt);
        if ((fp_pref.optimalTilingFeatures & need_both) == need_both) {
            s_depth_fmt = pref_d;
            s_depth_linear_ok = (fp_pref.optimalTilingFeatures & VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT) ? 1 : 0;
            s_hw_shadow_ok = 1;
        } else if ((fp_alt.optimalTilingFeatures & need_both) == need_both) {
            s_depth_fmt = alt_d;
            s_depth_linear_ok = (fp_alt.optimalTilingFeatures & VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT) ? 1 : 0;
            s_hw_shadow_ok = 1;
        } else if ((fp_pref.optimalTilingFeatures & need_att) == need_att) {
            s_depth_fmt = pref_d;
        } else if ((fp_alt.optimalTilingFeatures & need_att) == need_att) {
            s_depth_fmt = alt_d;
        } else {
            fprintf(stderr, "[RSX vulkan] neither D24_UNORM_S8_UINT nor D32_SFLOAT_S8_UINT depth/stencil format is supported\n");
            return -1;
        }
        {
            const char* hs = getenv("RSX_VK_HW_SHADOW");
#ifdef __ANDROID__
            /* Non-Turnip defaults to hw_shadow=1 (de-aliased rsx_tex0..15 verified on POCO F3 Stock)
             * except Qualcomm Stock Adreno 8xx (kept 0 by default for driver safety; override =1/=0). */
            if (hs && hs[0] == '0') s_hw_shadow_ok = 0;
            else if (hs && hs[0] == '1') { /* keep probed s_hw_shadow_ok */ }
            else if (is_adreno8_stock) s_hw_shadow_ok = 0;
#else
            if (hs && hs[0] == '0') s_hw_shadow_ok = 0;
#endif
        }
    }

    u32 ne = 0; vkEnumerateDeviceExtensionProperties(s_phys, NULL, &ne, NULL);
    VkExtensionProperties* ep = (VkExtensionProperties*)calloc(ne ? ne : 1, sizeof *ep);
    vkEnumerateDeviceExtensionProperties(s_phys, NULL, &ne, ep);
    const char* dext[12]; u32 ndext = 0;
    if (!s_headless) dext[ndext++] = VK_KHR_SWAPCHAIN_EXTENSION_NAME;
    const int has_eds_ext = has_ext(ep, ne, "VK_EXT_extended_dynamic_state");
#ifdef VK_EXT_GRAPHICS_PIPELINE_LIBRARY_EXTENSION_NAME
    const int has_gpl_ext_gpl = has_ext(ep, ne, VK_EXT_GRAPHICS_PIPELINE_LIBRARY_EXTENSION_NAME);
    const int has_gpl_ext_pl  = has_ext(ep, ne, VK_KHR_PIPELINE_LIBRARY_EXTENSION_NAME);
    const int has_gpl_ext = has_gpl_ext_gpl;
#else
    const int has_gpl_ext_gpl = 0, has_gpl_ext_pl = 0, has_gpl_ext = 0;
#endif
    {
        const char* gm = getenv("RSX_GPU_MARKERS");
        s_gpu_markers_on = (gm && gm[0] == '1') ? 1 : 0;
    }
#ifdef VK_AMD_BUFFER_MARKER_EXTENSION_NAME
    const int has_amd_marker_ext = (s_gpu_markers_on && has_ext(ep, ne, VK_AMD_BUFFER_MARKER_EXTENSION_NAME)) ? 1 : 0;
    if (has_amd_marker_ext) dext[ndext++] = VK_AMD_BUFFER_MARKER_EXTENSION_NAME;
#else
    const int has_amd_marker_ext = 0;
#endif
    (void)has_amd_marker_ext;
#ifdef __ANDROID__
    s_has_maint5 = 0;
#else
    s_has_maint5 = has_ext(ep, ne, "VK_KHR_maintenance5");
    if (s_has_maint5) dext[ndext++] = "VK_KHR_maintenance5";   /* point size 1 without the shader writing it */
#endif
    free(ep);

    VkPhysicalDeviceVulkan13Features f13 = { VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_3_FEATURES };
    VkPhysicalDeviceVulkan12Features f12 = { VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_2_FEATURES };
    VkPhysicalDeviceMaintenance5FeaturesKHR fm5 = { VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_MAINTENANCE_5_FEATURES_KHR };
    VkPhysicalDeviceExtendedDynamicStateFeaturesEXT feds = { VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_EXTENDED_DYNAMIC_STATE_FEATURES_EXT };
#ifdef VK_EXT_GRAPHICS_PIPELINE_LIBRARY_EXTENSION_NAME
    VkPhysicalDeviceGraphicsPipelineLibraryFeaturesEXT fgpl = { VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_GRAPHICS_PIPELINE_LIBRARY_FEATURES_EXT };
#endif
    VkPhysicalDeviceFeatures2 f2 = { VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_FEATURES_2 };
    const u32 eff_api = app.apiVersion < s_props.apiVersion ? app.apiVersion : s_props.apiVersion;
    const int is_v13 = eff_api >= VK_API_VERSION_1_3;
    const int is_v12 = eff_api >= VK_API_VERSION_1_2;
    {
        void* q_tail = NULL;
#ifdef VK_EXT_GRAPHICS_PIPELINE_LIBRARY_EXTENSION_NAME
        if (has_gpl_ext) { fgpl.pNext = q_tail; q_tail = &fgpl; }
#endif
        if (has_eds_ext || is_v13) { feds.pNext = q_tail; q_tail = &feds; }
        if (s_has_maint5) { fm5.pNext = q_tail; q_tail = &fm5; }
        if (is_v13) { f13.pNext = q_tail; q_tail = &f13; }
        if (is_v12) { f12.pNext = q_tail; q_tail = &f12; }
        f2.pNext = q_tail;
    }
    vkGetPhysicalDeviceFeatures2(s_phys, &f2);
    {
        const char* eds_env = getenv("RSX_VK_EDS");
        int eds_want = !(eds_env && eds_env[0] == '0');
#ifdef __ANDROID__
        if (!(eds_env && eds_env[0] == '1') && is_adreno8_stock) eds_want = 0;
#endif
        s_has_eds = ((has_eds_ext || is_v13) && feds.extendedDynamicState && eds_want) ? 1 : 0;
        if (s_has_eds && !is_v13 && has_eds_ext) dext[ndext++] = "VK_EXT_extended_dynamic_state";
    }
#ifdef VK_EXT_GRAPHICS_PIPELINE_LIBRARY_EXTENSION_NAME
    {
        const char* gpl_env = getenv("RSX_VK_GPL");
#ifdef __ANDROID__
        const int gpl_want = (gpl_env && gpl_env[0] == '0') ? 0
                           : (gpl_env && gpl_env[0] == '2') ? 1
                           : (s_is_turnip ? 1 : 0);
#else
        const int gpl_want = (gpl_env && gpl_env[0] == '1') ? 1 : 0;
#endif
        s_has_gpl = (has_gpl_ext && fgpl.graphicsPipelineLibrary && gpl_want) ? 1 : 0;
        if (gpl_env && gpl_env[0] != '0') {
            fprintf(stderr, "[rsx engine/vulkan] gpl_probe: ext_gpl=%d ext_pl=%d feat=%d want=%d eff_api=%u.%u\n",
                    has_gpl_ext_gpl, has_gpl_ext_pl, (int)fgpl.graphicsPipelineLibrary, gpl_want,
                    VK_API_VERSION_MAJOR(eff_api), VK_API_VERSION_MINOR(eff_api));
        }
        if (s_has_gpl) {
            if (has_gpl_ext_pl) dext[ndext++] = VK_KHR_PIPELINE_LIBRARY_EXTENSION_NAME;
            dext[ndext++] = VK_EXT_GRAPHICS_PIPELINE_LIBRARY_EXTENSION_NAME;
        }
    }
#else
    s_has_gpl = 0;
#endif
#ifdef __ANDROID__
    {
        const char* dr = getenv("RSX_VK_DYN_RENDER");
        const char* tl = getenv("RSX_VK_TIMELINE");
        s_has_dyn_rendering = (dr && dr[0] == '1' && is_v13 && f13.dynamicRendering) ? 1 : 0;
        /* Adreno 830 / Qualcomm libllvm-qgl crashes in vkCreateGraphicsPipelines when dynamic primitive topology is used without explicit feature enablement */
        s_has_dyn_topo      = 0;
        /* Default to VkFence ring on Android (avoid Adreno 730/740 timeline semaphore hangs); override with RSX_VK_TIMELINE=1 */
        s_has_timeline      = (tl && tl[0] == '1' && is_v12 && f12.timelineSemaphore) ? 1 : 0;
    }
#else
    s_has_dyn_rendering = is_v13 && f13.dynamicRendering ? 1 : 0;
    s_has_dyn_topo      = is_v13 ? 1 : 0;
    s_has_timeline      = is_v12 && f12.timelineSemaphore ? 1 : 0;
#endif
    s_has_bc            = f2.features.textureCompressionBC ? 1 : 0;
    {
        const VkFormatFeatureFlags need_srgb = VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT | VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT;
        VkFormatProperties fps = {0};
        vkGetPhysicalDeviceFormatProperties(s_phys, VK_FORMAT_R8G8B8A8_SRGB, &fps);
        s_has_srgb_rgba8 = (fps.optimalTilingFeatures & need_srgb) == need_srgb ? 1 : 0;
        vkGetPhysicalDeviceFormatProperties(s_phys, VK_FORMAT_BC1_RGBA_SRGB_BLOCK, &fps);
        const int bc1_ok = (fps.optimalTilingFeatures & need_srgb) == need_srgb;
        vkGetPhysicalDeviceFormatProperties(s_phys, VK_FORMAT_BC2_SRGB_BLOCK, &fps);
        const int bc2_ok = (fps.optimalTilingFeatures & need_srgb) == need_srgb;
        vkGetPhysicalDeviceFormatProperties(s_phys, VK_FORMAT_BC3_SRGB_BLOCK, &fps);
        const int bc3_ok = (fps.optimalTilingFeatures & need_srgb) == need_srgb;
        s_has_srgb_bc = (s_has_bc && bc1_ok && bc2_ok && bc3_ok) ? 1 : 0;
        const char* hsrgb = getenv("RSX_VK_HW_SRGB");
        const int srgb_want = !(hsrgb && hsrgb[0] == '0');
        s_hw_srgb_ok = (srgb_want && s_has_srgb_rgba8 && (!s_has_bc || s_has_srgb_bc)) ? 1 : 0;
    }
    s_has_mirror_clamp  = (is_v12 && f12.samplerMirrorClampToEdge) ? 1 : 0;
    {
        const char* db = getenv("RSX_VK_DEPTH_BOUNDS");
        s_has_depth_bounds = (f2.features.depthBounds && !(db && db[0] == '0')) ? 1 : 0;
    }
    {
        s_zin_preserve = 0;
        int dev_zin = 0;
        if (is_v12 && vkGetPhysicalDeviceProperties2) {
            VkPhysicalDeviceVulkan12Properties p12 = { VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_2_PROPERTIES };
            VkPhysicalDeviceProperties2 p2 = { VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_PROPERTIES_2 };
            p2.pNext = &p12;
            vkGetPhysicalDeviceProperties2(s_phys, &p2);
            dev_zin = p12.shaderSignedZeroInfNanPreserveFloat32 ? 1 : 0;
            s_zin_preserve = dev_zin;
        }
        const char* zn = getenv("RSX_VK_PRESERVE_NAN");
        if (zn && (zn[0] == '0' || zn[0] == '1')) s_zin_preserve = (zn[0] == '1');
        fprintf(stderr, "[rsx engine/vulkan] shaders keep NaN and infinity (SignedZeroInfNanPreserve): %s%s\n",
                s_zin_preserve ? "yes" : "no", dev_zin ? "" : " (the device does not offer it)");
    }
    fprintf(stderr, "[rsx engine/vulkan] caps: bc=%d dyn_render=%d timeline=%d dyn_topo=%d eds=%d turnip=%d gpl=%d hw_shadow=%d hw_srgb=%d mirror_clamp=%d depth_bounds=%d depth=%d\n",
            s_has_bc, s_has_dyn_rendering, s_has_timeline, s_has_dyn_topo, s_has_eds, s_is_turnip, s_has_gpl, s_hw_shadow_ok, s_hw_srgb_ok, s_has_mirror_clamp, s_has_depth_bounds,
            s_depth_fmt == VK_FORMAT_D24_UNORM_S8_UINT ? 24 : 32);
    VkPhysicalDeviceVulkan13Features e13 = { VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_3_FEATURES };
    VkPhysicalDeviceVulkan12Features e12 = { VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_2_FEATURES };
    VkPhysicalDeviceMaintenance5FeaturesKHR em5 = { VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_MAINTENANCE_5_FEATURES_KHR };
    VkPhysicalDeviceExtendedDynamicStateFeaturesEXT eeds = { VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_EXTENDED_DYNAMIC_STATE_FEATURES_EXT };
#ifdef VK_EXT_GRAPHICS_PIPELINE_LIBRARY_EXTENSION_NAME
    VkPhysicalDeviceGraphicsPipelineLibraryFeaturesEXT egpl = { VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_GRAPHICS_PIPELINE_LIBRARY_FEATURES_EXT };
#endif
    VkPhysicalDeviceFeatures2 e2 = { VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_FEATURES_2 };
    {
        void* d_tail = NULL;
#ifdef VK_EXT_GRAPHICS_PIPELINE_LIBRARY_EXTENSION_NAME
        if (s_has_gpl) {
            egpl.graphicsPipelineLibrary = VK_TRUE;
            egpl.pNext = d_tail;
            d_tail = &egpl;
        }
#endif
        if (s_has_eds) {
            eeds.extendedDynamicState = VK_TRUE;
            eeds.pNext = d_tail;
            d_tail = &eeds;
        }
        if (s_has_maint5 && fm5.maintenance5) {
            em5.maintenance5 = VK_TRUE;
            em5.pNext = d_tail;
            d_tail = &em5;
        }
        if (is_v13) {
            e13.dynamicRendering = s_has_dyn_rendering ? VK_TRUE : VK_FALSE;
            e13.pNext = d_tail;
            d_tail = &e13;
        }
        if (is_v12) {
            e12.timelineSemaphore = s_has_timeline ? VK_TRUE : VK_FALSE;
            e12.samplerMirrorClampToEdge = f12.samplerMirrorClampToEdge;
            e12.pNext = d_tail;
            d_tail = &e12;
        }
        e2.pNext = d_tail;
    }
    e2.features.textureCompressionBC = f2.features.textureCompressionBC;
#ifdef __ANDROID__
    e2.features.occlusionQueryPrecise = VK_FALSE;
    s_query_precise = 0;
#else
    e2.features.occlusionQueryPrecise = f2.features.occlusionQueryPrecise;
    s_query_precise = f2.features.occlusionQueryPrecise ? 1 : 0;
#endif
    e2.features.independentBlend = f2.features.independentBlend;
    s_has_independent_blend = f2.features.independentBlend ? 1 : 0;
    if (!s_has_independent_blend) s_hdr_highlights = 0;
    {
        VkFormatProperties fp16 = {0};
        vkGetPhysicalDeviceFormatProperties(s_phys, VK_FORMAT_R16_UNORM, &fp16);
        s_has_r16_unorm = (fp16.optimalTilingFeatures & VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT) ? 1 : 0;
        memset(&fp16, 0, sizeof fp16);
        vkGetPhysicalDeviceFormatProperties(s_phys, VK_FORMAT_R16G16_UNORM, &fp16);
        s_has_r16g16_unorm = (fp16.optimalTilingFeatures & VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT) ? 1 : 0;
    }
    e2.features.samplerAnisotropy = f2.features.samplerAnisotropy;
    e2.features.depthBounds = s_has_depth_bounds ? VK_TRUE : VK_FALSE;
    s_has_aniso = f2.features.samplerAnisotropy ? 1 : 0;
    const float prio = 1.0f;
    VkDeviceQueueCreateInfo qi = { VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO };
    qi.queueFamilyIndex = s_qfam; qi.queueCount = 1; qi.pQueuePriorities = &prio;
    VkDeviceCreateInfo dci = { VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO };
    dci.pNext = &e2;
    dci.queueCreateInfoCount = 1; dci.pQueueCreateInfos = &qi;
    dci.enabledExtensionCount = ndext; dci.ppEnabledExtensionNames = dext;
    VKCHECK(vkCreateDevice(s_phys, &dci, NULL, &s_dev), "vkCreateDevice");
#define VK_LOAD_D(n) n = (PFN_##n)vkGetDeviceProcAddr(s_dev, #n);
    VK_DEVICE_FNS(VK_LOAD_D)
#undef VK_LOAD_D
    if (s_has_timeline && (!vkWaitSemaphores || !vkGetSemaphoreCounterValue)) s_has_timeline = 0;
    if (s_has_depth_bounds && !vkCmdSetDepthBounds) s_has_depth_bounds = 0;
#ifdef VK_AMD_BUFFER_MARKER_EXTENSION_NAME
    s_vkCmdWriteBufferMarkerAMD = has_amd_marker_ext
        ? (PFN_vkCmdWriteBufferMarkerAMD)vkGetDeviceProcAddr(s_dev, "vkCmdWriteBufferMarkerAMD")
        : NULL;
#endif
    {
        const char* gp = getenv("RSX_GPU_PROFILE");
        s_gpu_profile_on = (gp && gp[0] == '1' && q_ts_bits > 0 && s_props.limits.timestampPeriod > 0.0f) ? 1 : 0;
    }
    if (s_has_eds) {
        s_vkCmdSetCullMode = (PFN_vkCmdSetCullModeEXT)vkGetDeviceProcAddr(s_dev, is_v13 ? "vkCmdSetCullMode" : "vkCmdSetCullModeEXT");
        if (!s_vkCmdSetCullMode) s_vkCmdSetCullMode = (PFN_vkCmdSetCullModeEXT)vkGetDeviceProcAddr(s_dev, "vkCmdSetCullModeEXT");
        s_vkCmdSetFrontFace = (PFN_vkCmdSetFrontFaceEXT)vkGetDeviceProcAddr(s_dev, is_v13 ? "vkCmdSetFrontFace" : "vkCmdSetFrontFaceEXT");
        if (!s_vkCmdSetFrontFace) s_vkCmdSetFrontFace = (PFN_vkCmdSetFrontFaceEXT)vkGetDeviceProcAddr(s_dev, "vkCmdSetFrontFaceEXT");
        s_vkCmdSetDepthTestEnable = (PFN_vkCmdSetDepthTestEnableEXT)vkGetDeviceProcAddr(s_dev, is_v13 ? "vkCmdSetDepthTestEnable" : "vkCmdSetDepthTestEnableEXT");
        if (!s_vkCmdSetDepthTestEnable) s_vkCmdSetDepthTestEnable = (PFN_vkCmdSetDepthTestEnableEXT)vkGetDeviceProcAddr(s_dev, "vkCmdSetDepthTestEnableEXT");
        s_vkCmdSetDepthWriteEnable = (PFN_vkCmdSetDepthWriteEnableEXT)vkGetDeviceProcAddr(s_dev, is_v13 ? "vkCmdSetDepthWriteEnable" : "vkCmdSetDepthWriteEnableEXT");
        if (!s_vkCmdSetDepthWriteEnable) s_vkCmdSetDepthWriteEnable = (PFN_vkCmdSetDepthWriteEnableEXT)vkGetDeviceProcAddr(s_dev, "vkCmdSetDepthWriteEnableEXT");
        s_vkCmdSetDepthCompareOp = (PFN_vkCmdSetDepthCompareOpEXT)vkGetDeviceProcAddr(s_dev, is_v13 ? "vkCmdSetDepthCompareOp" : "vkCmdSetDepthCompareOpEXT");
        if (!s_vkCmdSetDepthCompareOp) s_vkCmdSetDepthCompareOp = (PFN_vkCmdSetDepthCompareOpEXT)vkGetDeviceProcAddr(s_dev, "vkCmdSetDepthCompareOpEXT");
        if (!s_vkCmdSetCullMode || !s_vkCmdSetFrontFace || !s_vkCmdSetDepthTestEnable || !s_vkCmdSetDepthWriteEnable || !s_vkCmdSetDepthCompareOp) {
            s_has_eds = 0;
        }
    }
    s_engine_backend.set_depth_bounds = s_has_depth_bounds ? eng_set_depth_bounds : NULL;
    s_engine_backend.set_dynamic_state = eng_set_dynamic_state;
    s_engine_backend.dynamic_state_flags = RSX_BE_DYN_STENCIL_MASKS | (s_has_eds ? RSX_BE_DYN_CULL_DEPTH : 0u);
    s_pending.depth_bounds_min = 0.0f;
    s_pending.depth_bounds_max = 1.0f;
    s_pending.s_func_mask = 0xFFu;
    s_pending.s_write_mask = 0xFFu;
    s_pending.eds_cull = (u8)VK_CULL_MODE_NONE;
    s_pending.eds_front = (u8)VK_FRONT_FACE_CLOCKWISE;
    s_pending.eds_depth_func = (u8)VK_COMPARE_OP_ALWAYS;
    vkGetDeviceQueue(s_dev, s_qfam, 0, &s_queue);
    eng_pso_cache_init();
#ifdef __ANDROID__
    if (dod3_boot_set_stage) dod3_boot_set_stage(90, NULL);
#endif

    /* The timeline (Vulkan 1.2+) or VkFence ring (Vulkan 1.1), per-slot pools, query pools and semaphores. */
    memset(s_slot_fence, 0, sizeof s_slot_fence);
    memset(s_slot_fence_armed, 0, sizeof s_slot_fence_armed);
    s_fence_value = 0;
    s_fence_done = 0;
    if (s_has_timeline) {
        VkSemaphoreTypeCreateInfo st = { VK_STRUCTURE_TYPE_SEMAPHORE_TYPE_CREATE_INFO };
        st.semaphoreType = VK_SEMAPHORE_TYPE_TIMELINE;
        VkSemaphoreCreateInfo sci = { VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO };
        sci.pNext = &st;
        VKCHECK(vkCreateSemaphore(s_dev, &sci, NULL, &s_timeline), "timeline semaphore");
    } else {
        VkFenceCreateInfo fci = { VK_STRUCTURE_TYPE_FENCE_CREATE_INFO };
        fci.flags = VK_FENCE_CREATE_SIGNALED_BIT;
        for (int i = 0; i < ENG_FRAMES; i++)
            VKCHECK(vkCreateFence(s_dev, &fci, NULL, &s_vk_fence[i]), "slot fence");
        VKCHECK(vkCreateFence(s_dev, &fci, NULL, &s_aux_fence), "aux fence");
    }
    VkCommandPoolCreateInfo cpi = { VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO };
    cpi.queueFamilyIndex = s_qfam; cpi.flags = VK_COMMAND_POOL_CREATE_TRANSIENT_BIT;
    VkDescriptorPoolSize ps[3] = {
        { VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER_DYNAMIC, 2 * ENG_SETS_PER_SLOT },
        { VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE, 35 * ENG_SETS_PER_SLOT },
        { VK_DESCRIPTOR_TYPE_SAMPLER, 36 * ENG_SETS_PER_SLOT } };
    VkDescriptorPoolCreateInfo dpi = { VK_STRUCTURE_TYPE_DESCRIPTOR_POOL_CREATE_INFO };
    dpi.maxSets = ENG_SETS_PER_SLOT; dpi.poolSizeCount = 3; dpi.pPoolSizes = ps;
    VkQueryPoolCreateInfo qpi = { VK_STRUCTURE_TYPE_QUERY_POOL_CREATE_INFO };
    qpi.queryType = VK_QUERY_TYPE_OCCLUSION; qpi.queryCount = ENG_QUERIES_PER_SLOT;
    for (int i = 0; i < ENG_FRAMES; i++) {
        VKCHECK(vkCreateCommandPool(s_dev, &cpi, NULL, &s_pool[i]), "command pool");
        VkCommandBufferAllocateInfo ai = { VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO };
        ai.commandPool = s_pool[i]; ai.level = VK_COMMAND_BUFFER_LEVEL_PRIMARY; ai.commandBufferCount = 1;
        VKCHECK(vkAllocateCommandBuffers(s_dev, &ai, &s_cmdbuf[i]), "command buffer");
        VKCHECK(vkCreateDescriptorPool(s_dev, &dpi, NULL, &s_dpool[i]), "descriptor pool");
        VKCHECK(vkCreateQueryPool(s_dev, &qpi, NULL, &s_qpool[i]), "query pool");
        s_qbuf[i] = make_buffer((VkDeviceSize)ENG_QUERIES_PER_SLOT * 8u, VK_BUFFER_USAGE_TRANSFER_DST_BIT, HOST_MEM, &s_qmem[i]);
        if (!s_qbuf[i]) return -1;
        s_qmap[i] = (u64*)mem_ptr(&s_qmem[i]);
        s_tpool[i] = VK_NULL_HANDLE;
        s_t_armed[i] = 0;
        if (s_gpu_profile_on) {
            VkQueryPoolCreateInfo tpi = { VK_STRUCTURE_TYPE_QUERY_POOL_CREATE_INFO };
            tpi.queryType = VK_QUERY_TYPE_TIMESTAMP; tpi.queryCount = 2;
            if (vkCreateQueryPool(s_dev, &tpi, NULL, &s_tpool[i]) != VK_SUCCESS)
                s_tpool[i] = VK_NULL_HANDLE;
        }
        VkSemaphoreCreateInfo bsi = { VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO };
        VKCHECK(vkCreateSemaphore(s_dev, &bsi, NULL, &s_sem_acq[i]), "semaphore");
    }
    if (s_gpu_markers_on) {
        s_marker_buf = make_buffer(16u, VK_BUFFER_USAGE_TRANSFER_DST_BIT, HOST_MEM, &s_marker_mem);
        if (s_marker_buf) {
            s_marker_map = (volatile u32*)mem_ptr(&s_marker_mem);
            if (s_marker_map) memset((void*)s_marker_map, 0, 16u);
        }
    }
    VKCHECK(vkCreateCommandPool(s_dev, &cpi, NULL, &s_aux_pool), "aux command pool");
    { VkCommandBufferAllocateInfo ai = { VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO };
      ai.commandPool = s_aux_pool; ai.level = VK_COMMAND_BUFFER_LEVEL_PRIMARY; ai.commandBufferCount = 1;
      VKCHECK(vkAllocateCommandBuffers(s_dev, &ai, &s_aux_cmd), "aux command buffer"); }

    /* The one set layout and pipeline layout (rsx_shader_spirv.h's plan). */
    VkDescriptorSetLayoutBinding b[2 + 1 + 15 + 4 + 1 + 4 + 1]; u32 nb = 0;
#define BIND(bn, type, cnt, stages) do { VkDescriptorSetLayoutBinding* x = &b[nb++]; memset(x, 0, sizeof *x); \
        x->binding = (bn); x->descriptorType = (type); x->descriptorCount = (cnt); x->stageFlags = (stages); } while (0)
    BIND(RSX_SPV_BIND_VS_CB, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER_DYNAMIC, 1, VK_SHADER_STAGE_VERTEX_BIT);
    BIND(RSX_SPV_BIND_FS_CB, VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER_DYNAMIC, 1, VK_SHADER_STAGE_FRAGMENT_BIT);
    BIND(RSX_SPV_BIND_FS_TEX, VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE, 16, VK_SHADER_STAGE_FRAGMENT_BIT);
    for (u32 u = 1; u < 16; u++) BIND(RSX_SPV_BIND_FS_TEX + u, VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE, 1, VK_SHADER_STAGE_FRAGMENT_BIT);
    for (u32 u = 0; u < 4; u++) BIND(RSX_SPV_BIND_VS_TEX + u, VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE, 1, VK_SHADER_STAGE_VERTEX_BIT);
    BIND(RSX_SPV_BIND_FS_SAMP, VK_DESCRIPTOR_TYPE_SAMPLER, 16, VK_SHADER_STAGE_FRAGMENT_BIT);
    for (u32 u = 0; u < 4; u++) BIND(RSX_SPV_BIND_VS_SAMP + u, VK_DESCRIPTOR_TYPE_SAMPLER, 1, VK_SHADER_STAGE_VERTEX_BIT);
    if (s_hw_shadow_ok) BIND(RSX_SPV_BIND_FS_CSAMP, VK_DESCRIPTOR_TYPE_SAMPLER, 16, VK_SHADER_STAGE_FRAGMENT_BIT);
#undef BIND
    VkDescriptorSetLayoutCreateInfo dli = { VK_STRUCTURE_TYPE_DESCRIPTOR_SET_LAYOUT_CREATE_INFO };
    dli.bindingCount = nb; dli.pBindings = b;
    VKCHECK(vkCreateDescriptorSetLayout(s_dev, &dli, NULL, &s_dsl), "descriptor set layout");
    VkPipelineLayoutCreateInfo pli = { VK_STRUCTURE_TYPE_PIPELINE_LAYOUT_CREATE_INFO };
    pli.setLayoutCount = 1; pli.pSetLayouts = &s_dsl;
    VKCHECK(vkCreatePipelineLayout(s_dev, &pli, NULL, &s_pl), "pipeline layout");
    if (vkCreateDescriptorUpdateTemplate && vkUpdateDescriptorSetWithTemplate) {
        VkDescriptorUpdateTemplateEntry te[2 + 1 + 15 + 4 + 1 + 4 + 1];
        u32 nte = 0;
#define TE(bn, elem, cnt, type, off, st) do { \
            VkDescriptorUpdateTemplateEntry* e = &te[nte++]; \
            e->dstBinding = (bn); e->dstArrayElement = (elem); e->descriptorCount = (cnt); \
            e->descriptorType = (type); e->offset = (off); e->stride = (st); } while (0)
        TE(RSX_SPV_BIND_VS_CB,   0, 1,  VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER_DYNAMIC, offsetof(EngSetTemplateData, vs_cb),  sizeof(VkDescriptorBufferInfo));
        TE(RSX_SPV_BIND_FS_CB,   0, 1,  VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER_DYNAMIC, offsetof(EngSetTemplateData, fs_cb),  sizeof(VkDescriptorBufferInfo));
        TE(RSX_SPV_BIND_FS_TEX,  0, 16, VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE,          offsetof(EngSetTemplateData, fs_tex), sizeof(VkDescriptorImageInfo));
        for (u32 u = 1; u < 16; u++)
            TE(RSX_SPV_BIND_FS_TEX + u, 0, 1, VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE, offsetof(EngSetTemplateData, fs_tex) + u * sizeof(VkDescriptorImageInfo), sizeof(VkDescriptorImageInfo));
        for (u32 u = 0; u < 4; u++)
            TE(RSX_SPV_BIND_VS_TEX + u, 0, 1, VK_DESCRIPTOR_TYPE_SAMPLED_IMAGE, offsetof(EngSetTemplateData, vs_tex) + u * sizeof(VkDescriptorImageInfo), sizeof(VkDescriptorImageInfo));
        TE(RSX_SPV_BIND_FS_SAMP, 0, 16, VK_DESCRIPTOR_TYPE_SAMPLER,                offsetof(EngSetTemplateData, fs_smp), sizeof(VkDescriptorImageInfo));
        for (u32 u = 0; u < 4; u++)
            TE(RSX_SPV_BIND_VS_SAMP + u, 0, 1, VK_DESCRIPTOR_TYPE_SAMPLER, offsetof(EngSetTemplateData, vs_smp) + u * sizeof(VkDescriptorImageInfo), sizeof(VkDescriptorImageInfo));
        if (s_hw_shadow_ok) TE(RSX_SPV_BIND_FS_CSAMP, 0, 16, VK_DESCRIPTOR_TYPE_SAMPLER,               offsetof(EngSetTemplateData, fs_smp), sizeof(VkDescriptorImageInfo));
#undef TE
        VkDescriptorUpdateTemplateCreateInfo tuci = { VK_STRUCTURE_TYPE_DESCRIPTOR_UPDATE_TEMPLATE_CREATE_INFO };
        tuci.descriptorUpdateEntryCount = nte;
        tuci.pDescriptorUpdateEntries = te;
        tuci.templateType = VK_DESCRIPTOR_UPDATE_TEMPLATE_TYPE_DESCRIPTOR_SET;
        tuci.descriptorSetLayout = s_dsl;
        if (vkCreateDescriptorUpdateTemplate(s_dev, &tuci, NULL, &s_dut) != VK_SUCCESS)
            s_dut = VK_NULL_HANDLE;
    }

    /* Shared bits: a zero constant buffer, a point sampler, the null textures. */
    s_zero_buf = make_buffer(ENG_UBO_RANGE, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT, HOST_MEM, &s_zero_mem);
    if (!s_zero_buf) return -1;
    memset(mem_ptr(&s_zero_mem), 0, ENG_UBO_RANGE);
    /* The HDR pass's constants (eng_helper_constants): 256 bytes a frame slot,
     * read through the fragment buffer's whole range. */
    s_hdr_cb = make_buffer(ENG_FRAMES * 512u + ENG_UBO_RANGE, VK_BUFFER_USAGE_UNIFORM_BUFFER_BIT, HOST_MEM, &s_hdr_cb_mem);
    if (s_hdr_cb) memset(mem_ptr(&s_hdr_cb_mem), 0, ENG_FRAMES * 512u + ENG_UBO_RANGE);
    { VkSamplerCreateInfo si = { VK_STRUCTURE_TYPE_SAMPLER_CREATE_INFO };
      si.addressModeU = si.addressModeV = si.addressModeW = VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE;
      si.maxAnisotropy = 1.0f;
      VKCHECK(vkCreateSampler(s_dev, &si, NULL, &s_point_sampler), "sampler");
      si.magFilter = si.minFilter = VK_FILTER_LINEAR;
      VKCHECK(vkCreateSampler(s_dev, &si, NULL, &s_linear_sampler), "sampler"); }
    s_null_tex = eng_image(OBJ_TEXTURE, VK_FORMAT_R8G8B8A8_UNORM, 1, 1, 1, 1, VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_DST_BIT);
    s_null_cube = eng_image(OBJ_TEXTURE, VK_FORMAT_R8G8B8A8_UNORM, 1, 1, 1, 6, VK_IMAGE_USAGE_SAMPLED_BIT | VK_IMAGE_USAGE_TRANSFER_DST_BIT);
    if (!s_null_tex || !s_null_cube) return -1;
    s_obj[s_null_tex - 1].view = make_view(s_obj[s_null_tex - 1].img, VK_FORMAT_R8G8B8A8_UNORM, VK_IMAGE_VIEW_TYPE_2D, VK_IMAGE_ASPECT_COLOR_BIT, 1, 1, k_identity);
    s_obj[s_null_cube - 1].view = make_view(s_obj[s_null_cube - 1].img, VK_FORMAT_R8G8B8A8_UNORM, VK_IMAGE_VIEW_TYPE_CUBE, VK_IMAGE_ASPECT_COLOR_BIT, 1, 6, k_identity);
    s_null_view_2d = s_obj[s_null_tex - 1].view;
    s_null_view_cube = s_obj[s_null_cube - 1].view;
    {   /* Cleared to black and put in the read layout once. */
        vkResetCommandPool(s_dev, s_aux_pool, 0);
        VkCommandBufferBeginInfo bi = { VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO };
        vkBeginCommandBuffer(s_aux_cmd, &bi);
        s_cmd = s_aux_cmd;
        const u32 nulls[2] = { s_null_tex, s_null_cube };
        for (int k = 0; k < 2; k++) {
            EngObj* o = &s_obj[nulls[k] - 1];
            obj_layout(o, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL); bar_flush();
            VkClearColorValue cv; memset(&cv, 0, sizeof cv);
            VkImageSubresourceRange rg = { VK_IMAGE_ASPECT_COLOR_BIT, 0, 1, 0, o->faces };
            vkCmdClearColorImage(s_cmd, o->img, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, &cv, 1, &rg);
            obj_layout(o, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL);
        }
        bar_flush();
        vkEndCommandBuffer(s_aux_cmd);
        VK_STAGE_SET(4);
    const u64 f = ++s_fence_value;
        VkSubmitInfo si = { VK_STRUCTURE_TYPE_SUBMIT_INFO };
        si.commandBufferCount = 1; si.pCommandBuffers = &s_aux_cmd;
        memset(s_slot_fence, 0, sizeof s_slot_fence);
    memset(s_slot_fence_armed, 0, sizeof s_slot_fence_armed);
    s_fence_value = 0;
    s_fence_done = 0;
    if (s_has_timeline) {
            VkTimelineSemaphoreSubmitInfo ts = { VK_STRUCTURE_TYPE_TIMELINE_SEMAPHORE_SUBMIT_INFO };
            ts.signalSemaphoreValueCount = 1; ts.pSignalSemaphoreValues = &f;
            si.pNext = &ts;
            si.signalSemaphoreCount = 1; si.pSignalSemaphores = &s_timeline;
            VKCHECK(vkQueueSubmit(s_queue, 1, &si, VK_NULL_HANDLE), "init submit");
            fence_wait(f);
        } else {
            vkResetFences(s_dev, 1, &s_aux_fence);
            VKCHECK(vkQueueSubmit(s_queue, 1, &si, s_aux_fence), "init submit");
            vkWaitForFences(s_dev, 1, &s_aux_fence, VK_TRUE, 2000000000ull);
            if (f > s_fence_done) s_fence_done = f;
        }
    }

    /* The depth resolve helpers. */
    s_helper_vs = eng_module(kHelperVS, RSX_SPV_STAGE_VERTEX, "helper vs");
    s_helper_ps_depth = eng_module(kHelperDepthPS, RSX_SPV_STAGE_FRAGMENT, "helper depth");
    s_helper_ps_pack = eng_module(kHelperPackPS, RSX_SPV_STAGE_FRAGMENT, "helper pack");
    s_helper_ps_copy = eng_module(kHelperCopyPS, RSX_SPV_STAGE_FRAGMENT, "helper copy");
    s_helper_ps_swap = eng_module(kHelperSwapPS, RSX_SPV_STAGE_FRAGMENT, "present swap");
    s_helper_ps_swap_rcas = eng_module(kHelperSwapRcasPS, RSX_SPV_STAGE_FRAGMENT, "present swap rcas");
    s_depth_pso = eng_helper_pso(s_helper_ps_depth, VK_FORMAT_R32_SFLOAT, VK_SAMPLE_COUNT_1_BIT);
    s_depth_pack_pso = eng_helper_pso(s_helper_ps_pack, VK_FORMAT_R8G8B8A8_UNORM, VK_SAMPLE_COUNT_1_BIT);
    /* The present passes (rsx_present_passes.h), each with its entry renamed
     * main and its sampler at s0 -- here a linear one bound in the set. */
    { const char* ents[2] = { "float4 ps_fxaa(", "float4 ps_blit_area(" };
      VkPipeline* out[2] = { &s_fxaa_pso, &s_area_pso };
      for (int k = 0; k < 2; k++) {
          size_t n = strlen(kPresentHLSL);
          char* t = (char*)malloc(n + 16);
          if (!t) continue;
          memcpy(t, kPresentHLSL, n + 1);
          char* r = strstr(t, "register(s1)"); if (r) r[10] = '0';
          char* f = strstr(t, ents[k]);
          if (f) {   /* "float4 ps_xxx(" -> "float4 main(" */
              const size_t from = strlen(ents[k]);
              memmove(f + 12, f + from, strlen(f + from) + 1);
              memcpy(f, "float4 main(", 12);
              *out[k] = eng_helper_pso(eng_module(t, RSX_SPV_STAGE_FRAGMENT, k ? "present blit" : "present fxaa"),
                                       VK_FORMAT_R8G8B8A8_UNORM, VK_SAMPLE_COUNT_1_BIT);
          }
          free(t);
      } }
    s_fsr_easu_pso = eng_helper_pso(eng_module(kPresentFsrEasuHLSL, RSX_SPV_STAGE_FRAGMENT, "present fsr easu"),
                                    VK_FORMAT_R8G8B8A8_UNORM, VK_SAMPLE_COUNT_1_BIT);
    s_fsr_rcas_pso = eng_helper_pso(eng_module(kPresentFsrRcasHLSL, RSX_SPV_STAGE_FRAGMENT, "present fsr rcas"),
                                    VK_FORMAT_R8G8B8A8_UNORM, VK_SAMPLE_COUNT_1_BIT);
    if (s_props.vendorID == 0x5143u) {
        s_sgsr2_pso = eng_helper_pso(eng_module(kPresentSgsr2HLSL, RSX_SPV_STAGE_FRAGMENT, "present sgsr2"),
                                     VK_FORMAT_R8G8B8A8_UNORM, VK_SAMPLE_COUNT_1_BIT);
    } else {
        s_sgsr2_pso = VK_NULL_HANDLE;
    }
    fprintf(stderr, "[rsx engine/vulkan] Upscaler pipelines: easu=%s rcas=%s sgsr2=%s\n",
            s_fsr_easu_pso ? "ready" : "FAILED",
            s_fsr_rcas_pso ? "ready" : "FAILED",
            s_props.vendorID != 0x5143u ? "skipped(non-Adreno)" : (s_sgsr2_pso ? "ready" : "FAILED"));
    /* RSX_HDR's present pass (kPresentHdrHLSL): its entry renamed main, its
     * sampler at s0 and its constants at b1, the fragment stage's buffer. Its
     * pipeline is made for the swap chain's format (eng_hdr_pso). */
    eng_read_hdr();
    if (!s_headless) {
        size_t n = strlen(kPresentHdrHLSL);
        char* t = (char*)malloc(n + 16);
        if (t) {
            memcpy(t, kPresentHdrHLSL, n + 1);
            char* r = strstr(t, "register(s1)"); if (r) r[10] = '0';
            r = strstr(t, "register(b0)"); if (r) r[10] = '1';
            char* f = strstr(t, "float4 ps_blit_area_hdr(");
            if (f) {
                const size_t from = strlen("float4 ps_blit_area_hdr(");
                memmove(f + 12, f + from, strlen(f + from) + 1);
                memcpy(f, "float4 main(", 12);
                s_present_hdr_ps = eng_module(t, RSX_SPV_STAGE_FRAGMENT, "present hdr");
            }
            free(t);
        }
        if (s_hdr_want && !s_present_hdr_ps) fprintf(stderr, "[rsx engine/vulkan] HDR: its present pass did not build; the picture stays SDR\n");
    }

    if (!s_headless && eng_swapchain_create() != 0) { fprintf(stderr, "[RSX vulkan] swap chain creation failed\n"); return -1; }
    return 0;
}

static int eng_init_device(void)
{
#ifdef __ANDROID__
    if (dod3_vk_has_custom_driver && dod3_vk_has_custom_driver()) {
        if (dod3_vk_write_probe_lock) dod3_vk_write_probe_lock();
        if (eng_init_device_once(1) == 0) {
            if (dod3_vk_apply_turbo_if_wanted) dod3_vk_apply_turbo_if_wanted();
            if (dod3_vk_set_device_id) dod3_vk_set_device_id(s_props.deviceID);
            if (dod3_vk_set_active_info) {
                dod3_vk_set_active_info(s_props.deviceName, s_props.vendorID, s_props.driverVersion, 1, NULL);
            }
            return 0;
        }
        fprintf(stderr, "[rsx engine/vulkan] custom driver '%s' failed; falling back to system driver\n",
                dod3_vk_custom_driver_name ? dod3_vk_custom_driver_name() : "?");
        eng_release_device_inner(0);
        eng_unload_vulkan();
        if (dod3_vk_force_system_pipeline_cache) dod3_vk_force_system_pipeline_cache();
        if (eng_init_device_once(0) != 0) return -1;
        if (dod3_vk_apply_turbo_if_wanted) dod3_vk_apply_turbo_if_wanted();
        if (dod3_vk_set_device_id) dod3_vk_set_device_id(s_props.deviceID);
        if (dod3_vk_set_active_info) {
            dod3_vk_set_active_info(s_props.deviceName, s_props.vendorID, s_props.driverVersion, 0, "init_failed");
        }
        if (dod3_vk_clear_probe_lock) dod3_vk_clear_probe_lock();
        s_probe_cleared = 1;
        return 0;
    }
    if (eng_init_device_once(0) != 0) return -1;
    if (dod3_vk_apply_turbo_if_wanted) dod3_vk_apply_turbo_if_wanted();
    if (dod3_vk_set_device_id) dod3_vk_set_device_id(s_props.deviceID);
    if (dod3_vk_set_active_info) {
        dod3_vk_set_active_info(s_props.deviceName, s_props.vendorID, s_props.driverVersion, 0, NULL);
    }
    return 0;
#else
    return eng_init_device_once(0);
#endif
}

static void eng_shutdown(void* user)
{
    (void)user;
    memset(s_q_inited, 0, sizeof s_q_inited);
    memset(s_q_max_used, 0, sizeof s_q_max_used);
    if (s_dev) vkDeviceWaitIdle(s_dev);
    eng_pso_cache_save(1);
    for (u32 i = 0; i < s_obj_count; i++) if (s_obj[i].kind) eng_obj_destroy(&s_obj[i]);
    s_obj_count = s_obj_free_count = s_retired_count = 0;
    for (u32 i = 0; i < s_pipe_count; i++) {
        for (int k = 0; k < 5; k++) {
            if (s_pipe[i].pso[k]) vkDestroyPipeline(s_dev, s_pipe[i].pso[k], NULL);
            if (s_pipe[i].pso1[k]) vkDestroyPipeline(s_dev, s_pipe[i].pso1[k], NULL);
            if (s_pipe[i].psoh[k]) vkDestroyPipeline(s_dev, s_pipe[i].psoh[k], NULL);
        }
        free(s_pipe[i].ps_plain);
    }
    s_pipe_count = 0;
    for (u32 i = 0; i < s_mod_count; i++) vkDestroyShaderModule(s_dev, s_mod[i].mod, NULL);
    s_mod_count = 0;
    for (u32 i = 0; i < s_samp_count; i++) vkDestroySampler(s_dev, s_samp[i].smp, NULL);
    memset(s_samp_hash, 0, sizeof s_samp_hash);
    s_samp_count = s_view_count = s_rec_count = 0;
    s_rec_uploads = 0; s_rec_uses_vtex = 0; s_pending_vtex_mask = 0;
    for (u32 i = 0; i < s_buf_count; i++) if (s_buf[i]) { vkDestroyBuffer(s_dev, s_buf[i], NULL); mem_free(&s_buf_mem[i]); s_buf[i] = VK_NULL_HANDLE; }
    for (u32 i = 0; i < s_buf_pool_n; i++) { vkDestroyBuffer(s_dev, s_buf_pool[i].buf, NULL); mem_free(&s_buf_pool[i].mem); }
    s_buf_pool_n = 0; s_buf_count = s_buf_free_count = 0;
    for (int i = 0; i < ENG_STAGE_POOL; i++) eng_stage_free(&s_stage[i]);
    s_chain_n = 0;
    for (int i = 0; i < ENG_MAX_SUBMITS; i++) { free(s_sub[i].q_vis); free(s_sub[i].reports); memset(&s_sub[i], 0, sizeof s_sub[i]); }
    s_vs_cb_seq = ~0u; s_vis_npending = 0; s_fallback_n = 0; s_dsnap_npool = 0;
    s_active = 0;
}

static void eng_release_device_inner(int destroy_window)
{
    if (!destroy_window && s_dev && (s_obj_count || s_pipe_count || s_mod_count || s_samp_count || s_buf_count || s_buf_pool_n)) {
        eng_shutdown(NULL);
    }
    if (s_inst) {
        if (s_dev) {
            vkDeviceWaitIdle(s_dev);
            if (s_depth_pso) { vkDestroyPipeline(s_dev, s_depth_pso, NULL); s_depth_pso = VK_NULL_HANDLE; }
            if (s_depth_pack_pso) { vkDestroyPipeline(s_dev, s_depth_pack_pso, NULL); s_depth_pack_pso = VK_NULL_HANDLE; }
            if (s_point_sampler) { vkDestroySampler(s_dev, s_point_sampler, NULL); s_point_sampler = VK_NULL_HANDLE; }
            if (s_linear_sampler) { vkDestroySampler(s_dev, s_linear_sampler, NULL); s_linear_sampler = VK_NULL_HANDLE; }
            if (s_fxaa_pso) { vkDestroyPipeline(s_dev, s_fxaa_pso, NULL); s_fxaa_pso = VK_NULL_HANDLE; }
            if (s_area_pso) { vkDestroyPipeline(s_dev, s_area_pso, NULL); s_area_pso = VK_NULL_HANDLE; }
            if (s_fsr_easu_pso) { vkDestroyPipeline(s_dev, s_fsr_easu_pso, NULL); s_fsr_easu_pso = VK_NULL_HANDLE; }
            if (s_fsr_rcas_pso) { vkDestroyPipeline(s_dev, s_fsr_rcas_pso, NULL); s_fsr_rcas_pso = VK_NULL_HANDLE; }
            if (s_sgsr2_pso) { vkDestroyPipeline(s_dev, s_sgsr2_pso, NULL); s_sgsr2_pso = VK_NULL_HANDLE; }
            if (s_present_hdr_pso) { vkDestroyPipeline(s_dev, s_present_hdr_pso, NULL); s_present_hdr_pso = VK_NULL_HANDLE; }
            s_present_hdr_ps = VK_NULL_HANDLE;
            if (s_swap_pso) { vkDestroyPipeline(s_dev, s_swap_pso, NULL); s_swap_pso = VK_NULL_HANDLE; }
            if (s_swap_rcas_pso) { vkDestroyPipeline(s_dev, s_swap_rcas_pso, NULL); s_swap_rcas_pso = VK_NULL_HANDLE; }
            s_helper_ps_swap = VK_NULL_HANDLE;
            s_helper_ps_swap_rcas = VK_NULL_HANDLE;
            if (s_helper_vs) s_helper_vs = VK_NULL_HANDLE;
            if (s_helper_ps_depth) s_helper_ps_depth = VK_NULL_HANDLE;
            if (s_helper_ps_pack) s_helper_ps_pack = VK_NULL_HANDLE;
            if (s_helper_ps_copy) s_helper_ps_copy = VK_NULL_HANDLE;
            if (s_zero_buf) { vkDestroyBuffer(s_dev, s_zero_buf, NULL); s_zero_buf = VK_NULL_HANDLE; }
            if (s_hdr_cb) { vkDestroyBuffer(s_dev, s_hdr_cb, NULL); s_hdr_cb = VK_NULL_HANDLE; }
            if (s_rb_buf) { vkDestroyBuffer(s_dev, s_rb_buf, NULL); s_rb_buf = VK_NULL_HANDLE; }
            if (s_marker_buf) { vkDestroyBuffer(s_dev, s_marker_buf, NULL); s_marker_buf = VK_NULL_HANDLE; s_marker_map = NULL; }
            if (s_pl) { vkDestroyPipelineLayout(s_dev, s_pl, NULL); s_pl = VK_NULL_HANDLE; }
            if (s_dut && vkDestroyDescriptorUpdateTemplate) { vkDestroyDescriptorUpdateTemplate(s_dev, s_dut, NULL); s_dut = VK_NULL_HANDLE; }
            if (s_dsl) { vkDestroyDescriptorSetLayout(s_dev, s_dsl, NULL); s_dsl = VK_NULL_HANDLE; }
            for (int i = 0; i < ENG_FRAMES; i++) {
                if (s_pool[i]) { vkDestroyCommandPool(s_dev, s_pool[i], NULL); s_pool[i] = VK_NULL_HANDLE; }
                s_cmdbuf[i] = VK_NULL_HANDLE;
                if (s_dpool[i]) { vkDestroyDescriptorPool(s_dev, s_dpool[i], NULL); s_dpool[i] = VK_NULL_HANDLE; }
                s_dpool_gen[i] = 0; s_dpool_used[i] = 0; s_set_gen[i] = 1;
                if (s_qpool[i]) { vkDestroyQueryPool(s_dev, s_qpool[i], NULL); s_qpool[i] = VK_NULL_HANDLE; }
                if (s_tpool[i]) { vkDestroyQueryPool(s_dev, s_tpool[i], NULL); s_tpool[i] = VK_NULL_HANDLE; }
                s_t_armed[i] = 0;
                if (s_qbuf[i]) { vkDestroyBuffer(s_dev, s_qbuf[i], NULL); s_qbuf[i] = VK_NULL_HANDLE; }
                if (s_sem_acq[i]) { vkDestroySemaphore(s_dev, s_sem_acq[i], NULL); s_sem_acq[i] = VK_NULL_HANDLE; }
            }
            memset(s_set_cache, 0, sizeof s_set_cache);
            s_desc_inval_gen = 1;
            for (int i = 0; i < 8; i++) if (s_sem_done[i]) { vkDestroySemaphore(s_dev, s_sem_done[i], NULL); s_sem_done[i] = VK_NULL_HANDLE; }
            if (s_aux_pool) { vkDestroyCommandPool(s_dev, s_aux_pool, NULL); s_aux_pool = VK_NULL_HANDLE; s_aux_cmd = VK_NULL_HANDLE; }
            if (s_timeline) { vkDestroySemaphore(s_dev, s_timeline, NULL); s_timeline = VK_NULL_HANDLE; }
            for (int i = 0; i < ENG_FRAMES; i++) {
                if (s_vk_fence[i]) vkDestroyFence(s_dev, s_vk_fence[i], NULL);
                s_vk_fence[i] = VK_NULL_HANDLE;
                s_slot_fence[i] = 0;
                s_slot_fence_armed[i] = 0;
            }
            s_fence_value = 0; s_fence_done = 0;
            if (s_aux_fence) { vkDestroyFence(s_dev, s_aux_fence, NULL); s_aux_fence = VK_NULL_HANDLE; }
            eng_gpl_clear();
            eng_fb_drain_all();
            for (u32 i = 0; i < s_fb_count; i++) if (s_fb_cache[i].fb) vkDestroyFramebuffer(s_dev, s_fb_cache[i].fb, NULL);
            s_fb_count = 0;
            for (u32 i = 0; i < s_rp_count; i++) if (s_rp_cache[i].rp) vkDestroyRenderPass(s_dev, s_rp_cache[i].rp, NULL);
            s_rp_count = 0;
            for (int i = 0; i < 2; i++) if (s_swap_rp[i]) { vkDestroyRenderPass(s_dev, s_swap_rp[i], NULL); s_swap_rp[i] = VK_NULL_HANDLE; }
#ifdef __ANDROID__
            eng_destroy_swap_views();
#endif
            if (s_swap) { vkDestroySwapchainKHR(s_dev, s_swap, NULL); s_swap = VK_NULL_HANDLE; }
            for (u32 b = 0; b < s_nblk; b++) if (s_blk[b].mem) { vkFreeMemory(s_dev, s_blk[b].mem, NULL); free(s_blk[b].fr); }
            memset(s_blk, 0, sizeof s_blk); s_nblk = 0;
            eng_pso_cache_save(1);
            AcquireSRWLockExclusive(&s_pso_lock);
            if (s_pso_cache) { vkDestroyPipelineCache(s_dev, s_pso_cache, NULL); s_pso_cache = VK_NULL_HANDLE; }
            ReleaseSRWLockExclusive(&s_pso_lock);
            vkDestroyDevice(s_dev, NULL);
            s_dev = VK_NULL_HANDLE;
        }
        if (s_surface) { vkDestroySurfaceKHR(s_inst, s_surface, NULL); s_surface = VK_NULL_HANDLE; }
        if (s_dbg && vkDestroyDebugUtilsMessengerEXT) { vkDestroyDebugUtilsMessengerEXT(s_inst, s_dbg, NULL); s_dbg = VK_NULL_HANDLE; }
        vkDestroyInstance(s_inst, NULL);
    }
    s_inst = VK_NULL_HANDLE; s_phys = VK_NULL_HANDLE; s_dev = VK_NULL_HANDLE;
    s_surface = VK_NULL_HANDLE; s_swap = VK_NULL_HANDLE; s_queue = VK_NULL_HANDLE;
    s_cmd = VK_NULL_HANDLE;
    s_null_tex = 0; s_null_cube = 0; s_null_view_2d = VK_NULL_HANDLE; s_null_view_cube = VK_NULL_HANDLE;
    s_plane_obj = 0; s_plane_surface = 0;
    s_aa_obj = 0; s_area_obj = 0; s_hdr_obj = 0;
    s_fsr_easu_obj[0] = s_fsr_easu_obj[1] = 0; s_fsr_rcas_obj = 0;
    s_ready = 0;
    rsx_hdr_display_release();
    if (destroy_window) {
#ifdef _WIN32
        if (s_hwnd) { DestroyWindow(s_hwnd); s_hwnd = NULL; }
#else
        if (s_hwnd) {
#ifdef __ANDROID__
            SDL_DelEventWatch(eng_sdl_lifecycle_watch, NULL);
            atomic_store_explicit(&s_fg_turbo_pending, 0, memory_order_release);
#endif
            SDL_DestroyWindow(s_hwnd);
            s_hwnd = NULL;
        }
#endif
    }
}

static void eng_release_device(void)
{
    eng_release_device_inner(1);
}

/* ---- public API ---------------------------------------------------------------------- */

int rsx_vulkan_engine_wanted(void)
{
    const char* b = getenv("RSX_BACKEND");
    return b && !_stricmp(b, "vulkan");
}

int rsx_vulkan_engine_init(u32 width, u32 height, const char* title)
{
    if (!rsx_hlsl_to_spirv_available()) { fprintf(stderr, "[RSX vulkan] built without glslang\n"); return -1; }
    const char* hl = getenv("PS3RECOMP_VULKAN_HEADLESS");
    if (!hl || !*hl) hl = getenv("PS3RECOMP_D3D12_HEADLESS");
    s_headless = (hl && *hl && *hl != '0');
    s_width = width ? width : 1280; s_height = height ? height : 720;
    { const char* v = getenv("RSX_VSYNC"); if (v && *v) s_vsync = atoi(v) ? 1 : 0; }
    eng_read_scale();
#ifdef _WIN32
    { HMODULE u32m = GetModuleHandleA("user32.dll");
      typedef BOOL (WINAPI *SetCtxFn)(DPI_AWARENESS_CONTEXT);
      SetCtxFn set_ctx = u32m ? (SetCtxFn)(void*)GetProcAddress(u32m, "SetProcessDpiAwarenessContext") : NULL;
      if (!set_ctx || !set_ctx(DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2)) SetProcessDPIAware(); }
#endif
    s_win_w = s_width; s_win_h = s_height;
    { const char* dm = getenv("RSX_DISPLAY");
      const char* fs = getenv("RSX_FULLSCREEN");
      s_display = DISP_WINDOWED;
      if (dm && *dm) {
          if (!_stricmp(dm, "borderless") || !_stricmp(dm, "fullscreen") || !_stricmp(dm, "exclusive")) s_display = DISP_BORDERLESS;
      } else if (fs && *fs && *fs != '0') s_display = DISP_BORDERLESS;
      const char* ws = getenv("RSX_WINDOW");
      unsigned ww = 0, wh = 0;
      const int have_ws = ws && *ws && sscanf(ws, "%ux%u", &ww, &wh) == 2 && ww >= 320 && wh >= 240 && ww <= 16384 && wh <= 16384;
      if (s_display == DISP_WINDOWED) { if (have_ws) { s_win_w = ww; s_win_h = wh; } }
      else eng_screen_size(&s_win_w, &s_win_h); }

    rsx_draw_engine_set_backend(&s_engine_backend);
    rsx_draw_engine_set_default(1);
    if (!rsx_draw_engine_enabled()) { rsx_draw_engine_set_backend(NULL); return -1; }
    if (!s_headless) {
        s_hwnd = eng_create_window(s_win_w, s_win_h, title);
        if (s_hwnd) rsx_host_mouse_attach(s_hwnd);
        if (!s_hwnd) { fprintf(stderr, "[RSX vulkan] window creation failed\n"); rsx_draw_engine_set_backend(NULL); return -1; }
    }
    if (eng_init_device() != 0) {
        fprintf(stderr, "[RSX vulkan] device initialisation failed\n");
        eng_release_device();
        rsx_draw_engine_set_backend(NULL);
        return -1;
    }
    if (eng_ms_want() > 1) eng_ms_apply(eng_ms_want());
    s_ready = 1;
    if (rsx_draw_engine_init(s_width, s_height) != 0) {
        fprintf(stderr, "[RSX vulkan] draw engine init failed\n");
        eng_release_device();
        rsx_draw_engine_set_backend(NULL);
        return -1;
    }
    s_active = 1;
    fprintf(stderr, "[RSX vulkan] %s (%ux%u), register-file draw engine, vsync %d, internal resolution x%.2f (%ux%u)\n",
            s_headless ? "headless" : s_display == DISP_BORDERLESS ? "borderless" : "windowed",
            s_win_w, s_win_h, s_vsync, s_scale, sc_dim(s_width), sc_dim(s_height));
    return 0;
}

void rsx_vulkan_engine_shutdown(void)
{
    if (!s_active) return;
    rsx_draw_engine_shutdown();
    rsx_draw_engine_set_backend(NULL);
    eng_shutdown(NULL);
    eng_release_device();
    s_active = 0;
}

int rsx_vulkan_engine_active(void) { return s_active; }

/* RSX_SCALE changed while running: as the D3D12 engine's eng_rescale. With
 * the device idle, each colour and depth target at the internal resolution
 * is made again at the new one under the same handle (views included), the
 * WPOS-reading pipelines get their fragment program rebuilt, and the
 * fallback depths are dropped. The targets come back zeroed. */
static void eng_rescale(void)
{
    vkDeviceWaitIdle(s_dev);
    AcquireSRWLockExclusive(&s_pipe_lock);
    u32 np = 0;
    for (u32 i = 0; i < s_pipe_count; i++) {
        EngPipeline* p = &s_pipe[i];
        if (!p->ps_plain || !p->vs) continue;
        VkShaderModule fs = eng_fp_module(p->ps_plain);   /* cached modules: not destroyed */
        if (!fs) continue;
        p->fs = fs;
        for (int k = 0; k < 5; k++) {
            if (p->pso[k]) vkDestroyPipeline(s_dev, p->pso[k], NULL);
            p->pso[k] = VK_NULL_HANDLE; p->failed[k] = 0;
            if (p->psoh[k]) vkDestroyPipeline(s_dev, p->psoh[k], NULL);
            p->psoh[k] = VK_NULL_HANDLE; p->failedh[k] = 0;
        }
        np++;
    }
    ReleaseSRWLockExclusive(&s_pipe_lock);
    for (u32 i = 0; i < s_fallback_n; i++) eng_obj_release(NULL, s_fallback_depth[i]);
    s_fallback_n = 0;
    u32 nt = 0;
    for (u32 i = 0; i < s_obj_count; i++) {
        EngObj* o = &s_obj[i];
        const u32 h = i + 1;
        if (o->retired || !o->img || !o->gw || !o->gh) continue;
        if (o->kind != OBJ_COLOR && o->kind != OBJ_DEPTH) continue;
        const int was = o->w != o->gw || o->h != o->gh;
        const int now = eng_scales(o->gw, o->gh);
        if (!was && !now) continue;
        const u32 nw = now ? sc_dim(o->gw) : o->gw, nh = now ? sc_dim(o->gh) : o->gh;
        if (nw == o->w && nh == o->h) continue;
        const int depth = o->kind == OBJ_DEPTH;
        const VkImageUsageFlags usage = depth
            ? VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT | VK_IMAGE_USAGE_SAMPLED_BIT |
              VK_IMAGE_USAGE_TRANSFER_DST_BIT | VK_IMAGE_USAGE_TRANSFER_SRC_BIT
            : VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT | VK_IMAGE_USAGE_SAMPLED_BIT |
              VK_IMAGE_USAGE_TRANSFER_SRC_BIT | VK_IMAGE_USAGE_TRANSFER_DST_BIT;
        VkImageCreateInfo ii = { VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO };
        ii.imageType = VK_IMAGE_TYPE_2D; ii.format = o->fmt;
        ii.extent.width = nw; ii.extent.height = nh; ii.extent.depth = 1;
        ii.mipLevels = 1; ii.arrayLayers = 1; ii.samples = VK_SAMPLE_COUNT_1_BIT;
        ii.tiling = VK_IMAGE_TILING_OPTIMAL; ii.usage = usage; ii.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
        VkImage img = VK_NULL_HANDLE;
        if (vkCreateImage(s_dev, &ii, NULL, &img) != VK_SUCCESS) continue;
        VkMemoryRequirements req; vkGetImageMemoryRequirements(s_dev, img, &req);
        MemAlloc mem;
        if (!mem_alloc(&req, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT, 1, &mem)) { vkDestroyImage(s_dev, img, NULL); continue; }
        vkBindImageMemory(s_dev, img, s_blk[mem.block].mem, mem.off);
        if (o->view) { eng_fb_invalidate_view(o->view); vkDestroyImageView(s_dev, o->view, NULL); if (!++s_desc_inval_gen) s_desc_inval_gen = 1; }
        if (o->att) { eng_fb_invalidate_view(o->att); vkDestroyImageView(s_dev, o->att, NULL); }
        vkDestroyImage(s_dev, o->img, NULL);
        mem_free(&o->mem);
        eng_ms_drop(o);   /* made again at its next MSAA pass */
        o->img = img; o->mem = mem; o->w = nw; o->h = nh; o->layout = VK_IMAGE_LAYOUT_UNDEFINED;
        if (depth) {
            o->view = make_view(img, o->fmt, VK_IMAGE_VIEW_TYPE_2D, VK_IMAGE_ASPECT_DEPTH_BIT, 1, 1, k_identity);
            o->att = make_view(img, o->fmt, VK_IMAGE_VIEW_TYPE_2D, VK_IMAGE_ASPECT_DEPTH_BIT | VK_IMAGE_ASPECT_STENCIL_BIT, 1, 1, k_identity);
        } else {
            o->view = make_view(img, o->fmt, VK_IMAGE_VIEW_TYPE_2D, VK_IMAGE_ASPECT_COLOR_BIT, 1, 1, k_identity);
            o->att = make_view(img, o->fmt, VK_IMAGE_VIEW_TYPE_2D, VK_IMAGE_ASPECT_COLOR_BIT, 1, 1, k_identity);
        }
        for (u32 v = 0; v < s_view_count; v++)
            if (s_view[v].surface == h) {
                EngObj* vo = eng_obj(s_view[v].view);
                if (!vo) continue;
                if (vo->view) { eng_fb_invalidate_view(vo->view); vkDestroyImageView(s_dev, vo->view, NULL); }
                vo->view = make_view(img, o->fmt, VK_IMAGE_VIEW_TYPE_2D, VK_IMAGE_ASPECT_COLOR_BIT, 1, 1,
                                     eng_mapping(s_view[v].remap, s_view[v].format));
                vo->w = nw; vo->h = nh;
            }
        eng_clear_new(h);
        nt++;
    }
    s_cur_set = VK_NULL_HANDLE;
    fprintf(stderr, "[RSX vulkan] internal resolution x%.2f (%ux%u): %u targets and %u programs rebuilt\n",
            s_scale, sc_dim(s_width), sc_dim(s_height), nt, np);
}

/* g_rsx_display_reload: RSX_VSYNC / RSX_DISPLAY / RSX_WINDOW / RSX_SCALE /
 * RSX_HDR* changed (the settings page). On the window's thread, at the pump. */
static void eng_display_reload(void)
{
    g_rsx_display_reload = 0;
    const EngDisplayMode od = s_display;
    const u32 ow = s_win_w, oh = s_win_h;
    const int ov = s_vsync;
    const float os = s_scale;
    const int ohdr = s_hdr_want;
    eng_read_hdr();
    /* HDR switched, or the display's changed (eng_hdr_poll): a new swap
     * chain; only the levels: from the next present. */
    const int hdr_new = s_hdr_want != ohdr || s_hdr_force;
    s_hdr_force = 0;
    if (!hdr_new && s_hdr_on) { const rsx_hdr_display d = rsx_hdr_display_query(s_hwnd); eng_hdr_levels(&d); }
    { const char* v = getenv("RSX_VSYNC"); s_vsync = (v && *v) ? (atoi(v) ? 1 : 0) : 1; }
    eng_read_scale();
    { const char* dm = getenv("RSX_DISPLAY");
      const char* fs = getenv("RSX_FULLSCREEN");
      s_display = DISP_WINDOWED;
      if (dm && *dm) {
          if (!_stricmp(dm, "borderless") || !_stricmp(dm, "fullscreen") || !_stricmp(dm, "exclusive")) s_display = DISP_BORDERLESS;
      } else if (fs && *fs && *fs != '0') s_display = DISP_BORDERLESS;
      const char* ws = getenv("RSX_WINDOW");
      unsigned ww = 0, wh = 0;
      const int have_ws = ws && *ws && sscanf(ws, "%ux%u", &ww, &wh) == 2 && ww >= 320 && wh >= 240 && ww <= 16384 && wh <= 16384;
      s_win_w = s_width; s_win_h = s_height;
      if (s_display == DISP_WINDOWED) { if (have_ws) { s_win_w = ww; s_win_h = wh; } }
      else eng_screen_size(&s_win_w, &s_win_h); }
    if (s_scale != os) eng_rescale();
    if ((u32)eng_ms_want() != s_ms_n) eng_ms_apply(eng_ms_want());
    if (s_display == od && s_win_w == ow && s_win_h == oh && s_vsync == ov && !hdr_new) return;
#ifdef __ANDROID__
    fence_wait(s_fence_value);
#else
    vkDeviceWaitIdle(s_dev);
#endif
    if (s_display != od || s_win_w != ow || s_win_h != oh) {
#ifndef _WIN32
        if (s_display == DISP_WINDOWED) {
            SDL_SetWindowFullscreen(s_hwnd, 0);
            SDL_SetWindowResizable(s_hwnd, SDL_TRUE);
            SDL_SetWindowSize(s_hwnd, (int)s_win_w, (int)s_win_h);
            SDL_SetWindowPosition(s_hwnd, SDL_WINDOWPOS_CENTERED, SDL_WINDOWPOS_CENTERED);
        } else {
            SDL_SetWindowFullscreen(s_hwnd, SDL_WINDOW_FULLSCREEN_DESKTOP);
        }
#else
        if (s_display == DISP_WINDOWED) {
            RECT wr = {0, 0, (LONG)s_win_w, (LONG)s_win_h};
            AdjustWindowRect(&wr, WS_OVERLAPPEDWINDOW, FALSE);
            const int w = wr.right - wr.left, h = wr.bottom - wr.top;
            /* centred on the display the window is on */
            u32 mw, mh;
            eng_screen_size(&mw, &mh);
            int x = s_mon_rect.left + ((int)mw - w) / 2, y = s_mon_rect.top + ((int)mh - h) / 2;
            if (x < s_mon_rect.left) x = s_mon_rect.left;
            if (y < s_mon_rect.top) y = s_mon_rect.top;
            SetWindowLongPtrA(s_hwnd, GWL_STYLE, WS_OVERLAPPEDWINDOW | WS_VISIBLE);
            SetWindowPos(s_hwnd, HWND_NOTOPMOST, x, y, w, h, SWP_FRAMECHANGED | SWP_SHOWWINDOW);
        } else {
            SetWindowLongPtrA(s_hwnd, GWL_STYLE, WS_POPUP | WS_VISIBLE);
            SetWindowPos(s_hwnd, HWND_TOP, s_mon_rect.left, s_mon_rect.top, (int)s_win_w, (int)s_win_h,
                         SWP_FRAMECHANGED | SWP_SHOWWINDOW);
        }
#endif
    }
    if (eng_swapchain_create() != 0) fprintf(stderr, "[RSX vulkan] could not remake the swap chain\n");
    fprintf(stderr, "[RSX vulkan] display: %s %ux%u, vsync %d\n",
            s_display == DISP_BORDERLESS ? "borderless" : "windowed", s_win_w, s_win_h, s_vsync);
}

/* RSX_HDR: every 60th pump, whether the displays changed or the window moved
 * to another (rsx_hdr_display_stale); then whether HDR is on for the one it
 * is on now, and a new swap chain if that is not what it has. */
static void eng_hdr_poll(void)
{
    static u32 n;
    if (!s_hdr_want || ++n % 60 || !rsx_hdr_display_stale(s_hwnd)) return;
    const rsx_hdr_display d = rsx_hdr_display_query(s_hwnd);
    if ((d.hdr && s_present_hdr_ps) != s_hdr_on) {
        fprintf(stderr, "[rsx engine/vulkan] HDR: the display %s HDR now; a new swap chain\n", d.hdr ? "has" : "has no");
        s_hdr_force = 1;
        g_rsx_display_reload = 1;
    } else if (s_hdr_on) {
        eng_hdr_levels(&d);
    }
}

int rsx_vulkan_engine_pump_messages(void)
{
    if (s_headless) return 0;
    if (s_ready && s_swap) eng_hdr_poll();
    if (g_rsx_display_reload && s_ready && s_swap) eng_display_reload();
#ifdef _WIN32
    MSG msg;
    while (PeekMessageA(&msg, NULL, 0, 0, PM_REMOVE)) {
        if (msg.message == WM_QUIT) return -1;
        TranslateMessage(&msg);
        DispatchMessageA(&msg);
    }
#else
    SDL_Event e;
    while (SDL_PollEvent(&e)) eng_sdl_event(&e);
    eng_mouse_apply();
#endif
    return s_window_closed ? -1 : 0;
}

#ifdef __ANDROID__
JNIEXPORT jlong JNICALL Java_com_pdg3android_xgowther2102_Dod3Activity_nativeGetPerfStats(JNIEnv* env, jclass cls)
{
    (void)env; (void)cls;
    const uint64_t fps = (uint64_t)atomic_load_explicit(&s_hud_fps_x10, memory_order_relaxed);
    const uint64_t gpu = (uint64_t)atomic_load_explicit(&s_hud_gpu_x10, memory_order_relaxed);
    return (jlong)((fps << 32) | gpu);
}

JNIEXPORT void JNICALL Java_com_pdg3android_xgowther2102_Dod3Activity_nativeSetBackground(JNIEnv* env, jclass cls, jboolean bg)
{
    (void)env; (void)cls;
    atomic_store_explicit(&s_android_surface_dirty, 1, memory_order_release);
    atomic_store_explicit(&s_android_bg, bg ? 1 : 0, memory_order_release);
    if (bg) {
        atomic_store_explicit(&s_fg_turbo_pending, 0, memory_order_release);
        if (dod3_android_on_background) dod3_android_on_background();
        for (int i = 0; i < 80 && atomic_load_explicit(&s_android_in_present, memory_order_acquire); i++) {
            struct timespec ts = { 0, 1000000L };
            nanosleep(&ts, NULL);
        }
        if (s_pso_built_since_save > 0) eng_pso_cache_save(1);
    } else {
        atomic_store_explicit(&s_fg_turbo_pending, 1, memory_order_release);
    }
}
#endif

int rsx_vulkan_debug_stage(void) { return VK_STAGE_GET(); }
int rsx_vulkan_debug_ready(void) { return s_ready; }
int rsx_vulkan_is_background(void)
{
#ifdef __ANDROID__
    return atomic_load_explicit(&s_android_bg, memory_order_acquire);
#else
    return 0;
#endif
}
