
package io.github.jccrisostomo.auctionhouse.persistence;

import io.github.jccrisostomo.auctionhouse.config.DatabaseConfig;
import io.github.jccrisostomo.auctionhouse.model.Organization;
import io.github.jccrisostomo.auctionhouse.model.Role;
import io.github.jccrisostomo.auctionhouse.model.User;
import io.github.jccrisostomo.auctionhouse.model.UserStatus;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.pgclient.PgException;
import io.vertx.sqlclient.Pool;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
class UserRepositoryTest {

    @Container
    private static final PostgreSQLContainer POSTGRES =
        new PostgreSQLContainer("postgres:17")
            .withDatabaseName("auction_house_test")
            .withUsername("test_user")
            .withPassword("test_password");

    private Vertx vertx;
    private Pool pool;
    private UserRepository repository;
    private Organization organization;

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

        repository = new UserRepository(pool);

        OrganizationRepository organizationRepository =
            new OrganizationRepository(pool);

        organization = await(
            organizationRepository.create("Org " + UUID.randomUUID())
        );
    }

    @AfterEach
    void tearDown() throws Exception {
        try {
            await(pool.close());
        } finally {
            await(vertx.close());
        }
    }

    @Test
    void createsAndRetrievesUser() throws Exception {
        String username = randomUsername();

        User created = await(
            repository.create(
                organization.id(),
                username,
                "test-only-hash",
                Role.USER
            )
        );

        Optional<User> result = await(
            repository.findById(created.id())
        );

        assertTrue(result.isPresent());
        assertNotNull(created.id());
        assertNotNull(created.createdAt());
        assertEquals(organization.id(), created.organizationId());
        assertEquals(username, created.username());
        assertEquals(Role.USER, created.role());
        assertEquals(UserStatus.ACTIVE, created.status());
        assertEquals(created, result.orElseThrow());
    }

    @Test
    void findsUsernameCaseInsensitively() throws Exception {
        String username = randomUsername();

        User created = await(
            repository.create(
                organization.id(),
                username,
                "test-only-hash",
                Role.USER
            )
        );

        Optional<User> result = await(
            repository.findByUsername(
                username.toUpperCase(Locale.ROOT)
            )
        );

        assertEquals(created, result.orElseThrow());
    }

    @Test
    void rejectsDuplicateUsername() throws Exception {
        String username = randomUsername();

        await(
            repository.create(
                organization.id(),
                username,
                "test-only-hash",
                Role.USER
            )
        );

        ExecutionException exception = assertThrows(
            ExecutionException.class,
            () -> await(
                repository.create(
                    organization.id(),
                    username.toUpperCase(Locale.ROOT),
                    "test-only-hash",
                    Role.USER
                )
            )
        );

        PgException pgException = assertInstanceOf(
            PgException.class,
            exception.getCause()
        );

        assertEquals("23505", pgException.getSqlState());
    }

    @Test
    void returnsEmptyForUnknownUser() throws Exception {
        Optional<User> result = await(
            repository.findById(UUID.randomUUID())
        );

        assertTrue(result.isEmpty());
    }

    private String randomUsername() {
        return "trader" + UUID.randomUUID()
            .toString()
            .substring(0, 8);
    }

    private static <T> T await(Future<T> future) throws Exception {
        return future.toCompletionStage()
            .toCompletableFuture()
            .get(10, TimeUnit.SECONDS);
    }
}
