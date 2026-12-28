(function () {
    "use strict";

    function init() {
        const printBtn = document.getElementById("relatorio-imprimir-btn");
        if (printBtn) {
            printBtn.addEventListener("click", function () {
                window.print();
            });
        }

        const search = new URLSearchParams(window.location.search);
        if (search.get("autoprint") === "true") {
            window.print();
        }
    }

    window.addEventListener("load", init);
}());
