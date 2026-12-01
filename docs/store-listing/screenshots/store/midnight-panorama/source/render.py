#!/usr/bin/env python3
"""Renders the "midnight-panorama" Play Store panels from the app captures.

Usage (from the repository root):
    python3 -I docs/store-listing/screenshots/store/midnight-panorama/source/render.py

Reads ../../../app/{en-US,zh-TW}/*.png (raw captures from capture.sh), draws one shared panorama background,
and writes 1080 x 2400 panels to ../en-US/ and ../zh-TW/. The panorama is saved here as midnight-panorama.png.
Captures are scaled down whole, never cropped or edited, so each panel shows the real screen.
"""
import math
import random
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

HERE = Path(__file__).resolve().parent
STYLE = HERE.parent
APP = STYLE.parent.parent / "app"
W, H = 1080, 2400
FONT_BOLD = "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc"
FONT_REGULAR = "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"
TC = 3  # "Noto Sans CJK TC" face index; it also covers Latin text, so both locales match.

# Brand colors from ui/theme/Theme.kt (dark primary and secondary) plus a deep base.
BASE_TOP = (10, 20, 30)
BASE_BOTTOM = (16, 28, 38)
TEAL = (159, 210, 203)
VIOLET = (207, 189, 254)
INK = (244, 247, 246)
MUTED = (190, 205, 203)

PANELS = [
    ("01-dashboard.png", {
        "en-US": ("AT A GLANCE", "Every AI plan in one place", "Claude Code, Codex, Gemini, and Grok limits with reset countdowns."),
        "zh-TW": ("一目了然", "所有 AI 方案，一次掌握", "Claude Code、Codex、Gemini 與 Grok 的用量限制與重置倒數"),
    }),
    ("02-history.png", {
        "en-US": ("USAGE HISTORY", "See how your usage moves", "Charts from 30 minutes to 30 days, exportable as images."),
        "zh-TW": ("用量記錄", "看懂用量的變化", "30 分鐘至 30 天的用量圖表，還能匯出成圖片"),
    }),
    ("03-card-settings.png", {
        "en-US": ("PER PROVIDER", "Make each card yours", "Pick a color, refresh interval, and alerts for every provider."),
        "zh-TW": ("各服務設定", "每張卡片，隨你設定", "為每個服務選擇顏色、更新頻率與通知"),
    }),
    ("04-settings.png", {
        "en-US": ("SETTINGS", "Remaining or used, your way", "Theme, language, date format, and background refresh."),
        "zh-TW": ("設定", "剩餘或已使用，任你選", "主題、語言、日期格式與背景更新，一次調整"),
    }),
    ("05-widget-settings.png", {
        "en-US": ("HOME-SCREEN WIDGET", "Usage on your home screen", "Text or progress bars, showing the providers you choose."),
        "zh-TW": ("主畫面小工具", "用量直接放上主畫面", "以文字或進度條，顯示你選擇的服務"),
    }),
    ("06-dark-theme.png", {
        "en-US": ("PRIVATE BY DESIGN", "No ads. No tracking.", "Connects only to your providers. Tokens stay encrypted on your phone."),
        "zh-TW": ("隱私優先", "無廣告，無追蹤", "只連線到你登入的服務，權杖加密保存在手機中"),
    }),
]


def font(path, size):
    return ImageFont.truetype(path, size, index=TC)


def panorama():
    """One wide background spanning every panel, so the set reads as a continuous strip in the store."""
    width = W * len(PANELS)
    base = Image.new("RGB", (width, H))
    draw = ImageDraw.Draw(base)
    for y in range(H):
        t = y / (H - 1)
        draw.line([(0, y), (width, y)], fill=tuple(round(a + (b - a) * t) for a, b in zip(BASE_TOP, BASE_BOTTOM)))
    glow = Image.new("RGB", (width, H), (0, 0, 0))
    gd = ImageDraw.Draw(glow)
    # A slow wave of teal and violet light running across all panels.
    for i in range(len(PANELS) * 2 + 1):
        cx = i * W / 2
        cy = H * (0.62 + 0.16 * math.sin(i * 1.3))
        r = 620 + 120 * math.cos(i * 0.9)
        color = TEAL if i % 2 == 0 else VIOLET
        gd.ellipse([cx - r, cy - r, cx + r, cy + r], fill=tuple(round(c * 0.7) for c in color))
    glow = glow.filter(ImageFilter.GaussianBlur(260))
    out = ImageChops.add(base, glow)
    # Faint usage-meter lines as texture, echoing the app's progress bars.
    tex = ImageDraw.Draw(out, "RGBA")
    rng = random.Random(941)
    for _ in range(36):
        x = rng.randrange(0, width)
        y = rng.randrange(int(H * 0.25), H)
        length = rng.randrange(120, 420)
        tex.rounded_rectangle([x, y, x + length, y + 10], radius=5, fill=(*TEAL, 12))
        tex.rounded_rectangle([x, y, x + int(length * rng.uniform(0.2, 0.9)), y + 10], radius=5, fill=(*TEAL, 20))
    return out


