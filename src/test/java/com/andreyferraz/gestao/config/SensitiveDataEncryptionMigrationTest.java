package com.andreyferraz.gestao.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import com.andreyferraz.gestao.core.security.AesGcmFieldEncryptor;

class SensitiveDataEncryptionMigrationTest {

	private static final String VALID_KEY = Base64.getEncoder()
			.encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

	@TempDir
	Path tempDir;

	private Path dbPath;
	private SingleConnectionDataSource dataSource;
	private JdbcTemplate jdbcTemplate;
	private TransactionTemplate transactionTemplate;
	private AesGcmFieldEncryptor encryptor;

	@BeforeEach
	void setUp() {
		dbPath = tempDir.resolve("gestao.db");
		dataSource = new SingleConnectionDataSource("jdbc:sqlite:" + dbPath, true);
		jdbcTemplate = new JdbcTemplate(dataSource);
		transactionTemplate = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
		encryptor = new AesGcmFieldEncryptor(VALID_KEY, true);

		jdbcTemplate.execute("""
				CREATE TABLE cliente (
					id TEXT PRIMARY KEY,
					nome TEXT NOT NULL,
					informacoes_uteis TEXT
				)
				""");
	}

	@AfterEach
	void tearDown() {
		dataSource.destroy();
	}

	@Test
	void migrarInformacoesUteis_deveCriarBackupCriptografarESerIdempotente() throws Exception {
		String idComSegredo = UUID.randomUUID().toString();
		String idJaCriptografado = UUID.randomUUID().toString();
		String idSemSegredo = UUID.randomUUID().toString();
		String cifraPrevia = encryptor.encrypt("ja seguro", "cliente:informacoes_uteis:" + idJaCriptografado);

		jdbcTemplate.update(
				"INSERT INTO cliente (id, nome, informacoes_uteis) VALUES (?, ?, ?)",
				idComSegredo, "Cliente A", "senha-banco: 123456");
		jdbcTemplate.update(
				"INSERT INTO cliente (id, nome, informacoes_uteis) VALUES (?, ?, ?)",
				idJaCriptografado, "Cliente B", cifraPrevia);
		jdbcTemplate.update(
				"INSERT INTO cliente (id, nome, informacoes_uteis) VALUES (?, ?, ?)",
				idSemSegredo, "Cliente C", null);

		SensitiveDataEncryptionMigration migration = new SensitiveDataEncryptionMigration(
				jdbcTemplate, transactionTemplate, encryptor);

		int migradosPrimeiraVez = migration.migrarInformacoesUteis();
		assertThat(migradosPrimeiraVez).isEqualTo(1);

		String armazenadoA = jdbcTemplate.queryForObject(
				"SELECT informacoes_uteis FROM cliente WHERE id = ?", String.class, idComSegredo);
		assertThat(armazenadoA).startsWith("enc:v1:");
		assertThat(armazenadoA).doesNotContain("123456");
		assertThat(encryptor.decrypt(armazenadoA, "cliente:informacoes_uteis:" + idComSegredo))
				.isEqualTo("senha-banco: 123456");

		String armazenadoB = jdbcTemplate.queryForObject(
				"SELECT informacoes_uteis FROM cliente WHERE id = ?", String.class, idJaCriptografado);
		assertThat(armazenadoB).isEqualTo(cifraPrevia);

		Path backupsDir = tempDir.resolve("backups");
		assertThat(Files.isDirectory(backupsDir)).isTrue();
		List<Path> backups;
		try (var stream = Files.list(backupsDir)) {
			backups = stream.toList();
		}
		assertThat(backups).hasSize(1);
		Set<PosixFilePermission> perms = Files.getPosixFilePermissions(backups.get(0));
		assertThat(perms).containsExactlyInAnyOrder(
				PosixFilePermission.OWNER_READ,
				PosixFilePermission.OWNER_WRITE);

		int migradosSegundaVez = migration.migrarInformacoesUteis();
		assertThat(migradosSegundaVez).isEqualTo(0);
	}
}
