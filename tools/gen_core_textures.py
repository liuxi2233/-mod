# -*- coding: utf-8 -*-
"""生成三颗「核」材料的 16x16 物品贴图（程序像素画）。
输出到 src/main/resources/assets/wheelcha/textures/item/：
  dragon_marrow.png   龙髓晶（虚空紫晶体）
  soulforge_core.png  铸魂金核（黑金+熔岩）
  totem_essence.png   凝魂图腾（青灰灵体+金图腾芯）
用法：python gen_core_textures.py
"""
import os
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.normpath(os.path.join(HERE, '..', 'src', 'main', 'resources',
                                  'assets', 'wheelcha', 'textures', 'item'))
os.makedirs(OUT, exist_ok=True)
S = 16  # 16x16


def new_img():
    return Image.new('RGBA', (S, S), (0, 0, 0, 0))


def dragon_marrow():
    """龙髓晶：一颗发光的虚空紫晶体，菱形宝石造型，中心亮、边缘深，顶部高光。"""
    img = new_img()
    d = ImageDraw.Draw(img)
    deep = (74, 32, 140, 255)      # 深紫
    mid = (128, 66, 200, 255)     # 中紫
    bright = (178, 110, 240, 255) # 亮紫（龙轮椅点缀色呼应）
    hot = (230, 190, 255, 255)    # 高光
    # 菱形宝石轮廓（逐行画，中间宽两头尖）
    #   y: 2..13，中心 x=7.5
    rows = {
        2: (7, 8), 3: (6, 9), 4: (5, 10), 5: (4, 11), 6: (3, 12),
        7: (3, 12), 8: (3, 12), 9: (4, 11), 10: (5, 10), 11: (6, 9), 12: (7, 8),
    }
    for y, (x0, x1) in rows.items():
        for x in range(x0, x1 + 1):
            # 中心亮、边缘深
            dist = abs(x - 7.5)
            if y <= 4 or y >= 11:
                c = deep
            elif dist <= 1.2:
                c = bright
            elif dist <= 3:
                c = mid
            else:
                c = deep
            img.putpixel((x, y), c)
    # 顶部高光（晶面反光）
    for (x, y) in [(6, 3), (7, 3), (6, 4), (7, 4), (8, 4), (5, 5), (6, 5)]:
        img.putpixel((x, y), hot)
    # 中心「髓」亮点
    img.putpixel((7, 7), hot)
    img.putpixel((8, 7), bright)
    img.putpixel((7, 8), bright)
    # 底部一点暗紫投影感
    img.putpixel((7, 12), deep)
    img.putpixel((8, 12), deep)
    return img


def soulforge_core():
    """铸魂金核：一块黑金锭，表面熔岩裂纹发橙光，边缘金边。"""
    img = new_img()
    d = ImageDraw.Draw(img)
    dark = (42, 40, 48, 255)      # 黑金
    darker = (28, 26, 32, 255)
    gold = (204, 164, 54, 255)   # 金边（下界合金点缀色呼应）
    lava = (255, 122, 26, 255)   # 熔岩橙
    lava_hot = (255, 200, 90, 255)
    # 主体：一个圆角锭块（4..13 x 5..12）
    for y in range(5, 13):
        for x in range(4, 14):
            # 圆角：四角切掉
            if (x in (4, 13)) and (y in (5, 12)):
                continue
            img.putpixel((x, y), dark)
    # 顶面高光一条（金属反光）
    for x in range(5, 13):
        img.putpixel((x, 5), (66, 62, 74, 255))
    # 金边：上下边缘
    for x in range(5, 13):
        img.putpixel((x, 6), gold)
        img.putpixel((x, 11), darker)
    # 熔岩裂纹（不规则的橙色线）
    cracks = [(6, 7), (7, 8), (8, 7), (9, 8), (10, 7), (6, 9), (8, 9), (9, 10), (11, 9)]
    for (x, y) in cracks:
        img.putpixel((x, y), lava)
    # 裂纹中心更亮
    for (x, y) in [(7, 8), (9, 8), (8, 9)]:
        img.putpixel((x, y), lava_hot)
    # 一点金溅射
    img.putpixel((12, 8), gold)
    img.putpixel((5, 10), gold)
    return img


def totem_essence():
    """凝魂图腾：半透明青灰灵体，中间一颗旋转的金色图腾芯，outline 深色。"""
    img = new_img()
    d = ImageDraw.Draw(img)
    spirit = (143, 217, 217, 200)   # 青灰灵体（半透明感用较亮色模拟）
    spirit_dk = (96, 158, 160, 255)
    gold = (217, 164, 54, 255)     # 图腾金
    gold_lt = (245, 214, 120, 255)
    dark = (40, 60, 62, 255)
    # 灵体轮廓：一个上窄下宽的飘浮体（像图腾柱的幽灵版）
    #   头部 3..7 行窄，身体往下展开
    body = {
        2: (6, 9), 3: (5, 10), 4: (5, 10), 5: (4, 11), 6: (4, 11),
        7: (5, 10), 8: (5, 10), 9: (5, 10), 10: (4, 11), 11: (4, 11),
        12: (5, 10), 13: (6, 9),
    }
    for y, (x0, x1) in body.items():
        for x in range(x0, x1 + 1):
            img.putpixel((x, y), spirit if (x + y) % 2 == 0 else spirit_dk)
    # 描边感：左右边缘压深
    for y, (x0, x1) in body.items():
        img.putpixel((x0, y), dark)
        img.putpixel((x1, y), dark)
    # 中心金色图腾芯（竖一条 + 中间菱形眼）
    for y in range(4, 12):
        img.putpixel((7, y), gold)
        img.putpixel((8, y), gold)
    # 图腾「脸」：两颗眼 + 一张嘴
    img.putpixel((6, 6), gold_lt)
    img.putpixel((9, 6), gold_lt)
    img.putpixel((7, 9), dark)
    img.putpixel((8, 9), dark)
    # 顶部一点灵体高光
    img.putpixel((7, 2), (200, 240, 240, 255))
    img.putpixel((8, 3), (200, 240, 240, 255))
    return img


if __name__ == '__main__':
    for name, fn in [('dragon_marrow', dragon_marrow),
                     ('soulforge_core', soulforge_core),
                     ('totem_essence', totem_essence)]:
        img = fn()
        path = os.path.join(OUT, name + '.png')
        img.save(path)
        print('wrote', path, img.size)