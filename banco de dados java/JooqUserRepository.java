package com.example.repository;

import com.example.exception.DataAccessException;
import com.example.exception.DuplicateKeyException;
import com.example.exception.EntityNotFoundException;
import com.example.model.User;
import com.example.model.User.UserStatus;
import com.example.util.Page;
import com.example.util.PageRequest;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.SortField;
import org.jooq.exception.DataChangedException;
import org.jooq.impl.DSL;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.jooq.impl.DSL.*;

/**
 * Implementação jOOQ do repositório de usuários.
 *
 * <p>Características:
 * <ul>
 *   <li>SQL type-safe via jOOQ DSL</li>
 *   <li>Batch insert otimizado com reWriteBatchedInserts</li>
 *   <li>Mapeamento explícito de entidade → record → entidade</li>
 *   <li>Tratamento granular de exceções do banco</li>
 *   <li>Logging estruturado (sem dados sensíveis)</li>
 * </ul>
 */
public class JooqUserRepository implements UserRepository {

    private static final Logger log = LoggerFactory.getLogger(JooqUserRepository.class);

    // Constantes de tabela/colunas (evitam magic strings)
    private static final String TABLE      = "users";
    private static final String COL_ID     = "id";
    private static final String COL_EMAIL  = "email";
    private static final String COL_NAME   = "name";
    private static final String COL_STATUS = "status";
    private static final String COL_CREATED = "created_at";
    private static final String COL_UPDATED = "updated_at";

    private final DSLContext dsl;

    public JooqUserRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    // --- CRUD base ---

    @Override
    public User save(User user) {
        log.debug("Inserindo usuário email=***");
        try {
            Record record = dsl.insertInto(table(TABLE))
                    .columns(
                            field(COL_EMAIL),
                            field(COL_NAME),
                            field(COL_STATUS)
                    )
                    .values(user.email(), user.name(), user.status().name())
                    .returning(asterisk())
                    .fetchOne();

            if (record == null) throw new DataAccessException("INSERT não retornou registro");
            return toEntity(record);

        } catch (org.jooq.exception.DataAccessException e) {
            if (isUniqueViolation(e)) {
                throw new DuplicateKeyException("Email já cadastrado", e);
            }
            throw new DataAccessException("Erro ao inserir usuário", e);
        }
    }

    @Override
    public List<User> saveAll(Collection<User> users) {
        if (users.isEmpty()) return List.of();

        log.debug("Batch insert de {} usuários", users.size());
        try {
            var insert = dsl.insertInto(table(TABLE),
                    field(COL_EMAIL), field(COL_NAME), field(COL_STATUS));

            for (User u : users) {
                insert = insert.values(u.email(), u.name(), u.status().name());
            }

            return insert.returning(asterisk())
                    .fetch()
                    .map(this::toEntity);

        } catch (org.jooq.exception.DataAccessException e) {
            if (isUniqueViolation(e)) {
                throw new DuplicateKeyException("Email duplicado no lote", e);
            }
            throw new DataAccessException("Erro no batch insert", e);
        }
    }

    @Override
    public User update(User user) {
        if (user.id() == null) throw new IllegalArgumentException("ID é obrigatório para update");

        log.debug("Atualizando usuário id={}", user.id());
        try {
            Record record = dsl.update(table(TABLE))
                    .set(field(COL_NAME),   user.name())
                    .set(field(COL_STATUS), user.status().name())
                    .set(field(COL_UPDATED), DSL.currentOffsetDateTime())
                    .where(field(COL_ID).eq(user.id()))
                    .returning(asterisk())
                    .fetchOne();

            if (record == null) throw new EntityNotFoundException("Usuário não encontrado: " + user.id());
            return toEntity(record);

        } catch (DataChangedException e) {
            throw new DataAccessException("Conflito de concorrência ao atualizar usuário", e);
        }
    }

    @Override
    public Optional<User> findById(UUID id) {
        return dsl.select(asterisk())
                .from(table(TABLE))
                .where(field(COL_ID).eq(id))
                .fetchOptional()
                .map(this::toEntity);
    }

