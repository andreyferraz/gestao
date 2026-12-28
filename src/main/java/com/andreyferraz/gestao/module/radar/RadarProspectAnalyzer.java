package com.andreyferraz.gestao.module.radar;

import java.net.URI;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import com.andreyferraz.gestao.module.cliente.Cliente;
import com.andreyferraz.gestao.module.lead.Lead;

public final class RadarProspectAnalyzer {

	private static final Pattern NON_DIGITS = Pattern.compile("\\D+");
	private static final Pattern DIACRITICS = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
	private static final Pattern NON_ALNUM_SPACE = Pattern.compile("[^a-z0-9 ]+");
	private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");
	private static final int MAX_OBSERVACOES_LENGTH = 4500;

	public enum ClassificacaoSite {
		SEM_SITE,
		APENAS_REDE_SOCIAL,
		POSSUI_SITE_PROPRIO
	}

	private RadarProspectAnalyzer() {
	}

	public static ClassificacaoSite classificarWebsite(String websiteUri, Set<String> socialDomains) {
		if (websiteUri == null || websiteUri.isBlank()) {
			return ClassificacaoSite.SEM_SITE;
		}
		String urlSegura = sanitizarUrlExterna(websiteUri);
		if (urlSegura == null) {
			return ClassificacaoSite.SEM_SITE;
		}
		String host = extrairHostNormalizado(urlSegura);
		if (host == null || host.isBlank()) {
			return ClassificacaoSite.SEM_SITE;
		}
		if (socialDomains != null) {
			for (String domain : socialDomains) {
				if (domain == null || domain.isBlank()) {
					continue;
				}
				String dom = domain.trim().toLowerCase(Locale.ROOT);
				if (dom.startsWith("www.")) {
					dom = dom.substring(4);
				}
				if (host.equals(dom) || host.endsWith("." + dom)) {
					return ClassificacaoSite.APENAS_REDE_SOCIAL;
				}
			}
		}
		return ClassificacaoSite.POSSUI_SITE_PROPRIO;
	}

	public static String sanitizarUrlExterna(String rawUrl) {
		if (rawUrl == null || rawUrl.isBlank()) {
			return null;
		}
		String trimmed = rawUrl.trim();
		try {
			URI uri = URI.create(trimmed);
			String scheme = uri.getScheme();
			if (scheme == null) {
				return null;
			}
			String lowerScheme = scheme.toLowerCase(Locale.ROOT);
			if (!"http".equals(lowerScheme) && !"https".equals(lowerScheme)) {
				return null;
			}
			if (uri.getHost() == null || uri.getHost().isBlank()) {
				return null;
			}
			return uri.toString();
		} catch (IllegalArgumentException ex) {
			return null;
		}
	}

	public static String montarWhatsappUrl(String nationalPhone, String internationalPhone) {
		String raw = (internationalPhone != null && !internationalPhone.isBlank())
				? internationalPhone
				: nationalPhone;
		if (raw == null || raw.isBlank()) {
			return null;
		}
		String trimmed = raw.trim();
		boolean explicitForeign = trimmed.startsWith("+") && !trimmed.startsWith("+55");
		if (explicitForeign) {
			return null;
		}
		String digits = NON_DIGITS.matcher(trimmed).replaceAll("");
		if (digits.startsWith("55") && (digits.length() == 12 || digits.length() == 13)) {
			return "https://wa.me/" + digits;
		}
		if (!digits.startsWith("55") && (digits.length() == 10 || digits.length() == 11)) {
			return "https://wa.me/55" + digits;
		}
		return null;
	}

	public static List<RadarDtos.RadarDuplicataDto> detectarDuplicatas(
			String nome,
			String nationalPhone,
			String internationalPhone,
			List<Lead> leads,
			List<Cliente> clientes) {
		String nomeAlvo = normalizarNome(nome);
		Set<String> telefonesAlvo = extrairTelefonesNormalizados(nationalPhone, internationalPhone);

		List<RadarDtos.RadarDuplicataDto> matches = new ArrayList<>();

		if (leads != null) {
			for (Lead lead : leads) {
				String motivo = compararRegistro(nomeAlvo, telefonesAlvo, lead.getNome(), lead.getTelefone());
				if (motivo != null) {
					matches.add(new RadarDtos.RadarDuplicataDto("LEAD", lead.getId(), lead.getNome(), motivo));
				}
			}
		}

		if (clientes != null) {
			for (Cliente cliente : clientes) {
				String motivo = compararRegistro(nomeAlvo, telefonesAlvo, cliente.getNome(), cliente.getContato());
				if (motivo != null) {
					matches.add(new RadarDtos.RadarDuplicataDto("CLIENTE", cliente.getId(), cliente.getNome(), motivo));
				}
			}
		}

		return matches;
	}

