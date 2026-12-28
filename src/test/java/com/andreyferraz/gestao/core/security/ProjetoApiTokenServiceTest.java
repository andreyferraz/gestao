package com.andreyferraz.gestao.core.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import com.andreyferraz.gestao.module.auditoria.AuditService;

class ProjetoApiTokenServiceTest {

	private SingleConnectionDataSource dataSource;
	private JdbcTemplate jdbcTemplate;
	private ProjetoApiTokenService service;

	@BeforeEach
	void setUp() {
		dataSource = new SingleConnectionDataSource(
				"jdbc:h2:mem:tokens-" + UUID.randomUUID() + ";DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE",
				true);
		jdbcTemplate = new JdbcTemplate(dataSource);
		jdbcTemplate.execute("""
				CREATE TABLE api_token (
					id TEXT PRIMARY KEY,
					nome TEXT NOT NULL,
					escopo TEXT NOT NULL,
					token_prefix TEXT NOT NULL,
					token_hash TEXT NOT NULL UNIQUE,
					ativo INTEGER NOT NULL DEFAULT 1,
					created_at TEXT NOT NULL,
					last_used_at TEXT,
					revoked_at TEXT
				)
				""");
		jdbcTemplate.execute("""
				CREATE TABLE auditoria (
					id TEXT PRIMARY KEY,
					evento TEXT NOT NULL,
					usuario TEXT,
					alvo_tipo TEXT,
					alvo_id TEXT,
					ip_origem TEXT,
					detalhes TEXT,
					created_at TEXT NOT NULL
				)
				""");
		service = new ProjetoApiTokenService(jdbcTemplate, new AuditService(jdbcTemplate), "");
	}

	@AfterEach
	void tearDown() {
		dataSource.destroy();
	}

	@Test
	void criarValidarERevogarToken_deveArmazenarApenasHashEInvalidarAposRevogacao() {
		ProjetoApiTokenService.CreatedApiToken criado = service.criarToken("Deploy Portfolio", "admin", "127.0.0.1");

		assertThat(criado.rawToken()).startsWith("gestao_proj_");
		assertThat(service.validarBearerToken(criado.rawToken())).isTrue();
		assertThat(service.validarBearerToken("gestao_proj_invalido")).isFalse();

		String storedHash = jdbcTemplate.queryForObject(
				"SELECT token_hash FROM api_token WHERE id = ?",
				String.class,
				criado.id().toString());
		assertThat(storedHash).isNotEqualTo(criado.rawToken()).hasSize(64);

		service.revogarToken(criado.id(), "admin", "127.0.0.1");
		assertThat(service.validarBearerToken(criado.rawToken())).isFalse();
	}
}
