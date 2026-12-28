package com.andreyferraz.gestao.module.radar;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.andreyferraz.gestao.core.security.LoginRateLimiter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/radar")
@RequiredArgsConstructor
public class RadarController {

	private final RadarService radarService;

	@GetMapping("/status")
	public ResponseEntity<RadarDtos.RadarStatusResponse> status() {
		return ResponseEntity.ok(radarService.obterStatus());
	}

	@PostMapping("/buscar")
	public ResponseEntity<RadarDtos.RadarBuscaResponse> buscar(
			@Valid @RequestBody RadarDtos.RadarBuscaRequest request,
			Authentication authentication,
			HttpServletRequest httpRequest) {
		String usuario = extrairUsuario(authentication);
		String ip = LoginRateLimiter.extractClientIp(httpRequest);
		return ResponseEntity.ok(radarService.buscar(request, usuario, ip));
	}

	@PostMapping("/importar")
	public ResponseEntity<RadarDtos.RadarImportarResponse> importar(
			@Valid @RequestBody RadarDtos.RadarImportarRequest request,
			Authentication authentication,
			HttpServletRequest httpRequest) {
		String usuario = extrairUsuario(authentication);
		String ip = LoginRateLimiter.extractClientIp(httpRequest);
		RadarDtos.RadarImportarResponse response = radarService.importarParaLead(request, usuario, ip);
		URI location = ServletUriComponentsBuilder
				.fromCurrentContextPath()
				.path("/leads/{id}")
				.buildAndExpand(response.lead().getId())
				.toUri();
		return ResponseEntity.created(location).body(response);
	}

	@PostMapping("/descartar")
	public ResponseEntity<RadarDtos.RadarDescarteResponse> descartar(
			@Valid @RequestBody RadarDtos.RadarDescartarRequest request,
			Authentication authentication,
			HttpServletRequest httpRequest) {
		String usuario = extrairUsuario(authentication);
		String ip = LoginRateLimiter.extractClientIp(httpRequest);
		return ResponseEntity.ok(radarService.descartar(request.placeId(), usuario, ip));
	}

	@DeleteMapping("/descartados/{placeId}")
	public ResponseEntity<RadarDtos.RadarDescarteResponse> desfazerDescarte(
			@PathVariable String placeId,
			Authentication authentication,
			HttpServletRequest httpRequest) {
		String usuario = extrairUsuario(authentication);
		String ip = LoginRateLimiter.extractClientIp(httpRequest);
		return ResponseEntity.ok(radarService.desfazerDescarte(placeId, usuario, ip));
	}

	@DeleteMapping("/descartados")
	public ResponseEntity<RadarDtos.RadarDescarteResponse> limparDescartados(
			Authentication authentication,
			HttpServletRequest httpRequest) {
		String usuario = extrairUsuario(authentication);
		String ip = LoginRateLimiter.extractClientIp(httpRequest);
		return ResponseEntity.ok(radarService.limparDescartados(usuario, ip));
	}

	private String extrairUsuario(Authentication authentication) {
		return authentication != null ? authentication.getName() : "admin";
	}
}
