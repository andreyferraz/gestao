package com.andreyferraz.gestao.module.usuario;

import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Table("usuarios")
public class Usuario {

	@Id
	private UUID id;

	private String username;

	private String senha;

	private Integer ativo;

	private String role;

	@Column("totp_secret")
	private String totpSecret;

	@Column("totp_enabled")
	private Integer totpEnabled;

	@Column("last_totp_step")
	private Long lastTotpStep;

	public Usuario(UUID id, String username, String senha, Integer ativo, String role) {
		this(id, username, senha, ativo, role, null, 0, null);
	}

	public boolean isTotpAtivo() {
		return totpEnabled != null && totpEnabled == 1 && totpSecret != null && !totpSecret.isBlank();
	}
}
