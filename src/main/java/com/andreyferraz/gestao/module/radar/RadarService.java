package com.andreyferraz.gestao.module.radar;

import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.StreamSupport;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.andreyferraz.gestao.module.auditoria.AuditService;
import com.andreyferraz.gestao.module.cliente.Cliente;
import com.andreyferraz.gestao.module.cliente.ClienteRepository;
import com.andreyferraz.gestao.module.lead.Lead;
import com.andreyferraz.gestao.module.lead.LeadRepository;
import com.andreyferraz.gestao.module.lead.LeadService;

@Service
public class RadarService {

	public static final int MAX_PAGINAS = 3;
	private static final String BUSINESS_STATUS_CLOSED_PERMANENTLY = "CLOSED_PERMANENTLY";
	private static final Pattern VALID_PLACE_ID = Pattern.compile(RadarDtos.PLACE_ID_REGEX);

	private final RadarProperties properties;
	private final RadarRepository radarRepository;
	private final GooglePlacesClient googlePlacesClient;
	private final LeadService leadService;
	private final LeadRepository leadRepository;
	private final ClienteRepository clienteRepository;
	private final AuditService auditService;
	private final Clock clock;

	@Autowired
	public RadarService(
			RadarProperties properties,
			RadarRepository radarRepository,
			GooglePlacesClient googlePlacesClient,
			LeadService leadService,
			LeadRepository leadRepository,
			ClienteRepository clienteRepository,
			AuditService auditService) {
		this(properties, radarRepository, googlePlacesClient, leadService, leadRepository,
				clienteRepository, auditService, Clock.systemUTC());
	}

	RadarService(
			RadarProperties properties,
			RadarRepository radarRepository,
			GooglePlacesClient googlePlacesClient,
			LeadService leadService,
			LeadRepository leadRepository,
			ClienteRepository clienteRepository,
			AuditService auditService,
			Clock clock) {
		this.properties = properties;
		this.radarRepository = radarRepository;
		this.googlePlacesClient = googlePlacesClient;
		this.leadService = leadService;
		this.leadRepository = leadRepository;
		this.clienteRepository = clienteRepository;
		this.auditService = auditService;
		this.clock = clock;
	}

	public RadarDtos.RadarStatusResponse obterStatus() {
		String mesAno = mesAtualUtc();
		int usadas = radarRepository.obterRequisicoesMes(mesAno);
		long descartados = radarRepository.contarDescartados();
		return montarStatus(mesAno, usadas, descartados);
	}

