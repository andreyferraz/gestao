(function (root) {
    "use strict";

    const NOMES_MESES = [
        "Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho",
        "Julho", "Agosto", "Setembro", "Outubro", "Novembro", "Dezembro"
    ];

    root.addEventListener("DOMContentLoaded", function () {
        const doc = root.document;
        const api = root.gestaoApi;
        const dom = root.GestaoDom;

        const modoMensalBtn = doc.getElementById("modo-mensal");
        const modoAnualBtn = doc.getElementById("modo-anual");
        const filtroMensal = doc.getElementById("filtro-mensal");
        const filtroAnual = doc.getElementById("filtro-anual");
        const mesSelect = doc.getElementById("relatorio-mes");
        const anoMensalInput = doc.getElementById("relatorio-ano-mensal");
        const anoAnualInput = doc.getElementById("relatorio-ano-anual");
        const abrirPdfLink = doc.getElementById("abrir-pdf-mensal");
        const entradasEl = doc.getElementById("rel-total-entradas");
        const saidasEl = doc.getElementById("rel-total-saidas");
        const saldoEl = doc.getElementById("rel-saldo");
        const tituloEl = doc.getElementById("relatorio-resultado-titulo");
        const previewEl = doc.getElementById("report-preview");
        const feedbackEl = doc.getElementById("relatorio-feedback");

        if (!filtroMensal || !api || !dom) {
            return;
        }

        const agora = new Date();
        mesSelect.value = String(agora.getMonth() + 1);
        anoMensalInput.value = String(agora.getFullYear());
        anoAnualInput.value = String(agora.getFullYear());

        function atualizarLinkPdf() {
            const ano = Number(anoMensalInput.value) || agora.getFullYear();
            const mes = Number(mesSelect.value) || (agora.getMonth() + 1);
            abrirPdfLink.href = api.montarUrl(
                "/relatorios/mensal/pdf?ano=" + encodeURIComponent(ano)
                + "&mes=" + encodeURIComponent(mes)
                + "&autoprint=true"
            );
        }

        function setModo(modo) {
            const mensal = modo === "mensal";
            modoMensalBtn.setAttribute("aria-pressed", String(mensal));
            modoMensalBtn.setAttribute("aria-selected", String(mensal));
            modoAnualBtn.setAttribute("aria-pressed", String(!mensal));
            modoAnualBtn.setAttribute("aria-selected", String(!mensal));
            filtroMensal.hidden = !mensal;
            filtroAnual.hidden = mensal;
        }

        function setErro(msg) {
            feedbackEl.textContent = msg || "";
            feedbackEl.hidden = !msg;
        }

        function renderTotais(entradas, saidas, saldo) {
            entradasEl.textContent = dom.formatarMoeda(entradas);
            saidasEl.textContent = dom.formatarMoeda(saidas);
            saldoEl.textContent = dom.formatarMoeda(saldo);
        }

        async function carregarMensal() {
            setErro("");
            atualizarLinkPdf();
            const ano = Number(anoMensalInput.value) || agora.getFullYear();
            const mes = Number(mesSelect.value) || 1;
            try {
                const rel = await api.requestJson(
                    "/relatorios/mensal?ano=" + encodeURIComponent(ano) + "&mes=" + encodeURIComponent(mes)
                );
                renderTotais(rel.totalEntradas, rel.totalSaidas, rel.saldo);
                const nomeMes = NOMES_MESES[Math.max(0, Math.min(11, (Number(rel.mes) || mes) - 1))];
                tituloEl.textContent = "Movimentações — " + nomeMes + "/" + (rel.ano || ano);

                const movs = Array.isArray(rel.movimentacoes) ? rel.movimentacoes : [];
                previewEl.replaceChildren();
                if (movs.length === 0) {
                    previewEl.appendChild(dom.el(doc, "p", { className: "empty-state", text: "Nenhuma movimentação encontrada para este período." }));
                    return;
                }

                const tbody = dom.el(doc, "tbody");
                movs.forEach(function (m) {
                    tbody.appendChild(dom.el(doc, "tr", {}, [
                        dom.el(doc, "td", { text: dom.formatarData(m.dataOcorrencia) }),
                        dom.el(doc, "td", {}, [
                            dom.el(doc, "span", {
                                className: "badge " + (m.tipo === "ENTRADA" ? "badge-success" : "badge-danger"),
                                text: m.tipo || "-"
                            })
                        ]),
                        dom.el(doc, "td", { text: m.descricao || "-" }),
                        dom.el(doc, "td", { text: dom.formatarMoeda(m.valor) })
                    ]));
                });

                const table = dom.el(doc, "div", { className: "table-wrap" }, [
                    dom.el(doc, "table", { className: "data-table" }, [
                        dom.el(doc, "thead", {}, [
                            dom.el(doc, "tr", {}, [
                                dom.el(doc, "th", { scope: "col", text: "Data" }),
                                dom.el(doc, "th", { scope: "col", text: "Tipo" }),
                                dom.el(doc, "th", { scope: "col", text: "Descrição" }),
                                dom.el(doc, "th", { scope: "col", text: "Valor" })
                            ])
                        ]),
                        tbody
                    ])
                ]);
                previewEl.appendChild(table);
            } catch (err) {
                setErro(err.message || "Não foi possível gerar o relatório mensal.");
            }
        }

        async function carregarAnual() {
            setErro("");
            const ano = Number(anoAnualInput.value) || agora.getFullYear();
            try {
                const rel = await api.requestJson("/relatorios/anual?ano=" + encodeURIComponent(ano));
                renderTotais(rel.totalEntradas, rel.totalSaidas, rel.saldo);
                tituloEl.textContent = "Resumo por mês — " + (rel.ano || ano);

                const meses = Array.isArray(rel.resumoMensal) ? rel.resumoMensal : [];
                previewEl.replaceChildren();
                const tbody = dom.el(doc, "tbody");
                meses.forEach(function (item) {
                    const nome = NOMES_MESES[Math.max(0, Math.min(11, (Number(item.mes) || 1) - 1))];
                    tbody.appendChild(dom.el(doc, "tr", {}, [
                        dom.el(doc, "td", { text: nome }),
                        dom.el(doc, "td", { text: dom.formatarMoeda(item.totalEntradas) }),
                        dom.el(doc, "td", { text: dom.formatarMoeda(item.totalSaidas) }),
                        dom.el(doc, "td", { text: dom.formatarMoeda(item.saldo) }),
                        dom.el(doc, "td", { text: String(item.quantidadeMovimentacoes || 0) })
                    ]));
                });

                const table = dom.el(doc, "div", { className: "table-wrap" }, [
                    dom.el(doc, "table", { className: "data-table" }, [
                        dom.el(doc, "thead", {}, [
                            dom.el(doc, "tr", {}, [
                                dom.el(doc, "th", { scope: "col", text: "Mês" }),
                                dom.el(doc, "th", { scope: "col", text: "Entradas" }),
                                dom.el(doc, "th", { scope: "col", text: "Saídas" }),
                                dom.el(doc, "th", { scope: "col", text: "Saldo" }),
                                dom.el(doc, "th", { scope: "col", text: "Movimentações" })
                            ])
                        ]),
                        tbody
                    ])
                ]);
                previewEl.appendChild(table);
            } catch (err) {
                setErro(err.message || "Não foi possível gerar o relatório anual.");
            }
        }

        modoMensalBtn.addEventListener("click", function () { setModo("mensal"); carregarMensal(); });
        modoAnualBtn.addEventListener("click", function () { setModo("anual"); carregarAnual(); });
        mesSelect.addEventListener("change", atualizarLinkPdf);
        anoMensalInput.addEventListener("input", atualizarLinkPdf);
        filtroMensal.addEventListener("submit", function (e) { e.preventDefault(); carregarMensal(); });
        filtroAnual.addEventListener("submit", function (e) { e.preventDefault(); carregarAnual(); });

        carregarMensal();
    });
}(window));
