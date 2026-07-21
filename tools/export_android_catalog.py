"""Exporta os catálogos revisados para o asset SQLite do aplicativo."""

import json
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
APPROVED = ROOT / "data" / "catalog" / "catalog_approved.json"
INTERNAL = ROOT / "data" / "catalog" / "catalog_internal.json"
OUTPUT = ROOT / "app" / "src" / "main" / "assets" / "catalog.json"


def display_name(item):
    parts = [item.get("produto", ""), item.get("marca", ""), item.get("embalagem", "")]
    return " - ".join(part.strip() for part in parts if part and part.strip())


def main():
    approved = json.loads(APPROVED.read_text(encoding="utf-8"))
    internal = json.loads(INTERNAL.read_text(encoding="utf-8"))
    products = [
        {
            "rank": int(item["rank"]),
            "barcode": str(item["gtin"]),
            "name": display_name(item),
            "price_cents": 0,
        }
        for item in approved
    ]
    products.extend(
        {
            "rank": int(item["rank"]),
            "barcode": item["codigo_interno"],
            "name": display_name(item),
            "price_cents": 0,
        }
        for item in internal
    )
    products.sort(key=lambda product: product["rank"])
    barcodes = [product["barcode"] for product in products]
    if len(barcodes) != len(set(barcodes)):
        raise SystemExit("Existem códigos duplicados no catálogo")
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT.write_text(json.dumps(products, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("Produtos exportados:", len(products))
    print(OUTPUT)


if __name__ == "__main__":
    main()
