package com.andreyferraz.gestao.core.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class LoginRateLimiter {

	private static final int PRUNE_THRESHOLD = 500;

	private final Clock clock;
	private final int maxAttempts;
	private final Duration lockDuration;
	private final ConcurrentHashMap<String, AttemptState> attempts = new ConcurrentHashMap<>();

	@Autowired
	public LoginRateLimiter(
			@Value("${app.security.login.max-attempts:5}") int maxAttempts,
			@Value("${app.security.login.lock-minutes:15}") int lockMinutes) {
		this(Clock.systemUTC(), maxAttempts, lockMinutes);
	}

	LoginRateLimiter(Clock clock, int maxAttempts, int lockMinutes) {
		this.clock = clock;
		this.maxAttempts = Math.max(1, maxAttempts);
		this.lockDuration = Duration.ofMinutes(Math.max(1, lockMinutes));
	}

	public boolean isBlocked(String key) {
		if (key == null || key.isBlank()) {
			return false;
		}
		AttemptState state = attempts.get(key);
		if (state == null) {
			return false;
		}
		Instant now = clock.instant();
		if (state.lockedUntil() != null && now.isBefore(state.lockedUntil())) {
			return true;
		}
		if (state.lockedUntil() != null && !now.isBefore(state.lockedUntil())) {
			attempts.remove(key, state);
		}
		return false;
	}

	public void recordFailure(String key) {
		if (key == null || key.isBlank()) {
			return;
		}
		Instant now = clock.instant();
		if (attempts.size() > PRUNE_THRESHOLD) {
			pruneExpired(now);
		}
		attempts.compute(key, (k, existing) -> {
			if (existing == null || now.isAfter(existing.windowStart().plus(lockDuration))) {
				int count = 1;
				Instant locked = count >= maxAttempts ? now.plus(lockDuration) : null;
				return new AttemptState(count, now, locked);
			}
			int count = existing.failures() + 1;
			Instant locked = count >= maxAttempts ? now.plus(lockDuration) : existing.lockedUntil();
			return new AttemptState(count, existing.windowStart(), locked);
		});
	}

	public void recordSuccess(String key) {
		if (key != null && !key.isBlank()) {
			attempts.remove(key);
		}
	}

	public static String extractClientIp(HttpServletRequest request) {
		if (request == null || request.getRemoteAddr() == null || request.getRemoteAddr().isBlank()) {
			return "unknown";
		}
		return request.getRemoteAddr();
	}

	private void pruneExpired(Instant now) {
		attempts.entrySet().removeIf(entry -> {
			AttemptState state = entry.getValue();
			Instant expiry = state.lockedUntil() != null
					? state.lockedUntil()
					: state.windowStart().plus(lockDuration);
			return !now.isBefore(expiry);
		});
	}

	private record AttemptState(int failures, Instant windowStart, Instant lockedUntil) {
	}
}
