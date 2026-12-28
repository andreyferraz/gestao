package com.andreyferraz.gestao.module.radar;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import com.andreyferraz.gestao.config.RadarSchemaInitializer;

class RadarRepositoryTest {

	@TempDir
	Path tempDir;

	private SingleConnectionDataSource dataSource;
	private RadarRepository repository;

	@BeforeEach
	void setUp() {
		dataSource = new SingleConnectionDataSource("jdbc:sqlite:" + tempDir.resolve("radar.db"), true);
		JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
		jdbcTemplate.execute("""
				CREATE TABLE lead (
					id TEXT PRIMARY KEY,
					nome TEXT NOT NULL,
					telefone TEXT NOT NULL
				)
				""");
		new RadarSchemaInitializer(jdbcTemplate).ensureSchema();
		repository = new RadarRepository(jdbcTemplate);
	}

	@AfterEach
	void tearDown() {
		dataSource.destroy();
	}

	@Test
	void reservarRequisicaoMensal_deveIncrementarAteOLimiteEBloquearDepois() {
		assertThat(repository.obterRequisicoesMes("2026-12")).isZero();

		assertThat(repository.reservarRequisicaoMensal("2026-12", 2)).isEqualTo(OptionalInt.of(1));
		assertThat(repository.reservarRequisicaoMensal("2026-12", 2)).isEqualTo(OptionalInt.of(2));
		assertThat(repository.reservarRequisicaoMensal("2026-12", 2)).isEmpty();
		assertThat(repository.obterRequisicoesMes("2026-12")).isEqualTo(2);
		assertThat(repository.obterRequisicoesMes("2027-01")).isZero();
	}

	@Test
	void decisoes_devemSalvarDescartarDesfazerELimparPreservandoImportados() {
		UUID leadId = UUID.randomUUID();
		repository.salvarDecisao("place_importado", RadarRepository.STATUS_IMPORTADO, leadId);
		repository.salvarDecisao("place_desc_1", RadarRepository.STATUS_DESCARTADO, null);
		repository.salvarDecisao("place_desc_2", RadarRepository.STATUS_DESCARTADO, null);

		assertThat(repository.contarDescartados()).isEqualTo(2L);

		Map<String, RadarRepository.RadarDecisao> mapa = repository.buscarDecisoesPorPlaceIds(
				List.of("place_importado", "place_desc_1", "inexistente"));
		assertThat(mapa).hasSize(2);
		assertThat(mapa.get("place_importado").status()).isEqualTo(RadarRepository.STATUS_IMPORTADO);
		assertThat(mapa.get("place_importado").leadId()).isEqualTo(leadId);
		assertThat(mapa.get("place_desc_1").status()).isEqualTo(RadarRepository.STATUS_DESCARTADO);

		assertThat(repository.removerDescarte("place_importado")).isFalse();
		assertThat(repository.removerDescarte("place_desc_1")).isTrue();
		assertThat(repository.contarDescartados()).isEqualTo(1L);

		int removidos = repository.limparDescartados();
		assertThat(removidos).isEqualTo(1);
		assertThat(repository.contarDescartados()).isZero();
		assertThat(repository.buscarDecisaoPorPlaceId("place_importado")).isPresent();
	}
}
