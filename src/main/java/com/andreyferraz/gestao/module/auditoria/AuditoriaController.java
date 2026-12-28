package com.andreyferraz.gestao.module.auditoria;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/auditoria")
@RequiredArgsConstructor
public class AuditoriaController {

	private final AuditService auditService;

	@GetMapping
	public ResponseEntity<List<AuditEvent>> listarRecentes(
			@RequestParam(defaultValue = "50") int limit) {
		return ResponseEntity.ok(auditService.listarRecentes(limit));
	}
}
