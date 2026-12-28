package com.andreyferraz.gestao.core.security;

import java.io.IOException;
import java.util.Set;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpMethod;
import org.springframework.web.filter.OncePerRequestFilter;

public class SecurityHeadersAndFetchMetadataFilter extends OncePerRequestFilter {

	private static final String CSP_POLICY = String.join("; ",
			"default-src 'self'",
			"script-src 'self'",
			"style-src 'self'",
			"img-src 'self' data: blob:",
			"font-src 'self'",
			"connect-src 'self'",
			"object-src 'none'",
			"base-uri 'none'",
			"frame-ancestors 'none'",
			"form-action 'self'");

	private static final Set<String> SAFE_FETCH_SITES = Set.of("same-origin", "none");
	private static final Set<String> DISALLOWED_NAV_DESTS = Set.of("object", "embed");

	@Override
	protected void doFilterInternal(
			HttpServletRequest request,
			HttpServletResponse response,
			FilterChain filterChain) throws ServletException, IOException {
		String path = relativePath(request);

		response.addHeader("Vary", "Sec-Fetch-Dest, Sec-Fetch-Mode, Sec-Fetch-Site");

		if (shouldBlockCrossSiteFetchMetadata(request, path)) {
			response.setStatus(HttpServletResponse.SC_FORBIDDEN);
			return;
		}

		applySecurityHeaders(request, response, path);
		filterChain.doFilter(request, response);
	}

	private boolean shouldBlockCrossSiteFetchMetadata(HttpServletRequest request, String path) {
		String fetchSite = request.getHeader("Sec-Fetch-Site");
		if (fetchSite == null || fetchSite.isBlank()) {
			return false;
		}
		if (SAFE_FETCH_SITES.contains(fetchSite)) {
			return false;
		}

		// Portfólio público consome GET/HEAD/OPTIONS /api/projetos/** cross-site
		if (isPublicProjetosRead(request, path)) {
			return false;
		}

		// Navegação top-level GET (clique em link/bookmark)
		String mode = request.getHeader("Sec-Fetch-Mode");
		String dest = request.getHeader("Sec-Fetch-Dest");
		if (HttpMethod.GET.matches(request.getMethod())
				&& "navigate".equals(mode)
				&& (dest == null || !DISALLOWED_NAV_DESTS.contains(dest))) {
			return false;
		}

		return true;
	}

	private void applySecurityHeaders(HttpServletRequest request, HttpServletResponse response, String path) {
		response.setHeader("Content-Security-Policy", CSP_POLICY);
		response.setHeader("X-Frame-Options", "DENY");
		response.setHeader("X-Content-Type-Options", "nosniff");
		response.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
		response.setHeader("Permissions-Policy", "camera=(), geolocation=(), microphone=()");
		response.setHeader("Cross-Origin-Opener-Policy", "same-origin-allow-popups");

		boolean isPublicImage = (HttpMethod.GET.matches(request.getMethod()) || HttpMethod.HEAD.matches(request.getMethod()))
				&& path.startsWith("/api/projetos/imagens/");
		response.setHeader("Cross-Origin-Resource-Policy", isPublicImage ? "cross-origin" : "same-origin");

		if (request.isSecure()) {
			response.setHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
		}

		if (isPrivateSensitiveEndpoint(path)) {
			response.setHeader("Cache-Control", "no-store, max-age=0");
			response.setHeader("Pragma", "no-cache");
		}
	}

	private boolean isPublicProjetosRead(HttpServletRequest request, String path) {
		boolean safeMethod = HttpMethod.GET.matches(request.getMethod())
				|| HttpMethod.HEAD.matches(request.getMethod())
				|| HttpMethod.OPTIONS.matches(request.getMethod());
		return safeMethod && ("/api/projetos".equals(path) || path.startsWith("/api/projetos/"));
	}

	private boolean isPrivateSensitiveEndpoint(String path) {
		return path.startsWith("/clientes")
				|| path.startsWith("/leads")
				|| path.startsWith("/vendedores")
				|| path.startsWith("/chamados")
				|| path.startsWith("/movimentacoes")
				|| path.startsWith("/relatorios")
				|| path.startsWith("/resumo")
				|| path.startsWith("/radar")
				|| path.startsWith("/auditoria")
				|| path.startsWith("/seguranca");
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