	public RadarDtos.RadarBuscaResponse buscar(
			RadarDtos.RadarBuscaRequest request,
			String usuario,
			String ipOrigem) {
		if (!properties.isApiConfigurada()) {
			throw new ResponseStatusException(
					HttpStatus.SERVICE_UNAVAILABLE,
					"Chave da Google Places API (APP_GOOGLE_PLACES_API_KEY) não configurada neste ambiente.");
		}

		String nicho = request.nicho().trim();
		String cidade = request.cidade().trim();
		int pagina = request.paginaEfetiva();
		String pageToken = request.pageToken() == null ? "" : request.pageToken().trim();

		if (pagina < 1 || pagina > MAX_PAGINAS) {
			throw new IllegalArgumentException("A página deve estar entre 1 e " + MAX_PAGINAS + ".");
		}
		if (pagina == 1 && !pageToken.isEmpty()) {
			throw new IllegalArgumentException("Não envie pageToken ao solicitar a página 1.");
		}
		if (pagina > 1 && pageToken.isEmpty()) {
			throw new IllegalArgumentException("Token de paginação obrigatório para buscar páginas seguintes.");
		}

		String mesAno = mesAtualUtc();
		int limite = properties.getMonthlyLimitEfetivo();
		OptionalInt reservado = radarRepository.reservarRequisicaoMensal(mesAno, limite);
		if (reservado.isEmpty()) {
			auditService.registrar(
					"RADAR_COTA_BLOQUEADA",
					usuario,
					"RADAR",
					mesAno,
					ipOrigem,
					"Limite mensal atingido (" + limite + " requisições)");
			throw new ResponseStatusException(
					HttpStatus.TOO_MANY_REQUESTS,
					"Limite mensal de " + limite + " requisições do Radar atingido para " + mesAno + ".");
		}

		int usadasAgora = reservado.getAsInt();
		GooglePlacesClient.SearchTextResult resultado = googlePlacesClient.searchText(
				nicho,
				cidade,
				pageToken.isEmpty() ? null : pageToken);

		List<GooglePlacesClient.PlaceItem> brutos = resultado.places();
		List<String> placeIds = brutos.stream()
				.map(GooglePlacesClient.PlaceItem::id)
				.filter(id -> id != null && !id.isBlank())
				.toList();

		Map<String, RadarRepository.RadarDecisao> decisoes = radarRepository.buscarDecisoesPorPlaceIds(placeIds);
		List<Lead> leadsCrm = leadRepository.findAllOrderByAtualizacaoRecente();
		List<Cliente> clientesCrm = StreamSupport.stream(clienteRepository.findAll().spliterator(), false).toList();
		Set<String> socialDomains = properties.getSocialDomainsNormalizados();

		List<RadarDtos.RadarLeadCandidatoDto> qualificados = new ArrayList<>();
		int fechadosIgnorados = 0;
		int comSiteProprioIgnorados = 0;
		int jaTriadosNaPagina = 0;

		for (GooglePlacesClient.PlaceItem place : brutos) {
			if (place == null || place.id() == null || place.id().isBlank()) {
				continue;
			}
			if (BUSINESS_STATUS_CLOSED_PERMANENTLY.equalsIgnoreCase(place.businessStatus())) {
				fechadosIgnorados++;
				continue;
			}

			RadarProspectAnalyzer.ClassificacaoSite classificacao =
					RadarProspectAnalyzer.classificarWebsite(place.websiteUri(), socialDomains);
			if (classificacao == RadarProspectAnalyzer.ClassificacaoSite.POSSUI_SITE_PROPRIO) {
				comSiteProprioIgnorados++;
				continue;
			}

			RadarRepository.RadarDecisao decisao = decisoes.get(place.id());
			String statusTriagem = decisao != null ? decisao.status() : "NOVO";
			UUID leadId = decisao != null ? decisao.leadId() : null;
			if (decisao != null) {
				jaTriadosNaPagina++;
			}

			String nome = (place.displayNameText() != null && !place.displayNameText().isBlank())
					? place.displayNameText().trim()
					: "Negócio sem nome";
			String categoria = place.primaryTypeText();
			String endereco = place.formattedAddress();
			String telefone = place.nationalPhoneNumber();
			String telefoneInternacional = place.internationalPhoneNumber();
			String websiteSocialUrl = classificacao == RadarProspectAnalyzer.ClassificacaoSite.APENAS_REDE_SOCIAL
					? RadarProspectAnalyzer.sanitizarUrlExterna(place.websiteUri())
					: null;
			String googleMapsUrl = RadarProspectAnalyzer.sanitizarUrlExterna(place.googleMapsUri());
			String whatsappUrl = RadarProspectAnalyzer.montarWhatsappUrl(telefone, telefoneInternacional);
			List<RadarDtos.RadarDuplicataDto> duplicatas = RadarProspectAnalyzer.detectarDuplicatas(
					nome, telefone, telefoneInternacional, leadsCrm, clientesCrm);
			String observacoesSugeridas = RadarProspectAnalyzer.montarObservacoesSugeridas(
					categoria, endereco, place.rating(), place.userRatingCount(),
					classificacao, websiteSocialUrl, googleMapsUrl);

			qualificados.add(new RadarDtos.RadarLeadCandidatoDto(
					place.id(),
					nome,
					categoria,
					endereco,
					telefone,
					telefoneInternacional,
					place.rating(),
					place.userRatingCount(),
					classificacao.name(),
					websiteSocialUrl,
					googleMapsUrl,
					whatsappUrl,
					statusTriagem,
					leadId,
					duplicatas,
					observacoesSugeridas));
		}

		String proximoToken = (pagina < MAX_PAGINAS && resultado.nextPageToken() != null)
				? resultado.nextPageToken()
				: null;

		var resumoPagina = new RadarDtos.RadarResumoPaginaDto(
				pagina,
				brutos.size(),
				qualificados.size(),
				fechadosIgnorados,
				comSiteProprioIgnorados,
				jaTriadosNaPagina);

		auditService.registrar(
				"RADAR_BUSCA",
				usuario,
				"RADAR",
				mesAno,
				ipOrigem,
				"nicho=" + nicho + "; cidade=" + cidade + "; pagina=" + pagina
						+ "; analisados=" + brutos.size() + "; qualificados=" + qualificados.size());

		RadarDtos.RadarStatusResponse statusAtual = montarStatus(
				mesAno, usadasAgora, radarRepository.contarDescartados());

		return new RadarDtos.RadarBuscaResponse(
				qualificados,
				resumoPagina,
				proximoToken,
				pagina,
				MAX_PAGINAS,
				proximoToken != null,
				nicho,
				cidade,
				statusAtual);
	}

