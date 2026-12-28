package com.andreyferraz.gestao.module.vendedor;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VendedorRequest(
		@NotBlank(message = "O nome do vendedor é obrigatório.")
		@Size(max = 200, message = "Nome do vendedor deve ter no máximo 200 caracteres.")
		String nome,

		@NotBlank(message = "O telefone do vendedor é obrigatório.")
		@Size(max = 60, message = "Telefone do vendedor deve ter no máximo 60 caracteres.")
		String telefone,

		@Email(message = "E-mail inválido.")
		@Size(max = 160, message = "E-mail deve ter no máximo 160 caracteres.")
		String email,

		Integer ativo) {

	public Vendedor toEntity() {
		String emailLimpo = (email == null || email.isBlank()) ? null : email.trim();
		return new Vendedor(
				null,
				nome != null ? nome.trim() : null,
				telefone != null ? telefone.trim() : null,
				emailLimpo,
				ativo);
	}
}
