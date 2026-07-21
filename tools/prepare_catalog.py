"""Prepara todos os itens do CSV para enriquecimento, sem inventar GTINs.

Uso:
    python tools/prepare_catalog.py
"""

import csv
import json
import re
import unicodedata
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
INPUT = ROOT / "data" / "input" / "itens_compra.csv"
OUTPUT = ROOT / "data" / "catalog" / "catalog_review.json"

NO_MANUFACTURER_GTIN = {"salada", "cebola", "alho"}

# Campos insuficientes para selecionar uma única variante com segurança.
DETAILS_REQUIRED = {
    "pão": "A embalagem informada é 500 g; o cadastro Cosmos encontrado para Seven Boys tradicional é 450 g.",
    "café": "Confirmar se a embalagem é a vácuo ou almofada.",
    "frutas": "Confirmar se é pacote fechado Seninha com GTIN ou produto pesado pela loja.",
    "ovo": "Confirmar tipo/tamanho dos ovos (brancos, vermelhos, grandes etc.).",
    "azeite": "Confirmar a linha exata do Azeite Andorinha.",
    "amaciante": "Informar fragrância/variante.",
    "limpador multiuso": "Informar fragrância/variante do Veja.",
    "água sanitária": "Confirmar a variante exata da Cândida.",
    "pasta de dente": "Informar a linha/variante do creme dental Colgate.",
    "carne": "Produto de peso variável; pode usar etiqueta da loja em vez de GTIN fixo.",
    "papel higiênico": "Informar linha, metragem e tipo de folha.",
    "desinfetante": "Informar fragrância/variante do Veja.",
    "sabão em pó": "Informar a variante do Brilhante.",
    "feijão": "Informar o tipo (carioca, preto etc.).",
    "desodorante": "Confirmar a variante comercial exata do Dove Men+Care.",
    "arroz": "Informar o tipo/linha do Tio João.",
    "detergente": "Informar fragrância/variante do Ypê.",
    "bucha de louça": "Confirmar a linha/modelo da esponja Bombril.",
    "sabonete": "Informar a variante do Protex.",
    "sal": "Informar o tipo (refinado, marinho etc.).",
}

TEXT_CORRECTIONS = {
    "áccol": "Álcool",
    "ácool": "Álcool",
    "papael toalha snob": "Papel Toalha Snob",
    "açucar": "Açúcar",
    "café em capsula": "Café em cápsula",
    "espresso 10 capsulas": "Espresso 10 cápsulas",
}


def key(value):
    normalized = unicodedata.normalize("NFKD", value.strip().lower())
    return "".join(char for char in normalized if not unicodedata.combining(char))


def clean(value):
    value = re.sub(r"\s+", " ", (value or "").strip())
    value = value.replace("P‚ de alface", "Pé de alface")
    return TEXT_CORRECTIONS.get(value.lower(), value)


def main():
    raw = INPUT.read_bytes()
    try:
        text = raw.decode("utf-8-sig")
    except UnicodeDecodeError:
        text = raw.decode("cp1252")
    rows = list(csv.DictReader(text.splitlines(), delimiter=";"))

    selected = list(rows)
    selected.sort(key=lambda row: int(row["frequencia_listas_unicas"]), reverse=True)

    review = []
    for rank, row in enumerate(selected, start=1):
        category = clean(row["categoria"])
        category_key = key(category)
        if category_key in NO_MANUFACTURER_GTIN:
            status = "codigo_interno_ou_plu"
            issue = "Hortifruti sem marca/embalagem industrial; não atribuir GTIN automaticamente."
        else:
            detail_key = next((name for name in DETAILS_REQUIRED if key(name) == category_key), None)
            status = "requer_detalhe" if detail_key else "pronto_para_busca"
            issue = DETAILS_REQUIRED.get(detail_key, "")

        product = clean(row["produto"])
        brand = clean(row["marca"])
        package = clean(row["embalagem"])
        review.append({
            "rank": rank,
            "categoria": category,
            "produto": product,
            "marca": brand,
            "embalagem": package,
            "frequencia_listas_unicas": int(row["frequencia_listas_unicas"]),
            "confianca": clean(row.get("confianca", "")),
            "consulta_sugerida": " ".join(part for part in (product, brand, package) if part),
            "status": status,
            "pendencia": issue,
            "gtin_aprovado": None,
        })

    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT.write_text(json.dumps(review, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("Itens no CSV:", len(rows))
    print("Itens preparados:", len(review))
    for status in sorted({item["status"] for item in review}):
        print(status + ":", sum(item["status"] == status for item in review))
    print(OUTPUT)


if __name__ == "__main__":
    main()
