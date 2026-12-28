const assert = require("node:assert/strict");
const test = require("node:test");
const RadarLogic = require("../../main/resources/static/js/pages/radar-logic.js");

test("mesclarPaginas agrega resultados sem duplicar placeId mantendo ordem", () => {
    const p1 = [
        { placeId: "a", nome: "Alpha", statusTriagem: "NOVO" },
        { placeId: "b", nome: "Beta", statusTriagem: "NOVO" }
    ];
    const p2 = [
        { placeId: "b", nome: "Beta Atualizada", statusTriagem: "DESCARTADO" },
        { placeId: "c", nome: "Gama", statusTriagem: "NOVO" }
    ];

    const resultado = RadarLogic.mesclarPaginas(p1, p2);

    assert.equal(resultado.length, 3);
    assert.deepEqual(resultado.map((i) => i.placeId), ["a", "b", "c"]);
    assert.equal(resultado[1].nome, "Beta Atualizada");
    assert.equal(resultado[1].statusTriagem, "DESCARTADO");
});

test("filtrarEOrdenar aplica nota minima, avaliacoes, ocultarTriados e ordenacoes", () => {
    const itens = [
        { placeId: "1", nome: "A", nota: 4.2, totalAvaliacoes: 10, statusTriagem: "NOVO" },
        { placeId: "2", nome: "B", nota: 4.9, totalAvaliacoes: 50, statusTriagem: "IMPORTADO" },
        { placeId: "3", nome: "C", nota: 4.8, totalAvaliacoes: 30, statusTriagem: "NOVO" },
        { placeId: "4", nome: "D", nota: 4.8, totalAvaliacoes: 80, statusTriagem: "NOVO" },
        { placeId: "5", nome: "E", nota: 3.1, totalAvaliacoes: 200, statusTriagem: "DESCARTADO" }
    ];

    const ocultandoTriados = RadarLogic.filtrarEOrdenar(itens, {
        notaMinima: 4.5,
        avaliacoesMinimas: 20,
        ocultarTriados: true,
        ordenacao: "NOTA_DESC"
    });
    assert.deepEqual(ocultandoTriados.map((i) => i.placeId), ["4", "3"]);

    const mostrandoTodos = RadarLogic.filtrarEOrdenar(itens, {
        notaMinima: 0,
        avaliacoesMinimas: 0,
        ocultarTriados: false,
        ordenacao: "AVALIACOES_DESC"
    });
    assert.deepEqual(mostrandoTodos.map((i) => i.placeId), ["5", "4", "2", "3", "1"]);
});

test("calcularProgressoCota classifica normal, alerta 80%, bloqueado e API nao configurada", () => {
    const naoConfig = RadarLogic.calcularProgressoCota({
        apiConfigurada: false, usadas: 0, limite: 900, percentualUso: 0, alertaAtivo: false, bloqueado: false
    });
    assert.equal(naoConfig.nivel, "warning");
    assert.match(naoConfig.badgeLabel, /não configurada/i);

    const alerta = RadarLogic.calcularProgressoCota({
        apiConfigurada: true, usadas: 720, limite: 900, percentualUso: 80, alertaAtivo: true, bloqueado: false
    });
    assert.equal(alerta.nivel, "warning");
    assert.equal(alerta.percentual, 80);

    const bloqueado = RadarLogic.calcularProgressoCota({
        apiConfigurada: true, usadas: 900, limite: 900, percentualUso: 100, alertaAtivo: false, bloqueado: true
    });
    assert.equal(bloqueado.nivel, "danger");
    assert.equal(bloqueado.percentual, 100);
});

test("urlExternaSegura aceita apenas http e https e rejeita esquemas perigosos", () => {
    assert.equal(RadarLogic.urlExternaSegura("https://maps.google.com/?cid=1"), "https://maps.google.com/?cid=1");
    assert.equal(RadarLogic.urlExternaSegura("http://instagram.com/loja"), "http://instagram.com/loja");
    assert.equal(RadarLogic.urlExternaSegura("javascript:alert(1)"), null);
    assert.equal(RadarLogic.urlExternaSegura("data:text/html,<h1>x</h1>"), null);
    assert.equal(RadarLogic.urlExternaSegura(""), null);
});

test("montarResumoBusca resume paginas, analisados e descartados pelo filtro", () => {
    const resumo = RadarLogic.montarResumoBusca({
        paginaAtual: 2,
        maxPaginas: 3,
        totalAnalisados: 40,
        totalQualificados: 14,
        fechadosIgnorados: 3,
        comSiteProprioIgnorados: 23
    }, 10);

    assert.match(resumo, /10 exibidos/);
    assert.match(resumo, /14 sem site/);
    assert.match(resumo, /40 analisados/);
    assert.match(resumo, /Página 2\/3/);
    assert.match(resumo, /3 fechados ignorados/);
});
