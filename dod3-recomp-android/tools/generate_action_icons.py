#!/usr/bin/env python3
"""Generate custom Drakengard 3 action-based PNG icons for Android VirtualPadView
and the in-game DOD3_PROMPTS atlas (src/res/prompts/actions.png), plus a preview sheet.
"""
import argparse
import math
import os
import struct

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

# ---------------------------------------------------------------------------
# Color palette (Drakengard 3 gothic fantasy accents + high-contrast silver/white)
# ---------------------------------------------------------------------------
WHITE = (244, 245, 250, 255)
SILVER = (198, 204, 218, 255)
STEEL = (132, 139, 156, 255)
DARK_METAL = (42, 46, 58, 255)
INK_DARK = (16, 18, 24, 255)

COL_ROSE = (242, 108, 178, 255)      # Light attack (Square)
COL_EMERALD = (76, 224, 128, 255)    # Heavy attack / Inventory (Triangle)
COL_SKY = (96, 168, 255, 255)        # Jump / Dragon ascend (Cross)
COL_CRIMSON = (255, 88, 98, 255)     # Guard / Dragon slam / Weapons (Circle)
COL_INTONER = (255, 56, 92, 255)     # Intoner flower core
COL_GOLD = (255, 208, 92, 255)       # Lock-on / Combos / Flame core
COL_CYAN = (79, 206, 248, 255)       # Dodge / Evade
COL_ICE = (138, 206, 255, 255)       # Map / Camera
COL_FLAME = (255, 118, 62, 255)      # Dragon fire

RIM = (150, 154, 160, 255)
LIT = (92, 222, 200, 255)

# Matches tools/prompt_atlas.py HUD_COMMON.menu.icon_button cells
ATLAS_W, ATLAS_H = 256, 128
CELLS = {
    0: ((32, 31, 31, 32), (3, 4, 28, 29)),    1: ((0, 31, 31, 32), (3, 4, 28, 29)),
    2: ((32, 0, 31, 32), (3, 4, 28, 29)),     3: ((0, 0, 31, 32), (3, 4, 28, 29)),
    4: ((0, 63, 45, 25), (5, 3, 40, 22)),     5: ((0, 89, 45, 38), (5, 9, 40, 28)),
    6: ((63, 1, 45, 25), (5, 3, 40, 22)),     7: ((63, 27, 45, 38), (5, 9, 40, 28)),
    8: ((46, 66, 31, 28), (1, 1, 29, 27)),    9: ((79, 66, 36, 28), (1, 2, 35, 27)),
    10: ((50, 97, 26, 26), (2, 2, 24, 24)),   11: ((76, 97, 26, 26), (2, 2, 24, 24)),
    13: ((109, 0, 34, 33), (5, 5, 28, 28)),   14: ((143, 0, 33, 33), (5, 5, 28, 28)),
    15: ((177, 0, 33, 33), (5, 5, 28, 28)),
    16: ((147, 64, 30, 29), (1, 1, 28, 28)),  17: ((115, 64, 30, 29), (1, 1, 28, 28)),
    18: ((147, 33, 30, 29), (1, 1, 28, 28)),  19: ((115, 33, 30, 29), (1, 1, 28, 28)),
    20: ((102, 97, 26, 26), (2, 2, 24, 24)),  21: ((128, 97, 26, 26), (2, 2, 24, 24)),
    22: ((181, 35, 26, 26), (3, 4, 22, 22)),  23: ((180, 61, 18, 16), (3, 2, 15, 14)),
    24: ((224, 94, 31, 32), (1, 2, 30, 31)),  25: ((192, 94, 31, 32), (1, 2, 30, 31)),
    26: ((159, 94, 31, 31), (1, 2, 30, 31)),  27: ((224, 63, 31, 32), (1, 2, 30, 31)),
    28: ((180, 78, 18, 16), (3, 2, 15, 14)),
}
FACE = {"circle": (0, 16, 24), "cross": (1, 17, 25), "triangle": (2, 18, 26), "square": (3, 19, 27)}


def find_bold_font():
    candidates = [
        r"C:\Windows\Fonts\arialbd.ttf",
        r"C:\Windows\Fonts\segoeuib.ttf",
        r"C:\Windows\Fonts\calibrib.ttf",
        r"C:\Windows\Fonts\verdanab.ttf",
    ]
    for p in candidates:
        if os.path.isfile(p):
            return p
    return None


def rot_pt(x, y, deg):
    rad = math.radians(deg)
    ca, sa = math.cos(rad), math.sin(rad)
    return x * ca - y * sa, x * sa + y * ca


