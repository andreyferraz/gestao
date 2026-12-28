package com.andreyferraz.gestao.module.cliente;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ClienteRequest(
		@NotBlank(message = "Nome do cliente é obrigatório.")
		@Size(max = 200, message = "Nome do cliente deve ter no máximo 200 caracteres.")
		String nome,

		@Size(max = 120, message = "Contato deve ter no máximo 120 caracteres.")
		String contato,

		@Size(max = 255, message = "Domínio deve ter no máximo 255 caracteres.")
		String dominioAplicacao,

		LocalDate dataVencimentoDominio,

		@Size(max = 10000, message = "Informações úteis excedem o tamanho permitido.")
		String informacoesUteis,

		Boolean atualizarInformacoesUteis,

		@DecimalMin(value = "0.00", message = "Valor mensal não pode ser negativo.")
		BigDecimal valorMensal,

		Integer ativo,

		UUID vendedorId,

		@Size(max = 120, message = "Cidade deve ter no máximo 120 caracteres.")
		String cidade) {

	public Cliente toEntity() {
		return new Cliente(
				null,
				nome != null ? nome.trim() : null,
				contato != null ? contato.trim() : null,
				dominioAplicacao != null ? dominioAplicacao.trim() : null,
				dataVencimentoDominio,
				informacoesUteis,
				valorMensal,
				ativo,
				vendedorId,
				null,
				cidade != null ? cidade.trim() : null);
	}
}
