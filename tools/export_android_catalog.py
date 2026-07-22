"""Exporta os catálogos revisados para o asset SQLite do aplicativo."""

import json
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
APPROVED = ROOT / "data" / "catalog" / "catalog_approved.json"
INTERNAL = ROOT / "data" / "catalog" / "catalog_internal.json"
PRICES = ROOT / "data" / "catalog" / "catalog_prices.json"
IMAGES = ROOT / "data" / "catalog" / "catalog_images.json"
OUTPUT = ROOT / "app" / "src" / "main" / "assets" / "catalog.json"


def display_name(item):
    parts = [item.get("produto", ""), item.get("marca", ""), item.get("embalagem", "")]
    return " - ".join(part.strip() for part in parts if part and part.strip())


def main():
    approved = json.loads(APPROVED.read_text(encoding="utf-8"))
    internal = json.loads(INTERNAL.read_text(encoding="utf-8"))
    price_by_gtin = {}
    if PRICES.exists():
        price_by_gtin = {
            str(item["gtin"]): int(item["price_cents"])
            for item in json.loads(PRICES.read_text(encoding="utf-8"))
        }
    image_by_gtin = {}
    if IMAGES.exists():
        image_by_gtin = {
            str(item["gtin"]): item
            for item in json.loads(IMAGES.read_text(encoding="utf-8"))
        }
    products = [
        dict({
            "rank": int(item["rank"]),
            "barcode": str(item["gtin"]),
            "name": display_name(item),
            "price_cents": price_by_gtin.get(str(item["gtin"]), 0),
        }, **{
            "image_path": image_by_gtin.get(str(item["gtin"]), {}).get("image_path"),
            "image_source": image_by_gtin.get(str(item["gtin"]), {}).get("image_source"),
            "image_source_url": image_by_gtin.get(str(item["gtin"]), {}).get("image_source_url"),
            "image_updated_at": image_by_gtin.get(str(item["gtin"]), {}).get("image_updated_at"),
        })
        for item in approved
    ]
    products.extend(
        {
            "rank": int(item["rank"]),
            "barcode": item["codigo_interno"],
            "name": display_name(item),
            "price_cents": 0,
            "image_path": None,
            "image_source": None,
            "image_source_url": None,
            "image_updated_at": None,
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