class VecCanvas:
    """Normalized [-1, 1] drawing adapter mapped to pixel space around (cx, cy) with radius R."""

    def __init__(self, draw, cx, cy, r, pale=False):
        self.d = draw
        self.cx = cx
        self.cy = cy
        self.r = r
        self.pale = pale

    def col(self, rgba):
        if not self.pale:
            return rgba
        r, g, b, a = rgba
        return (int(r + (255 - r) * 0.72), int(g + (255 - g) * 0.72), int(b + (255 - b) * 0.72), a)

    def pt(self, x, y, rot_deg=0.0):
        if rot_deg:
            x, y = rot_pt(x, y, rot_deg)
        return (self.cx + x * self.r, self.cy + y * self.r)

    def pts(self, lst, rot_deg=0.0):
        return [self.pt(x, y, rot_deg) for x, y in lst]

    def poly(self, lst, fill=None, outline=None, width=0.0, rot_deg=0.0):
        p = self.pts(lst, rot_deg)
        f = self.col(fill) if fill else None
        o = self.col(outline) if outline else None
        if o and width > 0:
            self.d.polygon(p, fill=f, outline=o, width=max(1, int(round(width * self.r))))
        else:
            self.d.polygon(p, fill=f)

    def line(self, lst, fill, width, rot_deg=0.0, caps=True):
        p = self.pts(lst, rot_deg)
        w = max(1, int(round(width * self.r)))
        c = self.col(fill)
        self.d.line(p, fill=c, width=w, joint="curve")
        if caps:
            rad = max(0.5, w * 0.5)
            for px, py in p:
                self.d.ellipse((px - rad, py - rad, px + rad, py + rad), fill=c)

    def circle(self, x, y, rad, fill=None, outline=None, width=0.0, rot_deg=0.0):
        px, py = self.pt(x, y, rot_deg)
        pr = rad * self.r
        f = self.col(fill) if fill else None
        o = self.col(outline) if outline else None
        if o and width > 0:
            self.d.ellipse((px - pr, py - pr, px + pr, py + pr),
                           fill=f, outline=o, width=max(1, int(round(width * self.r))))
        else:
            self.d.ellipse((px - pr, py - pr, px + pr, py + pr), fill=f)

    def oval(self, x0, y0, x1, y1, fill=None, outline=None, width=0.0):
        px0, py0 = self.pt(x0, y0)
        px1, py1 = self.pt(x1, y1)
        f = self.col(fill) if fill else None
        o = self.col(outline) if outline else None
        if o and width > 0:
            self.d.ellipse((px0, py0, px1, py1), fill=f, outline=o, width=max(1, int(round(width * self.r))))
        else:
            self.d.ellipse((px0, py0, px1, py1), fill=f)

    def rrect(self, x0, y0, x1, y1, rad, fill=None, outline=None, width=0.0):
        px0, py0 = self.pt(x0, y0)
        px1, py1 = self.pt(x1, y1)
        pr = max(1, rad * self.r)
        f = self.col(fill) if fill else None
        o = self.col(outline) if outline else None
        if o and width > 0:
            self.d.rounded_rectangle((px0, py0, px1, py1), radius=pr,
                                     fill=f, outline=o, width=max(1, int(round(width * self.r))))
        else:
            self.d.rounded_rectangle((px0, py0, px1, py1), radius=pr, fill=f)

    def arc_crescent(self, cx, cy, r_outer, r_inner, a_start, a_end, steps=28, fill=WHITE):
        outer = []
        inner = []
        for i in range(steps + 1):
            t = i / steps
            ang = math.radians(a_start + (a_end - a_start) * t)
            # Taper thickness cleanly toward tips
            taper = math.sin(t * math.pi)
            ri = r_outer - (r_outer - r_inner) * (taper ** 0.75)
            outer.append((cx + r_outer * math.cos(ang), cy + r_outer * math.sin(ang)))
            inner.append((cx + ri * math.cos(ang), cy + ri * math.sin(ang)))
        self.poly(outer + list(reversed(inner)), fill=fill)


def draw_sword(v, deg, blade_len=0.72, blade_w=0.11, hilt_col=COL_ROSE, glow_col=None):
    """Draw a sleek gothic sword rotated around origin."""
    # Blade tip at (0, -blade_len), guard at (0, +0.26)
    tip_y = -blade_len
    base_y = 0.28
    # Two halves for faceted metallic sheen
    left_face = [(0.0, tip_y), (-blade_w, tip_y + blade_len * 0.24), (-blade_w * 0.88, base_y), (0.0, base_y)]
    right_face = [(0.0, tip_y), (blade_w, tip_y + blade_len * 0.24), (blade_w * 0.88, base_y), (0.0, base_y)]
    v.poly(left_face, fill=WHITE, rot_deg=deg)
    v.poly(right_face, fill=SILVER, rot_deg=deg)
    # Center ridge
    v.line([(0.0, tip_y + 0.08), (0.0, base_y)], fill=WHITE, width=0.032, rot_deg=deg, caps=False)
    # Crossguard
    guard = [
        (-blade_w * 2.5, base_y - 0.06),
        (-blade_w * 1.4, base_y - 0.01),
        (blade_w * 1.4, base_y - 0.01),
        (blade_w * 2.5, base_y - 0.06),
        (blade_w * 1.8, base_y + 0.09),
        (-blade_w * 1.8, base_y + 0.09),
    ]
    v.poly(guard, fill=hilt_col, rot_deg=deg)
    # Grip + Pommel
    v.line([(0.0, base_y + 0.07), (0.0, base_y + 0.34)], fill=STEEL, width=0.09, rot_deg=deg, caps=False)
    v.circle(0.0, base_y + 0.39, 0.085, fill=hilt_col, rot_deg=deg)
    if glow_col:
        v.circle(0.0, base_y + 0.03, 0.048, fill=glow_col, rot_deg=deg)


# ---------------------------------------------------------------------------
# Individual Action Icon Drawers
# ---------------------------------------------------------------------------

def icon_attack_light(v):
    # Diagonal sword angled upper-right (38 deg), with sweeping slash trail BEHIND the blade
    # (avoids crossing the tip into a pickaxe T-shape)
    v.arc_crescent(0.06, 0.08, 0.80, 0.62, 115, 295, fill=COL_ROSE)
    v.arc_crescent(0.06, 0.08, 0.72, 0.64, 145, 280, fill=WHITE)
    sv = VecCanvas(v.d, v.cx + 0.05 * v.r, v.cy - 0.02 * v.r, v.r * 0.96, pale=v.pale)
    draw_sword(sv, 38, blade_len=0.74, blade_w=0.115, hilt_col=COL_ROSE, glow_col=WHITE)


