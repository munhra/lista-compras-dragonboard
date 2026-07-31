(function () {
    "use strict";

    var PAGE_SIZE = 20;
    var offset = 0;
    var scope = "available";
    var loading = false;
    var reloadRequested = false;
    var pendingList = document.getElementById("pendingList");
    var pendingCount = document.getElementById("pendingCount");
    var pendingStatus = document.getElementById("pendingStatus");
    var pendingEmpty = document.getElementById("pendingEmpty");
    var loadMore = document.getElementById("loadMorePending");
    var feedback = document.getElementById("associationFeedback");
    var connection = document.querySelector(".connection");
    var connectionText = document.getElementById("connectionText");
    var purchasedQuery = document.getElementById("purchasedQuery");
    var clearPurchasedSearch = document.getElementById("clearPurchasedSearch");
    var availablePurchasedItems = document.getElementById("availablePurchasedItems");
    var allPurchasedItems = document.getElementById("allPurchasedItems");

    function money(cents) {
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

    function quantity(value) {
        var numeric = Number(value);
        if (!isFinite(numeric)) return value;
        return numeric.toLocaleString("pt-BR", {
            minimumFractionDigits: 0,
            maximumFractionDigits: 3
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

    function setFeedback(kind, title, detail) {
        feedback.hidden = false;
        feedback.className = "import-status " + kind;
        feedback.textContent = "";
        feedback.appendChild(element("strong", "", title));
        if (detail) feedback.appendChild(element("p", "", detail));
        feedback.scrollIntoView({ behavior: "smooth", block: "nearest" });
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

    function reloadPending(result) {
        setFeedback("success",
            result.createdProduct ? "Produto criado e associado" : "Associação confirmada",
            result.productName + " · " +
            plural(result.linkedItemCount, "item vinculado", "itens vinculados"));
        reloadList("Atualizando produtos comprados…");
    }

    function reloadList(message) {
        if (loading) {
            reloadRequested = true;
            return;
        }
        offset = 0;
        pendingList.textContent = "";
        loadMore.hidden = true;
        pendingStatus.hidden = false;
        pendingStatus.className = "history-status";
        pendingStatus.textContent = message || "Pesquisando produtos comprados…";
        loadPage();
    }

    function associate(item, product, button) {
        if (!window.confirm("Associar “" + item.receiptDescription +
                "” ao produto “" + product.name + "”?")) return;
        button.disabled = true;
        postForm("/api/v1/pending-items/" + item.id + "/associate", {
            productId: product.id
        }).then(reloadPending).catch(function (error) {
            button.disabled = false;
            setFeedback("error", "Não foi possível associar", error.message);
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
                setFeedback("error", "Verifique os dados", error.message);
                return;
            }
            if (!window.confirm("Criar o produto real “" + name +
                    "” e associar este item?")) return;
            submit.classList.add("disabled");
            submit.disabled = true;
            postForm("/api/v1/pending-items/" + item.id + "/create-product", {
                name: name,
                brand: data.get("brand"),
                categoryId: categoryCombobox.value(),
                unit: data.get("unit")
            }).then(reloadPending).catch(function (error) {
                submit.classList.remove("disabled");
                submit.disabled = false;
                setFeedback("error", "Não foi possível criar o produto", error.message);
            });
        });
        editor.appendChild(form);
        window.setTimeout(function () {
            form.querySelector("input").focus();
        }, 0);
        return editor;
    }

    function pendingElement(item) {
        var row = element("li", "pending-card");
        var heading = element("div", "pending-heading");
        var title = element("div", "");
        title.appendChild(element("h3", "", item.receiptDescription));
        title.appendChild(element("p", "",
            (item.merchantName || "Estabelecimento sem nome") + " · CNPJ " +
            cnpj(item.merchantCnpj)));
        heading.appendChild(title);
        heading.appendChild(element("span", "purchase-badge warning", "A associar"));
        row.appendChild(heading);
        if (item.productId) {
            heading.lastChild.className = "purchase-badge success";
            heading.lastChild.textContent = "Associado";
        }

        var snapshot = element("div", "pending-snapshot");
        var codes = element("div", "pending-codes");
        codes.appendChild(element("span", "",
            "Código do estabelecimento: " + (item.merchantCode || "não informado")));
        codes.appendChild(element("span", "",
            "GTIN informado: " + (item.reportedGtin || "não informado")));
        codes.appendChild(element("a", "", "Ver compra ›"));
        codes.lastChild.href = "/compras/" + item.purchaseId;
        if (item.productId) {
            var productLink = element("a", "",
                "Produto associado: " + (item.productName || ("#" + item.productId)));
            productLink.href = "/produtos/" + item.productId;
            codes.appendChild(productLink);
        }
        if (item.categoryId) {
            var categoryLink = element("a", "",
                "Categoria: " + (item.categoryName || ("#" + item.categoryId)));
            categoryLink.href = "/categorias";
            codes.appendChild(categoryLink);
        }
        snapshot.appendChild(codes);
        var values = element("div", "pending-values");
        values.appendChild(element("strong", "", money(item.totalCents)));
        values.appendChild(element("span", "",
            quantity(item.quantity) + " " + item.unit + " × " +
            money(item.unitPriceCents)));
        values.appendChild(element("span", "",
            dateTime(item.issuedAt || item.importedAt)));
        snapshot.appendChild(values);
        row.appendChild(snapshot);

        var actions = element("div", "pending-actions");
        if (item.productId) {
            var openProduct = element("a", "secondary-action", "Abrir produto");
            openProduct.href = "/produtos/" + item.productId;
            actions.appendChild(openProduct);
            if (item.categoryId) {
                var openCategory = element("a", "secondary-action", "Abrir categoria");
                openCategory.href = "/categorias";
                actions.appendChild(openCategory);
            }
            row.appendChild(actions);
            return row;
        }
        var searchButton = element("button", "primary-action", "Associar produto existente");
        var createButton = element("button", "secondary-action", "Criar novo produto");
        searchButton.type = "button";
        createButton.type = "button";
        actions.appendChild(searchButton);
        actions.appendChild(createButton);
        row.appendChild(actions);

        var editorHost = element("div", "editor-host");
        row.appendChild(editorHost);
        searchButton.addEventListener("click", function () {
            editorHost.textContent = "";
            editorHost.appendChild(searchEditor(item));
        });
        createButton.addEventListener("click", function () {
            editorHost.textContent = "";
            editorHost.appendChild(createEditor(item));
        });
        return row;
    }

    function renderPage(data) {
        data.items.forEach(function (item) {
            pendingList.appendChild(pendingElement(item));
        });
        offset += data.items.length;
        pendingCount.textContent = plural(data.totalCount, "produto disponível",
            "produtos disponíveis");
        var hasQuery = purchasedQuery.value.trim().length > 0;
        clearPurchasedSearch.hidden = !hasQuery;
        document.getElementById("purchasedEmptyTitle").textContent = hasQuery ?
            "Nenhum produto encontrado" : "Nenhum produto aguardando associação";
        document.getElementById("purchasedEmptyText").textContent = hasQuery ?
            "Tente outro nome, estabelecimento, GTIN ou código." :
            "Todos os produtos importados já estão ligados ao catálogo concreto.";
        pendingEmpty.hidden = data.totalCount !== 0;
        if (scope === "all") {
            pendingCount.textContent = plural(data.totalCount,
                "produto extra\u00eddo", "produtos extra\u00eddos");
            document.getElementById("purchasedEmptyTitle").textContent = hasQuery ?
                "Nenhum produto encontrado" : "Nenhum produto extra\u00eddo";
            document.getElementById("purchasedEmptyText").textContent = hasQuery ?
                "Tente outro nome, estabelecimento, GTIN ou c\u00f3digo." :
                "As compras ativas ainda n\u00e3o possuem itens importados.";
        }
        pendingStatus.hidden = true;
        loadMore.hidden = !data.hasMore;
        loadMore.textContent = "Carregar mais itens";
        connection.classList.remove("offline");
        connectionText.textContent = "Conectado";
    }

    function loadPage() {
        if (loading) return;
        loading = true;
        loadMore.disabled = true;
        fetch("/api/v1/pending-items?limit=" + PAGE_SIZE + "&offset=" + offset +
                "&scope=" + scope +
                "&q=" + encodeURIComponent(purchasedQuery.value.trim()), {
            cache: "no-store"
        }).then(responseJson).then(renderPage).catch(function (error) {
            pendingStatus.hidden = false;
            pendingStatus.className = "history-status error";
            pendingStatus.textContent = error.message;
            loadMore.hidden = false;
            loadMore.textContent = "Tentar novamente";
            connection.classList.add("offline");
            connectionText.textContent = "Sem conexão";
        }).then(function () {
            loading = false;
            loadMore.disabled = false;
            if (reloadRequested) {
                reloadRequested = false;
                reloadList();
            }
        });
    }

    function selectScope(nextScope) {
        if (scope === nextScope) return;
        scope = nextScope;
        var showingAll = scope === "all";
        availablePurchasedItems.classList.toggle("active", !showingAll);
        availablePurchasedItems.setAttribute("aria-selected", String(!showingAll));
        allPurchasedItems.classList.toggle("active", showingAll);
        allPurchasedItems.setAttribute("aria-selected", String(showingAll));
        document.getElementById("associationIntroTitle").textContent = showingAll ?
            "Todos os produtos extra\u00eddos das notas" :
            "Produtos dispon\u00edveis para associa\u00e7\u00e3o";
        document.getElementById("associationIntroText").textContent = showingAll ?
            "Consulte todos os itens preservados nas NFC-e ativas e veja quais j\u00e1 possuem produto e categoria associados." :
            "Estes produtos foram encontrados nas notas e ainda n\u00e3o possuem um produto concreto confirmado. Pesquise o cat\u00e1logo primeiro e crie um produto somente quando tiver certeza de que ele ainda n\u00e3o existe.";
        document.getElementById("pendingTitle").textContent = showingAll ?
            "Todos os produtos extra\u00eddos" :
            "Dispon\u00edveis para associa\u00e7\u00e3o";
        reloadList(showingAll ?
            "Consultando todos os produtos extra\u00eddos\u2026" :
            "Consultando produtos dispon\u00edveis para associa\u00e7\u00e3o\u2026");
    }

    document.getElementById("purchasedSearchForm").addEventListener(
        "submit", function (event) {
            event.preventDefault();
            reloadList();
        });
    clearPurchasedSearch.addEventListener("click", function () {
        purchasedQuery.value = "";
        reloadList("Consultando todos os produtos comprados…");
    });
    availablePurchasedItems.addEventListener("click", function () {
        selectScope("available");
    });
    allPurchasedItems.addEventListener("click", function () {
        selectScope("all");
    });
    loadMore.addEventListener("click", loadPage);
    loadPage();
}());