def wrap(draw, text, fnt, max_width, cjk):
    """Greedy wrap: by word for English, by character (keeping punctuation off line starts) for Chinese."""
    units = list(text) if cjk else text.split(" ")
    joiner = "" if cjk else " "
    lines, line = [], ""
    for unit in units:
        trial = (line + joiner + unit) if line else unit
        if draw.textlength(trial, font=fnt) <= max_width or not line:
            line = trial
        elif cjk and unit in "，、。：；）」":
            line = trial
        else:
            lines.append(line)
            line = unit
    lines.append(line)
    return lines


def framed(capture, width):
    """The capture scaled to [width], with rounded corners, a thin bezel, and a soft shadow."""
    scale = width / capture.width
    shot = capture.convert("RGB").resize((width, round(capture.height * scale)), Image.LANCZOS)
    radius, bezel = 56, 14
    fw, fh = shot.width + bezel * 2, shot.height + bezel * 2
    frame = Image.new("RGBA", (fw + 160, fh + 160), (0, 0, 0, 0))
    shadow = Image.new("L", frame.size, 0)
    ImageDraw.Draw(shadow).rounded_rectangle([80, 100, 80 + fw, 100 + fh], radius=radius + bezel, fill=150)
    shadow = shadow.filter(ImageFilter.GaussianBlur(40))
    frame.paste((0, 0, 0, 255), (0, 0), shadow)
    body = Image.new("RGBA", (fw, fh), (0, 0, 0, 0))
    ImageDraw.Draw(body).rounded_rectangle([0, 0, fw - 1, fh - 1], radius=radius + bezel, fill=(28, 32, 36, 255), outline=(70, 82, 86, 255), width=3)
    mask = Image.new("L", shot.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, shot.width - 1, shot.height - 1], radius=radius, fill=255)
    body.paste(shot, (bezel, bezel), mask)
    frame.alpha_composite(body, (80, 80))
    return frame


def panel(background, index, capture, eyebrow, title, subtitle, cjk):
    img = background.crop((index * W, 0, (index + 1) * W, H)).convert("RGBA")
    draw = ImageDraw.Draw(img)
    margin = 96
    y = 150
    eyebrow_font = font(FONT_BOLD, 34)
    draw.text((margin, y), f"{index + 1:02d}  ·  {eyebrow}", font=eyebrow_font, fill=TEAL)
    y += 78
    title_font = font(FONT_BOLD, 84 if cjk else 80)
    for line in wrap(draw, title, title_font, W - margin * 2, cjk):
        draw.text((margin, y), line, font=title_font, fill=INK)
        y += 112 if cjk else 104
    y += 34
    sub_font = font(FONT_REGULAR, 42)
    for line in wrap(draw, subtitle, sub_font, W - margin * 2, cjk):
        draw.text((margin, y), line, font=sub_font, fill=MUTED)
        y += 62
    phone = framed(capture, 740)
    top = max(y + 30, 640)
    if top + phone.height - 160 > H - 40:  # keep the whole device on the panel
        phone = framed(capture, round(740 * (H - 40 - top) / (phone.height - 160)))
    img.alpha_composite(phone, ((W - phone.width) // 2, top - 80))
    return img.convert("RGB")


def main():
    background = panorama()
    background.save(HERE / "midnight-panorama.png", optimize=True)
    for locale in ("en-US", "zh-TW"):
        out_dir = STYLE / locale
        out_dir.mkdir(parents=True, exist_ok=True)
        for index, (name, copy) in enumerate(PANELS):
            capture = Image.open(APP / locale / name)
            eyebrow, title, subtitle = copy[locale]
            result = panel(background, index, capture, eyebrow, title, subtitle, cjk=locale == "zh-TW")
            assert result.size == (W, H)
            result.save(out_dir / name, optimize=True)
            print(f"OK  {locale}/{name}")


if __name__ == "__main__":
    main()