def icon_attack_heavy(v):
    # Bold greatsword angled downward-left with massive lower cleave impact arc
    v.arc_crescent(0.04, 0.24, 0.82, 0.58, -10, 145, fill=COL_EMERALD)
    v.arc_crescent(0.04, 0.24, 0.64, 0.52, 8, 128, fill=WHITE)
    sv = VecCanvas(v.d, v.cx - 0.04 * v.r, v.cy - 0.06 * v.r, v.r * 0.98, pale=v.pale)
    draw_sword(sv, -32, blade_len=0.74, blade_w=0.165, hilt_col=COL_EMERALD, glow_col=COL_GOLD)
    # Sharp cleave impact burst near lower-right blade impact
    sx, sy = 0.42, 0.44
    star = []
    for i in range(8):
        ang = i * math.pi / 4
        rr = 0.17 if i % 2 == 0 else 0.055
        star.append((sx + rr * math.cos(ang), sy + rr * math.sin(ang)))
    v.poly(star, fill=COL_GOLD)


def icon_jump(v):
    # Ground launch arc
    v.arc_crescent(0.0, 0.88, 0.74, 0.60, 215, 325, fill=COL_SKY)
    # Twin upward feather-wing chevron + center spire
    v.poly([(0.0, -0.80), (0.34, -0.34), (0.14, -0.40), (0.14, 0.36), (-0.14, 0.36), (-0.14, -0.40), (-0.34, -0.34)],
           fill=WHITE)
    # Secondary winged trailing chevron
    v.poly([(-0.62, 0.16), (-0.22, -0.14), (-0.22, 0.08), (-0.54, 0.34)], fill=COL_SKY)
    v.poly([(0.62, 0.16), (0.22, -0.14), (0.22, 0.08), (0.54, 0.34)], fill=COL_SKY)
    v.poly([(0.0, 0.16), (0.26, 0.48), (0.0, 0.38), (-0.26, 0.48)], fill=COL_SKY)


def icon_guard(v):
    # Gothic kite shield
    outer = [
        (0.0, -0.78),
        (0.66, -0.52),
        (0.60, 0.08),
        (0.0, 0.82),
        (-0.60, 0.08),
        (-0.66, -0.52),
    ]
    inner = [(x * 0.77, y * 0.77) for x, y in outer]
    v.poly(outer, fill=WHITE)
    v.poly(inner, fill=DARK_METAL)
    # Crimson vertical heraldic cross inside shield
    v.poly([(0.0, -0.52), (0.14, -0.38), (0.14, 0.42), (0.0, 0.56), (-0.14, 0.42), (-0.14, -0.38)], fill=COL_CRIMSON)
    v.poly([(-0.36, -0.12), (0.36, -0.12), (0.30, 0.04), (-0.30, 0.04)], fill=COL_CRIMSON)
    # Parry gleam spark top-left
    v.circle(0.0, -0.04, 0.11, fill=WHITE)
    gx, gy = -0.34, -0.40
    spark = []
    for i in range(8):
        ang = i * math.pi / 4
        rr = 0.17 if i % 2 == 0 else 0.045
        spark.append((gx + rr * math.cos(ang), gy + rr * math.sin(ang)))
    v.poly(spark, fill=COL_GOLD)


def icon_lockon(v):
    # 4 corner framing brackets in gold
    b = 0.72
    arm = 0.28
    for sx, sy in ((-1, -1), (1, -1), (1, 1), (-1, 1)):
        v.line([(sx * (b - arm), sy * b), (sx * b, sy * b), (sx * b, sy * (b - arm))],
               fill=COL_GOLD, width=0.11)
    # Inner reticle ring + crosshair ticks
    v.circle(0.0, 0.0, 0.44, outline=WHITE, width=0.075)
    for dx, dy in ((0, -1), (0, 1), (-1, 0), (1, 0)):
        v.line([(dx * 0.24, dy * 0.24), (dx * 0.56, dy * 0.56)], fill=WHITE, width=0.075)
    v.poly([(0.0, -0.15), (0.15, 0.0), (0.0, 0.15), (-0.15, 0.0)], fill=COL_CRIMSON)


def icon_dodge(v):
    # Cyan wind trails behind forward twin dash chevrons
    v.line([(-0.78, -0.34), (-0.30, -0.34)], fill=COL_CYAN, width=0.085)
    v.line([(-0.84, 0.0), (-0.22, 0.0)], fill=COL_CYAN, width=0.085)
    v.line([(-0.74, 0.34), (-0.32, 0.34)], fill=COL_CYAN, width=0.085)
    # Trailing phantom chevron
    v.poly([(-0.18, -0.46), (0.24, 0.0), (-0.18, 0.46), (-0.34, 0.30), (-0.06, 0.0), (-0.34, -0.30)],
           fill=COL_CYAN)
    # Lead white crisp chevron
    v.poly([(0.24, -0.54), (0.76, 0.0), (0.24, 0.54), (0.06, 0.36), (0.42, 0.0), (0.06, -0.36)],
           fill=WHITE)


def _draw_weapon_swap(v, direction):
    # Prominent tilted weapon blade on one side + crisp directional swap arrow cleanly spaced
    # direction: -1 = prev (left), +1 = next (right)
    cx_sword = -direction * 0.24
    sword_v = VecCanvas(v.d, v.cx + cx_sword * v.r, v.cy + 0.02 * v.r, v.r * 0.88, pale=v.pale)
    draw_sword(sword_v, -direction * 22, blade_len=0.72, blade_w=0.145, hilt_col=COL_CRIMSON, glow_col=WHITE)
    # Bold directional arrow head + short stem clearly separated on the opposite side
    tip_x = direction * 0.78
    base_x = direction * 0.36
    v.line([(direction * 0.14, 0.0), (base_x + direction * 0.04, 0.0)], fill=WHITE, width=0.14)
    v.poly([
        (tip_x, 0.0),
        (base_x, -0.32),
        (base_x, 0.32),
    ], fill=WHITE)


