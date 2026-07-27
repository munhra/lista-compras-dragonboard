(function () {
    "use strict";

    var items = [];
    var latestData = null;
    var selectedAssociationItem = null;
    var list = document.getElementById("planningList");
    var status = document.getElementById("planningStatus");
    var empty = document.getElementById("planningEmpty");
    var feedback = document.getElementById("planningFeedback");
    var editor = document.getElementById("planningEditor");
    var associationEditor = document.getElementById("associationEditor");
    var form = document.getElementById("planningForm");
    var itemId = document.getElementById("planningItemId");
    var nameInput = document.getElementById("planningName");
    var brandInput = document.getElementById("planningBrand");
    var categoryInput = document.getElementById("planningCategory");
    var unitInput = document.getElementById("planningUnit");
    var priceInput = document.getElementById("planningPrice");
    var saveButton = document.getElementById("savePlanningItem");
    var imageHelp = document.getElementById("planningImageHelp");
    var imageHelpText = document.getElementById("planningImageHelpText");
    var imageLink = document.getElementById("planningImageLink");
    var results = document.getElementById("planningProductResults");
    var connection = document.querySelector(".connection");
    var connectionText = document.getElementById("connectionText");
    var planningListQuery = document.getElementById("planningListQuery");
    var clearPlanningSearch = document.getElementById("clearPlanningSearch");

    function element(tag, className, text) {
        var node = document.createElement(tag);
        if (className) node.className = className;
        if (typeof text !== "undefined") node.textContent = text;
        return node;
    }

    function money(cents) {
        return (cents / 100).toLocaleString("pt-BR", {
            style: "currency", currency: "BRL"
        });
    }

    function dateOnly(milliseconds) {
        if (!milliseconds) return "data não informada";
        return new Date(milliseconds).toLocaleDateString("pt-BR");
    }

    function centsFromInput(value) {
        var normalized = value.trim();
        if (normalized.indexOf(",") >= 0) {
            normalized = normalized.replace(/\./g, "").replace(",", ".");
        }
        if (normalized === "") return 0;
        var amount = Number(normalized);
        if (!isFinite(amount) || amount < 0) {
            throw new Error("Preço planejado inválido");
        }
        return Math.round(amount * 100);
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
        Object.keys(values).forEach(function (key) { body.set(key, values[key]); });
        return fetch(url, {
            method: "POST",
            headers: {
                "Content-Type": "application/x-www-form-urlencoded;charset=UTF-8",
                "X-DragonBoard-Request": "1"
            },
            body: body.toString()
        }).then(responseJson);
    }

    function setFeedback(kind, title, detail) {
        feedback.hidden = false;
        feedback.className = "import-status " + kind;
        feedback.textContent = "";
        feedback.appendChild(element("strong", "", title));
        if (detail) feedback.appendChild(element("p", "", detail));
    }

    function initials(name) {
        var words = name.trim().split(/\s+/);
        return (words[0].charAt(0) +
            (words.length > 1 ? words[1].charAt(0) : "")).toUpperCase();
    }

    function itemImage(item) {
        var visual = element("div", "planning-item-image");
        var placeholder = element("div", "catalog-image-placeholder", initials(item.name));
        visual.appendChild(placeholder);
        if (item.imageUrl) {
            var image = document.createElement("img");
            image.src = item.imageUrl;
            image.alt = "Imagem de " + item.name;
            image.addEventListener("load", function () { placeholder.hidden = true; });
            image.addEventListener("error", function () { image.hidden = true; });
            visual.appendChild(image);
        }
        return visual;
    }

    function openEdit(item) {
        form.reset();
        itemId.value = String(item.id);
        nameInput.value = item.name;
        brandInput.value = item.brand || "";
        categoryInput.value = item.category || "";
        unitInput.value = item.unit;
        priceInput.value = (item.plannedPriceCents / 100).toFixed(2).replace(".", ",");
        document.getElementById("planningEditorTitle").textContent =
            "Editar " + item.internalCode;
        saveButton.textContent = "Salvar alterações";
        imageHelp.hidden = false;
        if (item.primaryProductId) {
            imageHelpText.textContent =
                "A imagem deste item impresso vem do produto real principal. ";
            imageLink.href = "/produtos/" + item.primaryProductId;
            imageLink.hidden = false;
        } else {
            imageHelpText.textContent =
                "Associe um produto real para definir a imagem deste item impresso.";
            imageLink.hidden = true;
        }
        editor.hidden = false;
        editor.scrollIntoView({ behavior: "smooth", block: "start" });
    }

    function openCreate() {
        form.reset();
        itemId.value = "";
        unitInput.value = "un";
        priceInput.value = "0,00";
        document.getElementById("planningEditorTitle").textContent = "Novo item impresso";
        saveButton.textContent = "Criar código interno";
        imageHelp.hidden = true;
        editor.hidden = false;
        editor.scrollIntoView({ behavior: "smooth", block: "start" });
    }

    function closeEditor() {
        editor.hidden = true;
        form.reset();
    }

    function openAssociation(item) {
        selectedAssociationItem = item;
        document.getElementById("associationItemContext").textContent =
            item.internalCode + " · " + item.name;
        document.getElementById("planningProductQuery").value = "";
        results.textContent = "";
        associationEditor.hidden = false;
        associationEditor.scrollIntoView({ behavior: "smooth", block: "start" });
        document.getElementById("planningProductQuery").focus();
    }

    function closeAssociation() {
        associationEditor.hidden = true;
        selectedAssociationItem = null;
        results.textContent = "";
    }

    function removeProduct(item, product) {
        if (!window.confirm("Remover “" + product.name + "” das alternativas de “" +
                item.name + "”?")) return;
        postForm("/api/v1/shopping-items/" + item.id + "/products/remove",
            { productId: product.id }).then(function () {
                setFeedback("success", "Associação removida",
                    "O produto concreto continua preservado no catálogo e no histórico.");
                return loadItems();
            }).catch(function (error) {
                setFeedback("error", "Não foi possível remover", error.message);
            });
    }

    function setPrimaryProduct(item, product, button) {
        button.disabled = true;
        postForm("/api/v1/shopping-items/" + item.id + "/products/primary",
            { productId: product.id }).then(function () {
                setFeedback("success", "Produto principal atualizado",
                    product.name + " agora fornece a imagem de “" + item.name + "”.");
                return loadItems();
            }).catch(function (error) {
                setFeedback("error", "Não foi possível definir o principal", error.message);
                button.disabled = false;
            });
    }

    function productChip(item, product) {
        var chip = element("li", "planning-product-chip");
        var title = element("div", "planning-product-title");
        var link = element("a", "", product.name);
        link.href = "/produtos/" + product.id;
        title.appendChild(link);
        var isPrimary = product.id === item.primaryProductId;
        if (isPrimary) {
            title.appendChild(element("span", "planning-primary-badge", "Principal"));
            chip.classList.add("primary");
        }
        var details = [];
        if (product.brand) details.push(product.brand);
        if (product.primaryCode) details.push(product.primaryCode);
        chip.appendChild(title);
        chip.appendChild(element("span", "planning-product-meta",
            details.join(" · ") || "Sem código principal"));
        var actions = element("div", "planning-product-actions");
        if (isPrimary) {
            var editImage = element("a", "text-button", "Editar imagem");
            editImage.href = "/produtos/" + product.id;
            actions.appendChild(editImage);
        } else {
            var makePrimary = element("button", "text-button", "Usar como principal");
            makePrimary.type = "button";
            makePrimary.addEventListener("click", function () {
                setPrimaryProduct(item, product, makePrimary);
            });
            actions.appendChild(makePrimary);
        }
        var remove = element("button", "text-button", "Remover");
        remove.type = "button";
        remove.addEventListener("click", function () { removeProduct(item, product); });
        actions.appendChild(remove);
        chip.appendChild(actions);
        return chip;
    }

    function itemCard(item) {
        var row = element("li", "planning-card");
        row.appendChild(itemImage(item));
        var content = element("div", "planning-card-content");
        var heading = element("div", "planning-card-heading");
        var title = element("div", "");
        title.appendChild(element("code", "planning-code", item.internalCode));
        title.appendChild(element("h3", "", item.name));
        var actions = element("div", "catalog-card-actions");
        var associate = element("button", "secondary-action", "Associar produto");
        associate.type = "button";
        associate.addEventListener("click", function () { openAssociation(item); });
        var edit = element("button", "text-button", "Editar");
        edit.type = "button";
        edit.addEventListener("click", function () { openEdit(item); });
        actions.appendChild(associate);
        if (item.primaryProductId) {
            var editImage = element("a", "text-button", "Editar imagem");
            editImage.href = "/produtos/" + item.primaryProductId;
            actions.appendChild(editImage);
        }
        actions.appendChild(edit);
        heading.appendChild(title);
        heading.appendChild(actions);
        content.appendChild(heading);
        var meta = [];
        if (item.brand) meta.push(item.brand);
        if (item.category) meta.push(item.category);
        meta.push("unidade " + item.unit);
        meta.push("previsão " + money(item.plannedPriceCents));
        meta.push(item.averagePaidPriceCents === null ?
            "média histórica sem dados" :
            "média histórica " + money(item.averagePaidPriceCents) + " (" +
            item.historicalPriceCount + (item.historicalPriceCount === 1 ?
                " preço" : " preços") + ")");
        content.appendChild(element("p", "catalog-product-meta", meta.join(" · ")));
        content.appendChild(element("strong", "planning-alternatives-title",
            item.products.length + (item.products.length === 1 ?
                " produto concreto associado" : " produtos concretos associados")));
        var products = element("ol", "planning-product-list");
        item.products.forEach(function (product) {
            products.appendChild(productChip(item, product));
        });
        if (item.products.length === 0) {
            products.appendChild(element("li", "code-empty",
                "Nenhuma alternativa: somente o código interno adiciona este item."));
        }
        content.appendChild(products);
        row.appendChild(content);
        return row;
    }

    function searchableText(item) {
        var values = [
            item.internalCode, item.name, item.brand, item.category, item.unit
        ];
        item.products.forEach(function (product) {
            values.push(product.name, product.brand, product.category,
                product.primaryCode);
        });
        return values.filter(Boolean).join(" ").toLocaleLowerCase("pt-BR");
    }

    function render(data) {
        latestData = data;
        var allActiveItems = data.items.filter(function (item) { return item.active; });
        var query = planningListQuery.value.trim().toLocaleLowerCase("pt-BR");
        items = allActiveItems.filter(function (item) {
            return query.length === 0 || searchableText(item).indexOf(query) >= 0;
        });
        list.textContent = "";
        items.forEach(function (item) { list.appendChild(itemCard(item)); });
        document.getElementById("planningCount").textContent = String(data.activeCount);
        document.getElementById("planningSummary").textContent = query.length > 0 ?
            items.length + " de " + data.activeCount + " itens encontrados" :
            data.activeCount + " de " + data.maximumActiveItems + " posições utilizadas";
        clearPlanningSearch.hidden = query.length === 0;
        document.getElementById("newShoppingItem").disabled =
            data.activeCount >= data.maximumActiveItems;
        document.getElementById("planningEmptyTitle").textContent = query.length > 0 ?
            "Nenhum produto encontrado" : "Nenhum item planejado";
        document.getElementById("planningEmptyText").textContent = query.length > 0 ?
            "Tente outro nome, código SHOP ou produto real associado." :
            "Crie o primeiro código interno para a folha de compras.";
        empty.hidden = items.length !== 0;
        status.hidden = true;
        connection.classList.remove("offline");
        connectionText.textContent = "Conectado";
    }

    function loadItems() {
        return fetch("/api/v1/shopping-items", { cache: "no-store" })
            .then(responseJson).then(render).catch(function (error) {
                status.hidden = false;
                status.className = "history-status error";
                status.textContent = error.message;
                connection.classList.add("offline");
                connectionText.textContent = "Sem conexão";
            });
    }

    function searchResult(product) {
        var row = element("div", "product-search-result");
        var description = element("div", "");
        description.appendChild(element("strong", "", product.name));
        description.appendChild(element("span", "",
            [product.brand, product.primaryCode].filter(Boolean).join(" · ") ||
            "Produto sem código principal"));
        var button = element("button", "primary-small", "Associar produto real");
        button.type = "button";
        button.addEventListener("click", function () {
            if (!selectedAssociationItem) return;
            button.disabled = true;
            postForm("/api/v1/shopping-items/" + selectedAssociationItem.id +
                "/products/add", { productId: product.id }).then(function () {
                setFeedback("success", "Produto associado",
                    product.name + " agora satisfaz “" + selectedAssociationItem.name + "”.");
                closeAssociation();
                return loadItems();
            }).catch(function (error) {
                setFeedback("error", "Não foi possível associar", error.message);
                button.disabled = false;
            });
        });
        row.appendChild(description);
        row.appendChild(button);
        return row;
    }

    function candidateEditor(candidate, host, openButton) {
        var form = element("form", "candidate-product-form");

        function field(labelText, name, value, required) {
            var label = element("label", "");
            label.appendChild(element("span", "", labelText));
            var input = document.createElement("input");
            input.name = name;
            input.value = value || "";
            input.required = !!required;
            label.appendChild(input);
            return label;
        }

        form.appendChild(field("Nome do produto real", "name",
            candidate.receiptDescription, true));
        form.appendChild(field("Marca", "brand", "", false));
        form.appendChild(field("Categoria", "category", "", false));
        form.appendChild(field("Unidade", "unit", candidate.unit || "un", true));
        var note = element("p", "catalog-form-note",
            "A criação é confirmada por você. O preço da nota será preservado apenas no histórico.");
        form.appendChild(note);
        var submit = element("button", "primary-action", "Criar e associar");
        submit.type = "submit";
        form.appendChild(submit);
        form.addEventListener("submit", function (event) {
            event.preventDefault();
            if (!selectedAssociationItem) return;
            var data = new FormData(form);
            var name = String(data.get("name") || "").trim();
            if (!window.confirm("Criar o produto real “" + name +
                    "” a partir desta NFC-e e associá-lo a “" +
                    selectedAssociationItem.name + "”?")) return;
            submit.disabled = true;
            postForm("/api/v1/shopping-items/" + selectedAssociationItem.id +
                    "/pending-items/create-product", {
                pendingItemId: candidate.id,
                name: name,
                brand: data.get("brand"),
                category: data.get("category"),
                unit: data.get("unit")
            }).then(function (saved) {
                setFeedback("success", "Produto comprado associado",
                    name + " foi cadastrado; " + saved.linkedReceiptItemCount +
                    (saved.linkedReceiptItemCount === 1 ?
                        " ocorrência da NFC-e foi vinculada." :
                        " ocorrências das NFC-e foram vinculadas."));
                closeAssociation();
                return loadItems();
            }).catch(function (error) {
                setFeedback("error", "Não foi possível criar e associar", error.message);
                submit.disabled = false;
            });
        });
        host.appendChild(form);
        openButton.hidden = true;
        form.querySelector("input").focus();
    }

    function pendingCandidateResult(candidate) {
        var row = element("article", "receipt-candidate-result");
        var description = element("div", "");
        description.appendChild(element("strong", "", candidate.receiptDescription));
        var codes = [];
        if (candidate.merchantName) codes.push(candidate.merchantName);
        if (candidate.reportedGtin) codes.push("GTIN " + candidate.reportedGtin);
        if (candidate.merchantCode) codes.push("código " + candidate.merchantCode);
        description.appendChild(element("span", "", codes.join(" · ") ||
            "Sem código informado"));
        description.appendChild(element("span", "",
            "Última compra: " + dateOnly(candidate.issuedAt) +
            " · " + money(candidate.unitPriceCents) + " por " + candidate.unit));
        var button = element("button", "primary-small", "Cadastrar esta opção");
        button.type = "button";
        button.addEventListener("click", function () {
            candidateEditor(candidate, row, button);
        });
        row.appendChild(description);
        row.appendChild(button);
        return row;
    }

    form.addEventListener("submit", function (event) {
        event.preventDefault();
        var id = itemId.value;
        var values;
        try {
            values = {
                name: nameInput.value.trim(),
                brand: brandInput.value.trim(),
                category: categoryInput.value.trim(),
                unit: unitInput.value.trim(),
                plannedPriceCents: centsFromInput(priceInput.value)
            };
        } catch (error) {
            setFeedback("error", "Verifique os dados", error.message);
            return;
        }
        if (!window.confirm((id ? "Salvar as alterações de “" : "Criar o item “") +
                values.name + "”?")) return;
        saveButton.disabled = true;
        postForm(id ? "/api/v1/shopping-items/" + id + "/update" :
            "/api/v1/shopping-items", values).then(function (saved) {
            setFeedback("success", id ? "Item atualizado" : "Item criado",
                saved.internalCode + " · " + saved.name);
            closeEditor();
            return loadItems();
        }).catch(function (error) {
            setFeedback("error", "Não foi possível salvar", error.message);
        }).then(function () { saveButton.disabled = false; });
    });

    document.getElementById("planningProductSearch").addEventListener(
        "submit", function (event) {
            event.preventDefault();
            var query = document.getElementById("planningProductQuery").value.trim();
            results.textContent = "";
            results.appendChild(element("div", "search-message", "Pesquisando…"));
            fetch("/api/v1/products/search?q=" + encodeURIComponent(query) +
                "&limit=12&unassigned=1&includePending=1",
                { cache: "no-store" }).then(responseJson).then(function (data) {
                results.textContent = "";
                if (data.products.length === 0 && data.pendingItems.length === 0) {
                    results.appendChild(element("div", "search-message",
                        "Nenhum produto real ou comprado foi encontrado."));
                    return;
                }
                if (data.products.length > 0) {
                    results.appendChild(element("h3", "search-section-title",
                        "Produtos reais ainda não associados"));
                }
                data.products.forEach(function (product) {
                    results.appendChild(searchResult(product));
                });
                if (data.pendingItems.length > 0) {
                    results.appendChild(element("h3", "search-section-title",
                        "Produtos comprados nas NFC-e, ainda sem cadastro"));
                }
                data.pendingItems.forEach(function (candidate) {
                    results.appendChild(pendingCandidateResult(candidate));
                });
            }).catch(function (error) {
                results.textContent = "";
                results.appendChild(element("div", "search-message error", error.message));
            });
        });

    document.getElementById("newShoppingItem").addEventListener("click", openCreate);
    document.getElementById("planningListSearch").addEventListener(
        "submit", function (event) {
            event.preventDefault();
            if (latestData) render(latestData);
        });
    clearPlanningSearch.addEventListener("click", function () {
        planningListQuery.value = "";
        if (latestData) render(latestData);
    });
    document.getElementById("closePlanningEditor").addEventListener("click", closeEditor);
    document.getElementById("closeAssociationEditor").addEventListener(
        "click", closeAssociation);
    loadItems();
}());
