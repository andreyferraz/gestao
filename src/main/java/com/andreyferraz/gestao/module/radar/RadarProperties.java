package com.andreyferraz.gestao.module.radar;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;

@Data
@Component
@ConfigurationProperties(prefix = "app.radar.google-places")
public class RadarProperties {

	private static final int DEFAULT_MONTHLY_LIMIT = 900;
	private static final int DEFAULT_WARNING_THRESHOLD_PERCENT = 80;

	private String apiKey = "";

	private String baseUrl = "https://places.googleapis.com";

	private int monthlyLimit = DEFAULT_MONTHLY_LIMIT;

	private int warningThresholdPercent = DEFAULT_WARNING_THRESHOLD_PERCENT;

	private List<String> socialDomains = new ArrayList<>(List.of(
			"instagram.com",
			"facebook.com",
			"fb.com",
			"fb.me",
			"m.facebook.com",
			"linktr.ee",
			"linkin.bio",
			"beacons.ai",
			"bio.site",
			"campsite.bio",
			"wa.me",
			"api.whatsapp.com",
			"whatsapp.com",
			"tiktok.com",
			"twitter.com",
			"x.com",
			"youtube.com",
			"youtu.be",
			"linkedin.com",
			"pinterest.com",
			"t.me",
			"telegram.me"));

	public boolean isApiConfigurada() {
		return apiKey != null && !apiKey.isBlank();
	}

	public String getBaseUrlNormalizada() {
		String valor = (baseUrl == null || baseUrl.isBlank())
				? "https://places.googleapis.com"
				: baseUrl.trim();
		while (valor.endsWith("/")) {
			valor = valor.substring(0, valor.length() - 1);
		}
		return valor;
	}

	public int getMonthlyLimitEfetivo() {
		return Math.max(1, monthlyLimit);
	}

	public int getWarningThresholdPercentEfetivo() {
		return Math.max(1, Math.min(100, warningThresholdPercent));
	}

	public Set<String> getSocialDomainsNormalizados() {
		Set<String> normalizados = new LinkedHashSet<>();
		if (socialDomains == null) {
			return normalizados;
		}
		for (String domain : socialDomains) {
			if (domain == null) {
				continue;
			}
			String limpo = domain.trim().toLowerCase(Locale.ROOT);
			if (limpo.startsWith("www.")) {
				limpo = limpo.substring(4);
			}
			if (!limpo.isBlank()) {
				normalizados.add(limpo);
			}
		}
		return normalizados;
	}
}
