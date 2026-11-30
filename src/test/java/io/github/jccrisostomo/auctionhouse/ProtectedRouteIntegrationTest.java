package io.github.jccrisostomo.auctionhouse;

import io.github.jccrisostomo.auctionhouse.config.DatabaseConfig;
import io.github.jccrisostomo.auctionhouse.model.Organization;
import io.github.jccrisostomo.auctionhouse.model.Role;
import io.github.jccrisostomo.auctionhouse.model.User;
import io.github.jccrisostomo.auctionhouse.model.UserStatus;
import io.github.jccrisostomo.auctionhouse.persistence.DatabasePool;
import io.github.jccrisostomo.auctionhouse.persistence.OrganizationRepository;
import io.github.jccrisostomo.auctionhouse.persistence.UserRepository;
import io.github.jccrisostomo.auctionhouse.security.JwtTokenService;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.auth.JWTOptions;
import io.vertx.ext.auth.PubSecKeyOptions;
import io.vertx.ext.auth.jwt.JWTAuth;
import io.vertx.ext.auth.jwt.JWTAuthOptions;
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
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Testcontainers
class ProtectedRouteIntegrationTest {

    private static final String TEST_SECRET =
            "test-only-jwt-signing-secret-at-least-32-bytes";

    @Container
    private static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:17")
                    .withDatabaseName("auction_house_test")
                    .withUsername("test_user")
                    .withPassword("test_password");

    private Vertx vertx;
    private AuctionHouseVerticle verticle;
    private JwtTokenService tokens;
    private Pool pool;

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

        verticle = new AuctionHouseVerticle(
                0,
                config,
                TEST_SECRET
        );

        await(vertx.deployVerticle(verticle));

        tokens = new JwtTokenService(vertx, TEST_SECRET);
    }

    @AfterEach
    void tearDown() throws Exception {
        try {
            if (pool != null) {
                await(pool.close());
            }
        } finally {
            await(vertx.close());
        }
    }

    @Test
    void allowsValidBearerToken() throws Exception {
        User user = createUser();
        String token = tokens.issue(user.id());

        HttpResponse<String> response = get(
                "/auth/me",
                token
        );

        assertEquals(200, response.statusCode());

        JsonObject body = new JsonObject(response.body());

        assertEquals(
                user.id().toString(),
                body.getString("user_id")
        );
    }

    @Test
    void rejectsMissingBearerToken() throws Exception {
        HttpResponse<String> response = get(
                "/auth/me",
                null
        );

        assertEquals(401, response.statusCode());
    }

    @Test
    void rejectsInvalidBearerToken() throws Exception {
        HttpResponse<String> response = get(
                "/auth/me",
                "not-a-valid-jwt"
        );

        assertEquals(401, response.statusCode());
    }

    @Test
    void rejectsTokenSignedWithDifferentSecret() throws Exception {
        JwtTokenService otherTokens = new JwtTokenService(
                vertx,
                "another-test-signing-secret-at-least-32-bytes"
        );

        User user = createUser();
        String token = otherTokens.issue(user.id());

        HttpResponse<String> response = get(
                "/auth/me",
                token
        );

        assertEquals(401, response.statusCode());
    }

    @Test
    void rejectsExpiredBearerToken() throws Exception {
        JWTAuth provider = JWTAuth.create(
                vertx,
                new JWTAuthOptions()
                        .addPubSecKey(
                                new PubSecKeyOptions()
                                        .setAlgorithm("HS256")
                                        .setBuffer(TEST_SECRET)
                        )
        );

        long now = Instant.now().getEpochSecond();

        JsonObject claims = new JsonObject()
                .put("iat", now - 1800)
                .put("exp", now - 900);

        User user = createUser();

        JWTOptions options = new JWTOptions()
                .setAlgorithm("HS256")
                .setSubject(user.id().toString())
                .setIssuer("auction-house")
                .addAudience("auction-house-api");

        String token = provider.generateToken(claims, options);

        HttpResponse<String> response = get(
                "/auth/me",
                token
        );

        assertEquals(401, response.statusCode());
    }

    @Test
    void rejectsBlockedUserWithValidToken() throws Exception {
        User user = createUser();
        String token = tokens.issue(user.id());

        await(
                pool.preparedQuery(
                        "UPDATE users SET status = $1 WHERE id = $2"
                ).execute(
                        Tuple.of(UserStatus.BLOCKED.name(), user.id())
                )
        );

        HttpResponse<String> response = get(
                "/auth/me",
                token
        );

        assertEquals(403, response.statusCode());
    }

    @Test
    void rejectsTokenForNonexistentUser() throws Exception {
        String token = tokens.issue(UUID.randomUUID());

        HttpResponse<String> response = get(
                "/auth/me",
                token
        );

        assertEquals(401, response.statusCode());
    }

    @Test
    void rejectsAccessWhenDatabaseLookupFails() throws Exception {
        DatabaseConfig unavailableConfig = new DatabaseConfig(
                POSTGRES.getHost(),
                POSTGRES.getMappedPort(5432),
                "nonexistent_database",
                POSTGRES.getUsername(),
                POSTGRES.getPassword()
        );

        verticle = new AuctionHouseVerticle(
                0,
                unavailableConfig,
                TEST_SECRET
        );

        await(vertx.deployVerticle(verticle));

        String token = tokens.issue(UUID.randomUUID());

        HttpResponse<String> response = get(
                "/auth/me",
                token
        );

        assertEquals(503, response.statusCode());
    }

    @Test
    void keepsHealthEndpointPublic() throws Exception {
        HttpResponse<String> response = get(
                "/health",
                null
        );

        assertEquals(200, response.statusCode());
    }

    private User createUser() throws Exception {
        OrganizationRepository organizationRepository =
                new OrganizationRepository(pool);

        UserRepository userRepository =
                new UserRepository(pool);

        Organization organization = await(
                organizationRepository.create(
                        "Org " + UUID.randomUUID()
                )
        );

        return await(
                userRepository.create(
                        organization.id(),
                        "trader-" + UUID.randomUUID(),
                        "test-only-hash",
                        Role.USER
                )
        );
    }

    private HttpResponse<String> get(
            String path,
            String token
    ) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(
                        "http://127.0.0.1:"
                                + verticle.actualPort()
                                + path
                ));

        if (token != null) {
            builder.header(
                    "Authorization",
                    "Bearer " + token
            );
        }

        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(
                    builder.GET().build(),
                    HttpResponse.BodyHandlers.ofString()
            );
        }
    }

    private static <T> T await(Future<T> future)
            throws Exception {
        return future.toCompletionStage()
                .toCompletableFuture()
                .get(20, TimeUnit.SECONDS);
    }
}
