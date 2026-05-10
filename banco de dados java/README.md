# Braço de Dados — Java Sênior

Framework de acesso a dados production-ready, sem Spring, com HikariCP + jOOQ + Flyway.

## Arquitetura

```
config/
  DatabaseConfig.java       # Bootstrap: pool + migrations + DSL
  DatabaseProperties.java   # Record imutável com validação

repository/
  Repository.java           # Contrato genérico (CRUD + batch)
  PageableRepository.java   # Extensão de paginação/ordenação
  UserRepository.java       # Contrato específico de domínio
  JooqUserRepository.java   # Implementação com jOOQ (SQL type-safe)

model/
  User.java                 # Entidade de domínio (record imutável)

util/
  TransactionManager.java   # Transações explícitas + savepoints
  Page.java / PageRequest.java  # Value objects de paginação

exception/
  DataAccessException.java  # Exceção raiz (unchecked)
  DuplicateKeyException.java
  EntityNotFoundException.java

resources/db/migration/
  V1__create_users_table.sql  # Schema Flyway com triggers e índices
```

## Decisões de design

| Decisão | Motivo |
|---|---|
| **jOOQ** em vez de JDBC puro | SQL type-safe, sem concatenação de strings, refactoring seguro |
| **HikariCP** | Pool mais rápido disponível; telemetria via JMX |
| **Records Java 17** | Imutabilidade garantida pelo compilador; zero boilerplate |
| **Flyway** | Versionamento de schema como código; auditável |
| **Exceções unchecked** | Callers decidem o que capturar; evita checked exception hell |
| **Batch insert via jOOQ** | `reWriteBatchedInserts=true` agrupa INSERTs em um único round-trip |
| **Testcontainers** | Testes de integração contra PostgreSQL real, sem mocks frágeis |

## Como usar

```java
// 1. Configurar
DatabaseConfig db = DatabaseConfig.fromClasspath("database.properties");
UserRepository users = new JooqUserRepository(db.dsl());
TransactionManager tx = new TransactionManager(db.dsl());

// 2. Salvar
User user = users.save(User.newUser("joao@example.com", "João"));

// 3. Buscar paginado
Page<User> page = users.findAll(
    PageRequest.of(0, 20, "created_at", SortDirection.DESC)
);

// 4. Transação
tx.execute(() -> {
    users.bulkUpdateStatus(ids, INACTIVE);
    // se qualquer operação falhar → rollback automático
});

// 5. Fechar (ou via try-with-resources)
db.close();
```

## Propriedades de configuração

```properties
# database.properties
db.url=jdbc:postgresql://localhost:5432/mydb
db.username=app
db.password=secret

# Pool (defaults sensatos abaixo)
db.pool.maxSize=10
db.pool.minIdle=2
db.pool.connectionTimeoutMs=30000
db.pool.idleTimeoutMs=600000
db.pool.maxLifetimeMs=1800000
db.pool.keepaliveTimeMs=60000
```

## Executar testes

```bash
mvn test
# Requer Docker para subir o PostgreSQL via Testcontainers
```

## Próximos passos sugeridos

- **Cache de segundo nível**: Caffeine na frente dos `findById` de leitura intensiva
- **Retry automático**: Spring Retry ou Resilience4j para transient failures
- **Observabilidade**: Micrometer + Prometheus via HikariCP JMX beans
- **Code generation**: jOOQ pode gerar classes tipo-seguras do schema via Maven plugin
- **Soft delete**: adicionar coluna `deleted_at` e filtro global nas queries
