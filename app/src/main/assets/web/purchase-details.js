(function () {
    "use strict";

    var detailStatus = document.getElementById("detailStatus");
    var purchaseContent = document.getElementById("purchaseContent");
    var connection = document.querySelector(".connection");
    var connectionText = document.getElementById("connectionText");
    var purchaseStateAction = document.getElementById("purchaseStateAction");
    var administrationFeedback =
        document.getElementById("purchaseAdministrationFeedback");
    var itemAssociationFeedback =
        document.getElementById("itemAssociationFeedback");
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

    function responseJson(response) {
        return response.json().catch(function () {
            return { error: "Resposta inválida da DragonBoard" };
        }).then(function (body) {
            if (!response.ok) throw new Error(body.error || "Operação não concluída");
            return body;
        });
    }

    function postForm(url, values) {
        var body = new URLSearchParams();
        Object.keys(values).forEach(function (name) {
            if (values[name] !== null && typeof values[name] !== "undefined") {
                body.set(name, values[name]);
            }
        });
        return fetch(url, {
            method: "POST",
            headers: {
                "Content-Type": "application/x-www-form-urlencoded;charset=UTF-8",
                "X-DragonBoard-Request": "1"
            },
            body: body.toString()
        }).then(responseJson);
    }

    function setItemFeedback(kind, title, detail) {
        itemAssociationFeedback.hidden = false;
        itemAssociationFeedback.className = "import-status " + kind;
        itemAssociationFeedback.textContent = "";
        itemAssociationFeedback.appendChild(element("strong", "", title));
        if (detail) itemAssociationFeedback.appendChild(element("p", "", detail));
    }

    function associationResultMessage(result) {
        return result.linkedItemCount + (result.linkedItemCount === 1 ?
            " ocorrência das NFC-e foi vinculada." :
            " ocorrências das NFC-e foram vinculadas.");
    }

    function finishAssociation(result) {
        return loadPurchase().then(function () {
            setItemFeedback("success",
                result.createdProduct ? "Produto criado e associado" :
                    "Produto existente associado",
                result.productName + " · " + associationResultMessage(result));
        });
    }

    function associate(item, product, button) {
        if (!window.confirm("Associar “" + item.receiptDescription +
                "” ao produto “" + product.name + "”?")) return;
        button.disabled = true;
        postForm("/api/v1/pending-items/" + item.id + "/associate", {
            productId: product.id
        }).then(finishAssociation).catch(function (error) {
            button.disabled = false;
            setItemFeedback("error", "Não foi possível associar", error.message);
        });
    }

    function productResult(item, product) {
        var row = element("li", "product-search-result");
        var details = element("div", "");
        details.appendChild(element("strong", "", product.name));
        var meta = [];
        if (product.brand) meta.push(product.brand);
        if (product.primaryCode) meta.push(product.primaryCode);
        meta.push("unidade " + product.unit);
        details.appendChild(element("span", "", meta.join(" · ")));
        var button = element("button", "primary-small", "Associar");
        button.type = "button";
        button.addEventListener("click", function () {
            associate(item, product, button);
        });
        row.appendChild(details);
        row.appendChild(button);
        return row;
    }

    function searchEditor(item) {
        var editor = element("div", "association-editor");
        editor.appendChild(element("h4", "", "Pesquisar produto existente"));
        editor.appendChild(element("p", "editor-help",
            "Pesquise por nome, GTIN ou código local do aplicativo."));
        var form = element("form", "product-search-form");
        var input = document.createElement("input");
        input.type = "search";
        input.required = true;
        input.minLength = 2;
        input.placeholder = "Ex.: arroz, marca ou GTIN";
        input.setAttribute("aria-label", "Pesquisar produto");
        var submit = element("button", "secondary-action", "Pesquisar");
        submit.type = "submit";
        form.appendChild(input);
        form.appendChild(submit);
        var results = element("ol", "product-search-results");
        form.addEventListener("submit", function (event) {
            event.preventDefault();
            submit.disabled = true;
            results.textContent = "";
            results.appendChild(element("li", "search-message", "Pesquisando…"));
            fetch("/api/v1/products/search?q=" +
                    encodeURIComponent(input.value.trim()) + "&limit=12", {
                cache: "no-store"
            }).then(responseJson).then(function (data) {
                results.textContent = "";
                if (data.products.length === 0) {
                    results.appendChild(element("li", "search-message",
                        "Nenhum produto encontrado. Tente outro termo ou crie um produto."));
                } else {
                    data.products.forEach(function (product) {
                        results.appendChild(productResult(item, product));
                    });
                }
            }).catch(function (error) {
                results.textContent = "";
                results.appendChild(element("li", "search-message error", error.message));
            }).then(function () {
                submit.disabled = false;
            });
        });
        editor.appendChild(form);
        editor.appendChild(results);
        window.setTimeout(function () { input.focus(); }, 0);
        return editor;
    }

    function createEditor(item) {
        var editor = element("div", "association-editor create-editor");
        editor.appendChild(element("h4", "", "Criar produto real"));
        editor.appendChild(element("p", "editor-help",
            "Esta ação é explícita e não usa o preço pago como preço da lista."));
        var form = element("form", "create-product-form");

        function field(labelText, name, value, required, className) {
            var label = element("label", className || "");
            label.appendChild(element("span", "", labelText));
            var input = document.createElement("input");
            input.name = name;
            input.value = value || "";
            input.required = !!required;
            label.appendChild(input);
            return label;
        }

        form.appendChild(field("Nome", "name", item.receiptDescription, true,
            "product-name-field"));
        form.appendChild(field("Marca", "brand", "", false, "product-brand-field"));
        var categoryField = element("div", "category-field");
        categoryField.appendChild(element("span", "", "Categoria"));
        var categoryHost = element("div", "");
        categoryField.appendChild(categoryHost);
        form.appendChild(categoryField);
        var categoryCombobox = window.DragonCategoryCombobox.create(categoryHost, {
            inputName: "categoryId",
            ariaLabel: "Categoria do produto",
            placeholder: "Digite para pesquisar categorias"
        });
        form.appendChild(field("Unidade padrão", "unit", item.unit, true,
            "product-unit-field"));
        var submit = element("button", "primary-action", "Criar e associar");
        submit.type = "submit";
        form.appendChild(submit);
        form.addEventListener("submit", function (event) {
            event.preventDefault();
            var data = new FormData(form);
            var name = String(data.get("name") || "").trim();
            try {
                categoryCombobox.validate();
            } catch (error) {
                setItemFeedback("error", "Verifique os dados", error.message);
                return;
            }
            if (!window.confirm("Criar o produto real “" + name +
                    "” e associar este item?")) return;
            submit.disabled = true;
            postForm("/api/v1/pending-items/" + item.id + "/create-product", {
                name: name,
                brand: data.get("brand"),
                categoryId: categoryCombobox.value(),
                unit: data.get("unit")
            }).then(finishAssociation).catch(function (error) {
                submit.disabled = false;
                setItemFeedback("error", "Não foi possível criar o produto", error.message);
            });
        });
        editor.appendChild(form);
        window.setTimeout(function () { form.querySelector("input").focus(); }, 0);
        return editor;
    }

    function associationActions(item) {
        var host = element("div", "receipt-association");
        var actions = element("div", "pending-actions");
        var searchButton = element(
            "button", "primary-action", "Associar produto existente");
        var createButton = element(
            "button", "secondary-action", "Criar novo produto");
        searchButton.type = "button";
        createButton.type = "button";
        actions.appendChild(searchButton);
        actions.appendChild(createButton);
        host.appendChild(actions);
        var editorHost = element("div", "editor-host");
        host.appendChild(editorHost);
        searchButton.addEventListener("click", function () {
            editorHost.textContent = "";
            editorHost.appendChild(searchEditor(item));
        });
        createButton.addEventListener("click", function () {
            editorHost.textContent = "";
            editorHost.appendChild(createEditor(item));
        });
        return host;
    }

    function receiptItemElement(item, index, purchase) {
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
            productLink.href = "/produtos/" + item.productId + "?compra=" + purchase.id;
            main.appendChild(productLink);
        } else {
            main.appendChild(element("p", "canonical-product pending",
                "Este item ainda não está ligado ao catálogo."));
        }

        var codes = element("div", "item-codes");
        codes.appendChild(codeDetail("Código do estabelecimento", item.merchantCode));
        codes.appendChild(codeDetail("GTIN informado", item.reportedGtin));
        main.appendChild(codes);
        if (item.productId === null) {
            if (purchase.archivedAt) {
                main.appendChild(element("p", "editor-help",
                    "Restaure a compra para associar este item."));
            } else {
                main.appendChild(associationActions(item));
            }
        }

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
            list.appendChild(receiptItemElement(item, index, purchase));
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
        itemAssociationFeedback.hidden = true;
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

    function loadPurchase() {
        return fetch("/api/v1/purchases/" + match[1], { cache: "no-store" })
            .then(responseJson)
            .then(render);
    }

    loadPurchase().catch(function (error) {
        showError(error.message);
    });
}());
