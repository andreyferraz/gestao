(function (root) {
    "use strict";

    root.addEventListener("DOMContentLoaded", function () {
        const doc = root.document;
        const api = root.gestaoApi;
        const dom = root.GestaoDom;
        const dialog = root.GestaoDialog;

        const form = doc.getElementById("vendedor-form");
        const lista = doc.getElementById("vendedores-lista");
        const feedback = doc.getElementById("vendedor-feedback");
        const tituloForm = doc.getElementById("vendedor-form-titulo");
        const modoEl = doc.getElementById("vendedor-modo");
        const nomeInput = doc.getElementById("vendedor-nome");
        const telInput = doc.getElementById("vendedor-telefone");
        const emailInput = doc.getElementById("vendedor-email");
        const ativoSelect = doc.getElementById("vendedor-ativo");
        const salvarBtn = doc.getElementById("vendedor-salvar");
        const cancelarBtn = doc.getElementById("vendedor-cancelar");

        if (!form || !lista || !api || !dom) {
            return;
        }

        let vendedores = [];
        let emEdicaoId = null;

        function mostrarFeedback(msg, tipo) {
            feedback.textContent = msg || "";
            feedback.className = "alert-banner " + (tipo || "alert-info");
            feedback.hidden = !msg;
        }

        function resetarFormulario() {
            form.reset();
            ativoSelect.value = "1";
            emEdicaoId = null;
            tituloForm.textContent = "Novo vendedor";
            modoEl.textContent = "Cadastre vendedores para vinculá-los aos clientes.";
            salvarBtn.textContent = "Salvar vendedor";
            cancelarBtn.hidden = true;
        }

        function iniciarEdicao(v) {
            emEdicaoId = v.id;
            nomeInput.value = v.nome || "";
            telInput.value = v.telefone || "";
            emailInput.value = v.email || "";
            ativoSelect.value = v.ativo ? "1" : "0";
            tituloForm.textContent = "Editar vendedor";
            modoEl.textContent = "Editando: " + (v.nome || "");
            salvarBtn.textContent = "Atualizar vendedor";
            cancelarBtn.hidden = false;
            nomeInput.focus();
        }

        function renderLista() {
            lista.replaceChildren();
            if (vendedores.length === 0) {
                lista.appendChild(dom.el(doc, "li", { className: "empty-state", text: "Nenhum vendedor cadastrado ainda." }));
                return;
            }

            vendedores.forEach(function (v) {
                const badgeComissao = v.aptoComissao
                    ? dom.el(doc, "span", { className: "badge badge-success", text: "Comissão liberada (20%)" })
                    : dom.el(doc, "span", { className: "badge", text: "Aguardando 5 clientes ativos" });

                const card = dom.el(doc, "li", { className: "entity-card" }, [
                    dom.el(doc, "div", { className: "row-between" }, [
                        dom.el(doc, "strong", { text: v.nome || "Sem nome" }),
                        badgeComissao
                    ]),
                    dom.el(doc, "p", { className: "muted", text: "Telefone: " + (v.telefone || "-") + (v.email ? " • " + v.email : "") }),
                    dom.el(doc, "p", {
                        className: "muted",
                        text: "Clientes associados: " + (v.clientesAssociados || 0)
                            + " • Ativos: " + (v.clientesAtivos || 0)
                            + " • Comissão: " + (v.aptoComissao ? dom.formatarMoeda(v.comissaoTotal) : "R$ 0,00")
                    }),
                    dom.el(doc, "div", { className: "row" }, [
                        dom.el(doc, "button", {
                            type: "button",
                            className: "btn btn-secondary btn-sm",
                            text: "Editar",
                            on: { click: function () { iniciarEdicao(v); } }
                        }),
                        dom.el(doc, "button", {
                            type: "button",
                            className: "btn btn-danger-outline btn-sm",
                            text: "Excluir",
                            on: { click: function () { excluirVendedor(v); } }
                        })
                    ])
                ]);
                lista.appendChild(card);
            });
        }

        async function carregar() {
            try {
                const data = await api.requestJson("/vendedores/dashboard");
                vendedores = Array.isArray(data) ? data : [];
                renderLista();
            } catch (err) {
                mostrarFeedback(err.message || "Falha ao carregar vendedores.", "alert-danger");
            }
        }

        async function excluirVendedor(v) {
            const ok = await dialog.confirmar(doc, {
                titulo: "Excluir vendedor",
                mensagem: 'Excluir "' + v.nome + '"? Clientes vinculados ficarão sem vendedor.',
                confirmLabel: "Excluir"
            });
            if (!ok) return;

            try {
                await api.requestJson("/vendedores/" + encodeURIComponent(v.id), { method: "DELETE" });
                if (emEdicaoId === v.id) {
                    resetarFormulario();
                }
                mostrarFeedback("Vendedor excluído com sucesso.", "alert-success");
                await carregar();
            } catch (err) {
                mostrarFeedback(err.message || "Não foi possível excluir o vendedor.", "alert-danger");
            }
        }

        form.addEventListener("submit", async function (e) {
            e.preventDefault();
            if (!form.reportValidity()) {
                return;
            }
            const payload = {
                nome: nomeInput.value.trim(),
                telefone: telInput.value.trim(),
                email: emailInput.value.trim() || null,
                ativo: Number(ativoSelect.value) === 1 ? 1 : 0
            };
            salvarBtn.disabled = true;
            try {
                const url = emEdicaoId ? ("/vendedores/" + encodeURIComponent(emEdicaoId)) : "/vendedores";
                await api.requestJson(url, { method: emEdicaoId ? "PUT" : "POST", body: payload });
                mostrarFeedback(emEdicaoId ? "Vendedor atualizado." : "Vendedor cadastrado.", "alert-success");
                resetarFormulario();
                await carregar();
            } catch (err) {
                mostrarFeedback(err.message || "Erro ao salvar vendedor.", "alert-danger");
            } finally {
                salvarBtn.disabled = false;
            }
        });

        cancelarBtn.addEventListener("click", resetarFormulario);
        carregar();
    });
}(window));