def icon_weapon_prev(v):
    _draw_weapon_swap(v, -1)


def icon_weapon_next(v):
    _draw_weapon_swap(v, 1)


def icon_intoner(v):
    # Zero's iconic 5-petal Intoner Flower
    petals = 5
    for i in range(petals):
        deg = i * (360.0 / petals)
        # Elongated tear-petal pointing up at deg=0
        petal = [
            (0.0, -0.10),
            (-0.22, -0.36),
            (-0.18, -0.68),
            (0.0, -0.84),
            (0.18, -0.68),
            (0.22, -0.36),
        ]
        v.poly(petal, fill=WHITE, rot_deg=deg)
        # Crimson vein inside petal
        v.line([(0.0, -0.22), (0.0, -0.62)], fill=COL_INTONER, width=0.048, rot_deg=deg)
    # Crimson center ring & core dot
    v.circle(0.0, 0.0, 0.23, fill=COL_INTONER)
    v.circle(0.0, 0.0, 0.10, fill=COL_GOLD)


def icon_minimap(v):
    # 3-panel folded map + ice blue compass pin
    p1 = [(-0.72, -0.46), (-0.24, -0.62), (-0.24, 0.46), (-0.72, 0.62)]
    p2 = [(-0.24, -0.62), (0.24, -0.46), (0.24, 0.62), (-0.24, 0.46)]
    p3 = [(0.24, -0.46), (0.72, -0.62), (0.72, 0.46), (0.24, 0.62)]
    v.poly(p1, fill=WHITE)
    v.poly(p2, fill=SILVER)
    v.poly(p3, fill=WHITE)
    # Dashed route / marker dot
    v.circle(0.0, 0.0, 0.16, fill=COL_ICE)
    v.poly([(0.0, -0.24), (0.14, 0.0), (0.0, 0.24), (-0.14, 0.0)], fill=DARK_METAL)


def icon_camera(v):
    # Recenter camera: stylized eye/lens + curved side ticks
    v.circle(0.0, 0.0, 0.46, outline=WHITE, width=0.10)
    v.circle(0.0, 0.0, 0.20, fill=COL_ICE)
    # Left & Right recenter arrows
    for sx in (-1, 1):
        v.poly([(sx * 0.82, 0.0), (sx * 0.56, -0.24), (sx * 0.56, 0.24)], fill=COL_ICE)


def icon_pause(v):
    # Clean twin chamfered bars
    v.rrect(-0.50, -0.58, -0.14, 0.58, 0.10, fill=WHITE)
    v.rrect(0.14, -0.58, 0.50, 0.58, 0.10, fill=WHITE)


def icon_options(v):
    # Precision 8-tooth gear
    for i in range(8):
        deg = i * 45.0
        tooth = [(-0.14, -0.78), (0.14, -0.78), (0.18, -0.54), (-0.18, -0.54)]
        v.poly(tooth, fill=WHITE, rot_deg=deg)
    v.circle(0.0, 0.0, 0.54, fill=WHITE)
    v.circle(0.0, 0.0, 0.24, fill=DARK_METAL)


def icon_combos(v):
    # Combo list: 3 staggered chain bars + sword spark
    v.rrect(-0.66, -0.54, 0.26, -0.32, 0.09, fill=WHITE)
    v.rrect(-0.66, -0.12, 0.66, 0.10, 0.09, fill=COL_GOLD)
    v.rrect(-0.66, 0.30, 0.48, 0.52, 0.09, fill=WHITE)
    # Plus slash chevron on top right
    v.poly([(0.38, -0.68), (0.72, -0.44), (0.46, -0.20)], fill=COL_ROSE)


def icon_inventory(v):
    # Gothic pouch / satchel
    v.rrect(-0.34, -0.66, 0.34, -0.40, 0.09, fill=SILVER)
    v.poly([(-0.56, -0.42), (0.56, -0.42), (0.68, 0.58), (-0.68, 0.58)], fill=WHITE)
    # Flap
    v.poly([(-0.58, -0.42), (0.58, -0.42), (0.52, -0.02), (0.0, 0.12), (-0.52, -0.02)], fill=SILVER)
    # Emerald gem clasp
    v.poly([(0.0, -0.10), (0.16, 0.08), (0.0, 0.26), (-0.16, 0.08)], fill=COL_EMERALD)


# --- Dragon / Flight Mode Face Icons ---

def icon_dragon_fire(v):
    # Sweeping flame silhouette + blazing fireball core
    outer_flame = [
        (0.0, -0.82),
        (0.32, -0.42),
        (0.62, -0.54),
        (0.56, -0.06),
        (0.72, 0.18),
        (0.46, 0.64),
        (0.0, 0.78),
        (-0.50, 0.62),
        (-0.70, 0.14),
        (-0.46, -0.24),
        (-0.52, -0.56),
        (-0.18, -0.40),
    ]
    v.poly(outer_flame, fill=COL_FLAME)
    inner_flame = [
        (0.0, -0.42),
        (0.28, -0.04),
        (0.38, 0.28),
        (0.0, 0.58),
        (-0.38, 0.28),
        (-0.24, -0.08),
    ]
    v.poly(inner_flame, fill=COL_GOLD)
    v.circle(0.0, 0.28, 0.18, fill=WHITE)


