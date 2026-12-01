#!/usr/bin/env python3
"""Generate the Google Play app icon and feature graphic offline."""

from pathlib import Path
import subprocess
import tempfile

from PIL import Image, ImageDraw, ImageFilter, ImageFont


SOURCE_DIR = Path(__file__).resolve().parent
STORE_DIR = SOURCE_DIR.parent
REPO_ROOT = STORE_DIR.parent.parent
SVG_PATH = SOURCE_DIR / "launcher-icon.svg"
CAPTURE_PATH = STORE_DIR / "screenshots/app/en-US/06-dark-theme.png"
CAPTURE_ZH_TW_PATH = STORE_DIR / "screenshots/app/zh-TW/06-dark-theme.png"
APP_ICON_PATH = STORE_DIR / "app-icon.png"
FEATURE_PATH = STORE_DIR / "feature-graphic.png"
FEATURE_ZH_TW_PATH = STORE_DIR / "feature-graphic.zh-TW.png"

FONT_BOLD = "/usr/share/fonts/truetype/noto/NotoSans-Bold.ttf"
FONT_REGULAR = "/usr/share/fonts/truetype/noto/NotoSans-Regular.ttf"
FONT_CJK_BOLD = "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc"
FONT_CJK_REGULAR = "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"

BG = (21, 19, 31)
TEXT = (250, 249, 255)
MUTED = (205, 199, 219)
PURPLE = (169, 134, 232)
TEAL = (86, 213, 201)
BLUE = (114, 167, 255)
CORAL = (255, 149, 111)


def render_svg(size: int, output: Path) -> None:
    """Rasterize SVG through ImageMagick at the requested high resolution."""
    subprocess.run(
        ["magick", "-background", "none", "-density", "768", str(SVG_PATH),
         "-resize", f"{size}x{size}!", f"PNG32:{output}"],
        check=True,
    )


def rounded_mask(size: tuple[int, int], radius: int) -> Image.Image:
    mask = Image.new("L", size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, size[0] - 1, size[1] - 1), radius, fill=255)
    return mask


def launcher_visible_region(high_res: Image.Image, size: int) -> Image.Image:
    """Crop the adaptive icon's visible 72 dp from its 108 dp canvas."""
    bleed = high_res.width / 6
    visible = high_res.crop((bleed, bleed, high_res.width - bleed, high_res.height - bleed))
    return visible.resize((size, size), Image.Resampling.LANCZOS)


def make_app_icon(high_res: Image.Image) -> None:
    icon = launcher_visible_region(high_res, 512).convert("RGBA")
    icon.save(APP_ICON_PATH, optimize=True)


def make_feature_graphic(high_res: Image.Image) -> None:
    scale = 2
    canvas = Image.new("RGB", (1024 * scale, 500 * scale), BG)
    draw = ImageDraw.Draw(canvas)

    # Subtle branded atmosphere, kept well behind the legible foreground.
    glow = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse((-180, -300, 680, 560), fill=PURPLE + (68,))
    gd.ellipse((1260, -160, 2200, 760), fill=TEAL + (44,))
    glow = glow.filter(ImageFilter.GaussianBlur(150))
    canvas = Image.alpha_composite(canvas.convert("RGBA"), glow)
    draw = ImageDraw.Draw(canvas)

    # A small four-color rule ties the layout to the gauge segments.
    rule_y = 80
    x = 120
    for color, width in ((CORAL, 58), (PURPLE, 74), (TEAL, 88), (BLUE, 66)):
        draw.rounded_rectangle((x, rule_y, x + width, rule_y + 10), radius=5, fill=color + (255,))
        x += width + 10

    mark = launcher_visible_region(high_res, 216)
    mark_mask = rounded_mask(mark.size, round(mark.width * 0.24))
    canvas.paste(mark, (88, 108), mark_mask)

    title_font = ImageFont.truetype(FONT_BOLD, 76)
    tagline_font = ImageFont.truetype(FONT_REGULAR, 37)
    draw.text((326, 126), "AI Usage", font=title_font, fill=TEXT + (255,))
    draw.text((326, 207), "Monitor", font=title_font, fill=TEXT + (255,))
    draw.text((120, 354), "Claude Code, Codex, Gemini & Grok", font=tagline_font, fill=MUTED + (255,))
    draw.text((120, 404), "usage limits at a glance", font=tagline_font, fill=MUTED + (255,))

    # Use the real fictional dark-theme capture without changing its pixels;
    # only scale and crop it to the phone screen's visible bounds.
    phone_w, phone_h = 466, 940
    phone_x, phone_y = 1510, 66
    shadow = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow)
    sd.rounded_rectangle((phone_x - 22, phone_y + 16, phone_x + phone_w + 22,
                          phone_y + phone_h + 38), radius=74, fill=(0, 0, 0, 150))
    shadow = shadow.filter(ImageFilter.GaussianBlur(28))
    canvas = Image.alpha_composite(canvas, shadow)
    draw = ImageDraw.Draw(canvas)
    draw.rounded_rectangle((phone_x - 14, phone_y - 14, phone_x + phone_w + 14,
                            phone_y + phone_h + 14), radius=68,
                           fill=(9, 9, 14, 255), outline=(80, 75, 94, 255), width=4)

    capture = Image.open(CAPTURE_PATH).convert("RGB")
    resized_h = round(capture.height * phone_w / capture.width)
    capture = capture.resize((phone_w, resized_h), Image.Resampling.LANCZOS)
    capture = capture.crop((0, 0, phone_w, phone_h))
    screen_mask = rounded_mask((phone_w, phone_h), 54)
    canvas.paste(capture, (phone_x, phone_y), screen_mask)

    # Downsample once for crisp type and smooth geometry, then remove alpha.
    canvas = canvas.convert("RGB").resize((1024, 500), Image.Resampling.LANCZOS)
    canvas.save(FEATURE_PATH, optimize=True)


