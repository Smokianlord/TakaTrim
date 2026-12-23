"""Draws the TakaTrim icon and writes every size the desktop and Android apps use.

A gold taka coin with a slice trimmed off its edge, on banknote-style engraving.
The taka sign is drawn as shapes, not text, so it never depends on an installed font.
Needs PySide6 and Pillow. Run: py build_icon.py
"""
import io
import math
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter
from PySide6.QtCore import QBuffer, QByteArray, QIODevice, QRectF, Qt
from PySide6.QtGui import QImage, QPainter
from PySide6.QtSvg import QSvgRenderer

ROOT = Path(__file__).resolve().parent
RES = ROOT / "TakaTrimMobile/app/src/main/res"

GRID = 108  # Android's adaptive-icon grid; launchers show roughly the middle 72.
UNIT = 16  # master pixels per grid unit
CX, CY, R = 52.5, 55.5, 26.5  # coin
CUT = 16.5  # distance from the coin's centre to the cut
ANGLE = math.radians(-42)  # the cut faces up and right
SLIDE = 4.2  # how far the slice has moved away

SIGN = "M37,35 C37,28 47,28 47,38 L47,61 C47,70 52,76.5 58,76.5 C68,76.5 74,70 74,63 C74,57 70,54.5 66,55.5"
BAR = "M34,45 L73,45"
BALL = "M59.5,57.3 a5.5,5.5 0 1,0 11,0 a5.5,5.5 0 1,0 -11,0"


def segment(radius: float, large: bool) -> str:
    """The coin without its slice (large) or the slice alone, both cut along one line."""
    half = math.acos(CUT / radius)
    points = [(CX + radius * math.cos(a), CY + radius * math.sin(a)) for a in (ANGLE - half, ANGLE + half)]
    (x1, y1), (x2, y2) = points
    flags = "1,0" if large else "0,1"
    return f"M{x1:.3f},{y1:.3f} A{radius},{radius} 0 {flags} {x2:.3f},{y2:.3f} Z"


def rosette(cx: float, cy: float, radius: float, swing: float, petals: int, turn: float) -> str:
    points = []
    for step in range(721):
        a = math.radians(step / 2)
        r = radius + swing * math.sin(petals * a + turn)
        points.append(f"{cx + r * math.cos(a):.2f},{cy + r * math.sin(a):.2f}")
    return "M" + " L".join(points) + " Z"


def render(body: str) -> Image.Image:
    size = GRID * UNIT
    data = f"""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {GRID} {GRID}"><defs>
<linearGradient id="page" gradientUnits="userSpaceOnUse" x1="18" y1="14" x2="92" y2="96">
<stop offset="0" stop-color="#FF3D8E"/><stop offset="0.45" stop-color="#C2126A"/><stop offset="1" stop-color="#4B0F63"/></linearGradient>
<radialGradient id="glow" gradientUnits="userSpaceOnUse" cx="40" cy="34" r="46">
<stop offset="0" stop-color="#FFB3D1" stop-opacity="0.55"/><stop offset="1" stop-color="#FFB3D1" stop-opacity="0"/></radialGradient>
<linearGradient id="rim" gradientUnits="userSpaceOnUse" x1="32" y1="32" x2="74" y2="80">
<stop offset="0" stop-color="#FFF6CF"/><stop offset="0.45" stop-color="#F7B733"/><stop offset="1" stop-color="#B8690F"/></linearGradient>
<linearGradient id="face" gradientUnits="userSpaceOnUse" x1="34" y1="34" x2="72" y2="78">
<stop offset="0" stop-color="#FFE48A"/><stop offset="0.55" stop-color="#FFC53D"/><stop offset="1" stop-color="#EE9A1E"/></linearGradient>
<linearGradient id="mint" gradientUnits="userSpaceOnUse" x1="56" y1="28" x2="82" y2="58">
<stop offset="0" stop-color="#D2FFE6"/><stop offset="0.5" stop-color="#6FE8AC"/><stop offset="1" stop-color="#1FB578"/></linearGradient>
</defs>{body}</svg>""".encode()
    image = QImage(size, size, QImage.Format_ARGB32_Premultiplied)
    image.fill(Qt.transparent)
    painter = QPainter(image)
    painter.setRenderHint(QPainter.Antialiasing)
    QSvgRenderer(QByteArray(data)).render(painter, QRectF(0, 0, size, size))
    painter.end()
    buffer = QBuffer()
    buffer.open(QIODevice.WriteOnly)
    image.save(buffer, "PNG")
    return Image.open(io.BytesIO(bytes(buffer.data()))).convert("RGBA")


def shadow(layer: Image.Image, blur: float, dy: float, opacity: float) -> Image.Image:
    alpha = layer.getchannel("A").point(lambda v: int(v * opacity))
    dark = Image.new("RGBA", layer.size, (45, 4, 40, 0))
    dark.putalpha(alpha)
    moved = Image.new("RGBA", layer.size)
    moved.paste(dark, (0, round(dy * UNIT)))
    return moved.filter(ImageFilter.GaussianBlur(blur * UNIT))


