package com.andreyferraz.gestao.core.security;

import java.io.IOException;
import java.util.List;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.andreyferraz.gestao.module.auditoria.AuditService;

public class ProjetoApiTokenFilter extends OncePerRequestFilter {

	public static final String BEARER_AUTH_ATTRIBUTE = "gestao.bearerAuthenticated";
	private static final String BEARER_PREFIX = "Bearer ";

	private final ProjetoApiTokenService tokenService;
	private final AuditService auditService;

	public ProjetoApiTokenFilter(ProjetoApiTokenService tokenService, AuditService auditService) {
		this.tokenService = tokenService;
		this.auditService = auditService;
	}

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {
		if (!isProjetoWriteRequest(request)) {
			filterChain.doFilter(request, response);
			return;
		}

		String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
			filterChain.doFilter(request, response);
			return;
		}

		String token = authHeader.substring(BEARER_PREFIX.length()).trim();
		if (tokenService != null && tokenService.validarBearerToken(token)) {
			UsernamePasswordAuthenticationToken authentication =
					new UsernamePasswordAuthenticationToken(
							"api-projetos",
							null,
							List.of(new SimpleGrantedAuthority("ROLE_API_PROJETOS")));
			SecurityContextHolder.getContext().setAuthentication(authentication);
			request.setAttribute(BEARER_AUTH_ATTRIBUTE, Boolean.TRUE);
			filterChain.doFilter(request, response);
			return;
		}

		SecurityContextHolder.clearContext();
		if (auditService != null) {
			auditService.registrar(
					"API_TOKEN_INVALIDO",
					"anonymous",
					"API_TOKEN",
					null,
					LoginRateLimiter.extractClientIp(request),
					"Tentativa de escrita em /api/projetos com Bearer inválido");
		}
		response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
		response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer realm=\"gestao\"");
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.getWriter().write("{\"status\":401,\"error\":\"Unauthorized\",\"message\":\"Token de API inválido.\"}");
	}

	public static boolean isProjetoWriteRequest(HttpServletRequest request) {
		String method = request.getMethod();
		if (!(HttpMethod.POST.matches(method)
				|| HttpMethod.PUT.matches(method)
				|| HttpMethod.DELETE.matches(method))) {
			return false;
		}
		String path = relativePath(request);
		return "/api/projetos".equals(path) || path.startsWith("/api/projetos/");
	}

	private static String relativePath(HttpServletRequest request) {
		String uri = request.getRequestURI();
		String contextPath = request.getContextPath();
		if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
			return uri.substring(contextPath.length());
		}
		return uri;
	}
}
