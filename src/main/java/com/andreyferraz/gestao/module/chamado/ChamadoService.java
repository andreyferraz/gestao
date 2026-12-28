package com.andreyferraz.gestao.module.chamado;

import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ChamadoService {

	private final ChamadoRepository chamadoRepository;

	@Transactional
	public Chamado criar(Chamado chamado) {
		validarChamado(chamado);
		if (chamado.getId() == null) {
			chamado.setId(UUID.randomUUID());
		}
		if (chamado.getStatus() == null) {
			chamado.setStatus(Chamado.Status.ABERTO);
		}
		String createdAt = Instant.now().toString();
		String resolvedAt = chamado.getStatus() == Chamado.Status.RESOLVIDO ? createdAt : null;

		chamadoRepository.inserir(
				chamado.getId(),
				chamado.getClienteId(),
				chamado.getDescricaoProblema().trim(),
				chamado.getStatus(),
				createdAt,
				resolvedAt);

		return buscarPorId(chamado.getId());
	}

	@Transactional(readOnly = true)
	public List<Chamado> listarTodos() {
		return listar(null);
	}

	@Transactional(readOnly = true)
	public List<Chamado> listar(Chamado.Status status) {
		if (status == null) {
			return chamadoRepository.findAllOrderByRecente();
		}
		return chamadoRepository.findByStatusOrderByRecente(status);
	}

	@Transactional(readOnly = true)
	public long contarAbertos() {
		return chamadoRepository.countByStatus(Chamado.Status.ABERTO);
	}

	@Transactional(readOnly = true)
	public Chamado buscarPorId(UUID id) {
		return chamadoRepository.findById(id)
				.orElseThrow(() -> new NoSuchElementException("Chamado nao encontrado para o id: " + id));
	}

	@Transactional
	public Chamado atualizarStatus(UUID id, Chamado.Status status) {
		if (status == null) {
			throw new IllegalArgumentException("Status do chamado e obrigatorio.");
		}

		buscarPorId(id);
		String resolvedAt = status == Chamado.Status.RESOLVIDO ? Instant.now().toString() : null;
		chamadoRepository.atualizarStatus(id, status, resolvedAt);
		return buscarPorId(id);
	}

	@Transactional
	public Chamado atualizarDescricao(UUID id, String descricaoProblema) {
		if (descricaoProblema == null || descricaoProblema.isBlank()) {
			throw new IllegalArgumentException("Descricao do problema e obrigatoria.");
		}

		buscarPorId(id);
		chamadoRepository.atualizarDescricao(id, descricaoProblema.trim());
		return buscarPorId(id);
	}

	@Transactional
	public void remover(UUID id) {
		if (!chamadoRepository.existsById(id)) {
			throw new NoSuchElementException("Chamado nao encontrado para o id: " + id);
		}
		chamadoRepository.excluirPorId(id);
	}

	private void validarChamado(Chamado chamado) {
		if (chamado.getClienteId() == null) {
			throw new IllegalArgumentException("Cliente do chamado e obrigatorio.");
		}
		if (chamado.getDescricaoProblema() == null || chamado.getDescricaoProblema().isBlank()) {
			throw new IllegalArgumentException("Descricao do problema e obrigatoria.");
		}
	}
}
