package io.github.jccrisostomo.auctionhouse.web;

import io.github.jccrisostomo.auctionhouse.config.DatabaseConfig;
import io.github.jccrisostomo.auctionhouse.model.Organization;
import io.github.jccrisostomo.auctionhouse.model.Role;
import io.github.jccrisostomo.auctionhouse.model.User;
import io.github.jccrisostomo.auctionhouse.model.UserStatus;
import io.github.jccrisostomo.auctionhouse.persistence.CredentialRepository;
import io.github.jccrisostomo.auctionhouse.persistence.DatabasePool;
import io.github.jccrisostomo.auctionhouse.persistence.OrganizationRepository;
import io.github.jccrisostomo.auctionhouse.persistence.UserRepository;
import io.github.jccrisostomo.auctionhouse.security.JwtTokenService;
import io.github.jccrisostomo.auctionhouse.security.PasswordHasher;
import io.github.jccrisostomo.auctionhouse.service.AuthenticationService;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.http.HttpServer;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.Router;
import io.vertx.sqlclient.Pool;
import io.vertx.sqlclient.Tuple;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
class LoginRoutesTest {

    private static final String TEST_SECRET =
            "test-only-jwt-signing-secret-at-least-32-bytes";

    @Container
    private static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:17")
                    .withDatabaseName("auction_house_test")
                    .withUsername("test_user")
                    .withPassword("test_password");

    private Vertx vertx;
    private Pool pool;
    private HttpServer server;
    private JwtTokenService tokens;
    private UUID userId;
    private String username;
    private String password;

    @BeforeAll
    static void migrateDatabase() {
        Flyway.configure()
                .dataSource(
                        POSTGRES.getJdbcUrl(),
                        POSTGRES.getUsername(),
                        POSTGRES.getPassword()
                )
                .locations("classpath:db/migration")
                .cleanDisabled(true)
                .load()
                .migrate();
    }

    @BeforeEach
    void setUp() throws Exception {
        vertx = Vertx.vertx();

        DatabaseConfig config = new DatabaseConfig(
                POSTGRES.getHost(),
                POSTGRES.getMappedPort(5432),
                POSTGRES.getDatabaseName(),
                POSTGRES.getUsername(),
                POSTGRES.getPassword()
        );

        pool = DatabasePool.create(vertx, config);
        PasswordHasher hasher = new PasswordHasher();

        Organization organization = await(
                new OrganizationRepository(pool).create(
                        "Org " + UUID.randomUUID()
                )
        );

        username = "trader" + UUID.randomUUID()
                .toString().substring(0, 8);
        password = "SecurePassword123!";

        User user = await(
                new UserRepository(pool).create(
                        organization.id(),
                        username,
                        hasher.hash(password),
                        Role.USER
                )
        );

        userId = user.id();
        tokens = new JwtTokenService(vertx, TEST_SECRET);

        AuthenticationService authentication =
                new AuthenticationService(
                        vertx,
                        new CredentialRepository(pool),
                        hasher
                );

        Router router = Router.router(vertx);
        LoginRoutes.register(router, authentication, tokens);

        server = await(
                vertx.createHttpServer()
                        .requestHandler(router)
                        .listen(0)
        );
    }

    @AfterEach
    void tearDown() throws Exception {
        try {
            await(server.close());
        } finally {
            try {
                await(pool.close());
            } finally {
                await(vertx.close());
            }
        }
    }

    @Test
    void returnsTokenForValidCredentials() throws Exception {
        HttpResponse<String> response = login(
                new JsonObject()
                        .put("username", username)
                        .put("password", password)
                        .encode()
        );

        assertEquals(200, response.statusCode());

        JsonObject body = new JsonObject(response.body());
        String token = body.getString("access_token");

        assertEquals("Bearer", body.getString("token_type"));
        assertEquals(900, body.getInteger("expires_in"));
        assertEquals(userId, await(tokens.verify(token)));
    }

    @Test
    void rejectsIncorrectPassword() throws Exception {
        HttpResponse<String> response = login(
                new JsonObject()
                        .put("username", username)
                        .put("password", "WrongPassword123!")
                        .encode()
        );

        assertEquals(401, response.statusCode());
        assertFalse(response.body().contains("access_token"));
    }

    @Test
    void rejectsUnknownUsername() throws Exception {
        HttpResponse<String> response = login(
                new JsonObject()
                        .put("username", "unknown" + UUID.randomUUID())
                        .put("password", password)
                        .encode()
        );

        assertEquals(401, response.statusCode());
    }

    @Test
    void rejectsBlockedUser() throws Exception {
        await(
                pool.preparedQuery(
                        "UPDATE users SET status = $1 WHERE id = $2"
                ).execute(
                        Tuple.of(UserStatus.BLOCKED.name(), userId)
                )
        );

        HttpResponse<String> response = login(
                new JsonObject()
                        .put("username", username)
                        .put("password", password)
                        .encode()
        );

        assertEquals(401, response.statusCode());
    }

    @Test
    void rejectsMissingPassword() throws Exception {
        HttpResponse<String> response = login(
                new JsonObject()
                        .put("username", username)
                        .encode()
        );

        assertEquals(400, response.statusCode());
    }

    @Test
    void rejectsMalformedJson() throws Exception {
        HttpResponse<String> response = login("{invalid-json");

        assertEquals(400, response.statusCode());
    }

    private HttpResponse<String> login(String json)
            throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(
                        "http://127.0.0.1:" + server.actualPort()
                                + "/auth/login"
                ))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();

        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(
                    request,
                    HttpResponse.BodyHandlers.ofString()
            );
        }
    }

    private static <T> T await(Future<T> future) throws Exception {
        return future.toCompletionStage()
                .toCompletableFuture()
                .get(20, TimeUnit.SECONDS);
    }
}
