package com.andreyferraz.gestao.module.lead;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record LeadRequest(
		@NotBlank(message = "O nome do lead é obrigatório.")
		@Size(max = 200, message = "Nome do lead deve ter no máximo 200 caracteres.")
		String nome,

		@NotBlank(message = "O telefone do lead é obrigatório.")
		@Size(max = 60, message = "Telefone do lead deve ter no máximo 60 caracteres.")
		String telefone,

		@NotNull(message = "O orçamento de desenvolvimento é obrigatório.")
		@DecimalMin(value = "0.00", message = "O orçamento de desenvolvimento não pode ser negativo.")
		BigDecimal orcamentoDesenvolvimento,

		@NotNull(message = "O orçamento de manutenção/hospedagem é obrigatório.")
		@DecimalMin(value = "0.00", message = "O orçamento de manutenção/hospedagem não pode ser negativo.")
		BigDecimal orcamentoManutencaoHospedagem,

		@Size(max = 5000, message = "Observações excedem o tamanho permitido.")
		String observacoes,

		@Pattern(
				regexp = "^(|MUITO_DISTANTE|POUCO_PROVAVEL|EM_NEGOCIACAO|MUITO_PROVAVEL|CERTEZA_100)$",
				message = "Nível de fechamento inválido.")
		String nivelFechamento) {

	public Lead toEntity() {
		String nivelNormalizado = (nivelFechamento == null || nivelFechamento.isBlank()) ? null : nivelFechamento;
		return new Lead(
				null,
				nome != null ? nome.trim() : null,
				telefone != null ? telefone.trim() : null,
				orcamentoDesenvolvimento,
				orcamentoManutencaoHospedagem,
				observacoes != null ? observacoes.trim() : null,
				nivelNormalizado,
				null,
				null);
	}
}
