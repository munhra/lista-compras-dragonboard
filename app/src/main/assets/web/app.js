(function () {
    "use strict";

    var totalValue = document.getElementById("totalValue");
    var itemCount = document.getElementById("itemCount");
    var openedAt = document.getElementById("openedAt");
    var itemList = document.getElementById("itemList");
    var emptyState = document.getElementById("emptyState");
    var lastUpdate = document.getElementById("lastUpdate");
    var connection = document.querySelector(".connection");
    var connectionText = document.getElementById("connectionText");
    var qrImage = document.getElementById("qrImage");
    var cameraButton = document.getElementById("cameraButton");
    var nfceUrlForm = document.getElementById("nfceUrlForm");
    var nfceUrl = document.getElementById("nfceUrl");
    var nfceStatus = document.getElementById("nfceStatus");

    function money(cents) {
        return (cents / 100).toLocaleString("pt-BR", {
            style: "currency", currency: "BRL"
        });
    }

    function dateTime(milliseconds) {
        return new Date(milliseconds).toLocaleString("pt-BR", {
            day: "2-digit", month: "short", hour: "2-digit", minute: "2-digit"
        });
    }

    function initials(name) {
        var words = name.trim().split(/\s+/);
        return (words[0].charAt(0) +
            (words.length > 1 ? words[1].charAt(0) : "")).toUpperCase();
    }

    function itemElement(item) {
        var row = document.createElement("li");
        row.className = "item";

        var mark = document.createElement("div");
        mark.className = "item-mark";
        var fallback = document.createElement("span");
        fallback.textContent = initials(item.name);
        mark.appendChild(fallback);
        if (item.imageUrl) {
            var image = document.createElement("img");
            image.alt = "";
            image.addEventListener("load", function () {
                mark.classList.add("has-image");
            });
            image.addEventListener("error", function () {
                mark.classList.remove("has-image");
            });
            mark.appendChild(image);
            image.src = item.imageUrl;
        }

        var details = document.createElement("div");
        var name = document.createElement("p");
        name.className = "item-name";
        name.textContent = item.name;
        var meta = document.createElement("p");
        meta.className = "item-meta";
        meta.textContent = item.barcode + " · adicionado " + dateTime(item.lastAddedAt);
        details.appendChild(name);
        details.appendChild(meta);

        var price = document.createElement("div");
        price.className = "item-price";
        var subtotal = document.createElement("strong");
        subtotal.textContent = money(item.subtotalCents);
        var quantity = document.createElement("span");
        quantity.textContent = item.quantity + " × " + money(item.unitPriceCents);
        price.appendChild(subtotal);
        price.appendChild(quantity);

        row.appendChild(mark);
        row.appendChild(details);
        row.appendChild(price);
        return row;
    }

    function render(data) {
        totalValue.textContent = money(data.list.totalCents);
        itemCount.textContent = String(data.list.itemCount);
        openedAt.textContent = dateTime(data.list.openedAt);
        itemList.textContent = "";
        emptyState.hidden = data.recentItems.length > 0;
        data.recentItems.forEach(function (item) {
            itemList.appendChild(itemElement(item));
        });
        lastUpdate.textContent = "Atualizado às " +
            new Date(data.generatedAt).toLocaleTimeString("pt-BR", {
                hour: "2-digit", minute: "2-digit", second: "2-digit"
            });
        connection.classList.remove("offline");
        connectionText.textContent = "Ao vivo";
    }

    function markOffline() {
        connection.classList.add("offline");
        connectionText.textContent = "Reconectando…";
        lastUpdate.textContent = "Sem resposta da DragonBoard";
    }

    function refresh() {
        fetch("/api/v1/dashboard", { cache: "no-store" })
            .then(function (response) {
                if (!response.ok) throw new Error("HTTP " + response.status);
                return response.json();
            })
            .then(render)
            .catch(markOffline);
    }

    function setImportStatus(kind, title, detail) {
        nfceStatus.hidden = false;
        nfceStatus.className = "import-status " + kind;
        nfceStatus.textContent = "";
        var strong = document.createElement("strong");
        strong.textContent = title;
        nfceStatus.appendChild(strong);
        if (detail) {
            var paragraph = document.createElement("p");
            paragraph.textContent = detail;
            nfceStatus.appendChild(paragraph);
        }
    }

    function responseJson(response) {
        return response.json().catch(function () {
            return { error: "Resposta inválida da DragonBoard" };
        }).then(function (body) {
            if (!response.ok) throw new Error(body.error || "Falha na importação");
            return body;
        });
    }

    function importNfce(qrContent) {
        setImportStatus("loading", "Consultando a SEFAZ-SP…",
            "Aguarde enquanto a nota é validada e armazenada.");
        var body = new URLSearchParams();
        body.set("qrContent", qrContent);
        return fetch("/api/v1/nfce/import", {
            method: "POST",
            headers: {
                "Content-Type": "application/x-www-form-urlencoded;charset=UTF-8",
                "X-DragonBoard-Request": "1"
            },
            body: body.toString()
        }).then(responseJson).then(function (result) {
            if (result.duplicate) {
                setImportStatus("warning", "Esta NFC-e já estava no histórico",
                    "Chave final " + result.accessKey.slice(-8) + ".");
                return;
            }
            var unlinked = result.itemCount - result.linkedItemCount;
            var detail = result.itemCount + " itens · " + money(result.totalCents);
            if (result.discountCents > 0) {
                detail += " · desconto " + money(result.discountCents);
            }
            if (unlinked > 0) {
                detail += " · " + unlinked + " produtos disponíveis para associação";
            }
            setImportStatus("success", "Compra importada: " + result.merchantName, detail);
        });
    }

    function decodeImage(file) {
        if (!file) return Promise.resolve();
        if (file.size > 12 * 1024 * 1024) {
            return Promise.reject(new Error("A imagem deve ter no máximo 12 MB."));
        }
        cameraButton.classList.add("disabled");
        setImportStatus("loading", "Lendo o QR Code…", "Processando a foto localmente.");
        var body = new FormData();
        body.append("image", file, file.name || "nfce.jpg");
        return fetch("/api/v1/nfce/decode-qr", {
            method: "POST",
            headers: { "X-DragonBoard-Request": "1" },
            body: body
        }).then(responseJson).then(function (decoded) {
            return importNfce(decoded.qrContent);
        }).then(function () {
            cameraButton.classList.remove("disabled");
            qrImage.value = "";
        }, function (error) {
            cameraButton.classList.remove("disabled");
            qrImage.value = "";
            throw error;
        });
    }

    qrImage.addEventListener("change", function () {
        decodeImage(qrImage.files && qrImage.files[0]).catch(function (error) {
            setImportStatus("error", "Não foi possível importar", error.message);
        });
    });

    nfceUrlForm.addEventListener("submit", function (event) {
        event.preventDefault();
        importNfce(nfceUrl.value.trim()).then(function () {
            nfceUrl.value = "";
        }).catch(function (error) {
            setImportStatus("error", "Não foi possível importar", error.message);
        });
    });

    refresh();
    window.setInterval(refresh, 2000);
}());
