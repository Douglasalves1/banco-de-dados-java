package com.example.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

/**
 * Ponto central de configuração do banco de dados.
 *
 * <p>Responsabilidades:
 * <ul>
 *   <li>Inicializa o pool HikariCP com configurações otimizadas</li>
 *   <li>Executa migrations Flyway ao inicializar</li>
 *   <li>Provê DSLContext do jOOQ para uso nos repositórios</li>
 *   <li>Implementa Closeable para fechar o pool corretamente</li>
 * </ul>
 */
public class DatabaseConfig implements Closeable {

    private static final Logger log = LoggerFactory.getLogger(DatabaseConfig.class);

    private final HikariDataSource dataSource;
    private final DSLContext dsl;

    public DatabaseConfig(DatabaseProperties props) {
        this.dataSource = buildPool(props);
        runMigrations(dataSource);
        this.dsl = DSL.using(dataSource, SQLDialect.POSTGRES);
        log.info("Database config initialized. Pool max-size={}", props.poolMaxSize());
    }

    /** Carrega configuração de um arquivo .properties no classpath. */
    public static DatabaseConfig fromClasspath(String resourcePath) {
        Properties raw = loadProperties(resourcePath);
        return new DatabaseConfig(DatabaseProperties.from(raw));
    }

    public DSLContext dsl() {
        return dsl;
    }

    public DataSource dataSource() {
        return dataSource;
    }

    @Override
    public void close() throws IOException {
        if (!dataSource.isClosed()) {
            log.info("Closing HikariCP pool...");
            dataSource.close();
        }
    }

    // --- privados ---

    private HikariDataSource buildPool(DatabaseProperties props) {
        HikariConfig config = new HikariConfig();

        config.setJdbcUrl(props.url());
        config.setUsername(props.username());
        config.setPassword(props.password());
        config.setDriverClassName("org.postgresql.Driver");

        // Pool sizing (regra de thumb: (2 × núcleos) + disco efetivo)
        config.setMaximumPoolSize(props.poolMaxSize());
        config.setMinimumIdle(props.poolMinIdle());
        config.setConnectionTimeout(props.connectionTimeoutMs());
        config.setIdleTimeout(props.idleTimeoutMs());
        config.setMaxLifetime(props.maxLifetimeMs());
        config.setKeepaliveTime(props.keepaliveTimeMs());

        // Diagnostics
        config.setPoolName("app-pool");
        config.setRegisterMbeans(true);

        // Otimizações PostgreSQL
        config.addDataSourceProperty("cachePrepStmts", "true");
        config.addDataSourceProperty("prepStmtCacheSize", "250");
        config.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        config.addDataSourceProperty("useServerPrepStmts", "true");
        config.addDataSourceProperty("reWriteBatchedInserts", "true");

        // Validação de conexão
        config.setConnectionTestQuery("SELECT 1");
        config.setValidationTimeout(3_000);

        return new HikariDataSource(config);
    }

    private void runMigrations(DataSource ds) {
        log.info("Running Flyway migrations...");
        Flyway flyway = Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .validateOnMigrate(true)
                .outOfOrder(false)
                .load();
        var result = flyway.migrate();
        log.info("Flyway applied {} migration(s). Schema version={}",
                result.migrationsExecuted, result.targetSchemaVersion);
    }

    private static Properties loadProperties(String path) {
        Properties props = new Properties();
        try (InputStream is = Thread.currentThread()
                .getContextClassLoader()
                .getResourceAsStream(path)) {
            if (is == null) {
                throw new IllegalArgumentException("Properties não encontrado: " + path);
            }
            props.load(is);
        } catch (IOException e) {
            throw new RuntimeException("Falha ao carregar configurações: " + path, e);
        }
        return props;
    }
}
