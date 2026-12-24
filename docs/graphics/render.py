"""Renders the pictures of the docs from ../snapshots into the directory of this script: the hero, the swatch, the main
parts, the layers, the native views, the plain screens, and the kiosk panel."""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

HERE = Path(__file__).resolve().parent
# The Screen export of the sampler on an iPhone (<style>/<page>.png), and device screenshots of the native map and the
# live charts
SRC = HERE.parent / "snapshots"
OUT = HERE

S = 2  # supersampling factor, everything is drawn at S x and scaled down at the end
WIDTH = 1600
SCREEN_W, SCREEN_H = 1179, 2556

ORANGE = (0xE9, 0x6E, 0x38)
BLUE = (0x4A, 0x6F, 0xA5)
GREEN = (0x3E, 0x8E, 0x5E)

THEMES = {
    "light": dict(name="light", style="ios-light", bg=(255, 255, 255), text=(110, 119, 129), muted=(110, 119, 129),
                  line=(140, 149, 159), frame=(38, 38, 42), frame_edge=(90, 90, 96),
                  shadow=0.28, glass=0.06, glass_white=0.50),
    "dark": dict(name="dark", style="ios-dark", bg=(13, 17, 23), text=(230, 237, 243), muted=(145, 152, 161),
                 line=(110, 118, 129), frame=(52, 54, 60), frame_edge=(100, 104, 112),
                 shadow=0.60, glass=0.10, glass_white=0.28),
}

FONTS = Path("C:/Windows/Fonts")


def font_path(name):
    path = FONTS / name
    if not path.is_file():
        sys.exit(f"font {name} not found in {FONTS}")
    return str(path)


def font(name, size):
    return ImageFont.truetype(font_path(name), int(size * S))


def f_regular(size): return font("segoeui.ttf", size)
def f_semibold(size): return font("seguisb.ttf", size)
def f_bold(size): return font("segoeuib.ttf", size)
def f_code(size): return font("consolab.ttf", size)


# ---------------------------------------------------------------- sources

def screen(style, page):
    return Image.open(SRC / style / f"{page}.png").convert("RGB")


def device_maps(style):
    return Image.open(SRC / style / "native-maps-device.jpg").convert("RGB").resize((SCREEN_W, SCREEN_H), Image.LANCZOS)


# ---------------------------------------------------------------- drawing helpers

def sc(v):
    return int(round(v * S))


def rounded_mask(w, h, r):
    m = Image.new("L", (w, h), 0)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, w - 1, h - 1), r, fill=255)
    return m


def paste_shadow(canvas, mask, xy, blur, offset, strength):
    """Soft drop shadow of an L mask placed at xy (canvas px)."""
    pad = blur * 3
    m = Image.new("L", (mask.width + 2 * pad, mask.height + 2 * pad), 0)
    m.paste(mask, (pad, pad))
    m = m.filter(ImageFilter.GaussianBlur(blur)).point(lambda v: int(v * strength))
    black = Image.new("RGBA", m.size, (0, 0, 0, 255))
    black.putalpha(m)
    canvas.alpha_composite(black, (xy[0] - pad + offset[0], xy[1] - pad + offset[1]))


def phone(canvas, img, x, y, w, t):
    """Draws img in a rounded phone frame and returns the scale. The screen is at (x, y) and has width w (canvas px)."""
    k = w / img.width
    h = int(round(img.height * k))
    bez = int(round(w * 0.035))
    r_screen = int(round(w * 0.14))
    fw, fh = w + 2 * bez, h + 2 * bez
    frame_mask = rounded_mask(fw, fh, r_screen + bez)
    paste_shadow(canvas, frame_mask, (x - bez, y - bez), sc(14), (0, sc(10)), t["shadow"])
    frame = Image.new("RGBA", (fw, fh), t["frame"] + (255,))
    ImageDraw.Draw(frame).rounded_rectangle((0, 0, fw - 1, fh - 1), r_screen + bez,
                                            outline=t["frame_edge"] + (255,), width=max(2, sc(1.5)))
    canvas.paste(frame, (x - bez, y - bez), frame_mask)
    shot = img.resize((w, h), Image.LANCZOS)
    canvas.paste(shot, (x, y), rounded_mask(w, h, r_screen))
    return k


def text(d, xy, s, f, fill, anchor="la"):
    d.text((sc(xy[0]), sc(xy[1])), s, font=f, fill=fill, anchor=anchor)


def pill(d, x, y, label, color, size=30, anchor="l", code=True):
    """Colored label pill. (x, y) is the middle of the left edge (anchor l), right edge (r), or pill (c) in final px."""
    f = f_code(size) if code else f_semibold(size)
    tw = d.textlength(label, font=f) / S
    px, ph = size * 0.55, size * 0.85
    w = tw + 2 * px
    x0 = x if anchor == "l" else x - w
    if anchor == "c":
        x0 = x - w / 2
    d.rounded_rectangle((sc(x0), sc(y - ph), sc(x0 + w), sc(y + ph)), sc(ph), fill=color)
    d.text((sc(x0 + px), sc(y)), label, font=f, fill=(255, 255, 255), anchor="lm")
    return x0, x0 + w


def line(d, pts, color, width=2.5):
    d.line([(sc(px), sc(py)) for px, py in pts], fill=color, width=sc(width), joint="curve")


def dot(d, x, y, color, r=6):
    d.ellipse((sc(x - r), sc(y - r), sc(x + r), sc(y + r)), fill=color)


