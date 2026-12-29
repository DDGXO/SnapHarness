#!/usr/bin/env python3
"""Generate final SnapHarness logo assets from expanded outline geometry."""
import math
from pathlib import Path

from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.ttLib import TTFont
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
OUT = Path(__file__).resolve().parent
ANDROID_RES = ROOT / "android/app/src/main/res"
INK = "#0B3B39"       # deep teal
ACCENT = "#E4572E"    # burnt orange tap point
CREAM = "#F4EFE6"
BLACK = "#111111"
WHITE = "#FFFFFF"
FONT_PATH = "/usr/share/fonts/truetype/noto/NotoSans-Bold.ttf"


def pt(cx, cy, r, deg):
    a = math.radians(deg)
    return cx + r * math.cos(a), cy + r * math.sin(a)


def f(v):
    return f"{v:.2f}".rstrip("0").rstrip(".")


def frame_path():
    polys = [
        [(28, 28), (88, 28), (88, 47), (47, 47), (47, 88), (28, 88)],
        [(168, 28), (228, 28), (228, 88), (209, 88), (209, 47), (168, 47)],
        [(28, 168), (47, 168), (47, 209), (88, 209), (88, 228), (28, 228)],
        [(209, 168), (228, 168), (228, 228), (168, 228), (168, 209), (209, 209)],
    ]
    return " ".join(
        "M" + "L".join(f"{x} {y}" for x, y in poly) + "Z" for poly in polys
    )


def outer_at_path():
    cx = cy = 126
    ro, ri = 62, 45
    start, end = 64, 26  # opening at lower right, where the stem exits
    ox1, oy1 = pt(cx, cy, ro, start)
    ox2, oy2 = pt(cx, cy, ro, end)
    ix2, iy2 = pt(cx, cy, ri, end)
    ix1, iy1 = pt(cx, cy, ri, start)
    return (
        f"M{f(ox1)} {f(oy1)}A{ro} {ro} 0 1 1 {f(ox2)} {f(oy2)}"
        f"L{f(ix2)} {f(iy2)}A{ri} {ri} 0 1 0 {f(ix1)} {f(iy1)}Z"
    )


def circle_path(cx, cy, r):
    return (
        f"M{cx-r} {cy}A{r} {r} 0 1 0 {cx+r} {cy}"
        f"A{r} {r} 0 1 0 {cx-r} {cy}Z"
    )


def inner_at_path():
    # Ring of the inner "a" plus its vertical stem and short exit tail.
    ring = circle_path(116, 128, 31) + circle_path(116, 128, 16)
    stem = (
        "M139 104Q139 96 147 96Q155 96 155 104V145Q155 161 171 161"
        "H180V177H165Q139 177 139 150Z"
    )
    return ring + stem


def tap_path():
    return circle_path(190, 190, 14)


def mark_paths(main, accent):
    return [
        (frame_path(), main),
        (outer_at_path(), main),
        (inner_at_path(), main),
        (tap_path(), accent),
    ]


def svg_doc(width, height, body, title):
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {width} {height}" '
        f'role="img" aria-label="{title}">\n<title>{title}</title>\n{body}\n</svg>\n'
    )


def mark_svg(main, accent, title, background=None):
    parts = []
    if background:
        parts.append(f'<rect width="256" height="256" fill="{background}"/>')
    for d, fill in mark_paths(main, accent):
        parts.append(f'<path fill="{fill}" fill-rule="evenodd" d="{d}"/>')
    return svg_doc(256, 256, "\n".join(parts), title)


def wordmark_path(text, x, baseline, size):
    font = TTFont(FONT_PATH)
    glyphs = font.getGlyphSet()
    cmap = font.getBestCmap()
    scale = size / font["head"].unitsPerEm
    cursor = x
    chunks = []
    for ch in text:
        name = cmap[ord(ch)]
        pen = SVGPathPen(glyphs)
        glyphs[name].draw(pen)
        d = pen.getCommands()
        if d:
            chunks.append(
                f'<path transform="translate({f(cursor)} {f(baseline)}) '
                f'scale({f(scale)} {f(-scale)})" d="{d}"/>'
            )
        cursor += glyphs[name].width * scale
    return "".join(chunks), cursor - x


def lockup_svg(main, accent, title):
    # Mark occupies 0..256; wordmark is converted to outlines (no live text).
    text, width = wordmark_path("SnapHarness", 292, 158, 92)
    total = int(math.ceil(292 + width + 8))
    parts = [f'<path fill="{fill}" fill-rule="evenodd" d="{d}"/>'
             for d, fill in mark_paths(main, accent)]
    parts.append(f'<g fill="{main}">{text}</g>')
    return svg_doc(total, 256, "\n".join(parts), title)


