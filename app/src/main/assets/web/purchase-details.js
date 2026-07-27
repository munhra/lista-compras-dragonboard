(function () {
    "use strict";

    var detailStatus = document.getElementById("detailStatus");
    var purchaseContent = document.getElementById("purchaseContent");
    var connection = document.querySelector(".connection");
    var connectionText = document.getElementById("connectionText");
    var purchaseStateAction = document.getElementById("purchaseStateAction");
    var administrationFeedback =
        document.getElementById("purchaseAdministrationFeedback");
    var currentPurchase = null;

    function money(cents) {
        if (cents === null || typeof cents === "undefined") return "Não informado";
        return (cents / 100).toLocaleString("pt-BR", {
            style: "currency", currency: "BRL"
        });
    }

    function dateTime(milliseconds) {
        if (!milliseconds) return "Não informada";
        return new Date(milliseconds).toLocaleString("pt-BR", {
            day: "2-digit",
            month: "short",
            year: "numeric",
            hour: "2-digit",
            minute: "2-digit"
        });
    }

    function cnpj(value) {
        if (!value || value.length !== 14) return value || "CNPJ não informado";
        return value.slice(0, 2) + "." + value.slice(2, 5) + "." +
            value.slice(5, 8) + "/" + value.slice(8, 12) + "-" + value.slice(12);
    }

    function plural(count, singular, pluralForm) {
        return count + " " + (count === 1 ? singular : pluralForm);
    }

    function quantity(value) {
        var numeric = Number(value);
        if (!isFinite(numeric)) return value;
        return numeric.toLocaleString("pt-BR", {
            minimumFractionDigits: 0,
            maximumFractionDigits: 3
        });
    }

    function element(tag, className, text) {
        var node = document.createElement(tag);
        if (className) node.className = className;
        if (typeof text !== "undefined") node.textContent = text;
        return node;
    }

    function codeDetail(label, value) {
        var item = element("div", "item-code");
        item.appendChild(element("span", "", label));
        item.appendChild(element("strong", "", value || "Não informado"));
        return item;
    }

    function receiptItemElement(item, index, purchaseId) {
        var row = element("li", "receipt-item");
        var ordinal = element("div", "receipt-item-number", String(index + 1));
        var main = element("div", "receipt-item-main");
        var heading = element("div", "receipt-item-heading");
        heading.appendChild(element("h3", "", item.receiptDescription));
        heading.appendChild(element("span",
            "purchase-badge " + (item.productId === null ? "warning" : "success"),
            item.productId === null ? "Disponível para associação" : "Produto associado"));
        main.appendChild(heading);

        if (item.productId !== null) {
            var productLink = element("a", "canonical-product product-link",
                "Produto real: " + (item.productName || "Produto #" + item.productId) +
                " ›");
            productLink.href = "/produtos/" + item.productId + "?compra=" + purchaseId;
            main.appendChild(productLink);
        } else {
            main.appendChild(element("p", "canonical-product pending",
                "Este item ainda não está ligado ao catálogo."));
        }

        var codes = element("div", "item-codes");
        codes.appendChild(codeDetail("Código do estabelecimento", item.merchantCode));
        codes.appendChild(codeDetail("GTIN informado", item.reportedGtin));
        main.appendChild(codes);

        var values = element("div", "receipt-item-values");
        values.appendChild(element("strong", "", money(item.totalCents)));
        values.appendChild(element("span", "",
            quantity(item.quantity) + " " + item.unit + " × " + money(item.unitPriceCents)));
        if (item.discountCents > 0) {
            values.appendChild(element("span", "item-discount",
                "Desconto " + money(item.discountCents)));
        }

        row.appendChild(ordinal);
        row.appendChild(main);
        row.appendChild(values);
        return row;
    }

    function render(purchase) {
        currentPurchase = purchase;
        document.title = (purchase.merchantName || "Compra") + " · Detalhes";
        document.getElementById("merchantName").textContent =
            purchase.merchantName || "Estabelecimento sem nome";
        document.getElementById("merchantMeta").textContent =
            "CNPJ " + cnpj(purchase.merchantCnpj);
        document.getElementById("purchaseTotal").textContent = money(purchase.totalCents);
        document.getElementById("purchaseDiscount").textContent =
            money(purchase.discountCents);
        document.getElementById("purchaseItemCount").textContent =
            String(purchase.itemCount);
        document.getElementById("issuedAt").textContent = dateTime(purchase.issuedAt);
        document.getElementById("receiptNumber").textContent =
            purchase.receiptNumber || "Não identificado";
        document.getElementById("receiptSeries").textContent =
            purchase.series || "Não identificada";
        document.getElementById("importedAt").textContent = dateTime(purchase.createdAt);
        document.getElementById("accessKey").textContent = purchase.accessKey;

        var badge = document.getElementById("associationBadge");
        if (purchase.archivedAt) {
            badge.className = "purchase-badge neutral";
            badge.textContent = "Compra arquivada";
        } else if (purchase.unlinkedItemCount > 0) {
            badge.className = "purchase-badge warning";
            badge.textContent = plural(purchase.unlinkedItemCount, "produto a associar",
                "produtos a associar");
        } else {
            badge.className = "purchase-badge success";
            badge.textContent = "Todos os itens associados";
        }

        document.getElementById("itemsAssociationSummary").textContent =
            purchase.unlinkedItemCount > 0 ?
                plural(purchase.unlinkedItemCount, "produto disponível para associação",
                    "produtos disponíveis para associação") :
                "Todos associados";

        var list = document.getElementById("receiptItemList");
        list.textContent = "";
        purchase.items.forEach(function (item, index) {
            list.appendChild(receiptItemElement(item, index, purchase.id));
        });

        var administration = document.getElementById("purchaseAdministration");
        var administrationTitle =
            document.getElementById("purchaseAdministrationTitle");
        var administrationText =
            document.getElementById("purchaseAdministrationText");
        administration.classList.toggle("archived", Boolean(purchase.archivedAt));
        if (purchase.archivedAt) {
            administrationTitle.textContent = "Compra arquivada";
            administrationText.textContent =
                "Esta nota está preservada, mas não participa das médias históricas " +
                "nem dos produtos aguardando associação. Você pode restaurá-la.";
            purchaseStateAction.textContent = "Restaurar compra";
            purchaseStateAction.className = "secondary-action";
        } else {
            administrationTitle.textContent = "Compra ativa";
            administrationText.textContent =
                "Arquivar preserva a nota, mas a retira das médias e das associações pendentes.";
            purchaseStateAction.textContent = "Arquivar compra";
            purchaseStateAction.className = "danger-action";
        }
        purchaseStateAction.disabled = false;
        administrationFeedback.hidden = true;

        detailStatus.hidden = true;
        purchaseContent.hidden = false;
        connection.classList.remove("offline");
        connectionText.textContent = "Conectado";
    }

    function changeArchiveState() {
        if (!currentPurchase || purchaseStateAction.disabled) return;
        var restoring = Boolean(currentPurchase.archivedAt);
        var confirmation = restoring ?
            "Restaurar esta compra e incluí-la novamente no histórico e nas médias?" :
            "Arquivar esta compra? A nota será preservada e poderá ser restaurada.";
        if (!window.confirm(confirmation)) return;

        purchaseStateAction.disabled = true;
        administrationFeedback.hidden = false;
        administrationFeedback.className = "import-status";
        administrationFeedback.textContent = restoring ?
            "Restaurando compra…" : "Arquivando compra…";

        fetch("/api/v1/purchases/" + currentPurchase.id +
            (restoring ? "/restore" : "/archive"), {
            method: "POST",
            headers: { "X-DragonBoard-Request": "1" }
        }).then(function (response) {
            return response.json().catch(function () {
                return { error: "Resposta inválida da DragonBoard" };
            }).then(function (body) {
                if (!response.ok) {
                    throw new Error(body.error || "Não foi possível alterar a compra");
                }
                return body;
            });
        }).then(function (purchase) {
            render(purchase);
            administrationFeedback.hidden = false;
            administrationFeedback.className = "import-status success";
            administrationFeedback.textContent = purchase.archivedAt ?
                "Compra arquivada. Os dados da NFC-e foram preservados." :
                "Compra restaurada e incluída novamente no histórico ativo.";
        }).catch(function (error) {
            purchaseStateAction.disabled = false;
            administrationFeedback.hidden = false;
            administrationFeedback.className = "import-status error";
            administrationFeedback.textContent = error.message;
        });
    }

    function showError(message) {
        detailStatus.className = "history-status error";
        detailStatus.textContent = message;
        connection.classList.add("offline");
        connectionText.textContent = "Sem conexão";
    }

    var match = window.location.pathname.match(/^\/compras\/([1-9][0-9]*)$/);
    if (!match) {
        showError("Endereço de compra inválido.");
        return;
    }

    purchaseStateAction.addEventListener("click", changeArchiveState);

    fetch("/api/v1/purchases/" + match[1], { cache: "no-store" })
        .then(function (response) {
            return response.json().catch(function () {
                return { error: "Resposta inválida da DragonBoard" };
            }).then(function (body) {
                if (!response.ok) {
                    throw new Error(body.error || "Não foi possível carregar a compra");
                }
                return body;
            });
        })
        .then(render)
        .catch(function (error) {
            showError(error.message);
        });
}());
