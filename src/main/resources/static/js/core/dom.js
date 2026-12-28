(function (root, factory) {
    const api = factory();
    if (typeof module === "object" && module.exports) {
        module.exports = api;
        return;
    }
    root.GestaoDom = api;
}(typeof window !== "undefined" ? window : globalThis, function () {
    "use strict";

    const moedaFormatter = new Intl.NumberFormat("pt-BR", {
        style: "currency",
        currency: "BRL"
    });

    function el(doc, tag, props, children) {
        const node = doc.createElement(tag);
        if (props) {
            Object.keys(props).forEach(function (key) {
                const val = props[key];
                if (val === undefined || val === null || val === false) {
                    return;
                }
                if (key === "className") {
                    node.className = String(val);
                } else if (key === "text") {
                    node.textContent = String(val);
                } else if (key === "dataset" && typeof val === "object") {
                    Object.keys(val).forEach(function (dKey) {
                        node.dataset[dKey] = String(val[dKey]);
                    });
                } else if (key === "on" && typeof val === "object") {
                    Object.keys(val).forEach(function (evName) {
                        node.addEventListener(evName, val[evName]);
                    });
                } else if (key === "disabled" || key === "hidden" || key === "checked" || key === "selected") {
                    node[key] = Boolean(val);
                } else {
                    node.setAttribute(key, val === true ? "" : String(val));
                }
            });
        }
        if (Array.isArray(children)) {
            children.forEach(function (child) {
                if (child === null || child === undefined || child === false) {
                    return;
                }
                if (typeof child === "string" || typeof child === "number") {
                    node.appendChild(doc.createTextNode(String(child)));
                } else {
                    node.appendChild(child);
                }
            });
        }
        return node;
    }

    function formatarMoeda(valor) {
        return moedaFormatter.format(Number(valor) || 0);
    }

    function formatarData(isoDate) {
        if (!isoDate) {
            return "Não informada";
        }
        const partes = String(isoDate).trim().split("-");
        if (partes.length === 3) {
            return partes[2].slice(0, 2) + "/" + partes[1] + "/" + partes[0];
        }
        return String(isoDate);
    }

    function formatarDataHora(isoTimestamp) {
        if (!isoTimestamp) {
            return "Data indisponível";
        }
        const data = new Date(isoTimestamp);
        if (Number.isNaN(data.getTime())) {
            return String(isoTimestamp);
        }
        return new Intl.DateTimeFormat("pt-BR", {
            dateStyle: "short",
            timeStyle: "short"
        }).format(data);
    }

    function diasParaVencerDominio(isoDate) {
        if (!isoDate) {
            return null;
        }
        const partes = String(isoDate).split("-");
        if (partes.length !== 3) {
            return null;
        }
        const vencimento = new Date(Number(partes[0]), Number(partes[1]) - 1, Number(partes[2]));
        if (Number.isNaN(vencimento.getTime())) {
            return null;
        }
        const agora = new Date();
        const hoje = new Date(agora.getFullYear(), agora.getMonth(), agora.getDate());
        return Math.round((vencimento.getTime() - hoje.getTime()) / (1000 * 60 * 60 * 24));
    }

    function normalizarTextoBusca(texto) {
        return String(texto || "")
            .normalize("NFD")
            .replace(/[\u0300-\u036f]/g, "")
            .toLowerCase()
            .trim();
    }

    return {
        el: el,
        formatarMoeda: formatarMoeda,
        formatarData: formatarData,
        formatarDataHora: formatarDataHora,
        diasParaVencerDominio: diasParaVencerDominio,
        normalizarTextoBusca: normalizarTextoBusca
    };
}));
