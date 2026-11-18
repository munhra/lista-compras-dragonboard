(function () {
    "use strict";

    var form = document.getElementById("loginForm");
    var username = document.getElementById("username");
    var password = document.getElementById("password");
    var button = document.getElementById("loginButton");
    var status = document.getElementById("loginStatus");

    function destination() {
        var value = new URLSearchParams(window.location.search).get("next") || "/painel";
        if (value === "/" || value.charAt(0) !== "/" || value.indexOf("//") === 0 ||
                value.indexOf("\\") !== -1) return "/painel";
        return value;
    }

    function showError(message) {
        status.hidden = false;
        status.textContent = message;
    }

    form.addEventListener("submit", function (event) {
        event.preventDefault();
        status.hidden = true;
        button.disabled = true;
        button.textContent = "Verificando…";

        var body = new URLSearchParams();
        body.set("username", username.value);
        body.set("password", password.value);
        fetch("/api/v1/auth/login", {
            method: "POST",
            credentials: "same-origin",
            headers: {
                "Content-Type": "application/x-www-form-urlencoded;charset=UTF-8",
                "X-DragonBoard-Request": "1"
            },
            body: body.toString()
        }).then(function (response) {
            return response.json().catch(function () {
                return { error: "Resposta inválida da DragonBoard" };
            }).then(function (result) {
                if (!response.ok) throw new Error(result.error || "Não foi possível entrar");
                return result;
            });
        }).then(function () {
            window.location.replace(destination());
        }).catch(function (error) {
            password.focus();
            password.select();
            showError(error.message);
        }).then(function () {
            button.disabled = false;
            button.textContent = "Entrar";
        });
    });
}());
