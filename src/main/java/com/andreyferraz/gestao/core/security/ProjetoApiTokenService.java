package com.andreyferraz.gestao.core.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.andreyferraz.gestao.module.auditoria.AuditService;

@Service
public class ProjetoApiTokenService {

	public static final String SCOPE_PROJETOS_WRITE = "PROJETOS_WRITE";
	private static final String TOKEN_PREFIX = "gestao_proj_";

	private final JdbcTemplate jdbcTemplate;
	private final AuditService auditService;
	private final String bootstrapHash;
	private final SecureRandom secureRandom = new SecureRandom();

	public ProjetoApiTokenService(
			JdbcTemplate jdbcTemplate,
			AuditService auditService,
			@Value("${app.security.projetos-token.bootstrap-hash:}") String bootstrapHash) {
		this.jdbcTemplate = jdbcTemplate;
		this.auditService = auditService;
		this.bootstrapHash = bootstrapHash == null ? "" : bootstrapHash.trim().toLowerCase();
	}

	@Transactional
	public CreatedApiToken criarToken(String nome, String usuario, String ipOrigem) {
		if (nome == null || nome.isBlank()) {
			throw new IllegalArgumentException("O nome do token é obrigatório.");
		}
		String nomeLimpo = nome.trim();
		byte[] randomBytes = new byte[32];
		secureRandom.nextBytes(randomBytes);
		String rawToken = TOKEN_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
		String prefix = rawToken.substring(0, Math.min(18, rawToken.length()));
		String hash = sha256Hex(rawToken);
		UUID id = UUID.randomUUID();
		String createdAt = Instant.now().toString();

		jdbcTemplate.update("""
				INSERT INTO api_token (id, nome, escopo, token_prefix, token_hash, ativo, created_at)
				VALUES (?, ?, ?, ?, ?, 1, ?)
				""",
				id.toString(),
				nomeLimpo,
				SCOPE_PROJETOS_WRITE,
				prefix,
				hash,
				createdAt);

		auditService.registrar("API_TOKEN_CRIADO", usuario, "API_TOKEN", id.toString(), ipOrigem, "Token criado: " + nomeLimpo);
		return new CreatedApiToken(id, nomeLimpo, prefix, rawToken, createdAt);
	}

	@Transactional
	public boolean validarBearerToken(String rawToken) {
		if (rawToken == null || rawToken.isBlank()) {
			return false;
		}
		String candidateHash = sha256Hex(rawToken.trim());
		byte[] candidateBytes = candidateHash.getBytes(StandardCharsets.UTF_8);

		if (!bootstrapHash.isBlank()
				&& MessageDigest.isEqual(candidateBytes, bootstrapHash.getBytes(StandardCharsets.UTF_8))) {
			return true;
		}

		List<StoredToken> ativos = jdbcTemplate.query("""
				SELECT id, token_hash
				FROM api_token
				WHERE escopo = ? AND ativo = 1 AND revoked_at IS NULL
				""",
				(rs, rowNum) -> new StoredToken(rs.getString("id"), rs.getString("token_hash")),
				SCOPE_PROJETOS_WRITE);

		for (StoredToken token : ativos) {
			if (token.hash() != null
					&& MessageDigest.isEqual(candidateBytes, token.hash().toLowerCase().getBytes(StandardCharsets.UTF_8))) {
				jdbcTemplate.update(
						"UPDATE api_token SET last_used_at = ? WHERE id = ?",
						Instant.now().toString(),
						token.id());
				return true;
			}
		}
		return false;
	}

	@Transactional(readOnly = true)
	public List<ApiTokenSummary> listarTokens() {
		return jdbcTemplate.query("""
				SELECT id, nome, escopo, token_prefix, ativo, created_at, last_used_at, revoked_at
				FROM api_token
				ORDER BY created_at DESC, id DESC
				""",
				(rs, rowNum) -> new ApiTokenSummary(
						UUID.fromString(rs.getString("id")),
						rs.getString("nome"),
						rs.getString("escopo"),
						rs.getString("token_prefix"),
						rs.getInt("ativo") == 1,
						rs.getString("created_at"),
						rs.getString("last_used_at"),
						rs.getString("revoked_at")));
	}

	@Transactional
	public void revogarToken(UUID id, String usuario, String ipOrigem) {
		int updated = jdbcTemplate.update(
				"UPDATE api_token SET ativo = 0, revoked_at = ? WHERE id = ? AND ativo = 1",
				Instant.now().toString(),
				id.toString());
		if (updated == 0) {
			throw new NoSuchElementException("API token não encontrado ou já revogado.");
		}
		auditService.registrar("API_TOKEN_REVOGADO", usuario, "API_TOKEN", id.toString(), ipOrigem, "Token revogado");
	}

	public static String sha256Hex(String value) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 indisponível.", ex);
		}
	}

	private record StoredToken(String id, String hash) {
	}

	public record CreatedApiToken(
			UUID id,
			String nome,
			String prefix,
			String rawToken,
			String createdAt) {
	}

	public record ApiTokenSummary(
			UUID id,
			String nome,
			String escopo,
			String prefix,
			boolean ativo,
			String createdAt,
			String lastUsedAt,
			String revokedAt) {
	}
}
