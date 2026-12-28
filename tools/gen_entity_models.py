# -*- coding: utf-8 -*-
r"""生成三个阶段轮椅的实体模型（JSON 几何）和实体贴图（128×128 图集）。

输出：
  src/main/resources/assets/wheelcha/models/entity/wheelchair_diamond.json
  src/main/resources/assets/wheelcha/models/entity/wheelchair_netherite.json
  src/main/resources/assets/wheelcha/models/entity/wheelchair_dragon.json
  src/main/resources/assets/wheelcha/textures/entity/wheelchair_diamond.png
  src/main/resources/assets/wheelcha/textures/entity/wheelchair_netherite.png
  src/main/resources/assets/wheelcha/textures/entity/wheelchair_dragon.png

JSON 是本模组自己的简单格式，由 client/WheelChairRenderer.java 读取并直接画：
  {
    "format": 1, "tile": 32, "texture_size": 128, "px_per_block": 16,
    "groups": [
      {"name": "body", "parts": [ <part>, ... ]},
      {"name": "rear_wheel_L", "spin": {"center": [x,y,z], "radius": 0.30}, "parts": [...]},
      ...
    ]
  }
  part:
    {"type":"box", "mat":"carbon", "from":[x0,y0,z0], "to":[x1,y1,z1],
     "rot":[rx,ry,rz]?, "origin":[x,y,z]?}                      绕 origin 旋转（度，顺序 Rz*Ry*Rx）
    {"type":"cyl", "axis":"x|y|z", "mat":"tire", "c":[x,y,z], "r":半径, "hw":半长, "sides":n}
    {"type":"torus", "mat":"accent", "c":[x,y,z], "ring":主半径, "tube":管半径, "sides":n, "seg":m}
                                                                 圆环在 YZ 平面（轴 = X）
坐标：1 = 1 格；地面 y=0；车头朝 -Z。贴图图集 4×4 格、每格 32px，材质名 → 图集格子见 MATERIALS。
带 tint 的材质是灰度图，运行时乘阶段点缀色（accent_color）；emissive 的走第二遍自发光。

用法：python tools/gen_entity_models.py
"""
import json
import math
import os

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.normpath(os.path.join(HERE, '..', 'src', 'main', 'resources'))
OUT_MODELS = os.path.join(RES, 'assets', 'wheelcha', 'models', 'entity')
OUT_TEXTURES = os.path.join(RES, 'assets', 'wheelcha', 'textures', 'entity')

TILE = 32          # 每个材质格边长（像素）
ATLAS = 128        # 图集边长 = 4 格
P = 16.0           # 盒子的 UV 密度：每格 16 像素
P_CYL = 64.0       # 圆柱侧面的 UV 密度（细纹路才看得清）

# 材质名 → (列, 行, 是否乘点缀色, 是否自发光)
MATERIALS = {
    'carbon':    (0, 0, False, False),
    'accent':    (1, 0, True,  False),
    'accent_dk': (2, 0, True,  False),
    'tire':      (3, 0, False, False),
    'gloss':     (0, 1, False, False),
    'cushion':   (1, 1, False, False),
    'hub':       (2, 1, True,  False),
    'steel':     (3, 1, False, False),
    'glow':      (0, 2, True,  True),
    'darkmetal': (1, 2, False, False),
    'rubber':    (2, 2, False, False),
    'accent_lt': (3, 2, True,  False),
    'gem':       (0, 3, True,  True),
    'plate':     (1, 3, False, False),
    'white':     (3, 3, False, False),
}


# =====================================================================
# 一、贴图图集（程序画）
# =====================================================================

def _grid():
    y, x = np.mgrid[0:TILE, 0:TILE]
    return x.astype(np.float32), y.astype(np.float32)


def _hash(*vals):
    """确定性的伪随机噪声，值域 [-1, 1]"""
    out = np.zeros_like(vals[0], dtype=np.float32)
    for i, v in enumerate(vals):
        out += np.sin(v * (12.9898 + 7.233 * i) + 4.1414 * i) * 43758.5453
    frac = out - np.floor(out)
    return frac * 2.0 - 1.0


def _mix(a, b, t):
    a = np.asarray(a, dtype=np.float32)
    b = np.asarray(b, dtype=np.float32)
    t = np.asarray(t, dtype=np.float32)
    if t.ndim == 2 and a.ndim == 1:
        t = t[..., None]
    return a + (b - a) * t


def _gray(l):
    l = np.clip(l, 0, 255).astype(np.uint8)
    return np.dstack([l, l, l])


