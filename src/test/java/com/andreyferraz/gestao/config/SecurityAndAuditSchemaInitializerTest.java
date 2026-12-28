package com.andreyferraz.gestao.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

class SecurityAndAuditSchemaInitializerTest {

	@TempDir
	Path tempDir;

	private SingleConnectionDataSource dataSource;
	private JdbcTemplate jdbcTemplate;

	@BeforeEach
	void setUp() {
		dataSource = new SingleConnectionDataSource("jdbc:sqlite:" + tempDir.resolve("legacy.db"), true);
		jdbcTemplate = new JdbcTemplate(dataSource);
	}

	@AfterEach
	void tearDown() {
		dataSource.destroy();
	}

	@Test
	void sqliteLegado_deveAdicionarColunas2faChamadoETabelasDeSegurancaEIdempotencia() {
		jdbcTemplate.execute("""
				CREATE TABLE usuarios (
					id TEXT PRIMARY KEY,
					username TEXT NOT NULL UNIQUE,
					senha TEXT NOT NULL,
					ativo INTEGER NOT NULL DEFAULT 1 CHECK (ativo IN (0, 1)),
					role TEXT NOT NULL DEFAULT 'USER'
				)
				""");
		jdbcTemplate.execute("""
				CREATE TABLE chamado (
					id TEXT PRIMARY KEY,
					cliente_id TEXT NOT NULL,
					descricao_problema TEXT NOT NULL,
					status TEXT NOT NULL CHECK (status IN ('ABERTO', 'RESOLVIDO'))
				)
				""");
		jdbcTemplate.update(
				"INSERT INTO chamado (id, cliente_id, descricao_problema, status) VALUES (?, ?, ?, 'ABERTO')",
				UUID.randomUUID().toString(), UUID.randomUUID().toString(), "Erro no deploy");

		SecurityAndAuditSchemaInitializer initializer = new SecurityAndAuditSchemaInitializer(jdbcTemplate);
		initializer.ensureSchema();
		initializer.ensureSchema();

		List<String> usuariosCols = columnNames("usuarios");
		assertThat(usuariosCols).contains("totp_secret", "totp_enabled", "last_totp_step");

		List<String> chamadoCols = columnNames("chamado");
		assertThat(chamadoCols).contains("created_at", "resolved_at");

		String createdAt = jdbcTemplate.queryForObject("SELECT created_at FROM chamado", String.class);
		assertThat(createdAt).isNotBlank();

		assertThat(tableExists("usuario_recovery_code")).isTrue();
		assertThat(tableExists("api_token")).isTrue();
		assertThat(tableExists("auditoria")).isTrue();
	}

	private List<String> columnNames(String table) {
		return jdbcTemplate.queryForList("PRAGMA table_info(" + table + ")").stream()
				.map(row -> String.valueOf(row.get("name")))
				.toList();
	}

	private boolean tableExists(String table) {
		Integer count = jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = ?",
				Integer.class,
				table);
		return count != null && count > 0;
	}
}