def make_zh_tw_feature_graphic(high_res: Image.Image) -> None:
    scale = 2
    canvas = Image.new("RGB", (1024 * scale, 500 * scale), BG)
    draw = ImageDraw.Draw(canvas)

    glow = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse((-180, -300, 680, 560), fill=PURPLE + (68,))
    gd.ellipse((1260, -160, 2200, 760), fill=TEAL + (44,))
    glow = glow.filter(ImageFilter.GaussianBlur(150))
    canvas = Image.alpha_composite(canvas.convert("RGBA"), glow)
    draw = ImageDraw.Draw(canvas)

    rule_y = 80
    x = 120
    for color, width in ((CORAL, 58), (PURPLE, 74), (TEAL, 88), (BLUE, 66)):
        draw.rounded_rectangle((x, rule_y, x + width, rule_y + 10), radius=5, fill=color + (255,))
        x += width + 10

    mark = launcher_visible_region(high_res, 216)
    mark_mask = rounded_mask(mark.size, round(mark.width * 0.24))
    canvas.paste(mark, (88, 108), mark_mask)

    title_font = ImageFont.truetype(FONT_CJK_BOLD, 76, index=3)
    tagline_font = ImageFont.truetype(FONT_CJK_REGULAR, 37, index=3)
    draw.text((326, 126), "AI 用量監控", font=title_font, fill=TEXT + (255,))
    draw.text((120, 354), "一眼掌握 Claude Code、Codex、", font=tagline_font, fill=MUTED + (255,))
    draw.text((120, 404), "Gemini 與 Grok 的用量限制", font=tagline_font, fill=MUTED + (255,))

    phone_w, phone_h = 466, 940
    phone_x, phone_y = 1510, 66
    shadow = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow)
    sd.rounded_rectangle((phone_x - 22, phone_y + 16, phone_x + phone_w + 22,
                          phone_y + phone_h + 38), radius=74, fill=(0, 0, 0, 150))
    shadow = shadow.filter(ImageFilter.GaussianBlur(28))
    canvas = Image.alpha_composite(canvas, shadow)
    draw = ImageDraw.Draw(canvas)
    draw.rounded_rectangle((phone_x - 14, phone_y - 14, phone_x + phone_w + 14,
                            phone_y + phone_h + 14), radius=68,
                           fill=(9, 9, 14, 255), outline=(80, 75, 94, 255), width=4)

    capture = Image.open(CAPTURE_ZH_TW_PATH).convert("RGB")
    resized_h = round(capture.height * phone_w / capture.width)
    capture = capture.resize((phone_w, resized_h), Image.Resampling.LANCZOS)
    capture = capture.crop((0, 0, phone_w, phone_h))
    screen_mask = rounded_mask((phone_w, phone_h), 54)
    canvas.paste(capture, (phone_x, phone_y), screen_mask)

    canvas = canvas.convert("RGB").resize((1024, 500), Image.Resampling.LANCZOS)
    canvas.save(FEATURE_ZH_TW_PATH, optimize=True)


def main() -> None:
    with tempfile.TemporaryDirectory(prefix="ai-usage-graphics-") as temp_dir:
        high_res_path = Path(temp_dir) / "launcher-2048.png"
        render_svg(2048, high_res_path)
        high_res = Image.open(high_res_path).convert("RGBA")
        make_app_icon(high_res)
        make_feature_graphic(high_res)
        make_zh_tw_feature_graphic(high_res)


if __name__ == "__main__":
    main()
