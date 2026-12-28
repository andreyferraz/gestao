package com.andreyferraz.gestao.module.radar;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.andreyferraz.gestao.module.cliente.Cliente;
import com.andreyferraz.gestao.module.lead.Lead;

class RadarProspectAnalyzerTest {

	private static final Set<String> SOCIAL_DOMAINS = Set.of(
			"instagram.com", "facebook.com", "linktr.ee", "wa.me", "api.whatsapp.com");

	@Test
	void classificarWebsite_deveDistinguirSemSiteRedeSocialESiteProprio() {
		assertThat(RadarProspectAnalyzer.classificarWebsite(null, SOCIAL_DOMAINS))
				.isEqualTo(RadarProspectAnalyzer.ClassificacaoSite.SEM_SITE);
		assertThat(RadarProspectAnalyzer.classificarWebsite("   ", SOCIAL_DOMAINS))
				.isEqualTo(RadarProspectAnalyzer.ClassificacaoSite.SEM_SITE);
		assertThat(RadarProspectAnalyzer.classificarWebsite("https://www.instagram.com/clinica.sorriso/", SOCIAL_DOMAINS))
				.isEqualTo(RadarProspectAnalyzer.ClassificacaoSite.APENAS_REDE_SOCIAL);
		assertThat(RadarProspectAnalyzer.classificarWebsite("https://m.facebook.com/oficina", SOCIAL_DOMAINS))
				.isEqualTo(RadarProspectAnalyzer.ClassificacaoSite.APENAS_REDE_SOCIAL);
		assertThat(RadarProspectAnalyzer.classificarWebsite("https://linktr.ee/padaria", SOCIAL_DOMAINS))
				.isEqualTo(RadarProspectAnalyzer.ClassificacaoSite.APENAS_REDE_SOCIAL);
		assertThat(RadarProspectAnalyzer.classificarWebsite("https://clinicasorriso.com.br", SOCIAL_DOMAINS))
				.isEqualTo(RadarProspectAnalyzer.ClassificacaoSite.POSSUI_SITE_PROPRIO);
		assertThat(RadarProspectAnalyzer.classificarWebsite("https://meuinstagram.com.br", SOCIAL_DOMAINS))
				.isEqualTo(RadarProspectAnalyzer.ClassificacaoSite.POSSUI_SITE_PROPRIO);
	}

	@Test
	void sanitizarUrlExterna_devePermitirApenasHttpEHttps() {
		assertThat(RadarProspectAnalyzer.sanitizarUrlExterna("https://maps.google.com/?cid=123"))
				.isEqualTo("https://maps.google.com/?cid=123");
		assertThat(RadarProspectAnalyzer.sanitizarUrlExterna("http://instagram.com/loja"))
				.isEqualTo("http://instagram.com/loja");
		assertThat(RadarProspectAnalyzer.sanitizarUrlExterna("javascript:alert(1)")).isNull();
		assertThat(RadarProspectAnalyzer.sanitizarUrlExterna("data:text/html,<script>x</script>")).isNull();
		assertThat(RadarProspectAnalyzer.sanitizarUrlExterna("notaurl")).isNull();
	}

	@Test
	void montarWhatsappUrl_deveNormalizarTelefonesBrasileirosValidos() {
		assertThat(RadarProspectAnalyzer.montarWhatsappUrl("(41) 99876-5432", null))
				.isEqualTo("https://wa.me/5541998765432");
		assertThat(RadarProspectAnalyzer.montarWhatsappUrl(null, "+55 11 91234-5678"))
				.isEqualTo("https://wa.me/5511912345678");
		assertThat(RadarProspectAnalyzer.montarWhatsappUrl("(41) 3333-4444", null))
				.isEqualTo("https://wa.me/554133334444");
		assertThat(RadarProspectAnalyzer.montarWhatsappUrl("1234", null)).isNull();
		assertThat(RadarProspectAnalyzer.montarWhatsappUrl(null, "+1 415-555-0199")).isNull();
	}

	@Test
	void detectarDuplicatas_deveCruzarTelefoneENomeNormalizadoEmLeadsEClientes() {
		Lead lead = new Lead(
				UUID.randomUUID(), "Clínica Sorriso", "(41) 99876-5432",
				BigDecimal.ZERO, BigDecimal.ZERO, "", null, null, null);
		Cliente cliente = new Cliente();
		cliente.setId(UUID.randomUUID());
		cliente.setNome("Clinica Sorriso");
		cliente.setContato("(41) 3000-0000");

		List<RadarDtos.RadarDuplicataDto> matches = RadarProspectAnalyzer.detectarDuplicatas(
				"CLÍNICA   SORRISO!",
				null,
				"+55 41 99876-5432",
				List.of(lead),
				List.of(cliente));

		assertThat(matches).hasSize(2);
		assertThat(matches).anySatisfy(m -> {
			assertThat(m.tipo()).isEqualTo("LEAD");
			assertThat(m.motivo()).contains("nome").contains("telefone");
		});
		assertThat(matches).anySatisfy(m -> {
			assertThat(m.tipo()).isEqualTo("CLIENTE");
			assertThat(m.motivo()).isEqualTo("Mesmo nome");
		});
	}

	@Test
	void montarObservacoesSugeridas_deveIncluirResumoELinksLimitadoATamanhoSeguro() {
		String obs = RadarProspectAnalyzer.montarObservacoesSugeridas(
				"Clínica odontológica",
				"Rua XV de Novembro, 100 - Curitiba",
				4.8,
				124,
				RadarProspectAnalyzer.ClassificacaoSite.APENAS_REDE_SOCIAL,
				"https://instagram.com/clinica",
				"https://maps.google.com/?cid=42");

		assertThat(obs)
				.contains("Origem: Radar (Google Maps)")
				.contains("Categoria: Clínica odontológica")
				.contains("Endereço: Rua XV de Novembro, 100 - Curitiba")
				.contains("4,8")
				.contains("124 avaliações")
				.contains("https://instagram.com/clinica")
				.contains("https://maps.google.com/?cid=42");
		assertThat(obs.length()).isLessThanOrEqualTo(4500);
	}
}
