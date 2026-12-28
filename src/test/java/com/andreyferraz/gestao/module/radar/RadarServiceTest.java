package com.andreyferraz.gestao.module.radar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.andreyferraz.gestao.module.auditoria.AuditService;
import com.andreyferraz.gestao.module.cliente.Cliente;
import com.andreyferraz.gestao.module.cliente.ClienteRepository;
import com.andreyferraz.gestao.module.lead.Lead;
import com.andreyferraz.gestao.module.lead.LeadRepository;
import com.andreyferraz.gestao.module.lead.LeadService;

@ExtendWith(MockitoExtension.class)
class RadarServiceTest {

	@Mock
	private RadarRepository radarRepository;

	@Mock
	private GooglePlacesClient googlePlacesClient;

	@Mock
	private LeadService leadService;

	@Mock
	private LeadRepository leadRepository;

	@Mock
	private ClienteRepository clienteRepository;

	@Mock
	private AuditService auditService;

	private RadarProperties properties;
	private RadarService service;

	@BeforeEach
	void setUp() {
		properties = new RadarProperties();
		properties.setApiKey("test-key");
		properties.setMonthlyLimit(100);
		properties.setWarningThresholdPercent(80);
		Clock fixedClock = Clock.fixed(Instant.parse("2026-12-28T15:00:00Z"), ZoneOffset.UTC);
		service = new RadarService(
				properties,
				radarRepository,
				googlePlacesClient,
				leadService,
				leadRepository,
				clienteRepository,
				auditService,
				fixedClock);
	}

	@Test
	void obterStatus_deveCalcularPercentualAlertaEBloqueioCorretamente() {
		when(radarRepository.obterRequisicoesMes("2026-12")).thenReturn(80);
		when(radarRepository.contarDescartados()).thenReturn(3L);

		RadarDtos.RadarStatusResponse status = service.obterStatus();

		assertThat(status.mesAno()).isEqualTo("2026-12");
		assertThat(status.usadas()).isEqualTo(80);
		assertThat(status.limite()).isEqualTo(100);
		assertThat(status.restantes()).isEqualTo(20);
		assertThat(status.percentualUso()).isEqualTo(80);
		assertThat(status.alertaAtivo()).isTrue();
		assertThat(status.bloqueado()).isFalse();
		assertThat(status.apiConfigurada()).isTrue();
		assertThat(status.descartadosCount()).isEqualTo(3L);
	}

