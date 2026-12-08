#!/usr/bin/env python3
#
# Filename: make-android-icon.py
# Created on: December 8, 2026
# Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
#
# Makes the adaptive launcher icon of the Android app from the icon of the desktop app (desktopApp/icons/mind.png):
# the brain, without the frame of the desktop icon, centred in the safe zone of the foreground layer, over the dark
# background of the same icon. Needs Pillow. Run from the repository root: python3 scripts/make-android-icon.py
# With --preview DIR it also writes how the icon looks in a circle and in a rounded square.

import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageMath

SOURCE = Path("desktopApp/icons/mind.png")
RES = Path("androidApp/src/main/res")

# The foreground layer is 108 dp; launchers show the 72 dp in the middle and keep only a 66 dp circle for sure.
LAYER_DP = 108
BRAIN_DP = 56
DENSITIES = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}

# Inside the frame of the desktop icon (512 px): the area of the brain and its glow.
INNER = (48, 48, 464, 464)


def background_color(icon):
    """The dark colour behind the brain, read inside the frame."""
    return icon.getpixel((256, 470))[:3]


def brain(icon, color):
    """The brain and its glow on a transparent canvas: how far each pixel is from the background colour."""
    inner = icon.crop(INNER)
    plain = Image.new("RGBA", inner.size, color + (255,))
    distance = ImageChops.difference(inner.convert("RGB"), plain.convert("RGB")).convert("L")
    alpha = distance.point(lambda v: min(255, v * 4))
    # The edge of the crop fades out, so nothing of the frame is left.
    fade = Image.new("L", inner.size, 0)
    margin = 12
    ImageDraw.Draw(fade).rectangle((margin, margin, inner.width - margin, inner.height - margin), fill=255)
    fade = fade.filter(ImageFilter.GaussianBlur(margin / 2))
    alpha = ImageChops.multiply(alpha, fade)
    # Each colour is undone from the background, so the brain over that background looks as it did.
    bands = [
        ImageMath.lambda_eval(
            lambda v, bg=bg: v["convert"](bg + (v["c"] - bg) * 255 / v["max"](v["a"], 1), "L"),
            c=channel.convert("F"),
            a=alpha.convert("F"),
        )
        for channel, bg in zip(inner.convert("RGB").split(), color)
    ]
    cut = Image.merge("RGBA", (*bands, alpha))
    return cut.crop(alpha.point(lambda v: 255 if v > 24 else 0).getbbox())


def foreground(cut, size):
    """The foreground layer of [size] px: the brain [BRAIN_DP] wide, centred."""
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    width = round(size * BRAIN_DP / LAYER_DP)
    height = round(cut.height * width / cut.width)
    scaled = cut.resize((width, height), Image.LANCZOS)
    layer.alpha_composite(scaled, ((size - width) // 2, (size - height) // 2))
    return layer


def write_resources(cut, color):
    for name, scale in DENSITIES.items():
        folder = RES / f"mipmap-{name}"
        folder.mkdir(parents=True, exist_ok=True)
        foreground(cut, round(LAYER_DP * scale)).save(folder / "ic_launcher_foreground.png", optimize=True)
    values = RES / "values"
    values.mkdir(parents=True, exist_ok=True)
    hex_color = "#{:02X}{:02X}{:02X}".format(*color)
    (values / "ic_launcher_background.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        "<!-- Made by scripts/make-android-icon.py: the background of the desktop icon. -->\n"
        f'<resources>\n    <color name="ic_launcher_background">{hex_color}</color>\n</resources>\n'
    )


def preview(cut, color, out):
    """The icon as launchers mask it: a circle and a rounded square, 432 px."""
    out.mkdir(parents=True, exist_ok=True)
    size = 432
    full = Image.new("RGBA", (size, size), color + (255,))
    full.alpha_composite(foreground(cut, size))
    # The launcher shows the middle 72 of the 108 dp.
    visible = full.crop((size // 6, size // 6, size - size // 6, size - size // 6))
    for shape in ("circle", "square"):
        mask = Image.new("L", visible.size, 0)
        draw = ImageDraw.Draw(mask)
        if shape == "circle":
            draw.ellipse((0, 0, visible.width - 1, visible.height - 1), fill=255)
        else:
            draw.rounded_rectangle((0, 0, visible.width - 1, visible.height - 1), radius=visible.width // 5, fill=255)
        shown = Image.new("RGBA", visible.size, (0, 0, 0, 0))
        shown.paste(visible, (0, 0), mask)
        shown.save(out / f"icon-{shape}.png")


def main():
    icon = Image.open(SOURCE).convert("RGBA")
    color = background_color(icon)
    cut = brain(icon, color)
    write_resources(cut, color)
    if len(sys.argv) == 3 and sys.argv[1] == "--preview":
        preview(cut, color, Path(sys.argv[2]))


if __name__ == "__main__":
    main()
