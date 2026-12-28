package com.andreyferraz.gestao.config;

import java.io.IOException;
import java.util.List;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.OncePerRequestFilter;

import com.andreyferraz.gestao.core.security.LoginRateLimiter;
import com.andreyferraz.gestao.core.security.ProjetoApiTokenFilter;
import com.andreyferraz.gestao.core.security.ProjetoApiTokenService;
import com.andreyferraz.gestao.core.security.SecurityHeadersAndFetchMetadataFilter;
import com.andreyferraz.gestao.module.auditoria.AuditService;
import com.andreyferraz.gestao.module.usuario.Usuario;
import com.andreyferraz.gestao.module.usuario.UsuarioRepository;

@Configuration
public class SecurityConfig {

	public static final String ROLE_PRE_AUTH_2FA = "ROLE_PRE_AUTH_2FA";
	public static final String ROLE_PRE_AUTH_2FA_SETUP = "ROLE_PRE_AUTH_2FA_SETUP";

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	UserDetailsService userDetailsService(UsuarioRepository usuarioRepository) {
		return username -> usuarioRepository.findByUsername(username)
				.map(this::toUserDetails)
				.orElseThrow(() -> new UsernameNotFoundException("Usuario nao encontrado."));
	}

	@Bean
	SecurityContextRepository securityContextRepository() {
		return new HttpSessionSecurityContextRepository();
	}

