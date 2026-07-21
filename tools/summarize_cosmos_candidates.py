"""Classifica respostas do Cosmos para revisão humana; não aprova GTINs."""

import json
import re
import unicodedata
from difflib import SequenceMatcher
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
REVIEW = ROOT / "data" / "catalog" / "catalog_review.json"
RESPONSES = ROOT / "data" / "catalog" / "cosmos_responses"
OUTPUT_JSON = ROOT / "data" / "catalog" / "cosmos_candidates.json"
OUTPUT_MD = ROOT / "data" / "catalog" / "cosmos_candidates.md"
STOP = {"de", "da", "do", "com", "em", "e", "pacote", "garrafa", "caixa", "embalagem"}


def normalize(value):
    value = unicodedata.normalize("NFKD", str(value or "").lower())
    value = "".join(char for char in value if not unicodedata.combining(char))
    return re.sub(r"[^a-z0-9]+", " ", value).strip()


def tokens(value):
    return {token for token in normalize(value).split() if token not in STOP and len(token) > 1}


def score(item, candidate):
    description = normalize(candidate.get("description", ""))
    wanted_product = normalize(item["produto"])
    wanted_brand = normalize(item["marca"])
    wanted_package = normalize(item["embalagem"])
    wanted_tokens = tokens(" ".join((wanted_product, wanted_brand, wanted_package)))
    found_tokens = tokens(description)
    overlap = len(wanted_tokens & found_tokens) / max(1, len(wanted_tokens))
    similarity = SequenceMatcher(None, normalize(item["consulta_sugerida"]), description).ratio()
    brand_bonus = 0.35 if wanted_brand and wanted_brand in description else 0.0
    numeric = set(re.findall(r"\d+(?:[.,]\d+)?", wanted_package))
    numeric_bonus = 0.15 if numeric and all(number.replace(",", ".") in description.replace(",", ".") for number in numeric) else 0.0
    return round(overlap * 0.5 + similarity * 0.25 + brand_bonus + numeric_bonus, 4)


def main():
    items = {item["rank"]: item for item in json.loads(REVIEW.read_text(encoding="utf-8"))}
    summary = []
    for rank, item in sorted(items.items()):
        if item["status"] == "codigo_interno_ou_plu":
            continue
        path = RESPONSES / ("{:02d}.json".format(rank))
        if not path.exists():
            summary.append({"rank": rank, "categoria": item["categoria"], "status": "consulta_pendente", "candidatos": []})
            continue
        payload = json.loads(path.read_text(encoding="utf-8"))
        candidates = []
        for product in payload.get("products", []):
            gtin = str(product.get("gtin", ""))
            candidates.append({
                "gtin": gtin,
                "descricao_cosmos": product.get("description", ""),
                "score_local": score(item, product),
                "url_cosmos": "https://api.cosmos.bluesoft.com.br/produtos/{}".format(gtin),
            })
        candidates.sort(key=lambda candidate: candidate["score_local"], reverse=True)
        summary.append({
            "rank": rank,
            "categoria": item["categoria"],
            "preferencia": item["consulta_sugerida"],
            "status": "sem_resultado" if not candidates else "revisar_candidatos",
            "candidatos": candidates[:5],
        })

    OUTPUT_JSON.write_text(json.dumps(summary, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    lines = ["# Candidatos do Bluesoft Cosmos", "", "Nenhum GTIN abaixo está aprovado. Confirme descrição e embalagem no link do Cosmos.", ""]
    for item in summary:
        lines.extend(["## {:02d}. {}".format(item["rank"], item["categoria"]), "", "Preferência: `{}`".format(item.get("preferencia", "")), ""])
        if not item["candidatos"]:
            lines.extend(["Status: **{}**".format(item["status"]), ""])
            continue
        lines.extend(["| Candidato | GTIN | Descrição Cosmos |", "|---:|---|---|"])
        for index, candidate in enumerate(item["candidatos"], start=1):
            lines.append("| {} | [{}]({}) | {} |".format(index, candidate["gtin"], candidate["url_cosmos"], candidate["descricao_cosmos"].replace("|", "/")))
        lines.append("")
    OUTPUT_MD.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print("Produtos resumidos:", len(summary))
    print("Com candidatos:", sum(bool(item["candidatos"]) for item in summary))
    print("Sem resultado:", sum(item["status"] == "sem_resultado" for item in summary))
    print("Pendentes de consulta:", sum(item["status"] == "consulta_pendente" for item in summary))
    print(OUTPUT_MD)


if __name__ == "__main__":
    main()
