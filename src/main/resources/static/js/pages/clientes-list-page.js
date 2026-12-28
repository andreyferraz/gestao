(function (root) {
    "use strict";

    const ITENS_POR_PAGINA = 10;
    const DIAS_ALERTA_DOMINIO = 7;

    root.addEventListener("DOMContentLoaded", function () {
        const doc = root.document;
        const api = root.gestaoApi;
        const dom = root.GestaoDom;
        const paginacao = root.GestaoPaginacao;

        const tbody = doc.getElementById("clientes-tbody");
        const alertaBox = doc.getElementById("dominios-alerta");
        const buscaInput = doc.getElementById("cliente-busca");
        const feedbackEl = doc.getElementById("clientes-feedback");
        const paginacaoNav = doc.getElementById("clientes-paginacao");
        const statusBtns = Array.from(doc.querySelectorAll("[data-status-filter]"));

        if (!tbody || !api || !dom) {
            return;
        }

        let clientes = [];
        let termoBusca = "";
        let filtroStatus = "TODOS";
        let paginaAtual = 1;

        function ordenarClientes(lista) {
            return lista.slice().sort(function (a, b) {
                if (Boolean(a.ativo) !== Boolean(b.ativo)) {
                    return a.ativo ? -1 : 1;
                }
                return String(a.nome || "").localeCompare(String(b.nome || ""), "pt-BR");
            });
        }

        function renderAlertasDominio() {
            const proximos = clientes
                .filter(function (c) { return Boolean(c.ativo); })
                .map(function (c) {
                    return { cliente: c, dias: dom.diasParaVencerDominio(c.dataVencimentoDominio) };
                })
                .filter(function (item) {
                    return item.dias !== null && item.dias >= 0 && item.dias <= DIAS_ALERTA_DOMINIO;
                })
                .sort(function (a, b) { return a.dias - b.dias; });

            alertaBox.replaceChildren();
            if (proximos.length === 0) {
                alertaBox.hidden = true;
                return;
            }

            alertaBox.hidden = false;
            alertaBox.appendChild(dom.el(doc, "strong", { text: "Domínios próximos do vencimento (até 7 dias):" }));
            const ul = dom.el(doc, "ul");
            proximos.forEach(function (entry) {
                const sufixo = entry.dias === 0 ? "vence hoje" : ("vence em " + entry.dias + (entry.dias === 1 ? " dia" : " dias"));
                ul.appendChild(dom.el(doc, "li", {}, [
                    dom.el(doc, "strong", { text: entry.cliente.nome || "Cliente" }),
                    " (" + (entry.cliente.dominioAplicacao || "sem domínio") + ") — " + sufixo + " (" + dom.formatarData(entry.cliente.dataVencimentoDominio) + ")"
                ]));
            });
            alertaBox.appendChild(ul);
        }

        function filtrarClientes() {
            const termo = dom.normalizarTextoBusca(termoBusca);
            return ordenarClientes(clientes).filter(function (c) {
                if (filtroStatus === "ATIVOS" && !c.ativo) {
                    return false;
                }
                if (filtroStatus === "INATIVOS" && c.ativo) {
                    return false;
                }
                if (!termo) {
                    return true;
                }
                const haystack = dom.normalizarTextoBusca([
                    c.nome, c.contato, c.dominioAplicacao, c.cidade, c.vendedorNome
                ].join(" "));
                return haystack.indexOf(termo) >= 0;
            });
        }

        function renderTabela() {
            const filtrados = filtrarClientes();
            tbody.replaceChildren();

            if (filtrados.length === 0) {
                const msg = clientes.length === 0
                    ? "Nenhum cliente cadastrado ainda."
                    : "Nenhum cliente encontrado para os filtros aplicados.";
                const tr = dom.el(doc, "tr", {}, [
                    dom.el(doc, "td", { colspan: "7", className: "muted", text: msg })
                ]);
                tbody.appendChild(tr);
                if (paginacao && paginacaoNav) {
                    paginacao.renderizarControles(paginacaoNav, { totalItens: 0, paginaAtual: 1, itensPorPagina: ITENS_POR_PAGINA });
                }
                return;
            }

            const totalPaginas = paginacao ? paginacao.calcularTotalPaginas(filtrados.length, ITENS_POR_PAGINA) : 1;
            paginaAtual = paginacao ? paginacao.ajustarPagina(paginaAtual, totalPaginas) : 1;
            const itens = paginacao ? paginacao.obterItensPagina(filtrados, paginaAtual, ITENS_POR_PAGINA) : filtrados;

            itens.forEach(function (c) {
                const dias = c.ativo ? dom.diasParaVencerDominio(c.dataVencimentoDominio) : null;
                const alertaDominio = (dias !== null && dias >= 0 && dias <= DIAS_ALERTA_DOMINIO)
                    ? dom.el(doc, "span", {
                        className: "badge badge-warning",
                        text: dias === 0 ? "Vence hoje" : ("Vence em " + dias + "d")
                    })
                    : null;

                const nomeCell = dom.el(doc, "td", {}, [
                    dom.el(doc, "div", { className: "stack-sm" }, [
                        dom.el(doc, "div", { className: "row" }, [
                            dom.el(doc, "a", {
                                href: api.montarUrl("/painel/clientes/" + encodeURIComponent(c.id)),
                                text: c.nome || "Sem nome"
                            }),
                            alertaDominio
                        ]),
                        dom.el(doc, "span", { className: "muted", text: c.contato || "Sem contato" })
                    ])
                ]);

                const statusBadge = dom.el(doc, "span", {
                    className: "badge " + (c.ativo ? "badge-success" : "badge-danger"),
                    text: c.ativo ? "Ativo" : "Inativo"
                });

                const acoesCell = dom.el(doc, "td", {}, [
                    dom.el(doc, "div", { className: "table-actions" }, [
                        dom.el(doc, "a", {
                            href: api.montarUrl("/painel/clientes/" + encodeURIComponent(c.id)),
                            className: "btn btn-secondary btn-sm",
                            text: "Detalhes"
                        }),
                        dom.el(doc, "a", {
                            href: api.montarUrl("/painel/clientes/" + encodeURIComponent(c.id) + "/editar"),
                            className: "btn btn-ghost btn-sm",
                            text: "Editar"
                        })
                    ])
                ]);

                const tr = dom.el(doc, "tr", { className: c.ativo ? "" : "row-inactive" }, [
                    nomeCell,
                    dom.el(doc, "td", { text: c.dominioAplicacao || "-" }),
                    dom.el(doc, "td", { text: c.cidade || "-" }),
                    dom.el(doc, "td", { text: c.vendedorNome || "Sem vendedor" }),
                    dom.el(doc, "td", { text: dom.formatarMoeda(c.valorMensal) }),
                    dom.el(doc, "td", {}, [statusBadge]),
                    acoesCell
                ]);
                tbody.appendChild(tr);
            });

            if (paginacao && paginacaoNav) {
                paginacao.renderizarControles(paginacaoNav, {
                    totalItens: filtrados.length,
                    paginaAtual: paginaAtual,
                    itensPorPagina: ITENS_POR_PAGINA,
                    onMudarPagina: function (nova) {
                        paginaAtual = nova;
                        renderTabela();
                    }
                });
            }
        }

        async function carregar() {
            feedbackEl.textContent = "Carregando clientes...";
            try {
                const data = await api.requestJson("/clientes/dashboard");
                clientes = Array.isArray(data) ? data : [];
                feedbackEl.textContent = clientes.length + (clientes.length === 1 ? " cliente cadastrado." : " clientes cadastrados.");
                renderAlertasDominio();
                renderTabela();
            } catch (err) {
                feedbackEl.textContent = err && err.message ? err.message : "Não foi possível carregar os clientes.";
            }
        }

        if (buscaInput) {
            buscaInput.addEventListener("input", function () {
                termoBusca = buscaInput.value;
                paginaAtual = 1;
                renderTabela();
            });
        }

        statusBtns.forEach(function (btn) {
            btn.addEventListener("click", function () {
                filtroStatus = btn.dataset.statusFilter || "TODOS";
                statusBtns.forEach(function (b) {
                    b.setAttribute("aria-pressed", String(b === btn));
                });
                paginaAtual = 1;
                renderTabela();
            });
        });

        carregar();
    });
}(window));
