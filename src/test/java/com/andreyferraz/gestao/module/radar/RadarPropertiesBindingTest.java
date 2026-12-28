package com.andreyferraz.gestao.module.radar;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;

class RadarPropertiesBindingTest {

	@TempDir
	Path credentialsDir;

	@Configuration
	@EnableConfigurationProperties(RadarProperties.class)
	static class TestConfig {
	}

	@Test
	void configTree_deveVincularChaveComQuebraDeLinhaEOpcionaisViaApplicationPropertiesDeProducao() throws Exception {
		Files.writeString(credentialsDir.resolve("APP_GOOGLE_PLACES_API_KEY"), "AIza-prod-test-key\n", StandardCharsets.UTF_8);
		Files.writeString(credentialsDir.resolve("APP_GOOGLE_PLACES_MONTHLY_LIMIT"), "750\n", StandardCharsets.UTF_8);
		Files.writeString(credentialsDir.resolve("APP_GOOGLE_PLACES_WARNING_THRESHOLD_PERCENT"), "85\n", StandardCharsets.UTF_8);
		Files.writeString(credentialsDir.resolve("APP_GOOGLE_PLACES_SOCIAL_DOMAINS"), "instagram.com,linktr.ee\n", StandardCharsets.UTF_8);

		String configImport = "configtree:" + credentialsDir.toAbsolutePath() + "/";
		try (ConfigurableApplicationContext ctx = new SpringApplicationBuilder(TestConfig.class)
				.web(WebApplicationType.NONE)
				.profiles("prod")
				.properties(
						"spring.config.location=file:src/main/resources/application.properties,file:src/main/resources/application-prod.properties",
						"spring.config.import=" + configImport)
				.run()) {
			RadarProperties props = ctx.getBean(RadarProperties.class);
			assertThat(props.isApiConfigurada()).isTrue();
			assertThat(props.getApiKey()).isEqualTo("AIza-prod-test-key");
			assertThat(props.getBaseUrlNormalizada()).isEqualTo("https://places.googleapis.com");
			assertThat(props.getMonthlyLimitEfetivo()).isEqualTo(750);
			assertThat(props.getWarningThresholdPercentEfetivo()).isEqualTo(85);
			assertThat(props.getSocialDomainsNormalizados()).containsExactly("instagram.com", "linktr.ee");
		}
	}

	@Test
	void semCredencialConfigurada_deveSubirEmModoDesabilitadoComDefaultsSeguros() {
		try (ConfigurableApplicationContext ctx = new SpringApplicationBuilder(TestConfig.class)
				.web(WebApplicationType.NONE)
				.profiles("prod")
				.properties(
						"spring.config.location=file:src/main/resources/application.properties,file:src/main/resources/application-prod.properties")
				.run()) {
			RadarProperties props = ctx.getBean(RadarProperties.class);
			assertThat(props.isApiConfigurada()).isFalse();
			assertThat(props.getBaseUrlNormalizada()).isEqualTo("https://places.googleapis.com");
			assertThat(props.getMonthlyLimitEfetivo()).isEqualTo(900);
			assertThat(props.getWarningThresholdPercentEfetivo()).isEqualTo(80);
			assertThat(props.getSocialDomainsNormalizados()).contains("instagram.com", "facebook.com", "linktr.ee");
		}
	}
}