	@Test
	void buscar_semApiKeyConfigurada_deveRetornar503SemConsumirCota() {
		properties.setApiKey("   ");
		var request = new RadarDtos.RadarBuscaRequest("Padaria", "Curitiba", 1, null);

		assertThatThrownBy(() -> service.buscar(request, "admin", "127.0.0.1"))
				.isInstanceOf(ResponseStatusException.class)
				.satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
						.isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));

		verify(radarRepository, never()).reservarRequisicaoMensal(any(), eq(100));
		verify(googlePlacesClient, never()).searchText(any(), any(), any());
	}

	@Test
	void buscar_cotaExcedida_deveRetornar429EAuditarBloqueio() {
		when(radarRepository.reservarRequisicaoMensal("2026-12", 100)).thenReturn(OptionalInt.empty());
		var request = new RadarDtos.RadarBuscaRequest("Dentista", "Curitiba", 1, null);

		assertThatThrownBy(() -> service.buscar(request, "admin", "127.0.0.1"))
				.isInstanceOf(ResponseStatusException.class)
				.satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
						.isEqualTo(HttpStatus.TOO_MANY_REQUESTS));

		verify(googlePlacesClient, never()).searchText(any(), any(), any());
		verify(auditService).registrar(eq("RADAR_COTA_BLOQUEADA"), eq("admin"), eq("RADAR"),
				eq("2026-12"), eq("127.0.0.1"), contains("100"));
	}

	@Test
	void buscar_paginaInconsistenteComPageToken_deveRejeitarSemConsumirCota() {
		var pagina2SemToken = new RadarDtos.RadarBuscaRequest("Dentista", "Curitiba", 2, "");
		assertThatThrownBy(() -> service.buscar(pagina2SemToken, "admin", "127.0.0.1"))
				.isInstanceOf(IllegalArgumentException.class);

		var pagina1ComToken = new RadarDtos.RadarBuscaRequest("Dentista", "Curitiba", 1, "tok");
		assertThatThrownBy(() -> service.buscar(pagina1ComToken, "admin", "127.0.0.1"))
				.isInstanceOf(IllegalArgumentException.class);

		verify(radarRepository, never()).reservarRequisicaoMensal(any(), eq(100));
	}

	@Test
	void buscar_deveFiltrarFechadosESiteProprioDetectarDuplicataECortarTokenNaPagina3() {
		when(radarRepository.reservarRequisicaoMensal("2026-12", 100)).thenReturn(OptionalInt.of(12));
		when(radarRepository.contarDescartados()).thenReturn(1L);

		var fechado = new GooglePlacesClient.PlaceItem(
				"p-closed", new GooglePlacesClient.LocalizedText("Fechada", "pt-BR"), null,
				"Rua 1", null, null, null, null, 4.0, 10, "CLOSED_PERMANENTLY");
		var comSite = new GooglePlacesClient.PlaceItem(
				"p-site", new GooglePlacesClient.LocalizedText("Com Site", "pt-BR"), null,
				"Rua 2", "(41) 91111-1111", null, "https://comsite.com.br", "https://maps.google.com/?cid=2",
				4.5, 50, "OPERATIONAL");
		var semSite = new GooglePlacesClient.PlaceItem(
				"p-sem-site", new GooglePlacesClient.LocalizedText("Clínica Sorriso", "pt-BR"),
				new GooglePlacesClient.LocalizedText("Clínica odontológica", "pt-BR"),
				"Av. Batel, 100", "(41) 99876-5432", "+55 41 99876-5432",
				null, "https://maps.google.com/?cid=3", 4.9, 120, "OPERATIONAL");
		var soSocial = new GooglePlacesClient.PlaceItem(
				"p-social", new GooglePlacesClient.LocalizedText("Barbearia Nova", "pt-BR"),
				new GooglePlacesClient.LocalizedText("Barbearia", "pt-BR"),
				"Rua A, 20", null, null,
				"https://instagram.com/barbearianova", "https://maps.google.com/?cid=4",
				4.6, 35, "OPERATIONAL");

		when(googlePlacesClient.searchText("Clínica", "Curitiba", "tok-p3"))
				.thenReturn(new GooglePlacesClient.SearchTextResult(
						List.of(fechado, comSite, semSite, soSocial), "tok-p4-nao-expor"));

		UUID leadExistenteId = UUID.randomUUID();
		Lead leadExistente = new Lead(leadExistenteId, "Clínica Sorriso", "(41) 99876-5432",
				BigDecimal.ZERO, BigDecimal.ZERO, "", null, null, null);
		when(leadRepository.findAllOrderByAtualizacaoRecente()).thenReturn(List.of(leadExistente));
		when(clienteRepository.findAll()).thenReturn(List.<Cliente>of());
		when(radarRepository.buscarDecisoesPorPlaceIds(any())).thenReturn(Map.of(
				"p-social", new RadarRepository.RadarDecisao("p-social", RadarRepository.STATUS_DESCARTADO, null)));

		var response = service.buscar(
				new RadarDtos.RadarBuscaRequest("Clínica", "Curitiba", 3, "tok-p3"),
				"admin",
				"127.0.0.1");

		assertThat(response.itens()).hasSize(2);
		assertThat(response.resumoPagina().totalAnalisadosNaPagina()).isEqualTo(4);
		assertThat(response.resumoPagina().fechadosIgnorados()).isEqualTo(1);
		assertThat(response.resumoPagina().comSiteProprioIgnorados()).isEqualTo(1);
		assertThat(response.resumoPagina().totalQualificadosNaPagina()).isEqualTo(2);
		assertThat(response.resumoPagina().jaTriadosNaPagina()).isEqualTo(1);
		assertThat(response.nextPageToken()).isNull();
		assertThat(response.temMaisPaginas()).isFalse();
		assertThat(response.cota().usadas()).isEqualTo(12);

		RadarDtos.RadarLeadCandidatoDto primeiro = response.itens().get(0);
		assertThat(primeiro.placeId()).isEqualTo("p-sem-site");
		assertThat(primeiro.motivoSemSite()).isEqualTo("SEM_SITE");
		assertThat(primeiro.whatsappUrl()).isEqualTo("https://wa.me/5541998765432");
		assertThat(primeiro.possiveisDuplicatas()).hasSize(1);
		assertThat(primeiro.statusTriagem()).isEqualTo("NOVO");

		RadarDtos.RadarLeadCandidatoDto segundo = response.itens().get(1);
		assertThat(segundo.placeId()).isEqualTo("p-social");
		assertThat(segundo.motivoSemSite()).isEqualTo("APENAS_REDE_SOCIAL");
		assertThat(segundo.websiteSocialUrl()).isEqualTo("https://instagram.com/barbearianova");
		assertThat(segundo.statusTriagem()).isEqualTo("DESCARTADO");

		verify(auditService).registrar(eq("RADAR_BUSCA"), eq("admin"), eq("RADAR"),
				eq("2026-12"), eq("127.0.0.1"), contains("pagina=3"));
	}

	@Test
	void importarParaLead_deveCriarLeadSalvarDecisaoImportadoEAuditarEImpedirDuplicacao() {
		UUID leadId = UUID.randomUUID();
		Lead leadCriado = new Lead(leadId, "Oficina Central", "(41) 99999-1111",
				BigDecimal.ZERO, BigDecimal.ZERO, "Origem: Radar", "EM_NEGOCIACAO", "2026-12-28T15:00:00Z", null);

		when(radarRepository.buscarDecisaoPorPlaceId("ChIJ123")).thenReturn(Optional.empty());
		when(leadService.criar(any(Lead.class))).thenReturn(leadCriado);
		when(radarRepository.obterRequisicoesMes("2026-12")).thenReturn(5);
		when(radarRepository.contarDescartados()).thenReturn(0L);

		var req = new RadarDtos.RadarImportarRequest(
				"ChIJ123", "Oficina Central", "(41) 99999-1111",
				BigDecimal.ZERO, BigDecimal.ZERO, "Origem: Radar", "EM_NEGOCIACAO");

		RadarDtos.RadarImportarResponse res = service.importarParaLead(req, "admin", "127.0.0.1");

		assertThat(res.lead().getId()).isEqualTo(leadId);
		verify(radarRepository).salvarDecisao("ChIJ123", RadarRepository.STATUS_IMPORTADO, leadId);
		verify(auditService).registrar(eq("RADAR_LEAD_IMPORTADO"), eq("admin"), eq("LEAD"),
				eq(leadId.toString()), eq("127.0.0.1"), contains("ChIJ123"));

		when(radarRepository.buscarDecisaoPorPlaceId("ChIJ123")).thenReturn(Optional.of(
				new RadarRepository.RadarDecisao("ChIJ123", RadarRepository.STATUS_IMPORTADO, leadId)));

		assertThatThrownBy(() -> service.importarParaLead(req, "admin", "127.0.0.1"))
				.isInstanceOf(ResponseStatusException.class)
				.satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
						.isEqualTo(HttpStatus.CONFLICT));
	}

	@Test
	void descartarDesfazerELimpar_devemRespeitarImportadosEAuditar() {
		when(radarRepository.buscarDecisaoPorPlaceId("p-imp")).thenReturn(Optional.of(
				new RadarRepository.RadarDecisao("p-imp", RadarRepository.STATUS_IMPORTADO, UUID.randomUUID())));

		assertThatThrownBy(() -> service.descartar("p-imp", "admin", "127.0.0.1"))
				.isInstanceOf(ResponseStatusException.class)
				.satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode())
						.isEqualTo(HttpStatus.CONFLICT));

		when(radarRepository.buscarDecisaoPorPlaceId("p-ok")).thenReturn(Optional.empty());
		when(radarRepository.contarDescartados()).thenReturn(1L);
		var d = service.descartar("p-ok", "admin", "127.0.0.1");
		assertThat(d.descartadosCount()).isEqualTo(1L);
		verify(radarRepository).salvarDecisao("p-ok", RadarRepository.STATUS_DESCARTADO, null);
		verify(auditService).registrar(eq("RADAR_PLACE_DESCARTADO"), eq("admin"), eq("RADAR"),
				eq("p-ok"), eq("127.0.0.1"), any());

		when(radarRepository.removerDescarte("p-ok")).thenReturn(true);
		when(radarRepository.contarDescartados()).thenReturn(0L);
		var undone = service.desfazerDescarte("p-ok", "admin", "127.0.0.1");
		assertThat(undone.removidos()).isEqualTo(1);
		verify(auditService).registrar(eq("RADAR_DESCARTE_DESFEITO"), eq("admin"), eq("RADAR"),
				eq("p-ok"), eq("127.0.0.1"), any());

		when(radarRepository.limparDescartados()).thenReturn(4);
		var cleared = service.limparDescartados("admin", "127.0.0.1");
		assertThat(cleared.removidos()).isEqualTo(4);
		verify(auditService).registrar(eq("RADAR_DESCARTADOS_LIMPOS"), eq("admin"), eq("RADAR"),
				eq("DESCARTADO"), eq("127.0.0.1"), contains("4"));
	}
}