	@Transactional
	public RadarDtos.RadarImportarResponse importarParaLead(
			RadarDtos.RadarImportarRequest request,
			String usuario,
			String ipOrigem) {
		String placeId = validarPlaceId(request.placeId());
		Optional<RadarRepository.RadarDecisao> existente = radarRepository.buscarDecisaoPorPlaceId(placeId);
		if (existente.isPresent() && RadarRepository.STATUS_IMPORTADO.equals(existente.get().status())) {
			throw new ResponseStatusException(
					HttpStatus.CONFLICT,
					"Este negócio já foi importado anteriormente para Leads.");
		}

		Lead leadCriado = leadService.criar(request.toLeadEntity());
		radarRepository.salvarDecisao(placeId, RadarRepository.STATUS_IMPORTADO, leadCriado.getId());

		auditService.registrar(
				"RADAR_LEAD_IMPORTADO",
				usuario,
				"LEAD",
				leadCriado.getId().toString(),
				ipOrigem,
				"Lead importado do Radar (place_id=" + placeId + "): " + leadCriado.getNome());

		return new RadarDtos.RadarImportarResponse(leadCriado, obterStatus());
	}

	@Transactional
	public RadarDtos.RadarDescarteResponse descartar(String rawPlaceId, String usuario, String ipOrigem) {
		String placeId = validarPlaceId(rawPlaceId);
		Optional<RadarRepository.RadarDecisao> existente = radarRepository.buscarDecisaoPorPlaceId(placeId);
		if (existente.isPresent() && RadarRepository.STATUS_IMPORTADO.equals(existente.get().status())) {
			throw new ResponseStatusException(
					HttpStatus.CONFLICT,
					"Não é possível descartar um negócio que já foi importado para Leads.");
		}

		radarRepository.salvarDecisao(placeId, RadarRepository.STATUS_DESCARTADO, null);
		auditService.registrar(
				"RADAR_PLACE_DESCARTADO",
				usuario,
				"RADAR",
				placeId,
				ipOrigem,
				"Negócio marcado como descartado no Radar");

		return new RadarDtos.RadarDescarteResponse(radarRepository.contarDescartados(), 0);
	}

	@Transactional
	public RadarDtos.RadarDescarteResponse desfazerDescarte(String rawPlaceId, String usuario, String ipOrigem) {
		String placeId = validarPlaceId(rawPlaceId);
		boolean removido = radarRepository.removerDescarte(placeId);
		if (removido) {
			auditService.registrar(
					"RADAR_DESCARTE_DESFEITO",
					usuario,
					"RADAR",
					placeId,
					ipOrigem,
					"Descarte removido pelo usuário");
		}
		return new RadarDtos.RadarDescarteResponse(radarRepository.contarDescartados(), removido ? 1 : 0);
	}

	@Transactional
	public RadarDtos.RadarDescarteResponse limparDescartados(String usuario, String ipOrigem) {
		int removidos = radarRepository.limparDescartados();
		auditService.registrar(
				"RADAR_DESCARTADOS_LIMPOS",
				usuario,
				"RADAR",
				"DESCARTADO",
				ipOrigem,
				"Descartados removidos: " + removidos);
		return new RadarDtos.RadarDescarteResponse(0L, removidos);
	}

	private RadarDtos.RadarStatusResponse montarStatus(String mesAno, int usadas, long descartados) {
		int limite = properties.getMonthlyLimitEfetivo();
		int restantes = Math.max(0, limite - usadas);
		int percentual = (int) Math.min(100, Math.round((usadas * 100.0) / limite));
		boolean bloqueado = usadas >= limite;
		boolean alertaAtivo = !bloqueado && percentual >= properties.getWarningThresholdPercentEfetivo();
		return new RadarDtos.RadarStatusResponse(
				mesAno,
				usadas,
				limite,
				restantes,
				percentual,
				alertaAtivo,
				bloqueado,
				properties.isApiConfigurada(),
				descartados);
	}

	private String mesAtualUtc() {
		return YearMonth.now(clock.withZone(ZoneOffset.UTC)).toString();
	}

	private String validarPlaceId(String rawPlaceId) {
		if (rawPlaceId == null || rawPlaceId.isBlank()) {
			throw new IllegalArgumentException("O identificador do local (placeId) é obrigatório.");
		}
		String trimmed = rawPlaceId.trim();
		if (trimmed.length() > 256 || !VALID_PLACE_ID.matcher(trimmed).matches()) {
			throw new IllegalArgumentException("placeId inválido.");
		}
		return trimmed;
	}
}
