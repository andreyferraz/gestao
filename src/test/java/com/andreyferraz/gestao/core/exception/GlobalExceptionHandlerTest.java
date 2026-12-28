package com.andreyferraz.gestao.core.exception;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

class GlobalExceptionHandlerTest {

	private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

	@Test
	void handleFileUploadException_naoDeveVazarMensagemInternaOuCaminhos() {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/projetos");
		FileUploadException ex = new FileUploadException("Falha em /var/lib/gestao/uploads/tmp123");

		ResponseEntity<GlobalExceptionHandler.ApiError> response =
				handler.handleFileUploadException(ex, request);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().message()).doesNotContain("/var/lib/gestao");
		assertThat(response.getBody().message()).isEqualTo("Erro ao processar o arquivo enviado.");
	}

	@Test
	void handleTypeMismatch_naoDeveRefletirValorBrutoEnviadoPeloCliente() {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/clientes/abc");
		MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException(
				"<script>alert(1)</script>",
				java.util.UUID.class,
				"id",
				null,
				new IllegalArgumentException("bad uuid"));

		ResponseEntity<GlobalExceptionHandler.ApiError> response =
				handler.handleMethodArgumentTypeMismatchException(ex, request);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().message()).doesNotContain("<script>");
		assertThat(response.getBody().message()).contains("id");
	}

	@Test
	void handleResponseStatusException_deveRetornarStatusEMensagemNoFormatoApiError() {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/radar/buscar");
		ResponseStatusException ex = new ResponseStatusException(
				HttpStatus.TOO_MANY_REQUESTS,
				"Limite mensal de requisições do Radar atingido.");

		ResponseEntity<GlobalExceptionHandler.ApiError> response =
				handler.handleResponseStatusException(ex, request);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
		assertThat(response.getBody()).isNotNull();
		assertThat(response.getBody().status()).isEqualTo(429);
		assertThat(response.getBody().message()).isEqualTo("Limite mensal de requisições do Radar atingido.");
		assertThat(response.getBody().path()).isEqualTo("/radar/buscar");
	}
}
