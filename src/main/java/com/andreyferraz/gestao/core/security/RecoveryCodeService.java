package com.andreyferraz.gestao.core.security;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class RecoveryCodeService {

	private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
	private static final int CODE_COUNT = 8;

	private final JdbcTemplate jdbcTemplate;
	private final PasswordEncoder passwordEncoder;
	private final SecureRandom secureRandom = new SecureRandom();

	@Transactional
	public List<String> regenerarCodigos(UUID usuarioId) {
		jdbcTemplate.update("DELETE FROM usuario_recovery_code WHERE usuario_id = ?", usuarioId.toString());

		List<String> plaintextCodes = new ArrayList<>(CODE_COUNT);
		String now = Instant.now().toString();
		for (int i = 0; i < CODE_COUNT; i++) {
			String raw = gerarCodigoFormatado();
			String normalized = normalizar(raw);
			String hash = passwordEncoder.encode(normalized);
			jdbcTemplate.update("""
					INSERT INTO usuario_recovery_code (id, usuario_id, code_hash, used_at, created_at)
					VALUES (?, ?, ?, NULL, ?)
					""",
					UUID.randomUUID().toString(),
					usuarioId.toString(),
					hash,
					now);
			plaintextCodes.add(raw);
		}
		return plaintextCodes;
	}

	@Transactional
	public boolean consumirCodigo(UUID usuarioId, String rawInput) {
		String normalized = normalizar(rawInput);
		if (normalized.length() < 8) {
			return false;
		}

		List<StoredCode> ativos = jdbcTemplate.query("""
				SELECT id, code_hash
				FROM usuario_recovery_code
				WHERE usuario_id = ? AND used_at IS NULL
				""",
				(rs, rowNum) -> new StoredCode(rs.getString("id"), rs.getString("code_hash")),
				usuarioId.toString());

		for (StoredCode candidate : ativos) {
			if (passwordEncoder.matches(normalized, candidate.hash())) {
				int updated = jdbcTemplate.update("""
						UPDATE usuario_recovery_code
						SET used_at = ?
						WHERE id = ? AND used_at IS NULL
						""",
						Instant.now().toString(),
						candidate.id());
				return updated == 1;
			}
		}
		return false;
	}

	@Transactional(readOnly = true)
	public long contarRestantes(UUID usuarioId) {
		Long count = jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM usuario_recovery_code WHERE usuario_id = ? AND used_at IS NULL",
				Long.class,
				usuarioId.toString());
		return count != null ? count : 0L;
	}

	private String gerarCodigoFormatado() {
		StringBuilder sb = new StringBuilder(14);
		for (int i = 0; i < 12; i++) {
			if (i > 0 && i % 4 == 0) {
				sb.append('-');
			}
			sb.append(ALPHABET.charAt(secureRandom.nextInt(ALPHABET.length())));
		}
		return sb.toString();
	}

	private String normalizar(String input) {
		if (input == null) {
			return "";
		}
		return input.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
	}

	private record StoredCode(String id, String hash) {
	}
}