def tile_carbon(tier):
    x, y = _grid()
    bx, by = x // 4, y // 4
    horiz = ((bx + by) % 4) < 2
    # 沿着纱线方向的明暗带：横纱看 y，竖纱看 x
    t_h = ((y % 4) / 3.0)
    t_v = ((x % 4) / 3.0)
    shade_h = np.where(t_h < 0.5, 0.55 + 0.9 * t_h, 1.0 - 0.55 * (t_h - 0.5))
    shade_v = np.where(t_v < 0.5, 0.55 + 0.9 * t_v, 1.0 - 0.55 * (t_v - 0.5))
    shade = np.where(horiz, shade_h, shade_v)
    noise = _hash(x, y, bx, by) * 0.08
    pal = {
        'diamond':   ((26, 33, 44), (86, 116, 142)),
        'netherite': ((30, 25, 23), (104, 86, 58)),
        'dragon':    ((26, 18, 38), (96, 68, 140)),
    }[tier]
    rgb = _mix(pal[0], pal[1], np.clip(shade + noise, 0, 1))
    return np.clip(rgb, 0, 255).astype(np.uint8)


def tile_brushed(level, streak, band, diagonal=False, seed=1.0):
    x, y = _grid()
    n = _hash(x * 0.0 + seed, y * 0.0 + seed + 3.0)  # 占位
    if diagonal:
        line = (x + y) % TILE
    else:
        line = x + np.zeros_like(y)
    n1 = _hash(line, seed)                       # 同一条拉丝同亮度
    n2 = _hash(x, y, seed + 7.0) * 0.35
    l = level + streak * (n1 + n2)
    if diagonal:
        t = ((x + y) % TILE) / TILE
        l = l + band * np.exp(-((t - 0.30) / 0.07) ** 2) + 0.4 * band * np.exp(-((t - 0.62) / 0.05) ** 2)
    else:
        l = l + band * np.cos(2 * math.pi * (y / TILE - 0.30))
    return _gray(l)


def tile_hub():
    x, y = _grid()
    r = np.hypot(x - 15.5, y - 15.5)
    l = 168 + 34 * np.sin(r * 2.3) + 34 * (1 - r / 16.0) + 8 * _hash(x, y, 5.0)
    return _gray(l)


def tile_glow():
    x, y = _grid()
    r = np.hypot(x - 15.5, y - 15.5) / 16.0
    l = 255 - 150 * np.clip(r, 0, 1) ** 1.7
    return _gray(l)


def tile_gem(tier):
    x, y = _grid()
    dx, dy = x - 15.5, y - 15.5
    r = np.hypot(dx, dy)
    ang = np.arctan2(dy, dx)
    if tier == 'diamond':
        # 明亮式切割：台面 + 两圈交替明暗的刻面
        sector = np.floor(((ang + math.pi) / (2 * math.pi)) * 8.0) % 2
        l = np.zeros_like(r)
        l = np.where(r < 4.2, 255.0, l)
        l = np.where((r >= 4.2) & (r < 9.0), np.where(sector > 0, 240.0, 165.0), l)
        l = np.where((r >= 9.0) & (r < 13.0), np.where(sector > 0, 190.0, 110.0), l)
        l = np.where(r >= 13.0, 70.0, l)
        l = l + np.where((r < 4.2) & (dx < -1) & (dy < -1), 0.0, 0.0)
        return _gray(l)
    if tier == 'netherite':
        # 四芒星：十字星芒 + 斜向小星芒 + 中心亮核
        ax, ay = np.abs(dx), np.abs(dy)
        star = np.maximum(0.0, 1.0 - (ax * 0.62 + ay * 0.62) / 6.0) * np.exp(-np.minimum(ax, ay) * 0.55)
        diag = 0.45 * np.maximum(0.0, 1.0 - (ax + ay) / 15.0) * np.exp(-np.abs(ax - ay) * 0.9)
        l = 38 + 217 * np.clip(star + diag, 0, 1) + 40 * np.exp(-(r / 3.2) ** 2)
        l = np.where(r > 15.6, 26.0, l)
        return _gray(l)
    # dragon：竖瞳龙眼
    iris = 225 - 5.0 * r + 18 * np.sin(ang * 14.0) * (r / 16.0)
    l = np.where(r < 13.8, iris, 30.0 * np.clip(1.4 - r / 16.0, 0.2, 1.0))
    slit = np.abs(dx) < (1.1 + 0.45 * np.cos(np.clip(dy / 8.0, -1, 1) * math.pi / 2))
    l = np.where(slit & (np.abs(dy) < 8.2), 12.0, l)
    glint = np.hypot(dx + 3.6, dy + 4.2) < 1.5
    l = np.where(glint, 255.0, l)
    return _gray(l)


