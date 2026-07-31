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
    var unitInput = document.getElementById("planningUnit");
    var priceInput = document.getElementById("planningPrice");
    var manualPriceEnabled = document.getElementById("planningManualPriceEnabled");
    var priceField = document.getElementById("planningPriceField");
    var printableInput = document.getElementById("planningPrintable");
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
        unitInput.value = item.unit;
        printableInput.checked = item.printable;
        manualPriceEnabled.checked = item.manualPriceCents !== null;
        priceInput.value = ((item.manualPriceCents === null ?
            item.plannedPriceCents : item.manualPriceCents) / 100)
            .toFixed(2).replace(".", ",");
        priceField.hidden = !manualPriceEnabled.checked;
        document.getElementById("planningEditorTitle").textContent =
            item.printable ? "Editar " + item.internalCode : "Editar categoria";
        saveButton.textContent = "Salvar alterações";
        imageHelp.hidden = false;
        if (item.primaryProductId) {
            imageHelpText.textContent =
                "A imagem desta categoria vem do produto real principal. ";
            imageLink.href = "/produtos/" + item.primaryProductId;
            imageLink.hidden = false;
        } else {
            imageHelpText.textContent =
                "Associe um produto real para definir a imagem desta categoria.";
            imageLink.hidden = true;
        }
        editor.hidden = false;
        editor.scrollIntoView({ behavior: "smooth", block: "start" });
    }

    function openCreate() {
        form.reset();
        itemId.value = "";
        unitInput.value = "UN";
        priceInput.value = "0,00";
        manualPriceEnabled.checked = false;
        priceField.hidden = true;
        printableInput.checked = true;
        document.getElementById("planningEditorTitle").textContent = "Nova categoria";
        saveButton.textContent = "Salvar categoria";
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
            (item.printable ? item.internalCode + " · " : "") + item.name;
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
        postForm("/api/v1/categories/" + item.id + "/products/remove",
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
        postForm("/api/v1/categories/" + item.id + "/products/primary",
            { productId: product.id }).then(function () {
                setFeedback("success", "Produto principal atualizado",
                    product.name + " agora fornece a imagem de “" + item.name + "”.");
                return loadItems();
            }).catch(function (error) {
                setFeedback("error", "Não foi possível definir o principal", error.message);
                button.disabled = false;
            });
    }

    function releasePurchaseSource(product, source, button) {
        var itemLabel = source.occurrenceCount === 1 ?
            "1 item fiscal" : source.occurrenceCount + " itens fiscais";
        var message = "Desfazer a associação de “" + source.receiptDescription +
            "” com “" + product.name + "”?\n\n" +
            itemLabel + " serão liberados para uma nova associação. " +
            "A nota, os valores e o produto real serão preservados.";
        if (!window.confirm(message)) return;
        button.disabled = true;
        postForm("/api/v1/products/" + product.id + "/purchase-sources/release", {
            confirmProductId: product.id,
            merchantId: source.merchantId,
            merchantCode: source.merchantCode
        }).then(function (result) {
            setFeedback("success", "Associação desfeita",
                result.releasedItemCount + (result.releasedItemCount === 1 ?
                    " item fiscal foi liberado." :
                    " itens fiscais foram liberados.") +
                " As notas permaneceram preservadas.");
            return loadItems();
        }).catch(function (error) {
            button.disabled = false;
            setFeedback("error", "Não foi possível desfazer", error.message);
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
        details.push("unidade " + product.unit);
        chip.appendChild(title);
        chip.appendChild(element("span", "planning-product-meta",
            details.join(" · ")));
        var actions = element("div", "planning-product-actions");
        var editUnit = element("button", "text-button", "Editar unidade");
        editUnit.type = "button";
        editUnit.addEventListener("click", function () {
            openProductUnitEditor(chip, product, editUnit);
        });
        actions.appendChild(editUnit);
        var editProduct = element("a", "text-button", "Editar cadastro");
        editProduct.href = "/produtos/" + product.id;
        actions.appendChild(editProduct);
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
        var sourceArea = element("div", "planning-product-sources");
        sourceArea.appendChild(element("strong", "",
            "Descrições encontradas nas compras"));
        if (!product.purchaseSources || product.purchaseSources.length === 0) {
            sourceArea.appendChild(element("span", "code-empty",
                "Nenhuma descrição fiscal associada."));
        } else {
            var sourceList = element("ol", "");
            product.purchaseSources.forEach(function (source) {
                var sourceItem = element("li", "");
                var sourceCopy = element("div", "planning-source-copy");
                sourceCopy.appendChild(element("span", "planning-source-description",
                    source.receiptDescription));
                var sourceMeta = [];
                if (source.merchantName) sourceMeta.push(source.merchantName);
                if (source.merchantCode) sourceMeta.push("código " + source.merchantCode);
                sourceMeta.push(source.occurrenceCount + (source.occurrenceCount === 1 ?
                    " ocorrência" : " ocorrências"));
                sourceCopy.appendChild(element("span", "planning-source-meta",
                    sourceMeta.join(" · ")));
                sourceItem.appendChild(sourceCopy);
                if (source.merchantCode) {
                    var release = element(
                        "button", "text-button danger", "Desfazer associação");
                    release.type = "button";
                    release.addEventListener("click", function () {
                        releasePurchaseSource(product, source, release);
                    });
                    sourceItem.appendChild(release);
                }
                sourceList.appendChild(sourceItem);
            });
            sourceArea.appendChild(sourceList);
        }
        chip.appendChild(sourceArea);
        return chip;
    }

    function openProductUnitEditor(chip, product, trigger) {
        var current = chip.querySelector(".planning-unit-editor");
        if (current) {
            current.remove();
            trigger.disabled = false;
            return;
        }
        trigger.disabled = true;
        var form = element("form", "planning-unit-editor");
        var label = element("label", "");
        label.appendChild(element("span", "", "Unidade padr\u00e3o"));
        var input = element("input", "");
        input.name = "unit";
        input.value = product.unit;
        input.required = true;
        input.maxLength = 20;
        input.autocomplete = "off";
        label.appendChild(input);
        form.appendChild(label);
        var buttons = element("div", "planning-unit-editor-actions");
        var save = element("button", "primary-small", "Salvar unidade");
        save.type = "submit";
        buttons.appendChild(save);
        var cancel = element("button", "text-button", "Cancelar");
        cancel.type = "button";
        cancel.addEventListener("click", function () {
            form.remove();
            trigger.disabled = false;
        });
        buttons.appendChild(cancel);
        form.appendChild(buttons);
        form.addEventListener("submit", function (event) {
            event.preventDefault();
            save.disabled = true;
            postForm("/api/v1/products/" + product.id + "/unit/update", {
                unit: input.value.trim()
            }).then(function (updated) {
                setFeedback("success", "Unidade atualizada",
                    updated.name + " agora usa " + updated.unit + " como unidade padr\u00e3o.");
                return loadItems();
            }).catch(function (error) {
                save.disabled = false;
                setFeedback("error", "N\u00e3o foi poss\u00edvel atualizar a unidade", error.message);
            });
        });
        chip.insertBefore(form, chip.querySelector(".planning-product-sources"));
        input.focus();
        input.select();
    }

    function itemCard(item) {
        var row = element("li", "planning-card");
        row.appendChild(itemImage(item));
        var content = element("div", "planning-card-content");
        var heading = element("div", "planning-card-heading");
        var title = element("div", "");
        if (item.printable) {
            title.appendChild(element("code", "planning-code", item.internalCode));
        } else {
            title.appendChild(element("span", "purchase-badge", "Somente catálogo"));
        }
        title.appendChild(element("h3", "", item.name));
        var actions = element("div", "catalog-card-actions");
        var associate = element("button", "secondary-action", "Associar produto");
        associate.type = "button";
        associate.addEventListener("click", function () { openAssociation(item); });
        var edit = element("button", "text-button", "Editar");
        edit.type = "button";
        edit.addEventListener("click", function () { openEdit(item); });
        actions.appendChild(associate);
        if (item.products.length > 0) {
            var standardizeUnits = element(
                "button", "text-button", "Padronizar unidades");
            standardizeUnits.type = "button";
            standardizeUnits.addEventListener("click", function () {
                openUnitStandardizer(item, content, standardizeUnits);
            });
            actions.appendChild(standardizeUnits);
        }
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
        meta.push("unidade " + item.unit);
        meta.push(item.printable ? "imprimível" : "não imprimível");
        var sourceLabel = item.priceSource === "manual" ? "manual" :
            (item.priceSource === "historical" ? "média histórica" :
                "referência inicial");
        meta.push("previsão " + money(item.plannedPriceCents) +
            " (" + sourceLabel + ")");
        if (item.averagePaidPriceCents !== null) {
            meta.push(item.historicalPriceCount + (item.historicalPriceCount === 1 ?
                " preço na média" : " preços na média"));
        }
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

    function openUnitStandardizer(item, content, trigger) {
        var current = content.querySelector(".planning-unit-standardizer");
        if (current) {
            current.remove();
            trigger.disabled = false;
            return;
        }
        trigger.disabled = true;
        var primary = item.products.filter(function (product) {
            return product.id === item.primaryProductId;
        })[0];
        var targetUnit = primary ? primary.unit : item.unit;
        var panel = element("form", "planning-unit-standardizer");
        var heading = element("div", "planning-unit-standardizer-heading");
        var headingCopy = element("div", "");
        headingCopy.appendChild(element("strong", "", "Padronizar unidades dos produtos"));
        headingCopy.appendChild(element("span", "",
            "Selecione os cadastros usando as descri\u00e7\u00f5es originais das NFC-e como refer\u00eancia."));
        heading.appendChild(headingCopy);
        var close = element("button", "text-button", "Fechar");
        close.type = "button";
        close.addEventListener("click", function () {
            panel.remove();
            trigger.disabled = false;
        });
        heading.appendChild(close);
        panel.appendChild(heading);

        var target = element("label", "planning-unit-target");
        target.appendChild(element("span", "", "Unidade de destino"));
        var targetInput = element("input", "");
        targetInput.name = "unit";
        targetInput.value = targetUnit;
        targetInput.required = true;
        targetInput.maxLength = 20;
        targetInput.autocomplete = "off";
        target.appendChild(targetInput);
        var suggestion = "Categoria: " + item.unit;
        if (primary) suggestion += " \u00b7 produto principal: " + primary.unit;
        target.appendChild(element("small", "", suggestion));
        panel.appendChild(target);

        var selectAllLabel = element("label", "planning-unit-select-all");
        var selectAll = element("input", "");
        selectAll.type = "checkbox";
        selectAllLabel.appendChild(selectAll);
        selectAllLabel.appendChild(element("span", "", "Selecionar todos os produtos"));
        panel.appendChild(selectAllLabel);

        var choices = element("div", "planning-unit-choices");
        var checkboxes = [];
        item.products.forEach(function (product) {
            var choice = element("label", "planning-unit-choice");
            var checkbox = element("input", "");
            checkbox.type = "checkbox";
            checkbox.value = String(product.id);
            checkbox.checked = product.unit !== targetUnit;
            checkboxes.push(checkbox);
            choice.appendChild(checkbox);
            var copy = element("span", "planning-unit-choice-copy");
            var productTitle = product.name + " \u00b7 unidade atual " + product.unit;
            if (product.id === item.primaryProductId) productTitle += " \u00b7 principal";
            copy.appendChild(element("strong", "", productTitle));
            var descriptions = (product.purchaseSources || []).map(function (source) {
                return source.receiptDescription;
            }).filter(function (description, index, values) {
                return description && values.indexOf(description) === index;
            });
            var reference = descriptions.length === 0 ?
                "Sem descri\u00e7\u00e3o fiscal associada." :
                "Na NFC-e: " + descriptions.slice(0, 3).join(" / ") +
                    (descriptions.length > 3 ?
                        " / +" + (descriptions.length - 3) + " descri\u00e7\u00f5es" : "");
            copy.appendChild(element("small", "", reference));
            choice.appendChild(copy);
            choices.appendChild(choice);
        });
        panel.appendChild(choices);

        var footer = element("div", "planning-unit-standardizer-footer");
        footer.appendChild(element("span", "",
            "As unidades registradas nas notas fiscais n\u00e3o ser\u00e3o alteradas."));
        var save = element("button", "primary-small", "Aplicar aos selecionados");
        save.type = "submit";
        footer.appendChild(save);
        panel.appendChild(footer);

        function updateSelectionState() {
            var selectedCount = checkboxes.filter(function (checkbox) {
                return checkbox.checked;
            }).length;
            save.disabled = selectedCount === 0;
            selectAll.checked = selectedCount === checkboxes.length;
            selectAll.indeterminate = selectedCount > 0 && selectedCount < checkboxes.length;
        }
        checkboxes.forEach(function (checkbox) {
            checkbox.addEventListener("change", updateSelectionState);
        });
        selectAll.addEventListener("change", function () {
            checkboxes.forEach(function (checkbox) {
                checkbox.checked = selectAll.checked;
            });
            updateSelectionState();
        });
        updateSelectionState();

        panel.addEventListener("submit", function (event) {
            event.preventDefault();
            var selected = checkboxes.filter(function (checkbox) {
                return checkbox.checked;
            }).map(function (checkbox) { return checkbox.value; });
            if (selected.length === 0) return;
            var unit = targetInput.value.trim();
            if (!window.confirm("Aplicar " + unit + " a " + selected.length +
                    (selected.length === 1 ? " produto selecionado?" :
                        " produtos selecionados?") +
                    " Os dados originais das NFC-e ser\u00e3o preservados.")) return;
            save.disabled = true;
            postForm("/api/v1/categories/" + item.id + "/products/units/update", {
                productIds: selected.join(","),
                unit: unit
            }).then(function () {
                setFeedback("success", "Unidades padronizadas",
                    selected.length + (selected.length === 1 ?
                        " produto foi atualizado." : " produtos foram atualizados."));
                return loadItems();
            }).catch(function (error) {
                save.disabled = false;
                setFeedback("error", "N\u00e3o foi poss\u00edvel padronizar", error.message);
            });
        });

        var productsTitle = content.querySelector(".planning-alternatives-title");
        content.insertBefore(panel, productsTitle);
        targetInput.focus();
        targetInput.select();
    }

    function searchableText(item) {
        var values = [
            item.internalCode, item.name, item.unit
        ];
        item.products.forEach(function (product) {
            values.push(product.name, product.brand, product.category,
                product.primaryCode);
            (product.purchaseSources || []).forEach(function (source) {
                values.push(source.receiptDescription, source.merchantName,
                    source.merchantCode);
            });
        });
        return values.filter(Boolean).join(" ").toLocaleLowerCase("pt-BR");
    }

    function render(data) {
        latestData = data;
        var allActiveItems = data.categories.filter(function (item) { return item.active; });
        var query = planningListQuery.value.trim().toLocaleLowerCase("pt-BR");
        items = allActiveItems.filter(function (item) {
            return query.length === 0 || searchableText(item).indexOf(query) >= 0;
        });
        list.textContent = "";
        items.forEach(function (item) { list.appendChild(itemCard(item)); });
        document.getElementById("planningCount").textContent = String(data.activeCount);
        document.getElementById("planningSummary").textContent = query.length > 0 ?
            items.length + " de " + allActiveItems.length + " categorias encontradas" :
            data.printableCount + " imprimíveis de " +
                data.maximumActiveItems + " posições";
        clearPlanningSearch.hidden = query.length === 0;
        document.getElementById("planningEmptyTitle").textContent = query.length > 0 ?
            "Nenhuma categoria encontrada" : "Nenhuma categoria";
        document.getElementById("planningEmptyText").textContent = query.length > 0 ?
            "Tente outro nome, código SHOP ou produto real associado." :
            "Crie a primeira categoria da lista.";
        empty.hidden = items.length !== 0;
        status.hidden = true;
        connection.classList.remove("offline");
        connectionText.textContent = "Conectado";
    }

    function loadItems() {
        return fetch("/api/v1/categories", { cache: "no-store" })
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
            postForm("/api/v1/categories/" + selectedAssociationItem.id +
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
        form.appendChild(field("Unidade", "unit", candidate.unit || "UN", true));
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
            postForm("/api/v1/categories/" + selectedAssociationItem.id +
                    "/pending-items/create-product", {
                pendingItemId: candidate.id,
                name: name,
                brand: data.get("brand"),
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
                unit: unitInput.value.trim(),
                manualPriceCents: manualPriceEnabled.checked ?
                    centsFromInput(priceInput.value) : "",
                printable: printableInput.checked ? "1" : "0"
            };
        } catch (error) {
            setFeedback("error", "Verifique os dados", error.message);
            return;
        }
        if (!window.confirm((id ? "Salvar as alterações de “" : "Criar a categoria “") +
                values.name + "”?")) return;
        saveButton.disabled = true;
        postForm(id ? "/api/v1/categories/" + id + "/update" :
            "/api/v1/categories", values).then(function (saved) {
            setFeedback("success", id ? "Categoria atualizada" : "Categoria criada",
                (saved.printable ? saved.internalCode + " · " : "") + saved.name);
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
    manualPriceEnabled.addEventListener("change", function () {
        priceField.hidden = !manualPriceEnabled.checked;
        if (manualPriceEnabled.checked) priceInput.focus();
    });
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
