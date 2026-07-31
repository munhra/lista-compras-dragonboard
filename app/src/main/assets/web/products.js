(function () {
    "use strict";

    var PAGE_SIZE = 24;
    var offset = 0;
    var loading = false;
    var reloadRequested = false;
    var catalogList = document.getElementById("catalogList");
    var catalogCount = document.getElementById("catalogCount");
    var catalogStatus = document.getElementById("catalogStatus");
    var catalogEmpty = document.getElementById("catalogEmpty");
    var loadMore = document.getElementById("loadMoreProducts");
    var queryInput = document.getElementById("catalogQuery");
    var filterSelect = document.getElementById("catalogFilter");
    var feedback = document.getElementById("catalogFeedback");
    var editor = document.getElementById("productEditor");
    var editorTitle = document.getElementById("productEditorTitle");
    var form = document.getElementById("productForm");
    var editingId = document.getElementById("editingProductId");
    var nameInput = document.getElementById("productFormName");
    var brandInput = document.getElementById("productFormBrand");
    var categoryCombobox = window.DragonCategoryCombobox.create(
        document.getElementById("productFormCategory"), {
            inputName: "categoryId",
            ariaLabel: "Categoria do produto",
            placeholder: "Digite para pesquisar categorias"
        });
    var unitInput = document.getElementById("productFormUnit");
    var priceInput = document.getElementById("productFormPrice");
    var gtinField = document.getElementById("productGtinField");
    var gtinInput = document.getElementById("productFormGtin");
    var saveButton = document.getElementById("saveProductButton");
    var connection = document.querySelector(".connection");
    var connectionText = document.getElementById("connectionText");

    function money(cents) {
        return (cents / 100).toLocaleString("pt-BR", {
            style: "currency", currency: "BRL"
        });
    }

    function plural(count, singular, pluralForm) {
        return count + " " + (count === 1 ? singular : pluralForm);
    }

    function element(tag, className, text) {
        var node = document.createElement(tag);
        if (className) node.className = className;
        if (typeof text !== "undefined") node.textContent = text;
        return node;
    }

    function initials(name) {
        var words = name.trim().split(/\s+/);
        return (words[0].charAt(0) +
            (words.length > 1 ? words[1].charAt(0) : "")).toUpperCase();
    }

    function centsFromInput(value) {
        var normalized = value.trim();
        if (normalized.indexOf(",") >= 0) {
            normalized = normalized.replace(/\./g, "").replace(",", ".");
        }
        if (normalized === "") return 0;
        var amount = Number(normalized);
        if (!isFinite(amount) || amount < 0) throw new Error("Preço de referência inválido");
        return Math.round(amount * 100);
    }

    function priceInputValue(cents) {
        return (cents / 100).toFixed(2).replace(".", ",");
    }

    function setFeedback(kind, title, detail) {
        feedback.hidden = false;
        feedback.className = "import-status " + kind;
        feedback.textContent = "";
        feedback.appendChild(element("strong", "", title));
        if (detail) feedback.appendChild(element("p", "", detail));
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
            body.set(name, values[name] === null ? "" : values[name]);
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

    function productImage(product) {
        var visual = element("div", "catalog-product-image");
        var placeholder = element("div", "catalog-image-placeholder", initials(product.name));
        visual.appendChild(placeholder);
        if (product.imageUrl) {
            var image = document.createElement("img");
            image.src = product.imageUrl;
            image.alt = "Imagem de " + product.name;
            image.addEventListener("load", function () {
                placeholder.hidden = true;
            });
            image.addEventListener("error", function () {
                image.hidden = true;
                placeholder.hidden = false;
            });
            visual.appendChild(image);
        }
        return visual;
    }

    function badge(text, kind) {
        return element("span", "purchase-badge" + (kind ? " " + kind : ""), text);
    }

    function productElement(product) {
        var row = element("li", "catalog-product-card");
        var detailsLink = element("a", "catalog-product-link");
        detailsLink.href = "/produtos/" + product.id;
        detailsLink.appendChild(productImage(product));

        var content = element("div", "catalog-product-content");
        var badges = element("div", "catalog-product-badges");
        if (!product.hasImage) badges.appendChild(badge("Sem imagem", "warning"));
        if (product.incomplete) badges.appendChild(badge("Dados incompletos", "warning"));
        if (product.hasImage && !product.incomplete) badges.appendChild(badge("Cadastro completo", "success"));
        content.appendChild(badges);
        content.appendChild(element("h3", "", product.name));
        var meta = [];
        if (product.brand) meta.push(product.brand);
        if (product.category) meta.push(product.category);
        meta.push("unidade " + product.unit);
        content.appendChild(element("p", "catalog-product-meta", meta.join(" · ")));
        content.appendChild(element("p", "catalog-primary-code",
            product.primaryGtin ? "GTIN " + product.primaryGtin : "Sem GTIN"));

        var counts = element("div", "catalog-counts");
        counts.appendChild(element("span", "",
            plural(product.gtinCount, "GTIN", "GTINs")));
        counts.appendChild(element("span", "",
            plural(product.merchantCodeCount, "código de loja", "códigos de loja")));
        counts.appendChild(element("span", "",
            plural(product.purchaseOccurrenceCount, "compra", "compras")));
        content.appendChild(counts);
        detailsLink.appendChild(content);
        row.appendChild(detailsLink);

        var footer = element("div", "catalog-card-footer");
        var price = element("div", "");
        price.appendChild(element("span", "", "Preço de referência"));
        price.appendChild(element("strong", "", money(product.plannedPriceCents)));
        var actions = element("div", "catalog-card-actions");
        var detailButton = element("a", "secondary-action", "Detalhes");
        detailButton.href = "/produtos/" + product.id;
        var editButton = element("button", "text-button", "Editar");
        editButton.type = "button";
        editButton.addEventListener("click", function () { openEdit(product); });
        actions.appendChild(detailButton);
        actions.appendChild(editButton);
        footer.appendChild(price);
        footer.appendChild(actions);
        row.appendChild(footer);
        return row;
    }

    function resetEditor() {
        form.reset();
        categoryCombobox.clear();
        editingId.value = "";
        unitInput.value = "UN";
        priceInput.value = "0,00";
        gtinField.hidden = false;
        editorTitle.textContent = "Cadastrar produto";
        saveButton.textContent = "Cadastrar produto";
    }

    function showEditor() {
        editor.hidden = false;
        editor.scrollIntoView({ behavior: "smooth", block: "start" });
        window.setTimeout(function () { nameInput.focus(); }, 0);
    }

    function openCreate() {
        resetEditor();
        showEditor();
    }

    function openEdit(product) {
        resetEditor();
        editingId.value = String(product.id);
        nameInput.value = product.name;
        brandInput.value = product.brand || "";
        categoryCombobox.setSelection(product.categoryId ? {
            id: product.categoryId,
            name: product.category,
            printable: false
        } : null);
        unitInput.value = product.unit;
        priceInput.value = priceInputValue(product.plannedPriceCents);
        gtinField.hidden = true;
        editorTitle.textContent = "Editar produto";
        saveButton.textContent = "Salvar alterações";
        showEditor();
    }

    function closeEditor() {
        editor.hidden = true;
        resetEditor();
    }

    function reloadCatalog() {
        if (loading) {
            reloadRequested = true;
            return;
        }
        offset = 0;
        catalogList.textContent = "";
        loadMore.hidden = true;
        catalogStatus.hidden = false;
        catalogStatus.className = "history-status";
        catalogStatus.textContent = "Atualizando catálogo…";
        loadPage();
    }

    function renderPage(data) {
        data.products.forEach(function (product) {
            catalogList.appendChild(productElement(product));
        });
        offset += data.products.length;
        catalogCount.textContent = plural(data.totalCount, "produto encontrado",
            "produtos encontrados");
        catalogEmpty.hidden = data.totalCount !== 0;
        catalogStatus.hidden = true;
        loadMore.hidden = !data.hasMore;
        loadMore.textContent = "Carregar mais produtos";
        connection.classList.remove("offline");
        connectionText.textContent = "Conectado";
    }

    function loadPage() {
        if (loading) return;
        loading = true;
        loadMore.disabled = true;
        var url = "/api/v1/products?limit=" + PAGE_SIZE + "&offset=" + offset +
            "&filter=" + encodeURIComponent(filterSelect.value) +
            "&query=" + encodeURIComponent(queryInput.value.trim());
        fetch(url, { cache: "no-store" }).then(responseJson).then(renderPage)
            .catch(function (error) {
                catalogStatus.hidden = false;
                catalogStatus.className = "history-status error";
                catalogStatus.textContent = error.message;
                loadMore.hidden = false;
                loadMore.textContent = "Tentar novamente";
                connection.classList.add("offline");
                connectionText.textContent = "Sem conexão";
            }).then(function () {
                loading = false;
                loadMore.disabled = false;
                if (reloadRequested) {
                    reloadRequested = false;
                    reloadCatalog();
                }
            });
    }

    form.addEventListener("submit", function (event) {
        event.preventDefault();
        var id = editingId.value;
        var values;
        try {
            categoryCombobox.validate();
            values = {
                name: nameInput.value.trim(),
                brand: brandInput.value.trim(),
                categoryId: categoryCombobox.value(),
                unit: unitInput.value.trim(),
                plannedPriceCents: centsFromInput(priceInput.value),
                gtin: id ? "" : gtinInput.value.trim()
            };
        } catch (error) {
            setFeedback("error", "Verifique os dados", error.message);
            return;
        }
        var action = id ? "salvar as alterações de" : "criar";
        if (!window.confirm("Deseja " + action + " “" + values.name + "”?")) return;
        saveButton.classList.add("disabled");
        saveButton.disabled = true;
        postForm(id ? "/api/v1/products/" + id + "/update" : "/api/v1/products", values)
            .then(function (result) {
                setFeedback("success",
                    result.created ? "Produto cadastrado" : "Produto atualizado",
                    result.name + " foi salvo no catálogo de produtos reais.");
                closeEditor();
                reloadCatalog();
            }).catch(function (error) {
                setFeedback("error", "Não foi possível salvar", error.message);
            }).then(function () {
                saveButton.classList.remove("disabled");
                saveButton.disabled = false;
            });
    });

    document.getElementById("catalogSearchForm").addEventListener("submit", function (event) {
        event.preventDefault();
        reloadCatalog();
    });
    filterSelect.addEventListener("change", reloadCatalog);
    document.getElementById("newProductButton").addEventListener("click", openCreate);
    document.getElementById("cancelProductEdit").addEventListener("click", closeEditor);
    loadMore.addEventListener("click", loadPage);
    loadPage();
}());