	public static String montarObservacoesSugeridas(
			String categoria,
			String endereco,
			Double nota,
			Integer totalAvaliacoes,
			ClassificacaoSite classificacao,
			String websiteSocialUrl,
			String googleMapsUrl) {
		StringBuilder sb = new StringBuilder();
		sb.append("Origem: Radar (Google Maps)");
		if (categoria != null && !categoria.isBlank()) {
			sb.append("\nCategoria: ").append(categoria.trim());
		}
		if (endereco != null && !endereco.isBlank()) {
			sb.append("\nEndereço: ").append(endereco.trim());
		}
		if (nota != null) {
			String notaFormatada = String.format(Locale.forLanguageTag("pt-BR"), "%.1f", nota);
			sb.append("\nAvaliação Google: ").append(notaFormatada);
			if (totalAvaliacoes != null && totalAvaliacoes > 0) {
				sb.append(" (").append(totalAvaliacoes)
						.append(totalAvaliacoes == 1 ? " avaliação)" : " avaliações)");
			}
		}
		if (classificacao == ClassificacaoSite.APENAS_REDE_SOCIAL) {
			sb.append("\nSituação site: Apenas rede social/agregador");
			if (websiteSocialUrl != null && !websiteSocialUrl.isBlank()) {
				sb.append(" (").append(websiteSocialUrl).append(")");
			}
		} else {
			sb.append("\nSituação site: Sem website cadastrado");
		}
		if (googleMapsUrl != null && !googleMapsUrl.isBlank()) {
			sb.append("\nGoogle Maps: ").append(googleMapsUrl);
		}
		String resultado = sb.toString();
		if (resultado.length() > MAX_OBSERVACOES_LENGTH) {
			return resultado.substring(0, MAX_OBSERVACOES_LENGTH);
		}
		return resultado;
	}

	private static String compararRegistro(
			String nomeAlvo,
			Set<String> telefonesAlvo,
			String nomeRegistro,
			String telefoneRegistro) {
		boolean mesmoNome = nomeAlvo.length() >= 3 && nomeAlvo.equals(normalizarNome(nomeRegistro));
		String telRegistro = normalizarTelefoneLocal(telefoneRegistro);
		boolean mesmoTelefone = telRegistro.length() >= 8 && telefonesAlvo.contains(telRegistro);

		if (mesmoNome && mesmoTelefone) {
			return "Mesmo nome e telefone";
		}
		if (mesmoTelefone) {
			return "Mesmo telefone";
		}
		if (mesmoNome) {
			return "Mesmo nome";
		}
		return null;
	}

	private static Set<String> extrairTelefonesNormalizados(String nationalPhone, String internationalPhone) {
		java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<>();
		String n1 = normalizarTelefoneLocal(nationalPhone);
		if (n1.length() >= 8) {
			set.add(n1);
		}
		String n2 = normalizarTelefoneLocal(internationalPhone);
		if (n2.length() >= 8) {
			set.add(n2);
		}
		return set;
	}

	static String normalizarTelefoneLocal(String raw) {
		if (raw == null || raw.isBlank()) {
			return "";
		}
		String digits = NON_DIGITS.matcher(raw).replaceAll("");
		if (digits.startsWith("55") && (digits.length() == 12 || digits.length() == 13)) {
			return digits.substring(2);
		}
		return digits;
	}

	static String normalizarNome(String raw) {
		if (raw == null || raw.isBlank()) {
			return "";
		}
		String decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD);
		String semAcento = DIACRITICS.matcher(decomposed).replaceAll("").toLowerCase(Locale.ROOT);
		String limpo = NON_ALNUM_SPACE.matcher(semAcento).replaceAll(" ");
		return MULTI_SPACE.matcher(limpo).replaceAll(" ").trim();
	}

	private static String extrairHostNormalizado(String url) {
		try {
			String host = URI.create(url).getHost();
			if (host == null) {
				return null;
			}
			String lower = host.toLowerCase(Locale.ROOT);
			return lower.startsWith("www.") ? lower.substring(4) : lower;
		} catch (IllegalArgumentException ex) {
			return null;
		}
	}
}
