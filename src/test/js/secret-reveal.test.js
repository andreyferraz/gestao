const assert = require("node:assert/strict");
const test = require("node:test");
const GestaoSecret = require("../../main/resources/static/js/core/secret-reveal.js");

class FakeEl {
    constructor() {
        this.textContent = "";
        this.hidden = false;
        this.disabled = false;
        this.attributes = {};
        this.listeners = {};
    }
    setAttribute(k, v) { this.attributes[k] = String(v); }
    getAttribute(k) { return this.attributes[k] || null; }
    addEventListener(e, fn) { this.listeners[e] = fn; }
}

test("secret reveal inicia mascarado, busca sob demanda e auto-oculta após 30s", async () => {
    const valueEl = new FakeEl();
    const toggleBtn = new FakeEl();
    const copyBtn = new FakeEl();
    const statusEl = new FakeEl();

    let scheduledFn = null;
    let scheduledMs = 0;
    const calls = [];
    let copiedText = "";

    const ctrl = GestaoSecret.criarControlador({
        clienteId: "cli-1",
        possuiSegredo: true,
        elements: { valueEl, toggleBtn, copyBtn, statusEl },
        buscarSegredo: async (id) => {
            calls.push(id);
            return "root:MinhaSenha#2026";
        },
        copyText: async (text) => { copiedText = text; },
        setTimeout: (fn, ms) => { scheduledFn = fn; scheduledMs = ms; return 1; },
        clearTimeout: () => {}
    });

    assert.equal(valueEl.textContent, "••••••••••••••••");
    assert.equal(toggleBtn.getAttribute("aria-pressed"), "false");
    assert.equal(copyBtn.disabled, true);
    assert.equal(calls.length, 0);

    await ctrl.alternar();

    assert.deepEqual(calls, ["cli-1"]);
    assert.equal(valueEl.textContent, "root:MinhaSenha#2026");
    assert.equal(toggleBtn.getAttribute("aria-pressed"), "true");
    assert.equal(copyBtn.disabled, false);
    assert.equal(scheduledMs, 30000);

    await ctrl.copiar();
    assert.equal(copiedText, "root:MinhaSenha#2026");

    // Dispara timer de auto-ocultação
    scheduledFn();
    assert.equal(valueEl.textContent, "••••••••••••••••");
    assert.equal(toggleBtn.getAttribute("aria-pressed"), "false");
    assert.equal(copyBtn.disabled, true);
});
