package com.andreyferraz.gestao.core.security;

import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Locale;
import java.util.OptionalLong;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class TotpService {

	private static final String BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
	private static final int SECRET_BYTES = 20;
	private static final long STEP_SECONDS = 30L;
	private static final int DIGITS = 6;
	private static final int MODULO = 1_000_000;
	private static final int ALLOWED_DRIFT_STEPS = 1;

	private final Clock clock;
	private final String issuer;
	private final SecureRandom secureRandom = new SecureRandom();

	@Autowired
	public TotpService(@Value("${app.security.totp.issuer:Gestao}") String issuer) {
		this(Clock.systemUTC(), issuer);
	}

	TotpService(Clock clock, String issuer) {
		this.clock = clock;
		this.issuer = (issuer == null || issuer.isBlank()) ? "Gestao" : issuer.trim();
	}

	public String generateSecret() {
		byte[] bytes = new byte[SECRET_BYTES];
		secureRandom.nextBytes(bytes);
		return encodeBase32(bytes);
	}

	public String buildOtpAuthUri(String username, String base32Secret) {
		String safeUser = username == null ? "admin" : username.trim();
		String encodedIssuer = URLEncoder.encode(issuer, StandardCharsets.UTF_8).replace("+", "%20");
		String encodedLabel = encodedIssuer + ":" + URLEncoder.encode(safeUser, StandardCharsets.UTF_8).replace("+", "%20");
		return "otpauth://totp/" + encodedLabel
				+ "?secret=" + base32Secret
				+ "&issuer=" + encodedIssuer
				+ "&algorithm=SHA1&digits=" + DIGITS + "&period=" + STEP_SECONDS;
	}

	public OptionalLong verifyCode(String base32Secret, String rawCode, Long lastUsedStep) {
		if (base32Secret == null || base32Secret.isBlank() || rawCode == null) {
			return OptionalLong.empty();
		}
		String code = rawCode.trim();
		if (!code.matches("^[0-9]{6}$")) {
			return OptionalLong.empty();
		}

		long currentStep = Math.floorDiv(clock.instant().getEpochSecond(), STEP_SECONDS);
		byte[] providedBytes = code.getBytes(StandardCharsets.UTF_8);

		for (int offset = -ALLOWED_DRIFT_STEPS; offset <= ALLOWED_DRIFT_STEPS; offset++) {
			long candidateStep = currentStep + offset;
			if (candidateStep < 0) {
				continue;
			}
			if (lastUsedStep != null && candidateStep <= lastUsedStep) {
				continue;
			}
			String expected = generateCode(base32Secret, candidateStep);
			if (MessageDigest.isEqual(providedBytes, expected.getBytes(StandardCharsets.UTF_8))) {
				return OptionalLong.of(candidateStep);
			}
		}

		return OptionalLong.empty();
	}

	public String generateCode(String base32Secret, long timeStep) {
		byte[] key = decodeBase32(base32Secret);
		byte[] counter = ByteBuffer.allocate(8).putLong(timeStep).array();
		try {
			Mac mac = Mac.getInstance("HmacSHA1");
			mac.init(new SecretKeySpec(key, "HmacSHA1"));
			byte[] hmac = mac.doFinal(counter);
			int offset = hmac[hmac.length - 1] & 0x0F;
			int binary = ((hmac[offset] & 0x7F) << 24)
					| ((hmac[offset + 1] & 0xFF) << 16)
					| ((hmac[offset + 2] & 0xFF) << 8)
					| (hmac[offset + 3] & 0xFF);
			int otp = binary % MODULO;
			return String.format(Locale.ROOT, "%06d", otp);
		} catch (GeneralSecurityException ex) {
			throw new IllegalStateException("Falha ao calcular código TOTP.", ex);
		}
	}

	private static String encodeBase32(byte[] data) {
		StringBuilder result = new StringBuilder((data.length * 8 + 4) / 5);
		int buffer = 0;
		int bitsLeft = 0;
		for (byte b : data) {
			buffer = (buffer << 8) | (b & 0xFF);
			bitsLeft += 8;
			while (bitsLeft >= 5) {
				int index = (buffer >> (bitsLeft - 5)) & 0x1F;
				bitsLeft -= 5;
				result.append(BASE32_ALPHABET.charAt(index));
			}
		}
		if (bitsLeft > 0) {
			int index = (buffer << (5 - bitsLeft)) & 0x1F;
			result.append(BASE32_ALPHABET.charAt(index));
		}
		return result.toString();
	}

	private static byte[] decodeBase32(String base32) {
		String normalized = base32.trim().replace("=", "").replace(" ", "").toUpperCase(Locale.ROOT);
		byte[] output = new byte[(normalized.length() * 5) / 8];
		int buffer = 0;
		int bitsLeft = 0;
		int outIndex = 0;

		for (int i = 0; i < normalized.length(); i++) {
			int val = BASE32_ALPHABET.indexOf(normalized.charAt(i));
			if (val < 0) {
				throw new IllegalArgumentException("Segredo Base32 inválido.");
			}
			buffer = (buffer << 5) | val;
			bitsLeft += 5;
			if (bitsLeft >= 8) {
				output[outIndex++] = (byte) ((buffer >> (bitsLeft - 8)) & 0xFF);
				bitsLeft -= 8;
			}
		}
		return output;
	}
}