def icon_dragon_special(v):
    # Triple wide-fanned homing energy bolts radiating from a crimson core burst
    for deg, col in ((-38, COL_GOLD), (0, WHITE), (38, COL_GOLD)):
        bolt_v = VecCanvas(v.d, v.cx, v.cy + 0.36 * v.r, v.r, pale=v.pale)
        # Sleek tapering homing missile / fireball streak upward from origin (0,0)
        bolt = [
            (0.0, -1.04),
            (0.16, -0.58),
            (0.06, -0.64),
            (0.05, -0.10),
            (-0.05, -0.10),
            (-0.06, -0.64),
            (-0.16, -0.58),
        ]
        bolt_v.poly(bolt, fill=col, rot_deg=deg)
        bolt_v.circle(0.0, -0.82, 0.10, fill=COL_FLAME, rot_deg=deg)
    # Radiant launch burst halo at base
    v.circle(0.0, 0.42, 0.24, fill=COL_CRIMSON)
    v.circle(0.0, 0.42, 0.11, fill=WHITE)


def icon_dragon_ascend(v):
    # Spread angular dragon wings + upward chevron
    lw = [(-0.08, 0.08), (-0.34, -0.36), (-0.82, -0.20), (-0.64, 0.24), (-0.38, 0.12), (-0.16, 0.36)]
    rw = [(0.08, 0.08), (0.34, -0.36), (0.82, -0.20), (0.64, 0.24), (0.38, 0.12), (0.16, 0.36)]
    v.poly(lw, fill=WHITE)
    v.poly(rw, fill=WHITE)
    # Upward flight arrow
    v.poly([(0.0, -0.78), (0.28, -0.32), (0.10, -0.32), (0.10, 0.62), (-0.10, 0.62), (-0.10, -0.32), (-0.28, -0.32)],
           fill=COL_SKY)


def icon_dragon_slam(v):
    # Shockwave impact rings at bottom + downward meteor arrow
    v.oval(-0.74, 0.26, 0.74, 0.74, outline=COL_CRIMSON, width=0.11)
    v.oval(-0.44, 0.38, 0.44, 0.66, outline=WHITE, width=0.08)
    v.poly([(0.0, 0.50), (-0.34, -0.02), (-0.13, -0.02), (-0.13, -0.74), (0.13, -0.74), (0.13, -0.02), (0.34, -0.02)],
           fill=WHITE)
    v.poly([(0.0, 0.34), (-0.20, 0.04), (0.20, 0.04)], fill=COL_CRIMSON)


def icon_move_stick(v):
    v.circle(0.0, 0.0, 0.34, outline=WHITE, width=0.11)
    for sx, sy in ((0, -1), (0, 1), (-1, 0), (1, 0)):
        tip = (sx * 0.80, sy * 0.80)
        b1 = (sx * 0.50 + sy * 0.22, sy * 0.50 - sx * 0.22)
        b2 = (sx * 0.50 - sy * 0.22, sy * 0.50 + sx * 0.22)
        v.poly([tip, b1, b2], fill=COL_ICE)


def icon_camera_stick(v):
    v.circle(0.0, 0.0, 0.52, outline=WHITE, width=0.10)
    v.circle(0.0, 0.0, 0.20, fill=COL_ICE)
    for sx in (-1, 1):
        v.poly([(sx * 0.86, 0.0), (sx * 0.62, -0.22), (sx * 0.62, 0.22)], fill=COL_GOLD)


ICONS_GROUND = [
    ("ic_pad_act_attack_light", "[Square] Light Atk",  icon_attack_light),
    ("ic_pad_act_attack_heavy", "[Triangle] Heavy Atk", icon_attack_heavy),
    ("ic_pad_act_jump",         "[Cross] Jump",       icon_jump),
    ("ic_pad_act_guard",        "[Circle] Guard",     icon_guard),
    ("ic_pad_act_lockon",       "L1 Lock-On",         icon_lockon),
    ("ic_pad_act_dodge",        "R1 Evade",           icon_dodge),
    ("ic_pad_act_weapon_prev",  "L2 Wpn-",            icon_weapon_prev),
    ("ic_pad_act_weapon_next",  "R2 Wpn+",            icon_weapon_next),
    ("ic_pad_act_intoner",      "L3+R3 Intoner",      icon_intoner),
    ("ic_pad_act_minimap",      "L3 Map",             icon_minimap),
    ("ic_pad_act_camera",       "R3 Cam",             icon_camera),
    ("ic_pad_act_pause",        "START Menu",         icon_pause),
    ("ic_pad_act_options",      "SEL Options",        icon_options),
    ("ic_pad_act_combos",       "UP Combos",          icon_combos),
    ("ic_pad_act_inventory",    "DN Items",           icon_inventory),
]

ICONS_DRAGON = [
    ("ic_pad_act_dragon_fire",    "[Square] Firebreath", icon_dragon_fire),
    ("ic_pad_act_dragon_special", "[Triangle] Homing",   icon_dragon_special),
    ("ic_pad_act_dragon_ascend",  "[Cross] Ascend",      icon_dragon_ascend),
    ("ic_pad_act_dragon_slam",    "[Circle] Slam/Mode",  icon_dragon_slam),
]


# ---------------------------------------------------------------------------
# Render standalone Android 192x192 PNGs with dark outer shadow/halo
# ---------------------------------------------------------------------------

def render_standalone_icon(drawer, size=192):
    ss = size * 4  # 768x768 supersampled canvas
    fg = Image.new("RGBA", (ss, ss), (0, 0, 0, 0))
    d = ImageDraw.Draw(fg)
    # 86% diameter inside canvas for crisp silhouette while keeping generous margin
    v = VecCanvas(d, ss * 0.5, ss * 0.5, ss * 0.43)
    drawer(v)

    # Crisp dark silhouette halo behind glyph for instant readability on light/dark backgrounds
    alpha = fg.getchannel("A")
    shadow_alpha = alpha.filter(ImageFilter.MaxFilter(21)).filter(ImageFilter.GaussianBlur(7))
    shadow = Image.new("RGBA", (ss, ss), (8, 10, 14, 210))
    shadow.putalpha(shadow_alpha.point(lambda p: int(p * 0.85)))

    comp = Image.alpha_composite(shadow, fg)
    comp = comp.convert("RGBa").resize((size, size), Image.LANCZOS).convert("RGBA")
    return comp


