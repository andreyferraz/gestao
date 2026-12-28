package com.andreyferraz.gestao.module.auditoria;

import java.util.UUID;

public record AuditEvent(
		UUID id,
		String evento,
		String usuario,
		String alvoTipo,
		String alvoId,
		String ipOrigem,
		String detalhes,
		String createdAt) {
}
