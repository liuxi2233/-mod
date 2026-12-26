# -*- coding: utf-8 -*-
r"""生成 wheelcha mod 的物品模型、中英文名称和配方（工作台 + 锻造台）。
输出到项目的 src/main/resources。
用法：在项目根目录运行 python tools/gen_assets.py
"""
import json
import os
import struct
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))
RES = os.path.normpath(os.path.join(HERE, '..', 'src', 'main', 'resources'))


def write(rel, text):
    path = os.path.join(RES, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        f.write(text)
    print('[ok]', rel)


def write_json(rel, data):
    write(rel, json.dumps(data, ensure_ascii=False, indent=2) + '\n')


def write_png(rel, rows):
    """rows: 16 行 × 16 列，每格 (r, g, b, a)"""
    raw = b''.join(b'\x00' + b''.join(struct.pack('BBBB', *px) for px in row) for row in rows)

    def chunk(tag, body):
        return struct.pack('>I', len(body)) + tag + body + struct.pack('>I', zlib.crc32(tag + body) & 0xffffffff)

    path = os.path.join(RES, rel)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    png = (b'\x89PNG\r\n\x1a\n'
           + chunk(b'IHDR', struct.pack('>IIBBBBB', 16, 16, 8, 6, 0, 0, 0))
           + chunk(b'IDAT', zlib.compress(raw, 9))
           + chunk(b'IEND', b''))
    with open(path, 'wb') as f:
        f.write(png)
    print('[ok]', rel)


N = 16
C = N // 2
EMPTY = (0, 0, 0, 0)


def disc(center, radius, color_fn, width_scale=1.0):
    """返回一张图：以 center 为圆心、半径 radius 的圆盘，颜色由 color_fn(离圆心距离, x, y) 决定"""
    img = [[EMPTY] * N for _ in range(N)]
    for y in range(N):
        for x in range(N):
            d = ((x - center[0]) * width_scale) ** 2 + (y - center[1]) ** 2
            d = d ** 0.5
            if d <= radius:
                img[y][x] = color_fn(d, x, y)
    return img


def dragon_wheel():
    gold = (205, 165, 55, 255)
    gold_dark = (128, 98, 28, 255)
    tire = (22, 22, 26, 255)
    purple = (112, 48, 160, 255)

    def color(d, x, y):
        if d >= 6.2:
            return gold
        if d >= 5.4:
            return gold_dark
        if d >= 4.4:
            return tire
        # 辐条：十字 + 斜向，用紫色（龙首）点缀
        dx, dy = x - C, y - C
        if abs(dx) <= 0 or abs(dy) <= 0 or abs(abs(dx) - abs(dy)) <= 0:
            return gold_dark
        if dx * dx + dy * dy <= 2.2:
            return purple
        return (40, 38, 46, 255)

    img = disc((C - .5, C - .5), 7.5, color)
    # 中心轮毂
    for y in range(N):
        for x in range(N):
            dx, dy = x - C + .5, y - C + .5
            if dx * dx + dy * dy <= 2.0:
                img[y][x] = purple
    return img


def dragon_core():
    egg = (14, 8, 22, 255)
    egg_mid = (52, 20, 84, 255)
    egg_hi = (128, 56, 170, 255)
    star = (240, 236, 190, 255)
    gold = (205, 165, 55, 255)

    def color(d, x, y):
        if d >= 5.4:
            return egg
        if d >= 3.4:
            return egg_mid
        return egg_hi

    img = disc((C - .5, C - .5), 6.5, color)
    # 龙蛋纹路：暗底 + 斜向亮纹
    for y in range(N):
        for x in range(N):
            dx, dy = x - C + .5, y - C + .5
            if dx * dx + dy * dy <= 6.5 ** 2:
                img[y][x] = egg_hi if (x + 2 * y) % 6 == 0 else egg
    # 中心的下界之星：细四芒星
    for y in range(N):
        for x in range(N):
            dx, dy = abs(x - C + .5), abs(y - C + .5)
            if (dx <= 0.6 and dy <= 3.6) or (dy <= 0.6 and dx <= 3.6):
                img[y][x] = star
    # 外圈金边
    for y in range(N):
        for x in range(N):
            dx, dy = x - C + .5, y - C + .5
            d = (dx * dx + dy * dy) ** 0.5
            if 6.0 <= d <= 6.5:
                img[y][x] = gold
    return img


def main():
    # 物品：三个阶段的轮椅，各用自己配色的贴图（由 gen_item_textures.py 生成）+ 龙轮椅锻造模板
    for item in ('wheelchair_diamond', 'wheelchair_netherite', 'wheelchair_dragon'):
        write_json('assets/wheelcha/models/item/%s.json' % item, {
            'parent': 'item/generated',
            'textures': {'layer0': 'wheelcha:item/%s' % item},
        })
    # 锻造模板沿用原版模板的做法：直接显示一个方块的外观（这里是龙蛋）
    write_json('assets/wheelcha/models/item/dragon_upgrade_template.json', {
        'parent': 'minecraft:block/dragon_egg',
    })

    # 名称一律用中文（默认语言也写中文），且每个都带「轮椅」二字，创造模式里搜「轮椅」能全部搜到
    names = {
        'item.wheelcha.wheelchair_diamond': '钻石轮椅',
        'item.wheelcha.wheelchair_netherite': '下界合金轮椅',
        'item.wheelcha.wheelchair_dragon': '龙轮椅',
        'item.wheelcha.dragon_upgrade_template': '龙轮椅锻造模板',
        'entity.wheelcha.wheelchair': '轮椅',
        'key.categories.wheelcha': '轮椅',
        'key.wheelcha.ride': '骑乘 / 下来',
    }
    write_json('assets/wheelcha/lang/en_us.json', names)
    write_json('assets/wheelcha/lang/zh_cn.json', names)

    ing = lambda i: {'item': 'minecraft:' + i}
    mod_ing = lambda i: {'item': 'wheelcha:' + i}

    def shaped(pattern, key, result, count):
        return {
            'type': 'minecraft:crafting_shaped',
            'pattern': pattern,
            'key': key,
            'result': {'item': result, 'count': count},
        }

    def smithing(template, base, addition, result):
        """锻造台升级：模板 + 原轮椅 + 追加材料 → 新轮椅"""
        return {
            'type': 'minecraft:smithing_transform',
            'template': template,
            'base': base,
            'addition': addition,
            'result': {'item': result},
        }

    # 1) 钻石轮椅：工作台合成。钻石块 ×4 + 钻石 ×4（共 40 颗钻石）+ 不死图腾 ×1
    #    不含鞘翅；不死图腾是钻石时期的标志性稀有物，放在正中当核心
    write_json('data/wheelcha/recipes/wheelchair_diamond.json', shaped(
        ['BDB', 'DTD', 'BDB'],
        {'B': ing('diamond_block'), 'D': ing('diamond'), 'T': ing('totem_of_undying')},
        'wheelcha:wheelchair_diamond', 1))
    # 2) 龙锻造模板：竖着一列 = 下界之星 / 龙首 / 鞘翅（三件毕业战利品，不含下界合金）
    write_json('data/wheelcha/recipes/dragon_upgrade_template.json', shaped(
        ['S', 'H', 'E'],
        {'S': ing('nether_star'), 'H': ing('dragon_head'), 'E': ing('elytra')},
        'wheelcha:dragon_upgrade_template', 1))
    # 3) 钻石 → 下界合金：原版下界合金升级模板 + 下界合金锭
    write_json('data/wheelcha/recipes/wheelchair_netherite.json', smithing(
        [ing('netherite_upgrade_smithing_template')],
        [mod_ing('wheelchair_diamond')],
        [ing('netherite_ingot')],
        'wheelcha:wheelchair_netherite'))
    # 4) 下界合金 → 龙：龙锻造模板 + 龙蛋
    write_json('data/wheelcha/recipes/wheelchair_dragon.json', smithing(
        [mod_ing('dragon_upgrade_template')],
        [mod_ing('wheelchair_netherite')],
        [ing('dragon_egg')],
        'wheelcha:wheelchair_dragon'))

    # Curios：把三把轮椅放进自带的「饰物」栏（charm）。Curios 按 curios:<栏位ID> 物品标签判断能不能放
    write_json('data/curios/tags/items/charm.json', {
        'replace': False,
        'values': ['wheelcha:wheelchair_diamond', 'wheelcha:wheelchair_netherite',
                   'wheelcha:wheelchair_dragon'],
    })
    # 这个版本的 Curios 默认不给玩家开任何栏位，必须声明「给玩家加上饰物栏」，否则背包里没有饰品按钮
    write_json('data/wheelcha/curios/entities/player.json', {
        'entities': ['minecraft:player'],
        'slots': ['charm'],
    })

    # 上一版遗留的部件（龙翼轮 / 龙芯）已作废，删掉
    for stale in ('assets/wheelcha/models/item/dragon_wheel.json',
                  'assets/wheelcha/models/item/dragon_core.json',
                  'assets/wheelcha/textures/item/dragon_wheel.png',
                  'assets/wheelcha/textures/item/dragon_core.png',
                  'assets/wheelcha/models/item/wheelchair.json',
                  'data/wheelcha/recipes/dragon_wheel.json',
                  'data/wheelcha/recipes/dragon_core.json',
                  'data/wheelcha/recipes/wheelchair.json'):
        path = os.path.join(RES, stale)
        if os.path.exists(path):
            os.remove(path)
            print('[del]', stale)


if __name__ == '__main__':
    main()