# ---------------------------------------------------------------------------
# Render 1024x512 HUD_COMMON.Texture.icon_button atlas ("actions.png")
# Matches tools/prompt_atlas.py layout and 8-bit non-interlaced RGBA format.
# ---------------------------------------------------------------------------

class AtlasPen:
    def __init__(self, scale, font):
        self.scale, self.z = scale, scale * 4
        self.im = Image.new("RGBA", (ATLAS_W * self.z, ATLAS_H * self.z), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.im)
        self.font = font

    def box(self, idx):
        (cx, cy, _, _), (x0, y0, x1, y1) = CELLS[idx]
        return cx + x0, cy + y0, cx + x1, cy + y1

    def P(self, *vals):
        return [v * self.z for v in vals]

    def disc(self, cx, cy, r, fill):
        self.d.ellipse(self.P(cx - r, cy - r, cx + r, cy + r), fill=fill)

    def ring(self, cx, cy, r, col, w):
        self.d.ellipse(self.P(cx - r, cy - r, cx + r, cy + r), outline=col, width=max(1, int(w * self.z)))

    def body(self, cx, cy, r, top=(74, 78, 86), bot=(20, 22, 26), rim=RIM):
        if rim:
            self.disc(cx, cy, r, rim)
            r -= 0.9
        z = self.z
        n = int(2 * r * z) + 2
        g = Image.new("RGBA", (n, n))
        for y in range(n):
            t = y / max(1, n - 1)
            g.paste(tuple(int(a + (b - a) * t) for a, b in zip(top, bot)) + (255,), (0, y, n, y + 1))
        m = Image.new("L", (n, n), 0)
        ImageDraw.Draw(m).ellipse((0, 0, n - 1, n - 1), fill=255)
        self.im.paste(g, (int((cx - r) * z), int((cy - r) * z)), m)

    def rrect(self, x0, y0, x1, y1, rad, fill, rim=None, rw=0.9):
        if rim:
            self.d.rounded_rectangle(self.P(x0, y0, x1, y1), radius=rad * self.z, fill=rim)
            x0 += rw; y0 += rw; x1 -= rw; y1 -= rw
            rad = max(0.2, rad - rw)
        self.d.rounded_rectangle(self.P(x0, y0, x1, y1), radius=rad * self.z, fill=fill)

    def line(self, pts, fill, w):
        self.d.line([c * self.z for p in pts for c in p], fill=fill, width=max(1, int(w * self.z)), joint="curve")
        for x, y in pts:
            self.disc(x, y, w / 2, fill)

    def text(self, cx, cy, s, size, fill):
        f = ImageFont.truetype(self.font, int(size * self.z)) if self.font else ImageFont.load_default()
        l, t, r, b = self.d.textbbox((0, 0), s, font=f)
        self.d.text((cx * self.z - (l + r) / 2, cy * self.z - (t + b) / 2), s, font=f, fill=fill)


def finish_atlas(im, size):
    im = im.convert("RGBa").resize(size, Image.LANCZOS).convert("RGBA")
    a = im.getchannel("A")
    spread = im.convert("RGBa").filter(ImageFilter.GaussianBlur(3)).convert("RGBA")
    spread.putalpha(255)
    rgb = Image.composite(im.convert("RGB"), spread.convert("RGB"), a.point(lambda v: 255 if v else 0))
    rgb.putalpha(a)
    return rgb


