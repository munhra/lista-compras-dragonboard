(function () {
    "use strict";

    var connection = document.querySelector(".connection");
    var connectionText = document.getElementById("connectionText");
    var feedback = document.getElementById("backupFeedback");
    var selectFolder = document.getElementById("selectFolder");
    var backupNow = document.getElementById("backupNow");
    var selectRestore = document.getElementById("selectRestore");
    var forgetFolder = document.getElementById("forgetFolder");
    var logoutButton = document.getElementById("logoutButton");
    var latestStatus = null;

    function responseJson(response) {
        return response.json().catch(function () {
            return { error: "Resposta inválida da DragonBoard" };
        }).then(function (body) {
            if (!response.ok) throw new Error(body.error || "Operação não concluída");
            return body;
        });
    }

    function post(url) {
        return fetch(url, {
            method: "POST",
            headers: { "X-DragonBoard-Request": "1" }
        }).then(responseJson);
    }

    function dateTime(milliseconds) {
        if (!milliseconds) return "Ainda não realizado";
        return new Date(milliseconds).toLocaleString("pt-BR", {
            day: "2-digit",
            month: "short",
            year: "numeric",
            hour: "2-digit",
            minute: "2-digit"
        });
    }

    function fileSize(bytes) {
        if (bytes < 1024) return bytes + " bytes";
        if (bytes < 1024 * 1024) return Math.round(bytes / 1024) + " KB";
        return (bytes / (1024 * 1024)).toFixed(1).replace(".", ",") + " MB";
    }

    function setFeedback(kind, title, detail) {
        feedback.hidden = false;
        feedback.className = "import-status " + kind;
        feedback.textContent = "";
        var strong = document.createElement("strong");
        strong.textContent = title;
        feedback.appendChild(strong);
        if (detail) {
            var paragraph = document.createElement("p");
            paragraph.textContent = detail;
            feedback.appendChild(paragraph);
        }
    }

    function render(status) {
        latestStatus = status;
        document.getElementById("folderStatus").textContent =
            status.localConfigured ? "Pasta autorizada" : "Opcional · não configurada";
        document.getElementById("folderDetail").textContent = status.localConfigured ?
            "A DragonBoard possui acesso persistente somente à pasta escolhida." :
            "A nuvem funciona sem pasta; escolha uma para manter também uma cópia local.";
        document.getElementById("cloudStatus").textContent = status.cloudConfigured ?
            "Cloudflare R2 conectado" : "Não configurado";
        document.getElementById("cloudDetail").textContent = status.cloudConfigured ?
            (status.lastCloudSuccessAt ?
                "Último envio: " + dateTime(status.lastCloudSuccessAt) :
                "Aguardando o primeiro envio autenticado.") :
            "Importe BACKUP_API_URL e BACKUP_API_TOKEN pelo arquivo privado.";
        document.getElementById("lastBackup").textContent =
            dateTime(status.lastSuccessAt);
        document.getElementById("lastBackupFile").textContent =
            status.lastError ? "Última falha: " + status.lastError :
            (status.lastFileName || "Nenhum backup foi criado.");
        document.getElementById("automaticStatus").textContent = status.automatic ?
            "A cada " + status.intervalHours + " horas" : "Aguardando configuração";
        document.getElementById("retentionStatus").textContent =
            "Retenção: " + status.retentionCount + " arquivos";
        document.getElementById("databaseVersion").textContent =
            String(status.databaseVersion);
        backupNow.disabled = !status.configured;
        forgetFolder.disabled = !status.localConfigured;
        connection.classList.remove("offline");
        connectionText.textContent = "Conectado";
    }

    function loadStatus() {
        return fetch("/api/v1/backup/status", { cache: "no-store" })
            .then(responseJson).then(render).catch(function (error) {
                connection.classList.add("offline");
                connectionText.textContent = "Sem conexão";
                setFeedback("error", "Não foi possível consultar o backup", error.message);
            });
    }

    selectFolder.addEventListener("click", function () {
        selectFolder.disabled = true;
        post("/api/v1/backup/select-folder").then(function () {
            setFeedback("success", "Seletor aberto na DragonBoard",
                "Conclua a escolha da pasta na tela conectada à placa.");
            window.setTimeout(loadStatus, 5000);
        }).catch(function (error) {
            setFeedback("error", "Não foi possível abrir o seletor", error.message);
        }).then(function () { selectFolder.disabled = false; });
    });

    backupNow.addEventListener("click", function () {
        if (!latestStatus || !latestStatus.configured) return;
        backupNow.disabled = true;
        setFeedback("pending", "Criando backup",
            "Aguarde enquanto o banco é validado e enviado à nuvem e à pasta opcional.");
        post("/api/v1/backup/run").then(function (result) {
            setFeedback("success", "Backup concluído",
                result.fileName + " · " + fileSize(result.sizeBytes));
            return loadStatus();
        }).catch(function (error) {
            setFeedback("error", "Falha no backup", error.message);
        }).then(function () { backupNow.disabled = false; });
    });

    selectRestore.addEventListener("click", function () {
        if (!window.confirm(
                "Abrir o seletor de restauração na DragonBoard? A confirmação final " +
                "acontecerá na tela da placa.")) return;
        selectRestore.disabled = true;
        post("/api/v1/backup/select-restore").then(function () {
            setFeedback("success", "Seletor aberto na DragonBoard",
                "Escolha o arquivo SQLite e confirme a restauração na tela da placa.");
        }).catch(function (error) {
            setFeedback("error", "Não foi possível iniciar a restauração", error.message);
        }).then(function () { selectRestore.disabled = false; });
    });

    forgetFolder.addEventListener("click", function () {
        if (!latestStatus || !latestStatus.localConfigured) return;
        if (!window.confirm(
                "Desconectar a pasta? Os arquivos existentes não serão apagados, mas os " +
                "a cópia em nuvem continuará funcionando.")) return;
        forgetFolder.disabled = true;
        post("/api/v1/backup/forget-folder").then(function () {
            setFeedback("success", "Pasta desconectada",
                "Os backups existentes foram preservados.");
            return loadStatus();
        }).catch(function (error) {
            setFeedback("error", "Não foi possível desconectar", error.message);
        }).then(function () { forgetFolder.disabled = false; });
    });

    logoutButton.addEventListener("click", function () {
        logoutButton.disabled = true;
        fetch("/api/v1/auth/logout", {
            method: "POST",
            credentials: "same-origin",
            headers: { "X-DragonBoard-Request": "1" }
        }).then(function () {
            window.location.replace("/login");
        }).catch(function () {
            logoutButton.disabled = false;
            setFeedback("error", "Não foi possível sair", "Tente novamente.");
        });
    });

    loadStatus();
}());