def arrow(d, pts, color, width=3, head=16):
    line(d, pts, color, width)
    (x1, y1), (x2, y2) = pts[-2], pts[-1]
    a = math.atan2(y2 - y1, x2 - x1)
    p = [(x2, y2),
         (x2 - head * math.cos(a - 0.45), y2 - head * math.sin(a - 0.45)),
         (x2 - head * math.cos(a + 0.45), y2 - head * math.sin(a + 0.45))]
    d.polygon([(sc(px), sc(py)) for px, py in p], fill=color)


def bezier(p0, p1, p2, n=40):
    return [((1 - u) ** 2 * p0[0] + 2 * (1 - u) * u * p1[0] + u * u * p2[0],
             (1 - u) ** 2 * p0[1] + 2 * (1 - u) * u * p1[1] + u * u * p2[1]) for u in np.linspace(0, 1, n)]


def dashed_rounded_rect(d, box, r, color, width, dash, gap):
    """Dashed rounded rectangle in the coordinates of the image of d."""
    x0, y0, x1, y1 = box
    pts = []
    for cx, cy, a0 in ((x1 - r, y0 + r, -90), (x1 - r, y1 - r, 0), (x0 + r, y1 - r, 90), (x0 + r, y0 + r, 180)):
        for a in np.linspace(a0, a0 + 90, 24):
            pts.append((cx + r * math.cos(math.radians(a)), cy + r * math.sin(math.radians(a))))
    pts.append(pts[0])
    seg, on, acc = [pts[0]], True, 0.0
    for (ax, ay), (bx, by) in zip(pts, pts[1:]):
        L = math.hypot(bx - ax, by - ay)
        pos = 0.0
        while pos < L:
            limit = (dash if on else gap) - acc
            step = min(limit, L - pos)
            pos += step
            acc += step
            p = (ax + (bx - ax) * pos / L, ay + (by - ay) * pos / L)
            if on:
                seg.append(p)
            if acc >= (dash if on else gap) - 1e-6:
                if on and len(seg) > 1:
                    d.line(seg, fill=color, width=width)
                on, acc, seg = not on, 0.0, [p]
    if on and len(seg) > 1:
        d.line(seg, fill=color, width=width)


def blank(h, t):
    """A transparent canvas that is h final px high. The hidden color is the page color of the theme, so soft edges
    blend toward it."""
    return Image.new("RGBA", (sc(WIDTH), sc(h)), t["bg"] + (0,))


def on_black_and_white(pre):
    """Premultiplied RGBA rows as the colors they give on a black page and on a white one."""
    return np.hstack([pre[:, :3], pre[:, :3] + 255 - pre[:, 3:]])


