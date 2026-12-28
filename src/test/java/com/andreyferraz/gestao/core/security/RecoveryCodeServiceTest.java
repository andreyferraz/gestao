package com.andreyferraz.gestao.core.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class RecoveryCodeServiceTest {

	private SingleConnectionDataSource dataSource;
	private JdbcTemplate jdbcTemplate;
	private RecoveryCodeService service;
	private UUID usuarioId;

	@BeforeEach
	void setUp() {
		dataSource = new SingleConnectionDataSource(
				"jdbc:h2:mem:recovery-" + UUID.randomUUID() + ";DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE",
				true);
		jdbcTemplate = new JdbcTemplate(dataSource);
		jdbcTemplate.execute("""
				CREATE TABLE usuario_recovery_code (
					id TEXT PRIMARY KEY,
					usuario_id TEXT NOT NULL,
					code_hash TEXT NOT NULL,
					used_at TEXT,
					created_at TEXT NOT NULL
				)
				""");
		service = new RecoveryCodeService(jdbcTemplate, new BCryptPasswordEncoder(4));
		usuarioId = UUID.randomUUID();
	}

	@AfterEach
	void tearDown() {
		dataSource.destroy();
	}

	@Test
	void regenerarEConsumirCodigo_devePermitirUsoUnicoEArmazenarApenasHash() {
		List<String> codigos = service.regenerarCodigos(usuarioId);

		assertThat(codigos).hasSize(8);
		assertThat(service.contarRestantes(usuarioId)).isEqualTo(8);

		String primeiro = codigos.get(0);
		List<String> hashes = jdbcTemplate.queryForList(
				"SELECT code_hash FROM usuario_recovery_code WHERE usuario_id = ?",
				String.class,
				usuarioId.toString());
		assertThat(hashes).noneMatch(h -> h.contains(primeiro.replace("-", "")));

		// Aceita com ou sem hífens / minúsculas
		assertThat(service.consumirCodigo(usuarioId, primeiro.toLowerCase())).isTrue();
		assertThat(service.contarRestantes(usuarioId)).isEqualTo(7);

		// Reuso do mesmo código deve falhar
		assertThat(service.consumirCodigo(usuarioId, primeiro)).isFalse();
		assertThat(service.consumirCodigo(usuarioId, "INVALIDO-0000")).isFalse();
	}
}
