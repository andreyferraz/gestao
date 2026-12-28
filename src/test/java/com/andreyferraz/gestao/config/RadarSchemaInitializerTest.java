package com.andreyferraz.gestao.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

class RadarSchemaInitializerTest {

	@TempDir
	Path tempDir;

	private SingleConnectionDataSource dataSource;
	private JdbcTemplate jdbcTemplate;

	@BeforeEach
	void setUp() {
		dataSource = new SingleConnectionDataSource("jdbc:sqlite:" + tempDir.resolve("radar-legacy.db"), true);
		jdbcTemplate = new JdbcTemplate(dataSource);
	}

	@AfterEach
	void tearDown() {
		dataSource.destroy();
	}

	@Test
	void sqliteLegado_deveCriarTabelasEIndiceDoRadarDeFormaIdempotente() {
		jdbcTemplate.execute("""
				CREATE TABLE lead (
					id TEXT PRIMARY KEY,
					nome TEXT NOT NULL,
					telefone TEXT NOT NULL
				)
				""");

		RadarSchemaInitializer initializer = new RadarSchemaInitializer(jdbcTemplate);
		initializer.ensureSchema();
		initializer.ensureSchema();

		assertThat(objectExists("table", "radar_uso_mensal")).isTrue();
		assertThat(objectExists("table", "radar_decisao")).isTrue();
		assertThat(objectExists("index", "idx_radar_decisao_status")).isTrue();
	}

	private boolean objectExists(String type, String name) {
		Integer count = jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM sqlite_master WHERE type = ? AND name = ?",
				Integer.class,
				type,
				name);
		return count != null && count > 0;
	}
}
