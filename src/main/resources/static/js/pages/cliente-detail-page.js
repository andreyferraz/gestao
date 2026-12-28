(function (root) {
    "use strict";

    root.addEventListener("DOMContentLoaded", function () {
        const doc = root.document;
        const api = root.gestaoApi;
        const dom = root.GestaoDom;
        const dialog = root.GestaoDialog;
        const secretMod = root.GestaoSecret;

        const rootEl = doc.getElementById("cliente-detail-root");
        if (!rootEl || !api || !dom) {
            return;
        }

        const clienteId = rootEl.dataset.clienteId;
        const nomeHeading = doc.getElementById("cliente-nome-heading");
        const subtitulo = doc.getElementById("cliente-subtitulo");
        const statusBadge = doc.getElementById("cliente-status-badge");
        const dl = doc.getElementById("cliente-dl");
        const feedbackEl = doc.getElementById("detalhe-feedback");
        const excluirBtn = doc.getElementById("excluir-cliente-btn");
        const gerarReciboBtn = doc.getElementById("gerar-recibo-btn");
        const whatsappBtn = doc.getElementById("whatsapp-recibo-btn");
        const reciboPreview = doc.getElementById("recibo-preview");

        let clienteAtual = null;

        function mostrarFeedback(mensagem, tipo) {
            feedbackEl.textContent = mensagem || "";
            feedbackEl.className = "alert-banner " + (tipo || "alert-info");
            feedbackEl.hidden = !mensagem;
        }

        function adicionarCampo(label, valor) {
            dl.appendChild(dom.el(doc, "div", { className: "detail-item" }, [
                dom.el(doc, "dt", { text: label }),
                dom.el(doc, "dd", { text: valor || "Não informado" })
            ]));
        }

        function renderCliente(cliente) {
            clienteAtual = cliente;
            const ativo = cliente.ativo === 1 || cliente.ativo === true;

            nomeHeading.textContent = cliente.nome || "Cliente";
            subtitulo.textContent = cliente.dominioAplicacao || "Sem domínio vinculado";
            statusBadge.textContent = ativo ? "Ativo" : "Inativo";
            statusBadge.className = "badge " + (ativo ? "badge-success" : "badge-danger");

            dl.replaceChildren();
            adicionarCampo("Contato", cliente.contato);
            adicionarCampo("Cidade", cliente.cidade);
            adicionarCampo("Domínio de aplicação", cliente.dominioAplicacao);
            adicionarCampo("Vencimento do domínio", dom.formatarData(cliente.dataVencimentoDominio));
            adicionarCampo("Vendedor responsável", cliente.vendedorNome || "Sem vendedor");
            adicionarCampo("Valor mensal", dom.formatarMoeda(cliente.valorMensal));

            excluirBtn.disabled = false;
            gerarReciboBtn.disabled = false;
            whatsappBtn.disabled = false;

            if (secretMod) {
                secretMod.criarControlador({
                    clienteId: cliente.id,
                    possuiSegredo: Boolean(cliente.possuiInformacoesUteis),
                    elements: {
                        valueEl: doc.getElementById("secret-value"),
                        toggleBtn: doc.getElementById("secret-toggle-btn"),
                        copyBtn: doc.getElementById("secret-copy-btn"),
                        statusEl: doc.getElementById("secret-status")
                    },
                    buscarSegredo: async function (id) {
                        const res = await api.requestJson("/clientes/" + encodeURIComponent(id) + "/informacoes-uteis");
                        return res && res.informacoesUteis ? res.informacoesUteis : "";
                    },
                    copyText: function (text) {
                        return root.navigator.clipboard.writeText(text);
                    }
                });
            }

            renderReciboPreview(cliente, Number(cliente.valorMensal) || 0,
                    new Intl.DateTimeFormat("pt-BR").format(new Date()));
        }

        function renderReciboPreview(cliente, valorFinal, dataAtual) {
            reciboPreview.replaceChildren();
            reciboPreview.appendChild(dom.el(doc, "div", { className: "receipt-brand" }, [
                dom.el(doc, "p", { className: "receipt-brand-name", text: "Andrey Ferraz" }),
                dom.el(doc, "p", { className: "muted", text: "www.andreyferraz.com.br • Desenvolvimento de aplicações web e mobile" })
            ]));
            reciboPreview.appendChild(dom.el(doc, "p", {}, [
                "Recebemos de ",
                dom.el(doc, "strong", { text: cliente.nome || "Cliente" }),
                " o valor de ",
                dom.el(doc, "strong", { text: dom.formatarMoeda(valorFinal) }),
                ", referente aos serviços de manutenção e hospedagem."
            ]));
            reciboPreview.appendChild(dom.el(doc, "p", { className: "muted", text: "Data de emissão: " + dataAtual + " • Domínio: " + (cliente.dominioAplicacao || "Não informado") }));
        }

        async function obterDadosReciboComMovimentacoes(cliente) {
            const agora = new Date();
            const dataAtual = new Intl.DateTimeFormat("pt-BR").format(agora);
            const competenciaTexto = new Intl.DateTimeFormat("pt-BR", { month: "long", year: "numeric" }).format(agora);
            const competenciaArquivo = new Intl.DateTimeFormat("pt-BR", { month: "2-digit", year: "numeric" }).format(agora).replace("/", "-");

            let valorFinal = Number(cliente.valorMensal) || 0;
            try {
                const movs = await api.requestJson("/movimentacoes?clienteId=" + encodeURIComponent(cliente.id));
                if (Array.isArray(movs) && movs.length > 0) {
                    const mesAtual = agora.getMonth() + 1;
                    const anoAtual = agora.getFullYear();
                    const somaMes = movs
                        .filter(function (m) {
                            if (m.tipo !== "ENTRADA" || !m.dataOcorrencia) return false;
                            const p = String(m.dataOcorrencia).split("-");
                            return Number(p[0]) === anoAtual && Number(p[1]) === mesAtual;
                        })
                        .reduce(function (acc, m) { return acc + (Number(m.valor) || 0); }, 0);
                    if (somaMes > 0) {
                        valorFinal = somaMes;
                    }
                }
            } catch (_ignored) {}

            return { valorFinal: valorFinal, dataAtual: dataAtual, competenciaTexto: competenciaTexto, competenciaArquivo: competenciaArquivo };
        }

        function gerarPdfBlob(cliente, valorFinal, dataAtual, competenciaTexto) {
            const jsPDF = root.jspdf && root.jspdf.jsPDF;
            if (!jsPDF) {
                throw new Error("Biblioteca jsPDF indisponível.");
            }
            const pdf = new jsPDF({ unit: "pt", format: "a4" });
            const x = 50;
            let y = 64;

            pdf.setFont("helvetica", "bold");
            pdf.setFontSize(22);
            pdf.text("Andrey Ferraz", x, y);
            y += 20;
            pdf.setFont("helvetica", "normal");
            pdf.setFontSize(12);
            pdf.text("www.andreyferraz.com.br", x, y);
            y += 18;
            pdf.text("Desenvolvimento de aplicações web e mobile", x, y);
            y += 16;
            pdf.setDrawColor(15, 118, 110);
            pdf.setLineWidth(1.2);
            pdf.line(x, y, 545, y);

            y += 32;
            pdf.setFont("helvetica", "bold");
            pdf.setFontSize(16);
            pdf.text("RECIBO DE SERVIÇO", x, y);
            y += 28;
            pdf.setFont("helvetica", "normal");
            pdf.setFontSize(12);
            const texto = "Recebemos de " + (cliente.nome || "Cliente") + " o valor de "
                + dom.formatarMoeda(valorFinal) + ", referente a serviços de manutenção e hospedagem.";
            const linhas = pdf.splitTextToSize(texto, 500);
            pdf.text(linhas, x, y);
            y += (linhas.length * 16) + 12;
            pdf.text("Competência: " + competenciaTexto, x, y);
            y += 22;
            pdf.text("Data de emissão: " + dataAtual, x, y);
            y += 22;
            pdf.text("Domínio vinculado: " + (cliente.dominioAplicacao || "Não informado"), x, y);
            return pdf.output("blob");
        }

        function baixarBlob(blob, nomeArquivo) {
            const url = root.URL.createObjectURL(blob);
            const link = doc.createElement("a");
            link.href = url;
            link.download = nomeArquivo;
            doc.body.appendChild(link);
            link.click();
            doc.body.removeChild(link);
            root.setTimeout(function () { root.URL.revokeObjectURL(url); }, 1000);
        }

        function normalizarWhatsapp(contato) {
            const d = String(contato || "").replace(/\D+/g, "");
            if (d.length === 10 || d.length === 11) return "55" + d;
            if (d.length >= 12 && d.length <= 15) return d.startsWith("00") ? d.substring(2) : d;
            return "";
        }

        function montarNomeArquivo(cliente, competenciaArquivo) {
            const slug = dom.normalizarTextoBusca(cliente.nome || "cliente")
                .replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "") || "cliente";
            return "recibo-" + slug + "-" + competenciaArquivo + ".pdf";
        }

        gerarReciboBtn.addEventListener("click", async function () {
            if (!clienteAtual) return;
            try {
                const dados = await obterDadosReciboComMovimentacoes(clienteAtual);
                renderReciboPreview(clienteAtual, dados.valorFinal, dados.dataAtual);
                const blob = gerarPdfBlob(clienteAtual, dados.valorFinal, dados.dataAtual, dados.competenciaTexto);
                baixarBlob(blob, montarNomeArquivo(clienteAtual, dados.competenciaArquivo));
            } catch (err) {
                mostrarFeedback(err.message || "Falha ao gerar recibo.", "alert-danger");
            }
        });

        whatsappBtn.addEventListener("click", async function () {
            if (!clienteAtual) return;
            try {
                const dados = await obterDadosReciboComMovimentacoes(clienteAtual);
                renderReciboPreview(clienteAtual, dados.valorFinal, dados.dataAtual);
                const blob = gerarPdfBlob(clienteAtual, dados.valorFinal, dados.dataAtual, dados.competenciaTexto);
                const nomeArq = montarNomeArquivo(clienteAtual, dados.competenciaArquivo);
                const msg = "Olá, segue o recibo referente aos serviços de manutenção e hospedagem de " + dados.competenciaTexto + ".";

                if (root.navigator.share && root.navigator.canShare) {
                    const file = new File([blob], nomeArq, { type: "application/pdf" });
                    if (root.navigator.canShare({ files: [file] })) {
                        await root.navigator.share({ title: "Recibo de Serviço", text: msg, files: [file] });
                        return;
                    }
                }
                baixarBlob(blob, nomeArq);
                const numero = normalizarWhatsapp(clienteAtual.contato);
                const link = "https://wa.me" + (numero ? "/" + numero : "") + "?text=" + encodeURIComponent(msg + " O recibo foi baixado para anexo.");
                root.open(link, "_blank", "noopener,noreferrer");
            } catch (err) {
                mostrarFeedback(err.message || "Falha ao compartilhar recibo.", "alert-danger");
            }
        });

        excluirBtn.addEventListener("click", async function () {
            if (!clienteAtual) return;
            const ok = await dialog.confirmar(doc, {
                titulo: "Excluir cliente",
                mensagem: 'Tem certeza que deseja excluir "' + clienteAtual.nome + '"? Esta ação não pode ser desfeita.',
                confirmLabel: "Excluir cliente",
                danger: true
            });
            if (!ok) return;

            excluirBtn.disabled = true;
            try {
                await api.requestJson("/clientes/" + encodeURIComponent(clienteAtual.id), { method: "DELETE" });
                root.location.assign(api.montarUrl("/painel/clientes"));
            } catch (err) {
                excluirBtn.disabled = false;
                mostrarFeedback(err.message || "Erro ao excluir cliente.", "alert-danger");
            }
        });

        api.requestJson("/clientes/" + encodeURIComponent(clienteId))
            .then(renderCliente)
            .catch(function (err) {
                mostrarFeedback(err.message || "Cliente não encontrado.", "alert-danger");
            });
    });
}(window));
