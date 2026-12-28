const assert = require("node:assert/strict");
const test = require("node:test");
const GestaoDom = require("../../main/resources/static/js/core/dom.js");

class FakeNode {
    constructor(tagName) {
        this.tagName = tagName;
        this.children = [];
        this.attributes = {};
        this.dataset = {};
        this.className = "";
        this._textContent = "";
        this._innerHTMLSet = false;
    }

    get textContent() {
        return this._textContent;
    }

    set textContent(v) {
        this._textContent = String(v);
    }

    set innerHTML(_v) {
        this._innerHTMLSet = true;
    }

    setAttribute(name, value) {
        this.attributes[name] = String(value);
    }

    appendChild(child) {
        this.children.push(child);
        return child;
    }

    addEventListener() {}
}

function fakeDocument() {
    return {
        createElement: (tag) => new FakeNode(tag),
        createTextNode: (str) => ({ nodeType: 3, textContent: String(str) })
    };
}

test("el nunca usa innerHTML e insere payloads XSS literalmente como texto", () => {
    const doc = fakeDocument();
    const xss = '<img src=x onerror="alert(1)"><script>steal()</script>';

    const node = GestaoDom.el(doc, "td", { className: "cell" }, [xss]);

    assert.equal(node._innerHTMLSet, false);
    assert.equal(node.children.length, 1);
    assert.equal(node.children[0].textContent, xss);
});

test("formatadores formatam moeda, data e vencimento de domínio com segurança", () => {
    assert.match(GestaoDom.formatarMoeda(250.5), /250,50/);
    assert.equal(GestaoDom.formatarData("2026-08-15"), "15/08/2026");
    assert.equal(GestaoDom.formatarData(""), "Não informada");
    assert.equal(GestaoDom.normalizarTextoBusca("São Paulo / Ação"), "sao paulo / acao");
});
