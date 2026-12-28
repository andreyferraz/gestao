const assert = require("node:assert/strict");
const test = require("node:test");
const GestaoHttp = require("../../main/resources/static/js/core/http.js");

function criarDoc(metas) {
    return {
        querySelector: (sel) => {
            const m = sel.match(/^meta\[name="(.+)"\]$/);
            if (!m || !(m[1] in metas)) return null;
            return { getAttribute: () => metas[m[1]] };
        }
    };
}

test("apiFetch prefixa contextPath, injeta CSRF em mutações e extrai ApiError", async () => {
    const reqs = [];
    const doc = criarDoc({
        "app-context-path": "/gestao/",
        "_csrf": "tok-abc",
        "_csrf_header": "X-CSRF-TOKEN"
    });
    const client = GestaoHttp.criarCliente({
        document: doc,
        fetch: async (url, options) => {
            reqs.push({ url, options });
            return {
                ok: true,
                status: 200,
                redirected: false,
                url: "http://localhost/gestao/clientes",
                headers: { get: () => "application/json" },
                json: async () => ({ id: "1" })
            };
        },
        onSessionExpired: () => {}
    });

    const data = await client.requestJson("/clientes", {
        method: "POST",
        body: { nome: "Orion" }
    });

    assert.deepEqual(data, { id: "1" });
    assert.equal(reqs[0].url, "/gestao/clientes");
    assert.equal(reqs[0].options.headers["X-CSRF-TOKEN"], "tok-abc");
    assert.equal(reqs[0].options.headers["Content-Type"], "application/json");
});

test("apiFetch detecta sessão expirada em 401 e aciona callback", async () => {
    let expired = false;
    const client = GestaoHttp.criarCliente({
        document: criarDoc({ "app-context-path": "/gestao" }),
        fetch: async () => ({
            ok: false,
            status: 401,
            redirected: false,
            url: "http://localhost/gestao/clientes",
            headers: { get: () => "application/json" },
            json: async () => ({ message: "Unauthorized" })
        }),
        onSessionExpired: () => { expired = true; }
    });

    await assert.rejects(() => client.requestJson("/clientes"));
    assert.equal(expired, true);
});
