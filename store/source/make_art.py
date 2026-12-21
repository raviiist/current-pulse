"""Current Pulse store art: icon-512.png and feature-graphic-1024x500.png."""
import math, sys
import cairocffi as cairo
from PIL import Image, ImageDraw, ImageFont, ImageFilter

SHOTS = sys.argv[1]          # store/screenshots folder
OUT = sys.argv[2]            # output folder
F = "/usr/share/fonts/truetype/google-fonts/"
HINDI = "/usr/share/fonts/truetype/freefont/FreeSansBold.ttf"

NAVY_A = (0.035, 0.075, 0.27)     # top-left
NAVY_B = (0.12, 0.25, 0.78)       # bottom-right
SAFFRON = (1.0, 0.62, 0.10)
CORAL = (1.0, 0.33, 0.42)


def to_pil(surf):
    w, h = surf.get_width(), surf.get_height()
    im = Image.frombuffer("RGBA", (w, h), bytes(surf.get_data()), "raw", "BGRa", surf.get_stride(), 1)
    return im.copy()


def background(ctx, w, h, cx, cy, rings, ring_step):
    g = cairo.LinearGradient(0, 0, w, h)
    g.add_color_stop_rgb(0, *NAVY_A)
    g.add_color_stop_rgb(1, *NAVY_B)
    ctx.set_source(g); ctx.paint()
    # warm glow
    r = cairo.RadialGradient(w * 0.85, h * 1.0, 0, w * 0.85, h * 1.0, max(w, h) * 0.75)
    r.add_color_stop_rgba(0, 1.0, 0.45, 0.2, 0.45)
    r.add_color_stop_rgba(1, 1.0, 0.45, 0.2, 0.0)
    ctx.set_source(r); ctx.paint()
    # cool glow top-left
    r = cairo.RadialGradient(w * 0.1, 0, 0, w * 0.1, 0, max(w, h) * 0.6)
    r.add_color_stop_rgba(0, 0.35, 0.55, 1.0, 0.30)
    r.add_color_stop_rgba(1, 0.35, 0.55, 1.0, 0.0)
    ctx.set_source(r); ctx.paint()
    # radar rings
    for i in range(1, rings + 1):
        ctx.arc(cx, cy, i * ring_step, 0, 2 * math.pi)
        ctx.set_source_rgba(1, 1, 1, 0.10 - i * 0.012)
        ctx.set_line_width(2.2)
        ctx.stroke()


def pulse_path(ctx, pts):
    ctx.move_to(*pts[0])
    for p in pts[1:]:
        ctx.line_to(*p)


def pulse_points(x0, x1, cy, amp):
    w = x1 - x0
    xs = [0, .26, .36, .50, .60, .68, .76, 1.0]
    ys = [0, 0, -1.0, 0.95, -0.45, 0.1, 0, 0]
    return [(x0 + a * w, cy + b * amp) for a, b in zip(xs, ys)]


def stroke_pulse(ctx, pts, width, x0, x1, glow=True):
    ctx.set_line_cap(cairo.LINE_CAP_ROUND)
    ctx.set_line_join(cairo.LINE_JOIN_ROUND)
    if glow:
        for k, a in ((3.0, 0.06), (2.1, 0.10), (1.5, 0.16)):
            pulse_path(ctx, pts)
            ctx.set_source_rgba(1.0, 0.55, 0.2, a)
            ctx.set_line_width(width * k)
            ctx.stroke()
    pulse_path(ctx, pts)
    g = cairo.LinearGradient(x0, 0, x1, 0)
    g.add_color_stop_rgb(0, *SAFFRON)
    g.add_color_stop_rgb(1, *CORAL)
    ctx.set_source(g)
    ctx.set_line_width(width)
    ctx.stroke()


