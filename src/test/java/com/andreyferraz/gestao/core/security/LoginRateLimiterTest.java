package com.andreyferraz.gestao.core.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

class LoginRateLimiterTest {

	@Test
	void deveBloquearAposLimiteELiberarAposJanelaOuSucesso() {
		AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-07-01T12:00:00Z"));
		Clock mutableClock = new Clock() {
			@Override
			public java.time.ZoneId getZone() {
				return ZoneOffset.UTC;
			}

			@Override
			public Clock withZone(java.time.ZoneId zone) {
				return this;
			}

			@Override
			public Instant instant() {
				return now.get();
			}
		};

		LoginRateLimiter limiter = new LoginRateLimiter(mutableClock, 3, 15);

		limiter.recordFailure("10.0.0.1:admin");
		limiter.recordFailure("10.0.0.1:admin");
		assertThat(limiter.isBlocked("10.0.0.1:admin")).isFalse();

		limiter.recordFailure("10.0.0.1:admin");
		assertThat(limiter.isBlocked("10.0.0.1:admin")).isTrue();

		// 14 minutos depois ainda bloqueado
		now.set(now.get().plus(Duration.ofMinutes(14)));
		assertThat(limiter.isBlocked("10.0.0.1:admin")).isTrue();

		// 16 minutos depois desbloqueia
		now.set(now.get().plus(Duration.ofMinutes(2)));
		assertThat(limiter.isBlocked("10.0.0.1:admin")).isFalse();

		// Sucesso limpa contador
		limiter.recordFailure("10.0.0.1:admin");
		limiter.recordSuccess("10.0.0.1:admin");
		assertThat(limiter.isBlocked("10.0.0.1:admin")).isFalse();
	}
}