def sign(color: str, width: float, dx: float = 0, dy: float = 0) -> str:
    return (
        f'<g transform="translate({CX - 0.8 + dx},{CY + 0.4 + dy}) scale(0.60) translate(-54,-53)">'
        f'<g fill="none" stroke="{color}" stroke-width="{width}" stroke-linecap="round" stroke-linejoin="round">'
        f'<path d="{SIGN}"/><path d="{BAR}"/></g><path d="{BALL}" fill="{color}"/></g>'
    )


def background(engraved: bool) -> Image.Image:
    lines = ""
    if engraved:
        for i in range(16):
            path = rosette(CX, CY, 31 + i * 2.6, 3.2, 16, i * math.pi / 4)
            lines += f'<path d="{path}" fill="none" stroke="#FFFFFF" stroke-opacity="0.17" stroke-width="0.32"/>'
    whole = f'width="{GRID}" height="{GRID}"'
    return render(f'<rect {whole} fill="url(#page)"/>{lines}<rect {whole} fill="url(#glow)"/>')


def coin(bold: bool) -> Image.Image:
    # Coin edge ticks, kept off the slice.
    ticks = ""
    for i in range(72):
        a = math.radians(i * 5)
        if not bold and (R - 1.2) * math.cos(a - ANGLE) < CUT - 0.6:
            x, y = math.cos(a), math.sin(a)
            ticks += f"M{CX + x * (R - 2.1):.2f},{CY + y * (R - 2.1):.2f} L{CX + x * (R - 0.6):.2f},{CY + y * (R - 0.6):.2f} "
    body = render(
        f'<path d="{segment(R, True)}" fill="url(#rim)"/>'
        f'<path d="{ticks or "M0,0"}" stroke="#9A5208" stroke-opacity="0.45" stroke-width="0.5"/>'
        f'<path d="{segment(R - 2.8, True)}" fill="url(#face)" stroke="#B8690F" stroke-opacity="0.55" stroke-width="0.5"/>'
        + sign("#FFF3C4", 9 if bold else 8, 0.45, 0.55)
        + sign("#8E0B4C", 9 if bold else 8)
    )
    dx, dy = SLIDE * math.cos(ANGLE), SLIDE * math.sin(ANGLE)
    piece = render(
        f'<g transform="translate({dx:.3f},{dy:.3f})"><path d="{segment(R, False)}" fill="url(#mint)"/>'
        f'<path d="{segment(R - 2.8, False)}" fill="none" stroke="#0E7F52" stroke-opacity="0.35" stroke-width="0.5"/></g>'
    )
    result = Image.new("RGBA", body.size)
    for layer in (body, piece):
        result.alpha_composite(shadow(layer, 2.2, 2.4, 0.55))
        result.alpha_composite(shadow(layer, 0.5, 0.6, 0.35))
    result.alpha_composite(body)
    result.alpha_composite(piece)
    return result


def framed(size: int, shape: str) -> Image.Image:
    """The finished icon with its own rounded or circular edge."""
    small = size <= 32
    picture = background(engraved=not small)
    picture.alpha_composite(coin(bold=small))
    left, top, side = (20, 20, 68) if small else (18, 18, 72)
    picture = picture.crop(tuple(v * UNIT for v in (left, top, left + side, top + side)))
    mask = Image.new("L", picture.size)
    box = (0, 0, picture.width - 1, picture.height - 1)
    radius = picture.width // 2 if shape == "round" else round(picture.width * 0.235)
    ImageDraw.Draw(mask).rounded_rectangle(box, radius, fill=255)
    picture.putalpha(mask)
    return picture.resize((size, size), Image.LANCZOS)


MONOCHROME = f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by build_icon.py -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
""" + "\n".join(
    f"""    <path
        android:pathData="{path}"
        android:strokeColor="#FFFFFF"
        android:strokeWidth="7.5"
        android:strokeLineCap="round"
        android:strokeLineJoin="round" />"""
    for path in (SIGN, BAR)
) + f"""
    <path
        android:fillColor="#FFFFFF"
        android:pathData="{BALL}" />
</vector>
"""


def main() -> None:
    framed(1024, "square").save(ROOT / "app_icon_preview.png")
    sizes = [16, 20, 24, 32, 40, 48, 64, 128, 256]
    frames = [framed(s, "square") for s in sizes]
    frames[-1].save(ROOT / "app_icon.ico", sizes=[(s, s) for s in sizes], append_images=frames[:-1])

    (RES / "drawable/ic_launcher_monochrome.xml").write_text(MONOCHROME, "utf-8", newline="\n")
    back, front = background(engraved=True).convert("RGB"), coin(bold=False)
    for folder, scale in {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}.items():
        out = RES / f"mipmap-{folder}"
        legacy, layer = round(48 * scale), round(GRID * scale)
        framed(legacy, "square").save(out / "ic_launcher.webp", quality=92)
        framed(legacy, "round").save(out / "ic_launcher_round.webp", quality=92)
        back.resize((layer, layer), Image.LANCZOS).save(out / "ic_launcher_background.webp", quality=92)
        front.resize((layer, layer), Image.LANCZOS).save(out / "ic_launcher_foreground.webp", quality=92)


if __name__ == "__main__":
    sys.exit(main())