	@Bean
	AuthenticationEntryPoint apiBearerAuthenticationEntryPoint() {
		return (request, response, authException) -> {
			response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
			response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer realm=\"gestao\"");
			response.setContentType(MediaType.APPLICATION_JSON_VALUE);
			response.getWriter().write(
					"{\"status\":401,\"error\":\"Unauthorized\",\"message\":\"Autenticacao necessaria para modificar recursos da API.\"}");
		};
	}

	@Bean
	SecurityFilterChain securityFilterChain(
			HttpSecurity http,
			AuthenticationEntryPoint apiBearerAuthenticationEntryPoint,
			UsuarioRepository usuarioRepository,
			SecurityContextRepository securityContextRepository,
			ObjectProvider<ProjetoApiTokenService> tokenServiceProvider,
			ObjectProvider<LoginRateLimiter> rateLimiterProvider,
			ObjectProvider<AuditService> auditServiceProvider,
			@Value("${app.security.totp.required:false}") boolean totpRequired) {

		RequestMatcher apiRequest = request -> {
			String uri = request.getRequestURI();
			String ctx = request.getContextPath() == null ? "" : request.getContextPath();
			return uri.startsWith(ctx + "/api/");
		};
		RequestMatcher bearerAuthenticatedWrite = request ->
				Boolean.TRUE.equals(request.getAttribute(ProjetoApiTokenFilter.BEARER_AUTH_ATTRIBUTE))
						&& ProjetoApiTokenFilter.isProjetoWriteRequest(request);

		ProjetoApiTokenService tokenService = tokenServiceProvider.getIfAvailable();
		LoginRateLimiter rateLimiter = rateLimiterProvider.getIfAvailable(() -> new LoginRateLimiter(5, 15));
		AuditService auditService = auditServiceProvider.getIfAvailable();

		SecurityHeadersAndFetchMetadataFilter headersAndFetchMetadataFilter =
				new SecurityHeadersAndFetchMetadataFilter();
		ProjetoApiTokenFilter projetoApiTokenFilter =
				new ProjetoApiTokenFilter(tokenService, auditService);
		OncePerRequestFilter loginRateLimitFilter =
				createLoginRateLimitFilter(rateLimiter, auditService);

		http
				.cors(Customizer.withDefaults())
				.securityContext(ctx -> ctx.securityContextRepository(securityContextRepository))
				.addFilterBefore(headersAndFetchMetadataFilter, CsrfFilter.class)
				.addFilterBefore(projetoApiTokenFilter, CsrfFilter.class)
				.addFilterBefore(loginRateLimitFilter, UsernamePasswordAuthenticationFilter.class)
				.csrf(csrf -> csrf
						.ignoringRequestMatchers(bearerAuthenticatedWrite)
						.withObjectPostProcessor(new ObjectPostProcessor<CsrfFilter>() {
							@Override
							public <O extends CsrfFilter> O postProcess(O filter) {
								filter.setAccessDeniedHandler(apiCsrfAccessDeniedHandler(
										apiRequest,
										apiBearerAuthenticationEntryPoint));
								return filter;
							}
						}))
				.authorizeHttpRequests(auth -> auth
						.requestMatchers(HttpMethod.GET, "/api/projetos", "/api/projetos/**")
						.permitAll()
						.requestMatchers(HttpMethod.HEAD, "/api/projetos", "/api/projetos/**")
						.permitAll()
						.requestMatchers(HttpMethod.POST, "/api/projetos")
						.hasAnyRole("ADMIN", "API_PROJETOS")
						.requestMatchers(HttpMethod.PUT, "/api/projetos/**")
						.hasAnyRole("ADMIN", "API_PROJETOS")
						.requestMatchers(HttpMethod.DELETE, "/api/projetos/**")
						.hasAnyRole("ADMIN", "API_PROJETOS")
						.requestMatchers(
								"/login", "/error", "/css/**", "/js/**", "/vendor/**",
								"/images/**", "/favicon.ico")
						.permitAll()
						.requestMatchers("/login/2fa")
						.hasRole("PRE_AUTH_2FA")
						.requestMatchers("/painel/seguranca/2fa-setup", "/seguranca/2fa/iniciar",
								"/seguranca/2fa/confirmar", "/seguranca/status")
						.hasAnyRole("ADMIN", "PRE_AUTH_2FA_SETUP")
						.requestMatchers(HttpMethod.POST, "/logout")
						.authenticated()
						.anyRequest().hasRole("ADMIN"))
				.exceptionHandling(exceptions -> exceptions
						.defaultAuthenticationEntryPointFor(
								apiBearerAuthenticationEntryPoint,
								apiRequest))
				.sessionManagement(session -> session
						.sessionFixation(fixation -> fixation.changeSessionId())
						.invalidSessionUrl("/login?expired"))
				.formLogin(form -> form
						.loginPage("/login")
						.successHandler(createLoginSuccessHandler(
								usuarioRepository,
								securityContextRepository,
								rateLimiter,
								auditService,
								totpRequired))
						.failureHandler(createLoginFailureHandler(rateLimiter, auditService))
						.permitAll())
				.logout(logout -> logout
						.addLogoutHandler((request, response, authentication) ->
								response.setHeader("Clear-Site-Data", "\"cookies\", \"cache\""))
						.deleteCookies("JSESSIONID", "__Secure-GESTAO_SESSION")
						.invalidateHttpSession(true)
						.logoutSuccessUrl("/login?logout")
						.permitAll());

		return http.build();
	}

	@Bean
	CorsConfigurationSource corsConfigurationSource(
			@Value("${app.cors.allowed-origins:https://www.andreyferraz.com.br,https://andreyferraz.github.io}")
			List<String> allowedOrigins) {
		CorsConfiguration configuration = new CorsConfiguration();
		configuration.setAllowedOrigins(allowedOrigins);
		configuration.setAllowedMethods(List.of(
				HttpMethod.GET.name(),
				HttpMethod.HEAD.name(),
				HttpMethod.OPTIONS.name()));
		configuration.setAllowedHeaders(List.of(
				HttpHeaders.ACCEPT,
				HttpHeaders.CONTENT_TYPE));
		configuration.setAllowCredentials(false);

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/api/projetos", configuration);
		source.registerCorsConfiguration("/api/projetos/**", configuration);
		return source;
	}

	private OncePerRequestFilter createLoginRateLimitFilter(
			LoginRateLimiter rateLimiter,
			AuditService auditService) {
		return new OncePerRequestFilter() {
			@Override
			protected void doFilterInternal(
					HttpServletRequest request,
					HttpServletResponse response,
					FilterChain filterChain) throws ServletException, IOException {
				String path = relativePath(request);
				if (HttpMethod.POST.matches(request.getMethod()) && "/login".equals(path)) {
					String ip = LoginRateLimiter.extractClientIp(request);
					String username = safeUsername(request.getParameter("username"));
					if (rateLimiter.isBlocked(ip) || (!username.isEmpty() && rateLimiter.isBlocked(ip + ":" + username))) {
						if (auditService != null) {
							auditService.registrar("LOGIN_BLOQUEADO", username, "USUARIO", null, ip,
									"Bloqueado por excesso de tentativas de login");
						}
						response.sendRedirect(request.getContextPath() + "/login?locked");
						return;
					}
				}
				filterChain.doFilter(request, response);
			}
		};
	}

	private AuthenticationSuccessHandler createLoginSuccessHandler(
			UsuarioRepository usuarioRepository,
			SecurityContextRepository securityContextRepository,
			LoginRateLimiter rateLimiter,
			AuditService auditService,
			boolean totpRequired) {
		return (request, response, authentication) -> {
			String ip = LoginRateLimiter.extractClientIp(request);
			String username = authentication.getName();
			rateLimiter.recordSuccess(ip + ":" + username);
			rateLimiter.recordSuccess(ip);

			Usuario usuario = usuarioRepository.findByUsername(username).orElse(null);
			if (usuario != null && usuario.isTotpAtivo()) {
				substituirAutoridadeNaSessao(request, response, securityContextRepository,
						authentication, ROLE_PRE_AUTH_2FA);
				if (auditService != null) {
					auditService.registrar("LOGIN_SENHA_OK", username, "USUARIO",
							usuario.getId().toString(), ip, "Aguardando verificação 2FA");
				}
				response.sendRedirect(request.getContextPath() + "/login/2fa");
				return;
			}

			if (totpRequired) {
				substituirAutoridadeNaSessao(request, response, securityContextRepository,
						authentication, ROLE_PRE_AUTH_2FA_SETUP);
				if (auditService != null) {
					auditService.registrar("LOGIN_AGUARDANDO_SETUP_2FA", username, "USUARIO",
							usuario != null ? usuario.getId().toString() : null, ip,
							"Configuração obrigatória de 2FA pendente");
				}
				response.sendRedirect(request.getContextPath() + "/painel/seguranca/2fa-setup");
				return;
			}

			if (auditService != null) {
				auditService.registrar("LOGIN_SUCESSO", username, "USUARIO",
						usuario != null ? usuario.getId().toString() : null, ip, "Login administrativo concluído");
			}
			response.sendRedirect(request.getContextPath() + "/painel/resumo");
		};
	}

	private AuthenticationFailureHandler createLoginFailureHandler(
			LoginRateLimiter rateLimiter,
			AuditService auditService) {
		return (request, response, exception) -> {
			String ip = LoginRateLimiter.extractClientIp(request);
			String username = safeUsername(request.getParameter("username"));
			rateLimiter.recordFailure(ip);
			if (!username.isEmpty()) {
				rateLimiter.recordFailure(ip + ":" + username);
			}
			if (auditService != null) {
				auditService.registrar("LOGIN_FALHA", username.isEmpty() ? "desconhecido" : username,
						"USUARIO", null, ip, "Credenciais inválidas");
			}
			boolean blocked = rateLimiter.isBlocked(ip)
					|| (!username.isEmpty() && rateLimiter.isBlocked(ip + ":" + username));
			String query = blocked ? "?locked" : "?error";
			response.sendRedirect(request.getContextPath() + "/login" + query);
		};
	}

	private void substituirAutoridadeNaSessao(
			HttpServletRequest request,
			HttpServletResponse response,
			SecurityContextRepository securityContextRepository,
			Authentication original,
			String authority) {
		Authentication partial = new UsernamePasswordAuthenticationToken(
				original.getName(),
				null,
				List.of(new SimpleGrantedAuthority(authority)));
		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(partial);
		SecurityContextHolder.setContext(context);
		securityContextRepository.saveContext(context, request, response);
	}

	private AccessDeniedHandler apiCsrfAccessDeniedHandler(
			RequestMatcher apiRequest,
			AuthenticationEntryPoint apiBearerAuthenticationEntryPoint) {
		AuthenticationTrustResolver trustResolver = new AuthenticationTrustResolverImpl();
		AccessDeniedHandler defaultAccessDeniedHandler = new AccessDeniedHandlerImpl();

		return (request, response, accessDeniedException) -> {
			Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
			boolean unauthenticated = authentication == null || trustResolver.isAnonymous(authentication);

			if (apiRequest.matches(request) && unauthenticated) {
				apiBearerAuthenticationEntryPoint.commence(request, response, null);
				return;
			}
			defaultAccessDeniedHandler.handle(request, response, accessDeniedException);
		};
	}

	private UserDetails toUserDetails(Usuario usuario) {
		String role = usuario.getRole() == null || usuario.getRole().isBlank() ? "USER" : usuario.getRole();
		boolean disabled = usuario.getAtivo() == null || usuario.getAtivo() != 1;
		return User.withUsername(usuario.getUsername())
				.password(usuario.getSenha())
				.roles(role)
				.disabled(disabled)
				.build();
	}

	private static String relativePath(HttpServletRequest request) {
		String uri = request.getRequestURI();
		String contextPath = request.getContextPath();
		if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
			return uri.substring(contextPath.length());
		}
		return uri;
	}

	private static String safeUsername(String raw) {
		if (raw == null) {
			return "";
		}
		return raw.trim().toLowerCase();
	}
}
