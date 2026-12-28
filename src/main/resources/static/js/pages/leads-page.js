(function (root) {
    "use strict";

    const ITENS_POR_PAGINA = 6;
    const NIVEIS = {
        MUITO_DISTANTE: { label: "Muito distante", dot: "dot-muito-distante" },
        POUCO_PROVAVEL: { label: "Pouco provável", dot: "dot-pouco-provavel" },
        EM_NEGOCIACAO: { label: "Em negociação", dot: "dot-em-negociacao" },
        MUITO_PROVAVEL: { label: "Muito provável", dot: "dot-muito-provavel" },
        CERTEZA_100: { label: "100% de certeza", dot: "dot-certeza-100" }
    };

    root.addEventListener("DOMContentLoaded", function () {
        const doc = root.document;
        const api = root.gestaoApi;
        const dom = root.GestaoDom;
        const dialog = root.GestaoDialog;
        const paginacao = root.GestaoPaginacao;

        const form = doc.getElementById("lead-form");
        const lista = doc.getElementById("leads-lista");
        const totalEl = doc.getElementById("lead-total-manutencao");
        const feedback = doc.getElementById("lead-feedback");
        const buscaInput = doc.getElementById("lead-busca");
        const paginacaoNav = doc.getElementById("leads-paginacao");
        const nivelBtns = Array.from(doc.querySelectorAll("[data-lead-nivel]"));

        const tituloForm = doc.getElementById("lead-form-titulo");
        const modoEl = doc.getElementById("lead-modo");
        const nomeInput = doc.getElementById("lead-nome");
        const telInput = doc.getElementById("lead-telefone");
        const devInput = doc.getElementById("lead-orcamento-dev");
        const manInput = doc.getElementById("lead-orcamento-manutencao");
        const nivelSelect = doc.getElementById("lead-nivel");
        const obsInput = doc.getElementById("lead-observacoes");
        const salvarBtn = doc.getElementById("lead-salvar");
        const cancelarBtn = doc.getElementById("lead-cancelar");

        if (!form || !lista || !api || !dom) {
            return;
        }

        let leads = [];
        let filtroNivel = "";
        let termoBusca = "";
        let paginaAtual = 1;
        let emEdicaoId = null;

        function mostrarFeedback(msg, tipo) {
            feedback.textContent = msg || "";
            feedback.className = "alert-banner " + (tipo || "alert-info");
            feedback.hidden = !msg;
        }

        function resetarForm() {
            form.reset();
            emEdicaoId = null;
            tituloForm.textContent = "Novo lead";
            modoEl.textContent = "Cadastre novas oportunidades de pré-venda.";
            salvarBtn.textContent = "Salvar lead";
            cancelarBtn.hidden = true;
        }

        function iniciarEdicao(lead) {
            emEdicaoId = lead.id;
            nomeInput.value = lead.nome || "";
            telInput.value = lead.telefone || "";
            devInput.value = Number(lead.orcamentoDesenvolvimento || 0).toFixed(2);
            manInput.value = Number(lead.orcamentoManutencaoHospedagem || 0).toFixed(2);
            nivelSelect.value = lead.nivelFechamento || "";
            obsInput.value = lead.observacoes || "";
            tituloForm.textContent = "Editar lead";
            modoEl.textContent = "Editando: " + (lead.nome || "");
            salvarBtn.textContent = "Atualizar lead";
            cancelarBtn.hidden = false;
            nomeInput.focus();
        }

        function atualizarTotal() {
            const total = leads.reduce(function (acc, l) {
                return acc + (Number(l.orcamentoManutencaoHospedagem) || 0);
            }, 0);
            totalEl.textContent = dom.formatarMoeda(total);
        }

        function obterFiltrados() {
            const termo = dom.normalizarTextoBusca(termoBusca);
            return leads.filter(function (l) {
                if (filtroNivel && l.nivelFechamento !== filtroNivel) {
                    return false;
                }
                if (!termo) {
                    return true;
                }
                const txt = dom.normalizarTextoBusca([l.nome, l.telefone, l.observacoes].join(" "));
                return txt.indexOf(termo) >= 0;
            });
        }

        function renderLista() {
            atualizarTotal();
            const filtrados = obterFiltrados();
            lista.replaceChildren();

            if (filtrados.length === 0) {
                const msg = leads.length === 0 ? "Nenhum lead cadastrado ainda." : "Nenhum lead encontrado para o filtro.";
                lista.appendChild(dom.el(doc, "li", { className: "empty-state", text: msg }));
                if (paginacao && paginacaoNav) {
                    paginacao.renderizarControles(paginacaoNav, { totalItens: 0, paginaAtual: 1, itensPorPagina: ITENS_POR_PAGINA });
                }
                return;
            }

            const totalPaginas = paginacao ? paginacao.calcularTotalPaginas(filtrados.length, ITENS_POR_PAGINA) : 1;
            paginaAtual = paginacao ? paginacao.ajustarPagina(paginaAtual, totalPaginas) : 1;
            const itens = paginacao ? paginacao.obterItensPagina(filtrados, paginaAtual, ITENS_POR_PAGINA) : filtrados;

            itens.forEach(function (lead) {
                const cfg = NIVEIS[lead.nivelFechamento];
                const badgeNivel = cfg
                    ? dom.el(doc, "span", { className: "badge" }, [
                        dom.el(doc, "span", { className: "dot " + cfg.dot, "aria-hidden": "true" }),
                        cfg.label
                    ])
                    : dom.el(doc, "span", { className: "badge", text: "Não definido" });

                const card = dom.el(doc, "li", { className: "entity-card" }, [
                    dom.el(doc, "div", { className: "row-between" }, [
                        dom.el(doc, "strong", { text: lead.nome || "Lead" }),
                        badgeNivel
                    ]),
                    dom.el(doc, "p", { className: "muted", text: "Telefone: " + (lead.telefone || "-") }),
                    dom.el(doc, "p", {
                        className: "muted",
                        text: "Desenvolvimento: " + dom.formatarMoeda(lead.orcamentoDesenvolvimento)
                            + " • Manutenção/Hospedagem: " + dom.formatarMoeda(lead.orcamentoManutencaoHospedagem)
                    }),
                    lead.observacoes
                        ? dom.el(doc, "p", { className: "pre-wrap", text: lead.observacoes })
                        : null,
                    dom.el(doc, "div", { className: "row" }, [
                        dom.el(doc, "button", {
                            type: "button",
                            className: "btn btn-secondary btn-sm",
                            text: "Editar",
                            on: { click: function () { iniciarEdicao(lead); } }
                        }),
                        dom.el(doc, "button", {
                            type: "button",
                            className: "btn btn-danger-outline btn-sm",
                            text: "Excluir",
                            on: { click: function () { excluirLead(lead); } }
                        })
                    ])
                ]);
                lista.appendChild(card);
            });

            if (paginacao && paginacaoNav) {
                paginacao.renderizarControles(paginacaoNav, {
                    totalItens: filtrados.length,
                    paginaAtual: paginaAtual,
                    itensPorPagina: ITENS_POR_PAGINA,
                    onMudarPagina: function (nova) {
                        paginaAtual = nova;
                        renderLista();
                    }
                });
            }
        }

        async function carregar() {
            try {
                const data = await api.requestJson("/leads");
                leads = Array.isArray(data) ? data : [];
                renderLista();
            } catch (err) {
                mostrarFeedback(err.message || "Não foi possível carregar os leads.", "alert-danger");
            }
        }

        async function excluirLead(lead) {
            const ok = await dialog.confirmar(doc, {
                titulo: "Excluir lead",
                mensagem: 'Deseja excluir o lead "' + lead.nome + '"?',
                confirmLabel: "Excluir"
            });
            if (!ok) return;

            try {
                await api.requestJson("/leads/" + encodeURIComponent(lead.id), { method: "DELETE" });
                if (emEdicaoId === lead.id) resetarForm();
                mostrarFeedback("Lead excluído com sucesso.", "alert-success");
                await carregar();
            } catch (err) {
                mostrarFeedback(err.message || "Falha ao excluir lead.", "alert-danger");
            }
        }

        form.addEventListener("submit", async function (e) {
            e.preventDefault();
            if (!form.reportValidity()) return;

            const payload = {
                nome: nomeInput.value.trim(),
                telefone: telInput.value.trim(),
                orcamentoDesenvolvimento: Number(devInput.value || 0),
                orcamentoManutencaoHospedagem: Number(manInput.value || 0),
                nivelFechamento: nivelSelect.value || "",
                observacoes: obsInput.value.trim()
            };

            salvarBtn.disabled = true;
            try {
                const url = emEdicaoId ? ("/leads/" + encodeURIComponent(emEdicaoId)) : "/leads";
                await api.requestJson(url, { method: emEdicaoId ? "PUT" : "POST", body: payload });
                mostrarFeedback(emEdicaoId ? "Lead atualizado." : "Lead cadastrado.", "alert-success");
                resetarForm();
                await carregar();
            } catch (err) {
                mostrarFeedback(err.message || "Não foi possível salvar o lead.", "alert-danger");
            } finally {
                salvarBtn.disabled = false;
            }
        });

        nivelBtns.forEach(function (btn) {
            btn.addEventListener("click", function () {
                filtroNivel = btn.dataset.leadNivel || "";
                nivelBtns.forEach(function (b) { b.setAttribute("aria-pressed", String(b === btn)); });
                paginaAtual = 1;
                renderLista();
            });
        });

        if (buscaInput) {
            buscaInput.addEventListener("input", function () {
                termoBusca = buscaInput.value;
                paginaAtual = 1;
                renderLista();
            });
        }

        cancelarBtn.addEventListener("click", resetarForm);
        carregar();
    });
}(window));
