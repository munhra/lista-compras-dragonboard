(function () {
    "use strict";

    var PAGE_SIZE = 20;
    var offset = 0;
    var loading = false;
    var showingArchived = false;
    var purchaseList = document.getElementById("purchaseList");
    var purchaseCount = document.getElementById("purchaseCount");
    var historyStatus = document.getElementById("historyStatus");
    var emptyHistory = document.getElementById("emptyHistory");
    var loadMore = document.getElementById("loadMore");
    var connection = document.querySelector(".connection");
    var connectionText = document.getElementById("connectionText");
    var activePurchases = document.getElementById("activePurchases");
    var archivedPurchases = document.getElementById("archivedPurchases");

    function money(cents) {
        if (cents === null || typeof cents === "undefined") return "Valor não informado";
        return (cents / 100).toLocaleString("pt-BR", {
            style: "currency", currency: "BRL"
        });
    }

    function dateTime(milliseconds) {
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

    function appendText(parent, className, text) {
        var element = document.createElement("p");
        element.className = className;
        element.textContent = text;
        parent.appendChild(element);
        return element;
    }

    function badge(text, kind) {
        var element = document.createElement("span");
        element.className = "purchase-badge" + (kind ? " " + kind : "");
        element.textContent = text;
        return element;
    }

    function purchaseElement(purchase) {
        var row = document.createElement("li");
        row.className = "purchase-entry" + (purchase.archivedAt ? " archived" : "");
        var link = document.createElement("a");
        link.className = "purchase-card";
        link.href = "/compras/" + purchase.id;
        link.setAttribute("aria-label",
            "Ver detalhes da compra em " +
            (purchase.merchantName || "estabelecimento sem nome"));

        var main = document.createElement("div");
        main.className = "purchase-main";

        var heading = document.createElement("div");
        heading.className = "purchase-heading";
        var merchant = document.createElement("h3");
        merchant.textContent = purchase.merchantName || "Estabelecimento sem nome";
        heading.appendChild(merchant);

        var badges = document.createElement("div");
        badges.className = "purchase-badges";
        if (purchase.archivedAt) {
            badges.appendChild(badge("Arquivada", "neutral"));
        }
        badges.appendChild(badge(plural(purchase.itemCount, "item", "itens")));
        if (!purchase.archivedAt && purchase.unlinkedItemCount > 0) {
            badges.appendChild(badge(
                plural(purchase.unlinkedItemCount, "a associar", "a associar"), "warning"));
        } else if (!purchase.archivedAt) {
            badges.appendChild(badge("Itens associados", "success"));
        }
        heading.appendChild(badges);
        main.appendChild(heading);

        appendText(main, "purchase-date",
            dateTime(purchase.issuedAt || purchase.createdAt) +
            (purchase.issuedAt ? "" : " · data da importação"));
        appendText(main, "purchase-meta",
            "CNPJ " + cnpj(purchase.merchantCnpj) +
            " · chave final " + purchase.accessKey.slice(-8));
        if (purchase.archivedAt) {
            appendText(main, "purchase-meta",
                "Arquivada em " + dateTime(purchase.archivedAt));
        }

        var values = document.createElement("div");
        values.className = "purchase-values";
        var total = document.createElement("strong");
        total.textContent = money(purchase.totalCents);
        values.appendChild(total);
        var discount = document.createElement("span");
        discount.textContent = purchase.discountCents > 0 ?
            "Desconto " + money(purchase.discountCents) : "Sem desconto informado";
        values.appendChild(discount);
        var open = document.createElement("span");
        open.className = "purchase-open";
        open.textContent = "Ver detalhes ›";
        values.appendChild(open);

        link.appendChild(main);
        link.appendChild(values);
        row.appendChild(link);
        return row;
    }

    function setConnected() {
        connection.classList.remove("offline");
        connectionText.textContent = "Conectado";
    }

    function setOffline() {
        connection.classList.add("offline");
        connectionText.textContent = "Sem conexão";
    }

    function renderPage(data) {
        data.purchases.forEach(function (purchase) {
            purchaseList.appendChild(purchaseElement(purchase));
        });
        offset += data.purchases.length;
        purchaseCount.textContent = showingArchived ?
            plural(data.totalCount, "compra arquivada", "compras arquivadas") :
            plural(data.totalCount, "compra ativa", "compras ativas");
        emptyHistory.hidden = data.totalCount !== 0;
        document.getElementById("emptyHistoryTitle").textContent = showingArchived ?
            "Nenhuma compra arquivada" : "Nenhuma compra importada";
        document.getElementById("emptyHistoryText").textContent = showingArchived ?
            "As compras arquivadas poderão ser restauradas por esta tela." :
            "Use a tela inicial para fotografar ou colar a URL de uma NFC-e de São Paulo.";
        document.getElementById("emptyHistoryAction").hidden = showingArchived;
        historyStatus.hidden = true;
        loadMore.hidden = !data.hasMore;
        loadMore.textContent = "Carregar mais compras";
        setConnected();
    }

    function loadPage() {
        if (loading) return;
        loading = true;
        loadMore.disabled = true;
        if (offset > 0) loadMore.textContent = "Carregando…";
        fetch("/api/v1/purchases?limit=" + PAGE_SIZE + "&offset=" + offset +
            "&archived=" + showingArchived, {
            cache: "no-store"
        }).then(function (response) {
            if (!response.ok) throw new Error("HTTP " + response.status);
            return response.json();
        }).then(renderPage).catch(function () {
            setOffline();
            historyStatus.hidden = false;
            historyStatus.className = "history-status error";
            historyStatus.textContent =
                "Não foi possível carregar o histórico. Verifique a conexão e tente novamente.";
            loadMore.hidden = false;
            loadMore.textContent = "Tentar novamente";
        }).then(function () {
            loading = false;
            loadMore.disabled = false;
        });
    }

    function selectState(archived) {
        if (loading || showingArchived === archived) return;
        showingArchived = archived;
        offset = 0;
        purchaseList.textContent = "";
        emptyHistory.hidden = true;
        historyStatus.hidden = false;
        historyStatus.className = "history-status";
        historyStatus.textContent = archived ?
            "Consultando compras arquivadas…" : "Consultando compras ativas…";
        loadMore.hidden = true;
        activePurchases.classList.toggle("active", !archived);
        activePurchases.setAttribute("aria-selected", String(!archived));
        archivedPurchases.classList.toggle("active", archived);
        archivedPurchases.setAttribute("aria-selected", String(archived));
        loadPage();
    }

    loadMore.addEventListener("click", loadPage);
    activePurchases.addEventListener("click", function () {
        selectState(false);
    });
    archivedPurchases.addEventListener("click", function () {
        selectState(true);
    });
    loadPage();
}());
