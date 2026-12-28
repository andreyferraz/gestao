package com.andreyferraz.gestao.module.usuario;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.OptionalLong;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.andreyferraz.gestao.core.security.AesGcmFieldEncryptor;
import com.andreyferraz.gestao.core.security.RecoveryCodeService;
import com.andreyferraz.gestao.core.security.TotpService;
import com.andreyferraz.gestao.module.auditoria.AuditService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class Usuario2faService {

	private final UsuarioRepository usuarioRepository;
	private final JdbcTemplate jdbcTemplate;
	private final TotpService totpService;
	private final RecoveryCodeService recoveryCodeService;
	private final AesGcmFieldEncryptor encryptor;
	private final AuditService auditService;

	public TotpSetupResponse iniciarSetup(String username) {
		Usuario usuario = buscarUsuario(username);
		String secret = totpService.generateSecret();
		String otpAuthUri = totpService.buildOtpAuthUri(usuario.getUsername(), secret);
		return new TotpSetupResponse(secret, otpAuthUri);
	}

	@Transactional
	public List<String> confirmarAtivacao(String username, String pendingSecret, String code, String ipOrigem) {
		if (pendingSecret == null || pendingSecret.isBlank()) {
			throw new IllegalArgumentException("Inicie a configuração do 2FA antes de confirmar.");
		}
		Usuario usuario = buscarUsuario(username);
		OptionalLong acceptedStep = totpService.verifyCode(pendingSecret, code, null);
		if (acceptedStep.isEmpty()) {
			auditService.registrar("TOTP_ATIVACAO_FALHA", username, "USUARIO",
					usuario.getId().toString(), ipOrigem, "Código TOTP inválido na ativação");
			throw new IllegalArgumentException("Código TOTP inválido. Verifique o horário do dispositivo e tente novamente.");
		}

		String encryptedSecret = encryptor.encrypt(pendingSecret, aadTotpSecret(usuario.getId()));
		jdbcTemplate.update(
				"UPDATE usuarios SET totp_secret = ?, totp_enabled = 1, last_totp_step = ? WHERE id = ?",
				encryptedSecret,
				acceptedStep.getAsLong(),
				usuario.getId().toString());

		List<String> recoveryCodes = recoveryCodeService.regenerarCodigos(usuario.getId());
		auditService.registrar("TOTP_ATIVADO", username, "USUARIO",
				usuario.getId().toString(), ipOrigem, "2FA TOTP ativado e 8 códigos de recuperação gerados");
		return recoveryCodes;
	}

	@Transactional
	public boolean verificarSegundoFator(String username, String codeOrRecovery, String ipOrigem) {
		Usuario usuario = buscarUsuario(username);
		if (!usuario.isTotpAtivo()) {
			return false;
		}
		String input = codeOrRecovery == null ? "" : codeOrRecovery.trim();
		if (input.isEmpty()) {
			return false;
		}

		if (input.matches("^[0-9]{6}$")) {
			String decryptedSecret = encryptor.decrypt(usuario.getTotpSecret(), aadTotpSecret(usuario.getId()));
			OptionalLong acceptedStep = totpService.verifyCode(decryptedSecret, input, usuario.getLastTotpStep());
			if (acceptedStep.isPresent()) {
				jdbcTemplate.update(
						"UPDATE usuarios SET last_totp_step = ? WHERE id = ?",
						acceptedStep.getAsLong(),
						usuario.getId().toString());
				auditService.registrar("LOGIN_2FA_SUCESSO", username, "USUARIO",
						usuario.getId().toString(), ipOrigem, "Login verificado via TOTP");
				return true;
			}
		}

		if (recoveryCodeService.consumirCodigo(usuario.getId(), input)) {
			auditService.registrar("LOGIN_RECOVERY_USADO", username, "USUARIO",
					usuario.getId().toString(), ipOrigem, "Login verificado via código de recuperação de uso único");
			return true;
		}

		auditService.registrar("LOGIN_2FA_FALHA", username, "USUARIO",
				usuario.getId().toString(), ipOrigem, "Código 2FA ou recuperação inválido");
		return false;
	}

	@Transactional
	public List<String> regenerarCodigosRecuperacao(String username, String ipOrigem) {
		Usuario usuario = buscarUsuario(username);
		if (!usuario.isTotpAtivo()) {
			throw new IllegalArgumentException("Ative o 2FA antes de regenerar códigos de recuperação.");
		}
		List<String> codes = recoveryCodeService.regenerarCodigos(usuario.getId());
		auditService.registrar("RECOVERY_CODES_REGENERADOS", username, "USUARIO",
				usuario.getId().toString(), ipOrigem, "Novos códigos de recuperação emitidos");
		return codes;
	}

	@Transactional(readOnly = true)
	public Status2fa obterStatus(String username) {
		Usuario usuario = buscarUsuario(username);
		boolean enabled = usuario.isTotpAtivo();
		long restantes = enabled ? recoveryCodeService.contarRestantes(usuario.getId()) : 0L;
		return new Status2fa(enabled, restantes);
	}

	private Usuario buscarUsuario(String username) {
		return usuarioRepository.findByUsername(username)
				.orElseThrow(() -> new NoSuchElementException("Usuário não encontrado."));
	}

	public static String aadTotpSecret(UUID usuarioId) {
		return "usuarios:totp_secret:" + usuarioId;
	}

	public record TotpSetupResponse(String secret, String otpAuthUri) {
	}

	public record Status2fa(boolean totpEnabled, long recoveryCodesRestantes) {
	}
}
