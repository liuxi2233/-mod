# -*- coding: utf-8 -*-
r"""轮椅实体模型的离线预览渲染（纯 Python 软光栅，不依赖 Minecraft）。

直接读取 gen_entity_models.py 生成的 JSON 模型和贴图图集，按 WheelChairRenderer 相同的规则
（盒子/圆柱/圆环 + UV 投影 + 点缀色 + 自发光）算出三角形，再做 z-buffer 光栅化。
用途：改完模型不用进游戏就能先看三视图；`tools/gen_entity_models.py` 的几何与 Java 渲染器是同一份 JSON。

用法：python tools/preview_entity_models.py [输出目录]
      默认输出到 <项目>/preview/（每阶段一张 4 视图 + 一张三阶段总览）
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.normpath(os.path.join(HERE, '..', 'src', 'main', 'resources'))
MODEL_DIR = os.path.join(RES, 'assets', 'wheelcha', 'models', 'entity')
TEX_DIR = os.path.join(RES, 'assets', 'wheelcha', 'textures', 'entity')

TIERS = ('diamond', 'netherite', 'dragon')
# 与 WheelchairConfig 默认 accent_color 一致
ACCENTS = {'diamond': (0x8D, 0xD9, 0xF2), 'netherite': (0xCC, 0xA4, 0x36), 'dragon': (0x9E, 0x4D, 0xD9)}
# 与 gen_entity_models.MATERIALS 一致：材质 → (列, 行, tint, emissive)
MATERIALS = {
    'carbon': (0, 0, False, False), 'accent': (1, 0, True, False), 'accent_dk': (2, 0, True, False),
    'tire': (3, 0, False, False), 'gloss': (0, 1, False, False), 'cushion': (1, 1, False, False),
    'hub': (2, 1, True, False), 'steel': (3, 1, False, False), 'glow': (0, 2, True, True),
    'darkmetal': (1, 2, False, False), 'rubber': (2, 2, False, False), 'accent_lt': (3, 2, True, False),
    'gem': (0, 3, True, True), 'plate': (1, 3, False, False), 'white': (3, 3, False, False),
}

# 视角：名字 → (yaw°, pitch°, 距离, 目标点)
VIEWS = [
    ('前 3/4',  -32.0, 14.0, 2.55, (0.0, 0.60, 0.02)),
    ('侧面',    -90.0,  6.0, 2.55, (0.0, 0.60, 0.02)),
    ('后 3/4',  148.0, 18.0, 2.60, (0.0, 0.62, 0.06)),
    ('背面',    180.0,  6.0, 2.20, (0.0, 0.66, 0.10)),
]


def rot_x(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0, 0], [0, c, -s, 0], [0, s, c, 0], [0, 0, 0, 1]], dtype=np.float64)


def rot_y(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, 0, s, 0], [0, 1, 0, 0], [-s, 0, c, 0], [0, 0, 0, 1]], dtype=np.float64)


def rot_z(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s, 0, 0], [s, c, 0, 0], [0, 0, 1, 0], [0, 0, 0, 1]], dtype=np.float64)


def translate(v):
    m = np.eye(4)
    m[:3, 3] = v
    return m


def mod(v, m):
    return ((v % m) + m) % m


def face_uv(coords, axis, tile, px):
    """按面法线所在轴把模型坐标投影成图集像素坐标（与 WheelChairRenderer.faceUV 一致）"""
    if axis == 'x':
        lu, lv = coords[:, 2] * px, -coords[:, 1] * px
    elif axis == 'y':
        lu, lv = coords[:, 0] * px, coords[:, 2] * px
    else:
        lu, lv = coords[:, 0] * px, -coords[:, 1] * px
    return mod(lu, tile), mod(lv, tile)


def emit(parts, M, model, faces):
    tile, tex, px = model['tile'], model['texture_size'], model['px_per_block']
    p_cyl = 64.0
    for part in parts:
        mat = part['mat']
        col, row, tint, emis = MATERIALS[mat]
        if 'emissive' in part:
            emis = bool(part['emissive'])
        # 固定色部件（JSON 里写了 "color"）：不跟 accent 走，直接乘这个颜色
        fixed = None
        if 'color' in part:
            cs = str(part['color']).replace('#', '')
            fixed = np.array([int(cs[i:i + 2], 16) / 255.0 for i in (0, 2, 4)], dtype=np.float32)
            tint = False
        ou, ov = col * tile, row * tile
        P = M
        if 'rot' in part:
            rx, ry, rz = [math.radians(v) for v in part['rot']]
            o = part['origin']
            P = M @ translate(o) @ rot_z(rz) @ rot_y(ry) @ rot_x(rx) @ translate([-c for c in o])

        def push(coords, normals, lu, lv):
            w = (coords @ P[:3, :3].T) + P[:3, 3]
            n = normals @ P[:3, :3].T
            u = ((ou + lu) / tex)[:, None]
            v = ((ov + lv) / tex)[:, None]
            uv = np.hstack([u, v])
            faces.append((w, n, uv, tint, emis, None, fixed))

        if part['type'] == 'box':
            x0, y0, z0 = part['from']
            x1, y1, z1 = part['to']
            quads = {
                'x': [[(x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0)],
                      [(x1, y0, z0), (x1, y0, z1), (x1, y1, z1), (x1, y1, z0)]],
                'y': [[(x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1)],
                      [(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)]],
                'z': [[(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0)],
                      [(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)]],
            }
            for axis in 'xyz':
                k = 'xyz'.index(axis)
                for qi, quad in enumerate(quads[axis]):
                    co = np.array(quad, dtype=np.float64)
                    n = np.zeros((4, 3))
                    n[:, k] = 1.0 if qi == 1 else -1.0
                    lu, lv = face_uv(co, axis, tile, px)
                    push(co, n, lu, lv)
        elif part['type'] == 'cyl':
            axis = part['axis']
            c = np.array(part['c'], dtype=np.float64)
            r, hw, sides = part['r'], part['hw'], part['sides']
            a_vec = np.zeros(3)
            a_vec['xyz'.index(axis)] = 1.0
            if axis == 'x':
                r0, r1 = np.array([0, 1.0, 0]), np.array([0, 0, 1.0])
            elif axis == 'y':
                r0, r1 = np.array([0, 0, 1.0]), np.array([1.0, 0, 0])
            else:
                r0, r1 = np.array([1.0, 0, 0]), np.array([0, 1.0, 0])
            for i in range(sides):
                t0 = 2 * math.pi * i / sides
                t1 = 2 * math.pi * (i + 1) / sides
                d0 = math.cos(t0) * r0 + math.sin(t0) * r1
                d1 = math.cos(t1) * r0 + math.sin(t1) * r1
                co = np.array([c - a_vec * hw + d0 * r, c + a_vec * hw + d0 * r,
                               c + a_vec * hw + d1 * r, c - a_vec * hw + d1 * r])
                n = np.array([d0, d0, d1, d1])
                lu = np.array([0.0, 2 * hw * p_cyl, 2 * hw * p_cyl, 0.0])
                lv = np.array([t0 * r * p_cyl, t0 * r * p_cyl, t1 * r * p_cyl, t1 * r * p_cyl])
                push(co, n, mod(lu, tile), mod(lv, tile))
                # 两个端盖（用退化四边形表示扇形）
                for sgn in (-1.0, 1.0):
                    cc = c + a_vec * hw * sgn
                    co = np.array([cc, cc + d0 * r, cc + d1 * r, cc + d1 * r])
                    n = np.tile(a_vec * sgn, (4, 1))
                    lu, lv = face_uv(co, axis, tile, px)
                    push(co, n, lu, lv)
        elif part['type'] == 'torus':
            c = np.array(part['c'], dtype=np.float64)
            ring, tube, sides, seg = part['ring'], part['tube'], part['sides'], part['seg']
            ex = np.array([1.0, 0, 0])

            def pt(phi, psi):
                rad = np.array([0.0, math.cos(phi), math.sin(phi)])
                return c + rad * (ring + tube * math.cos(psi)) + ex * (tube * math.sin(psi))

            for i in range(sides):
                p0, p1 = 2 * math.pi * i / sides, 2 * math.pi * (i + 1) / sides
                for j in range(seg):
                    s0, s1 = 2 * math.pi * j / seg, 2 * math.pi * (j + 1) / seg
                    co = np.array([pt(p0, s0), pt(p0, s1), pt(p1, s1), pt(p1, s0)])
                    n = []
                    for phi, psi in ((p0, s0), (p0, s1), (p1, s1), (p1, s0)):
                        rad = np.array([0.0, math.cos(phi), math.sin(phi)])
                        n.append(rad * math.cos(psi) + ex * math.sin(psi))
                    n = np.array(n)
                    lu = np.array([ring * p0 * p_cyl, ring * p0 * p_cyl, ring * p1 * p_cyl, ring * p1 * p_cyl])
                    lv = np.array([tube * s0 * p_cyl, tube * s1 * p_cyl, tube * s1 * p_cyl, tube * s0 * p_cyl])
                    push(co, n, mod(lu, tile), mod(lv, tile))


def build_faces(model, tex):
    faces = []
    for g in model['groups']:
        G = np.eye(4)
        if 'spin' in g:
            c = g['spin']['center']
            G = translate(c) @ rot_x(math.radians(g.get('_spin_deg', 0.0))) @ translate([-v for v in c])
        emit(g['parts'], G, model, faces)
    return faces


def ground_faces():
    """y=0 ???????12?12 ??+ ???????????????????"""
    n = 12
    a, b = 1.5, 1.5
    out = []
    for i in range(n):
        for j in range(n):
            x0 = -a + 2 * a * i / n
            x1 = -a + 2 * a * (i + 1) / n
            z0 = -b + 2 * b * j / n
            z1 = -b + 2 * b * (j + 1) / n
            co = np.array([(x0, 0, z0), (x1, 0, z0), (x1, 0, z1), (x0, 0, z1)], dtype=np.float64)
            base = 0.26 if (i + j) % 2 == 0 else 0.22
            cols = []
            for x, _y, z in co:
                d = math.exp(-(((x / 0.46) ** 2 + ((z + 0.08) / 0.62) ** 2) ** 1.6))
                k = base * (1.0 - 0.55 * d) * (1.0 - 0.25 * min(1.0, math.hypot(x, z) / 2.0))
                cols.append((k * 0.92, k * 0.97, k * 1.12))
            out.append((co, np.tile(np.array([0.0, 1.0, 0.0]), (4, 1)), np.zeros((4, 2)), False, False, np.array(cols, dtype=np.float32), None))
    return out


# ????? Steve ???????????????
# ????? 1.20.1 ??????? y = ?? y + WheelChairEntity.getPassengersRidingOffset()(0.23) + Player.getMyRidingOffset()(-0.35)?
# ???? 12px ??? ? 0.9375/16 = 0.704 ????????????????? y?0.586???
# ??? HumanoidModel.setupAnim ? riding ????? xRot -36??? xRot -81??yRot ?18??zRot ?4.5??
RIDER_RIDING_OFFSET = 0.23      # ? WheelChairEntity.SEAT_RIDING_OFFSET ????
RIDER_ORIGIN_Y = RIDER_RIDING_OFFSET - 0.35
_SKIN = (0.82, 0.64, 0.51)
_HAIR = (0.23, 0.16, 0.12)
_SHIRT = (0.24, 0.36, 0.52)
_PANTS = (0.20, 0.22, 0.28)
_SHOE = (0.10, 0.10, 0.12)


def rider_faces():
    """????????? = ???????1 ? = 16px???? ?0.9375?"""
    parts = [
        # pivot(px), rot(?), boxes: (x0,y0,z0,x1,y1,z1,color)
        ((0.0, 0.0, 0.0), (0.0, 0.0, 0.0), [
            (-4, -8, -4, 4, 0, 4, _SKIN),
            (-4.15, -8.25, -4.15, 4.15, -5.4, 4.15, _HAIR),
        ]),
        ((0.0, 0.0, 0.0), (0.0, 0.0, 0.0), [(-4, 0, -2, 4, 12, 2, _SHIRT)]),
        ((-5.0, 2.0, 0.0), (-36.0, 0.0, 0.0), [
            (-3, -2, -2, 1, 4, 2, _SHIRT), (-3, 4, -2, 1, 10, 2, _SKIN)]),
        ((5.0, 2.0, 0.0), (-36.0, 0.0, 0.0), [
            (-1, -2, -2, 3, 4, 2, _SHIRT), (-1, 4, -2, 3, 10, 2, _SKIN)]),
        ((-1.9, 12.0, 0.0), (-81.0, 18.0, 4.5), [
            (-2, 0, -2, 2, 10, 2, _PANTS), (-2, 10, -2, 2, 12, 2, _SHOE)]),
        ((1.9, 12.0, 0.0), (-81.0, -18.0, -4.5), [
            (-2, 0, -2, 2, 10, 2, _PANTS), (-2, 10, -2, 2, 12, 2, _SHOE)]),
    ]
    S = 0.9375
    root = np.array([[-S / 16, 0, 0, 0], [0, -S / 16, 0, S * 1.501 + RIDER_ORIGIN_Y], [0, 0, S / 16, 0], [0, 0, 0, 1]], dtype=np.float64)
    out = []
    for pivot, rot, boxes in parts:
        rx, ry, rz = [math.radians(v) for v in rot]
        M = root @ translate(pivot) @ rot_z(rz) @ rot_y(ry) @ rot_x(rx) @ translate([-c for c in pivot])
        R = M[:3, :3]
        # ???root ? y ????x ????????????????????????? ? ?? R?|R| ??????? N?L ? abs?
        for bx in boxes:
            # ???????? pivot ????? CubeListBuilder.addBox ?????????????
            x0, y0, z0, x1, y1, z1, col = bx
            x0, x1 = x0 + pivot[0], x1 + pivot[0]
            y0, y1 = y0 + pivot[1], y1 + pivot[1]
            z0, z1 = z0 + pivot[2], z1 + pivot[2]
            col = np.array(col, dtype=np.float32)
            quads = [
                ((x0, y0, z0), (x0, y0, z1), (x0, y1, z1), (x0, y1, z0), (-1, 0, 0)),
                ((x1, y0, z0), (x1, y0, z1), (x1, y1, z1), (x1, y1, z0), (1, 0, 0)),
                ((x0, y0, z0), (x1, y0, z0), (x1, y0, z1), (x0, y0, z1), (0, -1, 0)),
                ((x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1), (0, 1, 0)),
                ((x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0), (0, 0, -1)),
                ((x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1), (0, 0, 1)),
            ]
            for q0, q1, q2, q3, nrm in quads:
                co = np.array([q0, q1, q2, q3], dtype=np.float64)
                w = (co @ M[:3, :3].T) + M[:3, 3]
                nn = np.tile(np.array(nrm, dtype=np.float64) @ R.T, (4, 1))
                nn = nn / np.maximum(np.linalg.norm(nn, axis=1, keepdims=True), 1e-9)
                out.append((w, nn, np.zeros((4, 2)), False, False, np.tile(col, (4, 1)), None))
    return out


def render(model, atlas, accent, yaw, pitch, dist, target, size=460, fov=30.0, rider=False):
    W = H = size
    faces = build_faces(model, atlas)
    cam = np.array(target) + dist * np.array([math.sin(math.radians(yaw)) * math.cos(math.radians(pitch)),
                                               math.sin(math.radians(pitch)),
                                               -math.cos(math.radians(yaw)) * math.cos(math.radians(pitch))])
    fwd = np.array(target) - cam
    fwd /= np.linalg.norm(fwd)
    right = np.cross(fwd, np.array([0.0, 1.0, 0.0]))
    right /= np.linalg.norm(right)
    up = np.cross(right, fwd)
    f = (H / 2.0) / math.tan(math.radians(fov) / 2.0)

    img = np.zeros((H, W, 3), dtype=np.float32)
    # 背景：上浅下深的蓝灰渐变
    yy = np.linspace(0, 1, H, dtype=np.float32)[:, None]
    img[:] = (np.array([0.165, 0.185, 0.225], dtype=np.float32) * (1 - yy[..., None]) + np.array([0.105, 0.115, 0.145], dtype=np.float32) * yy[..., None])
    zbuf = np.full((H, W), 1e9, dtype=np.float32)
    # ???????? + ???????????????????????
    faces = ground_faces() + (rider_faces() if rider else []) + faces
    th, tw = atlas.shape[:2]
    acc = np.array(accent, dtype=np.float32) / 255.0
    L1 = np.array([-0.45, 0.80, -0.40]); L1 /= np.linalg.norm(L1)
    L2 = np.array([0.60, 0.35, 0.72]); L2 /= np.linalg.norm(L2)
    L3 = -fwd  # ??????????????????

    for w, n, uv, tint, emis, flat, fixed in faces:
        rel = w - cam
        xc = rel @ right
        yc = rel @ up
        zc = rel @ fwd
        if np.all(zc < 0.05):
            continue
        zc = np.maximum(zc, 0.05)
        sx = W / 2.0 + f * xc / zc
        sy = H / 2.0 - f * yc / zc
        nn = n / np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-9)
        if flat is not None:
            col = flat
        else:
            if emis:
                shade = np.ones(len(w), dtype=np.float32)
            else:
                d1 = np.abs(nn @ L1).astype(np.float32)
                d2 = np.abs(nn @ L2).astype(np.float32)
                d3 = np.abs(nn @ L3).astype(np.float32)
                shade = 0.40 + 0.50 * d1 + 0.20 * d2 + 0.14 * d3
            upx = np.clip((uv[:, 0] * tw).astype(np.int32), 0, tw - 1)
            vpx = np.clip((uv[:, 1] * th).astype(np.int32), 0, th - 1)
            col = atlas[vpx, upx].astype(np.float32) / 255.0
            mul = fixed if fixed is not None else (acc if tint else None)
            if mul is not None:
                col = col * mul
            if emis:
                col = np.clip(col * 1.25 + 0.06 * (fixed if fixed is not None else acc), 0, 1)
            col = col * shade[:, None]
        # 拆成两个三角形
        for (a, b, c) in ((0, 1, 2), (0, 2, 3)):
            x0, y0, x1, y1, x2, y2 = sx[a], sy[a], sx[b], sy[b], sx[c], sy[c]
            minx = max(int(math.floor(min(x0, x1, x2))), 0)
            maxx = min(int(math.ceil(max(x0, x1, x2))), W - 1)
            miny = max(int(math.floor(min(y0, y1, y2))), 0)
            maxy = min(int(math.ceil(max(y0, y1, y2))), H - 1)
            if minx > maxx or miny > maxy:
                continue
            area = (x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)
            if abs(area) < 1e-9:
                continue
            px = np.arange(minx, maxx + 1, dtype=np.float32)[None, :] + 0.5
            py = np.arange(miny, maxy + 1, dtype=np.float32)[:, None] + 0.5
            w0 = ((x1 - px) * (y2 - py) - (x2 - px) * (y1 - py)) / area
            w1 = ((x2 - px) * (y0 - py) - (x0 - px) * (y2 - py)) / area
            w2 = 1.0 - w0 - w1
            mask = (w0 >= -1e-4) & (w1 >= -1e-4) & (w2 >= -1e-4)
            if not mask.any():
                continue
            z = w0 * zc[a] + w1 * zc[b] + w2 * zc[c]
            sub_z = zbuf[miny:maxy + 1, minx:maxx + 1]
            mask &= z < sub_z
            if not mask.any():
                continue
            sub_z[mask] = z[mask]
            csub = img[miny:maxy + 1, minx:maxx + 1]
            cc = (w0[..., None] * col[a] + w1[..., None] * col[b] + w2[..., None] * col[c]).astype(np.float32)
            csub[mask] = cc[mask]
    out = np.clip(img, 0, 1) ** (1 / 1.05)
    return Image.fromarray((out * 255).astype(np.uint8), 'RGB')


def _font(size):
    for name in ('msyh.ttc', 'msyhbd.ttc', 'simhei.ttf', 'simsun.ttc'):
        path = os.path.join(os.environ.get('WINDIR', r'C:\Windows'), 'Fonts', name)
        if os.path.exists(path):
            try:
                return ImageFont.truetype(path, size)
            except Exception:
                pass
    return ImageFont.load_default()


def main():
    out_dir = sys.argv[1] if len(sys.argv) > 1 else os.path.normpath(os.path.join(HERE, '..', 'preview'))
    f_title = _font(20)
    f_small = _font(14)
    os.makedirs(out_dir, exist_ok=True)
    tile_w, tile_h, pad, head = 460, 460, 10, 34
    title = {'diamond': '???? ? ??', 'netherite': '?????? ? ??', 'dragon': '??? ? ??'}
    for rider, prefix in ((False, 'preview'), (True, 'preview_seated')):
        rows = []
        for tier in TIERS:
            model = json.load(open(os.path.join(MODEL_DIR, 'wheelchair_%s.json' % tier), encoding='utf-8'))
            atlas = np.array(Image.open(os.path.join(TEX_DIR, 'wheelchair_%s.png' % tier)).convert('RGB'))
            accent = ACCENTS[tier]
            views = []
            for name, yaw, pitch, dist, target in VIEWS[:3]:
                views.append((name, render(model, atlas, accent, yaw, pitch, dist, target, size=tile_w, rider=rider)))
            print('[ok] rendered', tier, '(???)' if rider else '')
            sheet = Image.new('RGB', (tile_w * len(views) + pad * (len(views) + 1), tile_h + head + pad), (18, 20, 25))
            dr = ImageDraw.Draw(sheet)
            dr.text((pad, 6), title[tier] + ('????????' if rider else ''), fill=(235, 235, 240), font=f_title)
            for i, (name, im) in enumerate(views):
                x = pad + i * (tile_w + pad)
                sheet.paste(im, (x, head))
                dr.text((x + 12, head + 6), name, fill=(235, 238, 245), font=f_small)
            path = os.path.join(out_dir, '%s_%s.png' % (prefix, tier))
            sheet.save(path)
            rows.append(sheet)
            print('   ->', path)
        ncol = 3
        cw, ch = tile_w, tile_h
        total = Image.new('RGB', (ncol * (cw + pad) + pad, len(rows) * (ch + head + pad) + pad), (18, 20, 25))
        for r, sheet in enumerate(rows):
            y = pad + r * (ch + head + pad)
            total.paste(sheet.crop((0, 0, ncol * (cw + pad) + pad, ch + head)), (0, y))
        overview = os.path.join(out_dir, '%s_all.png' % prefix)
        total.save(overview)
        print('   ->', overview)


if __name__ == '__main__':
    main()
