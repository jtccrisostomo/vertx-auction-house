package io.github.jccrisostomo.auctionhouse;

import io.github.jccrisostomo.auctionhouse.config.DatabaseConfig;
import io.github.jccrisostomo.auctionhouse.security.JwtTokenService;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.auth.JWTOptions;
import io.vertx.ext.auth.PubSecKeyOptions;
import io.vertx.ext.auth.jwt.JWTAuth;
import io.vertx.ext.auth.jwt.JWTAuthOptions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProtectedRouteIntegrationTest {

    private static final String TEST_SECRET =
            "test-only-jwt-signing-secret-at-least-32-bytes";

    private Vertx vertx;
    private AuctionHouseVerticle verticle;
    private JwtTokenService tokens;

    @BeforeEach
    void setUp() throws Exception {
        vertx = Vertx.vertx();

        DatabaseConfig config = new DatabaseConfig(
                "127.0.0.1",
                5432,
                "unused_database",
                "unused_user",
                "unused_password"
        );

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
        await(vertx.close());
    }

    @Test
    void allowsValidBearerToken() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = tokens.issue(userId);

        HttpResponse<String> response = get(
                "/auth/me",
                token
        );

        assertEquals(200, response.statusCode());

        JsonObject body = new JsonObject(response.body());
        assertEquals(
                userId.toString(),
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

        String token = otherTokens.issue(UUID.randomUUID());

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

        JWTOptions options = new JWTOptions()
                .setAlgorithm("HS256")
                .setSubject(UUID.randomUUID().toString())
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
    void keepsHealthEndpointPublic() throws Exception {
        HttpResponse<String> response = get(
                "/health",
                null
        );

        assertEquals(200, response.statusCode());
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
