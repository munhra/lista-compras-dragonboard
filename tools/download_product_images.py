"""Baixa e normaliza imagens dos produtos para uso offline no APK."""

import io
import json
import urllib.parse
import urllib.request
from datetime import date
from pathlib import Path

from PIL import Image, ImageOps


ROOT = Path(__file__).resolve().parents[1]
APPROVED = ROOT / "data" / "catalog" / "catalog_approved.json"
CNOVA = ROOT / "data" / "catalog" / "cnova_responses"
COSMOS = ROOT / "data" / "catalog" / "cosmos_responses"
OUTPUT = ROOT / "app" / "src" / "main" / "assets" / "product_images"
MANIFEST = ROOT / "data" / "catalog" / "catalog_images.json"
MAX_DOWNLOAD_BYTES = 5 * 1024 * 1024
IMAGE_SIZE = (400, 400)


def find_sources(item):
    gtin = str(item["gtin"])
    sources = []
    cnova_path = CNOVA / (gtin + ".json")
    if cnova_path.exists():
        response = json.loads(cnova_path.read_text(encoding="utf-8"))
        if response.get("image"):
            sources.append(("CNOVA", response["image"]))
        for store in response.get("stores", []):
            if store.get("image"):
                sources.append(("CNOVA_LOJA", store["image"]))

    cosmos_path = COSMOS / ("{:02d}.json".format(int(item["rank"])))
    if cosmos_path.exists():
        response = json.loads(cosmos_path.read_text(encoding="utf-8"))
        for product in response.get("products", []):
            if str(product.get("gtin", "")) == gtin and product.get("thumbnail"):
                sources.append(("COSMOS", product["thumbnail"]))
    unique = []
    seen = set()
    for source, url in sources:
        if url not in seen:
            unique.append((source, url))
            seen.add(url)
    return unique


def download(url):
    url = urllib.parse.quote(url, safe=":/?&=%#[]@!$'()*+,;")
    request = urllib.request.Request(
        url,
        headers={"User-Agent": "ListaComprasDragonBoard/1.0", "Accept": "image/*"},
    )
    with urllib.request.urlopen(request, timeout=30) as response:
        content_length = response.headers.get("Content-Length")
        if content_length and int(content_length) > MAX_DOWNLOAD_BYTES:
            raise ValueError("imagem maior que 5 MB")
        data = response.read(MAX_DOWNLOAD_BYTES + 1)
        if len(data) > MAX_DOWNLOAD_BYTES:
            raise ValueError("imagem maior que 5 MB")
        return data


def normalize(data, target):
    with Image.open(io.BytesIO(data)) as source:
        source = ImageOps.exif_transpose(source).convert("RGB")
        source.thumbnail(IMAGE_SIZE, Image.Resampling.LANCZOS)
        canvas = Image.new("RGB", IMAGE_SIZE, "white")
        x = (IMAGE_SIZE[0] - source.width) // 2
        y = (IMAGE_SIZE[1] - source.height) // 2
        canvas.paste(source, (x, y))
        canvas.save(target, "JPEG", quality=82, optimize=True, progressive=False)


def main():
    OUTPUT.mkdir(parents=True, exist_ok=True)
    approved = json.loads(APPROVED.read_text(encoding="utf-8"))
    previous = {}
    if MANIFEST.exists():
        previous = {
            str(item["gtin"]): item
            for item in json.loads(MANIFEST.read_text(encoding="utf-8"))
        }
    records = []
    for item in sorted(approved, key=lambda row: int(row["rank"])):
        gtin = str(item["gtin"])
        sources = find_sources(item)
        record = {
            "rank": int(item["rank"]),
            "gtin": gtin,
            "image_path": None,
            "image_source": None,
            "image_source_url": None,
            "image_updated_at": None,
        }
        target = OUTPUT / (gtin + ".jpg")
        old = previous.get(gtin, {})
        if target.exists() and target.stat().st_size > 0:
            record.update({
                "image_path": "product_images/" + target.name,
                "image_source": old.get("image_source"),
                "image_source_url": old.get("image_source_url"),
                "image_updated_at": old.get("image_updated_at") or date.today().isoformat(),
            })
            print("Cache", gtin)
        elif sources:
            for source, url in sources:
                try:
                    normalize(download(url), target)
                    record.update({
                        "image_path": "product_images/" + target.name,
                        "image_source": source,
                        "image_source_url": url,
                        "image_updated_at": date.today().isoformat(),
                    })
                    print("Imagem", gtin, "<-", source)
                    break
                except Exception as error:
                    print("Tentativa falhou", gtin, source, type(error).__name__, str(error)[:80])
        else:
            print("Sem imagem", gtin)
        records.append(record)

    MANIFEST.write_text(json.dumps(records, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print("Com imagem:", sum(bool(item["image_path"]) for item in records))
    print("Sem imagem:", sum(not item["image_path"] for item in records))
    print(MANIFEST)


if __name__ == "__main__":
    main()
