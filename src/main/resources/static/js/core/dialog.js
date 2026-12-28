(function (root, factory) {
    const api = factory();
    if (typeof module === "object" && module.exports) {
        module.exports = api;
        return;
    }
    root.GestaoDialog = api;
    root.addEventListener("DOMContentLoaded", function () {
        api.instalarLightDismissFallback(root.document);
    });
}(typeof window !== "undefined" ? window : globalThis, function () {
    "use strict";

    function foraDoDialog(e, dialog) {
        const r = dialog.getBoundingClientRect();
        return e.clientX < r.left || e.clientX > r.right || e.clientY < r.top || e.clientY > r.bottom;
    }

    function instalarLightDismissFallback(doc) {
        if (typeof HTMLDialogElement === "undefined" || ("closedBy" in HTMLDialogElement.prototype)) {
            return;
        }
        doc.querySelectorAll('dialog[closedby="any"]').forEach(function (dialog) {
            let pressedOutside = false;
            dialog.addEventListener("pointerdown", function (e) {
                pressedOutside = foraDoDialog(e, dialog);
            });
            dialog.addEventListener("pointerup", function (e) {
                if (pressedOutside && foraDoDialog(e, dialog)) {
                    dialog.close("");
                }
            });
        });
    }

    function confirmar(doc, opcoes) {
        const dialog = doc.getElementById("global-confirm-dialog");
        if (!dialog || typeof dialog.showModal !== "function") {
            return Promise.resolve(window.confirm(opcoes.mensagem || "Confirmar ação?"));
        }

        const tituloEl = doc.getElementById("confirm-dialog-title");
        const msgEl = doc.getElementById("confirm-dialog-message");
        const confirmBtn = doc.getElementById("confirm-dialog-ok");
        const cancelBtn = doc.getElementById("confirm-dialog-cancel");

        if (tituloEl) {
            tituloEl.textContent = opcoes.titulo || "Confirmar ação";
        }
        if (msgEl) {
            msgEl.textContent = opcoes.mensagem || "";
        }
        if (confirmBtn) {
            confirmBtn.textContent = opcoes.confirmLabel || "Confirmar";
            confirmBtn.className = "btn " + (opcoes.danger === false ? "btn-primary" : "btn-danger");
        }
        if (cancelBtn) {
            cancelBtn.textContent = opcoes.cancelLabel || "Cancelar";
        }

        return new Promise(function (resolve) {
            dialog.returnValue = "";
            dialog.addEventListener("close", function onClose() {
                const confirmed = dialog.returnValue === "confirm";
                dialog.returnValue = "";
                resolve(confirmed);
            }, { once: true });
            dialog.showModal();
        });
    }

    return {
        instalarLightDismissFallback: instalarLightDismissFallback,
        confirmar: confirmar
    };
}));
