package com.andreyferraz.gestao.module.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

class AuditServiceTest {

	private SingleConnectionDataSource dataSource;
	private JdbcTemplate jdbcTemplate;
	private AuditService auditService;

	@BeforeEach
	void setUp() {
		dataSource = new SingleConnectionDataSource(
				"jdbc:h2:mem:audit-" + UUID.randomUUID() + ";DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE",
				true);
		jdbcTemplate = new JdbcTemplate(dataSource);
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
		auditService = new AuditService(jdbcTemplate);
	}

	@AfterEach
	void tearDown() {
		dataSource.destroy();
	}

	@Test
	void registrarEListarRecentes_deveOrdenarMaisRecentePrimeiroELimitarTamanhoDetalhes() {
		auditService.registrar("LOGIN_SUCESSO", "admin", "USUARIO", "u1", "127.0.0.1", "ok");
		String longo = "x".repeat(400);
		auditService.registrar("CLIENTE_SEGREDO_REVELADO", "admin", "CLIENTE", "c1", "10.0.0.1", longo);

		List<AuditEvent> eventos = auditService.listarRecentes(10);

		assertThat(eventos).hasSize(2);
		assertThat(eventos.get(0).evento()).isEqualTo("CLIENTE_SEGREDO_REVELADO");
		assertThat(eventos.get(0).alvoId()).isEqualTo("c1");
		assertThat(eventos.get(0).detalhes().length()).isLessThanOrEqualTo(300);
		assertThat(eventos.get(1).evento()).isEqualTo("LOGIN_SUCESSO");
	}
}
