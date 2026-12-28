package com.andreyferraz.gestao.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.andreyferraz.gestao.core.security.AesGcmFieldEncryptor;
import com.andreyferraz.gestao.module.auditoria.AuditService;

import lombok.extern.slf4j.Slf4j;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 50)
@Slf4j
public class SensitiveDataEncryptionMigration implements ApplicationRunner {

	private static final DateTimeFormatter BACKUP_FORMATTER =
			DateTimeFormatter.ofPattern("yyyyMMddHHmmss").withZone(ZoneOffset.UTC);
	private static final Set<PosixFilePermission> DIR_PERMISSIONS = Set.of(
			PosixFilePermission.OWNER_READ,
			PosixFilePermission.OWNER_WRITE,
			PosixFilePermission.OWNER_EXECUTE);
	private static final Set<PosixFilePermission> FILE_PERMISSIONS = Set.of(
			PosixFilePermission.OWNER_READ,
			PosixFilePermission.OWNER_WRITE);

	private final JdbcTemplate jdbcTemplate;
	private final TransactionTemplate transactionTemplate;
	private final AesGcmFieldEncryptor encryptor;
	private final AuditService auditService;

	@Autowired
	public SensitiveDataEncryptionMigration(
			JdbcTemplate jdbcTemplate,
			TransactionTemplate transactionTemplate,
			AesGcmFieldEncryptor encryptor,
			AuditService auditService) {
		this.jdbcTemplate = jdbcTemplate;
		this.transactionTemplate = transactionTemplate;
		this.encryptor = encryptor;
		this.auditService = auditService;
	}

	public SensitiveDataEncryptionMigration(
			JdbcTemplate jdbcTemplate,
			TransactionTemplate transactionTemplate,
			AesGcmFieldEncryptor encryptor) {
		this(jdbcTemplate, transactionTemplate, encryptor, null);
	}

	@Override
	public void run(ApplicationArguments args) {
		int migrados = migrarInformacoesUteis();
		if (migrados > 0) {
			log.info("Migração AES-256-GCM concluída: {} registro(s) de cliente criptografado(s).", migrados);
			if (auditService != null) {
				auditService.registrar(
						"MIGRACAO_CRIPTOGRAFIA",
						"system",
						"CLIENTE",
						null,
						null,
						migrados + " registro(s) criptografado(s) em AES-256-GCM");
			}
		}
	}

	public int migrarInformacoesUteis() {
		List<PlaintextRow> pendentes = jdbcTemplate.query("""
				SELECT id, informacoes_uteis
				FROM cliente
				WHERE informacoes_uteis IS NOT NULL
				  AND TRIM(informacoes_uteis) <> ''
				  AND informacoes_uteis NOT LIKE 'enc:v1:%'
				""",
				(rs, rowNum) -> new PlaintextRow(
						rs.getString("id"),
						rs.getString("informacoes_uteis")));

		if (pendentes.isEmpty()) {
			return 0;
		}

		if (!encryptor.isConfigured()) {
			throw new IllegalStateException(
					"Existem dados sensíveis em texto plano para migrar. Defina APP_ENCRYPTION_KEY antes de iniciar.");
		}

		criarBackupPrevioSeSqliteEmArquivo();

		Integer total = transactionTemplate.execute(status -> {
			int atualizados = 0;
			for (PlaintextRow row : pendentes) {
				String aad = aadClienteInformacoesUteis(row.id());
				String cifra = encryptor.encrypt(row.informacoesUteis(), aad);
				atualizados += jdbcTemplate.update(
						"UPDATE cliente SET informacoes_uteis = ? WHERE id = ?",
						cifra,
						row.id());
			}
			return atualizados;
		});

		return total != null ? total : 0;
	}

	public static String aadClienteInformacoesUteis(String clienteId) {
		return "cliente:informacoes_uteis:" + clienteId;
	}

	private void criarBackupPrevioSeSqliteEmArquivo() {
		Optional<Path> dbFileOpt = resolverArquivoSqlite();
		if (dbFileOpt.isEmpty()) {
			return;
		}
		Path dbFile = dbFileOpt.get();
		if (!Files.isRegularFile(dbFile)) {
			return;
		}

		Path parent = dbFile.toAbsolutePath().getParent();
		Path backupDir = parent != null ? parent.resolve("backups") : Paths.get("backups").toAbsolutePath();
		String timestamp = BACKUP_FORMATTER.format(Instant.now());
		Path backupFile = backupDir.resolve("gestao-pre-encryption-" + timestamp + ".db");

		try {
			Files.createDirectories(backupDir);
			aplicarPermissoesPosixSeSuportado(backupDir, DIR_PERMISSIONS);
			Files.copy(dbFile, backupFile, StandardCopyOption.REPLACE_EXISTING);
			aplicarPermissoesPosixSeSuportado(backupFile, FILE_PERMISSIONS);
			log.info("Backup pré-criptografia criado em {}", backupFile.getFileName());
		} catch (IOException ex) {
			throw new IllegalStateException(
					"Não foi possível criar o backup prévio do banco antes da migração de criptografia.", ex);
		}
	}

	private Optional<Path> resolverArquivoSqlite() {
		return Optional.ofNullable(jdbcTemplate.execute((ConnectionCallback<Path>) connection -> {
			try {
				String productName = connection.getMetaData().getDatabaseProductName();
				if (productName == null || !productName.toLowerCase(Locale.ROOT).contains("sqlite")) {
					return null;
				}
				String url = connection.getMetaData().getURL();
				if (url == null || !url.startsWith("jdbc:sqlite:")) {
					return null;
				}
				String rawPath = url.substring("jdbc:sqlite:".length());
				int queryIndex = rawPath.indexOf('?');
				if (queryIndex >= 0) {
					rawPath = rawPath.substring(0, queryIndex);
				}
				if (rawPath.isBlank() || ":memory:".equalsIgnoreCase(rawPath) || rawPath.startsWith("file::memory:")) {
					return null;
				}
				return Paths.get(rawPath).toAbsolutePath().normalize();
			} catch (SQLException ex) {
				return null;
			}
		}));
	}

	private void aplicarPermissoesPosixSeSuportado(Path path, Set<PosixFilePermission> permissions) {
		try {
			Files.setPosixFilePermissions(path, permissions);
		} catch (UnsupportedOperationException | IOException ignored) {
			// Sistemas de arquivo sem suporte POSIX (ex.: Windows) ignoram.
		}
	}

	private record PlaintextRow(String id, String informacoesUteis) {
	}
}
