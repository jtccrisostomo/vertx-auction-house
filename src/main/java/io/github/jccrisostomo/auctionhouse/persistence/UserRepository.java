
package io.github.jccrisostomo.auctionhouse.persistence;

import io.github.jccrisostomo.auctionhouse.model.Role;
import io.github.jccrisostomo.auctionhouse.model.User;
import io.github.jccrisostomo.auctionhouse.model.UserStatus;
import io.vertx.core.Future;
import io.vertx.sqlclient.Pool;
import io.vertx.sqlclient.Row;
import io.vertx.sqlclient.RowSet;
import io.vertx.sqlclient.Tuple;

import java.util.Optional;
import java.util.UUID;

public class UserRepository {

    private final Pool pool;

    public UserRepository(Pool pool) {
        this.pool = pool;
    }

    public Future<User> create(
            UUID organizationId,
            String username,
            String passwordHash,
            Role role
    ) {
        String sql = """
            INSERT INTO users (
                organization_id, username, password_hash, role
            )
            VALUES ($1, $2, $3, $4)
            RETURNING id, organization_id, username, role,
                      status, created_at, updated_at
            """;

        return pool.preparedQuery(sql)
                .execute(Tuple.of(
                        organizationId,
                        username,
                        passwordHash,
                        role.name()
                ))
                .map(rows -> toUser(rows.iterator().next()));
    }

    public Future<Optional<User>> findById(UUID id) {
        String sql = """
            SELECT id, organization_id, username, role,
                   status, created_at, updated_at
            FROM users
            WHERE id = $1
            """;

        return pool.preparedQuery(sql)
                .execute(Tuple.of(id))
                .map(this::firstUser);
    }

    public Future<Optional<User>> findByUsername(String username) {
        String sql = """
            SELECT id, organization_id, username, role,
                   status, created_at, updated_at
            FROM users
            WHERE LOWER(username) = LOWER($1)
            """;

        return pool.preparedQuery(sql)
                .execute(Tuple.of(username))
                .map(this::firstUser);
    }

    private Optional<User> firstUser(RowSet<Row> rows) {
        if (rows.size() == 0) {
            return Optional.empty();
        }

        return Optional.of(toUser(rows.iterator().next()));
    }

    private User toUser(Row row) {
        return new User(
                row.getUUID("id"),
                row.getUUID("organization_id"),
                row.getString("username"),
                Role.valueOf(row.getString("role")),
                UserStatus.valueOf(row.getString("status")),
                row.getOffsetDateTime("created_at"),
                row.getOffsetDateTime("updated_at")
        );
    }
}
