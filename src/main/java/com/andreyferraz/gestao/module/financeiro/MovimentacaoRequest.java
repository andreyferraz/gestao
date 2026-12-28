package com.andreyferraz.gestao.module.financeiro;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record MovimentacaoRequest(
		@NotNull(message = "O tipo da movimentação é obrigatório.")
		Movimentacao.Tipo tipo,

		@NotNull(message = "O valor da movimentação é obrigatório.")
		@DecimalMin(value = "0.01", message = "O valor da movimentação deve ser maior que zero.")
		BigDecimal valor,

		@NotNull(message = "A data de ocorrência é obrigatória.")
		LocalDate dataOcorrencia,

		@Size(max = 500, message = "Descrição deve ter no máximo 500 caracteres.")
		String descricao,

		UUID clienteId) {

	public Movimentacao toEntity() {
		return new Movimentacao(
				null,
				tipo,
				valor,
				dataOcorrencia,
				descricao != null ? descricao.trim() : null,
				clienteId);
	}
}
