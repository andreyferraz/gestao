(function (root) {
    "use strict";

    root.addEventListener("DOMContentLoaded", function () {
        if (!root.GestaoResumo || !root.gestaoApi || !root.GestaoDom) {
            return;
        }
        const painel = root.GestaoResumo.criarPainel({
            document: root.document,
            Chart: root.Chart,
            buscarJson: function (url) {
                return root.gestaoApi.requestJson(url);
            },
            formatarMoeda: root.GestaoDom.formatarMoeda,
            formatarDataHora: root.GestaoDom.formatarDataHora
        });
        painel.carregar();
    });
}(window));
