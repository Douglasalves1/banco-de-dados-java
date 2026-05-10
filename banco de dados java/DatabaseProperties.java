package com.example.config;

import java.util.Properties;

/**
 * Configurações do banco de dados com validação na construção.
 * Record imutável — ideal para injeção de dependência.
 */
public record DatabaseProperties(
        String url,
        String username,
        String password,
        int poolMaxSize,
        int poolMinIdle,
        long connectionTimeoutMs,
        long idleTimeoutMs,
        long maxLifetimeMs,
        long keepaliveTimeMs
) {
    // Compact constructor com validações
    public DatabaseProperties {
        if (url == null || url.isBlank())       throw new IllegalArgumentException("url é obrigatória");
        if (username == null || username.isBlank()) throw new IllegalArgumentException("username é obrigatório");
        if (poolMaxSize <= 0)                   throw new IllegalArgumentException("poolMaxSize deve ser > 0");
        if (poolMinIdle < 0)                    throw new IllegalArgumentException("poolMinIdle não pode ser negativo");
        if (poolMinIdle > poolMaxSize)          throw new IllegalArgumentException("poolMinIdle não pode exceder poolMaxSize");
    }

    /** Defaults de produção sensatos. */
    public static DatabaseProperties from(Properties p) {
        return new DatabaseProperties(
                require(p, "db.url"),
                require(p, "db.username"),
                p.getProperty("db.password", ""),
                Integer.parseInt(p.getProperty("db.pool.maxSize", "10")),
                Integer.parseInt(p.getProperty("db.pool.minIdle", "2")),
                Long.parseLong(p.getProperty("db.pool.connectionTimeoutMs", "30000")),
                Long.parseLong(p.getProperty("db.pool.idleTimeoutMs", "600000")),
                Long.parseLong(p.getProperty("db.pool.maxLifetimeMs", "1800000")),
                Long.parseLong(p.getProperty("db.pool.keepaliveTimeMs", "60000"))
        );
    }

    /** Builder fluente para testes e configuração programática. */
    public static Builder builder() { return new Builder(); }

    private static String require(Properties p, String key) {
        String v = p.getProperty(key);
        if (v == null || v.isBlank()) throw new IllegalArgumentException("Propriedade obrigatória ausente: " + key);
        return v;
    }

    public static final class Builder {
        private String url;
        private String username;
        private String password = "";
        private int poolMaxSize = 10;
        private int poolMinIdle = 2;
        private long connectionTimeoutMs = 30_000;
        private long idleTimeoutMs      = 600_000;
        private long maxLifetimeMs      = 1_800_000;
        private long keepaliveTimeMs    = 60_000;

        public Builder url(String url)               { this.url = url; return this; }
        public Builder username(String u)            { this.username = u; return this; }
        public Builder password(String p)            { this.password = p; return this; }
        public Builder poolMaxSize(int s)            { this.poolMaxSize = s; return this; }
        public Builder poolMinIdle(int i)            { this.poolMinIdle = i; return this; }
        public Builder connectionTimeoutMs(long ms)  { this.connectionTimeoutMs = ms; return this; }
        public Builder idleTimeoutMs(long ms)        { this.idleTimeoutMs = ms; return this; }
        public Builder maxLifetimeMs(long ms)        { this.maxLifetimeMs = ms; return this; }
        public Builder keepaliveTimeMs(long ms)      { this.keepaliveTimeMs = ms; return this; }

        public DatabaseProperties build() {
            return new DatabaseProperties(
                    url, username, password, poolMaxSize, poolMinIdle,
                    connectionTimeoutMs, idleTimeoutMs, maxLifetimeMs, keepaliveTimeMs
            );
        }
    }
}
