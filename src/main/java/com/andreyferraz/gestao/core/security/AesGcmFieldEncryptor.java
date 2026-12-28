package com.andreyferraz.gestao.core.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class AesGcmFieldEncryptor {

	public static final String PREFIX = "enc:v1:";
	private static final String ALGORITHM = "AES/GCM/NoPadding";
	private static final int KEY_LENGTH_BYTES = 32;
	private static final int IV_LENGTH_BYTES = 12;
	private static final int TAG_LENGTH_BITS = 128;
	private static final int TAG_LENGTH_BYTES = TAG_LENGTH_BITS / 8;

	private final SecretKey secretKey;
	private final SecureRandom secureRandom = new SecureRandom();

	public AesGcmFieldEncryptor(
			@Value("${app.security.encryption.key:}") String base64Key,
			@Value("${app.security.encryption.required:false}") boolean required) {
		if (base64Key == null || base64Key.isBlank()) {
			if (required) {
				throw new IllegalStateException(
						"Defina APP_ENCRYPTION_KEY (32 bytes em Base64) para criptografia de dados sensíveis.");
			}
			this.secretKey = null;
			return;
		}

		byte[] keyBytes;
		try {
			keyBytes = Base64.getDecoder().decode(base64Key.trim());
		} catch (IllegalArgumentException ex) {
			throw new IllegalStateException(
					"APP_ENCRYPTION_KEY inválida: esperado Base64 válido com 32 bytes (256 bits).", ex);
		}

		if (keyBytes.length != KEY_LENGTH_BYTES) {
			throw new IllegalStateException(
					"APP_ENCRYPTION_KEY inválida: esperado 32 bytes (256 bits) em Base64.");
		}
		this.secretKey = new SecretKeySpec(keyBytes, "AES");
	}

	public boolean isConfigured() {
		return secretKey != null;
	}

	public boolean isEncrypted(String value) {
		return value != null && value.startsWith(PREFIX);
	}

	public String encrypt(String plaintext, String aad) {
		if (plaintext == null || plaintext.isBlank()) {
			return plaintext;
		}
		SecretKey key = requireKey();

		byte[] iv = new byte[IV_LENGTH_BYTES];
		secureRandom.nextBytes(iv);

		try {
			Cipher cipher = Cipher.getInstance(ALGORITHM);
			cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
			if (aad != null && !aad.isEmpty()) {
				cipher.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
			}
			byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
			byte[] combined = new byte[IV_LENGTH_BYTES + ciphertext.length];
			System.arraycopy(iv, 0, combined, 0, IV_LENGTH_BYTES);
			System.arraycopy(ciphertext, 0, combined, IV_LENGTH_BYTES, ciphertext.length);
			return PREFIX + Base64.getEncoder().encodeToString(combined);
		} catch (GeneralSecurityException ex) {
			throw new IllegalStateException("Falha ao criptografar dado sensível.", ex);
		}
	}

	public String decrypt(String storedValue, String aad) {
		if (storedValue == null || storedValue.isBlank()) {
			return storedValue;
		}
		if (!isEncrypted(storedValue)) {
			throw new IllegalStateException("Valor armazenado não está criptografado no formato esperado.");
		}
		SecretKey key = requireKey();

		byte[] combined;
		try {
			combined = Base64.getDecoder().decode(storedValue.substring(PREFIX.length()));
		} catch (IllegalArgumentException ex) {
			throw new IllegalStateException("Falha ao decodificar dado sensível armazenado.", ex);
		}
		if (combined.length <= IV_LENGTH_BYTES + TAG_LENGTH_BYTES) {
			throw new IllegalStateException("Dado sensível armazenado corrompido.");
		}

		byte[] iv = new byte[IV_LENGTH_BYTES];
		System.arraycopy(combined, 0, iv, 0, IV_LENGTH_BYTES);
		int ciphertextLength = combined.length - IV_LENGTH_BYTES;

		try {
			Cipher cipher = Cipher.getInstance(ALGORITHM);
			cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
			if (aad != null && !aad.isEmpty()) {
				cipher.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
			}
			byte[] plaintext = cipher.doFinal(combined, IV_LENGTH_BYTES, ciphertextLength);
			return new String(plaintext, StandardCharsets.UTF_8);
		} catch (GeneralSecurityException ex) {
			throw new IllegalStateException("Falha ao descriptografar dado sensível.", ex);
		}
	}

	private SecretKey requireKey() {
		if (secretKey == null) {
			throw new IllegalStateException(
					"Defina APP_ENCRYPTION_KEY (32 bytes em Base64) para criptografia de dados sensíveis.");
		}
		return secretKey;
	}
}
