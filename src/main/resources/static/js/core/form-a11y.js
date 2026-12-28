(function (root) {
    "use strict";

    function initFormA11y(doc) {
        if (!doc || !doc.body) {
            return;
        }
        const announcer = doc.createElement("div");
        announcer.setAttribute("aria-live", "polite");
        announcer.className = "visually-hidden";
        doc.body.appendChild(announcer);

        const flagged = new WeakSet();
        let timer = null;

        function linkError(el, show) {
            const errorId = el.dataset && el.dataset.error;
            if (!errorId) {
                return;
            }
            const ids = (el.getAttribute("aria-describedby") || "")
                .split(/\s+/)
                .filter(function (id) { return id && id !== errorId; });
            if (show) {
                ids.push(errorId);
            }
            if (ids.length) {
                el.setAttribute("aria-describedby", ids.join(" "));
            } else {
                el.removeAttribute("aria-describedby");
            }
        }

        function sync(el, announce) {
            if (!el || typeof el.matches !== "function" || !el.matches("input, select, textarea")) {
                return;
            }
            let invalid = false;
            try {
                invalid = el.matches(":user-invalid");
            } catch (_e) {
                invalid = !el.validity.valid;
            }
            if (invalid) {
                el.setAttribute("aria-invalid", "true");
                linkError(el, true);
                flagged.add(el);
                if (announce && el.dataset && el.dataset.error) {
                    const errNode = doc.getElementById(el.dataset.error);
                    if (errNode && errNode.textContent) {
                        clearTimeout(timer);
                        announcer.textContent = "";
                        timer = setTimeout(function () {
                            announcer.textContent = errNode.textContent.trim();
                        }, 300);
                    }
                }
            } else if (flagged.has(el) || el.getAttribute("aria-invalid") !== "true") {
                el.setAttribute("aria-invalid", "false");
                linkError(el, false);
                flagged.delete(el);
            }
        }

        doc.querySelectorAll("input, select, textarea").forEach(function (el) {
            if (!el.hasAttribute("aria-invalid")) {
                el.setAttribute("aria-invalid", "false");
            }
        });

        doc.addEventListener("blur", function (e) { sync(e.target, true); }, true);
        doc.addEventListener("input", function (e) {
            if (e.target && e.target.getAttribute && e.target.getAttribute("aria-invalid") === "true") {
                sync(e.target, false);
            }
        });
        doc.addEventListener("invalid", function (e) { sync(e.target, false); }, true);
        doc.addEventListener("reset", function (e) {
            setTimeout(function () {
                if (e.target && e.target.elements) {
                    Array.from(e.target.elements).forEach(function (el) { sync(el, false); });
                }
            });
        }, true);
    }

    if (typeof root !== "undefined" && root.addEventListener) {
        root.addEventListener("DOMContentLoaded", function () {
            initFormA11y(root.document);
        });
    }
}(typeof window !== "undefined" ? window : globalThis));
