(function (root) {
    "use strict";

    root.addEventListener("DOMContentLoaded", function () {
        const doc = root.document;
        const api = root.gestaoApi;
        const dom = root.GestaoDom;
        const dialog = root.GestaoDialog;

        const rootEl = doc.getElementById("seguranca-root");
        if (!rootEl || !api || !dom) {
            return;
        }

        const forcedSetup = rootEl.dataset.forcedSetup === "true";
        const feedbackEl = doc.getElementById("seguranca-feedback");
        const statusBadge = doc.getElementById("totp-status-badge");
        const recoveryCountEl = doc.getElementById("totp-recovery-count");
        const iniciarBtn = doc.getElementById("totp-iniciar-btn");
        const regenerarBtn = doc.getElementById("totp-regenerar-codes-btn");
        const setupPanel = doc.getElementById("totp-setup-panel");
        const qrContainer = doc.getElementById("totp-qr-container");
        const secretText = doc.getElementById("totp-secret-text");
        const copySecretBtn = doc.getElementById("totp-copy-secret-btn");
        const confirmForm = doc.getElementById("totp-confirm-form");
        const confirmCodeInput = doc.getElementById("totp-confirm-code");
        const recoveryPanel = doc.getElementById("recovery-codes-panel");
        const recoveryList = doc.getElementById("recovery-codes-list");

        const tokenForm = doc.getElementById("api-token-form");
        const tokenNomeInput = doc.getElementById("api-token-nome");
        const tokenCreatedPanel = doc.getElementById("api-token-created-panel");
        const tokenRawEl = doc.getElementById("api-token-raw");
        const tokenCopyBtn = doc.getElementById("api-token-copy-btn");
        const tokensTbody = doc.getElementById("api-tokens-tbody");

        const auditTbody = doc.getElementById("auditoria-tbody");
        const auditRefreshBtn = doc.getElementById("auditoria-refresh-btn");

        let currentSecret = "";
        let currentRawToken = "";

        function mostrarFeedback(msg, tipo) {
            feedbackEl.textContent = msg || "";
            feedbackEl.className = "alert-banner " + (tipo || "alert-info");
            feedbackEl.hidden = !msg;
        }

        function renderQrCanvas(uri) {
            qrContainer.replaceChildren();
            if (typeof root.qrcode !== "function") {
                qrContainer.appendChild(dom.el(doc, "p", { className: "muted", text: "Use a chave Base32 ao lado no seu autenticador." }));
                return;
            }
            const qr = root.qrcode(0, "M");
            qr.addData(uri);
            qr.make();
            const count = qr.getModuleCount();
            const cell = 5;
            const margin = 12;
            const size = count * cell + margin * 2;
            const canvas = dom.el(doc, "canvas", { width: String(size), height: String(size) });
            const ctx = canvas.getContext("2d");
            ctx.fillStyle = "#ffffff";
            ctx.fillRect(0, 0, size, size);
            ctx.fillStyle = "#09090b";
            for (let r = 0; r < count; r++) {
                for (let c = 0; c < count; c++) {
                    if (qr.isDark(r, c)) {
                        ctx.fillRect(margin + c * cell, margin + r * cell, cell, cell);
                    }
                }
            }
            qrContainer.appendChild(canvas);
        }

        function mostrarRecoveryCodes(codes) {
            recoveryList.replaceChildren();
            (Array.isArray(codes) ? codes : []).forEach(function (c) {
                recoveryList.appendChild(dom.el(doc, "li", { text: c }));
            });
            recoveryPanel.hidden = false;
        }

        async function carregarStatus2fa() {
            try {
                const st = await api.requestJson("/seguranca/status");
                const enabled = Boolean(st && st.totpEnabled);
                statusBadge.textContent = enabled ? "2FA Ativo" : "2FA Inativo";
                statusBadge.className = "badge " + (enabled ? "badge-success" : "badge-warning");
                recoveryCountEl.textContent = enabled
                    ? ("Códigos de recuperação disponíveis: " + (st.recoveryCodesRestantes || 0))
                    : "Configure o autenticador TOTP para proteger o acesso ao painel.";
                if (regenerarBtn) {
                    regenerarBtn.hidden = !enabled || forcedSetup;
                }
            } catch (err) {
                mostrarFeedback(err.message || "Falha ao consultar status 2FA.", "alert-danger");
            }
        }

        iniciarBtn.addEventListener("click", async function () {
            try {
                const setup = await api.requestJson("/seguranca/2fa/iniciar", { method: "POST" });
                currentSecret = setup.secret || "";
                secretText.textContent = currentSecret;
                renderQrCanvas(setup.otpAuthUri || "");
                setupPanel.hidden = false;
                confirmCodeInput.value = "";
                confirmCodeInput.focus();
            } catch (err) {
                mostrarFeedback(err.message || "Não foi possível iniciar configuração 2FA.", "alert-danger");
            }
        });

        copySecretBtn.addEventListener("click", async function () {
            if (!currentSecret) return;
            try {
                await root.navigator.clipboard.writeText(currentSecret);
                mostrarFeedback("Chave Base32 copiada.", "alert-success");
            } catch (_e) {}
        });

        confirmForm.addEventListener("submit", async function (e) {
            e.preventDefault();
            const codigo = confirmCodeInput.value.trim();
            if (!/^[0-9]{6}$/.test(codigo)) {
                mostrarFeedback("Digite exatamente 6 dígitos do aplicativo autenticador.", "alert-danger");
                return;
            }
            try {
                const res = await api.requestJson("/seguranca/2fa/confirmar", {
                    method: "POST",
                    body: { codigo: codigo }
                });
                setupPanel.hidden = true;
                mostrarRecoveryCodes(res.recoveryCodes);
                mostrarFeedback("2FA ativado com sucesso! Guarde seus códigos de recuperação.", "alert-success");
                await carregarStatus2fa();
                if (forcedSetup) {
                    root.setTimeout(function () {
                        root.location.assign(api.montarUrl("/painel/seguranca"));
                    }, 1500);
                }
            } catch (err) {
                mostrarFeedback(err.message || "Código inválido.", "alert-danger");
            }
        });

        if (regenerarBtn) {
            regenerarBtn.addEventListener("click", async function () {
                const ok = await dialog.confirmar(doc, {
                    titulo: "Regenerar códigos de recuperação",
                    mensagem: "Os códigos anteriores deixarão de funcionar imediatamente. Continuar?",
                    confirmLabel: "Regenerar"
                });
                if (!ok) return;
                try {
                    const res = await api.requestJson("/seguranca/2fa/recovery-codes/regenerar", { method: "POST" });
                    mostrarRecoveryCodes(res.recoveryCodes);
                    mostrarFeedback("Novos códigos de recuperação gerados.", "alert-success");
                    await carregarStatus2fa();
                } catch (err) {
                    mostrarFeedback(err.message || "Erro ao regenerar códigos.", "alert-danger");
                }
            });
        }

        async function carregarApiTokens() {
            if (!tokensTbody) return;
            try {
                const tokens = await api.requestJson("/seguranca/api-tokens");
                tokensTbody.replaceChildren();
                if (!Array.isArray(tokens) || tokens.length === 0) {
                    tokensTbody.appendChild(dom.el(doc, "tr", {}, [
                        dom.el(doc, "td", { colspan: "5", className: "muted", text: "Nenhum API token gerado ainda." })
                    ]));
                    return;
                }
                tokens.forEach(function (t) {
                    const statusEl = dom.el(doc, "span", {
                        className: "badge " + (t.ativo ? "badge-success" : "badge-danger"),
                        text: t.ativo ? "Ativo" : "Revogado"
                    });
                    const revogarBtn = t.ativo
                        ? dom.el(doc, "button", {
                            type: "button",
                            className: "btn btn-danger-outline btn-sm",
                            text: "Revogar",
                            on: { click: function () { revogarToken(t); } }
                        })
                        : dom.el(doc, "span", { className: "muted", text: "-" });

                    tokensTbody.appendChild(dom.el(doc, "tr", {}, [
                        dom.el(doc, "td", { text: t.nome || "-" }),
                        dom.el(doc, "td", { className: "mono", text: (t.prefix || "") + "..." }),
                        dom.el(doc, "td", {}, [statusEl]),
                        dom.el(doc, "td", { text: t.lastUsedAt ? dom.formatarDataHora(t.lastUsedAt) : "Nunca usado" }),
                        dom.el(doc, "td", {}, [revogarBtn])
                    ]));
                });
            } catch (_e) {}
        }

        async function revogarToken(t) {
            const ok = await dialog.confirmar(doc, {
                titulo: "Revogar token de API",
                mensagem: 'Revogar o token "' + t.nome + '"? Scripts que usam este token perderão acesso imediatamente.',
                confirmLabel: "Revogar"
            });
            if (!ok) return;
            try {
                await api.requestJson("/seguranca/api-tokens/" + encodeURIComponent(t.id), { method: "DELETE" });
                mostrarFeedback("Token revogado.", "alert-success");
                await Promise.all([carregarApiTokens(), carregarAuditoria()]);
            } catch (err) {
                mostrarFeedback(err.message || "Falha ao revogar token.", "alert-danger");
            }
        }

        if (tokenForm) {
            tokenForm.addEventListener("submit", async function (e) {
                e.preventDefault();
                const nome = tokenNomeInput.value.trim();
                if (!nome) return;
                try {
                    const created = await api.requestJson("/seguranca/api-tokens", {
                        method: "POST",
                        body: { nome: nome }
                    });
                    tokenForm.reset();
                    currentRawToken = created.rawToken || "";
                    tokenRawEl.textContent = currentRawToken;
                    tokenCreatedPanel.hidden = false;
                    await Promise.all([carregarApiTokens(), carregarAuditoria()]);
                } catch (err) {
                    mostrarFeedback(err.message || "Não foi possível criar token.", "alert-danger");
                }
            });
        }

        if (tokenCopyBtn) {
            tokenCopyBtn.addEventListener("click", async function () {
                if (!currentRawToken) return;
                try {
                    await root.navigator.clipboard.writeText(currentRawToken);
                    mostrarFeedback("Bearer token copiado.", "alert-success");
                } catch (_e) {}
            });
        }

        async function carregarAuditoria() {
            if (!auditTbody) return;
            try {
                const eventos = await api.requestJson("/auditoria?limit=50");
                auditTbody.replaceChildren();
                if (!Array.isArray(eventos) || eventos.length === 0) {
                    auditTbody.appendChild(dom.el(doc, "tr", {}, [
                        dom.el(doc, "td", { colspan: "5", className: "muted", text: "Nenhum evento registrado." })
                    ]));
                    return;
                }
                eventos.forEach(function (ev) {
                    auditTbody.appendChild(dom.el(doc, "tr", {}, [
                        dom.el(doc, "td", { text: dom.formatarDataHora(ev.createdAt) }),
                        dom.el(doc, "td", {}, [dom.el(doc, "span", { className: "badge", text: ev.evento || "-" })]),
                        dom.el(doc, "td", { text: ev.usuario || "-" }),
                        dom.el(doc, "td", { className: "mono", text: ev.ipOrigem || "-" }),
                        dom.el(doc, "td", { text: ev.detalhes || "-" })
                    ]));
                });
            } catch (_e) {}
        }

        if (auditRefreshBtn) {
            auditRefreshBtn.addEventListener("click", carregarAuditoria);
        }

        carregarStatus2fa();
        if (!forcedSetup) {
            carregarApiTokens();
            carregarAuditoria();
        }
    });
}(window));
