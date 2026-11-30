package io.github.jccrisostomo.auctionhouse.service;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import io.github.jccrisostomo.auctionhouse.model.UserStatus;
import io.github.jccrisostomo.auctionhouse.persistence.CredentialRepository;
import io.github.jccrisostomo.auctionhouse.security.PasswordHasher;
import io.github.jccrisostomo.auctionhouse.security.StoredCredentials;
import io.vertx.core.Future;
import io.vertx.core.Vertx;

import java.util.Optional;
import java.util.UUID;

public final class AuthenticationService {

    private final Vertx vertx;
    private final CredentialRepository credentialRepository;
    private final PasswordHasher passwordHasher;

    @SuppressFBWarnings(
            value = "EI_EXPOSE_REP2",
            justification = "Vertx is an intentionally shared, application-managed "
                    + "dependency. Its lifecycle is managed outside this service."
    )
    public AuthenticationService(
            Vertx vertx,
            CredentialRepository credentialRepository,
            PasswordHasher passwordHasher
    ) {
        this.vertx = vertx;
        this.credentialRepository = credentialRepository;
        this.passwordHasher = passwordHasher;
    }

    public Future<Optional<UUID>> authenticate(
            String username,
            String password
    ) {
        return credentialRepository.findByUsername(username)
                .compose(result -> {
                    if (result.isEmpty()) {
                        return Future.succeededFuture(Optional.empty());
                    }

                    StoredCredentials credentials = result.orElseThrow();

                    return vertx.executeBlocking(
                            () -> passwordHasher.matches(
                                    password,
                                    credentials.passwordHash()
                            ),
                            false
                    ).map(matches -> {
                        if (!matches
                                || credentials.status() != UserStatus.ACTIVE) {
                            return Optional.<UUID>empty();
                        }

                        return Optional.of(credentials.userId());
                    });
                });
    }
}
