package com.andreyferraz.gestao.module.cliente;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record ClienteResponse(
		UUID id,
		String nome,
		String contato,
		String dominioAplicacao,
		LocalDate dataVencimentoDominio,
		boolean possuiInformacoesUteis,
		BigDecimal valorMensal,
		Integer ativo,
		UUID vendedorId,
		String vendedorNome,
		String createdAt,
		String cidade) {
}
