package com.andreyferraz.gestao.module.radar;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import com.andreyferraz.gestao.config.SecurityConfig;
import com.andreyferraz.gestao.core.exception.GlobalExceptionHandler;
import com.andreyferraz.gestao.module.lead.Lead;
import com.andreyferraz.gestao.module.usuario.UsuarioRepository;

@WebMvcTest(RadarController.class)
@AutoConfigureMockMvc
@Import({ GlobalExceptionHandler.class, SecurityConfig.class })
class RadarControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private RadarService radarService;

	@MockitoBean
	private UsuarioRepository usuarioRepository;

	@Test
	void status_deveExigirAdminERetornarNoStore() throws Exception {
		when(radarService.obterStatus()).thenReturn(
				new RadarDtos.RadarStatusResponse("2026-12", 10, 900, 890, 1, false, false, true, 2));

		mockMvc.perform(get("/radar/status").with(user("normal").roles("USER")))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/radar/status").with(user("admin").roles("ADMIN")))
				.andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", "no-store, max-age=0"))
				.andExpect(jsonPath("$.usadas").value(10))
				.andExpect(jsonPath("$.limite").value(900))
				.andExpect(jsonPath("$.descartadosCount").value(2));
	}

	@Test
	void buscar_comPayloadInvalidoOuSemCsrfOuCotaExcedida_deveRetornarStatusAdequado() throws Exception {
		mockMvc.perform(post("/radar/buscar")
						.with(user("admin").roles("ADMIN"))
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"nicho\":\"Dentista\",\"cidade\":\"Curitiba\",\"pagina\":1}"))
				.andExpect(status().isForbidden());

		mockMvc.perform(post("/radar/buscar")
						.with(user("admin").roles("ADMIN"))
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"nicho\":\"\",\"cidade\":\"Curitiba\",\"pagina\":4}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400));

		when(radarService.buscar(any(), eq("admin"), any()))
				.thenThrow(new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Limite mensal atingido."));

		mockMvc.perform(post("/radar/buscar")
						.with(user("admin").roles("ADMIN"))
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"nicho\":\"Dentista\",\"cidade\":\"Curitiba\",\"pagina\":1}"))
				.andExpect(status().isTooManyRequests())
				.andExpect(jsonPath("$.status").value(429))
				.andExpect(jsonPath("$.message").value("Limite mensal atingido."));
	}

	@Test
	void importarEDescartarELimpar_devemRetornarRespostasValidas() throws Exception {
		UUID leadId = UUID.randomUUID();
		Lead lead = new Lead(leadId, "Clínica X", "(41) 99999-0000",
				BigDecimal.ZERO, BigDecimal.ZERO, "obs", "EM_NEGOCIACAO", "2026-12-28T15:00:00Z", null);
		var statusResp = new RadarDtos.RadarStatusResponse("2026-12", 1, 900, 899, 0, false, false, true, 0);

		when(radarService.importarParaLead(any(), eq("admin"), any()))
				.thenReturn(new RadarDtos.RadarImportarResponse(lead, statusResp));

		mockMvc.perform(post("/radar/importar")
						.with(user("admin").roles("ADMIN"))
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "placeId": "ChIJ123",
								  "nome": "Clínica X",
								  "telefone": "(41) 99999-0000",
								  "orcamentoDesenvolvimento": 0,
								  "orcamentoManutencaoHospedagem": 0,
								  "observacoes": "obs",
								  "nivelFechamento": "EM_NEGOCIACAO"
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.lead.id").value(leadId.toString()));

		when(radarService.descartar(eq("ChIJ456"), eq("admin"), any()))
				.thenReturn(new RadarDtos.RadarDescarteResponse(1L, 0));

		mockMvc.perform(post("/radar/descartar")
						.with(user("admin").roles("ADMIN"))
						.with(csrf())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"placeId\":\"ChIJ456\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.descartadosCount").value(1));

		when(radarService.desfazerDescarte(eq("ChIJ456"), eq("admin"), any()))
				.thenReturn(new RadarDtos.RadarDescarteResponse(0L, 1));

		mockMvc.perform(delete("/radar/descartados/{placeId}", "ChIJ456")
						.with(user("admin").roles("ADMIN"))
						.with(csrf()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.removidos").value(1));

		when(radarService.limparDescartados(eq("admin"), any()))
				.thenReturn(new RadarDtos.RadarDescarteResponse(0L, 3));

		mockMvc.perform(delete("/radar/descartados")
						.with(user("admin").roles("ADMIN"))
						.with(csrf()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.removidos").value(3));
	}
}
