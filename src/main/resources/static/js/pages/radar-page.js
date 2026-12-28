(function (root) {
    "use strict";

    root.addEventListener("DOMContentLoaded", function () {
        const doc = root.document;
        const api = root.gestaoApi;
        const dom = root.GestaoDom;
        const dialog = root.GestaoDialog;
        const logic = root.GestaoRadarLogic;

        const buscaForm = doc.getElementById("radar-busca-form");
        const nichoInput = doc.getElementById("radar-nicho");
        const cidadeInput = doc.getElementById("radar-cidade");
        const buscarBtn = doc.getElementById("radar-buscar-btn");
        const buscarBtnLabel = doc.getElementById("radar-buscar-btn-label");
        const carregarMaisBtn = doc.getElementById("radar-carregar-mais");

        const quotaBadge = doc.getElementById("radar-quota-badge");
        const quotaCounter = doc.getElementById("radar-quota-counter");
        const quotaMes = doc.getElementById("radar-quota-mes");
        const quotaProgress = doc.getElementById("radar-quota-progress");
        const quotaPercent = doc.getElementById("radar-quota-percent");
        const descartadosInfo = doc.getElementById("radar-descartados-info");
        const limparDescartadosBtn = doc.getElementById("radar-limpar-descartados");
        const configAlert = doc.getElementById("radar-config-alert");

        const feedbackBox = doc.getElementById("radar-feedback");
        const feedbackText = doc.getElementById("radar-feedback-text");
        const undoDescarteBtn = doc.getElementById("radar-undo-descarte");

        const filtroNota = doc.getElementById("radar-filtro-nota");
        const filtroAvaliacoes = doc.getElementById("radar-filtro-avaliacoes");
        const ordenacaoSelect = doc.getElementById("radar-ordenacao");
        const ocultarTriadosCheck = doc.getElementById("radar-ocultar-triados");

        const resumoEl = doc.getElementById("radar-resumo-pagina");
        const listaEl = doc.getElementById("radar-lista");

        const importDialog = doc.getElementById("radar-import-dialog");
        const importForm = doc.getElementById("radar-import-form");
        const importCloseBtn = doc.getElementById("radar-import-close");
        const importCancelBtn = doc.getElementById("radar-import-cancelar");
        const importSaveBtn = doc.getElementById("radar-import-salvar");
        const importDuplicataBox = doc.getElementById("radar-import-duplicata");
        const importSemTelAviso = doc.getElementById("radar-import-sem-tel-aviso");
        const importErroBox = doc.getElementById("radar-import-erro");
        const importPlaceIdInput = doc.getElementById("radar-import-place-id");
        const importNomeInput = doc.getElementById("radar-import-nome");
        const importTelInput = doc.getElementById("radar-import-telefone");
        const importDevInput = doc.getElementById("radar-import-dev");
        const importManInput = doc.getElementById("radar-import-man");
        const importNivelSelect = doc.getElementById("radar-import-nivel");
        const importObsInput = doc.getElementById("radar-import-obs");

        if (!buscaForm || !listaEl || !api || !dom || !logic) {
            return;
        }

        let statusAtual = null;
        let itensAcumulados = [];
        let consultaAtiva = null;
        let resumoAcumulado = null;
        let nextPageToken = null;
        let carregando = false;
        let ultimoDescartado = null;

        function mostrarFeedback(mensagem, tipo, opcoes) {
            const cfg = opcoes || {};
            feedbackText.textContent = mensagem || "";
            feedbackBox.className = "alert-banner " + (tipo || "alert-info");
            feedbackBox.hidden = !mensagem;
            if (cfg.desfazerPlaceId) {
                ultimoDescartado = { placeId: cfg.desfazerPlaceId, nome: cfg.desfazerNome || "" };
                undoDescarteBtn.hidden = false;
            } else {
                ultimoDescartado = null;
                undoDescarteBtn.hidden = true;
            }
        }

        function atualizarControlesEstado() {
            const apiOk = statusAtual ? statusAtual.apiConfigurada : false;
            const bloqueado = statusAtual ? statusAtual.bloqueado : false;
            const desabilitarBusca = carregando || !apiOk || bloqueado;

            buscarBtn.disabled = desabilitarBusca;
            buscarBtnLabel.textContent = carregando
                ? "Consultando Google Places..."
                : "Buscar leads sem site (1 req)";

            if (consultaAtiva && nextPageToken && resumoAcumulado && resumoAcumulado.paginaAtual < resumoAcumulado.maxPaginas) {
                const proxima = resumoAcumulado.paginaAtual + 1;
                carregarMaisBtn.hidden = false;
                carregarMaisBtn.disabled = desabilitarBusca;
                carregarMaisBtn.textContent = carregando
                    ? "Carregando página " + proxima + "..."
                    : "Buscar mais (Página " + proxima + "/" + resumoAcumulado.maxPaginas + " • +1 req)";
            } else {
                carregarMaisBtn.hidden = true;
            }
        }

        function renderStatus(status) {
            statusAtual = status;
            const progresso = logic.calcularProgressoCota(status);

            quotaBadge.className = progresso.badgeClass;
            quotaBadge.textContent = progresso.badgeLabel;
            quotaCounter.textContent = (status.usadas || 0) + " / " + (status.limite || 0);
            quotaMes.textContent = "Mês UTC: " + (status.mesAno || "--");
            quotaProgress.value = progresso.percentual;
            quotaProgress.className = progresso.progressClass;
            quotaProgress.textContent = progresso.percentual + "%";
            quotaPercent.textContent = progresso.percentual + "%";

            const descCount = Number(status.descartadosCount) || 0;
            descartadosInfo.textContent = "Descartados salvos: " + descCount;
            limparDescartadosBtn.disabled = descCount === 0;
            configAlert.hidden = status.apiConfigurada !== false;

            atualizarControlesEstado();
        }

        function formatarAvaliacao(nota, totalAvaliacoes) {
            if (nota === null || nota === undefined) {
                return "Sem avaliações no Google";
            }
            const notaTexto = Number(nota).toFixed(1).replace(".", ",");
            const total = Number(totalAvaliacoes) || 0;
            if (total > 0) {
                return "★ " + notaTexto + " (" + total + (total === 1 ? " avaliação)" : " avaliações)");
            }
            return "★ " + notaTexto;
        }

        function formatarTextoDuplicatas(duplicatas) {
            return duplicatas.map(function (d) {
                const tipoLabel = d.tipo === "CLIENTE" ? "Cliente" : "Lead";
                return tipoLabel + ' "' + (d.nome || "") + '" (' + (d.motivo || "similar") + ")";
            }).join("; ");
        }

        function obterFiltrosAtuais() {
            return {
                notaMinima: Number(filtroNota.value) || 0,
                avaliacoesMinimas: Number(filtroAvaliacoes.value) || 0,
                ordenacao: ordenacaoSelect.value || "GOOGLE",
                ocultarTriados: ocultarTriadosCheck.checked
            };
        }

        function renderLista() {
            listaEl.replaceChildren();

            if (!resumoAcumulado) {
                resumoEl.textContent = "Faça uma busca por nicho e cidade para descobrir potenciais clientes sem website próprio.";
                listaEl.appendChild(dom.el(doc, "li", {
                    className: "empty-state",
                    text: "Nenhuma busca executada nesta sessão ainda."
                }));
                atualizarControlesEstado();
                return;
            }

            const visiveis = logic.filtrarEOrdenar(itensAcumulados, obterFiltrosAtuais());
            resumoEl.textContent = logic.montarResumoBusca(resumoAcumulado, visiveis.length);

            if (visiveis.length === 0) {
                const msgVazio = itensAcumulados.length === 0
                    ? "Nenhum negócio sem site próprio encontrado nas páginas analisadas. Tente outro nicho ou clique em Buscar mais."
                    : "Nenhum negócio corresponde aos filtros locais atuais (ajuste nota, avaliações ou desmarque ocultar triados).";
                listaEl.appendChild(dom.el(doc, "li", { className: "empty-state", text: msgVazio }));
                atualizarControlesEstado();
                return;
            }

            visiveis.forEach(function (item) {
                const badges = [];
                if (item.motivoSemSite === "APENAS_REDE_SOCIAL") {
                    badges.push(dom.el(doc, "span", { className: "badge badge-info", text: "Apenas rede social" }));
                } else {
                    badges.push(dom.el(doc, "span", { className: "badge badge-success", text: "Sem website" }));
                }

                if (item.statusTriagem === "IMPORTADO") {
                    badges.push(dom.el(doc, "span", { className: "badge badge-accent", text: "Importado para Leads" }));
                } else if (item.statusTriagem === "DESCARTADO") {
                    badges.push(dom.el(doc, "span", { className: "badge badge-warning", text: "Descartado" }));
                }

                const duplicatas = Array.isArray(item.possiveisDuplicatas) ? item.possiveisDuplicatas : [];
                const duplicataBanner = duplicatas.length > 0
                    ? dom.el(doc, "div", {
                        className: "alert-banner alert-warning",
                        text: "Possível duplicata no CRM: " + formatarTextoDuplicatas(duplicatas)
                    })
                    : null;

                const metaItens = [
                    dom.el(doc, "span", { text: formatarAvaliacao(item.nota, item.totalAvaliacoes) }),
                    dom.el(doc, "span", { text: item.telefone ? ("Telefone: " + item.telefone) : "Sem telefone no Google" })
                ];

                const socialHref = logic.urlExternaSegura(item.websiteSocialUrl);
                if (socialHref) {
                    metaItens.push(dom.el(doc, "a", {
                        href: socialHref,
                        target: "_blank",
                        rel: "noopener noreferrer",
                        text: "Ver perfil social"
                    }));
                }

                const acoes = [];
                const jaImportado = item.statusTriagem === "IMPORTADO";
                acoes.push(dom.el(doc, "button", {
                    type: "button",
                    className: "btn btn-primary btn-sm",
                    disabled: jaImportado,
                    text: jaImportado ? "Já importado" : "Importar para Leads",
                    on: {
                        click: function () {
                            abrirModalImportacao(item);
                        }
                    }
                }));

                const mapsHref = logic.urlExternaSegura(item.googleMapsUrl);
                if (mapsHref) {
                    acoes.push(dom.el(doc, "a", {
                        href: mapsHref,
                        target: "_blank",
                        rel: "noopener noreferrer",
                        className: "btn btn-secondary btn-sm",
                        text: "Google Maps"
                    }));
                }

                const whatsHref = logic.urlExternaSegura(item.whatsappUrl);
                if (whatsHref) {
                    acoes.push(dom.el(doc, "a", {
                        href: whatsHref,
                        target: "_blank",
                        rel: "noopener noreferrer",
                        className: "btn btn-secondary btn-sm",
                        text: "WhatsApp"
                    }));
                }

                if (!jaImportado) {
                    if (item.statusTriagem === "DESCARTADO") {
                        acoes.push(dom.el(doc, "button", {
                            type: "button",
                            className: "btn btn-ghost btn-sm",
                            text: "Restaurar",
                            on: {
                                click: function () {
                                    desfazerDescarte(item.placeId, item.nome);
                                }
                            }
                        }));
                    } else {
                        acoes.push(dom.el(doc, "button", {
                            type: "button",
                            className: "btn btn-danger-outline btn-sm",
                            text: "Descartar",
                            on: {
                                click: function () {
                                    descartarNegocio(item);
                                }
                            }
                        }));
                    }
                }

                const card = dom.el(doc, "li", { className: "entity-card" }, [
                    dom.el(doc, "div", { className: "radar-card-header" }, [
                        dom.el(doc, "div", {}, [
                            dom.el(doc, "strong", { text: item.nome || "Negócio sem nome" }),
                            item.categoria
                                ? dom.el(doc, "p", { className: "muted", text: item.categoria })
                                : null
                        ]),
                        dom.el(doc, "div", { className: "radar-card-badges" }, badges)
                    ]),
                    duplicataBanner,
                    dom.el(doc, "div", { className: "radar-card-meta" }, metaItens),
                    item.endereco
                        ? dom.el(doc, "p", { className: "muted", text: "Endereço: " + item.endereco })
                        : null,
                    dom.el(doc, "div", { className: "radar-card-actions" }, acoes)
                ]);

                listaEl.appendChild(card);
            });

            atualizarControlesEstado();
        }

        async function carregarStatusInicial() {
            try {
                const status = await api.requestJson("/radar/status");
                renderStatus(status);
            } catch (err) {
                mostrarFeedback(err.message || "Não foi possível carregar o status do Radar.", "alert-danger");
            }
        }

        async function executarBusca(nicho, cidade, pagina, token) {
            carregando = true;
            atualizarControlesEstado();
            mostrarFeedback("", "alert-info");

            try {
                const payload = {
                    nicho: nicho,
                    cidade: cidade,
                    pagina: pagina,
                    pageToken: token || ""
                };
                const resposta = await api.requestJson("/radar/buscar", {
                    method: "POST",
                    body: payload
                });

                if (resposta.cota) {
                    renderStatus(resposta.cota);
                }

                consultaAtiva = {
                    nicho: resposta.nichoConsultado || nicho,
                    cidade: resposta.cidadeConsultada || cidade
                };
                nextPageToken = resposta.temMaisPaginas ? resposta.nextPageToken : null;

                const rp = resposta.resumoPagina || {};
                if (pagina === 1 || !resumoAcumulado) {
                    itensAcumulados = Array.isArray(resposta.itens) ? resposta.itens : [];
                    resumoAcumulado = {
                        paginaAtual: resposta.paginaAtual || 1,
                        maxPaginas: resposta.maxPaginas || 3,
                        totalAnalisados: rp.totalAnalisadosNaPagina || 0,
                        totalQualificados: rp.totalQualificadosNaPagina || 0,
                        fechadosIgnorados: rp.fechadosIgnorados || 0,
                        comSiteProprioIgnorados: rp.comSiteProprioIgnorados || 0
                    };
                } else {
                    itensAcumulados = logic.mesclarPaginas(itensAcumulados, resposta.itens);
                    resumoAcumulado = {
                        paginaAtual: resposta.paginaAtual || pagina,
                        maxPaginas: resposta.maxPaginas || 3,
                        totalAnalisados: resumoAcumulado.totalAnalisados + (rp.totalAnalisadosNaPagina || 0),
                        totalQualificados: itensAcumulados.length,
                        fechadosIgnorados: resumoAcumulado.fechadosIgnorados + (rp.fechadosIgnorados || 0),
                        comSiteProprioIgnorados: resumoAcumulado.comSiteProprioIgnorados + (rp.comSiteProprioIgnorados || 0)
                    };
                }

                renderLista();
            } catch (err) {
                mostrarFeedback(err.message || "Falha ao consultar o Radar.", "alert-danger");
                await carregarStatusInicial();
            } finally {
                carregando = false;
                atualizarControlesEstado();
            }
        }

        function abrirModalImportacao(item) {
            if (!importDialog || typeof importDialog.showModal !== "function") {
                return;
            }
            importForm.reset();
            importErroBox.hidden = true;
            importErroBox.textContent = "";

            importPlaceIdInput.value = item.placeId || "";
            importNomeInput.value = item.nome || "";
            importTelInput.value = item.telefone || item.telefoneInternacional || "";
            importDevInput.value = "0.00";
            importManInput.value = "0.00";
            importNivelSelect.value = "";
            importObsInput.value = item.observacoesSugeridas || "";

            const semTelefone = !importTelInput.value.trim();
            importSemTelAviso.hidden = !semTelefone;

            const duplicatas = Array.isArray(item.possiveisDuplicatas) ? item.possiveisDuplicatas : [];
            if (duplicatas.length > 0) {
                importDuplicataBox.textContent = "Atenção — possível duplicata já cadastrada: " + formatarTextoDuplicatas(duplicatas);
                importDuplicataBox.hidden = false;
            } else {
                importDuplicataBox.hidden = true;
                importDuplicataBox.textContent = "";
            }

            importDialog.returnValue = "";
            importDialog.showModal();
            if (semTelefone) {
                importTelInput.focus();
            } else {
                importNomeInput.focus();
            }
        }

        async function descartarNegocio(item) {
            try {
                const res = await api.requestJson("/radar/descartar", {
                    method: "POST",
                    body: { placeId: item.placeId }
                });
                item.statusTriagem = "DESCARTADO";
                if (statusAtual) {
                    statusAtual.descartadosCount = res.descartadosCount;
                    renderStatus(statusAtual);
                }
                mostrarFeedback('"' + item.nome + '" foi descartado do Radar.', "alert-info", {
                    desfazerPlaceId: item.placeId,
                    desfazerNome: item.nome
                });
                renderLista();
            } catch (err) {
                mostrarFeedback(err.message || "Não foi possível descartar este negócio.", "alert-danger");
            }
        }

        async function desfazerDescarte(placeId, nome) {
            try {
                const res = await api.requestJson("/radar/descartados/" + encodeURIComponent(placeId), {
                    method: "DELETE"
                });
                itensAcumulados.forEach(function (it) {
                    if (it.placeId === placeId && it.statusTriagem === "DESCARTADO") {
                        it.statusTriagem = "NOVO";
                    }
                });
                if (statusAtual) {
                    statusAtual.descartadosCount = res.descartadosCount;
                    renderStatus(statusAtual);
                }
                mostrarFeedback(
                    (nome ? '"' + nome + '"' : "Negócio") + " restaurado na lista do Radar.",
                    "alert-success"
                );
                renderLista();
            } catch (err) {
                mostrarFeedback(err.message || "Não foi possível desfazer o descarte.", "alert-danger");
            }
        }

        buscaForm.addEventListener("submit", function (e) {
            e.preventDefault();
            if (!buscaForm.reportValidity()) {
                return;
            }
            const nicho = nichoInput.value.trim();
            const cidade = cidadeInput.value.trim();
            if (!nicho || !cidade) {
                return;
            }
            executarBusca(nicho, cidade, 1, null);
        });

        carregarMaisBtn.addEventListener("click", function () {
            if (!consultaAtiva || !nextPageToken || !resumoAcumulado) {
                return;
            }
            executarBusca(
                consultaAtiva.nicho,
                consultaAtiva.cidade,
                resumoAcumulado.paginaAtual + 1,
                nextPageToken
            );
        });

        [filtroNota, filtroAvaliacoes, ordenacaoSelect, ocultarTriadosCheck].forEach(function (control) {
            if (control) {
                control.addEventListener("change", renderLista);
            }
        });

        undoDescarteBtn.addEventListener("click", function () {
            if (!ultimoDescartado) {
                return;
            }
            desfazerDescarte(ultimoDescartado.placeId, ultimoDescartado.nome);
        });

        limparDescartadosBtn.addEventListener("click", async function () {
            const confirmado = await dialog.confirmar(doc, {
                titulo: "Limpar descartados do Radar",
                mensagem: "Todos os negócios marcados como descartados voltarão a aparecer em buscas futuras. Leads já importados serão mantidos.",
                confirmLabel: "Limpar descartados"
            });
            if (!confirmado) {
                return;
            }
            try {
                const res = await api.requestJson("/radar/descartados", { method: "DELETE" });
                itensAcumulados.forEach(function (it) {
                    if (it.statusTriagem === "DESCARTADO") {
                        it.statusTriagem = "NOVO";
                    }
                });
                if (statusAtual) {
                    statusAtual.descartadosCount = res.descartadosCount;
                    renderStatus(statusAtual);
                }
                mostrarFeedback("Descartados limpos (" + (res.removidos || 0) + " registros).", "alert-success");
                renderLista();
            } catch (err) {
                mostrarFeedback(err.message || "Não foi possível limpar os descartados.", "alert-danger");
            }
        });

        if (importDialog) {
            importDialog.addEventListener("close", function () {
                importDialog.returnValue = "";
            });
        }

        [importCloseBtn, importCancelBtn].forEach(function (btn) {
            if (btn && importDialog) {
                btn.addEventListener("click", function () {
                    importDialog.close("");
                });
            }
        });

        if (importForm) {
            importForm.addEventListener("submit", async function (e) {
                e.preventDefault();
                importErroBox.hidden = true;
                if (!importForm.reportValidity()) {
                    return;
                }

                const placeId = importPlaceIdInput.value.trim();
                const payload = {
                    placeId: placeId,
                    nome: importNomeInput.value.trim(),
                    telefone: importTelInput.value.trim(),
                    orcamentoDesenvolvimento: Number(importDevInput.value || 0),
                    orcamentoManutencaoHospedagem: Number(importManInput.value || 0),
                    nivelFechamento: importNivelSelect.value || "",
                    observacoes: importObsInput.value.trim()
                };

                importSaveBtn.disabled = true;
                try {
                    const resposta = await api.requestJson("/radar/importar", {
                        method: "POST",
                        body: payload
                    });
                    itensAcumulados.forEach(function (it) {
                        if (it.placeId === placeId) {
                            it.statusTriagem = "IMPORTADO";
                            it.leadId = resposta.lead ? resposta.lead.id : null;
                        }
                    });
                    if (resposta.status) {
                        renderStatus(resposta.status);
                    }
                    importDialog.close("saved");
                    mostrarFeedback(
                        'Lead "' + payload.nome + '" importado com sucesso! Ele já está disponível na aba Leads.',
                        "alert-success"
                    );
                    renderLista();
                } catch (err) {
                    importErroBox.textContent = err.message || "Não foi possível importar o lead.";
                    importErroBox.hidden = false;
                } finally {
                    importSaveBtn.disabled = false;
                }
            });
        }

        carregarStatusInicial();
    });
}(window));
