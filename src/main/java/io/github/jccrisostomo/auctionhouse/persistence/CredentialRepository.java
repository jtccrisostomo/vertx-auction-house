package io.github.jccrisostomo.auctionhouse.persistence;

import io.github.jccrisostomo.auctionhouse.security.StoredCredentials;
import io.vertx.core.Future;
import io.vertx.sqlclient.Pool;

import java.util.Optional;

public final class CredentialRepository {

    public CredentialRepository(Pool pool) {
    }

    public Future<Optional<StoredCredentials>> findByUsername(
            String username
    ) {
        return Future.failedFuture(
                new UnsupportedOperationException("Not implemented")
        );
    }
}
