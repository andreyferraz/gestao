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
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@RequiredArgsConstructor
public class SecurityAndAuditSchemaInitializer implements ApplicationRunner {

	private final JdbcTemplate jdbcTemplate;

	@Override
	public void run(ApplicationArguments args) {
		ensureSchema();
	}

	public void ensureSchema() {
		if (!isSqlite()) {
			return;
		}

		ensureUsuarios2faColumns();
		ensureChamadoHistoryColumns();
		ensureSecurityAndAuditTables();
	}

	private void ensureUsuarios2faColumns() {
		if (!hasColumn("usuarios", "totp_secret")) {
			jdbcTemplate.execute("ALTER TABLE usuarios ADD COLUMN totp_secret TEXT");
		}
		if (!hasColumn("usuarios", "totp_enabled")) {
			jdbcTemplate.execute(
					"ALTER TABLE usuarios ADD COLUMN totp_enabled INTEGER NOT NULL DEFAULT 0");
		}
		if (!hasColumn("usuarios", "last_totp_step")) {
			jdbcTemplate.execute("ALTER TABLE usuarios ADD COLUMN last_totp_step INTEGER");
		}
	}

	private void ensureChamadoHistoryColumns() {
		if (!hasColumn("chamado", "created_at")) {
			jdbcTemplate.execute("ALTER TABLE chamado ADD COLUMN created_at TEXT");
		}
		if (!hasColumn("chamado", "resolved_at")) {
			jdbcTemplate.execute("ALTER TABLE chamado ADD COLUMN resolved_at TEXT");
		}
		jdbcTemplate.execute("""
				UPDATE chamado
				SET created_at = STRFTIME('%Y-%m-%dT%H:%M:%fZ', 'now')
				WHERE created_at IS NULL OR trim(created_at) = ''
				""");
	}

	private void ensureSecurityAndAuditTables() {
		jdbcTemplate.execute("""
				CREATE TABLE IF NOT EXISTS usuario_recovery_code (
					id TEXT PRIMARY KEY,
					usuario_id TEXT NOT NULL,
					code_hash TEXT NOT NULL,
					used_at TEXT,
					created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
					FOREIGN KEY (usuario_id) REFERENCES usuarios(id)
				)
				""");
		jdbcTemplate.execute("""
				CREATE TABLE IF NOT EXISTS api_token (
					id TEXT PRIMARY KEY,
					nome TEXT NOT NULL,
					escopo TEXT NOT NULL,
					token_prefix TEXT NOT NULL,
					token_hash TEXT NOT NULL UNIQUE,
					ativo INTEGER NOT NULL DEFAULT 1 CHECK (ativo IN (0, 1)),
					created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP,
					last_used_at TEXT,
					revoked_at TEXT
				)
				""");
		jdbcTemplate.execute("""
				CREATE TABLE IF NOT EXISTS auditoria (
					id TEXT PRIMARY KEY,
					evento TEXT NOT NULL,
					usuario TEXT,
					alvo_tipo TEXT,
					alvo_id TEXT,
					ip_origem TEXT,
					detalhes TEXT,
					created_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
				)
				""");
	}

	private boolean hasColumn(String table, String columnName) {
		return jdbcTemplate.queryForList("PRAGMA table_info(" + table + ")").stream()
				.map(column -> String.valueOf(column.get("name")))
				.anyMatch(columnName::equalsIgnoreCase);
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
