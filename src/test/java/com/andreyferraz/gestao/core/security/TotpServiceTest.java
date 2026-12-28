package com.andreyferraz.gestao.core.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.OptionalLong;

import org.junit.jupiter.api.Test;

class TotpServiceTest {

	// RFC 6238 test secret ("12345678901234567890" in Base32)
	private static final String RFC_SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

	@Test
	void generateCode_deveSeguirVetorRfc6238() {
		Clock clock = Clock.fixed(Instant.ofEpochSecond(59L), ZoneOffset.UTC);
		TotpService service = new TotpService(clock, "Gestao");

		// RFC 6238 SHA1 at T=59s (step 1) -> last 6 digits of 94287082 = 287082
		assertThat(service.generateCode(RFC_SECRET, 1L)).isEqualTo("287082");
	}

	@Test
	void verifyCode_deveAceitarJanelaMaisOuMenosUmPassoERejeitarReplay() {
		long step = 1000L;
		Clock clock = Clock.fixed(Instant.ofEpochSecond(step * 30L + 5L), ZoneOffset.UTC);
		TotpService service = new TotpService(clock, "Gestao");

		String currentCode = service.generateCode(RFC_SECRET, step);
		String previousCode = service.generateCode(RFC_SECRET, step - 1);

		OptionalLong accepted = service.verifyCode(RFC_SECRET, currentCode, null);
		assertThat(accepted).isPresent().hasValue(step);

		// Replay do mesmo passo ou passo anterior deve falhar
		assertThat(service.verifyCode(RFC_SECRET, currentCode, step)).isEmpty();
		assertThat(service.verifyCode(RFC_SECRET, previousCode, step)).isEmpty();
		assertThat(service.verifyCode(RFC_SECRET, "000000", null)).isEmpty();
		assertThat(service.verifyCode(RFC_SECRET, "abc123", null)).isEmpty();
	}

	@Test
	void generateSecretEBuildOtpAuthUri_deveProduzirBase32ValidoEUriPadrao() {
		TotpService service = new TotpService(Clock.systemUTC(), "Gestao");
		String secret = service.generateSecret();

		assertThat(secret).matches("^[A-Z2-7]{32}$");
		String uri = service.buildOtpAuthUri("admin", secret);
		assertThat(uri)
				.startsWith("otpauth://totp/Gestao:admin?")
				.contains("secret=" + secret)
				.contains("issuer=Gestao");
	}
}
