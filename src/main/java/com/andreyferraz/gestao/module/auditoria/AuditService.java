package com.andreyferraz.gestao.module.auditoria;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuditService {

	private static final int MAX_DETALHES_LENGTH = 300;
	private static final int MAX_LIMIT = 200;

	private final JdbcTemplate jdbcTemplate;

	public void registrar(
			String evento,
			String usuario,
			String alvoTipo,
			String alvoId,
			String ipOrigem,
			String detalhes) {
		if (evento == null || evento.isBlank()) {
			return;
		}
		jdbcTemplate.update("""
				INSERT INTO auditoria (id, evento, usuario, alvo_tipo, alvo_id, ip_origem, detalhes, created_at)
				VALUES (?, ?, ?, ?, ?, ?, ?, ?)
				""",
				UUID.randomUUID().toString(),
				sanitizar(evento, 80),
				sanitizar(usuario, 120),
				sanitizar(alvoTipo, 60),
				sanitizar(alvoId, 120),
				sanitizar(ipOrigem, 64),
				sanitizar(detalhes, MAX_DETALHES_LENGTH),
				Instant.now().toString());
	}

	public List<AuditEvent> listarRecentes(int limit) {
		int clamped = Math.max(1, Math.min(limit, MAX_LIMIT));
		return jdbcTemplate.query("""
				SELECT id, evento, usuario, alvo_tipo, alvo_id, ip_origem, detalhes, created_at
				FROM auditoria
				ORDER BY created_at DESC, id DESC
				LIMIT ?
				""",
				(rs, rowNum) -> new AuditEvent(
						UUID.fromString(rs.getString("id")),
						rs.getString("evento"),
						rs.getString("usuario"),
						rs.getString("alvo_tipo"),
						rs.getString("alvo_id"),
						rs.getString("ip_origem"),
						rs.getString("detalhes"),
						rs.getString("created_at")),
				clamped);
	}

	private String sanitizar(String valor, int maxLength) {
		if (valor == null) {
			return null;
		}
		String limpo = valor.replace('\r', ' ').replace('\n', ' ').trim();
		if (limpo.length() > maxLength) {
			return limpo.substring(0, maxLength);
		}
		return limpo;
	}
}
