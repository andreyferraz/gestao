package com.andreyferraz.gestao.module.radar;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import com.andreyferraz.gestao.module.lead.Lead;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class RadarDtos {

	public static final String PLACE_ID_REGEX = "^[A-Za-z0-9_\\-:/]+$";

	private RadarDtos() {
	}

	public record RadarStatusResponse(
			String mesAno,
			int usadas,
			int limite,
			int restantes,
			int percentualUso,
			boolean alertaAtivo,
			boolean bloqueado,
			boolean apiConfigurada,
			long descartadosCount) {
	}

	public record RadarBuscaRequest(
			@NotBlank(message = "Informe o nicho ou segmento para buscar.")
			@Size(max = 120, message = "O nicho deve ter no máximo 120 caracteres.")
			String nicho,

			@NotBlank(message = "Informe a cidade ou região para buscar.")
			@Size(max = 120, message = "A cidade/região deve ter no máximo 120 caracteres.")
			String cidade,

			@Min(value = 1, message = "A página deve estar entre 1 e 3.")
			@Max(value = 3, message = "O máximo permitido é 3 páginas (60 resultados) por consulta.")
			Integer pagina,

			@Size(max = 1024, message = "Token de paginação inválido.")
			String pageToken) {

		public int paginaEfetiva() {
			return pagina == null ? 1 : pagina;
		}
	}

	public record RadarDuplicataDto(
			String tipo,
			UUID id,
			String nome,
			String motivo) {
	}

	public record RadarLeadCandidatoDto(
			String placeId,
			String nome,
			String categoria,
			String endereco,
			String telefone,
			String telefoneInternacional,
			Double nota,
			Integer totalAvaliacoes,
			String motivoSemSite,
			String websiteSocialUrl,
			String googleMapsUrl,
			String whatsappUrl,
			String statusTriagem,
			UUID leadId,
			List<RadarDuplicataDto> possiveisDuplicatas,
			String observacoesSugeridas) {
	}

	public record RadarResumoPaginaDto(
			int pagina,
			int totalAnalisadosNaPagina,
			int totalQualificadosNaPagina,
			int fechadosIgnorados,
			int comSiteProprioIgnorados,
			int jaTriadosNaPagina) {
	}

	public record RadarBuscaResponse(
			List<RadarLeadCandidatoDto> itens,
			RadarResumoPaginaDto resumoPagina,
			String nextPageToken,
			int paginaAtual,
			int maxPaginas,
			boolean temMaisPaginas,
			String nichoConsultado,
			String cidadeConsultada,
			RadarStatusResponse cota) {
	}

	public record RadarImportarRequest(
			@NotBlank(message = "O identificador do local (placeId) é obrigatório.")
			@Size(max = 256, message = "placeId excede o tamanho permitido.")
			@Pattern(regexp = PLACE_ID_REGEX, message = "placeId contém caracteres inválidos.")
			String placeId,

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

		public Lead toLeadEntity() {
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

	public record RadarDescartarRequest(
			@NotBlank(message = "O identificador do local (placeId) é obrigatório.")
			@Size(max = 256, message = "placeId excede o tamanho permitido.")
			@Pattern(regexp = PLACE_ID_REGEX, message = "placeId contém caracteres inválidos.")
			String placeId) {
	}

	public record RadarImportarResponse(
			Lead lead,
			RadarStatusResponse status) {
	}

	public record RadarDescarteResponse(
			long descartadosCount,
			int removidos) {
	}
}
