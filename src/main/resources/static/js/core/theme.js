(function (root, factory) {
    const api = factory();
    if (typeof module === "object" && module.exports) {
        module.exports = api;
        return;
    }
    root.GestaoTheme = api;
    root.addEventListener("DOMContentLoaded", function () {
        const ctrl = api.criarControlador({
            document: root.document,
            localStorage: root.localStorage,
            window: root
        });
        root.gestaoTheme = ctrl;
        ctrl.vincularBotoes();
    });
}(typeof window !== "undefined" ? window : globalThis, function () {
    "use strict";

    const STORAGE_KEY = "color-scheme";

    function criarControlador(options) {
        const doc = options.document;
        const storage = options.localStorage;
        const win = options.window;

        function obterMeta() {
            return doc && doc.querySelector ? doc.querySelector('meta[name="color-scheme"]') : null;
        }

        function lerSalvo() {
            try {
                const v = storage && storage.getItem ? storage.getItem(STORAGE_KEY) : null;
                return v === "light" || v === "dark" ? v : null;
            } catch (_e) {
                return null;
            }
        }

        function preferenciaSistema() {
            if (win && typeof win.matchMedia === "function") {
                return win.matchMedia("(prefers-color-scheme: dark)").matches ? "dark" : "light";
            }
            return "light";
        }

        function obterTemaAtual() {
            return lerSalvo() || preferenciaSistema();
        }

        function aplicarNoMeta(valorSalvo) {
            const meta = obterMeta();
            if (meta) {
                meta.content = valorSalvo || "light dark";
            }
            atualizarBotoes();
        }

        function definirTema(modo) {
            try {
                if (modo === "light" || modo === "dark") {
                    if (storage && storage.setItem) {
                        storage.setItem(STORAGE_KEY, modo);
                    }
                    aplicarNoMeta(modo);
                    return modo;
                }
                if (storage && storage.removeItem) {
                    storage.removeItem(STORAGE_KEY);
                }
                aplicarNoMeta(null);
                return preferenciaSistema();
            } catch (_e) {
                aplicarNoMeta(modo === "light" || modo === "dark" ? modo : null);
                return obterTemaAtual();
            }
        }

        function alternar() {
            const atual = obterTemaAtual();
            const alvo = atual === "dark" ? "light" : "dark";
            const sistema = preferenciaSistema();
            if (alvo === sistema) {
                return definirTema("system");
            }
            return definirTema(alvo);
        }

        function atualizarBotoes() {
            if (!doc || typeof doc.querySelectorAll !== "function") {
                return;
            }
            const atual = obterTemaAtual();
            const isDark = atual === "dark";
            doc.querySelectorAll("[data-theme-toggle]").forEach(function (btn) {
                btn.setAttribute("aria-pressed", String(isDark));
                const label = btn.querySelector("[data-theme-label]");
                if (label) {
                    label.textContent = isDark ? "Tema escuro" : "Tema claro";
                }
            });
        }

        function vincularBotoes() {
            if (!doc || typeof doc.querySelectorAll !== "function") {
                return;
            }
            doc.querySelectorAll("[data-theme-toggle]").forEach(function (btn) {
                btn.addEventListener("click", function () {
                    alternar();
                });
            });
            atualizarBotoes();
        }

        if (win && typeof win.addEventListener === "function") {
            win.addEventListener("storage", function (ev) {
                if (!ev || ev.key === STORAGE_KEY || ev.key === null) {
                    aplicarNoMeta(lerSalvo());
                }
            });
        }

        aplicarNoMeta(lerSalvo());

        return {
            obterTemaAtual: obterTemaAtual,
            definirTema: definirTema,
            alternar: alternar,
            vincularBotoes: vincularBotoes
        };
    }

    return { criarControlador: criarControlador };
}));
