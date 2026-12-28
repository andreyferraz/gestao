package com.andreyferraz.gestao.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class HomeControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void rotasLegadas_devemRedirecionarParaPainelResumo() throws Exception {
		for (String rota : List.of("/", "/home", "/dashboard")) {
			mockMvc.perform(get(rota).with(user("admin").roles("ADMIN")))
					.andExpect(status().isFound())
					.andExpect(redirectedUrl("/painel/resumo"));
		}
	}

	@Test
	void todasAsRotasDoPainel_devemRenderizarAtomicDesignSemCdnNemInlineHandlers() throws Exception {
		UUID clienteId = UUID.randomUUID();
		List<String> rotas = List.of(
				"/painel/resumo",
				"/painel/clientes",
				"/painel/clientes/novo",
				"/painel/clientes/" + clienteId,
				"/painel/clientes/" + clienteId + "/editar",
				"/painel/vendedores",
				"/painel/leads",
				"/painel/radar",
				"/painel/projetos",
				"/painel/chamados",
				"/painel/relatorios",
				"/painel/seguranca");

		for (String rota : rotas) {
			String html = mockMvc.perform(get(rota).with(user("admin").roles("ADMIN")))
					.andExpect(status().isOk())
					.andReturn()
					.getResponse()
					.getContentAsString();

			assertThat(html).as("Rota %s deve declarar color-scheme", rota)
					.contains("<meta name=\"color-scheme\" content=\"light dark\">")
					.contains("/js/core/theme-init.js")
					.contains("aria-current=\"page\"")
					.doesNotContain("cdn.jsdelivr.net")
					.doesNotContain("cdn.quilljs.com")
					.doesNotContain("onclick=")
					.doesNotContain("onsubmit=")
					.doesNotContain("style=");
		}
	}

	@Test
	void painelProjetos_deveCarregarQuillLocalComFallback() throws Exception {
		String html = mockMvc.perform(get("/painel/projetos").with(user("admin").roles("ADMIN")))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		assertThat(html)
				.contains("/vendor/quill/quill.snow.css")
				.contains("/vendor/quill/quill.js")
				.contains("id=\"projeto-editor-container\"")
				.contains("id=\"projeto-descricao\"")
				.contains("/js/projetos.js");
	}

	@Test
	void painelDetalheCliente_deveRenderizarSecretRevealBoxMascarado() throws Exception {
		UUID id = UUID.randomUUID();
		String html = mockMvc.perform(get("/painel/clientes/{id}", id).with(user("admin").roles("ADMIN")))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		assertThat(html)
				.contains("id=\"secret-toggle-btn\"")
				.contains("id=\"secret-value\"")
				.contains("AES-256-GCM")
				.contains("/vendor/jspdf/jspdf.umd.min.js");
	}

	@Test
	void painelRelatorios_naoDeveInformarSemBackend() throws Exception {
		String html = mockMvc.perform(get("/painel/relatorios").with(user("admin").roles("ADMIN")))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		assertThat(html)
				.doesNotContain("sem backend")
				.doesNotContain("Estáticos");
	}

	@Test
	void painelRadar_deveRenderizarEstruturaAcessivelEModalNativoDeImportacao() throws Exception {
		String html = mockMvc.perform(get("/painel/radar").with(user("admin").roles("ADMIN")))
				.andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();

		assertThat(html)
				.contains("id=\"radar-busca-form\"")
				.contains("id=\"radar-quota-progress\"")
				.contains("id=\"radar-import-dialog\"")
				.contains("closedby=\"any\"")
				.contains("aria-labelledby=\"radar-import-title\"")
				.contains("Dados fornecidos via Google Maps")
				.contains("/js/pages/radar-logic.js")
				.contains("/js/pages/radar-page.js")
				.doesNotContain("role=\"dialog\"")
				.doesNotContain("aria-modal");
	}

	@Test
	void setup2faObrigatorio_devePermitirPreAuthSetupEBloquearClientes() throws Exception {
		mockMvc.perform(get("/painel/seguranca/2fa-setup").with(user("admin").roles("PRE_AUTH_2FA_SETUP")))
				.andExpect(status().isOk());

		mockMvc.perform(get("/painel/clientes").with(user("admin").roles("PRE_AUTH_2FA_SETUP")))
				.andExpect(status().isForbidden());
	}
}
