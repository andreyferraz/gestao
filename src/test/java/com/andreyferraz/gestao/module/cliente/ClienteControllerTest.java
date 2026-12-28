package com.andreyferraz.gestao.module.cliente;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.andreyferraz.gestao.config.SecurityConfig;
import com.andreyferraz.gestao.core.exception.GlobalExceptionHandler;
import com.andreyferraz.gestao.module.usuario.UsuarioRepository;

@WebMvcTest(ClienteController.class)
@AutoConfigureMockMvc
@Import({ GlobalExceptionHandler.class, SecurityConfig.class })
class ClienteControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private ClienteService clienteService;

	@MockitoBean
	private UsuarioRepository usuarioRepository;

	@Test
	void dashboardEDetalhe_naoDevemExporInformacoesUteisEmAberto() throws Exception {
		UUID id = UUID.randomUUID();
		when(clienteService.listarResumoDashboard()).thenReturn(List.of(
				new ClienteDashboardDto(id, "Orion", "(11) 99999-9999", "orion.com.br",
						LocalDate.of(2027, 1, 1), true, "São Paulo", null, null, true, 250.0)));
		when(clienteService.buscarResponsePorId(id)).thenReturn(
				new ClienteResponse(id, "Orion", "(11) 99999-9999", "orion.com.br",
						LocalDate.of(2027, 1, 1), true, new BigDecimal("250.00"), 1, null, null,
						"2026-07-01T10:00:00Z", "São Paulo"));

		String dashJson = mockMvc.perform(get("/clientes/dashboard").with(user("admin").roles("ADMIN")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].possuiInformacoesUteis").value(true))
				.andReturn().getResponse().getContentAsString();
		assertThat(dashJson).doesNotContain("\"informacoesUteis\"");

		String detalheJson = mockMvc.perform(get("/clientes/{id}", id).with(user("admin").roles("ADMIN")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.possuiInformacoesUteis").value(true))
				.andReturn().getResponse().getContentAsString();
		assertThat(detalheJson).doesNotContain("\"informacoesUteis\"");
	}

	@Test
	void revelarInformacoesUteis_deveRetornarSobDemandaComNoStore() throws Exception {
		UUID id = UUID.randomUUID();
		when(clienteService.revelarInformacoesUteis(eq(id), eq("admin"), any()))
				.thenReturn("ssh root@orion");

		mockMvc.perform(get("/clientes/{id}/informacoes-uteis", id).with(user("admin").roles("ADMIN")))
				.andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", "no-store, max-age=0"))
				.andExpect(jsonPath("$.informacoesUteis").value("ssh root@orion"));

		verify(clienteService).revelarInformacoesUteis(eq(id), eq("admin"), any());
	}

	@Test
	void criar_comPayloadInvalidoDeveRetornar400PorBeanValidation() throws Exception {
		mockMvc.perform(post("/clientes")
						.with(user("admin").roles("ADMIN"))
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"nome\":\"   \",\"valorMensal\":-10}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400));
	}
}