def draw_mark(size, main, accent, background=None):
    ss = 4
    img = Image.new("RGBA", (size * ss, size * ss),
                    background if background else (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    s = size * ss / 256

    def P(x, y):
        return x * s, y * s

    frame = [
        [(28, 28), (88, 28), (88, 47), (47, 47), (47, 88), (28, 88)],
        [(168, 28), (228, 28), (228, 88), (209, 88), (209, 47), (168, 47)],
        [(28, 168), (47, 168), (47, 209), (88, 209), (88, 228), (28, 228)],
        [(209, 168), (228, 168), (228, 228), (168, 228), (168, 209), (209, 209)],
    ]
    for poly in frame:
        d.polygon([P(x, y) for x, y in poly], fill=main)

    # Outer @ ring with lower-right opening: draw ring, then clear the gap wedge.
    ring = Image.new("RGBA", img.size, (0, 0, 0, 0))
    rd = ImageDraw.Draw(ring)
    rd.ellipse([P(64, 64), P(188, 188)], fill=main)
    rd.ellipse([P(81, 81), P(171, 171)], fill=(0, 0, 0, 0))
    # Punch inner hole properly with a mask composite.
    mask = Image.new("L", img.size, 0)
    md = ImageDraw.Draw(mask)
    md.ellipse([P(64, 64), P(188, 188)], fill=255)
    md.ellipse([P(81, 81), P(171, 171)], fill=0)
    gap = [P(126, 126)] + [P(*pt(126, 126, 72, a)) for a in range(24, 67, 3)]
    md.polygon(gap, fill=0)
    solid = Image.new("RGBA", img.size, main)
    img.paste(solid, (0, 0), mask)
    d = ImageDraw.Draw(img)

    # Inner a ring.
    mask = Image.new("L", img.size, 0)
    md = ImageDraw.Draw(mask)
    md.ellipse([P(85, 97), P(147, 159)], fill=255)
    md.ellipse([P(100, 112), P(132, 144)], fill=0)
    img.paste(solid, (0, 0), mask)
    d = ImageDraw.Draw(img)
    # Stem + tail.
    d.rounded_rectangle([P(139, 96), P(155, 177)], radius=8 * s, fill=main)
    d.rectangle([P(139, 161), P(180, 177)], fill=main)
    d.ellipse([P(176, 176), P(204, 204)], fill=accent)
    return img.resize((size, size), Image.LANCZOS)


def hex_rgba(value):
    value = value.lstrip("#")
    return tuple(int(value[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


def write_svg(name, content):
    (OUT / name).write_text(content, encoding="utf-8")


def android_vector(name, main, accent):
    paths = []
    for d, fill in mark_paths(main, accent):
        paths.append(
            '    <path\n'
            f'        android:fillColor="{fill}"\n'
            '        android:fillType="evenOdd"\n'
            f'        android:pathData="{d}" />'
        )
    content = (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="108dp"\n'
        '    android:height="108dp"\n'
        '    android:viewportWidth="108"\n'
        '    android:viewportHeight="108">\n'
        '    <group\n'
        '        android:translateX="18"\n'
        '        android:translateY="18"\n'
        '        android:scaleX="0.28125"\n'
        '        android:scaleY="0.28125">\n'
        + "\n".join(paths)
        + "\n    </group>\n</vector>\n"
    )
    (ANDROID_RES / "drawable" / name).write_text(content, encoding="utf-8")


def preview():
    W, H = 1600, 1000
    img = Image.new("RGB", (W, H), hex_rgba(CREAM)[:3])
    d = ImageDraw.Draw(img)
    title = ImageFont.truetype(FONT_PATH, 54)
    label = ImageFont.truetype(FONT_PATH, 30)
    small = ImageFont.truetype(FONT_PATH, 24)
    d.text((64, 48), "SnapHarness — logo final A", font=title, fill=hex_rgba(INK)[:3])
    d.text((64, 122), "Snapshot Ref · frame + @ + titik tap", font=label,
           fill=(90, 90, 90))
    # App icon tile.
    tile = draw_mark(420, hex_rgba(INK), hex_rgba(ACCENT), hex_rgba(CREAM))
    img.paste(tile, (64, 190), tile)
    d.text((64, 632), "App icon", font=label, fill=hex_rgba(INK)[:3])
    # Transparent master on white and reversed on ink.
    for x, bg, main, accent, name in [
        (560, WHITE, INK, ACCENT, "Master"),
        (1010, INK, WHITE, ACCENT, "Reversed"),
    ]:
        d.rounded_rectangle([x, 190, x + 420, 610], radius=36,
                            fill=hex_rgba(bg)[:3])
        mark = draw_mark(420, hex_rgba(main), hex_rgba(accent))
        img.paste(mark, (x, 190), mark)
        d.text((x, 632), name, font=label, fill=hex_rgba(INK)[:3])
    # True small sizes, enlarged labels only.
    d.text((64, 730), "Ukuran asli:", font=label, fill=hex_rgba(INK)[:3])
    x = 64
    for size in (64, 32, 16):
        mark = draw_mark(size, hex_rgba(INK), hex_rgba(ACCENT))
        img.paste(mark, (x, 800), mark)
        d.text((x, 880), f"{size}px", font=small, fill=(90, 90, 90))
        x += 150
    d.text((560, 730), "Palet", font=label, fill=hex_rgba(INK)[:3])
    for i, (name, value) in enumerate([
        ("Deep teal", INK), ("Tap orange", ACCENT), ("Cream", CREAM),
    ]):
        y = 790 + i * 58
        d.rounded_rectangle([560, y, 620, y + 42], radius=10,
                            fill=hex_rgba(value)[:3],
                            outline=(160, 160, 160))
        d.text((640, y + 4), f"{name}  {value}", font=small,
               fill=hex_rgba(INK)[:3])
    img.save(OUT / "preview.png")


def main():
    write_svg("snapharness-logo.svg",
              mark_svg(INK, ACCENT, "SnapHarness logo"))
    write_svg("snapharness-logo-black.svg",
              mark_svg(BLACK, BLACK, "SnapHarness logo black"))
    write_svg("snapharness-logo-white.svg",
              mark_svg(WHITE, WHITE, "SnapHarness logo white"))
    write_svg("snapharness-logo-mono.svg",
              mark_svg(INK, INK, "SnapHarness logo mono"))
    write_svg("snapharness-app-icon.svg",
              mark_svg(INK, ACCENT, "SnapHarness app icon", CREAM))
    write_svg("snapharness-favicon.svg",
              mark_svg(INK, ACCENT, "SnapHarness favicon", CREAM))
    write_svg("snapharness-lockup-horizontal.svg",
              lockup_svg(INK, ACCENT, "SnapHarness"))
    write_svg("snapharness-lockup-horizontal-black.svg",
              lockup_svg(BLACK, BLACK, "SnapHarness"))
    write_svg("snapharness-lockup-horizontal-white.svg",
              lockup_svg(WHITE, WHITE, "SnapHarness"))

    for size in (1024, 512, 256, 128, 64, 32, 16):
        draw_mark(size, hex_rgba(INK), hex_rgba(ACCENT)).save(
            OUT / f"snapharness-logo-{size}.png")
    for size in (1024, 512, 192):
        draw_mark(size, hex_rgba(INK), hex_rgba(ACCENT),
                  hex_rgba(CREAM)).save(OUT / f"snapharness-app-icon-{size}.png")
    favicons = []
    for size in (64, 32, 16):
        icon = draw_mark(size, hex_rgba(INK), hex_rgba(ACCENT),
                         hex_rgba(CREAM))
        icon.save(OUT / f"favicon-{size}.png")
        favicons.append(icon)
    favicons[0].save(OUT / "favicon.ico",
                     sizes=[(64, 64), (32, 32), (16, 16)])

    # Lockup PNG rendered from the same mark plus outlined-font text raster.
    lock = Image.new("RGBA", (1600, 420), (0, 0, 0, 0))
    mark = draw_mark(420, hex_rgba(INK), hex_rgba(ACCENT))
    lock.paste(mark, (0, 0), mark)
    d = ImageDraw.Draw(lock)
    font = ImageFont.truetype(FONT_PATH, 150)
    d.text((478, 128), "SnapHarness", font=font, fill=hex_rgba(INK))
    lock.save(OUT / "snapharness-lockup-horizontal.png")

    android_vector("ic_launcher_foreground.xml", INK, ACCENT)
    android_vector("ic_launcher_monochrome.xml", BLACK, BLACK)
    (ANDROID_RES / "values" / "ic_launcher_background.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
        f'    <color name="ic_launcher_background">{CREAM}</color>\n'
        '</resources>\n', encoding="utf-8")
    adaptive = (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <background android:drawable="@color/ic_launcher_background" />\n'
        '    <foreground android:drawable="@drawable/ic_launcher_foreground" />\n'
        '    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />\n'
        '</adaptive-icon>\n'
    )
    for name in ("ic_launcher.xml", "ic_launcher_round.xml"):
        (ANDROID_RES / "mipmap-anydpi-v26" / name).write_text(
            adaptive, encoding="utf-8")
    preview()
    print("logo assets generated")


if __name__ == "__main__":
    main()
