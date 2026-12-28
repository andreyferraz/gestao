package com.andreyferraz.gestao.module.chamado;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ChamadoRepository extends CrudRepository<Chamado, UUID> {

	@Modifying
	@Query("""
			INSERT INTO chamado (id, cliente_id, descricao_problema, status, created_at, resolved_at)
			VALUES (:id, :clienteId, :descricaoProblema, :status, :createdAt, :resolvedAt)
			""")
	void inserir(
			UUID id,
			UUID clienteId,
			String descricaoProblema,
			Chamado.Status status,
			String createdAt,
			String resolvedAt);

	@Modifying
	@Query("UPDATE chamado SET status = :status, resolved_at = :resolvedAt WHERE id = :id")
	void atualizarStatus(UUID id, Chamado.Status status, String resolvedAt);

	@Modifying
	@Query("UPDATE chamado SET descricao_problema = :descricaoProblema WHERE id = :id")
	void atualizarDescricao(UUID id, String descricaoProblema);

	@Modifying
	@Query("DELETE FROM chamado WHERE id = :id")
	void excluirPorId(UUID id);

	@Query("""
			SELECT id, cliente_id, descricao_problema, status, created_at, resolved_at
			FROM chamado
			ORDER BY CASE WHEN status = 'ABERTO' THEN 0 ELSE 1 END, created_at DESC, id DESC
			""")
	List<Chamado> findAllOrderByRecente();

	@Query("""
			SELECT id, cliente_id, descricao_problema, status, created_at, resolved_at
			FROM chamado
			WHERE status = :status
			ORDER BY created_at DESC, id DESC
			""")
	List<Chamado> findByStatusOrderByRecente(Chamado.Status status);

	@Query("SELECT COUNT(*) FROM chamado WHERE status = :status")
	long countByStatus(Chamado.Status status);
}
