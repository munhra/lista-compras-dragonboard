"""Gera uma imagem Code 128 para disparar o backup na DragonBoard."""

from pathlib import Path

from PIL import Image, ImageDraw, ImageFont
from reportlab.graphics.barcode import code128


ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "output" / "barcodes" / "comando_backup_900000000006.png"
VALUE = "900000000006"


def main():
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)

    # O ReportLab calcula a sequência Code 128; o Pillow desenha o PNG para
    # evitar a dependência nativa opcional do renderPM/rlPyCairo.
    barcode = code128.Code128(VALUE)
    barcode.validate()
    barcode.encode()
    pattern = barcode.decompose()

    narrow = 4
    quiet = narrow * 12
    bars_height = 180
    text_height = 48
    pattern_width = sum((ord(char.lower()) - ord("a") + 1) * narrow for char in pattern)
    image = Image.new("RGB", (quiet * 2 + pattern_width, bars_height + text_height), "white")
    draw = ImageDraw.Draw(image)

    x = quiet
    for char in pattern:
        width = (ord(char.lower()) - ord("a") + 1) * narrow
        if char.isupper():
            draw.rectangle((x, 0, x + width - 1, bars_height - 1), fill="black")
        x += width

    font = ImageFont.load_default(size=24)
    text_box = draw.textbbox((0, 0), VALUE, font=font)
    text_width = text_box[2] - text_box[0]
    draw.text(((image.width - text_width) / 2, bars_height + 8), VALUE, fill="black", font=font)
    image.save(OUTPUT, format="PNG", dpi=(150, 150))
    print(OUTPUT)


if __name__ == "__main__":
    main()
