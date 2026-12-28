const assert = require("node:assert/strict");
const test = require("node:test");
const GestaoTheme = require("../../main/resources/static/js/core/theme.js");

function criarAmbienteTema(systemDark) {
    const storage = new Map();
    const meta = { content: "light dark" };
    const listeners = {};
    return {
        meta,
        storage,
        document: {
            querySelector: (sel) => sel === 'meta[name="color-scheme"]' ? meta : null
        },
        localStorage: {
            getItem: (k) => storage.has(k) ? storage.get(k) : null,
            setItem: (k, v) => storage.set(k, String(v)),
            removeItem: (k) => storage.delete(k)
        },
        window: {
            matchMedia: () => ({ matches: systemDark }),
            addEventListener: (ev, fn) => { listeners[ev] = fn; }
        },
        listeners
    };
}

test("toggle alterna para o oposto do tema visível e remove override ao voltar ao sistema", () => {
    const env = criarAmbienteTema(false); // sistema = light
    const ctrl = GestaoTheme.criarControlador(env);

    assert.equal(ctrl.obterTemaAtual(), "light");
    assert.equal(ctrl.alternar(), "dark");
    assert.equal(env.meta.content, "dark");
    assert.equal(env.storage.get("color-scheme"), "dark");

    // Alternar novamente volta para light (que coincide com sistema) -> limpa storage
    assert.equal(ctrl.alternar(), "light");
    assert.equal(env.meta.content, "light dark");
    assert.equal(env.storage.has("color-scheme"), false);
});

test("definirTema aceita system, light e dark e sincroniza via evento storage", () => {
    const env = criarAmbienteTema(true);
    const ctrl = GestaoTheme.criarControlador(env);

    ctrl.definirTema("light");
    assert.equal(env.meta.content, "light");
    assert.equal(env.storage.get("color-scheme"), "light");

    // Outra aba voltou para sistema
    env.storage.delete("color-scheme");
    env.listeners.storage({ key: "color-scheme" });
    assert.equal(env.meta.content, "light dark");
});
