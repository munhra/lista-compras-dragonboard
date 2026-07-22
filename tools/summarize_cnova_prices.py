"""Consolida a mediana nacional da Cnova como preço inicial do catálogo."""

import json
from decimal import Decimal, ROUND_HALF_UP
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
APPROVED = ROOT / "data" / "catalog" / "catalog_approved.json"
RESPONSES = ROOT / "data" / "catalog" / "cnova_responses"
OUTPUT = ROOT / "data" / "catalog" / "catalog_prices.json"


def to_cents(value):
    return int((Decimal(str(value)) * 100).quantize(Decimal("1"), rounding=ROUND_HALF_UP))


def main():
    approved = json.loads(APPROVED.read_text(encoding="utf-8"))
    prices = []
    for item in sorted(approved, key=lambda row: int(row["rank"])):
        gtin = str(item["gtin"])
        response_path = RESPONSES / (gtin + ".json")
        record = {
            "rank": int(item["rank"]),
            "categoria": item["categoria"],
            "gtin": gtin,
            "price_cents": 0,
            "criterio": "sem_resultado_cnova",
            "lojas": 0,
            "atualizado_em": None,
        }
        if response_path.exists():
            response = json.loads(response_path.read_text(encoding="utf-8"))
            median = response.get("summary", {}).get("median_price")
            stores = response.get("stores", [])
            dates = sorted(
                (store.get("updated_date") for store in stores if store.get("updated_date")),
                reverse=True,
            )
            if median is not None and Decimal(str(median)) > 0:
                record.update({
                    "price_cents": to_cents(median),
                    "criterio": "mediana_nacional_cnova",
                    "lojas": int(response.get("summary", {}).get("stores", 0)),
                    "atualizado_em": dates[0] if dates else None,
                })
        prices.append(record)

    OUTPUT.write_text(json.dumps(prices, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("Com preço:", sum(item["price_cents"] > 0 for item in prices))
    print("Sem preço:", sum(item["price_cents"] == 0 for item in prices))
    print(OUTPUT)


if __name__ == "__main__":
    main()
