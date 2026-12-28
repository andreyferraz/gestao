package com.andreyferraz.gestao.module.chamado;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/chamados")
@RequiredArgsConstructor
public class ChamadoController {

	private final ChamadoService chamadoService;

	@PostMapping
	public ResponseEntity<Chamado> criar(@Valid @RequestBody ChamadoRequest request) {
		Chamado chamado = new Chamado(null, request.clienteId(), request.descricaoProblema(), request.status());
		Chamado chamadoCriado = chamadoService.criar(chamado);
		URI location = ServletUriComponentsBuilder
				.fromCurrentRequest()
				.path("/{id}")
				.buildAndExpand(chamadoCriado.getId())
				.toUri();
		return ResponseEntity.created(location).body(chamadoCriado);
	}

	@GetMapping
	public ResponseEntity<List<Chamado>> listarTodos(
			@RequestParam(required = false) Chamado.Status status) {
		return ResponseEntity.ok(chamadoService.listar(status));
	}

	@GetMapping("/abertos/count")
	public ResponseEntity<ChamadosAbertosCountResponse> contarAbertos() {
		return ResponseEntity.ok(new ChamadosAbertosCountResponse(chamadoService.contarAbertos()));
	}

	@PutMapping("/{id}/status")
	public ResponseEntity<Chamado> atualizarStatus(
			@PathVariable UUID id,
			@RequestParam Chamado.Status status) {
		return ResponseEntity.ok(chamadoService.atualizarStatus(id, status));
	}

	@PutMapping("/{id}/descricao")
	public ResponseEntity<Chamado> atualizarDescricao(
			@PathVariable UUID id,
			@Valid @RequestBody AtualizarDescricaoRequest request) {
		return ResponseEntity.ok(chamadoService.atualizarDescricao(id, request.descricaoProblema()));
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> remover(@PathVariable UUID id) {
		chamadoService.remover(id);
		return ResponseEntity.noContent().build();
	}

	public record ChamadoRequest(
			@NotNull(message = "Cliente do chamado é obrigatório.") UUID clienteId,
			@NotBlank(message = "Descrição do problema é obrigatória.")
			@Size(max = 5000, message = "Descrição do problema excede o limite permitido.") String descricaoProblema,
			Chamado.Status status) {
	}

	public record AtualizarDescricaoRequest(
			@NotBlank(message = "Descrição do problema é obrigatória.")
			@Size(max = 5000, message = "Descrição do problema excede o limite permitido.") String descricaoProblema) {
	}

	public record ChamadosAbertosCountResponse(long abertos) {
	}
}
