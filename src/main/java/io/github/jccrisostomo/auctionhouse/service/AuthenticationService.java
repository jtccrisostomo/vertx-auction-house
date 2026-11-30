package io.github.jccrisostomo.auctionhouse.service;

import io.github.jccrisostomo.auctionhouse.persistence.CredentialRepository;
import io.github.jccrisostomo.auctionhouse.security.PasswordHasher;
import io.vertx.core.Future;
import io.vertx.core.Vertx;

import java.util.Optional;
import java.util.UUID;

public final class AuthenticationService {

    public AuthenticationService(
            Vertx vertx,
            CredentialRepository credentialRepository,
            PasswordHasher passwordHasher
    ) {
    }

    public Future<Optional<UUID>> authenticate(
            String username,
            String password
    ) {
        return Future.failedFuture(
                new UnsupportedOperationException("Not implemented")
        );
    }
}
