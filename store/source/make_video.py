"""Exam Pulse promo video: 1080x1920, 30 fps, ~24 s, with a generated music bed."""
import math, subprocess, sys, wave, os
import numpy as np
import cv2
from PIL import Image, ImageDraw, ImageFont, ImageFilter

STORE = sys.argv[1]
OUT = sys.argv[2]
W, H, FPS, DUR = 1080, 1920, 30, 24.0
F = "/usr/share/fonts/truetype/google-fonts/"
HINDI = "/usr/share/fonts/truetype/freefont/FreeSansBold.ttf"
SAFFRON = (255, 176, 50)


def font(name, size):
    return ImageFont.truetype(F + name, size)


def ease(x):
    x = min(1.0, max(0.0, x))
    return 1 - (1 - x) ** 3


def ramp(t, a, b):
    return min(1.0, max(0.0, (t - a) / (b - a))) if b > a else float(t >= a)


# ---------- static background ----------
yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
g = (xx / W + yy / H) / 2
top = np.array([9, 19, 69], np.float32); bot = np.array([31, 64, 199], np.float32)
bg = top[None, None] * (1 - g[..., None]) + bot[None, None] * g[..., None]
warm = np.exp(-(((xx - W * 0.85) ** 2 + (yy - H) ** 2) / (2 * (W * 0.55) ** 2)))[..., None]
bg = bg * (1 - 0.45 * warm) + np.array([255, 115, 50], np.float32) * 0.45 * warm
cool = np.exp(-(((xx - W * 0.1) ** 2 + yy ** 2) / (2 * (W * 0.5) ** 2)))[..., None]
bg = bg * (1 - 0.3 * cool) + np.array([90, 140, 255], np.float32) * 0.3 * cool
BG = np.clip(bg, 0, 255).astype(np.uint8)  # RGB
del yy, xx, g, warm, cool, bg


