package com.andreyferraz.gestao.core.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.Test;

class AesGcmFieldEncryptorTest {

	private static final String VALID_KEY = Base64.getEncoder()
			.encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));
	private static final String OTHER_KEY = Base64.getEncoder()
			.encodeToString("fedcba9876543210fedcba9876543210".getBytes(StandardCharsets.UTF_8));

	@Test
	void encryptEDecrypt_devePreservarTextoOriginalComIvUnico() {
		AesGcmFieldEncryptor encryptor = new AesGcmFieldEncryptor(VALID_KEY, true);
		String aad = "cliente:informacoes_uteis:123";
		String plaintext = "ssh root@servidor\nsenha: S3nh@F0rte!";

		String cifra1 = encryptor.encrypt(plaintext, aad);
		String cifra2 = encryptor.encrypt(plaintext, aad);

		assertThat(cifra1).startsWith("enc:v1:");
		assertThat(cifra1).doesNotContain("S3nh@F0rte");
		assertThat(cifra1).isNotEqualTo(cifra2);
		assertThat(encryptor.isEncrypted(cifra1)).isTrue();
		assertThat(encryptor.decrypt(cifra1, aad)).isEqualTo(plaintext);
		assertThat(encryptor.decrypt(cifra2, aad)).isEqualTo(plaintext);
	}

	@Test
	void decrypt_comAadDiferenteDeveFalhar() {
		AesGcmFieldEncryptor encryptor = new AesGcmFieldEncryptor(VALID_KEY, true);
		String cifra = encryptor.encrypt("segredo", "cliente:informacoes_uteis:id-1");

		assertThatThrownBy(() -> encryptor.decrypt(cifra, "cliente:informacoes_uteis:id-2"))
				.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void decrypt_comChaveDiferenteOuCifraAdulteradaDeveFalhar() {
		AesGcmFieldEncryptor encryptor1 = new AesGcmFieldEncryptor(VALID_KEY, true);
		AesGcmFieldEncryptor encryptor2 = new AesGcmFieldEncryptor(OTHER_KEY, true);
		String cifra = encryptor1.encrypt("segredo", "aad");

		assertThatThrownBy(() -> encryptor2.decrypt(cifra, "aad"))
				.isInstanceOf(IllegalStateException.class);

		String adulterada = cifra.substring(0, cifra.length() - 2) + "AA";
		assertThatThrownBy(() -> encryptor1.decrypt(adulterada, "aad"))
				.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void valorNuloOuVazio_deveRetornarSemAlteracao() {
		AesGcmFieldEncryptor encryptor = new AesGcmFieldEncryptor(VALID_KEY, true);

		assertThat(encryptor.encrypt(null, "aad")).isNull();
		assertThat(encryptor.encrypt("   ", "aad")).isEqualTo("   ");
		assertThat(encryptor.decrypt(null, "aad")).isNull();
		assertThat(encryptor.decrypt("", "aad")).isEqualTo("");
		assertThat(encryptor.isEncrypted(null)).isFalse();
		assertThat(encryptor.isEncrypted("texto plano")).isFalse();
	}

	@Test
	void chaveAusenteOuTamanhoInvalido_quandoObrigatoriaDeveFalharNaInicializacao() {
		assertThatThrownBy(() -> new AesGcmFieldEncryptor("", true))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("APP_ENCRYPTION_KEY");

		String shortKey = Base64.getEncoder().encodeToString("curta".getBytes(StandardCharsets.UTF_8));
		assertThatThrownBy(() -> new AesGcmFieldEncryptor(shortKey, true))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("32 bytes");
	}

	@Test
	void chaveAusente_quandoOpcionalDeveFalharAoTentarCriptografar() {
		AesGcmFieldEncryptor encryptor = new AesGcmFieldEncryptor("", false);

		assertThat(encryptor.isConfigured()).isFalse();
		assertThatThrownBy(() -> encryptor.encrypt("segredo", "aad"))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("APP_ENCRYPTION_KEY");
	}
}
