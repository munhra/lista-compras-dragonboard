(function () {
    "use strict";

    var productStatus = document.getElementById("productStatus");
    var productContent = document.getElementById("productContent");
    var connection = document.querySelector(".connection");
    var connectionText = document.getElementById("connectionText");
    var activeProductId = null;
    var productImageFile = document.getElementById("productImageFile");
    var saveProductImage = document.getElementById("saveProductImage");
    var removeProductImage = document.getElementById("removeProductImage");
    var productImageFeedback = document.getElementById("productImageFeedback");
    var deleteProductButton = document.getElementById("deleteProductButton");
    var productDeletionFeedback = document.getElementById("productDeletionFeedback");
    var activeDeletionImpact = null;
    var activeProductName = "";
    var productDetailsForm = document.getElementById("productDetailsForm");
    var productEditName = document.getElementById("productEditName");
    var productEditBrand = document.getElementById("productEditBrand");
    var productEditUnit = document.getElementById("productEditUnit");
    var productEditPrice = document.getElementById("productEditPrice");
    var saveProductDetails = document.getElementById("saveProductDetails");
    var productEditFeedback = document.getElementById("productEditFeedback");
    var productEditCategory = window.DragonCategoryCombobox.create(
        document.getElementById("productEditCategory"), {
            inputName: "categoryId",
            ariaLabel: "Categoria do produto",
            placeholder: "Digite para pesquisar categorias"
        });

    function money(cents) {
        if (cents === null || typeof cents === "undefined") return "Não informado";
        return (cents / 100).toLocaleString("pt-BR", {
            style: "currency", currency: "BRL"
        });
    }

    function priceInputValue(cents) {
        return (cents / 100).toFixed(2).replace(".", ",");
    }

    function centsFromInput(value) {
        var normalized = value.trim();
        if (normalized.indexOf(",") >= 0) {
            normalized = normalized.replace(/\./g, "").replace(",", ".");
        }
        if (normalized === "") return 0;
        var amount = Number(normalized);
        if (!isFinite(amount) || amount < 0) {
            throw new Error("Preço de referência inválido");
        }
        return Math.round(amount * 100);
    }

    function dateTime(milliseconds) {
        if (!milliseconds) return "Data não informada";
        return new Date(milliseconds).toLocaleString("pt-BR", {
            day: "2-digit",
            month: "short",
            year: "numeric",
            hour: "2-digit",
            minute: "2-digit"
        });
    }

    function dateOnly(value) {
        if (!value) return "";
        var parsed = new Date(value + "T12:00:00");
        if (isNaN(parsed.getTime())) return value;
        return parsed.toLocaleDateString("pt-BR");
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

    function initials(name) {
        var words = name.trim().split(/\s+/);
        return (words[0].charAt(0) +
            (words.length > 1 ? words[1].charAt(0) : "")).toUpperCase();
    }

    function renderCodes(containerId, codes, emptyMessage) {
        var container = document.getElementById(containerId);
        if (codes.length === 0) {
            container.appendChild(element("span", "code-empty", emptyMessage));
            return;
        }
        codes.forEach(function (code) {
            container.appendChild(element("span", "code-chip", code));
        });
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
        Object.keys(values).forEach(function (name) { body.set(name, values[name]); });
        return fetch(url, {
            method: "POST",
            headers: {
                "Content-Type": "application/x-www-form-urlencoded;charset=UTF-8",
                "X-DragonBoard-Request": "1"
            },
            body: body.toString()
        }).then(responseJson);
    }

    function gtinFeedback(message, error) {
        var feedback = document.getElementById("gtinFeedback");
        feedback.hidden = false;
        feedback.className = "inline-feedback" + (error ? " error" : "");
        feedback.textContent = message;
    }

    function mutateGtin(action, gtin, successMessage) {
        return postForm("/api/v1/products/" + activeProductId + "/gtins/" + action, {
            gtin: gtin
        }).then(function (result) {
            renderGtins(result.gtins, result.primaryGtin);
            gtinFeedback(successMessage, false);
            return result;
        }).catch(function (error) {
            gtinFeedback(error.message, true);
            throw error;
        });
    }

    function renderGtins(gtins, primaryGtin) {
        var container = document.getElementById("gtinList");
        container.textContent = "";
        container.className = "gtin-management-list";
        if (gtins.length === 0) {
            container.appendChild(element("span", "code-empty", "Nenhum GTIN associado"));
            return;
        }
        gtins.forEach(function (gtin) {
            var row = element("div", "gtin-management-row");
            var code = element("div", "gtin-code", gtin);
            if (gtin === primaryGtin) {
                code.appendChild(element("span", "gtin-primary", "Principal"));
            }
            var actions = element("div", "gtin-actions");
            if (gtin !== primaryGtin) {
                var primary = element("button", "text-button", "Tornar principal");
                primary.type = "button";
                primary.addEventListener("click", function () {
                    if (!window.confirm("Usar " + gtin + " como GTIN principal?")) return;
                    primary.disabled = true;
                    mutateGtin("primary", gtin, "GTIN principal atualizado.")
                        .catch(function () { primary.disabled = false; });
                });
                actions.appendChild(primary);
            }
            var remove = element("button", "text-button danger", "Remover");
            remove.type = "button";
            remove.addEventListener("click", function () {
                var detail = gtin === primaryGtin && gtins.length > 1 ?
                    " Outro GTIN será escolhido como principal." : "";
                if (!window.confirm("Remover o GTIN " + gtin + "?" + detail)) return;
                remove.disabled = true;
                mutateGtin("remove", gtin, "GTIN removido.")
                    .catch(function () { remove.disabled = false; });
            });
            actions.appendChild(remove);
            row.appendChild(code);
            row.appendChild(actions);
            container.appendChild(row);
        });
    }

    function merchantCodeElement(association) {
        var row = element("li", "merchant-code-row");
        var merchant = element("div", "");
        merchant.appendChild(element("strong", "",
            association.merchantName || "Estabelecimento sem nome"));
        merchant.appendChild(element("span", "",
            "CNPJ " + cnpj(association.merchantCnpj)));
        var code = element("div", "merchant-code-value");
        code.appendChild(element("span", "", "Código interno"));
        code.appendChild(element("strong", "", association.merchantCode));
        row.appendChild(merchant);
        row.appendChild(code);
        return row;
    }

    function occurrenceElement(occurrence) {
        var row = element("li", "price-history-row");
        var link = element("a", "price-history-link");
        link.href = "/compras/" + occurrence.purchaseId;

        var context = element("div", "price-history-context");
        context.appendChild(element("strong", "",
            occurrence.merchantName || "Estabelecimento sem nome"));
        context.appendChild(element("span", "",
            dateTime(occurrence.issuedAt || occurrence.importedAt) +
            " · " + occurrence.receiptDescription));

        var values = element("div", "price-history-values");
        values.appendChild(element("strong", "", money(occurrence.unitPriceCents)));
        values.appendChild(element("span", "",
            "por " + occurrence.unit + " · " + quantity(occurrence.quantity) + " " +
            occurrence.unit + " · total " + money(occurrence.totalCents)));
        if (occurrence.discountCents > 0) {
            values.appendChild(element("span", "history-discount",
                "Desconto " + money(occurrence.discountCents)));
        }
        values.appendChild(element("span", "history-open", "Ver compra ›"));

        link.appendChild(context);
        link.appendChild(values);
        row.appendChild(link);
        return row;
    }

    function renderImage(product) {
        var image = document.getElementById("productImage");
        var placeholder = document.getElementById("productImagePlaceholder");
        var credit = document.getElementById("imageCredit");
        placeholder.textContent = initials(product.name);
        image.onerror = null;
        credit.textContent = "";
        credit.hidden = true;
        if (product.imageUrl) {
            image.src = product.imageUrl;
            image.alt = "Imagem de " + product.name;
            image.hidden = false;
            placeholder.hidden = true;
            image.onerror = function () {
                image.hidden = true;
                placeholder.hidden = false;
            };
        } else {
            image.removeAttribute("src");
            image.alt = "";
            image.hidden = true;
            placeholder.hidden = false;
        }
        if (product.imageSource) {
            credit.hidden = false;
            credit.textContent = "Imagem: " + product.imageSource +
                (product.imageUpdatedAt ? " · " + dateOnly(product.imageUpdatedAt) : "");
            if (product.imageSourceUrl &&
                    product.imageSourceUrl.indexOf("https://") === 0) {
                var sourceLink = element("a", "", "Abrir fonte");
                sourceLink.href = product.imageSourceUrl;
                sourceLink.target = "_blank";
                sourceLink.rel = "noopener noreferrer";
                credit.appendChild(document.createTextNode(" · "));
                credit.appendChild(sourceLink);
            }
        }
        removeProductImage.hidden = !product.imageUrl;
    }

    function imageFeedback(message, error) {
        productImageFeedback.hidden = false;
        productImageFeedback.className = "inline-feedback" + (error ? " error" : "");
        productImageFeedback.textContent = message;
    }

    function uploadImage(event) {
        event.preventDefault();
        var file = productImageFile.files && productImageFile.files[0];
        if (!file) {
            imageFeedback("Escolha uma foto para continuar.", true);
            return;
        }
        if (file.size > 12 * 1024 * 1024) {
            imageFeedback("A imagem deve ter no máximo 12 MB.", true);
            return;
        }
        var body = new FormData();
        body.append("image", file);
        saveProductImage.disabled = true;
        productImageFile.disabled = true;
        imageFeedback("Preparando e salvando a imagem…", false);
        fetch("/api/v1/products/" + activeProductId + "/image/upload", {
            method: "POST",
            headers: { "X-DragonBoard-Request": "1" },
            body: body
        }).then(responseJson).then(function (product) {
            renderImage(product);
            productImageFile.value = "";
            document.getElementById("productImageFileName").textContent =
                "Nenhum arquivo escolhido";
            imageFeedback("Imagem salva localmente e incluída no backup SQLite.", false);
        }).catch(function (error) {
            imageFeedback(error.message, true);
        }).then(function () {
            saveProductImage.disabled = false;
            productImageFile.disabled = false;
        });
    }

    function removeImage() {
        if (!window.confirm(
                "Remover a imagem deste produto? Os demais dados serão preservados.")) return;
        removeProductImage.disabled = true;
        imageFeedback("Removendo imagem…", false);
        fetch("/api/v1/products/" + activeProductId + "/image/remove", {
            method: "POST",
            headers: { "X-DragonBoard-Request": "1" }
        }).then(responseJson).then(function (product) {
            renderImage(product);
            imageFeedback("Imagem removida. O produto e seu histórico foram preservados.", false);
        }).catch(function (error) {
            imageFeedback(error.message, true);
        }).then(function () {
            removeProductImage.disabled = false;
        });
    }

    function impactFact(value, label) {
        var card = element("article", "");
        card.appendChild(element("strong", "", String(value)));
        card.appendChild(element("span", "", label));
        return card;
    }

    function renderDeletion(product) {
        var impact = product.deletionImpact;
        activeDeletionImpact = impact;
        activeProductName = product.name;
        var tracked = impact.trackedCreationOrigin;
        document.getElementById("productDeletionTitle").textContent =
            tracked ? "Desfazer criação" : "Excluir produto real";
        document.getElementById("productDeletionDescription").textContent =
            impact.linkedPurchaseItemCount > 0 ?
                "O produto derivado será removido do catálogo. Todos os itens e valores " +
                    "originais das NFC-e continuarão preservados e voltarão a ficar " +
                    "disponíveis para associação." :
                "O produto será removido do catálogo. Nenhum snapshot fiscal está ligado a ele.";
        document.getElementById("productDeletionOrigin").textContent = tracked ?
            "Criação originada pelo item fiscal #" + impact.sourcePurchaseItemId + "." :
            "Origem não registrada: revise o impacto com atenção antes de excluir.";
        deleteProductButton.textContent = tracked ?
            "Desfazer criação" : "Excluir e liberar itens";

        var impactList = document.getElementById("productDeletionImpact");
        impactList.textContent = "";
        impactList.appendChild(impactFact(
            impact.linkedPurchaseItemCount, impact.linkedPurchaseItemCount === 1 ?
                "item fiscal será liberado" : "itens fiscais serão liberados"));
        impactList.appendChild(impactFact(
            impact.purchaseCount, impact.purchaseCount === 1 ?
                "nota continuará preservada" : "notas continuarão preservadas"));
        impactList.appendChild(impactFact(
            impact.gtinCount + impact.localCodeCount + impact.merchantCodeCount,
            "códigos derivados serão removidos"));
        impactList.appendChild(impactFact(
            impact.categoryCount, impact.categoryCount === 1 ?
                "associação com categoria será removida" :
                "associações com categoria serão removidas"));
    }

    function deleteProductAndReleaseItems() {
        if (!activeDeletionImpact) return;
        var impact = activeDeletionImpact;
        var message = "Excluir o produto real “" + activeProductName + "”?\\n\\n" +
            plural(impact.linkedPurchaseItemCount, "item fiscal será liberado",
                "itens fiscais serão liberados") + " em " +
            plural(impact.purchaseCount, "nota preservada", "notas preservadas") + ".\\n\\n" +
            "Nenhuma compra ou linha da NFC-e será apagada. Os códigos, a imagem e a " +
            "associação do produto com a categoria serão removidos.";
        if (!window.confirm(message)) return;
        deleteProductButton.disabled = true;
        productDeletionFeedback.hidden = false;
        productDeletionFeedback.className = "inline-feedback";
        productDeletionFeedback.textContent =
            "Removendo somente o produto derivado e preservando as notas…";
        postForm("/api/v1/products/" + activeProductId + "/delete-and-release", {
            confirmProductId: activeProductId
        }).then(function (result) {
            productDeletionFeedback.textContent =
                plural(result.releasedItemCount, "item fiscal liberado",
                    "itens fiscais liberados") +
                ". As notas permaneceram preservadas.";
            window.setTimeout(function () {
                window.location.href = purchaseMatch ?
                    "/compras/" + purchaseMatch[1] : "/produtos-comprados";
            }, 700);
        }).catch(function (error) {
            deleteProductButton.disabled = false;
            productDeletionFeedback.className = "inline-feedback error";
            productDeletionFeedback.textContent = error.message;
        });
    }

    function render(product) {
        document.title = product.name + " · Produto";
        document.getElementById("productName").textContent = product.name;
        var meta = [];
        if (product.brand) meta.push(product.brand);
        if (product.category) meta.push(product.category);
        meta.push("Unidade padrão: " + product.unit);
        document.getElementById("productMeta").textContent = meta.join(" · ");
        document.getElementById("plannedPrice").textContent =
            money(product.plannedPriceCents);
        document.getElementById("occurrenceCount").textContent =
            String(product.purchaseOccurrences.length);
        document.getElementById("latestPaidPrice").textContent =
            product.purchaseOccurrences.length > 0 ?
                money(product.purchaseOccurrences[0].unitPriceCents) : "Sem histórico";

        productEditName.value = product.name;
        productEditBrand.value = product.brand || "";
        productEditUnit.value = product.unit;
        productEditPrice.value = priceInputValue(product.plannedPriceCents);
        productEditCategory.setSelection(product.categoryId ? {
            id: product.categoryId,
            name: product.category,
            printable: false
        } : null);

        renderImage(product);
        renderDeletion(product);
        renderGtins(product.gtins, product.primaryGtin);
        renderCodes("localCodeList", product.localCodes, "Nenhum código local");

        document.getElementById("merchantCodeCount").textContent =
            plural(product.merchantCodes.length, "associação confirmada",
                "associações confirmadas");
        document.getElementById("merchantCodeEmpty").hidden =
            product.merchantCodes.length !== 0;
        var merchantList = document.getElementById("merchantCodeList");
        merchantList.textContent = "";
        product.merchantCodes.forEach(function (association) {
            merchantList.appendChild(merchantCodeElement(association));
        });

        var occurrences = product.purchaseOccurrences;
        document.getElementById("priceHistoryEmpty").hidden = occurrences.length !== 0;
        document.getElementById("priceHistorySummary").textContent =
            occurrences.length === 0 ? "Sem preços pagos" :
                plural(occurrences.length, "registro encontrado", "registros encontrados");
        var historyList = document.getElementById("priceHistoryList");
        historyList.textContent = "";
        occurrences.forEach(function (occurrence) {
            historyList.appendChild(occurrenceElement(occurrence));
        });

        productStatus.hidden = true;
        productContent.hidden = false;
        connection.classList.remove("offline");
        connectionText.textContent = "Conectado";
    }

    function showError(message) {
        productStatus.className = "history-status error";
        productStatus.textContent = message;
        connection.classList.add("offline");
        connectionText.textContent = "Sem conexão";
    }

    function loadProduct() {
        return fetch("/api/v1/products/" + activeProductId, { cache: "no-store" })
            .then(function (response) {
                return response.json().catch(function () {
                    return { error: "Resposta inválida da DragonBoard" };
                }).then(function (body) {
                    if (!response.ok) {
                        throw new Error(body.error ||
                            "Não foi possível carregar o produto");
                    }
                    return body;
                });
            }).then(render);
    }

    var purchaseMatch = window.location.search.match(/[?&]compra=([1-9][0-9]*)/);
    if (purchaseMatch) {
        var backLink = document.getElementById("backLink");
        backLink.href = "/compras/" + purchaseMatch[1];
        backLink.textContent = "‹ Voltar à compra";
    }

    var productMatch = window.location.pathname.match(/^\/produtos\/([1-9][0-9]*)$/);
    if (!productMatch) {
        showError("Endereço de produto inválido.");
        return;
    }
    activeProductId = productMatch[1];

    document.getElementById("addGtinForm").addEventListener("submit", function (event) {
        event.preventDefault();
        var input = document.getElementById("newGtin");
        var submit = event.currentTarget.querySelector("button");
        var gtin = input.value.trim();
        submit.disabled = true;
        mutateGtin("add", gtin, "GTIN adicionado ao produto real.").then(function () {
            input.value = "";
        }).catch(function () {
            input.focus();
        }).then(function () {
            submit.disabled = false;
        });
    });

    productImageFile.addEventListener("change", function () {
        var file = productImageFile.files && productImageFile.files[0];
        document.getElementById("productImageFileName").textContent =
            file ? file.name : "Nenhum arquivo escolhido";
        productImageFeedback.hidden = true;
    });
    document.getElementById("productImageForm").addEventListener("submit", uploadImage);
    removeProductImage.addEventListener("click", removeImage);
    deleteProductButton.addEventListener("click", deleteProductAndReleaseItems);

    productDetailsForm.addEventListener("submit", function (event) {
        event.preventDefault();
        var values;
        try {
            productEditCategory.validate();
            values = {
                name: productEditName.value.trim(),
                brand: productEditBrand.value.trim(),
                categoryId: productEditCategory.value(),
                unit: productEditUnit.value.trim(),
                plannedPriceCents: centsFromInput(productEditPrice.value)
            };
        } catch (error) {
            productEditFeedback.hidden = false;
            productEditFeedback.className = "inline-feedback error wide-field";
            productEditFeedback.textContent = error.message;
            return;
        }
        saveProductDetails.disabled = true;
        productEditFeedback.hidden = false;
        productEditFeedback.className = "inline-feedback wide-field";
        productEditFeedback.textContent = "Salvando produto…";
        postForm("/api/v1/products/" + activeProductId + "/update", values)
            .then(loadProduct).then(function () {
                productEditFeedback.textContent =
                    "Produto atualizado. Os itens originais das NFC-e foram preservados.";
            }).catch(function (error) {
                productEditFeedback.className = "inline-feedback error wide-field";
                productEditFeedback.textContent = error.message;
            }).then(function () {
                saveProductDetails.disabled = false;
            });
    });

    loadProduct().catch(function (error) {
        showError(error.message);
    });
}());
