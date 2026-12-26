# -*- coding: utf-8 -*-
r"""从轮椅物品贴图生成三个阶段的版本：把金色的像素换成各阶段的点缀色。
钻石 = 冰蓝，下界合金 = 原色（金），龙 = 紫。
用法：在项目根目录运行 python tools/gen_item_textures.py
"""
import os
import struct
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))
TEX_DIR = os.path.normpath(os.path.join(HERE, '..', 'src', 'main', 'resources',
                                     'assets', 'wheelcha', 'textures', 'item'))
SOURCE = 'wheelchair.png'
VARIANTS = {
    'wheelchair_diamond.png': (120, 215, 240),
    'wheelchair_netherite.png': None,  # 原色
    'wheelchair_dragon.png': (172, 104, 236),
}


def read_png(path):
    data = open(path, 'rb').read()
    pos = 8
    idat = b''
    width = height = 0
    while pos < len(data):
        length = struct.unpack('>I', data[pos:pos + 4])[0]
        tag = data[pos + 4:pos + 8]
        body = data[pos + 8:pos + 8 + length]
        if tag == b'IHDR':
            width, height, depth, ctype, _, _, interlace = struct.unpack('>IIBBBBB', body)
            assert depth == 8 and ctype == 6 and interlace == 0, '只支持 8 位 RGBA 非隔行 PNG'
        elif tag == b'IDAT':
            idat += body
        pos += 12 + length
    raw = zlib.decompress(idat)
    stride = width * 4
    rows = []
    prev = [0] * stride
    p = 0
    for _ in range(height):
        filt = raw[p]
        line = list(raw[p + 1:p + 1 + stride])
        p += 1 + stride
        for i in range(stride):
            a = line[i - 4] if i >= 4 else 0
            b = prev[i]
            c = prev[i - 4] if i >= 4 else 0
            if filt == 1:
                line[i] = (line[i] + a) & 255
            elif filt == 2:
                line[i] = (line[i] + b) & 255
            elif filt == 3:
                line[i] = (line[i] + (a + b) // 2) & 255
            elif filt == 4:
                pa, pb, pc = abs(b - c), abs(a - c), abs(a + b - 2 * c)
                pr = a if pa <= pb and pa <= pc else (b if pb <= pc else c)
                line[i] = (line[i] + pr) & 255
        rows.append(line)
        prev = line
    return width, height, rows


def write_png(path, width, height, rows):
    raw = b''.join(b'\x00' + bytes(row) for row in rows)

    def chunk(tag, body):
        return struct.pack('>I', len(body)) + tag + body + struct.pack('>I', zlib.crc32(tag + body) & 0xffffffff)

    png = (b'\x89PNG\r\n\x1a\n'
           + chunk(b'IHDR', struct.pack('>IIBBBBB', width, height, 8, 6, 0, 0, 0))
           + chunk(b'IDAT', zlib.compress(raw, 9))
           + chunk(b'IEND', b''))
    open(path, 'wb').write(png)


def is_gold(r, g, b):
    """金色/黄色像素：红绿高、蓝明显偏低。纯白/纯灰不算。"""
    if max(r, g, b) < 90:
        return False
    return b < min(r, g) - 40


def main():
    width, height, rows = read_png(os.path.join(TEX_DIR, SOURCE))
    for name, color in VARIANTS.items():
        out = [list(row) for row in rows]
        changed = 0
        for row in out:
            for x in range(width):
                i = x * 4
                r, g, b, a = row[i:i + 4]
                if a and color and is_gold(r, g, b):
                    # 保留原来的明暗：用像素亮度在点缀色上做缩放
                    lum = (r + g + b) / (3 * 255.0)
                    row[i] = min(255, int(color[0] * (0.55 + 0.45 * lum)))
                    row[i + 1] = min(255, int(color[1] * (0.55 + 0.45 * lum)))
                    row[i + 2] = min(255, int(color[2] * (0.55 + 0.45 * lum)))
                    changed += 1
        write_png(os.path.join(TEX_DIR, name), width, height, out)
        print('[ok] %s（改色像素 %d 个）' % (name, changed))


if __name__ == '__main__':
    main()
