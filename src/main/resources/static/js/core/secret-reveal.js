(function (root, factory) {
    const api = factory();
    if (typeof module === "object" && module.exports) {
        module.exports = api;
        return;
    }
    root.GestaoSecret = api;
}(typeof window !== "undefined" ? window : globalThis, function () {
    "use strict";

    const MASCARA = "••••••••••••••••";
    const AUTO_HIDE_MS = 30000;

    function criarControlador(options) {
        const clienteId = options.clienteId;
        const possuiSegredo = Boolean(options.possuiSegredo);
        const els = options.elements;
        const buscarSegredo = options.buscarSegredo;
        const copyText = options.copyText;
        const setTimeoutFn = options.setTimeout || setTimeout;
        const clearTimeoutFn = options.clearTimeout || clearTimeout;

        let valorEmMemoria = null;
        let timerId = null;

        function limparTimer() {
            if (timerId !== null) {
                clearTimeoutFn(timerId);
                timerId = null;
            }
        }

        function ocultar(mensagem) {
            limparTimer();
            valorEmMemoria = null;
            if (els.valueEl) {
                els.valueEl.textContent = possuiSegredo ? MASCARA : "Nenhuma informação sensível cadastrada.";
            }
            if (els.toggleBtn) {
                els.toggleBtn.setAttribute("aria-pressed", "false");
                els.toggleBtn.textContent = "Revelar";
                els.toggleBtn.disabled = !possuiSegredo;
            }
            if (els.copyBtn) {
                els.copyBtn.disabled = true;
            }
            if (els.statusEl) {
                els.statusEl.textContent = mensagem || (possuiSegredo
                    ? "Protegido com AES-256-GCM. Clique em Revelar para consultar."
                    : "");
            }
        }

        async function revelar() {
            if (!possuiSegredo) {
                return;
            }
            if (els.toggleBtn) {
                els.toggleBtn.disabled = true;
            }
            if (els.statusEl) {
                els.statusEl.textContent = "Descriptografando sob demanda...";
            }
            try {
                const segredo = await buscarSegredo(clienteId);
                valorEmMemoria = segredo || "";
                if (els.valueEl) {
                    els.valueEl.textContent = valorEmMemoria || "Sem informações cadastradas.";
                }
                if (els.toggleBtn) {
                    els.toggleBtn.setAttribute("aria-pressed", "true");
                    els.toggleBtn.textContent = "Ocultar";
                    els.toggleBtn.disabled = false;
                }
                if (els.copyBtn) {
                    els.copyBtn.disabled = !valorEmMemoria;
                }
                if (els.statusEl) {
                    els.statusEl.textContent = "Acesso auditado. Será ocultado automaticamente em 30 segundos.";
                }
                limparTimer();
                timerId = setTimeoutFn(function () {
                    ocultar("Ocultado automaticamente após 30 segundos por segurança.");
                }, AUTO_HIDE_MS);
            } catch (err) {
                ocultar(err && err.message ? err.message : "Não foi possível carregar as informações.");
            }
        }

        async function alternar() {
            if (valorEmMemoria !== null) {
                ocultar("Ocultado.");
                return;
            }
            await revelar();
        }

        async function copiar() {
            if (!valorEmMemoria) {
                return false;
            }
            try {
                await copyText(valorEmMemoria);
                if (els.statusEl) {
                    els.statusEl.textContent = "Copiado para a área de transferência.";
                }
                return true;
            } catch (_err) {
                if (els.statusEl) {
                    els.statusEl.textContent = "Não foi possível copiar automaticamente.";
                }
                return false;
            }
        }

        if (els.toggleBtn) {
            els.toggleBtn.addEventListener("click", function () {
                alternar();
            });
        }
        if (els.copyBtn) {
            els.copyBtn.addEventListener("click", function () {
                copiar();
            });
        }

        ocultar();

        return {
            alternar: alternar,
            ocultar: ocultar,
            copiar: copiar
        };
    }

    return {
        MASCARA: MASCARA,
        AUTO_HIDE_MS: AUTO_HIDE_MS,
        criarControlador: criarControlador
    };
}));
