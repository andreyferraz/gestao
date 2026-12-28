package com.andreyferraz.gestao.web;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.andreyferraz.gestao.core.security.LoginRateLimiter;
import com.andreyferraz.gestao.module.usuario.Usuario;
import com.andreyferraz.gestao.module.usuario.Usuario2faService;
import com.andreyferraz.gestao.module.usuario.UsuarioRepository;

import lombok.RequiredArgsConstructor;

@Controller
@RequiredArgsConstructor
public class AuthController {

	private final Usuario2faService usuario2faService;
	private final UsuarioRepository usuarioRepository;
	private final LoginRateLimiter loginRateLimiter;
	private final SecurityContextRepository securityContextRepository;

	@GetMapping("/login")
	public String login(
			@RequestParam(required = false) String error,
			@RequestParam(required = false) String logout,
			@RequestParam(required = false) String expired,
			@RequestParam(required = false) String locked,
			Model model) {
		if (error != null) {
			model.addAttribute("errorMessage", "Usuário ou senha inválidos.");
		}
		if (locked != null) {
			model.addAttribute("errorMessage",
					"Muitas tentativas inválidas. Aguarde alguns minutos antes de tentar novamente.");
		}
		if (logout != null) {
			model.addAttribute("successMessage", "Logout realizado com sucesso.");
		}
		if (expired != null) {
			model.addAttribute("errorMessage", "Sua sessão expirou. Entre novamente.");
		}
		return "auth/login";
	}

	@GetMapping("/login/2fa")
	public String totpVerifyPage(
			@RequestParam(required = false) String error,
			@RequestParam(required = false) String locked,
			Model model) {
		if (error != null) {
			model.addAttribute("errorMessage", "Código de verificação ou código de recuperação inválido.");
		}
		if (locked != null) {
			model.addAttribute("errorMessage",
					"Muitas tentativas de 2FA inválidas. Faça login novamente após aguardar.");
		}
		return "auth/totp-verify";
	}

	@PostMapping("/login/2fa")
	public String verificarTotp(
			@RequestParam("code") String code,
			Authentication authentication,
			HttpServletRequest request,
			HttpServletResponse response) {
		if (authentication == null) {
			return "redirect:/login";
		}

		String username = authentication.getName();
		String ip = LoginRateLimiter.extractClientIp(request);
		String key = "2fa:" + ip + ":" + username;

		if (loginRateLimiter.isBlocked(key)) {
			request.getSession(false);
			if (request.getSession(false) != null) {
				request.getSession(false).invalidate();
			}
			SecurityContextHolder.clearContext();
			return "redirect:/login?locked";
		}

		boolean valid = usuario2faService.verificarSegundoFator(username, code, ip);
		if (!valid) {
			loginRateLimiter.recordFailure(key);
			if (loginRateLimiter.isBlocked(key)) {
				if (request.getSession(false) != null) {
					request.getSession(false).invalidate();
				}
				SecurityContextHolder.clearContext();
				return "redirect:/login?locked";
			}
			return "redirect:/login/2fa?error";
		}

		loginRateLimiter.recordSuccess(key);
		String role = usuarioRepository.findByUsername(username)
				.map(Usuario::getRole)
				.filter(r -> r != null && !r.isBlank())
				.orElse("ADMIN");

		request.changeSessionId();
		Authentication fullAuth = new UsernamePasswordAuthenticationToken(
				username,
				null,
				List.of(new SimpleGrantedAuthority("ROLE_" + role)));
		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(fullAuth);
		SecurityContextHolder.setContext(context);
		securityContextRepository.saveContext(context, request, response);

		return "redirect:/painel/resumo";
	}
}
