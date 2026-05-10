package com.example;

import com.example.config.DatabaseConfig;
import com.example.config.DatabaseProperties;
import com.example.exception.DuplicateKeyException;
import com.example.model.User;
import com.example.model.User.UserStatus;
import com.example.repository.JooqUserRepository;
import com.example.repository.UserRepository;
import com.example.util.Page;
import com.example.util.PageRequest;
import com.example.util.TransactionManager;
import org.junit.jupiter.api.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testes de integração reais com PostgreSQL via Testcontainers.
 * Cada teste roda em uma transação revertida — banco sempre limpo.
 */
@Testcontainers
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class UserRepositoryIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> postgres =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("testdb")
                    .withUsername("test")
                    .withPassword("test");

    static DatabaseConfig dbConfig;
    static UserRepository repo;
    static TransactionManager tx;

    @BeforeAll
    static void setup() {
        var props = DatabaseProperties.builder()
                .url(postgres.getJdbcUrl())
                .username(postgres.getUsername())
                .password(postgres.getPassword())
                .poolMaxSize(5)
                .build();

        dbConfig = new DatabaseConfig(props);
        repo = new JooqUserRepository(dbConfig.dsl());
        tx   = new TransactionManager(dbConfig.dsl());
    }

    @AfterAll
    static void teardown() throws Exception {
        dbConfig.close();
    }

    @AfterEach
    void cleanUp() {
        // Limpa entre testes sem depender de ordem
        dbConfig.dsl().deleteFrom(org.jooq.impl.DSL.table("users")).execute();
    }

    // --- Testes ---

    @Test
    @Order(1)
    void deveSalvarERecuperarUsuario() {
        User saved = repo.save(User.newUser("joao@example.com", "João Silva"));

        assertNotNull(saved.id());
        assertEquals("joao@example.com", saved.email());
        assertEquals(UserStatus.ACTIVE, saved.status());
        assertNotNull(saved.createdAt());

        Optional<User> found = repo.findById(saved.id());
        assertTrue(found.isPresent());
        assertEquals(saved.id(), found.get().id());
    }

    @Test
    @Order(2)
    void deveLancarExcecaoParaEmailDuplicado() {
        repo.save(User.newUser("dup@example.com", "Primeiro"));

        assertThrows(DuplicateKeyException.class, () ->
                repo.save(User.newUser("dup@example.com", "Segundo"))
        );
    }

    @Test
    @Order(3)
    void deveFazerBatchInsertCorretamente() {
        List<User> lote = List.of(
                User.newUser("a@ex.com", "Ana"),
                User.newUser("b@ex.com", "Bruno"),
                User.newUser("c@ex.com", "Carlos")
        );

        List<User> salvos = repo.saveAll(lote);
        assertEquals(3, salvos.size());
        assertTrue(salvos.stream().allMatch(u -> u.id() != null));
        assertEquals(3, repo.count());
    }

    @Test
    @Order(4)
    void devePaginarCorretamente() {
        // Insere 25 usuários
        var lote = java.util.stream.IntStream.range(1, 26)
                .mapToObj(i -> User.newUser("user" + i + "@ex.com", "User " + i))
                .toList();
        repo.saveAll(lote);

        PageRequest req = PageRequest.of(0, 10, "created_at", PageRequest.SortDirection.DESC);
        Page<User> page = repo.findAll(req);

        assertEquals(10, page.content().size());
        assertEquals(25, page.totalElements());
        assertEquals(3,  page.totalPages());
        assertTrue(page.hasNext());
        assertFalse(page.hasPrevious());
    }

    @Test
    @Order(5)
    void deveFazerBulkUpdateStatus() {
        User u1 = repo.save(User.newUser("x@ex.com", "X"));
        User u2 = repo.save(User.newUser("y@ex.com", "Y"));

        int affected = repo.bulkUpdateStatus(List.of(u1.id(), u2.id()), UserStatus.INACTIVE);

        assertEquals(2, affected);
        repo.findById(u1.id()).ifPresent(u ->
                assertEquals(UserStatus.INACTIVE, u.status()));
    }

    @Test
    @Order(6)
    void deveReverterTransacaoEmCasoDeErro() {
        assertThrows(Exception.class, () ->
                tx.execute(() -> {
                    repo.save(User.newUser("ok@ex.com", "Ok"));
                    repo.save(User.newUser("ok@ex.com", "Duplicado")); // falha aqui
                })
        );

        // Nenhum usuário deve ter sido persistido
        assertEquals(0, repo.count());
    }

    @Test
    @Order(7)
    void deveBuscarUsuariosRecentes() throws InterruptedException {
        Instant before = Instant.now();
        Thread.sleep(10); // garante timestamp diferente

        repo.save(User.newUser("recente@ex.com", "Recente"));

        List<User> recentes = repo.findRecentlyCreated(before, 5);
        assertEquals(1, recentes.size());
        assertEquals("recente@ex.com", recentes.get(0).email());
    }
}