def rounded(ctx, x, y, w, h, r):
    ctx.new_sub_path()
    ctx.arc(x + w - r, y + r, r, -math.pi / 2, 0)
    ctx.arc(x + w - r, y + h - r, r, 0, math.pi / 2)
    ctx.arc(x + r, y + h - r, r, math.pi / 2, math.pi)
    ctx.arc(x + r, y + r, r, math.pi, 1.5 * math.pi)
    ctx.close_path()


def draw_mark(ctx, cx, cy, s):
    """The app mark: white news card with a glowing saffron pulse. s = card size."""
    x, y = cx - s / 2, cy - s / 2
    # shadow
    for i in range(10):
        rounded(ctx, x - i + 4, y - i + s * 0.06, s + 2 * i - 8, s + 2 * i - 8, s * 0.2 + i)
        ctx.set_source_rgba(0, 0, 0.1, 0.035)
        ctx.fill()
    rounded(ctx, x, y, s, s, s * 0.2)
    g = cairo.LinearGradient(x, y, x, y + s)
    g.add_color_stop_rgb(0, 1, 1, 1)
    g.add_color_stop_rgb(1, 0.90, 0.93, 1.0)
    ctx.set_source(g); ctx.fill()
    # headline bars
    rounded(ctx, x + s * 0.16, y + s * 0.12, s * 0.40, s * 0.075, s * 0.037)
    ctx.set_source_rgb(*NAVY_A); ctx.fill()
    rounded(ctx, x + s * 0.62, y + s * 0.12, s * 0.10, s * 0.075, s * 0.037)
    ctx.set_source_rgb(1.0, 0.62, 0.10); ctx.fill()
    for i, ww in enumerate((0.68, 0.50)):
        rounded(ctx, x + s * 0.16, y + s * (0.76 + i * 0.1), s * ww, s * 0.055, s * 0.027)
        ctx.set_source_rgb(0.72, 0.77, 0.90); ctx.fill()
    # pulse runs past the card edges
    pts = pulse_points(cx - s * 0.78, cx + s * 0.78, cy - s * 0.02, s * 0.22)
    stroke_pulse(ctx, pts, s * 0.085, cx - s * 0.78, cx + s * 0.78)
    # live dot at the peak
    px, py = pts[2]
    ctx.arc(px, py, s * 0.05, 0, 2 * math.pi)
    ctx.set_source_rgb(1, 1, 1); ctx.fill()


# ---------------- icon ----------------
S = 512
surf = cairo.ImageSurface(cairo.FORMAT_ARGB32, S, S)
ctx = cairo.Context(surf)
background(ctx, S, S, S / 2, S / 2, 6, 52)
draw_mark(ctx, S / 2, S / 2 + 6, 260)
icon = to_pil(surf).convert("RGB")
icon.save(f"{OUT}/icon-512.png")

# ---------------- feature graphic ----------------
W, H = 1024, 500
surf = cairo.ImageSurface(cairo.FORMAT_ARGB32, W, H)
ctx = cairo.Context(surf)
background(ctx, W, H, 790, 250, 7, 70)
# faint pulse across the whole width
pts = pulse_points(-40, W + 40, 430, 38)
ctx.set_line_cap(cairo.LINE_CAP_ROUND); ctx.set_line_join(cairo.LINE_JOIN_ROUND)
pulse_path(ctx, pts); ctx.set_source_rgba(1, 0.6, 0.25, 0.20); ctx.set_line_width(5); ctx.stroke()
fg = to_pil(surf).convert("RGBA")


