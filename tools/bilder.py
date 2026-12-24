#!/usr/bin/env python3
"""Bilder für README und Website aus den App-Screenshots (Beispieldaten) erzeugen.

  ./gradlew testGithubDebugUnitTest --tests '*LandingShots' --rerun
  ATMEO_LANG=en ./gradlew testGithubDebugUnitTest --tests '*LandingShots' --rerun
  python3 tools/bilder.py      # braucht Pillow
"""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "docs/img"
FONT = ROOT / "app/src/main/res/font"
PHONES = {"1_heute": "heute", "2_plan": "plan", "3_schlaf": "schlaf", "4_fortschritt": "fortschritt", "5_saison": "saison", "6_einheit": "rad",
          "10_ernaehrung": "ernaehrung", "14_schwimmen": "schwimmen", "17_lauf": "laufen", "18_vergleich": "vergleich", "20_alle_einheiten": "einheiten", "19_anpassen": "anpassen",
          "23_tagebuch": "tagebuch", "24_tagesring": "tagesring"}
TABLETS = {"21_tablet_heute": "tablet_heute", "22_tablet_einheit": "tablet_rad"}
BLUE, GREEN, ORANGE = (63, 193, 232), (30, 214, 122), (255, 138, 61)
TEXT = {
    "de": ("Dein Triathlon-Training", "auf einen Blick", "Android · kostenlos · Deutsch und Englisch"),
    "en": ("Your triathlon training", "at a glance", "Android · free · English and German"),
}


def shots(lang):
    return ROOT / "app/build" / ("landing_en" if lang == "en" else "landing")


def font(size, weight="bold"):
    return ImageFont.truetype(str(FONT / f"barlow_condensed_{weight}.ttf"), size)


def device(path, width, radius, border):
    """Screenshot im schlichten Geräte-Rahmen."""
    im = Image.open(path).convert("RGB")
    im = im.resize((width, round(im.height * width / im.width)), Image.LANCZOS)
    w, h = im.width + 2 * border, im.height + 2 * border
    s = 4
    def mask(size, r):
        m = Image.new("L", (size[0] * s, size[1] * s), 0)
        ImageDraw.Draw(m).rounded_rectangle((0, 0, size[0] * s - 1, size[1] * s - 1), r * s, fill=255)
        return m.resize(size, Image.LANCZOS)
    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    out.paste((44, 48, 56), (0, 0), mask((w, h), radius + border))
    out.paste(im, (border, border), mask(im.size, radius))
    return out


def put(canvas, item, pos, blur=50, alpha=190):
    pad = blur * 3
    sh = Image.new("RGBA", (item.width + 2 * pad, item.height + 2 * pad), (0, 0, 0, 0))
    sh.paste((0, 0, 0, alpha), (pad, pad + 24), item.getchannel("A"))
    sh = sh.filter(ImageFilter.GaussianBlur(blur))
    canvas.alpha_composite(crop(sh, canvas, pos[0] - pad, pos[1] - pad), (max(0, pos[0] - pad), max(0, pos[1] - pad)))
    canvas.alpha_composite(crop(item, canvas, *pos), (max(0, pos[0]), max(0, pos[1])))


def crop(item, canvas, x, y):
    return item.crop((max(0, -x), max(0, -y), min(item.width, canvas.width - x), min(item.height, canvas.height - y)))


def logo(size):
    """Das App-Zeichen: Dreieck aus Schwimmen, Rad und Laufen mit Puls (Maße wie ic_launcher_foreground.xml)."""
    s = size * 4 / 50
    im = Image.new("RGBA", (size * 4, size * 4), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    def p(x, y): return ((x - 29) * s, (y - 23) * s)
    def line(pts, color, w):
        pts = [p(*q) for q in pts]
        d.line(pts, fill=color, width=round(w * s), joint="curve")
        r = w * s / 2
        for x, y in pts: d.ellipse((x - r, y - r, x + r, y + r), fill=color)
    line([(54, 28.38), (75.12, 66.66)], GREEN, 5)
    line([(75.12, 66.66), (32.88, 66.66)], ORANGE, 5)
    line([(32.88, 66.66), (54, 28.38)], BLUE, 5)
    line([(38.16, 53.46), (47.4, 53.46), (50.7, 46.86), (55.32, 60.06), (58.62, 50.82), (69.84, 50.82)], (255, 255, 255), 3.4)
    return im.resize((size, size), Image.LANCZOS)


def hero(lang):
    """Breites Kopfbild: links Name und Satz, rechts Tablet, davor zwei Handys."""
    w, h = 2400, 1200
    im = Image.new("RGBA", (w, h), (9, 11, 14, 255))
    d = shots(lang)
    put(im, device(d / "21_tablet_heute.png", 1500, 34, 14), (1010, 130))
    put(im, device(d / "3_schlaf.png", 440, 44, 11), (1880, 330))
    put(im, device(d / "6_einheit.png", 440, 44, 11), (1360, 330))
    # nach links ausblenden, damit der Text ruhig steht
    fade = Image.new("L", (w, 1), 0)
    for x in range(w): fade.putpixel((x, 0), 255 if x < 960 else max(0, 255 - round((x - 960) * 255 / 260)))
    im.paste((9, 11, 14, 255), (0, 0), fade.resize((w, h)))
    draw = ImageDraw.Draw(im)
    x = 120
    im.alpha_composite(logo(230), (x - 14, 190))
    draw.text((x - 6, 420), "atmeo", font=font(250), fill=(255, 255, 255))
    a, b, c = TEXT[lang]
    draw.text((x, 730), a, font=font(84, "semibold"), fill=(231, 234, 239))
    draw.text((x, 822), b, font=font(84, "semibold"), fill=(231, 234, 239))
    draw.text((x, 960), c, font=font(44, "semibold"), fill=(143, 150, 161))
    return im.convert("RGB")


def main():
    for lang in ("de", "en"):
        out = OUT / lang
        out.mkdir(parents=True, exist_ok=True)
        for src, name in {**PHONES, **TABLETS}.items():
            im = Image.open(shots(lang) / f"{src}.png").convert("RGB")
            width = 720 if src in PHONES else 1800
            im.resize((width, round(im.height * width / im.width)), Image.LANCZOS).save(out / f"{name}.webp", quality=86, method=6)
        im = hero(lang)
        im.save(out / "hero.webp", quality=88, method=6)
        im.resize((1280, 640), Image.LANCZOS).save(out / "vorschau.png", optimize=True)
        if lang == "de":  # Banner im Store-Format 1024 × 500
            im.resize((1024, 512), Image.LANCZOS).crop((0, 6, 1024, 506)).save(ROOT / "screenshots/store/feature_graphic.png", optimize=True)
    logo(512).save(OUT / "logo.png", optimize=True)


if __name__ == "__main__":
    main()