    @Override
    public List<User> findAll() {
        return dsl.select(asterisk())
                .from(table(TABLE))
                .orderBy(field(COL_CREATED).desc())
                .fetch()
                .map(this::toEntity);
    }

    @Override
    public boolean deleteById(UUID id) {
        int affected = dsl.deleteFrom(table(TABLE))
                .where(field(COL_ID).eq(id))
                .execute();
        log.debug("Delete id={} affected={}", id, affected);
        return affected > 0;
    }

    @Override
    public boolean existsById(UUID id) {
        return dsl.fetchExists(
                dsl.selectOne()
                        .from(table(TABLE))
                        .where(field(COL_ID).eq(id))
        );
    }

    @Override
    public long count() {
        Long result = dsl.selectCount()
                .from(table(TABLE))
                .fetchOne(0, Long.class);
        return result != null ? result : 0L;
    }

    // --- Queries específicas ---

    @Override
    public Optional<User> findByEmail(String email) {
        return dsl.select(asterisk())
                .from(table(TABLE))
                .where(lower(field(COL_EMAIL, String.class)).eq(email.toLowerCase()))
                .fetchOptional()
                .map(this::toEntity);
    }

    @Override
    public List<User> findByStatus(UserStatus status) {
        return dsl.select(asterisk())
                .from(table(TABLE))
                .where(field(COL_STATUS).eq(status.name()))
                .orderBy(field(COL_CREATED).desc())
                .fetch()
                .map(this::toEntity);
    }

    @Override
    public int bulkUpdateStatus(List<UUID> ids, UserStatus newStatus) {
        if (ids.isEmpty()) return 0;
        log.debug("Bulk update status={} para {} registros", newStatus, ids.size());
        return dsl.update(table(TABLE))
                .set(field(COL_STATUS), newStatus.name())
                .set(field(COL_UPDATED), DSL.currentOffsetDateTime())
                .where(field(COL_ID).in(ids))
                .execute();
    }

    @Override
    public List<User> findRecentlyCreated(Instant after, int limit) {
        return dsl.select(asterisk())
                .from(table(TABLE))
                .where(field(COL_CREATED).gt(toOffset(after)))
                .orderBy(field(COL_CREATED).desc())
                .limit(limit)
                .fetch()
                .map(this::toEntity);
    }

    // --- Paginação ---

    @Override
    public Page<User> findAll(PageRequest request) {
        SortField<?> sort = buildSort(request);

        List<User> items = dsl.select(asterisk())
                .from(table(TABLE))
                .orderBy(sort)
                .limit(request.size())
                .offset((long) request.page() * request.size())
                .fetch()
                .map(this::toEntity);

        long total = count();
        return Page.of(items, total, request);
    }

    // --- Mapeamento ---

    private User toEntity(Record r) {
        return new User(
                r.get(COL_ID, UUID.class),
                r.get(COL_EMAIL, String.class),
                r.get(COL_NAME, String.class),
                UserStatus.valueOf(r.get(COL_STATUS, String.class)),
                toInstant(r.get(COL_CREATED, OffsetDateTime.class)),
                toInstant(r.get(COL_UPDATED, OffsetDateTime.class))
        );
    }

    // --- Utilitários privados ---

    private SortField<?> buildSort(PageRequest req) {
        Field<?> col = switch (req.sortBy()) {
            case "email"      -> field(COL_EMAIL);
            case "name"       -> field(COL_NAME);
            case "updated_at" -> field(COL_UPDATED);
            default           -> field(COL_CREATED);
        };
        return req.isAscending() ? col.asc() : col.desc();
    }

    private static Instant toInstant(OffsetDateTime odt) {
        return odt == null ? null : odt.toInstant();
    }

    private static OffsetDateTime toOffset(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    private static boolean isUniqueViolation(org.jooq.exception.DataAccessException e) {
        // PSQLException: código 23505 = unique_violation
        Throwable cause = e.getCause();
        return cause != null && cause.getMessage() != null
                && cause.getMessage().contains("23505");
    }
}