def phone(shot, width, angle):
    im = Image.open(f"{SHOTS}/{shot}").convert("RGB")
    h = int(width * im.height / im.width)
    im = im.resize((width, h), Image.LANCZOS)
    b = max(6, width // 28)
    fw, fh = width + 2 * b, h + 2 * b
    pad = 40
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, fw + 2 * pad, fh + 2 * pad)
    c = cairo.Context(s)
    rounded(c, pad, pad, fw, fh, b * 4.2)
    c.set_source_rgb(0.06, 0.07, 0.10); c.fill()
    rounded(c, pad + 1.5, pad + 1.5, fw - 3, fh - 3, b * 4.0)
    c.set_source_rgba(1, 1, 1, 0.18); c.set_line_width(1.5); c.stroke()
    frame = to_pil(s)
    mask = Image.new("L", im.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, width - 1, h - 1), radius=b * 3, fill=255)
    frame.paste(im, (pad + b, pad + b), mask)
    # shadow
    sh = Image.new("RGBA", frame.size, (0, 0, 0, 0))
    ImageDraw.Draw(sh).rounded_rectangle((pad + 6, pad + 18, pad + fw + 6, pad + fh + 18), radius=b * 4, fill=(0, 0, 30, 150))
    sh = sh.filter(ImageFilter.GaussianBlur(16))
    sh.alpha_composite(frame)
    return sh.rotate(angle, resample=Image.BICUBIC, expand=True)


back = phone("04-17-quiz-answered.png", 196, -9)
front = phone("02-12-reader-1.png", 222, 5)
fg.alpha_composite(back, (790, 42))
fg.alpha_composite(front, (610, 30))

d = ImageDraw.Draw(fg)
# small icon tile next to the title
tile = icon.resize((76, 76), Image.LANCZOS)
m = Image.new("L", (76, 76), 0); ImageDraw.Draw(m).rounded_rectangle((0, 0, 75, 75), 18, fill=255)
ring = Image.new("RGBA", (80, 80), (0, 0, 0, 0))
ImageDraw.Draw(ring).rounded_rectangle((0, 0, 79, 79), 20, fill=(255, 255, 255, 70))
fg.alpha_composite(ring, (56, 70)); fg.paste(tile, (58, 72), m)

title = ImageFont.truetype(F + "Poppins-Bold.ttf", 54)
d.text((150, 68), "Current", font=title, fill="white")
tw = d.textlength("Current ", font=title)
d.text((150 + tw, 68), "Pulse", font=title, fill=(255, 176, 50))
sub = ImageFont.truetype(F + "Poppins-Medium.ttf", 27)
d.text((58, 178), "Daily current affairs", font=sub, fill="white")
d.text((58, 214), "in just 5 minutes", font=sub, fill=(255, 196, 120))

chip_f = ImageFont.truetype(F + "Poppins-Medium.ttf", 19)
hin_f = ImageFont.truetype(HINDI, 20)
x, y = 58, 282
for label, col in (("Daily quiz", (255, 160, 40)), ("Weekly tests", (255, 95, 120)), ("EN · हिंदी", (90, 200, 255))):
    parts = label.split("हिंदी")
    w = d.textlength(parts[0], font=chip_f) + (d.textlength("हिंदी", font=hin_f) if len(parts) > 1 else 0)
    ov = Image.new("RGBA", fg.size, (0, 0, 0, 0))
    ImageDraw.Draw(ov).rounded_rectangle((x, y, x + w + 44, y + 40), 20, fill=(255, 255, 255, 34), outline=(255, 255, 255, 80))
    fg.alpha_composite(ov); d = ImageDraw.Draw(fg)
    d.ellipse((x + 13, y + 15, x + 23, y + 25), fill=col)
    d.text((x + 31, y + 7), parts[0], font=chip_f, fill="white")
    if len(parts) > 1:
        d.text((x + 31 + d.textlength(parts[0], font=chip_f), y + 6), "हिंदी", font=hin_f, fill="white")
    x += w + 56

small = ImageFont.truetype(F + "Poppins-Regular.ttf", 18)
d.text((58, 350), "UPSC · State PSC · SSC · Banking · Railways", font=small, fill=(205, 215, 245))
d.text((58, 378), "From official Indian sources, every morning", font=small, fill=(160, 178, 230))

fg.convert("RGB").save(f"{OUT}/feature-graphic-1024x500.png")
print("ok")