def render_actions_atlas(scale=4, font=None):
    p = AtlasPen(scale, font)

    face_drawers = {
        "circle": icon_guard,
        "cross": icon_jump,
        "triangle": icon_attack_heavy,
        "square": icon_attack_light,
    }
    for pos, (i_small, i_pressed, i_large) in FACE.items():
        drawer = face_drawers[pos]
        for idx, mode in ((i_small, "small"), (i_pressed, "pressed"), (i_large, "large")):
            x0, y0, x1, y1 = p.box(idx)
            cx, cy, r = (x0 + x1) / 2, (y0 + y1) / 2, (x1 - x0) / 2
            if mode == "pressed":
                p.disc(cx, cy, r, (120, 124, 132, 70))
                v = VecCanvas(p.d, cx * p.z, cy * p.z, r * 0.72 * p.z, pale=True)
            else:
                p.body(cx, cy, r)
                v = VecCanvas(p.d, cx * p.z, cy * p.z, r * 0.68 * p.z, pale=False)
            drawer(v)

    # Shoulders: L1=Lock-On, L2=Prev Wpn, R1=Evade, R2=Next Wpn
    shoulder_drawers = (
        (4, icon_lockon),
        (5, icon_weapon_prev),
        (6, icon_dodge),
        (7, icon_weapon_next),
    )
    for idx, drawer in shoulder_drawers:
        x0, y0, x1, y1 = p.box(idx)
        p.rrect(x0, y0, x1, y1, 4.5, (48, 51, 58, 255), rim=RIM)
        p.rrect(x0 + 1.8, y0 + 1.6, x1 - 1.8, y1 - 3.0, 3.2, (64, 68, 76, 255))
        cx, cy = (x0 + x1) / 2, (y0 + y1) / 2 - 0.6
        rad = min(x1 - x0, y1 - y0) * 0.38
        drawer(VecCanvas(p.d, cx * p.z, cy * p.z, rad * p.z))

    # Start (Pause/Menu) & Select (Options)
    for idx, drawer in ((8, icon_pause), (9, icon_options)):
        x0, y0, x1, y1 = p.box(idx)
        cx, cy = (x0 + x1) / 2, (y0 + y1) / 2
        r = 10.6
        p.body(cx, cy, r)
        drawer(VecCanvas(p.d, cx * p.z, cy * p.z, r * 0.64 * p.z))

    # Sticks: LS, RS, L3 (Minimap), R3 (Camera)
    for idx, drawer in ((10, icon_move_stick), (11, icon_camera_stick), (20, icon_minimap), (21, icon_camera)):
        x0, y0, x1, y1 = p.box(idx)
        cx, cy, r = (x0 + x1) / 2, (y0 + y1) / 2, (x1 - x0) / 2
        p.body(cx, cy, r, top=(84, 88, 96), bot=(18, 20, 24), rim=(10, 10, 12, 255))
        drawer(VecCanvas(p.d, cx * p.z, cy * p.z, r * 0.66 * p.z))

    # D-Pad: rest, up/down lit (with Combos/Inventory tint), left/right lit
    for idx, lit in ((13, ()), (14, ("u", "d")), (15, ("l", "r"))):
        x0, y0, x1, y1 = p.box(idx)
        cx, cy, a = (x0 + x1) / 2, (y0 + y1) / 2, 4.0
        edge, arm, hi = (12, 12, 14, 255), (58, 61, 66, 255), (104, 108, 114, 255)
        for grow, col in ((0.0, RIM), (-0.9, edge)):
            p.rrect(cx - a - 1.6 - grow, y0 - grow, cx + a + 1.6 + grow, y1 + grow, 2.2, col)
            p.rrect(x0 - grow, cy - a - 1.6 - grow, x1 + grow, cy + a + 1.6 + grow, 2.2, col)
        arms = {
            "u": (cx - a, y0 + 1.7, cx + a, cy - a + 0.4),
            "d": (cx - a, cy + a - 0.4, cx + a, y1 - 1.7),
            "l": (x0 + 1.7, cy - a, cx - a + 0.4, cy + a),
            "r": (cx + a - 0.4, cy - a, x1 - 1.7, cy + a),
        }
        for n, b in arms.items():
            arm_col = LIT
            if n == "u" and n in lit:
                arm_col = COL_GOLD
            elif n == "d" and n in lit:
                arm_col = COL_EMERALD
            elif n not in lit:
                arm_col = arm
            p.rrect(*b, 1.0, arm_col)
            if n not in lit:
                p.rrect(b[0] + 0.5, b[1] + 0.4, b[2] - 0.5, b[1] + 1.4, 0.5, hi)
        p.rrect(cx - a, cy - a, cx + a, cy + a, 0.6, (40, 42, 46, 255))
        p.disc(cx, cy, 1.5, (20, 21, 24, 255))

    # Text symbols (Star, R, C) matching prompt_atlas.py
    grey = (124, 126, 124, 255)
    x0, y0, x1, y1 = p.box(22)
    cx, cy, R = (x0 + x1) / 2, (y0 + y1) / 2 + 0.6, (x1 - x0) / 2
    star = []
    for i in range(11):
        ang = -math.pi / 2 + i * math.pi / 5
        rr = R if i % 2 == 0 else R * 0.42
        star.append((cx + rr * math.cos(ang), cy + rr * math.sin(ang)))
    p.line(star, grey, 1.1)
    for idx, ch in ((23, "R"), (28, "C")):
        x0, y0, x1, y1 = p.box(idx)
        cx, cy, r = (x0 + x1) / 2, (y0 + y1) / 2, (x1 - x0) / 2
        p.ring(cx, cy, r, grey, 1.0)
        p.text(cx, cy, ch, 8.5, grey)

    return finish_atlas(p.im, (ATLAS_W * scale, ATLAS_H * scale))


def verify_png_8bit_rgba_noninterlaced(path):
    with open(path, "rb") as f:
        data = f.read(33)
    if len(data) < 33 or data[:8] != b"\x89PNG\r\n\x1a\n" or data[12:16] != b"IHDR":
        raise RuntimeError(f"{path}: invalid PNG header")
    w, h, depth, ctype, _comp, _filt, interlace = struct.unpack(">IIBBBBB", data[16:29])
    if (depth, ctype, interlace) != (8, 6, 0):
        raise RuntimeError(f"{path}: unsupported IHDR (depth={depth}, ctype={ctype}, interlace={interlace})")
    return w, h


# ---------------------------------------------------------------------------
# Build visual contact-sheet preview
# ---------------------------------------------------------------------------

