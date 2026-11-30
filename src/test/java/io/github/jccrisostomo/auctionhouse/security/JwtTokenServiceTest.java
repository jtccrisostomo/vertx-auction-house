package io.github.jccrisostomo.auctionhouse.security;

import io.vertx.core.Future;
import io.vertx.core.Vertx;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtTokenServiceTest {

    private static final String TEST_SECRET =
            "test-only-jwt-signing-secret-at-least-32-bytes";

    private Vertx vertx;
    private JwtTokenService tokens;

    @BeforeEach
    void setUp() {
        vertx = Vertx.vertx();
        tokens = new JwtTokenService(vertx, TEST_SECRET);
    }

    @AfterEach
    void tearDown() throws Exception {
        await(vertx.close());
    }

    @Test
    void issuesVerifiableTokenForUser() throws Exception {
        UUID userId = UUID.randomUUID();

        String token = tokens.issue(userId);

        assertNotNull(token);
        assertEquals(3, token.split("\\.").length);
        assertEquals(userId, await(tokens.verify(token)));
    }

    @Test
    void rejectsTamperedToken() {
        String token = tokens.issue(UUID.randomUUID());
        String[] parts = token.split("\\.");

        String tampered = parts[0] + "." + parts[1] + "."
                + (parts[2].charAt(0) == 'A' ? "B" : "A")
                + parts[2].substring(1);

        assertThrows(
                ExecutionException.class,
                () -> await(tokens.verify(tampered))
        );
    }

    @Test
    void rejectsShortSigningSecret() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new JwtTokenService(vertx, "short")
        );
    }

    private static <T> T await(Future<T> future) throws Exception {
        return future.toCompletionStage()
                .toCompletableFuture()
                .get(20, TimeUnit.SECONDS);
    }
}
