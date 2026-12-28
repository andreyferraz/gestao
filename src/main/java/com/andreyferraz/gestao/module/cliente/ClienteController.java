package com.andreyferraz.gestao.module.cliente;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.andreyferraz.gestao.core.security.LoginRateLimiter;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/clientes")
@RequiredArgsConstructor
public class ClienteController {

	private final ClienteService clienteService;

	@PostMapping
	public ResponseEntity<ClienteResponse> criar(
			@Valid @RequestBody ClienteRequest request,
			Authentication authentication,
			HttpServletRequest httpRequest) {
		String usuario = authentication != null ? authentication.getName() : "admin";
		String ip = LoginRateLimiter.extractClientIp(httpRequest);
		Cliente clienteCriado = clienteService.criar(request.toEntity(), usuario, ip);
		URI location = ServletUriComponentsBuilder
				.fromCurrentRequest()
				.path("/{id}")
				.buildAndExpand(clienteCriado.getId())
				.toUri();
		return ResponseEntity.created(location).body(clienteService.paraResponse(clienteCriado));
	}

	@GetMapping
	public ResponseEntity<List<ClienteResponse>> listarTodos() {
		return ResponseEntity.ok(clienteService.listarResponses());
	}

	@GetMapping("/dashboard")
	public ResponseEntity<List<ClienteDashboardDto>> listarDashboard() {
		return ResponseEntity.ok(clienteService.listarResumoDashboard());
	}

	@GetMapping("/{id}")
	public ResponseEntity<ClienteResponse> buscarPorId(@PathVariable UUID id) {
		return ResponseEntity.ok(clienteService.buscarResponsePorId(id));
	}

	@GetMapping("/{id}/informacoes-uteis")
	public ResponseEntity<ClienteSegredoResponse> revelarInformacoesUteis(
			@PathVariable UUID id,
			Authentication authentication,
			HttpServletRequest httpRequest) {
		String usuario = authentication != null ? authentication.getName() : "admin";
		String ip = LoginRateLimiter.extractClientIp(httpRequest);
		String segredo = clienteService.revelarInformacoesUteis(id, usuario, ip);
		return ResponseEntity.ok()
				.header("Cache-Control", "no-store, max-age=0")
				.body(new ClienteSegredoResponse(segredo));
	}

	@PutMapping("/{id}")
	public ResponseEntity<ClienteResponse> atualizar(
			@PathVariable UUID id,
			@Valid @RequestBody ClienteRequest request,
			Authentication authentication,
			HttpServletRequest httpRequest) {
		String usuario = authentication != null ? authentication.getName() : "admin";
		String ip = LoginRateLimiter.extractClientIp(httpRequest);
		boolean atualizarSegredo = request.atualizarInformacoesUteis() != null
				? request.atualizarInformacoesUteis()
				: request.informacoesUteis() != null;
		Cliente atualizado = clienteService.atualizar(id, request.toEntity(), atualizarSegredo, usuario, ip);
		return ResponseEntity.ok(clienteService.paraResponse(atualizado));
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> remover(
			@PathVariable UUID id,
			Authentication authentication,
			HttpServletRequest httpRequest) {
		String usuario = authentication != null ? authentication.getName() : "admin";
		String ip = LoginRateLimiter.extractClientIp(httpRequest);
		clienteService.remover(id, usuario, ip);
		return ResponseEntity.noContent().build();
	}
}
