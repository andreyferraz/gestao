package com.andreyferraz.gestao.module.cliente;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.andreyferraz.gestao.config.SensitiveDataEncryptionMigration;
import com.andreyferraz.gestao.core.security.AesGcmFieldEncryptor;
import com.andreyferraz.gestao.module.auditoria.AuditService;
import com.andreyferraz.gestao.module.vendedor.Vendedor;
import com.andreyferraz.gestao.module.vendedor.VendedorRepository;

@ExtendWith(MockitoExtension.class)
class ClienteServiceTest {

	private static final String TEST_KEY = Base64.getEncoder()
			.encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

	@Mock
	private ClienteRepository clienteRepository;

	@Mock
	private VendedorRepository vendedorRepository;

	@Mock
	private AuditService auditService;

	private AesGcmFieldEncryptor encryptor;
	private ClienteService clienteService;

	@BeforeEach
	void setUp() {
		encryptor = new AesGcmFieldEncryptor(TEST_KEY, true);
		clienteService = new ClienteService(clienteRepository, vendedorRepository, encryptor, auditService);
	}

	@Test
	void criar_deveCriptografarInformacoesUteisAntesDePersistir() {
		var input = clienteValido();
		input.setInformacoesUteis("ssh root@orion\nsenha=supersecreta");
		input.setCidade("São Paulo");

		var result = clienteService.criar(input, "admin", "127.0.0.1");

		assertNotNull(result.getId());
		assertTrue(result.getInformacoesUteis().startsWith("enc:v1:"));
		assertNotEquals("ssh root@orion\nsenha=supersecreta", result.getInformacoesUteis());
		assertDoesNotThrow(() -> Instant.parse(result.getCreatedAt()));

		ArgumentCaptor<String> segredoCaptor = ArgumentCaptor.forClass(String.class);
		verify(clienteRepository).inserir(
				eq(result.getId()), eq("Nome"), eq("contato"), eq("dominio"),
				eq(LocalDate.of(2026, 1, 1)), segredoCaptor.capture(),
				eq(new BigDecimal("100.00")), eq(1), isNull(), eq(result.getCreatedAt()), eq("São Paulo"));

		String cifrado = segredoCaptor.getValue();
		assertEquals("ssh root@orion\nsenha=supersecreta",
				encryptor.decrypt(cifrado, SensitiveDataEncryptionMigration.aadClienteInformacoesUteis(result.getId().toString())));
		verify(auditService).registrar(eq("CLIENTE_CRIADO"), eq("admin"), eq("CLIENTE"),
				eq(result.getId().toString()), eq("127.0.0.1"), any());
	}

	@Test
	void revelarInformacoesUteis_deveDescriptografarERegistrarAuditoria() {
		UUID id = UUID.randomUUID();
		String cifrado = encryptor.encrypt("credencial-secreta",
				SensitiveDataEncryptionMigration.aadClienteInformacoesUteis(id.toString()));
		var cliente = clienteValido();
		cliente.setId(id);
		cliente.setInformacoesUteis(cifrado);
		when(clienteRepository.findById(id)).thenReturn(Optional.of(cliente));

		String revelado = clienteService.revelarInformacoesUteis(id, "admin", "10.0.0.2");

		assertEquals("credencial-secreta", revelado);
		verify(auditService).registrar(eq("CLIENTE_SEGREDO_REVELADO"), eq("admin"), eq("CLIENTE"),
				eq(id.toString()), eq("10.0.0.2"), any());
	}

	@Test
	void atualizar_quandoAtualizarSegredoForFalsoDevePreservarSegredoCifradoExistente() {
		UUID id = UUID.randomUUID();
		String cifradoAnterior = encryptor.encrypt("segredo-original",
				SensitiveDataEncryptionMigration.aadClienteInformacoesUteis(id.toString()));
		var existente = clienteValido();
		existente.setId(id);
		existente.setCreatedAt("2026-06-01T10:00:00Z");
		existente.setInformacoesUteis(cifradoAnterior);

		var alterado = clienteValido();
		alterado.setCidade("Rio de Janeiro");
		alterado.setInformacoesUteis(null);

		when(clienteRepository.findById(id)).thenReturn(Optional.of(existente));

		var result = clienteService.atualizar(id, alterado, false, "admin", "127.0.0.1");

		assertEquals("2026-06-01T10:00:00Z", result.getCreatedAt());
		assertEquals(cifradoAnterior, result.getInformacoesUteis());
		verify(clienteRepository).atualizar(
				eq(id), eq(alterado.getNome()), eq(alterado.getContato()),
				eq(alterado.getDominioAplicacao()), eq(alterado.getDataVencimentoDominio()),
				eq(cifradoAnterior), eq(alterado.getValorMensal()),
				eq(alterado.getAtivo()), isNull(), eq("Rio de Janeiro"));
	}

	@Test
	void listarResumoDashboard_deveSinalizarPossuiInformacoesUteisSemExporTexto() {
		UUID vendedorId = UUID.randomUUID();
		when(vendedorRepository.findAll()).thenReturn(List.of(new Vendedor(vendedorId, "Joao", "111", "j@e.com", 1)));

		var c1 = clienteValido();
		c1.setId(UUID.randomUUID());
		c1.setInformacoesUteis("enc:v1:abc");
		c1.setVendedorId(vendedorId);
		c1.setCidade("Curitiba");

		var c2 = clienteValido();
		c2.setId(UUID.randomUUID());
		c2.setInformacoesUteis("");
		c2.setValorMensal(null);
		c2.setAtivo(0);

		when(clienteRepository.findAll()).thenReturn(List.of(c1, c2));

		var resumo = clienteService.listarResumoDashboard();
		assertEquals(2, resumo.size());
		assertTrue(resumo.get(0).possuiInformacoesUteis());
		assertEquals("Joao", resumo.get(0).vendedorNome());
		assertFalse(resumo.get(1).possuiInformacoesUteis());
		assertEquals(0.0, resumo.get(1).valorMensal());
	}

	@Test
	void criar_quandoVendedorInvalido_deveLancar() {
		UUID vendedorId = UUID.randomUUID();
		var input = clienteValido();
		input.setVendedorId(vendedorId);
		when(vendedorRepository.existsById(vendedorId)).thenReturn(false);

		assertThrows(NoSuchElementException.class, () -> clienteService.criar(input));
	}

	@Test
	void remover_quandoNaoExistir_deveLancar() {
		UUID id = UUID.randomUUID();
		when(clienteRepository.existsById(id)).thenReturn(false);
		assertThrows(NoSuchElementException.class, () -> clienteService.remover(id));
	}

	private Cliente clienteValido() {
		var cliente = new Cliente();
		cliente.setNome("Nome");
		cliente.setContato("contato");
		cliente.setDominioAplicacao("dominio");
		cliente.setDataVencimentoDominio(LocalDate.of(2026, 1, 1));
		cliente.setInformacoesUteis("informacoes");
		cliente.setValorMensal(new BigDecimal("100.00"));
		cliente.setAtivo(1);
		cliente.setVendedorId(null);
		return cliente;
	}
}