def build_preview(drawable_dir, atlas_path, out_path, font_path):
    W = 1480
    H = 1280
    canvas = Image.new("RGBA", (W, H), (15, 17, 24, 255))
    d = ImageDraw.Draw(canvas)

    f_hdr = ImageFont.truetype(font_path, 26) if font_path else ImageFont.load_default()
    f_lbl = ImageFont.truetype(font_path, 18) if font_path else ImageFont.load_default()
    f_sub = ImageFont.truetype(font_path, 16) if font_path else ImageFont.load_default()

    # Section 1: Ground / Combat icons (15 items in 5 cols x 3 rows)
    d.text((36, 20), "TOUCH OVERLAY: GROUND / COMBAT & UTILITY ACTIONS (192x192 PNGs)", font=f_hdr, fill=(235, 238, 248, 255))
    col_w = (W - 72) // 5
    row_h = 152
    for i, (res_name, label, _) in enumerate(ICONS_GROUND):
        col = i % 5
        row = i // 5
        cx = 36 + col * col_w + col_w // 2
        cy = 114 + row * row_h
        # Mock translucent touch button circle
        d.ellipse((cx - 56, cy - 56, cx + 56, cy + 56), fill=(26, 29, 39, 255), outline=(140, 152, 180, 220), width=3)
        icon = Image.open(os.path.join(drawable_dir, res_name + ".png")).convert("RGBA").resize((76, 76), Image.LANCZOS)
        canvas.alpha_composite(icon, (cx - 38, cy - 38))
        d.text((cx, cy + 68), label, font=f_lbl, fill=(215, 220, 232, 255), anchor="mm")

    # Section 2: Dragon / Flight alternate icons (4 items in 1 row)
    y_dragon = 576
    d.line((36, y_dragon - 14, W - 36, y_dragon - 14), fill=(52, 58, 76, 255), width=2)
    d.text((36, y_dragon), "TOUCH OVERLAY: DRAGON / FLIGHT MODE (MIKHAIL)", font=f_hdr, fill=(255, 168, 118, 255))
    col_w4 = (W - 72) // 4
    for i, (res_name, label, _) in enumerate(ICONS_DRAGON):
        cx = 36 + i * col_w4 + col_w4 // 2
        cy = y_dragon + 92
        d.ellipse((cx - 56, cy - 56, cx + 56, cy + 56), fill=(36, 24, 24, 255), outline=(255, 132, 92, 220), width=3)
        icon = Image.open(os.path.join(drawable_dir, res_name + ".png")).convert("RGBA").resize((76, 76), Image.LANCZOS)
        canvas.alpha_composite(icon, (cx - 38, cy - 38))
        d.text((cx, cy + 68), label, font=f_lbl, fill=(245, 215, 200, 255), anchor="mm")

    # Section 3: In-game DOD3_PROMPTS atlas (1024x512)
    y_atlas = 768
    d.line((36, y_atlas - 14, W - 36, y_atlas - 14), fill=(52, 58, 76, 255), width=2)
    d.text((36, y_atlas), "IN-GAME PROMPT ATLAS: src/res/prompts/actions.png (1024x512 RGBA)", font=f_hdr, fill=(135, 215, 255, 255))

    ax, ay = 36, y_atlas + 42
    aw, ah = 896, 448
    # Checkerboard backdrop to inspect alpha cleanly
    for gy in range(0, ah, 16):
        for gx in range(0, aw, 16):
            c = (28, 31, 40, 255) if ((gx // 16 + gy // 16) % 2 == 0) else (22, 25, 33, 255)
            d.rectangle((ax + gx, ay + gy, ax + gx + 15, ay + gy + 15), fill=c)
    atlas = Image.open(atlas_path).convert("RGBA").resize((aw, ah), Image.LANCZOS)
    canvas.alpha_composite(atlas, (ax, ay))
    d.rectangle((ax, ay, ax + aw, ay + ah), outline=(88, 96, 118, 255), width=2)

    # Legend next to atlas
    lx = ax + aw + 36
    ly = ay + 8
    legend = [
        "Sprite Mapping inside Atlas:",
        "",
        "• Square (Light Attack)  -> Rose Sword + Slash",
        "• Triangle (Heavy Atk)   -> Emerald Greatsword",
        "• Cross (Jump)           -> Sky Leap Wing",
        "• Circle (Guard/Parry)   -> Crimson Shield",
        "• L1 / R1                -> Lock-On / Dodge",
        "• L2 / R2                -> Weapon Prev / Next",
        "• START / SELECT         -> Pause / Options Gear",
        "• LS / RS                -> Move / Camera Sticks",
        "• L3 / R3                -> Minimap / Recenter",
        "• D-Pad (Up / Down)      -> Gold / Emerald lit",
        "",
        "Pressed & Large variants included in all",
        "28 HUD_COMMON.menu.icon_button cells.",
    ]
    for idx_line, line in enumerate(legend):
        col = (240, 242, 250, 255) if idx_line == 0 else (188, 196, 214, 255)
        d.text((lx, ly + idx_line * 26), line, font=f_sub, fill=col)

    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    canvas.convert("RGB").save(out_path)


def main():
    root = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--drawable-dir", default=os.path.join(root, "android", "app", "src", "main", "res", "drawable-nodpi"))
    ap.add_argument("--prompts-dir", default=os.path.join(root, "src", "res", "prompts"))
    ap.add_argument("--preview", default=None)
    args = ap.parse_args()

    os.makedirs(args.drawable_dir, exist_ok=True)
    os.makedirs(args.prompts_dir, exist_ok=True)

    font_path = find_bold_font()

    count = 0
    for res_name, _, drawer in ICONS_GROUND + ICONS_DRAGON:
        out_png = os.path.join(args.drawable_dir, res_name + ".png")
        im = render_standalone_icon(drawer, size=192)
        im.save(out_png, compress_level=9)
        verify_png_8bit_rgba_noninterlaced(out_png)
        count += 1

    atlas_path = os.path.join(args.prompts_dir, "actions.png")
    atlas_im = render_actions_atlas(scale=4, font=font_path)
    atlas_im.save(atlas_path, compress_level=9)
    aw, ah = verify_png_8bit_rgba_noninterlaced(atlas_path)

    print(f"Generated {count} standalone 192x192 PNG icons in {args.drawable_dir}")
    print(f"Generated {aw}x{ah} prompt atlas at {atlas_path}")

    if args.preview:
        build_preview(args.drawable_dir, atlas_path, args.preview, font_path)
        print(f"Generated preview sheet at {args.preview}")


if __name__ == "__main__":
    main()
