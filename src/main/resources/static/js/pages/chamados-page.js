(function (root) {
    "use strict";

    const ITENS_POR_PAGINA = 6;

    root.addEventListener("DOMContentLoaded", function () {
        const doc = root.document;
        const api = root.gestaoApi;
        const dom = root.GestaoDom;
        const dialog = root.GestaoDialog;
        const paginacao = root.GestaoPaginacao;

        const form = doc.getElementById("chamado-form");
        const clienteSelect = doc.getElementById("chamado-cliente");
        const descInput = doc.getElementById("chamado-descricao");
        const salvarBtn = doc.getElementById("chamado-salvar");
        const lista = doc.getElementById("chamados-lista");
        const paginacaoNav = doc.getElementById("chamados-paginacao");
        const feedback = doc.getElementById("chamado-feedback");
        const filtroBtns = Array.from(doc.querySelectorAll("[data-chamado-status]"));

        const editDialog = doc.getElementById("chamado-editar-dialog");
        const editForm = doc.getElementById("chamado-editar-form");
        const editTextarea = doc.getElementById("chamado-editar-texto");
        const editCancelar = doc.getElementById("chamado-editar-cancelar");

        if (!form || !lista || !api || !dom) {
            return;
        }

        let clientesPorId = new Map();
        let chamados = [];
        let filtroStatus = "ABERTO";
        let paginaAtual = 1;
        let chamadoEmEdicaoId = null;

        function mostrarFeedback(msg, tipo) {
            feedback.textContent = msg || "";
            feedback.className = "alert-banner " + (tipo || "alert-info");
            feedback.hidden = !msg;
        }

        async function atualizarContadorGlobal() {
            try {
                const res = await api.requestJson("/chamados/abertos/count");
                if (res && typeof res.abertos === "number") {
                    root.dispatchEvent(new CustomEvent("gestao:chamados-atualizados", {
                        detail: { abertos: res.abertos }
                    }));
                }
            } catch (_ignored) {}
        }

        async function carregarClientes() {
            const data = await api.requestJson("/clientes/dashboard");
            clientesPorId = new Map();
            clienteSelect.replaceChildren();
            clienteSelect.appendChild(dom.el(doc, "option", { value: "", text: "Selecione um cliente" }));
            (Array.isArray(data) ? data : []).forEach(function (c) {
                clientesPorId.set(String(c.id), c.nome || "Cliente");
                clienteSelect.appendChild(dom.el(doc, "option", { value: c.id, text: c.nome || "Cliente" }));
            });
        }

        function renderLista() {
            lista.replaceChildren();
            if (chamados.length === 0) {
                lista.appendChild(dom.el(doc, "li", {
                    className: "empty-state",
                    text: filtroStatus === "ABERTO"
                        ? "Nenhum chamado aberto no momento."
                        : "Nenhum chamado encontrado neste filtro."
                }));
                if (paginacao && paginacaoNav) {
                    paginacao.renderizarControles(paginacaoNav, { totalItens: 0, paginaAtual: 1, itensPorPagina: ITENS_POR_PAGINA });
                }
                return;
            }

            const totalPaginas = paginacao ? paginacao.calcularTotalPaginas(chamados.length, ITENS_POR_PAGINA) : 1;
            paginaAtual = paginacao ? paginacao.ajustarPagina(paginaAtual, totalPaginas) : 1;
            const itens = paginacao ? paginacao.obterItensPagina(chamados, paginaAtual, ITENS_POR_PAGINA) : chamados;

            itens.forEach(function (ch) {
                const resolvido = ch.status === "RESOLVIDO";
                const nomeCliente = clientesPorId.get(String(ch.clienteId)) || "Cliente";
                const badge = dom.el(doc, "span", {
                    className: "badge " + (resolvido ? "badge-success" : "badge-warning"),
                    text: resolvido ? "Resolvido" : "Aberto"
                });

                const metaTexto = "Aberto em: " + dom.formatarDataHora(ch.createdAt)
                    + (resolvido && ch.resolvedAt ? " • Resolvido em: " + dom.formatarDataHora(ch.resolvedAt) : "");

                const card = dom.el(doc, "li", { className: "entity-card" }, [
                    dom.el(doc, "div", { className: "row-between" }, [
                        dom.el(doc, "strong", { text: nomeCliente }),
                        badge
                    ]),
                    dom.el(doc, "p", { className: "pre-wrap", text: ch.descricaoProblema || "" }),
                    dom.el(doc, "p", { className: "muted", text: metaTexto }),
                    dom.el(doc, "div", { className: "row" }, [
                        dom.el(doc, "button", {
                            type: "button",
                            className: "btn btn-secondary btn-sm",
                            text: "Editar texto",
                            on: { click: function () { abrirEdicao(ch); } }
                        }),
                        dom.el(doc, "button", {
                            type: "button",
                            className: resolvido ? "btn btn-ghost btn-sm" : "btn btn-primary btn-sm",
                            text: resolvido ? "Reabrir" : "Marcar como resolvido",
                            on: { click: function () { alterarStatus(ch, resolvido ? "ABERTO" : "RESOLVIDO"); } }
                        }),
                        dom.el(doc, "button", {
                            type: "button",
                            className: "btn btn-danger-outline btn-sm",
                            text: "Excluir",
                            on: { click: function () { excluirChamado(ch); } }
                        })
                    ])
                ]);
                lista.appendChild(card);
            });

            if (paginacao && paginacaoNav) {
                paginacao.renderizarControles(paginacaoNav, {
                    totalItens: chamados.length,
                    paginaAtual: paginaAtual,
                    itensPorPagina: ITENS_POR_PAGINA,
                    onMudarPagina: function (nova) {
                        paginaAtual = nova;
                        renderLista();
                    }
                });
            }
        }

        async function carregarChamados() {
            const query = filtroStatus ? ("?status=" + encodeURIComponent(filtroStatus)) : "";
            try {
                const data = await api.requestJson("/chamados" + query);
                chamados = Array.isArray(data) ? data : [];
                renderLista();
            } catch (err) {
                mostrarFeedback(err.message || "Falha ao carregar chamados.", "alert-danger");
            }
        }

        function abrirEdicao(ch) {
            chamadoEmEdicaoId = ch.id;
            editTextarea.value = ch.descricaoProblema || "";
            if (typeof editDialog.showModal === "function") {
                editDialog.showModal();
            }
        }

        async function alterarStatus(ch, novoStatus) {
            try {
                await api.requestJson(
                    "/chamados/" + encodeURIComponent(ch.id) + "/status?status=" + encodeURIComponent(novoStatus),
                    { method: "PUT" }
                );
                mostrarFeedback(novoStatus === "RESOLVIDO" ? "Chamado resolvido e mantido no histórico." : "Chamado reaberto.", "alert-success");
                await Promise.all([carregarChamados(), atualizarContadorGlobal()]);
            } catch (err) {
                mostrarFeedback(err.message || "Não foi possível atualizar status.", "alert-danger");
            }
        }

        async function excluirChamado(ch) {
            const ok = await dialog.confirmar(doc, {
                titulo: "Excluir chamado",
                mensagem: "Deseja remover permanentemente este chamado do histórico?",
                confirmLabel: "Excluir"
            });
            if (!ok) return;

            try {
                await api.requestJson("/chamados/" + encodeURIComponent(ch.id), { method: "DELETE" });
                mostrarFeedback("Chamado excluído.", "alert-success");
                await Promise.all([carregarChamados(), atualizarContadorGlobal()]);
            } catch (err) {
                mostrarFeedback(err.message || "Não foi possível excluir o chamado.", "alert-danger");
            }
        }

        form.addEventListener("submit", async function (e) {
            e.preventDefault();
            if (!form.reportValidity()) return;

            salvarBtn.disabled = true;
            try {
                await api.requestJson("/chamados", {
                    method: "POST",
                    body: {
                        clienteId: clienteSelect.value,
                        descricaoProblema: descInput.value.trim(),
                        status: "ABERTO"
                    }
                });
                form.reset();
                mostrarFeedback("Chamado aberto com sucesso.", "alert-success");
                await Promise.all([carregarChamados(), atualizarContadorGlobal()]);
            } catch (err) {
                mostrarFeedback(err.message || "Não foi possível abrir o chamado.", "alert-danger");
            } finally {
                salvarBtn.disabled = false;
            }
        });

        editForm.addEventListener("submit", async function (e) {
            e.preventDefault();
            if (!chamadoEmEdicaoId) return;
            const novoTexto = editTextarea.value.trim();
            if (!novoTexto) return;

            try {
                await api.requestJson("/chamados/" + encodeURIComponent(chamadoEmEdicaoId) + "/descricao", {
                    method: "PUT",
                    body: { descricaoProblema: novoTexto }
                });
                editDialog.close();
                chamadoEmEdicaoId = null;
                mostrarFeedback("Descrição atualizada.", "alert-success");
                await carregarChamados();
            } catch (err) {
                mostrarFeedback(err.message || "Erro ao salvar descrição.", "alert-danger");
            }
        });

        editCancelar.addEventListener("click", function () {
            editDialog.close();
            chamadoEmEdicaoId = null;
        });

        filtroBtns.forEach(function (btn) {
            btn.addEventListener("click", function () {
                filtroStatus = btn.dataset.chamadoStatus || "";
                filtroBtns.forEach(function (b) { b.setAttribute("aria-pressed", String(b === btn)); });
                paginaAtual = 1;
                carregarChamados();
            });
        });

        carregarClientes().then(carregarChamados).catch(function (err) {
            mostrarFeedback(err.message || "Falha ao inicializar chamados.", "alert-danger");
        });
    });
}(window));
