#!/usr/bin/env python3
"""Builds the VYRO icon, banner, splash and wordmark images from assets/brand/vyro_logo_original.jpeg. Needs Pillow 12.1+."""
from pathlib import Path
from PIL import Image, ImageChops, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "app/src/main/res"
BACKGROUND = (8, 7, 12)
THEMES = ("arctic_blue", "emerald", "rose_gold", "copper", "graphite")


def load_mark():
    """The logo without its near-black background."""
    source = Image.open(ROOT / "assets/brand/vyro_logo_original.jpeg").convert("RGB")
    r, g, b = source.split()
    brightest = ImageChops.lighter(ImageChops.lighter(r, g), b)
    alpha = brightest.point(lambda v: max(0, min(255, round((v - 30) * 255 / 190))))
    pixels = []
    for (red, green, blue), a in zip(source.get_flattened_data(), alpha.get_flattened_data()):
        k = a / 255 or 1
        pixels.append(tuple(max(0, min(255, round((c - bg * (1 - k)) / k)))
                            for c, bg in zip((red, green, blue), BACKGROUND)) + (a,))
    mark = Image.new("RGBA", source.size)
    mark.putdata(pixels)
    return mark.crop(alpha.getbbox())


def fit(image, width=None, height=None):
    scale = width / image.width if width else height / image.height
    return image.resize((round(image.width * scale), round(image.height * scale)), Image.LANCZOS)


def centered(size, art, background):
    canvas = Image.new("RGBA", size, background)
    canvas.alpha_composite(art, ((size[0] - art.width) // 2, (size[1] - art.height) // 2))
    return canvas


def lockup(mark, height):
    """Logo with the name next to it."""
    font = ImageFont.truetype(str(RES / "font/dm_sans_variable.ttf"), round(height * 0.78))
    font.set_variation_by_axes([14, 800])
    logo = fit(mark, height=height)
    left, top, right, bottom = font.getbbox("VYRO")
    gap = round(height * 0.24)
    image = Image.new("RGBA", (logo.width + gap + right - left, height))
    image.alpha_composite(logo)
    ImageDraw.Draw(image).text((logo.width + gap - left, (height - (bottom - top)) // 2 - top), "VYRO", font=font, fill="white")
    return image


def save(image, path):
    image.save(RES / path, **({"lossless": True} if path.endswith("webp") else {"optimize": True}))


def main():
    mark = load_mark()
    solid = BACKGROUND + (255,)
    clear = (0, 0, 0, 0)

    icon = centered((1080, 1080), fit(mark, width=700), solid).convert("RGB")
    save(icon, "drawable/ic_launcher.png")
    save(icon, "drawable-nodpi/app_logo_mark.png")
    for density, px in {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}.items():
        for name in ("ic_launcher", *(f"ic_launcher_{t}" for t in THEMES)):
            save(icon.resize((px, px), Image.LANCZOS), f"mipmap-{density}/{name}.png")

    banner = centered((1920, 1080), lockup(mark, 380), solid).convert("RGB")
    save(banner, "drawable-nodpi/tv_banner.png")
    save(banner.resize((1280, 720), Image.LANCZOS), "drawable/tv_banner.png")
    for name in ("banner", *(f"banner_{t}" for t in THEMES)):
        save(banner.resize((320, 180), Image.LANCZOS), f"mipmap-xhdpi/{name}.png")

    splash = centered((770, 770), fit(mark, width=400), clear)
    for name in ("ic_splash_logo", *(f"ic_splash_logo_{t}" for t in THEMES)):
        save(splash, f"drawable-nodpi/{name}.webp")

    wordmark = centered((1085, 344), fit(lockup(mark, 344), width=1085), clear)
    for name in ("", "_gold", "_jade", "_rose_gold", "_arctic_blue", "_graphite"):
        save(wordmark, f"drawable-nodpi/app_logo_wordmark{name}.png")


if __name__ == "__main__":
    main()
