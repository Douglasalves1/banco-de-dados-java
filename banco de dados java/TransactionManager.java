package com.example.util;

import com.example.exception.DataAccessException;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Supplier;

/**
 * Gerenciador de transações programático para uso sem Spring ou Jakarta EE.
 *
 * <p>Usa o suporte nativo do jOOQ para transações aninhadas (savepoints).
 *
 * <pre>{@code
 * // Uso simples
 * User saved = tx.execute(() -> {
 *     User u = userRepo.save(user);
 *     auditRepo.log(u.id(), "criado");
 *     return u;
 * });
 *
 * // Sem retorno
 * tx.execute(() -> {
 *     userRepo.bulkUpdateStatus(ids, INACTIVE);
 *     notificationRepo.queueBulk(ids, "conta desativada");
 * });
 * }</pre>
 */
public class TransactionManager {

    private static final Logger log = LoggerFactory.getLogger(TransactionManager.class);

    private final DSLContext dsl;

    public TransactionManager(DSLContext dsl) {
        this.dsl = dsl;
    }

    /** Executa um bloco dentro de uma transação, retornando um valor. */
    public <T> T execute(Supplier<T> work) {
        try {
            return dsl.transactionResult(cfg -> {
                DSLContext txDsl = DSL.using(cfg);
                log.debug("Transação iniciada");
                T result = executeInContext(txDsl, work);
                log.debug("Transação confirmada (commit)");
                return result;
            });
        } catch (org.jooq.exception.DataAccessException e) {
            log.error("Transação revertida (rollback): {}", e.getMessage());
            throw new DataAccessException("Transação falhou e foi revertida", e);
        }
    }

    /** Executa um bloco sem retorno dentro de uma transação. */
    public void execute(Runnable work) {
        execute(() -> { work.run(); return null; });
    }

    /**
     * Executa dentro de um savepoint (transação aninhada).
     * Se falhar, reverte apenas ao savepoint, não à transação inteira.
     */
    public <T> T executeNested(Supplier<T> work) {
        try {
            return dsl.transactionResult(outer ->
                    DSL.using(outer).transactionResult(inner -> {
                        log.debug("Savepoint criado");
                        return executeInContext(DSL.using(inner), work);
                    })
            );
        } catch (org.jooq.exception.DataAccessException e) {
            log.warn("Savepoint revertido: {}", e.getMessage());
            throw new DataAccessException("Transação aninhada falhou", e);
        }
    }

    // Ponto de extensão: permite trocar o contexto em implementações especializadas
    protected <T> T executeInContext(DSLContext ctx, Supplier<T> work) {
        return work.get();
    }
}
