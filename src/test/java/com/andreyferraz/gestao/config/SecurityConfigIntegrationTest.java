package com.andreyferraz.gestao.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.andreyferraz.gestao.core.security.LoginRateLimiter;
import com.andreyferraz.gestao.core.security.ProjetoApiTokenService;
import com.andreyferraz.gestao.core.security.TotpService;
import com.andreyferraz.gestao.module.usuario.Usuario2faService;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityConfigIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ProjetoApiTokenService projetoApiTokenService;

	@Autowired
	private Usuario2faService usuario2faService;

	@Autowired
	private TotpService totpService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private LoginRateLimiter loginRateLimiter;

	@AfterEach
	void resetAdmin2faAndRateLimit() {
		jdbcTemplate.update(
				"UPDATE usuarios SET totp_enabled = 0, totp_secret = NULL, last_totp_step = NULL WHERE username = 'admin'");
		loginRateLimiter.recordSuccess("127.0.0.1");
		loginRateLimiter.recordSuccess("127.0.0.1:admin");
		loginRateLimiter.recordSuccess("2fa:127.0.0.1:admin");
	}

	@Test
	void rotasPrivadas_devemNegarRoleUserEExigirRoleAdminComHeadersDeSeguranca() throws Exception {
		for (String rota : List.of("/clientes/dashboard", "/vendedores/dashboard", "/leads",
				"/chamados", "/resumo", "/radar/status", "/auditoria", "/dashboard")) {
			mockMvc.perform(get(rota).with(user("normal").roles("USER")))
					.andExpect(status().isForbidden());
		}

		mockMvc.perform(get("/radar/status").with(user("admin").roles("ADMIN")))
				.andExpect(status().isOk())
				.andExpect(header().string("Cache-Control", "no-store, max-age=0"));

		mockMvc.perform(get("/clientes/dashboard").with(user("admin").roles("ADMIN")))
				.andExpect(status().isOk())
				.andExpect(header().string("X-Frame-Options", "DENY"))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
				.andExpect(header().string("Cross-Origin-Resource-Policy", "same-origin"))
				.andExpect(header().string("Cross-Origin-Opener-Policy", "same-origin-allow-popups"))
				.andExpect(header().string("Cache-Control", "no-store, max-age=0"))
				.andExpect(header().exists("Content-Security-Policy"));
	}

	@Test
	void httpBasic_naoDeveMaisAutenticarEmNenhumaRota() throws Exception {
		mockMvc.perform(get("/dashboard")
						.accept(MediaType.TEXT_HTML)
						.with(httpBasic("admin", "test-admin-password")))
				.andExpect(status().isFound())
				.andExpect(redirectedUrl("/login"));

		mockMvc.perform(get("/clientes/dashboard")
						.with(httpBasic("admin", "test-admin-password")))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(post("/api/projetos")
						.with(httpBasic("admin", "test-admin-password"))
						.with(csrf()))
				.andExpect(status().isUnauthorized())
				.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer realm=\"gestao\""));
	}

	@Test
	void bearerToken_devePermitirEscritaApenasEmApiProjetosEBloquearRotasDeClientes() throws Exception {
		ProjetoApiTokenService.CreatedApiToken token =
				projetoApiTokenService.criarToken("Teste Escopo", "admin", "127.0.0.1");

		// Token de projetos NÃO pode acessar clientes nem auditoria
		mockMvc.perform(get("/clientes/dashboard")
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + token.rawToken()))
				.andExpect(status().isUnauthorized());

		// Token inválido em POST /api/projetos retorna 401 Bearer
		mockMvc.perform(post("/api/projetos")
						.header(HttpHeaders.AUTHORIZATION, "Bearer token-invalido"))
				.andExpect(status().isUnauthorized())
				.andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer realm=\"gestao\""));

		// Token válido em POST /api/projetos sem CSRF passa autenticação (400 só pela validação do body)
		MockMultipartFile vazio = new MockMultipartFile("imagem", new byte[0]);
		mockMvc.perform(multipart("/api/projetos")
						.file(vazio)
						.header(HttpHeaders.AUTHORIZATION, "Bearer " + token.rawToken()))
				.andExpect(status().isBadRequest());
	}

	@Test
	void fetchMetadataCrossSite_deveBloquearMutacaoPrivadaEPermitirLeituraPublicaProjetos() throws Exception {
		mockMvc.perform(get("/api/projetos")
						.header("Sec-Fetch-Site", "cross-site")
						.header("Sec-Fetch-Mode", "cors")
						.header("Sec-Fetch-Dest", "empty"))
				.andExpect(status().isOk());

		mockMvc.perform(get("/clientes/dashboard")
						.with(user("admin").roles("ADMIN"))
						.header("Sec-Fetch-Site", "cross-site")
						.header("Sec-Fetch-Mode", "cors")
						.header("Sec-Fetch-Dest", "empty"))
				.andExpect(status().isForbidden());
	}

	@Test
	void imagemPublicaProjetos_deveUsarCorpCrossOrigin() throws Exception {
		mockMvc.perform(get("/api/projetos/imagens/" + UUID.randomUUID() + ".webp"))
				.andExpect(status().isNotFound())
				.andExpect(header().string("Cross-Origin-Resource-Policy", "cross-origin"));
	}

	@Test
	void fluxo2fa_deveRestringirSessaoPreAuthEConcederAdminAposCodigoValido() throws Exception {
		// Ativa 2FA para o usuário admin
		Usuario2faService.TotpSetupResponse setup = usuario2faService.iniciarSetup("admin");
		long currentStep = Math.floorDiv(Instant.now().getEpochSecond(), 30L);
		String validCode = totpService.generateCode(setup.secret(), currentStep);
		List<String> recoveryCodes = usuario2faService.confirmarAtivacao("admin", setup.secret(), validCode, "127.0.0.1");
		assertThat(recoveryCodes).hasSize(8);

		// Passo 1: login com senha redireciona para /login/2fa
		MvcResult loginResult = mockMvc.perform(post("/login")
						.param("username", "admin")
						.param("password", "test-admin-password")
						.with(csrf()))
				.andExpect(status().isFound())
				.andExpect(redirectedUrl("/login/2fa"))
				.andReturn();

		MockHttpSession preAuthSession = (MockHttpSession) loginResult.getRequest().getSession(false);
		assertThat(preAuthSession).isNotNull();

		// Sessão pre-auth NÃO pode acessar /clientes/dashboard
		mockMvc.perform(get("/clientes/dashboard").session(preAuthSession))
				.andExpect(status().isForbidden());

		// Passo 2: envia código de recuperação (step atual já usado na ativação)
		MvcResult verifyResult = mockMvc.perform(post("/login/2fa")
						.session(preAuthSession)
						.param("code", recoveryCodes.get(0))
						.with(csrf()))
				.andExpect(status().isFound())
				.andExpect(redirectedUrl("/painel/resumo"))
				.andReturn();

		MockHttpSession adminSession = (MockHttpSession) verifyResult.getRequest().getSession(false);
		mockMvc.perform(get("/auditoria").session(adminSession))
				.andExpect(status().isOk());
	}

	@Test
	void rateLimit_deveBloquearLoginAposCincoTentativasInvalidas() throws Exception {
		for (int i = 0; i < 4; i++) {
			mockMvc.perform(post("/login")
							.param("username", "admin")
							.param("password", "errada")
							.with(csrf()))
					.andExpect(status().isFound())
					.andExpect(redirectedUrl("/login?error"));
		}

		mockMvc.perform(post("/login")
						.param("username", "admin")
						.param("password", "errada")
						.with(csrf()))
				.andExpect(status().isFound())
				.andExpect(redirectedUrl("/login?locked"));
	}
}
