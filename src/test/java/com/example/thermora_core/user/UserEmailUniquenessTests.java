package com.example.thermora_core.user;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import javax.sql.DataSource;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Requires PostgreSQL. Uses temporary schemas, so existing application data is not touched. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class UserEmailUniquenessTests {

    private static final String SCHEMA = randomSchema();
    private static final int CONCURRENT_REQUESTS = 8;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbc;

    @Value("${local.server.port}")
    private int port;

    @DynamicPropertySource
    static void isolatedSchema(DynamicPropertyRegistry registry) {
        String secret = UUID.randomUUID().toString() + UUID.randomUUID();
        registry.add("jwt.secret", () -> secret);
        registry.add("spring.flyway.default-schema", () -> SCHEMA);
        registry.add("spring.datasource.hikari.schema", () -> SCHEMA);
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> SCHEMA);
    }

    @AfterAll
    static void dropSchema(@Autowired JdbcTemplate jdbc) {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    @Test
    void concurrentRegistrationsCreateOnlyOneAccount() {
        String email = "race@example.com";
        String body = "{\"name\":\"Test User\",\"email\":\"" + email + "\",\"password\":\""
                + UUID.randomUUID() + "\"}";
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/auth/register"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        HttpClient client = HttpClient.newHttpClient();

        List<CompletableFuture<HttpResponse<String>>> responses = IntStream.range(0, CONCURRENT_REQUESTS)
                .mapToObj(i -> client.sendAsync(request, HttpResponse.BodyHandlers.ofString()))
                .toList();
        List<Integer> statuses = responses.stream().map(r -> r.join().statusCode()).sorted().toList();

        assertEquals(1, countUsers(SCHEMA, email));
        assertEquals(List.of(201, 409, 409, 409, 409, 409, 409, 409), statuses);
    }

    @Test
    void migrationStopsOnDuplicatesAndSucceedsAfterCleanup() {
        String schema = randomSchema();
        String email = "duplicate@example.com";
        try {
            flyway(schema, "1").migrate();
            insertUser(schema, email);
            UUID duplicateId = insertUser(schema, email);

            assertThrows(FlywayException.class, () -> flyway(schema, "2").migrate());
            assertEquals(2, countUsers(schema, email));

            jdbc.update("DELETE FROM " + schema + ".users WHERE id = ?", duplicateId);
            assertEquals(1, flyway(schema, "2").migrate().migrationsExecuted);
        } finally {
            jdbc.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
        }
    }

    private Flyway flyway(String schema, String target) {
        return Flyway.configure().dataSource(dataSource).defaultSchema(schema).target(target).load();
    }

    private UUID insertUser(String schema, String email) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO " + schema + ".users (id, name, email, password_hash, created_at) "
                + "VALUES (?, 'Test User', ?, 'not-a-real-hash', now())", id, email);
        return id;
    }

    private int countUsers(String schema, String email) {
        return jdbc.queryForObject("SELECT count(*) FROM " + schema + ".users WHERE email = ?", Integer.class, email);
    }

    private static String randomSchema() {
        return "test_" + UUID.randomUUID().toString().replace("-", "");
    }
}
