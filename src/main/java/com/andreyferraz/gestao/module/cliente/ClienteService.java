package com.andreyferraz.gestao.module.cliente;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import java.util.stream.StreamSupport;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.andreyferraz.gestao.config.SensitiveDataEncryptionMigration;
import com.andreyferraz.gestao.core.security.AesGcmFieldEncryptor;
import com.andreyferraz.gestao.module.auditoria.AuditService;
import com.andreyferraz.gestao.module.vendedor.VendedorRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ClienteService {

	private final ClienteRepository clienteRepository;
	private final VendedorRepository vendedorRepository;
	private final AesGcmFieldEncryptor encryptor;
	private final AuditService auditService;

	@Transactional
	public Cliente criar(Cliente cliente) {
		return criar(cliente, "system", null);
	}

	@Transactional
	public Cliente criar(Cliente cliente, String usuario, String ipOrigem) {
		if (cliente.getId() == null) {
			cliente.setId(UUID.randomUUID());
		}
		cliente.setCreatedAt(Instant.now().toString());
		normalizarClienteParaPersistencia(cliente);
		UUID vendedorId = validarVendedor(cliente.getVendedorId());

		String segredoCifrado = criptografarSePresente(cliente.getId(), cliente.getInformacoesUteis());
		cliente.setInformacoesUteis(segredoCifrado);

		clienteRepository.inserir(
				cliente.getId(),
				cliente.getNome(),
				cliente.getContato(),
				cliente.getDominioAplicacao(),
				cliente.getDataVencimentoDominio(),
				segredoCifrado,
				cliente.getValorMensal(),
				cliente.getAtivo(),
				vendedorId,
				cliente.getCreatedAt(),
				cliente.getCidade());

		auditService.registrar("CLIENTE_CRIADO", usuario, "CLIENTE",
				cliente.getId().toString(), ipOrigem, "Cliente cadastrado: " + cliente.getNome());
		return cliente;
	}

	@Transactional(readOnly = true)
	public List<Cliente> listarTodos() {
		return StreamSupport.stream(clienteRepository.findAll().spliterator(), false)
				.toList();
	}

	@Transactional(readOnly = true)
	public List<ClienteResponse> listarResponses() {
		Map<UUID, String> vendedoresPorId = carregarNomesVendedores();
		return StreamSupport.stream(clienteRepository.findAll().spliterator(), false)
				.map(c -> paraResponse(c, vendedoresPorId))
				.toList();
	}

	@Transactional(readOnly = true)
	public List<ClienteDashboardDto> listarResumoDashboard() {
		Map<UUID, String> vendedoresPorId = carregarNomesVendedores();

		return StreamSupport.stream(clienteRepository.findAll().spliterator(), false)
				.map(cliente -> {
					double valorMensal = cliente.getValorMensal() != null
							? cliente.getValorMensal().doubleValue()
							: 0.0;
					String vendedorNome = cliente.getVendedorId() != null
							? vendedoresPorId.getOrDefault(cliente.getVendedorId(), "Vendedor nao encontrado")
							: null;

					return new ClienteDashboardDto(
							cliente.getId(),
							cliente.getNome(),
							cliente.getContato(),
							cliente.getDominioAplicacao(),
							cliente.getDataVencimentoDominio(),
							possuiSegredo(cliente.getInformacoesUteis()),
							cliente.getCidade(),
							cliente.getVendedorId(),
							vendedorNome,
							cliente.getAtivo() != null && cliente.getAtivo() == 1,
							valorMensal);
				})
				.toList();
	}

	@Transactional(readOnly = true)
	public Cliente buscarPorId(UUID id) {
		return clienteRepository.findById(id)
				.orElseThrow(() -> new NoSuchElementException("Cliente nao encontrado para o id: " + id));
	}

	@Transactional(readOnly = true)
	public ClienteResponse buscarResponsePorId(UUID id) {
		Cliente cliente = buscarPorId(id);
		Map<UUID, String> vendedores = carregarNomesVendedores();
		return paraResponse(cliente, vendedores);
	}

	@Transactional
	public String revelarInformacoesUteis(UUID id, String usuario, String ipOrigem) {
		Cliente cliente = buscarPorId(id);
		String armazenado = cliente.getInformacoesUteis();
		auditService.registrar("CLIENTE_SEGREDO_REVELADO", usuario, "CLIENTE",
				id.toString(), ipOrigem, "Acesso sob demanda às informações úteis do cliente");
		if (armazenado == null || armazenado.isBlank()) {
			return "";
		}
		if (encryptor.isEncrypted(armazenado)) {
			return encryptor.decrypt(armazenado, SensitiveDataEncryptionMigration.aadClienteInformacoesUteis(id.toString()));
		}
		return armazenado;
	}

	@Transactional
	public Cliente atualizar(UUID id, Cliente clienteAtualizado) {
		return atualizar(id, clienteAtualizado, true, "system", null);
	}

	@Transactional
	public Cliente atualizar(
			UUID id,
			Cliente clienteAtualizado,
			boolean atualizarSegredo,
			String usuario,
			String ipOrigem) {
		Cliente existente = clienteRepository.findById(id)
				.orElseThrow(() -> new NoSuchElementException("Cliente nao encontrado para o id: " + id));
		clienteAtualizado.setId(id);
		clienteAtualizado.setCreatedAt(existente.getCreatedAt());
		normalizarClienteParaPersistencia(clienteAtualizado);
		UUID vendedorId = validarVendedor(clienteAtualizado.getVendedorId());

		String segredoPersistir;
		if (!atualizarSegredo) {
			segredoPersistir = existente.getInformacoesUteis();
		} else {
			segredoPersistir = criptografarSePresente(id, clienteAtualizado.getInformacoesUteis());
		}
		clienteAtualizado.setInformacoesUteis(segredoPersistir);

		clienteRepository.atualizar(
				id,
				clienteAtualizado.getNome(),
				clienteAtualizado.getContato(),
				clienteAtualizado.getDominioAplicacao(),
				clienteAtualizado.getDataVencimentoDominio(),
				segredoPersistir,
				clienteAtualizado.getValorMensal(),
				clienteAtualizado.getAtivo(),
				vendedorId,
				clienteAtualizado.getCidade());

		auditService.registrar("CLIENTE_ATUALIZADO", usuario, "CLIENTE",
				id.toString(), ipOrigem,
				atualizarSegredo ? "Cliente e informações úteis atualizados" : "Cliente atualizado");
		return clienteAtualizado;
	}

	@Transactional
	public void remover(UUID id) {
		remover(id, "system", null);
	}

	@Transactional
	public void remover(UUID id, String usuario, String ipOrigem) {
		if (!clienteRepository.existsById(id)) {
			throw new NoSuchElementException("Cliente nao encontrado para o id: " + id);
		}
		clienteRepository.deleteById(id);
		auditService.registrar("CLIENTE_REMOVIDO", usuario, "CLIENTE",
				id.toString(), ipOrigem, "Cliente excluído");
	}

	public ClienteResponse paraResponse(Cliente cliente) {
		return paraResponse(cliente, carregarNomesVendedores());
	}

	private ClienteResponse paraResponse(Cliente cliente, Map<UUID, String> vendedoresPorId) {
		String vendedorNome = cliente.getVendedorId() != null
				? vendedoresPorId.getOrDefault(cliente.getVendedorId(), "Vendedor nao encontrado")
				: null;
		return new ClienteResponse(
				cliente.getId(),
				cliente.getNome(),
				cliente.getContato(),
				cliente.getDominioAplicacao(),
				cliente.getDataVencimentoDominio(),
				possuiSegredo(cliente.getInformacoesUteis()),
				cliente.getValorMensal(),
				cliente.getAtivo(),
				cliente.getVendedorId(),
				vendedorNome,
				cliente.getCreatedAt(),
				cliente.getCidade());
	}

	private String criptografarSePresente(UUID id, String plaintext) {
		if (plaintext == null || plaintext.isBlank()) {
			return "";
		}
		return encryptor.encrypt(
				plaintext.trim(),
				SensitiveDataEncryptionMigration.aadClienteInformacoesUteis(id.toString()));
	}

	private boolean possuiSegredo(String valor) {
		return valor != null && !valor.isBlank();
	}

	private void normalizarClienteParaPersistencia(Cliente cliente) {
		cliente.setValorMensal(cliente.getValorMensal() != null ? cliente.getValorMensal() : BigDecimal.ZERO);
		cliente.setAtivo(cliente.getAtivo() != null && cliente.getAtivo() == 1 ? 1 : 0);
	}

	private UUID validarVendedor(UUID vendedorId) {
		if (vendedorId == null) {
			return null;
		}
		if (!vendedorRepository.existsById(vendedorId)) {
			throw new NoSuchElementException("Vendedor nao encontrado para o id: " + vendedorId);
		}
		return vendedorId;
	}

	private Map<UUID, String> carregarNomesVendedores() {
		Map<UUID, String> vendedoresPorId = new HashMap<>();
		StreamSupport.stream(vendedorRepository.findAll().spliterator(), false)
				.forEach(vendedor -> vendedoresPorId.put(vendedor.getId(), vendedor.getNome()));
		return vendedoresPorId;
	}
}
