(function () {
    "use strict";

    var nextId = 1;

    function responseJson(response) {
        return response.json().catch(function () {
            return { error: "Resposta inválida da DragonBoard" };
        }).then(function (body) {
            if (!response.ok) throw new Error(body.error || "Operação não concluída");
            return body;
        });
    }

    function create(host, options) {
        options = options || {};
        var instanceId = nextId++;
        var selected = null;
        var results = [];
        var activeIndex = -1;
        var timer = null;
        var requestNumber = 0;

        host.classList.add("category-combobox");
        var input = document.createElement("input");
        input.type = "search";
        input.autocomplete = "off";
        input.placeholder = options.placeholder || "Digite para pesquisar categorias";
        input.setAttribute("role", "combobox");
        input.setAttribute("aria-autocomplete", "list");
        input.setAttribute("aria-expanded", "false");
        var listId = "category-options-" + instanceId;
        input.setAttribute("aria-controls", listId);
        if (options.ariaLabel) input.setAttribute("aria-label", options.ariaLabel);

        var hidden = document.createElement("input");
        hidden.type = "hidden";
        hidden.name = options.inputName || "categoryId";

        var clear = document.createElement("button");
        clear.type = "button";
        clear.className = "category-combobox-clear";
        clear.setAttribute("aria-label", "Limpar categoria");
        clear.title = "Limpar categoria";
        clear.textContent = "×";
        clear.hidden = true;

        var list = document.createElement("div");
        list.id = listId;
        list.className = "category-combobox-options";
        list.setAttribute("role", "listbox");
        list.hidden = true;

        var status = document.createElement("p");
        status.className = "category-combobox-status";
        status.setAttribute("aria-live", "polite");
        status.hidden = true;

        host.appendChild(input);
        host.appendChild(hidden);
        host.appendChild(clear);
        host.appendChild(list);
        host.appendChild(status);

        function close() {
            list.hidden = true;
            input.setAttribute("aria-expanded", "false");
            input.removeAttribute("aria-activedescendant");
            activeIndex = -1;
        }

        function select(category) {
            selected = category;
            hidden.value = String(category.id);
            input.value = category.name;
            clear.hidden = false;
            status.hidden = true;
            close();
        }

        function clearSelection(keepText) {
            selected = null;
            hidden.value = "";
            clear.hidden = true;
            if (!keepText) input.value = "";
        }

        function render(categories) {
            results = categories;
            activeIndex = -1;
            list.textContent = "";
            if (categories.length === 0) {
                var empty = document.createElement("p");
                empty.className = "category-combobox-empty";
                empty.textContent = "Nenhuma categoria encontrada.";
                list.appendChild(empty);
            } else {
                categories.forEach(function (category, index) {
                    var option = document.createElement("button");
                    option.type = "button";
                    option.id = listId + "-option-" + index;
                    option.className = "category-combobox-option";
                    option.setAttribute("role", "option");
                    option.setAttribute("aria-selected", "false");
                    var name = document.createElement("strong");
                    name.textContent = category.name;
                    var detail = document.createElement("span");
                    detail.textContent = category.printable ?
                        (category.internalCode + " · imprimível") :
                        "Somente catálogo";
                    option.appendChild(name);
                    option.appendChild(detail);
                    option.addEventListener("click", function () {
                        select(category);
                    });
                    list.appendChild(option);
                });
            }
            list.hidden = false;
            input.setAttribute("aria-expanded", "true");
        }

        function search() {
            var currentRequest = ++requestNumber;
            status.hidden = false;
            status.className = "category-combobox-status";
            status.textContent = "Pesquisando…";
            fetch("/api/v1/categories/search?q=" +
                    encodeURIComponent(input.value.trim()) + "&limit=12", {
                cache: "no-store"
            }).then(responseJson).then(function (data) {
                if (currentRequest !== requestNumber) return;
                status.hidden = true;
                render(data.categories);
            }).catch(function (error) {
                if (currentRequest !== requestNumber) return;
                close();
                status.hidden = false;
                status.className = "category-combobox-status error";
                status.textContent = error.message;
            });
        }

        function scheduleSearch() {
            if (timer !== null) window.clearTimeout(timer);
            timer = window.setTimeout(search, 180);
        }

        function setActive(index) {
            if (results.length === 0) return;
            activeIndex = (index + results.length) % results.length;
            var optionsList = list.querySelectorAll("[role=option]");
            Array.prototype.forEach.call(optionsList, function (option, optionIndex) {
                var active = optionIndex === activeIndex;
                option.setAttribute("aria-selected", active ? "true" : "false");
                if (active) option.scrollIntoView({ block: "nearest" });
            });
            input.setAttribute("aria-activedescendant",
                listId + "-option-" + activeIndex);
        }

        input.addEventListener("focus", scheduleSearch);
        input.addEventListener("input", function () {
            if (!selected || input.value !== selected.name) clearSelection(true);
            scheduleSearch();
        });
        input.addEventListener("keydown", function (event) {
            if (event.key === "Escape") {
                close();
                return;
            }
            if (event.key === "ArrowDown") {
                event.preventDefault();
                if (list.hidden) search();
                else setActive(activeIndex + 1);
                return;
            }
            if (event.key === "ArrowUp") {
                event.preventDefault();
                if (!list.hidden) setActive(activeIndex - 1);
                return;
            }
            if (event.key === "Enter" && !list.hidden && activeIndex >= 0) {
                event.preventDefault();
                select(results[activeIndex]);
            }
        });
        clear.addEventListener("click", function () {
            clearSelection(false);
            close();
            input.focus();
        });
        document.addEventListener("click", function (event) {
            if (!host.contains(event.target)) close();
        });

        return {
            value: function () {
                return hidden.value;
            },
            clear: function () {
                clearSelection(false);
                close();
            },
            setSelection: function (category) {
                if (!category || !category.id) {
                    clearSelection(false);
                    return;
                }
                select({
                    id: category.id,
                    name: category.name,
                    internalCode: category.internalCode || null,
                    printable: !!category.printable
                });
            },
            validate: function () {
                if (input.value.trim().length > 0 && hidden.value.length === 0) {
                    throw new Error(
                        "Selecione uma categoria da lista ou limpe o campo.");
                }
                return true;
            },
            focus: function () {
                input.focus();
            }
        };
    }

    window.DragonCategoryCombobox = { create: create };
}());