# ---------- layers (RGBA numpy) ----------
def text_layer(lines, width=W - 120, align="center"):
    """lines: list of (text, font, colour). Returns RGBA array."""
    hgt = sum(f.size * 1.35 for _, f, _ in lines) + 20
    im = Image.new("RGBA", (width, int(hgt)), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    y = 0
    for txt, f, col in lines:
        tw = d.textlength(txt, font=f)
        x = (width - tw) / 2 if align == "center" else 0
        d.text((x, y), txt, font=f, fill=col)
        y += f.size * 1.35
    return np.array(im)


def caption(title, sub, hindi=False):
    tf = font("Poppins-Bold.ttf", 70)
    sf = font("Poppins-Medium.ttf", 40)
    if hindi:
        # "English & " in Poppins + "हिंदी" in a Devanagari font on one line
        im = Image.new("RGBA", (W - 120, 190), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
        hf = ImageFont.truetype(HINDI, 78)
        a = "English & "; wa = d.textlength(a, font=tf); wb = d.textlength("हिंदी", font=hf)
        x = (W - 120 - wa - wb) / 2
        d.text((x, 0), a, font=tf, fill="white"); d.text((x + wa, -6), "हिंदी", font=hf, fill=SAFFRON)
        tw = d.textlength(sub, font=sf); d.text(((W - 120 - tw) / 2, 110), sub, font=sf, fill=(255, 205, 150))
        return np.array(im)
    return text_layer([(title, tf, "white"), (sub, sf, (255, 205, 150))])


def phone(shot, width=610):
    im = Image.open(f"{STORE}/screenshots/{shot}").convert("RGB")
    h = int(width * im.height / im.width)
    im = im.resize((width, h), Image.LANCZOS)
    b = 18; pad = 120
    fw, fh = width + 2 * b, h + 2 * b
    out = Image.new("RGBA", (fw + 2 * pad, fh + 2 * pad), (0, 0, 0, 0))
    sh = Image.new("RGBA", out.size, (0, 0, 0, 0))
    ImageDraw.Draw(sh).rounded_rectangle((pad + 10, pad + 30, pad + fw + 10, pad + fh + 30), 70, fill=(0, 0, 25, 170))
    out.alpha_composite(sh.filter(ImageFilter.GaussianBlur(28)))
    d = ImageDraw.Draw(out)
    d.rounded_rectangle((pad, pad, pad + fw, pad + fh), 72, fill=(14, 16, 24))
    d.rounded_rectangle((pad + 2, pad + 2, pad + fw - 2, pad + fh - 2), 70, outline=(255, 255, 255, 60), width=3)
    m = Image.new("L", im.size, 0); ImageDraw.Draw(m).rounded_rectangle((0, 0, width - 1, h - 1), 54, fill=255)
    out.paste(im, (pad + b, pad + b), m)
    return np.array(out)


def icon(size):
    im = Image.open(f"{STORE}/icon-512.png").convert("RGB").resize((size, size), Image.LANCZOS)
    out = Image.new("RGBA", (size + 80, size + 80), (0, 0, 0, 0))
    sh = Image.new("RGBA", out.size, (0, 0, 0, 0))
    ImageDraw.Draw(sh).rounded_rectangle((40, 56, 40 + size, 56 + size), int(size * 0.22), fill=(0, 0, 30, 160))
    out.alpha_composite(sh.filter(ImageFilter.GaussianBlur(18)))
    m = Image.new("L", (size, size), 0); ImageDraw.Draw(m).rounded_rectangle((0, 0, size - 1, size - 1), int(size * 0.22), fill=255)
    out.paste(im, (40, 40), m)
    return np.array(out)


def pill(text, fsize=44):
    f = font("Poppins-Bold.ttf", fsize)
    tw = ImageDraw.Draw(Image.new("RGB", (1, 1))).textlength(text, font=f)
    w, h = int(tw + 110), int(fsize * 2.1)
    im = Image.new("RGBA", (w, h), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    d.rounded_rectangle((0, 0, w - 1, h - 1), h // 2, fill=SAFFRON)
    d.text(((w - tw) / 2, h * 0.2), text, font=f, fill=(12, 22, 70))
    return np.array(im)


ICON_BIG = icon(360)
ICON_MID = icon(260)
INTRO_T = text_layer([("Exam Pulse", font("Poppins-Bold.ttf", 110), "white")])
INTRO_S = text_layer([("Daily current affairs", font("Poppins-Medium.ttf", 52), "white"),
                      ("in just 5 minutes", font("Poppins-Medium.ttf", 52), (255, 196, 120))])
INTRO_E = text_layer([("UPSC · State PSC · SSC · Banking · Railways", font("Poppins-Regular.ttf", 34), (200, 212, 245))])

SCENES = [  # start, end, screenshot, caption
    (3.2, 7.0, "01-10-today.png", caption("Today's exam news", "Picked and summarised every night")),
    (7.0, 10.6, "02-12-reader-1.png", caption("Short, clear notes", "Exam angle, photo & background timeline")),
    (10.6, 13.6, "03-14-reader-hindi.png", caption(None, "Switch language any time", hindi=True)),
    (13.6, 16.8, "04-17-quiz-answered.png", caption("Daily quiz", "5, 10 or 15 questions, with explanations")),
    (16.8, 20.2, "06-20-practice.png", caption("Revise smartly", "Mistakes deck · weekly tests · tables")),
]
PHONES = [phone(s[2]) for s in SCENES]

OUT_T = text_layer([("Exam Pulse", font("Poppins-Bold.ttf", 104), "white"),
                    ("Current Affairs", font("Poppins-Medium.ttf", 60), (255, 196, 120))])
OUT_F = text_layer([("Free for 10 days · No ads · No sign-up", font("Poppins-Medium.ttf", 40), "white")])
OUT_P = pill("Get it on Google Play")
OUT_D = text_layer([("Independent app by DhruvaX Technologies.", font("Poppins-Regular.ttf", 28), (170, 185, 230)),
                    ("Not affiliated with any government body.", font("Poppins-Regular.ttf", 28), (170, 185, 230))])


def put(frame, layer, cx, cy, alpha=1.0, scale=1.0):
    if alpha <= 0.003:
        return
    lay = layer
    if abs(scale - 1) > 0.002:
        lay = cv2.resize(layer, None, fx=scale, fy=scale, interpolation=cv2.INTER_LINEAR)
    h, w = lay.shape[:2]
    x0, y0 = int(round(cx - w / 2)), int(round(cy - h / 2))
    ax0, ay0 = max(0, x0), max(0, y0)
    ax1, ay1 = min(W, x0 + w), min(H, y0 + h)
    if ax1 <= ax0 or ay1 <= ay0:
        return
    src = lay[ay0 - y0:ay1 - y0, ax0 - x0:ax1 - x0]
    a = src[..., 3:4].astype(np.float32) * (alpha / 255.0)
    roi = frame[ay0:ay1, ax0:ax1]
    roi[:] = (src[..., :3] * a + roi * (1 - a)).astype(np.uint8)


def rings(frame, t, cx, cy, strength=1.0):
    for k in range(6):
        r = ((t * 110 + k * 160) % 960) + 40
        a = strength * 0.16 * (1 - r / 1000)
        if a <= 0: continue
        ov = frame.copy()
        cv2.circle(ov, (int(cx), int(cy)), int(r), (255, 255, 255), 3, cv2.LINE_AA)
        cv2.addWeighted(ov, a, frame, 1 - a, 0, frame)


def draw(t):
    fr = BG.copy()
    # ---- intro ----
    if t < 3.6:
        out = ease(ramp(t, 2.8, 3.4))
        fade = 1 - out
        rings(fr, t, W / 2, 760, fade)
        s = 0.55 + 0.45 * ease(ramp(t, 0.0, 0.7))
        put(fr, ICON_BIG, W / 2, 760 - 120 * out, fade * ease(ramp(t, 0, 0.35)), s)
        put(fr, INTRO_T, W / 2, 1090 - 120 * out + 40 * (1 - ease(ramp(t, 0.6, 1.1))), fade * ease(ramp(t, 0.6, 1.1)))
        put(fr, INTRO_S, W / 2, 1270 - 120 * out + 40 * (1 - ease(ramp(t, 1.1, 1.6))), fade * ease(ramp(t, 1.1, 1.6)))
        put(fr, INTRO_E, W / 2, 1460 - 120 * out, fade * ease(ramp(t, 1.6, 2.1)))
    # ---- app screens ----
    else:
        rings(fr, t, W / 2, 1150, 0.5)
    X = 0.45  # crossfade length
    for i, (a, b, _, cap) in enumerate(SCENES):
        if t < a - 0.05 or t > b + X:
            continue
        fin = ease(ramp(t, a, a + X))
        fout = 1 - ease(ramp(t, b, b + X)) if i < len(SCENES) - 1 else 1 - ease(ramp(t, b, b + 0.5))
        al = fin * fout
        zoom = 1.0 + 0.035 * ramp(t, a, b + X)
        dx = -160 * (1 - fout)
        put(fr, PHONES[i], W / 2 + 160 * (1 - fin) + dx, 1175 + 10 * math.sin(t * 1.6), al, zoom)
        cin = ease(ramp(t, a + X * 0.5, a + X)) if i else fin
        cout = 1 - ease(ramp(t, b, b + X * 0.5)) if i < len(SCENES) - 1 else fout
        put(fr, cap, W / 2, 420 + 30 * (1 - cin), cin * cout)
    # ---- outro ----
    if t >= 20.2:
        rings(fr, t, W / 2, 700, ease(ramp(t, 20.2, 20.8)))
        put(fr, ICON_MID, W / 2, 700, ease(ramp(t, 20.3, 20.8)), 0.7 + 0.3 * ease(ramp(t, 20.3, 20.9)))
        put(fr, OUT_T, W / 2, 1010 + 40 * (1 - ease(ramp(t, 20.6, 21.1))), ease(ramp(t, 20.6, 21.1)))
        put(fr, OUT_F, W / 2, 1200, ease(ramp(t, 21.0, 21.5)))
        p = 1 + 0.04 * math.sin(max(0, t - 21.8) * 5) * (t > 21.8)
        put(fr, OUT_P, W / 2, 1350, ease(ramp(t, 21.4, 21.9)), p)
        put(fr, OUT_D, W / 2, 1700, ease(ramp(t, 21.6, 22.2)))
        tail = ramp(t, DUR - 0.5, DUR)
        if tail > 0:
            fr = (fr * (1 - 0.85 * tail)).astype(np.uint8)
    return fr


def music(path):
    sr = 44100; n = int(sr * DUR); t = np.arange(n) / sr
    bpm = 100; beat = 60 / bpm; bar = beat * 4
    chords = [[261.6, 329.6, 392.0], [196.0, 246.9, 293.7], [220.0, 261.6, 329.6], [174.6, 220.0, 261.6]]
    out = np.zeros(n)
    for bi in range(int(DUR / bar) + 1):
        ch = chords[bi % 4]; s0 = int(bi * bar * sr); s1 = min(n, int((bi + 1) * bar * sr))
        if s0 >= n: break
        tt = t[s0:s1] - bi * bar
        env = np.minimum(1, tt / 0.25) * np.exp(-tt * 0.35)
        for f0 in ch:
            for h, amp in ((1, 1), (2, .35), (3, .15)):
                out[s0:s1] += 0.06 * amp * env * np.sin(2 * np.pi * f0 * h * tt)
        bass = ch[0] / 2
        out[s0:s1] += 0.12 * env * np.sin(2 * np.pi * bass * tt)
        # plucked arpeggio on eighths
        for k in range(8):
            a0 = s0 + int(k * beat / 2 * sr)
            if a0 >= s1: break
            f0 = ch[k % 3] * 2; L = min(int(0.3 * sr), n - a0); ta = np.arange(L) / sr
            out[a0:a0 + L] += 0.05 * np.exp(-ta * 9) * np.sin(2 * np.pi * f0 * ta)
    rng = np.random.default_rng(1)
    for k in range(int(DUR / beat)):
        s = int(k * beat * sr)
        if s >= n or k * beat < 3.0 and k % 2: pass
        L = min(int(0.35 * sr), n - s); tk = np.arange(L) / sr
        if L <= 0: break
        f = 50 + 80 * np.exp(-tk * 30)
        out[s:s + L] += 0.35 * np.exp(-tk * 9) * np.sin(2 * np.pi * np.cumsum(f) / sr)
        h0 = s + int(beat / 2 * sr); Lh = min(int(0.05 * sr), n - h0)
        if Lh > 0:
            out[h0:h0 + Lh] += 0.05 * np.exp(-np.arange(Lh) / sr * 80) * np.diff(rng.standard_normal(Lh + 1))
    fade = np.minimum(1, t / 1.0) * np.minimum(1, (DUR - t) / 1.5)
    out = np.tanh(out * fade * 1.4) * 0.8
    pcm = (out * 32767).astype(np.int16)
    with wave.open(path, "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(sr); w.writeframes(pcm.tobytes())


if __name__ == "__main__":
    if len(sys.argv) > 3 and sys.argv[3] == "stills":
        for ts in (1.8, 5.0, 8.5, 12.0, 15.0, 18.5, 22.8):
            Image.fromarray(draw(ts)).save(f"{OUT}/still_{ts:04.1f}.jpg", quality=88)
        sys.exit()
    music(f"{OUT}/music.wav")
    tmp = f"{OUT}/video_tmp.mp4"
    p = subprocess.Popen(["ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgb24",
                          "-s", f"{W}x{H}", "-r", str(FPS), "-i", "-", "-i", f"{OUT}/music.wav",
                          "-c:v", "libx264", "-preset", "veryfast", "-crf", "20", "-pix_fmt", "yuv420p",
                          "-c:a", "aac", "-b:a", "160k", "-shortest", "-movflags", "+faststart", tmp],
                         stdin=subprocess.PIPE)
    for i in range(int(DUR * FPS)):
        p.stdin.write(draw(i / FPS).tobytes())
    p.stdin.close()
    if p.wait() == 0:
        os.replace(tmp, f"{OUT}/ExamPulse-promo.mp4")
        print("ok")
