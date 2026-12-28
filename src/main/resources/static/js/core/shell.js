(function (root) {
    "use strict";

    const SIDEBAR_KEY = "gestao.sidebar.collapsed";

    function initShell(doc, win) {
        const shell = doc.querySelector(".app-shell");
        const collapseBtn = doc.getElementById("sidebar-collapse-btn");
        const mobileOpenBtn = doc.getElementById("mobile-nav-open");
        const mobileCloseBtn = doc.getElementById("mobile-nav-close");
        const mobileDrawer = doc.getElementById("mobile-nav-drawer");

        if (shell && collapseBtn) {
            try {
                if (win.localStorage.getItem(SIDEBAR_KEY) === "1") {
                    shell.classList.add("sidebar-collapsed");
                    collapseBtn.setAttribute("aria-expanded", "false");
                }
            } catch (_ignored) {}

            collapseBtn.addEventListener("click", function () {
                const collapsed = shell.classList.toggle("sidebar-collapsed");
                collapseBtn.setAttribute("aria-expanded", String(!collapsed));
                try {
                    win.localStorage.setItem(SIDEBAR_KEY, collapsed ? "1" : "0");
                } catch (_ignored) {}
            });
        }

        if (mobileDrawer && mobileOpenBtn) {
            mobileOpenBtn.addEventListener("click", function () {
                if (typeof mobileDrawer.showModal === "function") {
                    mobileDrawer.showModal();
                    mobileOpenBtn.setAttribute("aria-expanded", "true");
                }
            });
            if (mobileCloseBtn) {
                mobileCloseBtn.addEventListener("click", function () {
                    mobileDrawer.close();
                });
            }
            mobileDrawer.addEventListener("close", function () {
                mobileOpenBtn.setAttribute("aria-expanded", "false");
            });
        }

        // Atualiza badge de chamados abertos quando disparado por paginas
        win.addEventListener("gestao:chamados-atualizados", function (ev) {
            const count = ev && ev.detail && typeof ev.detail.abertos === "number" ? ev.detail.abertos : null;
            if (count === null) {
                return;
            }
            doc.querySelectorAll("[data-chamados-counter]").forEach(function (badge) {
                badge.textContent = String(count);
                badge.hidden = count === 0;
            });
        });
    }

    if (typeof root !== "undefined" && root.addEventListener) {
        root.addEventListener("DOMContentLoaded", function () {
            initShell(root.document, root);
        });
    }
}(typeof window !== "undefined" ? window : globalThis));
