package com.andreyferraz.gestao.module.radar;

import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class RadarRepository {

	public static final String STATUS_IMPORTADO = "IMPORTADO";
	public static final String STATUS_DESCARTADO = "DESCARTADO";

	private final JdbcTemplate jdbcTemplate;

	public record RadarDecisao(String placeId, String status, UUID leadId) {
	}

	public int obterRequisicoesMes(String mesAno) {
		List<Integer> resultados = jdbcTemplate.query(
				"SELECT requisicoes FROM radar_uso_mensal WHERE mes_ano = ?",
				(rs, rowNum) -> rs.getInt("requisicoes"),
				mesAno);
		return resultados.isEmpty() ? 0 : resultados.get(0);
	}

	@Transactional
	public synchronized OptionalInt reservarRequisicaoMensal(String mesAno, int limite) {
		String agora = Instant.now().toString();
		Integer existe = jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM radar_uso_mensal WHERE mes_ano = ?",
				Integer.class,
				mesAno);
		if (existe == null || existe == 0) {
			if (limite <= 0) {
				return OptionalInt.empty();
			}
			jdbcTemplate.update(
					"INSERT INTO radar_uso_mensal (mes_ano, requisicoes, updated_at) VALUES (?, ?, ?)",
					mesAno, 1, agora);
			return OptionalInt.of(1);
		}

		int atualizados = jdbcTemplate.update(
				"""
				UPDATE radar_uso_mensal
				SET requisicoes = requisicoes + 1, updated_at = ?
				WHERE mes_ano = ? AND requisicoes < ?
				""",
				agora, mesAno, limite);
		if (atualizados == 0) {
			return OptionalInt.empty();
		}
		return OptionalInt.of(obterRequisicoesMes(mesAno));
	}

	public Map<String, RadarDecisao> buscarDecisoesPorPlaceIds(Collection<String> placeIds) {
		if (placeIds == null || placeIds.isEmpty()) {
			return Collections.emptyMap();
		}
		List<String> validos = placeIds.stream()
				.filter(id -> id != null && !id.isBlank())
				.distinct()
				.toList();
		if (validos.isEmpty()) {
			return Collections.emptyMap();
		}

		String placeholders = String.join(",", Collections.nCopies(validos.size(), "?"));
		String sql = "SELECT place_id, status, lead_id FROM radar_decisao WHERE place_id IN (" + placeholders + ")";
		List<RadarDecisao> lista = jdbcTemplate.query(
				sql,
				(rs, rowNum) -> {
					String rawLeadId = rs.getString("lead_id");
					UUID leadId = (rawLeadId != null && !rawLeadId.isBlank()) ? UUID.fromString(rawLeadId) : null;
					return new RadarDecisao(rs.getString("place_id"), rs.getString("status"), leadId);
				},
				validos.toArray());

		Map<String, RadarDecisao> mapa = new LinkedHashMap<>();
		for (RadarDecisao decisao : lista) {
			mapa.put(decisao.placeId(), decisao);
		}
		return mapa;
	}

	public Optional<RadarDecisao> buscarDecisaoPorPlaceId(String placeId) {
		if (placeId == null || placeId.isBlank()) {
			return Optional.empty();
		}
		return Optional.ofNullable(buscarDecisoesPorPlaceIds(List.of(placeId)).get(placeId));
	}

	@Transactional
	public void salvarDecisao(String placeId, String status, UUID leadId) {
		String agora = Instant.now().toString();
		String leadIdStr = leadId != null ? leadId.toString() : null;
		int atualizados = jdbcTemplate.update(
				"""
				UPDATE radar_decisao
				SET status = ?, lead_id = ?, updated_at = ?
				WHERE place_id = ?
				""",
				status, leadIdStr, agora, placeId);
		if (atualizados == 0) {
			jdbcTemplate.update(
					"""
					INSERT INTO radar_decisao (place_id, status, lead_id, created_at, updated_at)
					VALUES (?, ?, ?, ?, ?)
					""",
					placeId, status, leadIdStr, agora, agora);
		}
	}

	@Transactional
	public boolean removerDescarte(String placeId) {
		int removidos = jdbcTemplate.update(
				"DELETE FROM radar_decisao WHERE place_id = ? AND status = ?",
				placeId, STATUS_DESCARTADO);
		return removidos > 0;
	}

	public long contarDescartados() {
		Long total = jdbcTemplate.queryForObject(
				"SELECT COUNT(*) FROM radar_decisao WHERE status = ?",
				Long.class,
				STATUS_DESCARTADO);
		return total == null ? 0L : total;
	}

	@Transactional
	public int limparDescartados() {
		return jdbcTemplate.update(
				"DELETE FROM radar_decisao WHERE status = ?",
				STATUS_DESCARTADO);
	}
}