def tile_tire():
    x, y = _grid()
    base = np.full((TILE, TILE), 24.0, dtype=np.float32)
    groove = (y % 8) < 2
    base = np.where(groove, 10.0, base)
    block = ((x // 4 + y // 8) % 2) == 0
    base = np.where((~groove) & block, base + 7.0, base)
    # 胎纹斜槽
    chev = (((x + y) % 8) == 0) & (~groove)
    base = np.where(chev, base - 5.0, base)
    base = base + 2.5 * _hash(x, y, 11.0)
    return _gray(base)


def tile_gloss(seed, tint):
    x, y = _grid()
    t = ((x - y) % TILE) / TILE
    sheen = 34 * np.exp(-((t - 0.28) / 0.075) ** 2) + 12 * np.exp(-((t - 0.58) / 0.05) ** 2)
    l = 0.0
    base = np.array(tint, dtype=np.float32)
    rgb = base + sheen[..., None] + (2.0 * _hash(x, y, seed))[..., None]
    return np.clip(rgb, 0, 255).astype(np.uint8)


def tile_cushion(tier):
    x, y = _grid()
    if tier == 'diamond':
        # 打孔皮：斜向错位的小孔 + 细缝线
        base = np.array((44, 49, 60), dtype=np.float32)
        rgb = np.tile(base, (TILE, TILE, 1))
        u, v = x + 0.0, y + 0.0
        hole = ((np.mod(u - (y // 4 % 2) * 2.0, 4.0) < 1.0) & (np.mod(v, 4.0) < 1.0))
        rgb = np.where(hole[..., None], np.array((22, 24, 30), dtype=np.float32), rgb)
        rim = ((np.mod(u - (y // 4 % 2) * 2.0, 4.0) >= 1.0) & (np.mod(u - (y // 4 % 2) * 2.0, 4.0) < 2.0) & (np.mod(v, 4.0) < 1.0))
        rgb = np.where(rim[..., None], np.array((86, 98, 116), dtype=np.float32), rgb)
        return np.clip(rgb, 0, 255).astype(np.uint8)
    if tier == 'netherite':
        # 菱形绗缝：暗缝 + 亮线
        base = np.array((46, 38, 32), dtype=np.float32)
        rgb = np.tile(base, (TILE, TILE, 1))
        d1 = np.mod(x + y, 16.0)
        d2 = np.mod(x - y, 16.0)
        seam = (d1 < 1.0) | (d2 < 1.0)
        hi = ((d1 >= 1.0) & (d1 < 2.0)) | ((d2 >= 1.0) & (d2 < 2.0))
        rgb = np.where(seam[..., None], np.array((20, 16, 14), dtype=np.float32), rgb)
        rgb = np.where(hi[..., None], np.array((138, 108, 56), dtype=np.float32), rgb)
        pad = np.where((d1 >= 2.0) & (d1 < 4.0), 10.0, 0.0) + np.where((d2 >= 2.0) & (d2 < 4.0), 10.0, 0.0)
        rgb = rgb + pad[..., None]
        return np.clip(rgb, 0, 255).astype(np.uint8)
    # dragon：鳞片皮
    base = np.array((38, 29, 54), dtype=np.float32)
    rgb = np.tile(base, (TILE, TILE, 1))
    row = y // 8
    ox = (row % 2) * 4.0
    lx = np.mod(x + ox, 8.0)
    ly = np.mod(y, 8.0)
    edge = (np.hypot(lx - 4.0, ly - 1.0) > 4.4) & (ly < 6.0)
    hi = (np.hypot(lx - 4.0, ly - 1.0) > 3.5) & (np.hypot(lx - 4.0, ly - 1.0) <= 4.4) & (ly < 6.0)
    rgb = np.where(edge[..., None], np.array((20, 14, 32), dtype=np.float32), rgb)
    rgb = np.where(hi[..., None], np.array((96, 66, 142), dtype=np.float32), rgb)
    rgb = rgb + (np.clip(ly - 2.0, 0, 4) * 2.0)[..., None]
    return np.clip(rgb, 0, 255).astype(np.uint8)


def tile_steel():
    x, y = _grid()
    l = 176 + 12 * _hash(y + 0.0, 3.0) + 4 * _hash(x, y, 9.0) + 14 * np.cos(2 * math.pi * (y / TILE - 0.35))
    return _gray(l)


def tile_plate():
    x, y = _grid()
    base = np.full((TILE, TILE), 132.0, dtype=np.float32)
    # 交错排列的菱形防滑凸点
    row = y // 8
    ox = (row % 2) * 4.0
    lx = np.mod(x + ox, 8.0) - 4.0
    ly = np.mod(y, 8.0) - 4.0
    d = np.abs(lx) + np.abs(ly)
    base = np.where(d < 2.2, 205.0, base)
    base = np.where((d >= 2.2) & (d < 3.2), 92.0, base)
    base = base + 4 * _hash(x, y, 13.0)
    return _gray(base)


def tile_darkmetal():
    x, y = _grid()
    l = 76 + 10 * _hash(y + 0.0, 21.0) + 3 * _hash(x, y, 23.0) + 9 * np.cos(2 * math.pi * (y / TILE - 0.3))
    return _gray(l)


def tile_rubber():
    x, y = _grid()
    l = 32 + 4.0 * _hash(x, y, 31.0)
    return _gray(l)


def build_atlas(tier):
    img = np.zeros((ATLAS, ATLAS, 3), dtype=np.uint8)
    tiles = {
        'carbon': tile_carbon(tier),
        'accent': tile_brushed(202, 13, 16, seed=1.0 + {'diamond': 0, 'netherite': 5, 'dragon': 9}[tier]),
        'accent_dk': tile_brushed(116, 11, 9, seed=2.0 + {'diamond': 0, 'netherite': 5, 'dragon': 9}[tier]),
        'tire': tile_tire(),
        'gloss': tile_gloss(3.0, {'diamond': (24, 28, 36), 'netherite': (26, 24, 26), 'dragon': (28, 22, 40)}[tier]),
        'cushion': tile_cushion(tier),
        'hub': tile_hub(),
        'steel': tile_steel(),
        'glow': tile_glow(),
        'darkmetal': tile_darkmetal(),
        'rubber': tile_rubber(),
        'accent_lt': tile_brushed(234, 9, 22, diagonal=True, seed=4.0 + {'diamond': 0, 'netherite': 5, 'dragon': 9}[tier]),
        'gem': tile_gem(tier),
        'plate': tile_plate(),
        'white': np.full((TILE, TILE, 3), 255, dtype=np.uint8),
    }
    for name, (col, row, _tint, _emis) in MATERIALS.items():
        img[row * TILE:(row + 1) * TILE, col * TILE:(col + 1) * TILE] = tiles[name]
    return img


# =====================================================================
# 二、几何构建
# =====================================================================

class Builder:
    def __init__(self):
        self.groups = []
        self._parts = None

    def group(self, name, spin=None):
        g = {'name': name}
        if spin is not None:
            g['spin'] = {'center': [_r(c) for c in spin[0]], 'radius': _r(spin[1])}
        g['parts'] = []
        self.groups.append(g)
        self._parts = g['parts']
        return self

    def box(self, mat, x0, y0, z0, x1, y1, z1, rot=None, origin=None):
        assert mat in MATERIALS, mat
        p = {'type': 'box', 'mat': mat,
             'from': [_r(min(x0, x1)), _r(min(y0, y1)), _r(min(z0, z1))],
             'to': [_r(max(x0, x1)), _r(max(y0, y1)), _r(max(z0, z1))]}
        if rot is not None:
            p['rot'] = [_r(v) for v in rot]
            p['origin'] = [_r(v) for v in (origin if origin is not None else (0, 0, 0))]
        self._parts.append(p)
        return p

    def cyl(self, axis, mat, c, r, hw, sides=16):
        assert mat in MATERIALS and axis in 'xyz', mat
        p = {'type': 'cyl', 'axis': axis, 'mat': mat, 'c': [_r(v) for v in c],
             'r': _r(r), 'hw': _r(hw), 'sides': int(sides)}
        self._parts.append(p)
        return p

    def torus(self, mat, c, ring, tube, sides=20, seg=6):
        """YZ 平面里的圆环（轴 = X）：c 圆心，ring 主半径，tube 管半径"""
        assert mat in MATERIALS, mat
        p = {'type': 'torus', 'mat': mat, 'c': [_r(v) for v in c],
             'ring': _r(ring), 'tube': _r(tube), 'sides': int(sides), 'seg': int(seg)}
        self._parts.append(p)
        return p


def _r(v):
    return round(float(v), 4)


def beam(b, mat, x, w, t, y0, z0, y1, z1):
    """在 x 处画一根从 (y0,z0) 到 (y1,z1) 的方管（绕 X 轴倾斜）"""
    dy, dz = y1 - y0, z1 - z0
    length = math.hypot(dy, dz)
    a = math.degrees(math.atan2(-dy, dz))
    cy, cz = (y0 + y1) / 2.0, (z0 + z1) / 2.0
    return b.box(mat, x - w / 2, cy - t / 2, cz - length / 2, x + w / 2, cy + t / 2, cz + length / 2,
                 rot=[a, 0, 0], origin=[x, cy, cz])


def blade_x(b, mat, pivot, xa, xb, width, thick, ry, rz, side):
    """从 pivot 向车外侧（+X*side）伸出的叶片/翼片：沿局部 +X 长 xa..xb，宽（Z）width，厚（Y）thick。
    ry/rz 为右侧（side=+1）的角度；左侧镜像后取负。"""
    px, py, pz = pivot
    x0, x1 = px + side * xa, px + side * xb
    return b.box(mat, x0, py - thick / 2, pz - width / 2, x1, py + thick / 2, pz + width / 2,
                 rot=[0, side * ry, side * rz], origin=[px, py, pz])


def spoke(b, mat, c, x_plane, half_thick, r0, r1, width, angle_deg):
    """车轮辐条：在 x=x_plane 平面里，从半径 r0 到 r1 的细条，绕轮心转 angle_deg"""
    cx, cy, cz = c
    return b.box(mat, x_plane - half_thick, cy + r0, cz - width / 2, x_plane + half_thick, cy + r1, cz + width / 2,
                 rot=[angle_deg, 0, 0], origin=[cx, cy, cz])


# ---------------- 尺寸常量 ----------------
RW_X, RW_Y, RW_Z, RW_R, RW_HW = 0.355, 0.300, 0.100, 0.300, 0.036   # 后大轮
CW_X, CW_Y, CW_Z, CW_R, CW_HW = 0.275, 0.095, -0.395, 0.095, 0.026  # 前万向轮


def build_rear_wheel(b, side, style):
    cx, cy, cz = side * RW_X, RW_Y, RW_Z
    b.cyl('x', 'tire', (cx, cy, cz), RW_R, RW_HW, 18)
    if style == 'diamond':
        b.cyl('x', 'accent_dk', (cx, cy, cz), 0.248, 0.040, 18)
        b.cyl('x', 'accent', (cx, cy, cz), 0.062, 0.047, 12)
        b.cyl('x', 'accent_lt', (cx, cy, cz), 0.030, 0.052, 10)
        n, w, t = 5, 0.020, 0.010
        for k in range(n):
            spoke(b, 'accent', (cx, cy, cz), cx + side * 0.043, t / 2, 0.050, 0.240, w, k * 360.0 / n + 90)
        b.torus('accent', (cx + side * 0.066, cy, cz), 0.262, 0.009, 20, 6)
        b.torus('accent_lt', (cx + side * 0.041, cy, cz), 0.228, 0.006, 20, 4)
    elif style == 'netherite':
        b.cyl('x', 'accent', (cx, cy, cz), 0.250, 0.042, 18)
        b.cyl('x', 'accent_dk', (cx, cy, cz), 0.210, 0.044, 18)
        b.cyl('x', 'accent', (cx, cy, cz), 0.088, 0.050, 12)
        b.cyl('x', 'accent_lt', (cx, cy, cz), 0.046, 0.058, 10)
        n, w, t = 8, 0.030, 0.014
        for k in range(n):
            spoke(b, 'accent', (cx, cy, cz), cx + side * 0.046, t / 2, 0.060, 0.205, w, k * 360.0 / n + 22.5)
        b.torus('accent', (cx + side * 0.064, cy, cz), 0.264, 0.016, 20, 6)
    else:  # dragon
        b.cyl('x', 'accent_dk', (cx, cy, cz), 0.250, 0.041, 18)
        b.cyl('x', 'accent_dk', (cx, cy, cz), 0.078, 0.048, 12)
        b.cyl('x', 'gem', (cx + side * 0.002, cy, cz), 0.036, 0.054, 12)
        n, w, t = 6, 0.034, 0.011
        for k in range(n):
            spoke(b, 'accent', (cx, cy, cz), cx + side * 0.043, t / 2, 0.050, 0.240, w, k * 360.0 / n)
            # 辐条外半段收窄，做出刀锋感
            spoke(b, 'accent_dk', (cx, cy, cz), cx + side * 0.047, t / 2, 0.150, 0.242, w * 0.45, k * 360.0 / n)
        b.torus('accent', (cx + side * 0.066, cy, cz), 0.262, 0.012, 20, 6)
        b.torus('accent_lt', (cx + side * 0.042, cy, cz), 0.228, 0.006, 20, 4)


def build_caster_wheel(b, side, style):
    cx, cy, cz = side * CW_X, CW_Y, CW_Z
    b.cyl('x', 'tire', (cx, cy, cz), CW_R, CW_HW, 14)
    hub = {'diamond': 'accent', 'netherite': 'accent_lt', 'dragon': 'accent_dk'}[style]
    b.cyl('x', 'accent_dk', (cx, cy, cz), 0.058, 0.031, 10)
    b.cyl('x', hub, (cx, cy, cz), 0.030, 0.034, 8)


def build_body_common(b, style, rail_mat, back_shell, fork_mat, foot_mat):
    s_list = (-1, 1)
    # ---- 座垫 ----
    b.box('cushion', -0.235, 0.492, -0.272, 0.235, 0.570, 0.212)
    b.box('cushion', -0.212, 0.570, -0.250, 0.212, 0.586, 0.194)
    for s in s_list:
        b.box('cushion', s * 0.232, 0.548, -0.252, s * 0.262, 0.630, 0.198)      # 侧翼护垫
        b.box('accent_dk', s * 0.258, 0.520, -0.258, s * 0.270, 0.556, 0.204)    # 侧饰条
    b.box('darkmetal', -0.225, 0.466, -0.258, 0.225, 0.492, 0.196)              # 座盆底板

    # ---- 靠背 ----
    b.box('cushion', -0.228, 0.590, 0.234, 0.228, 1.068, 0.276)
    b.box(back_shell, -0.252, 0.578, 0.272, 0.252, 1.082, 0.300)
    for s in s_list:
        b.box('cushion', s * 0.226, 0.630, 0.178, s * 0.258, 1.010, 0.240)      # 靠背侧翼
        b.box('accent_dk', s * 0.238, 0.585, 0.298, s * 0.262, 1.080, 0.318)    # 靠背边框
        b.box('accent_dk', s * 0.200, 0.560, 0.300, s * 0.232, 1.085, 0.326)    # 靠背立柱
        beam(b, 'accent_dk', s * 0.216, 0.034, 0.036, 0.310, 0.085, 0.600, 0.312)  # 斜撑
    b.box('accent', -0.262, 1.080, 0.264, 0.262, 1.110, 0.326)                  # 推手横把
    for s in s_list:
        b.box('rubber', s * 0.100, 1.076, 0.260, s * 0.245, 1.114, 0.330)       # 橡胶握把

    # ---- 扶手 ----
    for s in s_list:
        b.box('cushion', s * 0.238, 0.812, -0.130, s * 0.318, 0.846, 0.120)     # 扶手软垫
        b.box('accent_dk', s * 0.250, 0.786, -0.115, s * 0.310, 0.812, 0.115)   # 扶手托架
        b.box(rail_mat, s * 0.310, 0.792, -0.112, s * 0.323, 0.822, 0.112)      # 外侧饰条
        b.box('accent_dk', s * 0.232, 0.500, 0.036, s * 0.266, 0.790, 0.074)    # 后支撑
        b.box('accent_dk', s * 0.232, 0.468, -0.092, s * 0.266, 0.790, -0.054)  # 前支撑

    # ---- 车架 ----
    for s in s_list:
        beam(b, rail_mat, s * 0.215, 0.046, 0.050, 0.300, 0.085, 0.208, -0.372)   # 主侧梁
        beam(b, rail_mat, s * 0.215, 0.046, 0.050, 0.300, 0.085, 0.468, 0.162)    # 后短梁
        b.box('accent_dk', s * 0.190, 0.200, -0.402, s * 0.300, 0.238, -0.356)    # 前轮连接座
        b.box(fork_mat, s * CW_X - 0.048, 0.178, -0.428, s * CW_X + 0.048, 0.224, -0.360)  # 万向轮叉冠
        for e in (-1, 1):                                                          # 叉板
            fx = s * CW_X + e * 0.033
            b.box(fork_mat, fx - 0.007, 0.075, -0.428, fx + 0.007, 0.184, -0.360)
        b.cyl('y', 'steel', (s * CW_X, 0.236, -0.394), 0.020, 0.022, 8)            # 转向轴
    b.box(rail_mat, -0.200, 0.196, -0.392, 0.200, 0.228, -0.362)                # 前横管
    b.box(rail_mat, -0.200, 0.270, 0.060, 0.200, 0.300, 0.090)                  # 后横管
    b.cyl('x', 'darkmetal', (0.0, 0.300, 0.100), 0.020, 0.200, 8)               # 后轴

    # ---- 脚踏 ----
    for s in s_list:
        beam(b, 'accent_dk', s * 0.192, 0.030, 0.034, 0.212, -0.385, 0.128, -0.470)   # 脚踏吊架
        o = (s * 0.1225, 0.124, -0.5185)
        b.box(foot_mat, s * 0.030, 0.112, -0.612, s * 0.215, 0.136, -0.425, rot=[7, 0, 0], origin=o)
        b.box('accent', s * 0.030, 0.128, -0.630, s * 0.215, 0.152, -0.606, rot=[7, 0, 0], origin=o)  # 前挡边
        b.box('accent_dk', s * 0.202, 0.132, -0.608, s * 0.218, 0.162, -0.428, rot=[7, 0, 0], origin=o)  # 外侧挡边


# ---------------- 三个阶段的专属部件 ----------------

def extras_diamond(b):
    # 座下气动舱（亮黑）
    b.box('gloss', -0.190, 0.405, -0.170, 0.190, 0.468, 0.140)
    b.box('gloss', -0.140, 0.372, -0.110, 0.140, 0.405, 0.080)
    b.box('gloss', -0.090, 0.350, -0.070, 0.090, 0.372, 0.020)
    b.box('accent_lt', -0.196, 0.436, -0.150, 0.196, 0.448, 0.120)
    for s in (-1, 1):
        # 侧翼气动板
        b.box('gloss', s * 0.244, 0.330, -0.250, s * 0.262, 0.470, 0.060)
        b.box('accent_lt', s * 0.260, 0.400, -0.242, s * 0.268, 0.414, 0.052)
        # 扶手前小翼
        b.box('accent', s * 0.242, 0.782, -0.146, s * 0.316, 0.820, -0.116)
    # 靠背冰晶徽记（背面）：金属菱形底 + 自发光宝石
    b.box('accent', -0.088, 0.924, 0.300, 0.088, 1.100, 0.318, rot=[0, 0, 45], origin=[0.0, 1.012, 0.309])
    b.box('accent_dk', -0.064, 0.948, 0.314, 0.064, 1.076, 0.324, rot=[0, 0, 45], origin=[0.0, 1.012, 0.319])
    b.box('gem', -0.040, 0.972, 0.320, 0.040, 1.052, 0.330, rot=[0, 0, 45], origin=[0.0, 1.012, 0.325])
    # 横把顶部亮条
    b.box('accent_lt', -0.262, 1.110, 0.272, 0.262, 1.118, 0.318)


def fender(b, side, a0, a1, nseg, rm, th, width, mat, spine_mat):
    """后轮挡泥板：从角度 a0 到 a1（度，0=正上方，正方向朝车头 -Z）"""
    cx, cy, cz = side * RW_X, RW_Y, RW_Z
    for i in range(nseg):
        t = (i + 0.5) / nseg
        a = math.radians(a0 + (a1 - a0) * t)
        d = (a1 - a0) / nseg
        seg_len = rm * math.radians(d) * 1.16
        m = mat
        if i == 0 or i == nseg - 1:
            m = 'accent_dk'
        b.box(m, cx - width / 2, cy + rm - th / 2, cz - seg_len / 2,
              cx + width / 2, cy + rm + th / 2, cz + seg_len / 2,
              rot=[-math.degrees(a), 0, 0], origin=[cx, cy, cz])
        if spine_mat:
            b.box(spine_mat, cx - 0.017, cy + rm + th / 2 - 0.002, cz - seg_len * 0.52,
                  cx + 0.017, cy + rm + th / 2 + 0.016, cz + seg_len * 0.52,
                  rot=[-math.degrees(a), 0, 0], origin=[cx, cy, cz])


def extras_netherite(b):
    for s in (-1, 1):
        fender(b, s, 32.0, 158.0, 7, 0.334, 0.024, 0.100, 'gloss', 'accent')   # 金脊黑甲挡泥板
        # 挡泥板前后支撑杆
        beam(b, 'accent_dk', s * RW_X, 0.024, 0.024, RW_Y, RW_Z, RW_Y + 0.334 * math.cos(math.radians(158)), RW_Z - 0.334 * math.sin(math.radians(158)))
        beam(b, 'accent_dk', s * RW_X, 0.024, 0.024, RW_Y, RW_Z, RW_Y + 0.334 * math.cos(math.radians(32)), RW_Z - 0.334 * math.sin(math.radians(32)))
        # 侧装甲裙板
        b.box('gloss', s * 0.250, 0.400, -0.270, s * 0.274, 0.560, 0.230)
        b.box('accent', s * 0.270, 0.412, -0.268, s * 0.280, 0.432, 0.228)
        b.box('accent_dk', s * 0.266, 0.400, -0.284, s * 0.284, 0.560, -0.266)
        # 扶手前金饰
        b.box('accent', s * 0.244, 0.780, -0.152, s * 0.318, 0.822, -0.118)
    # 靠背金冠徽记：大菱形金框 + 暗底 + 四芒星
    cy = 0.962
    b.box('accent', -0.100, cy - 0.100, 0.300, 0.100, cy + 0.100, 0.318, rot=[0, 0, 45], origin=[0.0, cy, 0.309])
    b.box('accent_dk', -0.072, cy - 0.072, 0.314, 0.072, cy + 0.072, 0.324, rot=[0, 0, 45], origin=[0.0, cy, 0.319])
    b.box('gem', -0.040, cy - 0.040, 0.320, 0.040, cy + 0.040, 0.330, rot=[0, 0, 45], origin=[0.0, cy, 0.325])
    # 靠背顶部金沿
    b.box('accent', -0.252, 1.070, 0.296, 0.252, 1.086, 0.320)


def wing_blade(b, side, k):
    params = [
        # pivot(x,y,z), L, ry, rz, widths (seg1, seg2, tip), thick
        ((0.246, 0.955, 0.296), 0.360, -16.0, 40.0, (0.062, 0.048, 0.028), 0.024),
        ((0.246, 0.920, 0.310), 0.320, -28.0, 24.0, (0.058, 0.045, 0.026), 0.022),
        ((0.244, 0.885, 0.320), 0.270, -40.0, 10.0, (0.054, 0.042, 0.024), 0.021),
        ((0.240, 0.850, 0.328), 0.210, -54.0, -4.0, (0.048, 0.036, 0.020), 0.020),
    ]
    (px, py, pz), L, ry, rz, (w1, w2, w3), th = params[k]
    pivot = (side * px, py, pz)
    segs = [(0.0, 0.42, w1, 'gloss'), (0.42, 0.76, w2, 'gloss'), (0.76, 1.0, w3, 'accent')]
    for a, c, w, mat in segs:
        blade_x(b, mat, pivot, a * L, c * L, w, th, ry, rz, side)
    # 翼骨亮边（前缘）
    blade_x(b, 'accent_lt', pivot, 0.0, 0.76 * L, 0.012, th + 0.006, ry, rz, side)


def extras_dragon(b):
    for s in (-1, 1):
        # 翼根肩甲
        b.box('accent_dk', s * 0.232, 0.838, 0.284, s * 0.264, 0.985, 0.320)
        for k in range(4):
            wing_blade(b, s, k)
        # 龙角（两根，两段，上段更外弯）
        bx, by, bz = s * 0.150, 1.072, 0.292
        b.box('accent_dk', bx - 0.022, by, bz - 0.022, bx + 0.022, by + 0.115, bz + 0.022, rot=[14, 0, -s * 22], origin=[bx, by, bz])
        b.box('accent_lt', bx - 0.014, by + 0.095, bz - 0.014, bx + 0.014, by + 0.200, bz + 0.014, rot=[26, 0, -s * 45], origin=[bx, by, bz])
        # 尾翼
        tx, ty, tz = s * 0.150, 0.530, 0.300
        b.box('gloss', tx - 0.024, ty - 0.020, tz, tx + 0.024, ty + 0.020, tz + 0.170, rot=[16, s * 15, 0], origin=[tx, ty, tz])
        b.box('accent', tx - 0.014, ty - 0.012, tz + 0.160, tx + 0.014, ty + 0.012, tz + 0.275, rot=[16, s * 15, 0], origin=[tx, ty, tz])
        # 扶手前端爪饰
        b.box('accent', s * 0.240, 0.792, -0.164, s * 0.316, 0.830, -0.126)
        b.box('accent_lt', s * 0.256, 0.800, -0.202, s * 0.300, 0.822, -0.162, rot=[0, 0, -s * 0])
        # 脚踏龙爪（三趾）
        o = (s * 0.1225, 0.124, -0.5185)
        for txo in (0.062, 0.122, 0.182):
            x = s * txo
            b.box('accent_lt', x - 0.017, 0.128, -0.664, x + 0.017, 0.150, -0.612, rot=[16, 0, 0], origin=[x, 0.14, -0.612])
    # 靠背中央脊鳍（后掠）
    b.box('accent_dk', -0.014, 1.085, 0.270, 0.014, 1.235, 0.350, rot=[22, 0, 0], origin=[0.0, 1.085, 0.300])
    b.box('accent', -0.017, 1.090, 0.256, 0.017, 1.222, 0.276, rot=[22, 0, 0], origin=[0.0, 1.085, 0.300])
    # 龙蛋核心：金属圆座 + 自发光宝珠
    b.cyl('z', 'accent_dk', (0.0, 0.940, 0.300), 0.094, 0.024, 16)
    b.cyl('z', 'accent', (0.0, 0.940, 0.306), 0.078, 0.026, 16)
    b.cyl('z', 'gem', (0.0, 0.940, 0.332), 0.060, 0.020, 14)
    # 靠背下沿饰条
    b.box('accent_dk', -0.228, 0.586, 0.300, 0.228, 0.606, 0.312)


TIERS = {
    'diamond': dict(rail='accent', shell='gloss', fork='gloss', foot='steel'),
    'netherite': dict(rail='accent_dk', shell='carbon', fork='accent_dk', foot='plate'),
    'dragon': dict(rail='accent_dk', shell='carbon', fork='accent_dk', foot='gloss'),
}


def build_tier(tier):
    st = TIERS[tier]
    b = Builder()
    # 先声明组：body 放静态件，车轮单独成组（渲染时绕 X 轴滚动）
    b.group('body')
    build_body_common(b, tier, st['rail'], st['shell'], st['fork'], st['foot'])
    if tier == 'diamond':
        extras_diamond(b)
    elif tier == 'netherite':
        extras_netherite(b)
    else:
        extras_dragon(b)
    for side, tag in ((1, 'right'), (-1, 'left')):
        b.group('rear_wheel_' + tag, spin=((side * RW_X, RW_Y, RW_Z), RW_R))
        build_rear_wheel(b, side, tier)
    for side, tag in ((1, 'right'), (-1, 'left')):
        b.group('caster_' + tag, spin=((side * CW_X, CW_Y, CW_Z), CW_R))
        build_caster_wheel(b, side, tier)
    return {'format': 1, 'tile': TILE, 'texture_size': ATLAS, 'px_per_block': P, 'groups': b.groups}


def main():
    os.makedirs(OUT_MODELS, exist_ok=True)
    os.makedirs(OUT_TEXTURES, exist_ok=True)
    for tier in ('diamond', 'netherite', 'dragon'):
        model = build_tier(tier)
        path = os.path.join(OUT_MODELS, 'wheelchair_%s.json' % tier)
        with open(path, 'w', encoding='utf-8', newline='\n') as f:
            f.write(json.dumps(model, ensure_ascii=False, separators=(',', ':')) + '\n')
        nparts = sum(len(g['parts']) for g in model['groups'])
        atlas = build_atlas(tier)
        Image.fromarray(atlas, 'RGB').save(os.path.join(OUT_TEXTURES, 'wheelchair_%s.png' % tier))
        print('[ok] %-9s parts=%d groups=%d  model=%dB  atlas=%dB' % (
            tier, nparts, len(model['groups']), os.path.getsize(path),
            os.path.getsize(os.path.join(OUT_TEXTURES, 'wheelchair_%s.png' % tier))))


if __name__ == '__main__':
    main()
