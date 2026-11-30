package io.github.jccrisostomo.auctionhouse.security;

import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.auth.JWTOptions;
import io.vertx.ext.auth.PubSecKeyOptions;
import io.vertx.ext.auth.authentication.TokenCredentials;
import io.vertx.ext.auth.jwt.JWTAuth;
import io.vertx.ext.auth.jwt.JWTAuthOptions;
import io.vertx.ext.web.handler.JWTAuthHandler;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.UUID;

public final class JwtTokenService {

    public static final int EXPIRATION_SECONDS = 900;

    private static final String ISSUER = "auction-house";
    private static final String AUDIENCE = "auction-house-api";

    private final JWTAuth provider;

    public JwtTokenService(Vertx vertx, String secret) {
        Objects.requireNonNull(vertx, "vertx");

        if (secret == null
                || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException(
                    "JWT signing secret must be at least 32 bytes"
            );
        }

        JWTAuthOptions config = new JWTAuthOptions()
                .addPubSecKey(
                        new PubSecKeyOptions()
                                .setAlgorithm("HS256")
                                .setBuffer(secret)
                )
                .setJWTOptions(
                        new JWTOptions()
                                .setIssuer(ISSUER)
                                .addAudience(AUDIENCE)
                );

        provider = JWTAuth.create(vertx, config);
    }

    public String issue(UUID userId) {
        Objects.requireNonNull(userId, "userId");

        JWTOptions options = new JWTOptions()
                .setAlgorithm("HS256")
                .setSubject(userId.toString())
                .setIssuer(ISSUER)
                .addAudience(AUDIENCE)
                .setExpiresInSeconds(EXPIRATION_SECONDS);

        return provider.generateToken(
                new JsonObject(),
                options
        );
    }


    public Future<UUID> verify(String token) {
        return provider.authenticate(
                new TokenCredentials(token)
        ).map(user ->
                UUID.fromString(
                        user.principal().getString("sub")
                )
        );
    }

    public JWTAuthHandler authenticationHandler() {
        return JWTAuthHandler.create(provider);
    }
}
