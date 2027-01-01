# -*- coding: utf-8 -*-
"""离线渲染三个 BOSS 模型（复用 preview_entity_models 的软光栅），验证模型不是空的/乱的，并出预览图。
用法：python tools/preview_boss_models.py [输出目录]
"""
import os
import sys
import json

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import preview_entity_models as P  # 复用 render / VIEWS / 目录 / 字体

MODEL_DIR = P.MODEL_DIR
TEX_DIR = P.TEX_DIR
HERE = P.HERE

# 模型名 → (点缀色 RGB, 中文名)。点缀色与各自渲染器 ACCENT_COLOR 一致。
BOSSES = {
    'void_dragonkin':     ((0x9E, 0x4D, 0xD9), '坠月龙嗣'),
    'soulforge_overseer': ((0xFF, 0x7A, 0x1A), '铸魂铁匠'),
    'totem_wraith':       ((0x8F, 0xD9, 0xD9), '图腾怨灵'),
}


NULL_MODEL = {'groups': [], 'tile': 32, 'texture_size': 128, 'px_per_block': 16}


def _model_bounds(model):
    """从模型 JSON 估算包围盒（忽略旋转的轻微外扩，够用）。返回 (min[3], max[3])。"""
    import math
    mn = [1e9, 1e9, 1e9]
    mx = [-1e9, -1e9, -1e9]
    def acc(x, y, z):
        mn[0] = min(mn[0], x); mn[1] = min(mn[1], y); mn[2] = min(mn[2], z)
        mx[0] = max(mx[0], x); mx[1] = max(mx[1], y); mx[2] = max(mx[2], z)
    for g in model.get('groups', []):
        for p in g.get('parts', []):
            t = p.get('type')
            if t == 'box':
                a, b = p['from'], p['to']
                acc(a[0], a[1], a[2]); acc(b[0], b[1], b[2])
            elif t == 'cyl':
                c, r, hw = p['c'], p['r'], p['hw']
                ax = p.get('axis', 'y')
                for s in (-1, 1):
                    if ax == 'x':
                        acc(c[0] + s * hw, c[1] - r, c[2] - r); acc(c[0] + s * hw, c[1] + r, c[2] + r)
                    elif ax == 'y':
                        acc(c[0] - r, c[1] + s * hw, c[2] - r); acc(c[0] + r, c[1] + s * hw, c[2] + r)
                    else:
                        acc(c[0] - r, c[1] - r, c[2] + s * hw); acc(c[0] + r, c[1] + r, c[2] + s * hw)
            elif t == 'torus':
                c, ring, tube = p['c'], p['ring'], p['tube']
                R = ring + tube
                acc(c[0] - tube, c[1] - R, c[2] - R); acc(c[0] + tube, c[1] + R, c[2] + R)
    if mn[0] > mx[0]:
        return (0, 0, 0), (0, 1, 0)
    return mn, mx


def _fit_views(model):
    """按模型包围盒算相机：目标=包围盒中心，距离=让包围球完整入画（留 1.35 倍边距）。"""
    import math
    (mn, mx) = _model_bounds(model)
    center = [(mn[i] + mx[i]) / 2.0 for i in range(3)]
    radius = math.sqrt(sum(((mx[i] - mn[i]) / 2.0) ** 2 for i in range(3)))
    radius = max(radius, 0.5)
    dist = radius / math.tan(math.radians(30.0) / 2.0) * 1.35
    return [
        ('前 3/4', -32.0, 14.0, dist, tuple(center)),
        ('侧面',   -90.0,  6.0, dist, tuple(center)),
        ('后 3/4', 148.0, 18.0, dist, tuple(center)),
    ]


def _model_pixels(actual_im, null_im):
    """空模型对照法：render 背景是渐变+地面，拿同参数的空模型当基准做差，差集=模型像素。
    返回 (模型像素数, 包围盒, 是否贴边被裁切)。"""
    a = np.array(actual_im)
    n = np.array(null_im)
    mask = np.any(a != n, axis=-1)
    cnt = int(mask.sum())
    if cnt == 0:
        return 0, None, False
    H, W = mask.shape
    ys, xs = np.where(mask)
    x0, x1, y0, y1 = int(xs.min()), int(xs.max()), int(ys.min()), int(ys.max())
    # 贴到画面边缘说明模型太大被裁切
    clipped = (x0 <= 1 or y0 <= 1 or x1 >= W - 2 or y1 >= H - 2)
    return cnt, (x0, y0, x1, y1), clipped


def main():
    out_dir = sys.argv[1] if len(sys.argv) > 1 else os.path.normpath(os.path.join(HERE, '..', 'preview'))
    os.makedirs(out_dir, exist_ok=True)
    f_title = P._font(20)
    f_small = P._font(14)
    tile_w, tile_h, pad, head = 460, 460, 10, 34
    rows = []
    all_ok = True
    for name, (accent, label) in BOSSES.items():
        model = json.load(open(os.path.join(MODEL_DIR, name + '.json'), encoding='utf-8'))
        atlas = np.array(Image.open(os.path.join(TEX_DIR, name + '.png')).convert('RGB'))
        n_parts = sum(len(g.get('parts', [])) for g in model.get('groups', []))
        views = []
        line = []
        for vname, yaw, pitch, dist, target in _fit_views(model):
            im = P.render(model, atlas, accent, yaw, pitch, dist, target, size=tile_w, rider=False)
            null_im = P.render(NULL_MODEL, atlas, accent, yaw, pitch, dist, target, size=tile_w, rider=False)
            cnt, bbox, clipped = _model_pixels(im, null_im)
            views.append((vname, im))
            flag = ''
            if cnt < 800:
                flag = '(空!)'; all_ok = False
            elif clipped:
                flag = '(贴边/可能裁切)'
            line.append('%s:%dpx%s' % (vname, cnt, flag))
        print('[%s] %s %s  图元=%d  %s' % ('ok' if all_ok else '??', name, label, n_parts, '  '.join(line)))
        sheet = Image.new('RGB', (tile_w * len(views) + pad * (len(views) + 1), tile_h + head + pad), (18, 20, 25))
        dr = ImageDraw.Draw(sheet)
        dr.text((pad, 6), '%s (%s)' % (label, name), fill=(235, 235, 240), font=f_title)
        for i, (vname, im) in enumerate(views):
            x = pad + i * (tile_w + pad)
            sheet.paste(im, (x, head))
            dr.text((x + 12, head + 6), vname, fill=(235, 238, 245), font=f_small)
        path = os.path.join(out_dir, 'preview_boss_%s.png' % name)
        sheet.save(path)
        rows.append(sheet)
        print('   ->', path)
    # 总览
    ncol = 3
    cw, ch = tile_w, tile_h
    total = Image.new('RGB', (ncol * (cw + pad) + pad, len(rows) * (ch + head + pad) + pad), (18, 20, 25))
    for r, sheet in enumerate(rows):
        y = pad + r * (ch + head + pad)
        total.paste(sheet.crop((0, 0, ncol * (cw + pad) + pad, ch + head)), (0, y))
    overview = os.path.join(out_dir, 'preview_boss_all.png')
    total.save(overview)
    print('   ->', overview)
    print('RESULT:', 'ALL_OK' if all_ok else 'SOME_PROBLEM')


if __name__ == '__main__':
    main()