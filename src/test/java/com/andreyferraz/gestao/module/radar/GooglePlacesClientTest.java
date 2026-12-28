package com.andreyferraz.gestao.module.radar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(OutputCaptureExtension.class)
class GooglePlacesClientTest {

	private static final String SECRET_KEY = "AIza-super-secret-test-key";

	private MockRestServiceServer mockServer;
	private GooglePlacesClient client;

	@BeforeEach
	void setUp() {
		RadarProperties props = new RadarProperties();
		props.setApiKey(SECRET_KEY);
		props.setBaseUrl("https://places.googleapis.com");

		RestClient.Builder builder = RestClient.builder();
		mockServer = MockRestServiceServer.bindTo(builder).build();
		client = new GooglePlacesClient(props, builder);
	}

	@Test
	void searchText_deveEnviarHeadersFieldMaskECorpoCorretosEParsearResposta() {
		String responseJson = """
				{
				  "places": [
				    {
				      "id": "ChIJ123",
				      "displayName": { "text": "Oficina Central", "languageCode": "pt-BR" },
				      "primaryTypeDisplayName": { "text": "Oficina mecânica", "languageCode": "pt-BR" },
				      "formattedAddress": "Av. Brasil, 500 - Curitiba",
				      "nationalPhoneNumber": "(41) 99999-1111",
				      "internationalPhoneNumber": "+55 41 99999-1111",
				      "websiteUri": "https://instagram.com/oficinacentral",
				      "googleMapsUri": "https://maps.google.com/?cid=123",
				      "rating": 4.7,
				      "userRatingCount": 89,
				      "businessStatus": "OPERATIONAL"
				    }
				  ],
				  "nextPageToken": "tok-page-2"
				}
				""";

		mockServer.expect(requestTo("https://places.googleapis.com/v1/places:searchText"))
				.andExpect(method(HttpMethod.POST))
				.andExpect(header("X-Goog-Api-Key", SECRET_KEY))
				.andExpect(header("X-Goog-FieldMask", GooglePlacesClient.FIELD_MASK))
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$.textQuery").value("Oficina mecânica em Curitiba, PR"))
				.andExpect(jsonPath("$.pageSize").value(20))
				.andExpect(jsonPath("$.languageCode").value("pt-BR"))
				.andExpect(jsonPath("$.regionCode").value("BR"))
				.andExpect(jsonPath("$.pageToken").doesNotExist())
				.andRespond(withSuccess(responseJson, MediaType.APPLICATION_JSON));

		GooglePlacesClient.SearchTextResult result = client.searchText("Oficina mecânica", "Curitiba, PR", null);

		mockServer.verify();
		assertThat(result.nextPageToken()).isEqualTo("tok-page-2");
		assertThat(result.places()).hasSize(1);
		GooglePlacesClient.PlaceItem place = result.places().get(0);
		assertThat(place.id()).isEqualTo("ChIJ123");
		assertThat(place.displayNameText()).isEqualTo("Oficina Central");
		assertThat(place.primaryTypeText()).isEqualTo("Oficina mecânica");
		assertThat(place.rating()).isEqualTo(4.7);
		assertThat(place.userRatingCount()).isEqualTo(89);
		assertThat(place.businessStatus()).isEqualTo("OPERATIONAL");
	}

	@Test
	void searchText_comPageToken_deveIncluirTokenNaRequisicao() {
		mockServer.expect(requestTo("https://places.googleapis.com/v1/places:searchText"))
				.andExpect(method(HttpMethod.POST))
				.andExpect(jsonPath("$.pageToken").value("tok-page-2"))
				.andRespond(withSuccess("{\"places\":[]}", MediaType.APPLICATION_JSON));

		GooglePlacesClient.SearchTextResult result = client.searchText("Padaria", "São Paulo", "tok-page-2");

		mockServer.verify();
		assertThat(result.places()).isEmpty();
		assertThat(result.nextPageToken()).isNull();
	}

