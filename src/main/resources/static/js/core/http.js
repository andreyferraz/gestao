(function (root, factory) {
    const api = factory();
    if (typeof module === "object" && module.exports) {
        module.exports = api;
        return;
    }
    root.GestaoHttp = api;
    root.gestaoApi = api.criarCliente({
        document: root.document,
        fetch: root.fetch.bind(root),
        onSessionExpired: function () {
            const ctx = api.obterContextPath(root.document);
            root.location.assign(ctx + "/login?expired");
        }
    });
}(typeof window !== "undefined" ? window : globalThis, function () {
    "use strict";

    function lerMeta(doc, nome) {
        const meta = doc && doc.querySelector ? doc.querySelector('meta[name="' + nome + '"]') : null;
        return meta ? meta.getAttribute("content") || "" : "";
    }

    function obterContextPath(doc) {
        const bruto = lerMeta(doc, "app-context-path");
        if (!bruto || bruto === "/") {
            return "";
        }
        return bruto.replace(/\/+$/, "");
    }

    function criarCliente(options) {
        const doc = options.document;
        const fetchFn = options.fetch;
        const onSessionExpired = options.onSessionExpired || function () {};
        const contextPath = obterContextPath(doc);

        function montarUrl(caminho) {
            if (!caminho) {
                return contextPath || "/";
            }
            if (/^https?:\/\//i.test(caminho)) {
                return caminho;
            }
            const normalizado = caminho.startsWith("/") ? caminho : "/" + caminho;
            return contextPath + normalizado;
        }

        function headersComCsrf(extra, method) {
            const headers = Object.assign({ Accept: "application/json" }, extra || {});
            const m = String(method || "GET").toUpperCase();
            if (m !== "GET" && m !== "HEAD" && m !== "OPTIONS") {
                const token = lerMeta(doc, "_csrf");
                const headerName = lerMeta(doc, "_csrf_header");
                if (token && headerName) {
                    headers[headerName] = token;
                }
            }
            return headers;
        }

        function detectarSessaoExpirada(response) {
            if (response.status === 401) {
                return true;
            }
            if (response.redirected && response.url && response.url.indexOf("/login") >= 0) {
                return true;
            }
            return false;
        }

        async function extrairMensagemErro(response, fallback) {
            try {
                const payload = await response.json();
                if (payload && payload.message) {
                    return payload.message;
                }
            } catch (_ignored) {
                // Resposta sem JSON
            }
            return fallback || ("Falha na requisição (HTTP " + response.status + ").");
        }

        async function request(caminho, config) {
            const cfg = config || {};
            const method = (cfg.method || "GET").toUpperCase();
            const headers = headersComCsrf(cfg.headers, method);
            const init = {
                method: method,
                headers: headers,
                credentials: "same-origin"
            };

            if (cfg.body !== undefined && cfg.body !== null) {
                const isFormData = typeof FormData !== "undefined" && cfg.body instanceof FormData;
                if (isFormData || typeof cfg.body === "string") {
                    init.body = cfg.body;
                } else {
                    headers["Content-Type"] = "application/json";
                    init.body = JSON.stringify(cfg.body);
                }
            }

            const response = await fetchFn(montarUrl(caminho), init);
            if (detectarSessaoExpirada(response)) {
                onSessionExpired();
                throw new Error("Sessão expirada. Faça login novamente.");
            }
            return response;
        }

        async function requestJson(caminho, config) {
            const response = await request(caminho, config);
            if (!response.ok) {
                const msg = await extrairMensagemErro(response, config && config.errorMessage);
                throw new Error(msg);
            }
            if (response.status === 204) {
                return null;
            }
            return response.json();
        }

        return {
            contextPath: contextPath,
            montarUrl: montarUrl,
            headersComCsrf: headersComCsrf,
            request: request,
            requestJson: requestJson,
            extrairMensagemErro: extrairMensagemErro
        };
    }

    return {
        obterContextPath: obterContextPath,
        criarCliente: criarCliente
    };
}));
