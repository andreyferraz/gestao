package com.andreyferraz.gestao.module.chamado;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ChamadoServiceTest {

	@Mock
	private ChamadoRepository chamadoRepository;

	@InjectMocks
	private ChamadoService chamadoService;

	@Test
	void atualizarStatus_quandoResolvido_devePreservarHistoricoEPreencherResolvedAt() {
		UUID chamadoId = UUID.randomUUID();
		var aberto = new Chamado(chamadoId, UUID.randomUUID(), "Problema", Chamado.Status.ABERTO);
		var resolvido = new Chamado(chamadoId, aberto.getClienteId(), "Problema", Chamado.Status.RESOLVIDO,
				"2026-07-01T10:00:00Z", "2026-07-01T11:00:00Z");

		when(chamadoRepository.findById(chamadoId)).thenReturn(Optional.of(aberto), Optional.of(resolvido));

		Chamado resultado = chamadoService.atualizarStatus(chamadoId, Chamado.Status.RESOLVIDO);

		assertThat(resultado.getStatus()).isEqualTo(Chamado.Status.RESOLVIDO);
		assertThat(resultado.getResolvedAt()).isNotBlank();
		verify(chamadoRepository).atualizarStatus(eq(chamadoId), eq(Chamado.Status.RESOLVIDO), any(String.class));
		verify(chamadoRepository, never()).excluirPorId(chamadoId);
	}

	@Test
	void atualizarStatus_quandoReaberto_deveLimparResolvedAt() {
		UUID chamadoId = UUID.randomUUID();
		var resolvido = new Chamado(chamadoId, UUID.randomUUID(), "Problema", Chamado.Status.RESOLVIDO,
				"2026-07-01T10:00:00Z", "2026-07-01T11:00:00Z");
		var reaberto = new Chamado(chamadoId, resolvido.getClienteId(), "Problema", Chamado.Status.ABERTO,
				"2026-07-01T10:00:00Z", null);

		when(chamadoRepository.findById(chamadoId)).thenReturn(Optional.of(resolvido), Optional.of(reaberto));

		Chamado resultado = chamadoService.atualizarStatus(chamadoId, Chamado.Status.ABERTO);

		assertThat(resultado.getStatus()).isEqualTo(Chamado.Status.ABERTO);
		assertThat(resultado.getResolvedAt()).isNull();
		verify(chamadoRepository).atualizarStatus(eq(chamadoId), eq(Chamado.Status.ABERTO), isNull());
	}

	@Test
	void listarPorStatus_semFiltroDeveRetornarTodosSemApagarResolvidos() {
		when(chamadoRepository.findAllOrderByRecente()).thenReturn(List.of());

		chamadoService.listar(null);

		verify(chamadoRepository).findAllOrderByRecente();
	}

	@Test
	void listarPorStatus_comFiltroDeveConsultarPorStatus() {
		when(chamadoRepository.findByStatusOrderByRecente(Chamado.Status.RESOLVIDO)).thenReturn(List.of());

		chamadoService.listar(Chamado.Status.RESOLVIDO);

		verify(chamadoRepository).findByStatusOrderByRecente(Chamado.Status.RESOLVIDO);
	}

	@Test
	void remover_quandoExistenteDeveExcluirPorId() {
		UUID id = UUID.randomUUID();
		when(chamadoRepository.existsById(id)).thenReturn(true);

		chamadoService.remover(id);

		verify(chamadoRepository).excluirPorId(id);
	}

	@Test
	void remover_quandoInexistenteDeveLancarNotFound() {
		UUID id = UUID.randomUUID();
		when(chamadoRepository.existsById(id)).thenReturn(false);

		assertThatThrownBy(() -> chamadoService.remover(id))
				.isInstanceOf(NoSuchElementException.class);
	}
}