	@Test
	void searchText_erro403Ou429Ou400_deveTraduzirStatusSemVazarChave() {
		mockServer.expect(requestTo("https://places.googleapis.com/v1/places:searchText"))
				.andRespond(withStatus(HttpStatus.FORBIDDEN)
						.contentType(MediaType.APPLICATION_JSON)
						.body("{\"error\":{\"message\":\"API key " + SECRET_KEY + " invalid\"}}"));

		assertThatThrownBy(() -> client.searchText("Padaria", "São Paulo", null))
				.isInstanceOf(ResponseStatusException.class)
				.satisfies(ex -> {
					ResponseStatusException rse = (ResponseStatusException) ex;
					assertThat(rse.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
					assertThat(rse.getReason()).doesNotContain(SECRET_KEY);
				});

		mockServer.reset();
		mockServer.expect(requestTo("https://places.googleapis.com/v1/places:searchText"))
				.andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

		assertThatThrownBy(() -> client.searchText("Padaria", "São Paulo", null))
				.isInstanceOf(ResponseStatusException.class)
				.satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
						.isEqualTo(HttpStatus.TOO_MANY_REQUESTS));

		mockServer.reset();
		mockServer.expect(requestTo("https://places.googleapis.com/v1/places:searchText"))
				.andRespond(withStatus(HttpStatus.BAD_REQUEST));

		assertThatThrownBy(() -> client.searchText("Padaria", "São Paulo", "token-expirado"))
				.isInstanceOf(ResponseStatusException.class)
				.satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
						.isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@Test
	void searchText_comCamposExtrasEChaveComQuebraDeLinha_deveIgnorarCamposDesconhecidosETrimarChave() {
		RadarProperties props = new RadarProperties();
		props.setApiKey("  " + SECRET_KEY + "\n");
		props.setBaseUrl("https://places.googleapis.com/");
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		GooglePlacesClient clientComNewline = new GooglePlacesClient(props, builder);

		String responseJson = """
				{
				  "places": [
				    {
				      "id": "ChIJ999",
				      "displayName": { "text": "Padaria Sol", "languageCode": "pt-BR", "extra": true },
				      "businessStatus": "OPERATIONAL",
				      "unknownFutureField": { "nested": 123 }
				    }
				  ],
				  "routingSummaries": []
				}
				""";

		server.expect(requestTo("https://places.googleapis.com/v1/places:searchText"))
				.andExpect(header("X-Goog-Api-Key", SECRET_KEY))
				.andRespond(withSuccess(responseJson, MediaType.APPLICATION_JSON));

		GooglePlacesClient.SearchTextResult result = clientComNewline.searchText("Padaria", "Curitiba", null);

		server.verify();
		assertThat(result.places()).hasSize(1);
		assertThat(result.places().get(0).id()).isEqualTo("ChIJ999");
		assertThat(result.places().get(0).displayNameText()).isEqualTo("Padaria Sol");
	}

	@Test
	void searchText_erro403Estruturado_deveRegistrarStatusEReasonSemVazarMensagemNemChave(CapturedOutput output) {
		String errorBody = """
				{
				  "error": {
				    "code": 403,
				    "message": "API key %s denied from IP 203.0.113.10",
				    "status": "PERMISSION_DENIED",
				    "details": [
				      {
				        "@type": "type.googleapis.com/google.rpc.ErrorInfo",
				        "reason": "API_KEY_IP_ADDRESS_BLOCKED",
				        "metadata": { "key": "%s" }
				      }
				    ]
				  }
				}
				""".formatted(SECRET_KEY, SECRET_KEY);

		mockServer.expect(requestTo("https://places.googleapis.com/v1/places:searchText"))
				.andRespond(withStatus(HttpStatus.FORBIDDEN)
						.contentType(MediaType.APPLICATION_JSON)
						.body(errorBody));

		assertThatThrownBy(() -> client.searchText("Padaria", "Curitiba", null))
				.isInstanceOf(ResponseStatusException.class)
				.satisfies(ex -> {
					ResponseStatusException rse = (ResponseStatusException) ex;
					assertThat(rse.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
					assertThat(rse.getReason()).doesNotContain(SECRET_KEY);
					assertThat(rse.getReason()).doesNotContain("203.0.113.10");
				});

		String logs = output.getAll();
		assertThat(logs).contains("HTTP 403");
		assertThat(logs).contains("PERMISSION_DENIED");
		assertThat(logs).contains("API_KEY_IP_ADDRESS_BLOCKED");
		assertThat(logs).doesNotContain(SECRET_KEY);
		assertThat(logs).doesNotContain("203.0.113.10");
	}
}
