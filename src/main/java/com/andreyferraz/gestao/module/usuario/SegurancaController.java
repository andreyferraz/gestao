package com.andreyferraz.gestao.module.usuario;

import java.util.List;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.andreyferraz.gestao.core.security.LoginRateLimiter;
import com.andreyferraz.gestao.core.security.ProjetoApiTokenService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/seguranca")
@RequiredArgsConstructor
public class SegurancaController {

	static final String SESSION_PENDING_TOTP_SECRET = "gestao.pendingTotpSecret";

	private final Usuario2faService usuario2faService;
	private final UsuarioRepository usuarioRepository;
	private final ProjetoApiTokenService projetoApiTokenService;
	private final SecurityContextRepository securityContextRepository;

	@GetMapping("/status")
	public ResponseEntity<Usuario2faService.Status2fa> obterStatus(Authentication authentication) {
		return ResponseEntity.ok(usuario2faService.obterStatus(authentication.getName()));
	}

	@PostMapping("/2fa/iniciar")
	public ResponseEntity<Usuario2faService.TotpSetupResponse> iniciar2fa(
			Authentication authentication,
			HttpSession session) {
		Usuario2faService.TotpSetupResponse setup = usuario2faService.iniciarSetup(authentication.getName());
		session.setAttribute(SESSION_PENDING_TOTP_SECRET, setup.secret());
		return ResponseEntity.ok(setup);
	}

	@PostMapping("/2fa/confirmar")
	public ResponseEntity<RecoveryCodesResponse> confirmar2fa(
			@Valid @RequestBody ConfirmarTotpRequest request,
			Authentication authentication,
			HttpServletRequest httpRequest,
			HttpServletResponse httpResponse,
			HttpSession session) {
		String pendingSecret = (String) session.getAttribute(SESSION_PENDING_TOTP_SECRET);
		String ip = LoginRateLimiter.extractClientIp(httpRequest);
		List<String> recoveryCodes = usuario2faService.confirmarAtivacao(
				authentication.getName(),
				pendingSecret,
				request.codigo(),
				ip);
		session.removeAttribute(SESSION_PENDING_TOTP_SECRET);

		boolean isPendingSetup = authentication.getAuthorities().stream()
				.anyMatch(a -> "ROLE_PRE_AUTH_2FA_SETUP".equals(a.getAuthority()));
		if (isPendingSetup) {
			String role = usuarioRepository.findByUsername(authentication.getName())
					.map(Usuario::getRole)
					.filter(r -> r != null && !r.isBlank())
					.orElse("ADMIN");
			httpRequest.changeSessionId();
			Authentication promoted = new UsernamePasswordAuthenticationToken(
					authentication.getName(),
					null,
					List.of(new SimpleGrantedAuthority("ROLE_" + role)));
			SecurityContext context = SecurityContextHolder.createEmptyContext();
			context.setAuthentication(promoted);
			SecurityContextHolder.setContext(context);
			securityContextRepository.saveContext(context, httpRequest, httpResponse);
		}

		return ResponseEntity.ok(new RecoveryCodesResponse(recoveryCodes));
	}

	@PostMapping("/2fa/recovery-codes/regenerar")
	public ResponseEntity<RecoveryCodesResponse> regenerarRecoveryCodes(
			Authentication authentication,
			HttpServletRequest httpRequest) {
		String ip = LoginRateLimiter.extractClientIp(httpRequest);
		List<String> codes = usuario2faService.regenerarCodigosRecuperacao(authentication.getName(), ip);
		return ResponseEntity.ok(new RecoveryCodesResponse(codes));
	}

	@GetMapping("/api-tokens")
	public ResponseEntity<List<ProjetoApiTokenService.ApiTokenSummary>> listarApiTokens() {
		return ResponseEntity.ok(projetoApiTokenService.listarTokens());
	}

	@PostMapping("/api-tokens")
	public ResponseEntity<ProjetoApiTokenService.CreatedApiToken> criarApiToken(
			@Valid @RequestBody CriarApiTokenRequest request,
			Authentication authentication,
			HttpServletRequest httpRequest) {
		String ip = LoginRateLimiter.extractClientIp(httpRequest);
		return ResponseEntity.ok(projetoApiTokenService.criarToken(
				request.nome(), authentication.getName(), ip));
	}

	@DeleteMapping("/api-tokens/{id}")
	public ResponseEntity<Void> revogarApiToken(
			@PathVariable UUID id,
			Authentication authentication,
			HttpServletRequest httpRequest) {
		String ip = LoginRateLimiter.extractClientIp(httpRequest);
		projetoApiTokenService.revogarToken(id, authentication.getName(), ip);
		return ResponseEntity.noContent().build();
	}

	public record ConfirmarTotpRequest(
			@NotBlank(message = "Informe o código de 6 dígitos.")
			@Pattern(regexp = "^[0-9]{6}$", message = "O código TOTP deve ter exatamente 6 dígitos.") String codigo) {
	}

	public record CriarApiTokenRequest(
			@NotBlank(message = "Informe um nome identificador para o token.")
			@Size(max = 80, message = "O nome do token deve ter no máximo 80 caracteres.") String nome) {
	}

	public record RecoveryCodesResponse(List<String> recoveryCodes) {
	}
}
