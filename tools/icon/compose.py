"""Composes the mod icon from a 3D render of the ocarina (see README.md).

Usage: python3 compose.py <ocarina render.png> <clef sprite.png> <output.png>
"""
import math
import sys

from PIL import Image, ImageDraw, ImageFilter

WORK = 1024            # working size; the result is scaled down to OUT
OUT = 256
BG_LIGHT = (44, 78, 80)    # background colour where the light comes from
BG_DARK = (14, 26, 30)
LIGHT = (0.28, 0.22)       # light position, as a fraction of the icon size
NOTE = (150, 220, 210)     # colour of the notes, the outline and the border
NOTE_ALPHA = 80            # 0-255: opacity of the notes, the outline and the border
OUTLINE_PX = 4             # outline width at OUT size
BORDER_PX = 5              # border width at OUT size
CORNER = 0.14              # corner radius, as a fraction of the icon size
PATTERN_CELL = 170         # pattern cell size at WORK size
PATTERN_PX = 9             # size of a note pixel at WORK size
PATTERN_ANGLE = -18        # pattern rotation, in degrees

GLYPHS = {
    "quarter": ["....#", "....#", "....#", "....#", "....#", ".####", "#####", "#####", ".###."],
    "eighth": ["....#..", "....##.", "....#.#", "....#.#", "....#..", ".####..", "#####..", "#####..", ".###..."],
    "beamed": ["....#######", "....#######", "....#.....#", "....#.....#", "....#.....#", ".####..####",
               "#####.#####", "#####.#####", ".###...###."],
}


def glyph(name, px, clef):
    if name == "clef":
        return clef.resize((clef.width * px // 3, clef.height * px // 3), Image.NEAREST)
    rows = GLYPHS[name]
    mask = Image.new("L", (len(rows[0]) * px, len(rows) * px), 0)
    draw = ImageDraw.Draw(mask)
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c == "#":
                draw.rectangle((x * px, y * px, x * px + px - 1, y * px + px - 1), fill=255)
    return mask


def pattern(clef):
    """The notes repeated over the icon: rows offset by half a cell, then rotated."""
    size = 2 * WORK
    layer = Image.new("L", (size, size), 0)
    order = ["quarter", "eighth", "beamed", "clef"]
    cell = PATTERN_CELL
    for j in range(-1, size // cell + 2):
        for i in range(-1, size // cell + 2):
            g = glyph(order[(i + 2 * j) % 4], PATTERN_PX, clef)
            x = i * cell + (cell // 2 if j % 2 else 0) + (cell - g.width) // 2
            y = j * cell + (cell - g.height) // 2
            layer.paste(g, (x, y), g)
    layer = layer.rotate(PATTERN_ANGLE, resample=Image.BICUBIC)
    return layer.crop((WORK // 2, WORK // 2, WORK // 2 + WORK, WORK // 2 + WORK))


def background():
    bg = Image.new("RGBA", (WORK, WORK))
    px = bg.load()
    lx, ly = LIGHT[0] * WORK, LIGHT[1] * WORK
    for y in range(WORK):
        for x in range(WORK):
            t = min(1, math.hypot(x - lx, y - ly) / (1.05 * WORK))
            t = t * t * (3 - 2 * t)
            px[x, y] = tuple(round(BG_LIGHT[i] + (BG_DARK[i] - BG_LIGHT[i]) * t) for i in range(3)) + (255,)
    return bg


def coloured(mask):
    layer = Image.new("RGBA", (WORK, WORK), NOTE + (255,))
    layer.putalpha(mask)
    return layer


def main(render_path, clef_path, out_path):
    render = Image.open(render_path).convert("RGBA")
    clef = Image.open(clef_path).convert("RGBA").getchannel("A")
    out = background()
    out.alpha_composite(coloured(pattern(clef).point(lambda v: v * NOTE_ALPHA // 255)))

    # The ocarina takes about 70% of the icon, a little above the middle to leave room for the shadow.
    x0, y0, x1, y1 = render.getbbox()
    w, h = x1 - x0, y1 - y0
    scale = 0.70 * WORK / max(w, h * 1.2)
    obj = render.crop((x0, y0, x1, y1)).resize((round(w * scale), round(h * scale)), Image.LANCZOS)
    ow, oh = obj.size
    ox, oy = (WORK - ow) // 2, int(WORK * 0.12)

    # Soft shadow below, moved away from the light.
    cx = WORK // 2 + int(0.04 * WORK)
    sy = oy + oh + int(ow * 0.09)
    sw, sh = int(ow * 0.8), int(ow * 0.14)
    shadow = Image.new("L", (WORK, WORK), 0)
    ImageDraw.Draw(shadow).ellipse((cx - sw // 2, sy - sh // 2, cx + sw // 2, sy + sh // 2), fill=150)
    shadow = shadow.filter(ImageFilter.GaussianBlur(ow * 0.035))
    black = Image.new("RGBA", (WORK, WORK), (0, 0, 0, 255))
    black.putalpha(shadow)
    out.alpha_composite(black)

    ocarina = Image.new("RGBA", (WORK, WORK), (0, 0, 0, 0))
    ocarina.alpha_composite(obj, (ox, oy))
    outline = ocarina.getchannel("A").point(lambda v: 255 if v > 40 else 0)
    for _ in range(OUTLINE_PX * WORK // OUT):
        outline = outline.filter(ImageFilter.MaxFilter(3))
    outline = outline.filter(ImageFilter.GaussianBlur(2)).point(lambda v: NOTE_ALPHA if v > 127 else 0)
    out.alpha_composite(coloured(outline))
    out.alpha_composite(ocarina)

    # Border and rounded corners, drawn at 4x for smooth edges.
    big = WORK * 4
    radius = big * CORNER
    bw = BORDER_PX * big // OUT
    border = Image.new("L", (big, big), 0)
    draw = ImageDraw.Draw(border)
    draw.rounded_rectangle((0, 0, big - 1, big - 1), radius=radius, fill=NOTE_ALPHA)
    draw.rounded_rectangle((bw, bw, big - 1 - bw, big - 1 - bw), radius=radius - bw, fill=0)
    out.alpha_composite(coloured(border.resize((WORK, WORK), Image.LANCZOS)))
    corners = Image.new("L", (big, big), 0)
    ImageDraw.Draw(corners).rounded_rectangle((0, 0, big - 1, big - 1), radius=radius, fill=255)
    out.putalpha(corners.resize((WORK, WORK), Image.LANCZOS))

    out.resize((OUT, OUT), Image.LANCZOS).save(out_path)


if __name__ == "__main__":
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    main(*sys.argv[1:])
