(function (root) {
    "use strict";

    root.addEventListener("DOMContentLoaded", function () {
        const doc = root.document;
        const api = root.gestaoApi;
        const dom = root.GestaoDom;

        const rootEl = doc.getElementById("cliente-form-root");
        const form = doc.getElementById("cliente-form");
        if (!rootEl || !form || !api || !dom) {
            return;
        }

        const modoEdicao = rootEl.dataset.modoEdicao === "true";
        const clienteId = rootEl.dataset.clienteId || "";

        const feedbackEl = doc.getElementById("cadastro-feedback");
        const nomeInput = doc.getElementById("novo-nome");
        const contatoInput = doc.getElementById("novo-contato");
        const cidadeInput = doc.getElementById("novo-cidade");
        const dominioInput = doc.getElementById("novo-dominio");
        const vencimentoInput = doc.getElementById("novo-vencimento");
        const valorInput = doc.getElementById("novo-valor");
        const vendedorSelect = doc.getElementById("novo-vendedor");
        const ativoSelect = doc.getElementById("novo-ativo");
        const segredoInput = doc.getElementById("novo-informacoes-uteis");
        const carregarSegredoBtn = doc.getElementById("carregar-segredo-edicao-btn");
        const salvarBtn = doc.getElementById("salvar-cliente-btn");
        const leadSelect = doc.getElementById("importar-lead-select");
        const importarLeadBtn = doc.getElementById("importar-lead-btn");

        let leads = [];
        let leadImportadoId = null;
        let segredoDesbloqueadoParaEdicao = !modoEdicao;

        function mostrarFeedback(msg, tipo) {
            feedbackEl.textContent = msg || "";
            feedbackEl.className = "alert-banner " + (tipo || "alert-info");
            feedbackEl.hidden = !msg;
        }

        async function carregarVendedores() {
            const data = await api.requestJson("/vendedores");
            vendedorSelect.replaceChildren();
            vendedorSelect.appendChild(dom.el(doc, "option", { value: "", text: "Sem vendedor" }));
            (Array.isArray(data) ? data : []).forEach(function (v) {
                vendedorSelect.appendChild(dom.el(doc, "option", { value: v.id, text: v.nome || "Vendedor" }));
            });
        }

        async function carregarLeadsParaImportacao() {
            if (modoEdicao || !leadSelect) {
                return;
            }
            const data = await api.requestJson("/leads");
            leads = Array.isArray(data) ? data : [];
            leadSelect.replaceChildren();
            leadSelect.appendChild(dom.el(doc, "option", { value: "", text: "Selecione um lead" }));
            leads.forEach(function (l) {
                leadSelect.appendChild(dom.el(doc, "option", {
                    value: l.id,
                    text: (l.nome || "Lead") + " — " + (l.telefone || "")
                }));
            });
        }

        async function carregarClienteEdicao() {
            if (!modoEdicao || !clienteId) {
                return;
            }
            const c = await api.requestJson("/clientes/" + encodeURIComponent(clienteId));
            nomeInput.value = c.nome || "";
            contatoInput.value = c.contato || "";
            cidadeInput.value = c.cidade || "";
            dominioInput.value = c.dominioAplicacao || "";
            vencimentoInput.value = c.dataVencimentoDominio || "";
            valorInput.value = c.valorMensal != null ? Number(c.valorMensal).toFixed(2) : "0.00";
            vendedorSelect.value = c.vendedorId || "";
            ativoSelect.value = (c.ativo === 1 || c.ativo === true) ? "1" : "0";
        }

        if (importarLeadBtn && leadSelect) {
            importarLeadBtn.addEventListener("click", function () {
                const selectedId = leadSelect.value;
                const lead = leads.find(function (l) { return String(l.id) === selectedId; });
                if (!lead) {
                    return;
                }
                leadImportadoId = lead.id;
                nomeInput.value = lead.nome || "";
                contatoInput.value = lead.telefone || "";
                valorInput.value = Number(lead.orcamentoManutencaoHospedagem || 0).toFixed(2);
                if (lead.observacoes && !segredoInput.value.trim()) {
                    segredoInput.value = lead.observacoes;
                }
                mostrarFeedback('Dados do lead "' + lead.nome + '" importados. Complete os campos restantes e salve.', "alert-info");
            });
        }

        if (carregarSegredoBtn) {
            carregarSegredoBtn.addEventListener("click", async function () {
                carregarSegredoBtn.disabled = true;
                try {
                    const res = await api.requestJson("/clientes/" + encodeURIComponent(clienteId) + "/informacoes-uteis");
                    segredoInput.disabled = false;
                    segredoInput.value = res && res.informacoesUteis ? res.informacoesUteis : "";
                    segredoDesbloqueadoParaEdicao = true;
                    carregarSegredoBtn.hidden = true;
                    mostrarFeedback("Campo de informações úteis carregado para edição (acesso registrado na auditoria).", "alert-warning");
                } catch (err) {
                    carregarSegredoBtn.disabled = false;
                    mostrarFeedback(err.message || "Falha ao carregar informações úteis.", "alert-danger");
                }
            });
        }

        form.addEventListener("submit", async function (e) {
            e.preventDefault();
            if (!form.reportValidity()) {
                return;
            }

            const payload = {
                nome: nomeInput.value.trim(),
                contato: contatoInput.value.trim(),
                cidade: cidadeInput.value.trim(),
                dominioAplicacao: dominioInput.value.trim(),
                dataVencimentoDominio: vencimentoInput.value || null,
                valorMensal: Number(valorInput.value || 0),
                vendedorId: vendedorSelect.value || null,
                ativo: Number(ativoSelect.value) === 1 ? 1 : 0,
                atualizarInformacoesUteis: segredoDesbloqueadoParaEdicao,
                informacoesUteis: segredoDesbloqueadoParaEdicao ? segredoInput.value : null
            };

            salvarBtn.disabled = true;
            try {
                const url = modoEdicao ? ("/clientes/" + encodeURIComponent(clienteId)) : "/clientes";
                const method = modoEdicao ? "PUT" : "POST";
                const salvo = await api.requestJson(url, { method: method, body: payload });

                if (!modoEdicao && leadImportadoId) {
                    try {
                        await api.requestJson("/leads/" + encodeURIComponent(leadImportadoId), { method: "DELETE" });
                    } catch (_ignored) {}
                }

                root.location.assign(api.montarUrl("/painel/clientes/" + encodeURIComponent(salvo.id)));
            } catch (err) {
                salvarBtn.disabled = false;
                mostrarFeedback(err.message || "Não foi possível salvar o cliente.", "alert-danger");
            }
        });

        Promise.all([carregarVendedores(), carregarLeadsParaImportacao()])
            .then(carregarClienteEdicao)
            .catch(function (err) {
                mostrarFeedback(err.message || "Falha ao inicializar formulário.", "alert-danger");
            });
    });
}(window));
