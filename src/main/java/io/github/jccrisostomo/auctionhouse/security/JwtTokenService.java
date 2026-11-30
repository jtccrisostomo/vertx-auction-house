package io.github.jccrisostomo.auctionhouse.security;

import io.vertx.core.Future;
import io.vertx.core.Vertx;

import java.util.UUID;

public final class JwtTokenService {

    public JwtTokenService(Vertx vertx, String secret) {
    }

    public String issue(UUID userId) {
        throw new UnsupportedOperationException("Not implemented");
    }

    public Future<UUID> verify(String token) {
        return Future.failedFuture(
                new UnsupportedOperationException("Not implemented")
        );
    }
}
