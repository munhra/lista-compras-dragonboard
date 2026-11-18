(function () {
    "use strict";

    var report = null;
    var monthPicker = document.getElementById("homeMonth");
    var status = document.getElementById("homeStatus");
    var content = document.getElementById("homeContent");
    var retry = document.getElementById("homeRetry");
    var SVG_NS = "http://www.w3.org/2000/svg";
    var colors = ["#23764b", "#cd9336", "#8171b8", "#498fa9", "#b86163",
        "#4671b7", "#8b703d", "#54917a", "#a45b92", "#9a9b3e"];

    function money(cents) {
        return (cents / 100).toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
    }

    function monthLabel(key, short) {
        var parts = key.split("-");
        return new Date(Number(parts[0]), Number(parts[1]) - 1, 1).toLocaleDateString("pt-BR", {
            month: short ? "short" : "long", year: short ? "2-digit" : "numeric"
        }).replace(".", "");
    }

    function element(tag, className, text) {
        var node = document.createElement(tag);
        if (className) node.className = className;
        if (typeof text !== "undefined") node.textContent = text;
        return node;
    }

    function svg(tag, attributes, text) {
        var node = document.createElementNS(SVG_NS, tag);
        Object.keys(attributes).forEach(function (name) { node.setAttribute(name, attributes[name]); });
        if (typeof text !== "undefined") node.textContent = text;
        return node;
    }

    function categoryColor(name) {
        if (name === "Sem categoria") return "#89938c";
        var hash = 0;
        for (var i = 0; i < name.length; i++) hash = (hash * 31 + name.charCodeAt(i)) | 0;
        return colors[(hash >>> 0) % colors.length];
    }

    function renderHistory() {
        var marks = document.getElementById("homeHistoryMarks");
        marks.textContent = "";
        var maximum = report.months.reduce(function (value, month) {
            return Math.max(value, month.totalCents);
        }, 0);
        var left = 76, top = 20, bottom = 205, width = 670;
        var chartMaximum = maximum || 100;
        for (var step = 0; step <= 4; step++) {
            var y = bottom - step * (bottom - top) / 4;
            marks.appendChild(svg("line", { x1: left, x2: left + width, y1: y, y2: y,
                "class": "rh-history-grid" }));
            marks.appendChild(svg("text", { x: left - 8, y: y + 4,
                "text-anchor": "end", "class": "rh-history-label" }, money(chartMaximum * step / 4)));
        }
        var band = width / Math.max(1, report.months.length);
        var description = [];
        report.months.forEach(function (month, index) {
            var height = month.totalCents / chartMaximum * (bottom - top);
            var x = left + index * band + band * 0.18;
            var bar = svg("rect", { x: x, y: bottom - height, width: band * 0.64, height: height,
                rx: 4, "class": "rh-history-bar" + (month.month === monthPicker.value ? " is-selected" : "") });
            var label = monthLabel(month.month, true) + ": " + money(month.totalCents) +
                " · " + month.purchaseCount + (month.purchaseCount === 1 ? " compra" : " compras");
            bar.appendChild(svg("title", {}, label));
            description.push(label);
            marks.appendChild(bar);
            marks.appendChild(svg("text", { x: left + (index + 0.5) * band, y: 231,
                "text-anchor": "middle", "class": "rh-history-label" }, monthLabel(month.month, true)));
        });
        document.getElementById("homeHistoryChartTitle").textContent =
            "Total comprado nos últimos 12 meses. " + description.join("; ");
    }

    function renderMonth() {
        if (!report) return;
        var selected = monthPicker.value;
        var month = report.months.filter(function (item) { return item.month === selected; })[0];
        if (!month) return;
        var categories = report.categorySpending.filter(function (item) {
            return item.month === selected && item.totalCents > 0;
        }).sort(function (a, b) {
            return b.totalCents - a.totalCents || a.categoryName.localeCompare(b.categoryName, "pt-BR");
        });
        var total = categories.reduce(function (sum, item) { return sum + item.totalCents; }, 0);
        document.getElementById("homeTotal").textContent = money(month.totalCents);
        document.getElementById("homeCount").textContent = String(month.purchaseCount);
        document.getElementById("homeAverage").textContent = money(month.purchaseCount ?
            Math.round(month.totalCents / month.purchaseCount) : 0);
        var today = new Date(report.generatedAt);
        var parts = new Intl.DateTimeFormat("en", { year: "numeric", month: "2-digit",
            timeZone: report.period.timeZone }).formatToParts(today);
        var year = "", number = "";
        parts.forEach(function (part) {
            if (part.type === "year") year = part.value;
            if (part.type === "month") number = part.value;
        });
        var currentMonth = year + "-" + number;
        document.getElementById("homeMonthNote").textContent = monthLabel(selected, false) +
            (selected === currentMonth ? " · em andamento" : "");
        document.getElementById("homeCategoryBody").hidden = total === 0;
        document.getElementById("homeCategoryEmpty").hidden = total > 0;
        document.getElementById("homeEmptyTitle").textContent = month.purchaseCount > 0 ?
            "Nenhum custo registrado neste mês" : "Nenhuma compra registrada neste mês";
        document.getElementById("homeCategoryCount").textContent = categories.length +
            (categories.length === 1 ? " categoria" : " categorias");
        document.getElementById("homeDonutTotal").textContent = money(total);
        document.getElementById("homeDonutTitle").textContent = "Custos por categoria em " +
            monthLabel(selected, false) + ". Total pago: " + money(total) +
            ". Valores e percentuais disponíveis na lista de categorias.";
        var slices = document.getElementById("homeSlices");
        var list = document.getElementById("homeCategoryList");
        slices.textContent = "";
        list.textContent = "";
        document.getElementById("homeCategoryScroll").scrollTop = 0;
        var circumference = 2 * Math.PI * 78, offset = 0;
        categories.forEach(function (item) {
            var fraction = item.totalCents / total;
            var share = (fraction * 100).toLocaleString("pt-BR", {
                minimumFractionDigits: 1, maximumFractionDigits: 1
            }) + "%";
            var color = categoryColor(item.categoryName);
            var slice = svg("circle", { cx: 100, cy: 100, r: 78, "class": "rh-slice",
                stroke: color, "stroke-dasharray": (fraction * circumference) + " " + circumference,
                "stroke-dashoffset": -offset, transform: "rotate(-90 100 100)" });
            slice.appendChild(svg("title", {}, item.categoryName + ": " + money(item.totalCents) + " · " + share));
            slices.appendChild(slice);
            offset += fraction * circumference;
            var row = element("li", "");
            var dot = element("span", "rh-dot");
            // SVG attributes work with the panel's strict style-src policy.
            var swatch = svg("svg", { width: 8, height: 8, "aria-hidden": "true" });
            swatch.appendChild(svg("circle", { cx: 4, cy: 4, r: 4, fill: color }));
            dot.appendChild(swatch);
            dot.setAttribute("aria-hidden", "true");
            var name = element("span", "rh-name", item.categoryName);
            name.title = item.categoryName;
            var amount = element("span", "rh-amount", money(item.totalCents));
            amount.appendChild(element("span", "rh-share", share));
            row.appendChild(dot); row.appendChild(name); row.appendChild(amount);
            list.appendChild(row);
        });
        document.getElementById("homeScrollNote").textContent = categories.length > 6 ?
            "6 linhas visíveis · role para ver todas as categorias ↓" : "Todas as categorias estão visíveis";
        renderHistory();
    }

    function load() {
        status.hidden = false;
        status.className = "history-status";
        status.textContent = "Carregando os dados reais das compras…";
        retry.hidden = true;
        fetch("/api/v1/public/summary", { cache: "no-store", credentials: "omit" })
            .then(function (response) {
                if (!response.ok) throw new Error("Não foi possível consultar os dados das compras.");
                return response.json();
            }).then(function (data) {
                if (!data.months || !data.months.length || !Array.isArray(data.categorySpending)) {
                    throw new Error("O resumo de compras está indisponível.");
                }
                report = data;
                var previous = monthPicker.value;
                monthPicker.textContent = "";
                data.months.slice().reverse().forEach(function (month) {
                    var option = element("option", "", monthLabel(month.month, false));
                    option.value = month.month;
                    monthPicker.appendChild(option);
                });
                if (data.months.some(function (month) { return month.month === previous; })) monthPicker.value = previous;
                renderMonth();
                document.getElementById("homeUpdated").textContent = "Dados atualizados em " +
                    new Date(data.generatedAt).toLocaleString("pt-BR", { timeZone: data.period.timeZone }) +
                    " · " + data.period.timeZone;
                content.hidden = false;
                status.hidden = true;
            }).catch(function () {
                content.hidden = true;
                status.className = "history-status error";
                status.textContent = "Não foi possível carregar os dados reais. Tente novamente em instantes. O acesso pelo botão Entrar continua disponível.";
                retry.hidden = false;
            });
    }

    monthPicker.addEventListener("change", renderMonth);
    retry.addEventListener("click", load);
    load();
}());
