package com.andreyferraz.gestao.config;

import java.sql.SQLException;
import java.util.Locale;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 15)
@RequiredArgsConstructor
public class RadarSchemaInitializer implements ApplicationRunner {

	private final JdbcTemplate jdbcTemplate;

	@Override
	public void run(ApplicationArguments args) {
		ensureSchema();
	}

	public void ensureSchema() {
		if (!isSqlite()) {
			return;
		}

		jdbcTemplate.execute("""
				CREATE TABLE IF NOT EXISTS radar_uso_mensal (
					mes_ano TEXT PRIMARY KEY,
					requisicoes INTEGER NOT NULL DEFAULT 0 CHECK (requisicoes >= 0),
					updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
				)
				""");
		jdbcTemplate.execute("""
				CREATE TABLE IF NOT EXISTS radar_decisao (
					place_id TEXT PRIMARY KEY,
					status TEXT NOT NULL CHECK (status IN ('IMPORTADO', 'DESCARTADO')),
					lead_id TEXT,
					created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
					updated_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
					FOREIGN KEY (lead_id) REFERENCES lead(id) ON DELETE SET NULL
				)
				""");
		jdbcTemplate.execute("""
				CREATE INDEX IF NOT EXISTS idx_radar_decisao_status
				ON radar_decisao(status)
				""");
	}

	private boolean isSqlite() {
		return Boolean.TRUE.equals(jdbcTemplate.execute((ConnectionCallback<Boolean>) connection -> {
			try {
				String productName = connection.getMetaData().getDatabaseProductName();
				return productName != null && productName.toLowerCase(Locale.ROOT).contains("sqlite");
			} catch (SQLException ex) {
				return false;
			}
		}));
	}
}
