from pathlib import Path

from reportlab.graphics.barcode import code128
from reportlab.lib.colors import HexColor, black
from reportlab.lib.pagesizes import A4
from reportlab.pdfgen.canvas import Canvas


ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "output" / "pdf" / "codigos_barras_teste.pdf"

ITEMS = [
    ("PRODUTO", "Arroz 5 kg", "7891000100103"),
    ("PRODUTO", "Feijao 1 kg", "7891910000197"),
    ("PRODUTO", "Cafe 500 g", "7894900011517"),
    ("COMANDO", "Limpar carrinho", "900000000001"),
    ("COMANDO", "Desfazer ultimo item", "900000000002"),
    ("COMANDO", "Finalizar compra", "900000000003"),
    ("COMANDO", "Pagina acima", "900000000004"),
    ("COMANDO", "Pagina abaixo", "900000000005"),
    ("COMANDO", "Backup em nuvem", "900000000006"),
    ("INTERNO", "Alcatra Maturatta Friboi", "INT:ALCATRA"),
    ("INTERNO", "Alface - 1 pe", "INT:ALFACE"),
    ("INTERNO", "Cebola", "INT:CEBOLA"),
    ("INTERNO", "Alho", "INT:ALHO"),
]


def draw_label(pdf, x, y, width, height, kind, name, value):
    pdf.setStrokeColor(HexColor("#C9D4C9"))
    pdf.setFillColor(HexColor("#F8FAF8"))
    pdf.roundRect(x, y, width, height, 8, stroke=1, fill=1)

    accent_colors = {
        "PRODUTO": HexColor("#1B5E20"),
        "COMANDO": HexColor("#9A3412"),
        "INTERNO": HexColor("#1E4E8C"),
    }
    accent = accent_colors[kind]
    pdf.setFillColor(accent)
    pdf.roundRect(x + 12, y + height - 34, 74, 20, 5, stroke=0, fill=1)
    pdf.setFillColor(HexColor("#FFFFFF"))
    pdf.setFont("Helvetica-Bold", 8)
    pdf.drawCentredString(x + 49, y + height - 27, kind)

    pdf.setFillColor(black)
    pdf.setFont("Helvetica-Bold", 14)
    pdf.drawString(x + 98, y + height - 29, name)

    barcode = code128.Code128(value, barHeight=42, barWidth=1.15, humanReadable=True)
    barcode_x = x + (width - barcode.width) / 2
    barcode.drawOn(pdf, barcode_x, y + 22)


def main():
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    pdf = Canvas(str(OUTPUT), pagesize=A4)
    page_w, page_h = A4
    pdf.setTitle("Codigos de barras de teste - Lista de Compras")

    margin_x, gap_x = 36, 16
    top, bottom, gap_y = page_h - 82, 36, 14
    label_w = (page_w - 2 * margin_x - gap_x) / 2
    label_h = (top - bottom - 2 * gap_y) / 3

    for index, item in enumerate(ITEMS):
        page_index = index % 6
        if page_index == 0:
            if index:
                pdf.showPage()
            pdf.setFillColor(HexColor("#17351B"))
            pdf.setFont("Helvetica-Bold", 20)
            pdf.drawString(36, page_h - 42, "Codigos de barras - Lista de Compras")
            pdf.setFillColor(HexColor("#526052"))
            pdf.setFont("Helvetica", 10)
            pdf.drawString(36, page_h - 58, "DragonBoard 410c - Code 128 - configure o leitor para enviar Enter/CR")
        row, col = divmod(page_index, 2)
        x = margin_x + col * (label_w + gap_x)
        y = top - (row + 1) * label_h - row * gap_y
        draw_label(pdf, x, y, label_w, label_h, *item)

    pdf.setFillColor(HexColor("#526052"))
    pdf.setFont("Helvetica", 8)
    pdf.drawRightString(page_w - 36, 18, "Imprimir em tamanho real (100%), sem ajustar a pagina")
    pdf.save()
    print(OUTPUT)


if __name__ == "__main__":
    main()
