"""Gera uma folha A4 com todo o catálogo e os comandos do leitor HID."""

import json
import unicodedata
from pathlib import Path

from reportlab.graphics.barcode import code128
from reportlab.lib.colors import HexColor, black, white
from reportlab.lib.pagesizes import A4
from reportlab.pdfbase.pdfmetrics import stringWidth
from reportlab.pdfgen.canvas import Canvas


ROOT = Path(__file__).resolve().parents[1]
APPROVED = ROOT / "data" / "catalog" / "catalog_approved.json"
INTERNAL = ROOT / "data" / "catalog" / "catalog_internal.json"
OUTPUT = ROOT / "output" / "pdf" / "codigos_barras_catalogo_completo.pdf"

COMMANDS = [
    ("Limpar carrinho", "900000000001"),
    ("Desfazer ultimo item", "900000000002"),
    ("Finalizar compra", "900000000003"),
    ("Pagina acima", "900000000004"),
    ("Pagina abaixo", "900000000005"),
    ("Backup em nuvem", "900000000006"),
]
MAX_PRINTED_ITEMS = 50


def ascii_text(value):
    normalized = unicodedata.normalize("NFKD", str(value))
    return "".join(char for char in normalized if not unicodedata.combining(char))


def fit_text(text, font, size, max_width):
    text = ascii_text(text)
    if stringWidth(text, font, size) <= max_width:
        return text
    suffix = "..."
    while text and stringWidth(text + suffix, font, size) > max_width:
        text = text[:-1]
    return text.rstrip() + suffix


def load_items():
    approved = json.loads(APPROVED.read_text(encoding="utf-8"))
    internal = json.loads(INTERNAL.read_text(encoding="utf-8"))
    items = []
    for item in approved:
        name = "{} {}".format(item["produto"], item.get("marca", "")).strip()
        rank = int(item["rank"])
        items.append((rank, "ITEM", name, "SHOP:{:03d}".format(rank)))
    for item in internal:
        name = "{} {}".format(item["produto"], item.get("marca", "")).strip()
        rank = int(item["rank"])
        items.append((rank, "ITEM", name, "SHOP:{:03d}".format(rank)))
    items.sort(key=lambda row: row[0])
    ranks = [row[0] for row in items]
    if len(items) > MAX_PRINTED_ITEMS:
        raise SystemExit("O catálogo impresso aceita no máximo 50 itens")
    if len(ranks) != len(set(ranks)) or any(not 1 <= rank <= 50 for rank in ranks):
        raise SystemExit("Os ranks devem ser únicos e estar entre 1 e 50")
    for offset, (name, value) in enumerate(COMMANDS, start=100):
        items.append((offset, "COMANDO", name, value))
    return items


def draw_label(pdf, x, y, width, height, kind, name, value):
    colors = {
        "ITEM": HexColor("#236B35"),
        "COMANDO": HexColor("#A04422"),
    }
    pdf.setStrokeColor(HexColor("#C9D1C9"))
    pdf.setFillColor(white)
    pdf.roundRect(x, y, width, height, 3, stroke=1, fill=1)

    pdf.setFillColor(colors[kind])
    pdf.roundRect(x + 4, y + height - 14, 35, 10, 2, stroke=0, fill=1)
    pdf.setFillColor(white)
    pdf.setFont("Helvetica-Bold", 5.5)
    pdf.drawCentredString(x + 21.5, y + height - 11, kind)

    pdf.setFillColor(black)
    pdf.setFont("Helvetica-Bold", 6.5)
    pdf.drawString(x + 42, y + height - 11, fit_text(name, "Helvetica-Bold", 6.5, width - 46))

    barcode = code128.Code128(value, barHeight=25, barWidth=0.62, humanReadable=False)
    scale = min(1.0, (width - 8) / barcode.width)
    pdf.saveState()
    pdf.translate(x + (width - barcode.width * scale) / 2, y + 17)
    pdf.scale(scale, 1)
    barcode.drawOn(pdf, 0, 0)
    pdf.restoreState()

    pdf.setFont("Helvetica-Bold", 7)
    pdf.drawCentredString(x + width / 2, y + 7, value)


def main():
    items = load_items()
    columns = 4
    rows = 11 if len(items) <= 44 else 14
    if len(items) > columns * rows:
        raise SystemExit("O catálogo não cabe em uma única folha A4")

    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    pdf = Canvas(str(OUTPUT), pagesize=A4)
    page_w, page_h = A4
    pdf.setTitle("Códigos de barras - Catálogo completo")

    pdf.setFillColor(HexColor("#17351B"))
    pdf.setFont("Helvetica-Bold", 14)
    pdf.drawString(18, page_h - 22, "Lista de Compras - Catalogo completo")
    pdf.setFillColor(HexColor("#526052"))
    pdf.setFont("Helvetica", 7)
    pdf.drawRightString(page_w - 18, page_h - 20, "{} codigos - Code 128 - imprimir em 100%".format(len(items)))

    left, right, bottom, top = 18, 18, 18, page_h - 32
    gap_x, gap_y = 3, 3
    label_w = (page_w - left - right - gap_x * (columns - 1)) / columns
    label_h = (top - bottom - gap_y * (rows - 1)) / rows

    for index, (_, kind, name, value) in enumerate(items):
        row, column = divmod(index, columns)
        x = left + column * (label_w + gap_x)
        y = top - (row + 1) * label_h - row * gap_y
        draw_label(pdf, x, y, label_w, label_h, kind, name, value)

    pdf.save()
    print("Itens:", len(items))
    print(OUTPUT)


if __name__ == "__main__":
    main()
