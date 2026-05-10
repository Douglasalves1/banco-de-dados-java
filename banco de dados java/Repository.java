package com.example.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Contrato genérico para repositórios.
 *
 * @param <T>  tipo da entidade
 * @param <ID> tipo do identificador
 */
public interface Repository<T, ID> {

    /** Salva uma nova entidade. Retorna a entidade com ID gerado. */
    T save(T entity);

    /** Salva todas as entidades em lote (batch insert). */
    List<T> saveAll(Collection<T> entities);

    /** Atualiza uma entidade existente. Retorna a entidade atualizada. */
    T update(T entity);

    /** Busca por ID. */
    Optional<T> findById(ID id);

    /** Retorna todos os registros (use com paginação em produção). */
    List<T> findAll();

    /** Deleta por ID. Retorna true se algum registro foi afetado. */
    boolean deleteById(ID id);

    /** Verifica existência por ID. */
    boolean existsById(ID id);

    /** Conta total de registros. */
    long count();
}
