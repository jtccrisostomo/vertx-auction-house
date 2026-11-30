package io.github.jccrisostomo.auctionhouse.persistence;

import io.github.jccrisostomo.auctionhouse.model.UserStatus;
import io.github.jccrisostomo.auctionhouse.security.StoredCredentials;
import io.vertx.core.Future;
import io.vertx.sqlclient.Pool;
import io.vertx.sqlclient.Row;
import io.vertx.sqlclient.Tuple;

import java.util.Optional;

public final class CredentialRepository {

    private final Pool pool;

    public CredentialRepository(Pool pool) {
        this.pool = pool;
    }

    public Future<Optional<StoredCredentials>> findByUsername(
            String username
    ) {
        String sql = """
            SELECT id, password_hash, status
            FROM users
            WHERE LOWER(username) = LOWER($1)
            """;

        return pool.preparedQuery(sql)
                .execute(Tuple.of(username))
                .map(rows -> {
                    if (rows.size() == 0) {
                        return Optional.<StoredCredentials>empty();
                    }

                    Row row = rows.iterator().next();

                    return Optional.of(new StoredCredentials(
                            row.getUUID("id"),
                            row.getString("password_hash"),
                            UserStatus.valueOf(row.getString("status"))
                    ));
                });
    }
}
