(function () {
    "use strict";

    var currentPeriod = null;
    var selectedProductId = null;
    var reportStatus = document.getElementById("reportStatus");
    var reportContent = document.getElementById("reportContent");
    var connection = document.querySelector(".connection");
    var connectionText = document.getElementById("connectionText");
    var preset = document.getElementById("reportPeriodPreset");
    var customFields = document.getElementById("customPeriodFields");
    var fromInput = document.getElementById("reportFrom");
    var toInput = document.getElementById("reportTo");
    var productResults = document.getElementById("reportProductResults");
    var productPriceStatus = document.getElementById("productPriceStatus");
    var productPriceEmpty = document.getElementById("productPriceEmpty");
    var productPriceContent = document.getElementById("productPriceContent");
    var SVG_NS = "http://www.w3.org/2000/svg";
    var categoryReport = null;
    var categoryMonth = document.getElementById("categoryCostMonth");

    function categoryColor(categoryId) {
        return categoryId === null ? "category-color-none" :
            "category-color-" + (Number(categoryId) % 10);
    }

    function categoryMonthLabel(value) {
        var parts = value.split("-");
        return new Date(Number(parts[0]), Number(parts[1]) - 1, 1)
            .toLocaleDateString("pt-BR", { month: "long", year: "numeric" });
    }

    function renderCategoryMonth() {
        if (!categoryReport) return;
        var selected = categoryMonth.value;
        var month = categoryReport.months.filter(function (item) {
            return item.month === selected;
        })[0];
        var categories = categoryReport.categorySpending.filter(function (item) {
            return item.month === selected && item.totalCents > 0;
        }).sort(function (a, b) {
            return b.totalCents - a.totalCents || a.categoryName.localeCompare(b.categoryName, "pt-BR");
        });
        var total = categories.reduce(function (sum, item) { return sum + item.totalCents; }, 0);
        var slices = document.getElementById("categoryCostSlices");
        var list = document.getElementById("categoryCostList");
        slices.textContent = "";
        list.textContent = "";
        document.getElementById("categoryCostScroll").scrollTop = 0;
        document.getElementById("categoryCostCount").textContent = categories.length +
            (categories.length === 1 ? " categoria" : " categorias");
        document.getElementById("categoryCostScrollHint").textContent = categories.length > 6 ?
            "6 visíveis por vez · role para ver todas as categorias ↓" :
            "Todas as categorias estão visíveis";
        document.getElementById("categoryCostBody").hidden = total === 0;
        document.getElementById("categoryCostEmpty").hidden = total !== 0;
        document.getElementById("categoryCostEmptyTitle").textContent = month && month.purchaseCount > 0 ?
            "Nenhum custo registrado neste mês" : "Nenhuma compra neste mês";
        document.getElementById("categoryCostTotal").textContent = money(total);
        var label = selected ? categoryMonthLabel(selected) : "Nenhum mês disponível";
        document.getElementById("categoryCostChartTitle").textContent =
            "Custos por categoria em " + label + ". Total pago: " + money(total) +
            ". Valores e percentuais na lista ao lado.";
        document.getElementById("categoryCostSummary").textContent = label + " · " +
            money(total) + " · " + categories.length +
            (categories.length === 1 ? " categoria" : " categorias");
        var start = selected + "-01";
        var date = dateFromIso(start);
        var next = isoDate(new Date(date.getFullYear(), date.getMonth() + 1, 1));
        document.getElementById("categoryCostPeriodNote").hidden =
            !(categoryReport.period.from > start || categoryReport.period.toExclusive < next);
        var circumference = 2 * Math.PI * 78;
        var offset = 0;
        categories.forEach(function (item) {
            var percentage = item.totalCents / total;
            var share = (percentage * 100).toLocaleString("pt-BR", {
                minimumFractionDigits: 1, maximumFractionDigits: 1
            }) + "%";
            var color = categoryColor(item.categoryId);
            var circle = svgNode("circle", {
                cx: 100, cy: 100, r: 78, "class": "category-donut-slice " + color,
                "stroke-dasharray": (percentage * circumference) + " " + circumference,
                "stroke-dashoffset": -offset, transform: "rotate(-90 100 100)"
            });
            var title = svgNode("title", {});
            title.textContent = item.categoryName + ": " + money(item.totalCents) + " · " + share;
            circle.appendChild(title);
            slices.appendChild(circle);
            offset += percentage * circumference;
            var row = element("li", "");
            var dot = element("span", "category-cost-swatch " + color);
            dot.setAttribute("aria-hidden", "true");
            row.appendChild(dot);
            var name = element("span", "category-cost-name", item.categoryName);
            name.title = item.categoryName;
            row.appendChild(name);
            var amount = element("div", "category-cost-amount");
            amount.appendChild(element("strong", "", money(item.totalCents)));
            amount.appendChild(element("span", "", share));
            row.appendChild(amount);
            list.appendChild(row);
        });
    }

    function renderCategoryCosts(data) {
        var previous = categoryMonth.value;
        categoryReport = data;
        categoryMonth.textContent = "";
        data.months.slice().reverse().forEach(function (month) {
            var option = element("option", "", categoryMonthLabel(month.month));
            option.value = month.month;
            categoryMonth.appendChild(option);
        });
        if (data.months.some(function (month) { return month.month === previous; })) {
            categoryMonth.value = previous;
        }
        categoryMonth.disabled = data.months.length === 0;
        renderCategoryMonth();
    }

    categoryMonth.addEventListener("change", renderCategoryMonth);

    document.getElementById("productPriceTitle").textContent =
        "Evolu\u00e7\u00e3o do pre\u00e7o por categoria";
    document.getElementById("productReportSummary").textContent =
        "Selecione uma categoria";
    document.querySelector("label[for='reportProductQuery']").textContent =
        "Pesquisar categoria ou produto associado";
    document.getElementById("reportProductQuery").placeholder =
        "Ex.: cebola, cerveja ou caf\u00e9";
    document.querySelector("#productPriceEmpty h3").textContent =
        "Escolha uma categoria";
    document.querySelector("#productPriceEmpty p").textContent =
        "O gr\u00e1fico reunir\u00e1 todos os produtos associados \u00e0 categoria.";
    document.querySelector("#productPriceContent .product-report-heading span").textContent =
        "Categoria selecionada";
    document.getElementById("selectedProductLink").textContent = "Abrir categorias";
    document.getElementById("selectedProductLink").href = "/categorias";

    function money(cents) {
        return (cents / 100).toLocaleString("pt-BR", {
            style: "currency", currency: "BRL"
        });
    }

    function element(tag, className, text) {
        var node = document.createElement(tag);
        if (className) node.className = className;
        if (typeof text !== "undefined") node.textContent = text;
        return node;
    }

    function responseJson(response) {
        return response.json().catch(function () {
            return { error: "Resposta inválida da DragonBoard" };
        }).then(function (body) {
            if (!response.ok) {
                throw new Error(body.error || "Não foi possível carregar o relatório");
            }
            return body;
        });
    }

    function isoDate(date) {
        var year = date.getFullYear();
        var month = String(date.getMonth() + 1);
        var day = String(date.getDate());
        return year + "-" + (month.length === 1 ? "0" + month : month) + "-" +
            (day.length === 1 ? "0" + day : day);
    }

    function dateFromIso(value) {
        var parts = value.split("-");
        return new Date(Number(parts[0]), Number(parts[1]) - 1, Number(parts[2]));
    }

    function addDays(value, amount) {
        var date = dateFromIso(value);
        date.setDate(date.getDate() + amount);
        return isoDate(date);
    }

    function periodForMonths(months) {
        var today = new Date();
        var start = new Date(today.getFullYear(), today.getMonth() - months + 1, 1);
        var end = new Date(today.getFullYear(), today.getMonth() + 1, 1);
        return { from: isoDate(start), to: isoDate(end) };
    }

    function selectedPeriod() {
        if (preset.value !== "custom") {
            return periodForMonths(Number(preset.value));
        }
        if (!fromInput.value || !toInput.value) {
            throw new Error("Informe as datas inicial e final.");
        }
        if (fromInput.value > toInput.value) {
            throw new Error("A data inicial deve ser anterior à data final.");
        }
        return { from: fromInput.value, to: addDays(toInput.value, 1) };
    }

    function periodQuery(period) {
        return "?from=" + encodeURIComponent(period.from) +
            "&to=" + encodeURIComponent(period.to);
    }

    function monthLabel(value) {
        var parts = value.split("-");
        return new Date(Number(parts[0]), Number(parts[1]) - 1, 1)
            .toLocaleDateString("pt-BR", { month: "short", year: "2-digit" })
            .replace(".", "");
    }

    function fullDate(milliseconds) {
        return new Date(milliseconds).toLocaleDateString("pt-BR", {
            day: "2-digit", month: "short", year: "numeric"
        });
    }

    function cnpj(value) {
        if (!value || value.length !== 14) return value || "não informado";
        return value.slice(0, 2) + "." + value.slice(2, 5) + "." +
            value.slice(5, 8) + "/" + value.slice(8, 12) + "-" + value.slice(12);
    }

    function merchantName(item) {
        return item.merchantName || "Estabelecimento sem nome";
    }

    function barLevel(percentage) {
        if (percentage <= 0) return 0;
        return Math.min(100, Math.max(5, Math.ceil(percentage / 5) * 5));
    }

    function renderMonthly(data) {
        var chart = document.getElementById("monthlyChart");
        var list = document.getElementById("monthlyList");
        var empty = document.getElementById("monthlyEmpty");
        var maximum = data.months.reduce(function (value, month) {
            return Math.max(value, month.totalCents);
        }, 0);
        chart.textContent = "";
        list.textContent = "";
        empty.hidden = data.purchaseCount !== 0;
        chart.hidden = data.purchaseCount === 0;
        list.hidden = data.purchaseCount === 0;
        data.months.forEach(function (month) {
            var column = element("div", "monthly-column");
            var value = element("span", "monthly-value", money(month.totalCents));
            var track = element("div", "monthly-track");
            var bar = element("div", "monthly-bar");
            var height = maximum === 0 ? 0 :
                month.totalCents * 100 / maximum;
            bar.className += " level-" + barLevel(height);
            bar.title = monthLabel(month.month) + ": " + money(month.totalCents) +
                " em " + month.purchaseCount + (month.purchaseCount === 1 ? " compra" : " compras");
            track.appendChild(bar);
            column.appendChild(value);
            column.appendChild(track);
            column.appendChild(element("span", "monthly-label", monthLabel(month.month)));
            chart.appendChild(column);

            var row = element("li", "");
            var details = element("div", "");
            details.appendChild(element("strong", "", monthLabel(month.month)));
            details.appendChild(element("span", "",
                month.purchaseCount + (month.purchaseCount === 1 ? " compra" : " compras")));
            row.appendChild(details);
            row.appendChild(element("strong", "", money(month.totalCents)));
            list.appendChild(row);
        });
        document.getElementById("monthlyReportSummary").textContent =
            data.months.length + (data.months.length === 1 ? " mês" : " meses");
    }

    function renderMerchants(data) {
        var list = document.getElementById("merchantChart");
        var empty = document.getElementById("merchantEmpty");
        list.textContent = "";
        empty.hidden = data.merchants.length !== 0;
        list.hidden = data.merchants.length === 0;
        data.merchants.forEach(function (merchant) {
            var row = element("li", "merchant-report-row");
            var heading = element("div", "merchant-report-heading");
            var name = element("div", "");
            name.appendChild(element("strong", "", merchantName(merchant)));
            name.appendChild(element("span", "", "CNPJ " + cnpj(merchant.merchantCnpj) +
                " · " + merchant.purchaseCount +
                (merchant.purchaseCount === 1 ? " compra" : " compras")));
            var percentage = data.totalCents === 0 ? 0 :
                merchant.totalCents * 100 / data.totalCents;
            var total = element("div", "merchant-report-total");
            total.appendChild(element("strong", "", money(merchant.totalCents)));
            total.appendChild(element("span", "", percentage.toLocaleString("pt-BR", {
                minimumFractionDigits: 1, maximumFractionDigits: 1
            }) + "% do período"));
            heading.appendChild(name);
            heading.appendChild(total);
            var track = element("div", "merchant-report-track");
            var bar = element("div", "merchant-report-bar");
            bar.className += " level-" + barLevel(percentage);
            track.appendChild(bar);
            row.appendChild(heading);
            row.appendChild(track);
            list.appendChild(row);
        });
        document.getElementById("merchantReportSummary").textContent =
            data.merchantCount + (data.merchantCount === 1 ?
                " estabelecimento" : " estabelecimentos");
    }

    function renderSummary(data) {
        document.getElementById("reportDiscounts").textContent = money(data.discountCents);
        document.getElementById("reportTotal").textContent = money(data.totalCents);
        document.getElementById("reportPurchases").textContent =
            String(data.purchaseCount);
        document.getElementById("reportAverage").textContent =
            money(data.averagePurchaseCents);
        document.getElementById("reportMerchants").textContent =
            String(data.merchantCount);
        var endInclusive = addDays(data.period.toExclusive, -1);
        document.getElementById("reportPeriodDescription").textContent =
            "De " + fullDate(dateFromIso(data.period.from).getTime()) + " até " +
            fullDate(dateFromIso(endInclusive).getTime()) + ".";
        renderMonthly(data);
        renderCategoryCosts(data);
        renderMerchants(data);
        reportStatus.hidden = true;
        reportContent.hidden = false;
        connection.classList.remove("offline");
        connectionText.textContent = "Conectado";
    }

    function loadReports() {
        var period;
        try {
            period = selectedPeriod();
        } catch (error) {
            reportStatus.hidden = false;
            reportStatus.className = "history-status error";
            reportStatus.textContent = error.message;
            return;
        }
        currentPeriod = period;
        reportStatus.hidden = false;
        reportStatus.className = "history-status";
        reportStatus.textContent = "Calculando indicadores…";
        fetch("/api/v1/reports/summary" + periodQuery(period), {
            cache: "no-store"
        }).then(responseJson).then(renderSummary).catch(function (error) {
            reportStatus.hidden = false;
            reportStatus.className = "history-status error";
            reportStatus.textContent = error.message;
            reportContent.hidden = true;
            connection.classList.add("offline");
            connectionText.textContent = "Sem conexão";
        });
        if (selectedProductId !== null) loadCategoryPrices(selectedProductId);
    }

    function productResult(category) {
        var row = element("li", "report-product-result");
        var details = element("div", "");
        details.appendChild(element("strong", "", category.name));
        var meta = [];
        if (category.internalCode) meta.push(category.internalCode);
        meta.push("unidade " + category.unit);
        meta.push(category.productCount + (category.productCount === 1 ?
            " produto associado" : " produtos associados"));
        meta.push(category.historicalPriceCount + (category.historicalPriceCount === 1 ?
            " pre\u00e7o hist\u00f3rico" : " pre\u00e7os hist\u00f3ricos"));
        details.appendChild(element("span", "", meta.join(" · ")));
        var button = element("button", "primary-small", "Ver evolução");
        button.type = "button";
        button.addEventListener("click", function () {
            selectedProductId = category.id;
            productResults.textContent = "";
            loadCategoryPrices(category.id);
        });
        row.appendChild(details);
        row.appendChild(button);
        return row;
    }

    function svgNode(tag, attributes) {
        var node = document.createElementNS(SVG_NS, tag);
        Object.keys(attributes).forEach(function (name) {
            node.setAttribute(name, attributes[name]);
        });
        return node;
    }

    function priceChart(series) {
        var width = 760;
        var height = 270;
        var left = 56;
        var right = 18;
        var top = 20;
        var bottom = 42;
        var plotWidth = width - left - right;
        var plotHeight = height - top - bottom;
        var prices = series.points.map(function (point) { return point.unitPriceCents; });
        var minimum = Math.min.apply(Math, prices);
        var maximum = Math.max.apply(Math, prices);
        var padding = maximum === minimum ? Math.max(100, Math.round(maximum * .1)) :
            Math.max(10, Math.round((maximum - minimum) * .12));
        var low = Math.max(0, minimum - padding);
        var high = maximum + padding;
        var firstTime = series.points[0].effectiveAt;
        var lastTime = series.points[series.points.length - 1].effectiveAt;
        var timeSpan = Math.max(1, lastTime - firstTime);
        var svg = svgNode("svg", {
            viewBox: "0 0 " + width + " " + height,
            role: "img",
            "aria-label": "Evolução do preço em " + series.unit
        });
        svg.classList.add("price-chart-svg");
        [0, .5, 1].forEach(function (ratio) {
            var y = top + plotHeight * ratio;
            svg.appendChild(svgNode("line", {
                x1: left, y1: y, x2: width - right, y2: y,
                class: "price-grid-line"
            }));
            var label = svgNode("text", {
                x: left - 9, y: y + 4, class: "price-axis-label",
                "text-anchor": "end"
            });
            label.textContent = money(Math.round(high - (high - low) * ratio));
            svg.appendChild(label);
        });
        var coordinates = series.points.map(function (point, index) {
            var x = series.points.length === 1 ? left + plotWidth / 2 :
                left + (point.effectiveAt - firstTime) * plotWidth / timeSpan;
            var y = top + (high - point.unitPriceCents) * plotHeight / (high - low);
            return { x: x, y: y, point: point, index: index };
        });
        var path = coordinates.map(function (coordinate, index) {
            return (index === 0 ? "M " : " L ") + coordinate.x + " " + coordinate.y;
        }).join("");
        svg.appendChild(svgNode("path", { d: path, class: "price-line" }));
        coordinates.forEach(function (coordinate) {
            var circle = svgNode("circle", {
                cx: coordinate.x, cy: coordinate.y, r: 6, class: "price-point"
            });
            var title = svgNode("title", {});
            title.textContent = fullDate(coordinate.point.effectiveAt) + " · " +
                (coordinate.point.productName ? coordinate.point.productName + " · " : "") +
                merchantName(coordinate.point) + " · " +
                money(coordinate.point.unitPriceCents);
            circle.appendChild(title);
            svg.appendChild(circle);
        });
        var firstLabel = svgNode("text", {
            x: left, y: height - 13, class: "price-axis-label", "text-anchor": "start"
        });
        firstLabel.textContent = fullDate(firstTime);
        svg.appendChild(firstLabel);
        var lastLabel = svgNode("text", {
            x: width - right, y: height - 13, class: "price-axis-label",
            "text-anchor": "end"
        });
        lastLabel.textContent = fullDate(lastTime);
        svg.appendChild(lastLabel);
        return svg;
    }

    function variationText(series) {
        if (series.changePercent === null) return "Sem base para variação";
        var prefix = series.changePercent > 0 ? "+" : "";
        return prefix + series.changePercent.toLocaleString("pt-BR", {
            minimumFractionDigits: 1, maximumFractionDigits: 1
        }) + "% desde o primeiro registro";
    }

    function priceSeriesElement(series) {
        var section = element("section", "price-series-card");
        var heading = element("div", "price-series-heading");
        var title = element("div", "");
        title.appendChild(element("span", "", "Preço por " + series.unit));
        title.appendChild(element("h4", "", money(series.latestPriceCents)));
        title.appendChild(element("p", series.changeCents > 0 ? "price-up" :
            (series.changeCents < 0 ? "price-down" : ""), variationText(series)));
        var facts = element("div", "price-series-facts");
        var minimum = element("div", "");
        minimum.appendChild(element("span", "", "Mínimo"));
        minimum.appendChild(element("strong", "", money(series.minimumPriceCents)));
        var maximum = element("div", "");
        maximum.appendChild(element("span", "", "Máximo"));
        maximum.appendChild(element("strong", "", money(series.maximumPriceCents)));
        facts.appendChild(minimum);
        facts.appendChild(maximum);
        heading.appendChild(title);
        heading.appendChild(facts);
        section.appendChild(heading);
        section.appendChild(priceChart(series));

        var list = element("ol", "price-report-points");
        series.points.slice().reverse().forEach(function (point) {
            var row = element("li", "");
            var link = element("a", "");
            link.href = "/compras/" + point.purchaseId;
            var context = element("div", "");
            context.appendChild(element("strong", "", merchantName(point)));
            if (point.productName) {
                context.appendChild(element("span", "", point.productName));
            }
            context.appendChild(element("span", "", fullDate(point.effectiveAt) +
                " · " + point.quantity + " " + series.unit));
            var value = element("div", "");
            value.appendChild(element("strong", "", money(point.unitPriceCents)));
            value.appendChild(element("span", "", "Total " + money(point.totalCents)));
            link.appendChild(context);
            link.appendChild(value);
            row.appendChild(link);
            list.appendChild(row);
        });
        section.appendChild(list);
        return section;
    }

    function renderCategoryPrices(data) {
        productPriceStatus.hidden = true;
        productPriceEmpty.hidden = data.occurrenceCount !== 0;
        productPriceContent.hidden = data.occurrenceCount === 0;
        document.getElementById("selectedProductName").textContent = data.categoryName;
        var meta = [];
        meta.push(data.productCount + (data.productCount === 1 ?
            " produto associado" : " produtos associados"));
        meta.push("unidade padr\u00e3o " + data.defaultUnit);
        meta.push(data.occurrenceCount + (data.occurrenceCount === 1 ?
            " ocorrência" : " ocorrências"));
        document.getElementById("selectedProductMeta").textContent = meta.join(" · ");
        document.getElementById("selectedProductLink").href = "/categorias";
        document.getElementById("productReportSummary").textContent =
            data.occurrenceCount === 0 ? "Sem preços no período" :
                data.occurrenceCount + (data.occurrenceCount === 1 ?
                    " preço encontrado" : " preços encontrados");
        var series = document.getElementById("priceSeries");
        series.textContent = "";
        data.series.forEach(function (item) {
            series.appendChild(priceSeriesElement(item));
        });
    }

    function loadCategoryPrices(categoryId) {
        if (!currentPeriod) return;
        productPriceStatus.hidden = false;
        productPriceStatus.className = "history-status";
        productPriceStatus.textContent = "Calculando a evolução do produto…";
        productPriceEmpty.hidden = true;
        productPriceStatus.textContent =
            "Calculando a evolu\u00e7\u00e3o da categoria\u2026";
        productPriceContent.hidden = true;
        fetch("/api/v1/reports/categories/" + categoryId + "/prices" +
            periodQuery(currentPeriod), { cache: "no-store" })
            .then(responseJson).then(renderCategoryPrices).catch(function (error) {
                productPriceStatus.hidden = false;
                productPriceStatus.className = "history-status error";
                productPriceStatus.textContent = error.message;
            });
    }

    preset.addEventListener("change", function () {
        customFields.hidden = preset.value !== "custom";
        if (preset.value === "custom" && !fromInput.value) {
            var period = periodForMonths(12);
            fromInput.value = period.from;
            toInput.value = addDays(period.to, -1);
        }
    });

    document.getElementById("reportPeriodForm").addEventListener(
        "submit", function (event) {
            event.preventDefault();
            loadReports();
        });

    document.getElementById("reportProductSearch").addEventListener(
        "submit", function (event) {
            event.preventDefault();
            var input = document.getElementById("reportProductQuery");
            productResults.textContent = "";
            productResults.appendChild(element("li", "search-message", "Pesquisando…"));
            fetch("/api/v1/categories/search?q=" +
                encodeURIComponent(input.value.trim()) + "&limit=12", {
                cache: "no-store"
            }).then(responseJson).then(function (data) {
                productResults.textContent = "";
                if (data.categories.length === 0) {
                    productResults.appendChild(element(
                        "li", "search-message", "Nenhuma categoria encontrada."));
                    return;
                }
                data.categories.forEach(function (category) {
                    productResults.appendChild(productResult(category));
                });
            }).catch(function (error) {
                productResults.textContent = "";
                productResults.appendChild(element("li", "search-message", error.message));
            });
        });

    loadReports();
}());
