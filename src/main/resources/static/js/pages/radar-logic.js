(function (root, factory) {
    const api = factory();
    if (typeof module === "object" && module.exports) {
        module.exports = api;
        return;
    }
    root.GestaoRadarLogic = api;
}(typeof window !== "undefined" ? window : globalThis, function () {
    "use strict";

    function mesclarPaginas(acumulados, novosItens) {
        const lista = Array.isArray(acumulados) ? acumulados.slice() : [];
        const indicePorId = new Map();
        lista.forEach(function (item, idx) {
            if (item && item.placeId) {
                indicePorId.set(item.placeId, idx);
            }
        });

        (Array.isArray(novosItens) ? novosItens : []).forEach(function (novo) {
            if (!novo || !novo.placeId) {
                return;
            }
            if (indicePorId.has(novo.placeId)) {
                lista[indicePorId.get(novo.placeId)] = novo;
            } else {
                indicePorId.set(novo.placeId, lista.length);
                lista.push(novo);
            }
        });

        return lista;
    }

    function filtrarEOrdenar(itens, filtros) {
        const cfg = filtros || {};
        const notaMinima = Number(cfg.notaMinima) || 0;
        const avaliacoesMinimas = Number(cfg.avaliacoesMinimas) || 0;
        const ocultarTriados = cfg.ocultarTriados !== false;
        const ordenacao = cfg.ordenacao || "GOOGLE";

        const filtrados = (Array.isArray(itens) ? itens : []).filter(function (item) {
            if (!item) {
                return false;
            }
            if (ocultarTriados && (item.statusTriagem === "IMPORTADO" || item.statusTriagem === "DESCARTADO")) {
                return false;
            }
            const nota = item.nota === null || item.nota === undefined ? 0 : Number(item.nota);
            if (notaMinima > 0 && nota < notaMinima) {
                return false;
            }
            const avaliacoes = item.totalAvaliacoes === null || item.totalAvaliacoes === undefined
                ? 0
                : Number(item.totalAvaliacoes);
            if (avaliacoesMinimas > 0 && avaliacoes < avaliacoesMinimas) {
                return false;
            }
            return true;
        });

        if (ordenacao === "NOTA_DESC") {
            return filtrados.slice().sort(function (a, b) {
                const diffNota = (Number(b.nota) || 0) - (Number(a.nota) || 0);
                if (diffNota !== 0) {
                    return diffNota;
                }
                return (Number(b.totalAvaliacoes) || 0) - (Number(a.totalAvaliacoes) || 0);
            });
        }

        if (ordenacao === "AVALIACOES_DESC") {
            return filtrados.slice().sort(function (a, b) {
                const diffAval = (Number(b.totalAvaliacoes) || 0) - (Number(a.totalAvaliacoes) || 0);
                if (diffAval !== 0) {
                    return diffAval;
                }
                return (Number(b.nota) || 0) - (Number(a.nota) || 0);
            });
        }

        return filtrados;
    }

    function calcularProgressoCota(status) {
        const s = status || {};
        const percentual = Math.max(0, Math.min(100, Math.round(Number(s.percentualUso) || 0)));

        if (s.apiConfigurada === false) {
            return {
                percentual: percentual,
                nivel: "warning",
                badgeClass: "badge badge-warning",
                badgeLabel: "API não configurada",
                progressClass: "radar-progress is-warning"
            };
        }
        if (s.bloqueado) {
            return {
                percentual: 100,
                nivel: "danger",
                badgeClass: "badge badge-danger",
                badgeLabel: "Limite mensal atingido (100%)",
                progressClass: "radar-progress is-danger"
            };
        }
        if (s.alertaAtivo) {
            return {
                percentual: percentual,
                nivel: "warning",
                badgeClass: "badge badge-warning",
                badgeLabel: "Atenção: " + percentual + "% da cota",
                progressClass: "radar-progress is-warning"
            };
        }
        return {
            percentual: percentual,
            nivel: "normal",
            badgeClass: "badge badge-success",
            badgeLabel: "Cota saudável",
            progressClass: "radar-progress"
        };
    }

    function urlExternaSegura(rawUrl) {
        if (!rawUrl || typeof rawUrl !== "string") {
            return null;
        }
        const limpo = rawUrl.trim();
        if (!limpo) {
            return null;
        }
        try {
            const parsed = new URL(limpo);
            if (parsed.protocol === "http:" || parsed.protocol === "https:") {
                return parsed.href;
            }
            return null;
        } catch (_err) {
            return null;
        }
    }

    function montarResumoBusca(acumulado, visiveisCount) {
        const a = acumulado || {};
        const partes = [
            (Number(visiveisCount) || 0) + " exibidos",
            (Number(a.totalQualificados) || 0) + " sem site de " + (Number(a.totalAnalisados) || 0) + " analisados",
            "Página " + (Number(a.paginaAtual) || 1) + "/" + (Number(a.maxPaginas) || 3)
        ];
        if (Number(a.fechadosIgnorados) > 0) {
            partes.push(a.fechadosIgnorados + " fechados ignorados");
        }
        if (Number(a.comSiteProprioIgnorados) > 0) {
            partes.push(a.comSiteProprioIgnorados + " já com site próprio");
        }
        return partes.join(" • ");
    }

    return {
        mesclarPaginas: mesclarPaginas,
        filtrarEOrdenar: filtrarEOrdenar,
        calcularProgressoCota: calcularProgressoCota,
        urlExternaSegura: urlExternaSegura,
        montarResumoBusca: montarResumoBusca
    };
}));
