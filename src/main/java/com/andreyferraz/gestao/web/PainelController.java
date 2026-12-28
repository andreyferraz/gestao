package com.andreyferraz.gestao.web;

import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import com.andreyferraz.gestao.module.chamado.ChamadoService;

import lombok.RequiredArgsConstructor;

@Controller
@RequestMapping("/painel")
@RequiredArgsConstructor
public class PainelController {

	private final ChamadoService chamadoService;

	@ModelAttribute("username")
	public String username(Authentication authentication) {
		return authentication != null ? authentication.getName() : "Admin";
	}

	@ModelAttribute("chamadosAbertosCount")
	public long chamadosAbertosCount(Authentication authentication) {
		boolean isAdmin = authentication != null && authentication.getAuthorities().stream()
				.anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
		if (!isAdmin) {
			return 0L;
		}
		return chamadoService.contarAbertos();
	}

	@GetMapping({ "", "/", "/resumo" })
	public String resumo() {
		return "pages/resumo/index";
	}

	@GetMapping("/clientes")
	public String clientes() {
		return "pages/clientes/list";
	}

	@GetMapping("/clientes/novo")
	public String novoCliente(Model model) {
		model.addAttribute("modoEdicao", false);
		model.addAttribute("clienteId", "");
		return "pages/clientes/form";
	}

	@GetMapping("/clientes/{id}")
	public String detalheCliente(@PathVariable UUID id, Model model) {
		model.addAttribute("clienteId", id.toString());
		return "pages/clientes/detail";
	}

	@GetMapping("/clientes/{id}/editar")
	public String editarCliente(@PathVariable UUID id, Model model) {
		model.addAttribute("modoEdicao", true);
		model.addAttribute("clienteId", id.toString());
		return "pages/clientes/form";
	}

	@GetMapping("/vendedores")
	public String vendedores() {
		return "pages/vendedores/index";
	}

	@GetMapping("/leads")
	public String leads() {
		return "pages/leads/index";
	}

	@GetMapping("/radar")
	public String radar() {
		return "pages/radar/index";
	}

	@GetMapping("/projetos")
	public String projetos() {
		return "pages/projetos/index";
	}

	@GetMapping("/chamados")
	public String chamados() {
		return "pages/chamados/index";
	}

	@GetMapping("/relatorios")
	public String relatorios() {
		return "pages/relatorios/index";
	}

	@GetMapping("/seguranca")
	public String seguranca(Model model) {
		model.addAttribute("forcedSetup", false);
		return "pages/seguranca/index";
	}

	@GetMapping("/seguranca/2fa-setup")
	public String setup2faObrigatorio(Model model) {
		model.addAttribute("forcedSetup", true);
		return "pages/seguranca/index";
	}
}
