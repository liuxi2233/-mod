#!/usr/bin/env python3
"""生成三个祭坛方块的 16×16 贴图（128×128 图集的一部分，但祭坛用独立 16×16）。"""
from PIL import Image, ImageDraw
import os

OUT_DIR = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "wheelcha", "textures", "block")
os.makedirs(OUT_DIR, exist_ok=True)

def draw_dragonkin_altar(img, draw):
    """坠月龙嗣祭坛：深紫末地石 + 紫色符文"""
    # 底色：深紫灰（末地石风格）
    for y in range(16):
        for x in range(16):
            # 噪点纹理
            noise = ((x * 7 + y * 13) % 5) - 2
            r = 60 + noise * 3
            g = 40 + noise * 2
            b = 80 + noise * 4
            draw.point((x, y), fill=(max(0, min(255, r)), max(0, min(255, g)), max(0, min(255, b))))
    # 紫色符文（十字 + 四角点缀）
    rune_color = (158, 77, 217)  # 0x9E4DD9 紫
    # 中心十字
    for i in range(5, 11):
        draw.point((8, i), fill=rune_color)
        draw.point((i, 8), fill=rune_color)
    # 四角小点
    for cx, cy in [(3, 3), (12, 3), (3, 12), (12, 12)]:
        draw.point((cx, cy), fill=rune_color)
        draw.point((cx + 1, cy), fill=rune_color)
        draw.point((cx, cy + 1), fill=rune_color)

def draw_soulforge_altar(img, draw):
    """铸魂铁匠祭坛：黑金石 + 熔岩橙裂纹 + 锻造台纹理"""
    # 底色：黑金（深棕黑）
    for y in range(16):
        for x in range(16):
            noise = ((x * 11 + y * 17) % 6) - 3
            r = 40 + noise * 2
            g = 30 + noise * 2
            b = 25 + noise
            draw.point((x, y), fill=(max(0, min(255, r)), max(0, min(255, g)), max(0, min(255, b))))
    # 熔岩橙裂纹（不规则线条）
    lava_color = (255, 122, 26)  # 0xFF7A1A 熔岩橙
    # 横向裂纹
    for x in range(2, 14):
        if x % 3 != 0:
            y = 4 + (x % 2)
            draw.point((x, y), fill=lava_color)
            draw.point((x, y + 1), fill=(200, 80, 20))  # 暗橙
    # 纵向裂纹
    for y in range(6, 12):
        if y % 4 != 0:
            x = 7 + (y % 2)
            draw.point((x, y), fill=lava_color)
    # 锻造台纹理（中心小方块阵列）
    for bx in range(6, 10):
        for by in range(6, 10):
            if (bx + by) % 2 == 0:
                draw.point((bx, by), fill=(80, 60, 50))

def draw_totem_altar(img, draw):
    """图腾怨灵祭坛：青灰木纹 + 金色符石"""
    # 底色：青灰木（橡木板风格）
    for y in range(16):
        for x in range(16):
            # 木纹竖条
            wood = ((x * 3) % 4) - 2
            r = 120 + wood * 5
            g = 100 + wood * 4
            b = 80 + wood * 3
            draw.point((x, y), fill=(max(0, min(255, r)), max(0, min(255, g)), max(0, min(255, b))))
    # 金色符文（图腾风格：竖条 + 横档）
    gold_color = (255, 215, 0)  # 金色
    # 中心竖条
    for y in range(3, 13):
        draw.point((8, y), fill=gold_color)
    # 横档（图腾柱风格）
    for y in [4, 7, 10]:
        for x in range(5, 11):
            draw.point((x, y), fill=gold_color)
    # 顶部小三角
    draw.point((7, 2), fill=gold_color)
    draw.point((9, 2), fill=gold_color)
    draw.point((8, 1), fill=gold_color)

# 生成三张贴图
for name, drawer in [
    ("dragonkin_altar", draw_dragonkin_altar),
    ("soulforge_altar", draw_soulforge_altar),
    ("totem_altar", draw_totem_altar),
]:
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 255))
    draw = ImageDraw.Draw(img)
    drawer(img, draw)
    out_path = os.path.join(OUT_DIR, f"{name}.png")
    img.save(out_path)
    print(f"生成 {out_path}")

print("完成！三张祭坛贴图已生成。")