def nearest(colors, palette):
    """The index of the closest palette row for every color row."""
    sq = (palette ** 2).sum(1)
    return np.concatenate([(sq - 2 * part @ palette.T).argmin(1) for part in np.array_split(colors, len(colors) // 30000 + 1)])


def quantized(img, rounds=12):
    """Reduces an RGBA image to 256 palette colors with alpha, which makes the file about a fifth of the size. It starts
    with the octree palette of Pillow, and k-means moves that to the colors of the picture. This keeps the soft shadows
    on both page themes."""
    px = np.asarray(img, dtype=np.float64).reshape(-1, 4)
    pre = np.round(np.hstack([px[:, :3] * px[:, 3:] / 255, px[:, 3:]]))
    colors, index, count = np.unique(pre, axis=0, return_inverse=True, return_counts=True)
    seen = on_black_and_white(colors)
    start = img.quantize(256, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE).getpalette("RGBA")
    palette = np.asarray(start, dtype=np.float64).reshape(-1, 4)
    palette[:, :3] *= palette[:, 3:] / 255
    for _ in range(rounds):
        owner = nearest(seen, on_black_and_white(palette))
        weight = np.bincount(owner, weights=count, minlength=len(palette))
        used = weight > 0
        for ch in range(4):
            total = np.bincount(owner, weights=count * colors[:, ch], minlength=len(palette))
            palette[used, ch] = total[used] / weight[used]
        # palette entries that no color uses move to the colors with the largest error
        error = ((seen - on_black_and_white(palette)[owner]) ** 2).sum(1) * count
        palette[~used] = colors[np.argsort(error)[len(error) - (~used).sum():]]
    palette = np.round(palette)
    owner = nearest(seen, on_black_and_white(palette))
    rgb = np.clip(palette[:, :3] * 255 / np.maximum(palette[:, 3:], 1), 0, 255)
    out = Image.fromarray(owner[index.reshape(-1)].astype(np.uint8).reshape(img.height, img.width), "P")
    out.putpalette(np.hstack([rgb, palette[:, 3:]]).round().astype(np.uint8).tobytes(), "RGBA")
    return out


def finish(canvas, t, name):
    img = quantized(canvas.resize((canvas.width // S, canvas.height // S), Image.LANCZOS))
    path = OUT / name
    img.save(path, optimize=True)
    print(f"{path.name}: {img.width}x{img.height}, {path.stat().st_size // 1024} KB")


# ---------------------------------------------------------------- 0: hero

def tilted_phone(size, img, w, t, angle):
    """A phone of width w (canvas px) centered on a transparent layer of size, rotated by angle degrees."""
    layer = Image.new("RGBA", size, (0, 0, 0, 0))
    h = int(round(img.height * w / img.width))
    phone(layer, img, (size[0] - w) // 2, (size[1] - h) // 2, w, t)
    return layer.rotate(angle, resample=Image.BICUBIC)


def hero(t):
    """The Showcase page for each platform. The color mode of the theme is in front, and the other mode is behind it."""
    H = 800
    canvas = blank(H, t)
    box = (sc(560), sc(800))
    cy = 380
    front, back = t["name"], "dark" if t["name"] == "light" else "light"
    groups = [("android", 600, -1), ("ios", WIDTH - 600, 1)]
    for platform, cx, side in groups:
        layer = tilted_phone(box, screen(f"{platform}-{back}", "showcase"), sc(300), t, 7 * side)
        canvas.alpha_composite(layer, (sc(cx + side * 105) - box[0] // 2, sc(cy) - box[1] // 2))
    for platform, cx, side in groups:
        layer = tilted_phone(box, screen(f"{platform}-{front}", "showcase"), sc(300), t, 0)
        canvas.alpha_composite(layer, (sc(cx - side * 30) - box[0] // 2, sc(cy) - box[1] // 2))
    d = ImageDraw.Draw(canvas)
    for platform, cx, side in groups:
        text(d, (cx + side * 40, H - 30), "Material" if platform == "android" else "Cupertino", f_semibold(28),
             t["muted"], "mm")
    finish(canvas, t, f"hero-{t['name']}.png")


# ---------------------------------------------------------------- 0b: swatch

# The window of the first slider in the 3x Screen export of the sliders page, later trimmed to its content. The time
# picker is a (page, scale) as the JVM draws it at 3x: the dialog with the dial on Android, and the wheels on the page on
# iOS.
SWATCH_SLIDER = {"android": (0, 770, 1179, 930), "ios": (0, 750, 1179, 870)}
SWATCH_PICKER = {"android": ("time-picker-dialog", 0.30), "ios": ("time-picker", 0.42)}


def trimmed(img, window):
    """Crops the window of img to what differs from the background, and returns the crop and the color of the
    background. The background is the pixel at (2, 2) of the window."""
    c = img.crop(window)
    a = np.array(c).astype(int)
    bg = a[2, 2]
    ys, xs = np.nonzero(np.abs(a - bg).sum(2) > 30)
    return c.crop((max(0, xs.min() - 6), max(0, ys.min() - 6), xs.max() + 7, ys.max() + 7)), tuple(int(v) for v in bg)


def swatch_card(platform, mode, w, t):
    """The time picker of the platform above the slider, on the page color and w final px wide."""
    slider, bg = trimmed(screen(f"{platform}-{mode}", "sliders-and-joysticks"), SWATCH_SLIDER[platform])
    page, k = SWATCH_PICKER[platform]
    picker = screen(f"{platform}-{mode}", page)
    if platform == "ios":
        picker = trimmed(picker, (0, 0, picker.width, picker.height))[0]
    picker = picker.resize((sc(picker.width * k), sc(picker.height * k)), Image.LANCZOS)
    slider = slider.resize((sc(slider.width * 0.5), sc(slider.height * 0.5)), Image.LANCZOS)
    gap, pad = sc(22), sc(28)
    card = Image.new("RGBA", (sc(w), 2 * pad + picker.height + gap + slider.height), bg + (255,))
    card.paste(picker, ((card.width - picker.width) // 2, pad))
    card.paste(slider, ((card.width - slider.width) // 2, pad + picker.height + gap))
    ImageDraw.Draw(card).rounded_rectangle((0, 0, card.width - 1, card.height - 1), sc(26), outline=t["frame_edge"]
                                           + (90,), width=max(2, sc(1)))
    card.putalpha(rounded_mask(card.width, card.height, sc(26)))
    return card


def swatch(t):
    """The two CSS rules from the README in four styles: Material and Cupertino as rows, light and dark as columns."""
    cw, top, gap = 640, 30, 30
    cards = {(p, m): swatch_card(p, m, cw, t) for p in ["android", "ios"] for m in ["light", "dark"]}
    rows = {p: max(cards[(p, m)].height for m in ["light", "dark"]) // S for p in ["android", "ios"]}
    H = 2 * top + rows["android"] + rows["ios"] + gap
    canvas = blank(H, t)
    x0 = WIDTH - 2 * cw - gap - 40
    d = ImageDraw.Draw(canvas)
    y = top
    for platform, label in [("android", "Material"), ("ios", "Cupertino")]:
        for j, mode in enumerate(["light", "dark"]):
            card = cards[(platform, mode)]
            x = x0 + j * (cw + gap)
            paste_shadow(canvas, card.getchannel("A"), (sc(x), sc(y)), sc(10), (0, sc(6)), t["shadow"] * 0.6)
            canvas.alpha_composite(card, (sc(x), sc(y)))
        text(d, (x0 - 30, y + rows[platform] / 2), label, f_semibold(30), t["text"], "rm")
        y += rows[platform] + gap
    finish(canvas, t, f"swatch-{t['name']}.png")


# ---------------------------------------------------------------- 1: structure

# Measured on the 3x export of the Showcase page (1179 x 2556).
STATUS_BAR = (0, 0, 1179, 150)
TOP_APP_BAR = (24, 165, 1155, 438)   # palette action at y 215..270, large title at y 335..420
CONTENT = (24, 446, 1155, 2290)      # the scrolling list below the title
TAB_BAR = (62, 2307, 1117, 2495)     # the floating tab pill
TAB_SETTINGS_X = 918


def structure(t):
    st = t["style"]
    H = 1240
    canvas = blank(H, t)
    d = ImageDraw.Draw(canvas)

    mx, my, mw = 470, 150, 440
    k = phone(canvas, screen(st, "showcase"), sc(mx), sc(my), sc(mw), t) / S
    mh = SCREEN_H * k

    def r(box):
        return (mx + box[0] * k, my + box[1] * k, mx + box[2] * k, my + box[3] * k)

    # regions
    for box, color in ((TOP_APP_BAR, BLUE), (CONTENT, BLUE), (TAB_BAR, BLUE)):
        x0, y0, x1, y1 = r(box)
        rad = 22 if box is not TAB_BAR else (y1 - y0) / 2
        ov = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
        od = ImageDraw.Draw(ov)
        od.rounded_rectangle((sc(x0), sc(y0), sc(x1), sc(y1)), sc(rad), fill=color + (22,),
                             outline=color + (255,), width=sc(2.5))
        canvas.alpha_composite(ov)
    d = ImageDraw.Draw(canvas)

    # MobileRoot: dashed bracket around the whole frame
    bez = mw * 0.035
    fx0, fy0, fx1, fy1 = mx - bez - 16, my - bez - 16, mx + mw + bez + 16, my + mh + bez + 16
    dashed_rounded_rect(d, (sc(fx0), sc(fy0), sc(fx1), sc(fy1)), sc(mw * 0.14 + bez + 16), ORANGE,
                        sc(3), sc(14), sc(9))
    x0, x1 = pill(d, fx0, 62, "MobileRoot", ORANGE, size=28)
    text(d, (x1 + 14, 62), "the whole screen, the root of the one scene", f_regular(24), t["muted"], "lm")
    line(d, [(fx0 + 30, 82), (fx0 + 30, fy0 + 30)], ORANGE, 2.5)

    # left callouts
    lx = 60
    callouts = [
        ("TopAppBar", "title and actions, the large", "title collapses on scroll", r(TOP_APP_BAR), 300),
        ("Page", "one screen, built once and", "shown many times", r(CONTENT), 640),
        ("Shell", "bottom tabs, a page stack", "per tab", r(TAB_BAR), 1060),
    ]
    for name, sub1, sub2, box, ly in callouts:
        x0, x1 = pill(d, lx, ly, name if name != "Shell" else "Shell tabs", BLUE, size=28)
        if name == "Shell":
            pass
        text(d, (lx, ly + 46), sub1, f_regular(24), t["muted"], "lm")
        text(d, (lx, ly + 78), sub2, f_regular(24), t["muted"], "lm")
        tx = box[0] + 4
        ty = (box[1] + box[3]) / 2 if name != "Page" else ly
        line(d, [(x1 + 10, ly), (x1 + 40, ly), (tx, ty)], BLUE)
        dot(d, tx, ty, BLUE)
        dot(d, x1 + 10, ly, BLUE, 4)

    # pushed page
    sw = 230
    cx, cy = 1065, 130
    ks = phone(canvas, screen(st, "chat"), sc(cx), sc(cy), sc(sw), t) / S
    ch = SCREEN_H * ks
    d = ImageDraw.Draw(canvas)
    pill(d, cx + sw / 2, cy + ch + 40, "Page", BLUE, size=28, anchor="c")
    text(d, (cx + sw / 2, cy + ch + 82), "pushed, back pops it", f_regular(23), t["muted"], "mm")
    src = (r(CONTENT)[2] - 6, r(CONTENT)[1] + 330)
    dst = (cx - 24, cy + ch * 0.45)
    arrow(d, bezier(src, (src[0] + 60, dst[1]), dst), ORANGE, 3.5, 20)
    text(d, (1000, dst[1] - 34), "push", f_semibold(28), ORANGE, "mm")

    # tab destination
    tx0, ty0 = 1315, 560
    kt = phone(canvas, screen(st, "settings"), sc(tx0), sc(ty0), sc(sw), t) / S
    th = SCREEN_H * kt
    d = ImageDraw.Draw(canvas)
    pill(d, tx0 + sw / 2, ty0 + th + 40, "Page", BLUE, size=28, anchor="c")
    text(d, (tx0 + sw / 2, ty0 + th + 82), "Settings tab, own stack", f_regular(23), t["muted"], "mm")
    tb = r(TAB_BAR)
    src = (tb[2] + 4, (tb[1] + tb[3]) / 2)
    dst = (tx0 - 24, ty0 + th * 0.70)
    arrow(d, bezier(src, (src[0] + 220, src[1]), dst), ORANGE, 3.5, 20)
    text(d, (src[0] + 150, src[1] + 30), "tab", f_semibold(28), ORANGE, "mm")

    finish(canvas, t, f"structure-{'light' if st.endswith('light') else 'dark'}.png")


# ---------------------------------------------------------------- planes (2 and 3)

PLANE_W = 270                 # plane width in final px
U = np.array([0.80, 0.30])    # plane x axis on the canvas, per plane px
V = np.array([-0.55, 0.36])   # plane y axis on the canvas, per plane px
PLANE_H = PLANE_W * SCREEN_H / SCREEN_W
RADIUS = 0.14


def corner(origin, s, tt):
    return np.array(origin) + s * U + tt * V


def warp(canvas, tex, origin):
    """Affine-maps an RGBA texture (SCREEN_W x SCREEN_H) as a plane with its top-left corner at origin (final px)."""
    w, h = sc(PLANE_W), sc(PLANE_H)
    tex = tex.resize((w, h), Image.LANCZOS)
    M = np.array([[U[0], V[0]], [U[1], V[1]]])
    Mi = np.linalg.inv(M)
    ox, oy = sc(origin[0]), sc(origin[1])
    a, b = Mi[0]
    c, e = Mi[1]
    data = (a, b, -(a * ox + b * oy), c, e, -(c * ox + e * oy))
    return tex.transform(canvas.size, Image.AFFINE, data, resample=Image.BICUBIC)


def plane_tex(fill_rgba, border, glass=True):
    tex = Image.new("RGBA", (SCREEN_W, SCREEN_H), (0, 0, 0, 0))
    d = ImageDraw.Draw(tex)
    rr = int(SCREEN_W * RADIUS)
    d.rounded_rectangle((0, 0, SCREEN_W - 1, SCREEN_H - 1), rr, fill=fill_rgba, outline=border, width=10)
    return tex


def clip_rounded(img):
    out = img.copy()
    a = np.array(out.getchannel("A"))
    m = np.array(rounded_mask(SCREEN_W, SCREEN_H, int(SCREEN_W * RADIUS)))
    out.putalpha(Image.fromarray(np.minimum(a, m)))
    return out


def element_shadow(tex, box, r, strength=110, blur=28, dy=18):
    m = Image.new("L", tex.size, 0)
    ImageDraw.Draw(m).rounded_rectangle((box[0], box[1] + dy, box[2], box[3] + dy), r, fill=strength)
    m = m.filter(ImageFilter.GaussianBlur(blur))
    sh = Image.new("RGBA", tex.size, (0, 0, 0, 255))
    sh.putalpha(m)
    tex.alpha_composite(sh)


def lit_edge(tex, box, r):
    """A faint light edge around an element of a dark plane, because a shadow is hard to see there."""
    ImageDraw.Draw(tex, "RGBA").rounded_rectangle(box, r, outline=(255, 255, 255, 64), width=4)


def draw_plane(canvas, tex, origin, t):
    layer = warp(canvas, tex, origin)
    a = layer.getchannel("A").point(lambda v: int(v * v / 255 * t["shadow"] * 0.9))
    a = a.filter(ImageFilter.GaussianBlur(sc(9)))
    sh = Image.new("RGBA", canvas.size, (0, 0, 0, 255))
    sh.putalpha(a)
    canvas.alpha_composite(sh, (0, sc(10)))
    canvas.alpha_composite(layer)


def glass(t, color):
    tex = plane_tex(None, None)
    base = Image.new("RGBA", tex.size, t["bg"] + (int(255 * t["glass_white"]),))
    tint = Image.new("RGBA", tex.size, color + (int(255 * t["glass"]),))
    base.alpha_composite(tint)
    tex = clip_rounded(base)
    ImageDraw.Draw(tex).rounded_rectangle((0, 0, SCREEN_W - 1, SCREEN_H - 1), int(SCREEN_W * RADIUS),
                                          outline=color + (230,), width=9)
    return tex


def outline(tex, color):
    ImageDraw.Draw(tex).rounded_rectangle((0, 0, SCREEN_W - 1, SCREEN_H - 1), int(SCREEN_W * RADIUS),
                                          outline=color + (255,), width=10)


def status_overlay(style):
    """The fake status bar of the export, text only."""
    img = screen(style, "lists")
    a = np.array(img).astype(int)
    bg = a[5, 5]
    diff = np.abs(a - bg).sum(2)
    alpha = np.clip(diff * 1.2, 0, 255).astype(np.uint8)
    alpha[150:] = 0
    col = (0, 0, 0) if bg.sum() > 380 else (255, 255, 255)
    out = Image.new("RGBA", img.size, col + (255,))
    out.putalpha(Image.fromarray(alpha))
    return out


def label_at(d, t, plane_origin, name, sub, color, lx):
    """Line from the right corner of the plane to a pill at x = lx."""
    p = corner(plane_origin, PLANE_W, 0)
    ly = p[1]
    line(d, [(p[0] + 6, p[1]), (lx - 12, ly)], color, 2.5)
    dot(d, p[0] + 6, p[1], color, 5)
    pill(d, lx, ly, name, color, size=27, code=False)
    if sub:
        text(d, (lx + 2, ly + 40), sub, f_regular(22), t["muted"], "lm")


def layers(t):
    st = t["style"]
    dark = st.endswith("dark")
    gap = 125
    H = int(60 + 5 * gap + corner((0, 0), PLANE_W, PLANE_H)[1] + 100)
    canvas = blank(H, t)
    dlg = screen(st, "dialogs-and-snackbars")
    origins = [np.array([400, 60 + 5 * gap - i * gap]) for i in range(6)]
    ff = ImageFont.truetype(font_path("segoeui.ttf"), 54)
    fb = ImageFont.truetype(font_path("seguisb.ttf"), 54)
    ink = (20, 20, 22) if not dark else (240, 240, 245)
    card_fill = (250, 250, 250, 255) if not dark else (44, 44, 46, 255)

    # content: the Lists page without the status bar (the system overlay draws that)
    content = screen(st, "lists").convert("RGBA")
    bgc = content.getpixel((5, 5))
    ImageDraw.Draw(content).rectangle(STATUS_BAR, fill=bgc)
    content = clip_rounded(content)
    outline(content, BLUE)

    # sheets: the bottom sheet of the dialogs export, at the bottom of its plane
    sheet = glass(t, ORANGE)
    sheet_color = dlg.getpixel((1160, 1700))
    top = 1506
    element_shadow(sheet, (0, top, SCREEN_W, SCREEN_H), 60, 120 if not dark else 200, 30, -12)
    panel = Image.new("RGBA", (SCREEN_W, SCREEN_H - top), sheet_color + (255,))
    panel.paste(dlg.crop((0, 1518, SCREEN_W, 2301)), (0, 12))
    pm = rounded_mask(SCREEN_W, SCREEN_H - top + 80, 70).crop((0, 0, SCREEN_W, SCREEN_H - top))
    sheet.paste(panel, (0, top), pm)
    if dark:
        lit_edge(sheet, (0, top, SCREEN_W - 1, SCREEN_H + 80), 70)
    sheet = clip_rounded(sheet)
    outline(sheet, ORANGE)

    # dialogs: the alert card of the dialogs export, centered
    dialog = glass(t, ORANGE)
    card = dlg.crop((48, 537, 1131, 996))
    cw, chh = card.size
    dx, dy = (SCREEN_W - cw) // 2, (SCREEN_H - chh) // 2
    element_shadow(dialog, (dx, dy, dx + cw, dy + chh), 60, 120 if not dark else 220)
    dialog.paste(card, (dx, dy), rounded_mask(cw, chh, 62))
    if dark:
        lit_edge(dialog, (dx, dy, dx + cw - 1, dy + chh - 1), 62)

    # snackbars: on iOS a banner at the top
    snack = glass(t, ORANGE)
    sb = (50, 190, 1129, 400)
    element_shadow(snack, sb, 50, 120 if not dark else 220)
    sd = ImageDraw.Draw(snack)
    sd.rounded_rectangle(sb, 50, fill=card_fill)
    if dark:
        lit_edge(snack, sb, 50)
    cy = (sb[1] + sb[3]) // 2
    sd.text((sb[0] + 60, cy), "Item deleted", font=ff, fill=ink, anchor="lm")
    sd.text((sb[2] - 60, cy), "Undo", font=fb, fill=(0, 122, 255) if not dark else (10, 132, 255), anchor="rm")

    # menus and tooltips: a menu and a tooltip in the upper middle
    menu = glass(t, ORANGE)
    mb = (520, 820, 1110, 820 + 3 * 140)
    element_shadow(menu, mb, 40, 130 if not dark else 220)
    md = ImageDraw.Draw(menu)
    sep = (215, 215, 220) if not dark else (70, 70, 74)
    md.rounded_rectangle(mb, 40, fill=card_fill)
    if dark:
        lit_edge(menu, mb, 40)
    for i, (label, col) in enumerate((("Copy", ink), ("Share", ink), ("Delete", (230, 60, 50)))):
        md.text((mb[0] + 55, mb[1] + 70 + i * 140), label, font=ff, fill=col, anchor="lm")
        if i:
            md.line((mb[0], mb[1] + i * 140, mb[2], mb[1] + i * 140), fill=sep, width=3)
    tb = (70, 1000, 450, 1110)
    element_shadow(menu, tb, 30, 100 if not dark else 200, 20, 10)
    tip = (60, 60, 64, 255) if not dark else (229, 229, 234, 255)
    md.rounded_rectangle(tb, 30, fill=tip)
    mid = (tb[0] + tb[2]) // 2
    md.polygon([(mid - 22, tb[1]), (mid + 22, tb[1]), (mid, tb[1] - 24)], fill=tip)
    md.text((mid, (tb[1] + tb[3]) // 2), "Mark as read", font=ImageFont.truetype(
        font_path("segoeui.ttf"), 46), fill=(255, 255, 255) if not dark else (20, 20, 22), anchor="mm")

    # system overlay: the status bar
    system = glass(t, ORANGE)
    system.alpha_composite(status_overlay(st))

    planes = [
        (content, "content", "the Shell with its pages and controls", BLUE),
        (sheet, "sheets", "BottomSheet, action sheets", ORANGE),
        (dialog, "dialogs", "alerts and prompts", ORANGE),
        (snack, "snackbars", "Snackbar, iOS banner", ORANGE),
        (menu, "menus and tooltips", "also text handles, magnifier", ORANGE),
        (system, "system overlay", "status bar for screenshots", ORANGE),
    ]
    for (tex, *_), o in zip(planes, origins):
        draw_plane(canvas, tex, o, t)
    d = ImageDraw.Draw(canvas)
    lx = 900
    for (tex, name, sub, color), o in zip(planes, origins):
        label_at(d, t, o, name, sub, color, lx)

    # bracket: the layers of MobileRoot
    top = corner(origins[-1], PLANE_W, 0)[1] - 30
    bot = corner(origins[0], PLANE_W, 0)[1] + 60
    bx = 1340
    line(d, [(bx - 14, top), (bx, top), (bx, bot), (bx - 14, bot)], t["line"], 2.5)
    text(d, (bx + 18, (top + bot) / 2 - 18), "one scene,", f_regular(24), t["muted"], "lm")
    text(d, (bx + 18, (top + bot) / 2 + 16), "MobileRoot's", f_regular(24), t["muted"], "lm")
    text(d, (bx + 18, (top + bot) / 2 + 50), "layers", f_regular(24), t["muted"], "lm")
    text(d, (WIDTH / 2, H - 40), "empty layers draw nothing and let touches through", f_regular(25),
         t["muted"], "mm")

    finish(canvas, t, f"layers-{'dark' if dark else 'light'}.png")


# ---------------------------------------------------------------- 3: native view

def boxes_of(mask, windows):
    """Bounding boxes (x0, y0, x1, y1) of the mask inside each window."""
    out = []
    for x0, y0, x1, y1 in windows:
        ys, xs = np.nonzero(mask[y0:y1, x0:x1])
        if len(xs):
            out.append((x0 + xs.min(), y0 + ys.min(), x0 + xs.max() + 1, y0 + ys.max() + 1))
    return out


def shift_fill(img, boxes):
    """Fills each box with the map next to it: wide boxes from below, tall boxes from the left."""
    a = np.array(img).astype(np.float32)
    mask = np.zeros(a.shape[:2], np.uint8)
    src = a.copy()
    for x0, y0, x1, y1 in boxes:
        w, h = x1 - x0, y1 - y0
        if w >= h:
            src[y0:y1, x0:x1] = a[y1:y1 + h, x0:x1]
        else:
            src[y0:y1, x0:x1] = a[y0:y1, x0 - w:x0]
        mask[y0:y1, x0:x1] = 255
    m = np.array(Image.fromarray(mask).filter(ImageFilter.GaussianBlur(6))).astype(np.float32)[..., None] / 255
    return Image.fromarray((a * (1 - m) + src * m).astype(np.uint8))


def dashed_line(d, p0, p1, color, width, dash, gap):
    L = math.hypot(p1[0] - p0[0], p1[1] - p0[1])
    pos = 0.0
    while pos < L:
        e = min(pos + dash, L)
        d.line([(sc(p0[0] + (p1[0] - p0[0]) * pos / L), sc(p0[1] + (p1[1] - p0[1]) * pos / L)),
                (sc(p0[0] + (p1[0] - p0[0]) * e / L), sc(p0[1] + (p1[1] - p0[1]) * e / L))],
               fill=color, width=sc(width))
        pos += dash + gap


def native_view(t):
    st = t["style"]
    dark = st.endswith("dark")
    H = 900
    canvas = blank(H, t)
    fx = screen(st, "native-maps-demo")
    dev = device_maps(st)

    a = np.array(fx).astype(int)
    bg = a[1500, 600]
    diff = np.abs(a - bg).sum(2)
    diff[:150] = 0  # the fake status bar of the export, on the device it is not part of the scene

    # the controls of the scene: closed mask of everything that is not the empty background
    ctl = Image.fromarray(((diff > 6) * 255).astype(np.uint8))
    ctl = ctl.filter(ImageFilter.MaxFilter(15)).filter(ImageFilter.MinFilter(15))
    ctl_mask = np.array(ctl) > 0

    # map plane: the device shot, where parts of the map next to the controls and the status text are copied over them
    covered = np.array(ctl.filter(ImageFilter.MaxFilter(21))) > 0
    boxes = boxes_of(covered, [(0, 150, SCREEN_W, 700), (700, 700, SCREEN_W, SCREEN_H)])
    boxes += [(70, 30, 350, 125), (780, 30, 1130, 125)]
    map_tex = clip_rounded(shift_fill(dev, boxes).convert("RGBA"))
    outline(map_tex, GREEN)

    # scene plane: faint blue glass with opaque controls and their shadows, the rest is a clear hole
    scene_tex = clip_rounded(Image.new("RGBA", (SCREEN_W, SCREEN_H), BLUE + (int(255 * (0.10 if not dark else 0.14)),)))
    sm = np.roll((ctl_mask * (110 if not dark else 220)).astype(np.uint8), 16, axis=0)
    sm = Image.fromarray(sm).filter(ImageFilter.GaussianBlur(22))
    sh = Image.new("RGBA", scene_tex.size, (0, 0, 0, 255))
    sh.putalpha(sm)
    scene_tex.alpha_composite(sh)
    controls = fx.convert("RGBA")
    controls.putalpha(ctl.filter(ImageFilter.GaussianBlur(1)))
    scene_tex.alpha_composite(controls)
    outline(scene_tex, BLUE)
    inset = 34
    dashed_rounded_rect(ImageDraw.Draw(scene_tex), (inset, inset, SCREEN_W - 1 - inset, SCREEN_H - 1 - inset),
                        int(SCREEN_W * RADIUS) - 30, ORANGE + (255,), 12, 44, 28)

    o_scene = np.array([400, 60])
    o_map = np.array([400, 420])
    draw_plane(canvas, map_tex, o_map, t)
    d = ImageDraw.Draw(canvas)
    k = PLANE_W / SCREEN_W
    cs = (int(SCREEN_W * RADIUS) - 30) * 0.29  # pulls the corner points of the hole onto its rounded outline
    for s_, t_ in ((inset, inset), (SCREEN_W - inset, inset), (inset, SCREEN_H - inset),
                   (SCREEN_W - inset, SCREEN_H - inset)):
        s2 = s_ + (cs if s_ < SCREEN_W / 2 else -cs)
        t2 = t_ + (cs if t_ < SCREEN_H / 2 else -cs)
        dashed_line(d, corner(o_scene, s2 * k, t2 * k), corner(o_map, s2 * k, t2 * k), ORANGE, 2.5, 9, 7)
    draw_plane(canvas, scene_tex, o_scene, t)
    d = ImageDraw.Draw(canvas)

    lx = 720
    p = corner(o_scene, PLANE_W, 0)
    line(d, [(p[0] + 6, p[1]), (lx - 12, p[1])], BLUE, 2.5)
    dot(d, p[0] + 6, p[1], BLUE, 5)
    pill(d, lx, p[1], "JavaFX scene", BLUE, size=27, code=False)
    text(d, (lx + 2, p[1] + 42), "hole at the NativeView's place", f_regular(23), t["muted"], "lm")
    p = corner(o_map, PLANE_W, 0)
    line(d, [(p[0] + 6, p[1]), (lx - 12, p[1])], GREEN, 2.5)
    dot(d, p[0] + 6, p[1], GREEN, 5)
    pill(d, lx, p[1], "native view", GREEN, size=27, code=False)
    text(d, (lx + 2, p[1] + 42), "below the scene: MKMapView", f_regular(23), t["muted"], "lm")

    # composite
    cw = 340
    cx, cy = 1200, 50
    kc = phone(canvas, dev, sc(cx), sc(cy), sc(cw), t) / S
    chh = SCREEN_H * kc
    d = ImageDraw.Draw(canvas)
    text(d, (cx + cw / 2, cy + chh + 52), "app display", f_semibold(28), t["text"], "mm")
    ay = cy + chh / 2
    arrow(d, [(1085, ay), (cx - 34, ay)], ORANGE, 4, 22)

    finish(canvas, t, f"native-view-{'dark' if dark else 'light'}.png")


# ---------------------------------------------------------------- 4: screens

# The plain screenshots in the docs as (snapshot, width). 480 is the width in the README, and 393 is the width of an
# iPhone in points.
SCREENS = [
    *[(f"ios-{mode}/{page}", 480) for mode in ["light", "dark"] for page in ["components", "3d-viewer-demo"]],
    *[(f"android-{mode}/{page}", 480) for mode in ["light", "dark"] for page in ["onboarding", "live-charts-device", "date-and-time"]],
    ("android-dark/components", 480), ("ios-light/date-and-time", 480),
    *[(f"{style}/{page}", 480) for style in ["ios-light", "android-light"] for page in [
        "selection", "lists", "carousels", "adaptive-navigation-demo", "dialogs-and-snackbars"]],
    *[(f"{style}/{page}", 393) for style in ["ios-light", "android-light"] for page in [
        "buttons", "text-fields", "pickers", "sliders-and-joysticks", "progress-and-empty-states",
        "cards-and-sections", "avatars-and-tags", "top-app-bars"]],
]


def plain_screen(snapshot, w):
    """The snapshot in a slim phone frame of width w. The screen has rounded corners like the display of the iPhone 14
    Pro. The frame is dark with a lighter edge, so it stands out on light and dark pages."""
    src = next(SRC.glob(f"{snapshot}.*"))
    k = 4
    bez = int(round(w * 0.03))
    sw = w - 2 * bez
    sh = int(round(sw * SCREEN_H / SCREEN_W))
    h = sh + 2 * bez
    r_screen = sw * 0.14
    big = Image.new("RGBA", (w * k, h * k), (0, 0, 0, 0))
    frame_mask = rounded_mask(w * k, h * k, int(round((r_screen + bez) * k)))
    frame = Image.new("RGBA", (w * k, h * k), (28, 28, 30, 255))
    ImageDraw.Draw(frame).rounded_rectangle((0, 0, w * k - 1, h * k - 1), int(round((r_screen + bez) * k)),
                                            outline=(118, 118, 124, 255), width=k)
    big.paste(frame, (0, 0), frame_mask)
    shot = Image.open(src).convert("RGB").resize((sw * k, sh * k), Image.LANCZOS)
    big.paste(shot, (bez * k, bez * k), rounded_mask(sw * k, sh * k, int(round(r_screen * k))))
    img = big.resize((w, h), Image.LANCZOS)
    style, page = snapshot.split("/")
    path = OUT / "screens" / f"{page}-{style}.png"
    path.parent.mkdir(exist_ok=True)
    img.save(path, optimize=True)
    print(f"screens/{path.name}: {w}x{h}, {path.stat().st_size // 1024} KB")


def kiosk_panel(mode, w=1600):
    """The Pi 5 kiosk screenshot (1920x1200) in the frame of a touch panel with width w. It is dark like the frame of
    the phone screens, but it is a rectangle with slightly rounded outer corners and a square screen."""
    src = SRC / f"android-{mode}" / "kiosk-pi5.png"
    k = 2
    # as wide as the bezel of the phone screens in the README: 3% of 200 px, here at 800 px
    bez = int(round(w * 0.03 * 200 / 800))
    sw = w - 2 * bez
    shot = Image.open(src).convert("RGB")
    sh = int(round(sw * shot.height / shot.width))
    h = sh + 2 * bez
    r = int(round(bez * 0.5))
    big = Image.new("RGBA", (w * k, h * k), (0, 0, 0, 0))
    frame = Image.new("RGBA", (w * k, h * k), (28, 28, 30, 255))
    ImageDraw.Draw(frame).rounded_rectangle((0, 0, w * k - 1, h * k - 1), r * k, outline=(118, 118, 124, 255), width=k)
    big.paste(frame, (0, 0), rounded_mask(w * k, h * k, r * k))
    big.paste(shot.resize((sw * k, sh * k), Image.LANCZOS), (bez * k, bez * k))
    img = big.resize((w, h), Image.LANCZOS)
    path = OUT / f"kiosk-{mode}.png"
    img.save(path, optimize=True)
    print(f"{path.name}: {w}x{h}, {path.stat().st_size // 1024} KB")


if __name__ == "__main__":
    which = sys.argv[1:] or ["hero", "swatch", "structure", "layers", "native", "screens", "kiosk"]
    for t in THEMES.values():
        if "hero" in which:
            hero(t)
        if "swatch" in which:
            swatch(t)
        if "structure" in which:
            structure(t)
        if "layers" in which:
            layers(t)
        if "native" in which:
            native_view(t)
    if "screens" in which:
        for snapshot, w in SCREENS:
            plain_screen(snapshot, w)
    if "kiosk" in which:
        for mode in ["light", "dark"]:
            kiosk_panel(mode)
