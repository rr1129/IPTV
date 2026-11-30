#!/usr/bin/env python3
"""生成 App 图标与 TV banner（纯本地 PIL，无外部依赖）。"""
import os
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res")

C1 = (59, 130, 246)    # #3B82F6
C2 = (34, 211, 166)    # #22D3A6
BG = (13, 17, 23)


def gradient(size):
    small = Image.new("RGB", (64, 64))
    px = small.load()
    for y in range(64):
        for x in range(64):
            t = (x + y) / 126.0
            px[x, y] = (
                int(C1[0] + (C2[0] - C1[0]) * t),
                int(C1[1] + (C2[1] - C1[1]) * t),
                int(C1[2] + (C2[2] - C1[2]) * t),
            )
    return small.resize((size, size), Image.BICUBIC)


def rounded_mask(size, radius):
    mask = Image.new("L", (size, size), 0)
    d = ImageDraw.Draw(mask)
    d.rounded_rectangle((0, 0, size - 1, size - 1), radius=radius, fill=255)
    return mask


def make_icon(size):
    base = gradient(size)
    mask = rounded_mask(size, int(size * 0.23))
    icon = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    icon.paste(base, (0, 0), mask)

    d = ImageDraw.Draw(icon)
    # 播放三角
    w = size
    tri = [(w * 0.40, w * 0.28), (w * 0.40, w * 0.72), (w * 0.75, w * 0.50)]
    d.polygon(tri, fill=(255, 255, 255, 255))
    return icon


def make_banner():
    w, h = 320, 180
    img = Image.new("RGB", (w, h), BG)
    d = ImageDraw.Draw(img)
    # 背景光晕
    for i in range(90, 0, -1):
        alpha = int(26 * (1 - i / 90.0))
        color = (59 + alpha, 130 + alpha // 3, 246 - alpha)
        d.ellipse((10 - i, h // 2 - i, 10 + i, h // 2 + i), fill=None, outline=None)

    # 圆形播放按钮
    cx, cy, r = 62, h // 2, 38
    d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=(59, 130, 246))
    d.ellipse((cx - r + 8, cy - r + 8, cx + r - 8, cy + r - 8), fill=(13, 17, 23))
    d.polygon([(cx - 8, cy - 15), (cx - 8, cy + 15), (cx + 16, cy)], fill=(255, 255, 255))

    font_big = ImageFont.truetype("/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc", 54)
    font_small = ImageFont.truetype("/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc", 15)
    d.text((120, 46), "IPTV", font=font_big, fill=(230, 237, 243))
    d.text((122, 116), "直播源自由切换 · 单机播放器", font=font_small, fill=(154, 167, 180))
    img.save(os.path.join(RES, "drawable-nodpi", "tv_banner.png"))


def main():
    for dpi, size in [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]:
        folder = os.path.join(RES, "mipmap-" + dpi)
        os.makedirs(folder, exist_ok=True)
        make_icon(size).save(os.path.join(folder, "ic_launcher.png"))
    os.makedirs(os.path.join(RES, "drawable-nodpi"), exist_ok=True)
    make_banner()
    print("assets ok")


if __name__ == "__main__":
    main()
