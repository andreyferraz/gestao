package com.andreyferraz.gestao.module.radar;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import lombok.extern.slf4j.Slf4j;

@Component
@Slf4j
public class GooglePlacesClient {

	public static final int PAGE_SIZE = 20;

	private static final Pattern SAFE_ERROR_CODE = Pattern.compile("^[A-Z][A-Z0-9_]{0,63}$");

	public static final String FIELD_MASK = String.join(",",
			"places.id",
			"places.displayName",
			"places.primaryTypeDisplayName",
			"places.formattedAddress",
			"places.nationalPhoneNumber",
			"places.internationalPhoneNumber",
			"places.websiteUri",
			"places.googleMapsUri",
			"places.rating",
			"places.userRatingCount",
			"places.businessStatus",
			"nextPageToken");

	private final RadarProperties properties;
	private final RestClient restClient;

	@Autowired
	public GooglePlacesClient(RadarProperties properties) {
		this(properties, criarDefaultBuilder());
	}

	GooglePlacesClient(RadarProperties properties, RestClient.Builder restClientBuilder) {
		this.properties = properties;
		this.restClient = restClientBuilder
				.baseUrl(properties.getBaseUrlNormalizada())
				.build();
	}

	private static RestClient.Builder criarDefaultBuilder() {
		HttpClient httpClient = HttpClient.newBuilder()
				.connectTimeout(Duration.ofSeconds(5))
				.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(Duration.ofSeconds(10));
		return RestClient.builder().requestFactory(requestFactory);
	}

	public SearchTextResult searchText(String nicho, String cidade, String pageToken) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("textQuery", nicho.trim() + " em " + cidade.trim());
		body.put("pageSize", PAGE_SIZE);
		body.put("languageCode", "pt-BR");
		body.put("regionCode", "BR");
		if (pageToken != null && !pageToken.isBlank()) {
			body.put("pageToken", pageToken.trim());
		}

		try {
			PlacesApiResponse response = restClient.post()
					.uri("/v1/places:searchText")
					.contentType(MediaType.APPLICATION_JSON)
					.accept(MediaType.APPLICATION_JSON)
					.header("X-Goog-Api-Key", properties.getApiKey().trim())
					.header("X-Goog-FieldMask", FIELD_MASK)
					.body(body)
					.retrieve()
					.body(PlacesApiResponse.class);

			if (response == null) {
				return new SearchTextResult(Collections.emptyList(), null);
			}
			List<PlaceItem> places = response.places() == null ? Collections.emptyList() : response.places();
			String nextToken = (response.nextPageToken() == null || response.nextPageToken().isBlank())
					? null
					: response.nextPageToken().trim();
			return new SearchTextResult(places, nextToken);
		} catch (RestClientResponseException ex) {
			int statusCode = ex.getStatusCode().value();
			String detalheSeguro = extrairCodigoErroSeguro(ex);
			log.warn("Falha na Google Places API (HTTP {}{}) ao consultar Radar.", statusCode, detalheSeguro);
			if (statusCode == HttpStatus.BAD_REQUEST.value()) {
				throw new ResponseStatusException(
						HttpStatus.BAD_REQUEST,
						"Token de paginação expirado ou parâmetros inválidos. Execute uma nova busca.");
			}
			if (statusCode == HttpStatus.TOO_MANY_REQUESTS.value()) {
				throw new ResponseStatusException(
						HttpStatus.TOO_MANY_REQUESTS,
						"Limite temporário da Google Places API atingido. Tente novamente em instantes.");
			}
			if (statusCode == HttpStatus.UNAUTHORIZED.value() || statusCode == HttpStatus.FORBIDDEN.value()) {
				throw new ResponseStatusException(
						HttpStatus.BAD_GATEWAY,
						"Chave da Google Places API recusada ou sem permissão/faturamento ativo.");
			}
			throw new ResponseStatusException(
					HttpStatus.BAD_GATEWAY,
					"Não foi possível consultar a Google Places API no momento. Tente novamente.");
		} catch (RestClientException ex) {
			log.warn("Erro de comunicação/timeout ao consultar Google Places API: {}", ex.getClass().getSimpleName());
			throw new ResponseStatusException(
					HttpStatus.BAD_GATEWAY,
					"Tempo esgotado ou falha de conexão com a Google Places API. Tente novamente.");
		}
	}

	private static String extrairCodigoErroSeguro(RestClientResponseException ex) {
		try {
			GoogleErrorResponse body = ex.getResponseBodyAs(GoogleErrorResponse.class);
			if (body == null || body.error() == null) {
				return "";
			}
			List<String> partes = new ArrayList<>();
			String status = body.error().status();
			if (isCodigoErroSeguro(status)) {
				partes.add("status=" + status);
			}
			if (body.error().details() != null) {
				List<String> reasons = body.error().details().stream()
						.filter(d -> d != null && isCodigoErroSeguro(d.reason()))
						.map(GoogleErrorDetail::reason)
						.distinct()
						.limit(3)
						.toList();
				if (!reasons.isEmpty()) {
					partes.add("reason=" + String.join(",", reasons));
				}
			}
			return partes.isEmpty() ? "" : ", " + String.join(", ", partes);
		} catch (RuntimeException ignored) {
			return "";
		}
	}

	private static boolean isCodigoErroSeguro(String valor) {
		return valor != null && SAFE_ERROR_CODE.matcher(valor).matches();
	}

	private record GoogleErrorResponse(GoogleErrorBody error) {
	}

	private record GoogleErrorBody(String status, List<GoogleErrorDetail> details) {
	}

	private record GoogleErrorDetail(String reason) {
	}

	public record SearchTextResult(List<PlaceItem> places, String nextPageToken) {
	}

	public record PlacesApiResponse(List<PlaceItem> places, String nextPageToken) {
	}

	public record LocalizedText(String text, String languageCode) {
	}

	public record PlaceItem(
			String id,
			LocalizedText displayName,
			LocalizedText primaryTypeDisplayName,
			String formattedAddress,
			String nationalPhoneNumber,
			String internationalPhoneNumber,
			String websiteUri,
			String googleMapsUri,
			Double rating,
			Integer userRatingCount,
			String businessStatus) {

		public String displayNameText() {
			return displayName != null ? displayName.text() : null;
		}

		public String primaryTypeText() {
			return primaryTypeDisplayName != null ? primaryTypeDisplayName.text() : null;
		}
	}
}
