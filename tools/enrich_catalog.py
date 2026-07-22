"""Consulta candidatos no Cosmos e preços na Cnova sem expor credenciais.

As respostas são deliberadamente mantidas em cache ignorado pelo Git. Nenhum
GTIN é aprovado automaticamente.

Uso:
    python tools/enrich_catalog.py cosmos
    python tools/enrich_catalog.py cnova
"""

import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
REVIEW = ROOT / "data" / "catalog" / "catalog_review.json"
APPROVED = ROOT / "data" / "catalog" / "catalog_approved.json"


def load_local_env():
    path = ROOT / ".env"
    if not path.exists():
        return
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        name, value = line.split("=", 1)
        os.environ.setdefault(name.strip(), value.strip())


def request_json(url, headers):
    request = urllib.request.Request(url, headers=headers, method="GET")
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            return response.status, json.loads(response.read().decode("utf-8"))
    except urllib.error.HTTPError as error:
        body = error.read().decode("utf-8", errors="replace")
        raise RuntimeError("HTTP {} em {}: {}".format(error.code, url, body[:500]))


def cosmos():
    token = os.environ.get("COSMOS_TOKEN", "")
    agent = os.environ.get("COSMOS_USER_AGENT", "")
    if not token or not agent:
        raise SystemExit("Preencha COSMOS_TOKEN e COSMOS_USER_AGENT no arquivo .env")
    items = json.loads(REVIEW.read_text(encoding="utf-8"))
    approved_ranks = set()
    if APPROVED.exists():
        approved_ranks = {
            int(item["rank"])
            for item in json.loads(APPROVED.read_text(encoding="utf-8"))
        }
    # Produtos ambíguos também são pesquisados, mas nunca aprovados
    # automaticamente. Hortifruti sem GTIN de fabricante e produtos já
    # aprovados ficam de fora para preservar a cota diária da API.
    items = [
        item for item in items
        if item["status"] != "codigo_interno_ou_plu"
        and int(item["rank"]) not in approved_ranks
    ]
    output = ROOT / "data" / "catalog" / "cosmos_responses"
    output.mkdir(parents=True, exist_ok=True)
    max_queries = int(os.environ.get("COSMOS_MAX_QUERIES", "25"))
    headers = {
        "Accept": "application/json",
        "Content-Type": "application/json",
        "User-Agent": agent,
        "X-Cosmos-Token": token,
    }
    queried = 0
    skipped = 0
    for item in items:
        target = output / ("{:02d}.json".format(item["rank"]))
        if target.exists():
            print("Cosmos cache", item["categoria"], "->", target.name)
            skipped += 1
            continue
        if queried >= max_queries:
            continue
        query = urllib.parse.quote(item["consulta_sugerida"])
        url = "https://api.cosmos.bluesoft.com.br/products?query=" + query
        try:
            status, payload = request_json(url, headers)
        except RuntimeError as error:
            if str(error).startswith("HTTP 429 "):
                print("Cosmos: cota diária atingida; consulta interrompida sem perder o cache.")
                break
            raise
        target.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        print("Cosmos", status, item["categoria"], "->", target.name)
        queried += 1
        time.sleep(0.25)
    remaining = len(items) - skipped - queried
    print("Resumo Cosmos: consultados={}, cache={}, pendentes={}".format(queried, skipped, remaining))


def cnova():
    api_key = os.environ.get("CNOVA_API_KEY", "")
    if not api_key:
        raise SystemExit("Preencha CNOVA_API_KEY no arquivo .env")
    if not APPROVED.exists():
        raise SystemExit("Crie data/catalog/catalog_approved.json após confirmar os GTINs")
    items = json.loads(APPROVED.read_text(encoding="utf-8"))
    output = ROOT / "data" / "catalog" / "cnova_responses"
    output.mkdir(parents=True, exist_ok=True)
    headers = {"Accept": "application/json", "X-API-Key": api_key}
    max_queries = int(os.environ.get("CNOVA_MAX_QUERIES", "50"))
    queried = 0
    skipped = 0
    unavailable = 0
    for item in items:
        gtin = str(item["gtin"]).strip()
        target = output / (gtin + ".json")
        if target.exists():
            print("Cnova cache", item["categoria"], "->", target.name)
            skipped += 1
            continue
        if queried >= max_queries:
            break
        url = "https://datamarket.cnovatech.com.br/api/v1/market/products/ean/" + urllib.parse.quote(gtin)
        try:
            status, payload = request_json(url, headers)
        except RuntimeError as error:
            if str(error).startswith("HTTP 404 "):
                print("Cnova sem produto", item["categoria"], gtin)
                unavailable += 1
                queried += 1
                continue
            if str(error).startswith("HTTP 429 "):
                print("Cnova: cota atingida; consulta interrompida sem perder o cache.")
                break
            raise
        target.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        print("Cnova", status, item["categoria"], "->", target.name)
        queried += 1
        time.sleep(0.25)
    remaining = len(items) - skipped - queried
    print("Resumo Cnova: consultados={}, cache={}, sem_produto={}, pendentes={}".format(
        queried, skipped, unavailable, remaining
    ))


def main():
    load_local_env()
    if len(sys.argv) != 2 or sys.argv[1] not in {"cosmos", "cnova"}:
        raise SystemExit("Uso: python tools/enrich_catalog.py [cosmos|cnova]")
    cosmos() if sys.argv[1] == "cosmos" else cnova()


if __name__ == "__main__":
    main()
