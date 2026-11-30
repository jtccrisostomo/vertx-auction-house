package io.github.jccrisostomo.auctionhouse.persistence;

import io.github.jccrisostomo.auctionhouse.config.DatabaseConfig;
import io.github.jccrisostomo.auctionhouse.model.Organization;
import io.github.jccrisostomo.auctionhouse.model.Role;
import io.github.jccrisostomo.auctionhouse.model.User;
import io.github.jccrisostomo.auctionhouse.model.UserStatus;
import io.github.jccrisostomo.auctionhouse.security.PasswordHasher;
import io.github.jccrisostomo.auctionhouse.security.StoredCredentials;
import io.vertx.core.Future;
import io.vertx.core.Vertx;
import io.vertx.sqlclient.Pool;
import io.vertx.sqlclient.Tuple;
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
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
class CredentialRepositoryTest {

    @Container
    private static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:17")
                    .withDatabaseName("auction_house_test")
                    .withUsername("test_user")
                    .withPassword("test_password");

    private Vertx vertx;
    private Pool pool;
    private CredentialRepository credentialRepository;
    private UserRepository userRepository;
    private OrganizationRepository organizationRepository;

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
    void setUp() {
        vertx = Vertx.vertx();

        DatabaseConfig config = new DatabaseConfig(
                POSTGRES.getHost(),
                POSTGRES.getMappedPort(5432),
                POSTGRES.getDatabaseName(),
                POSTGRES.getUsername(),
                POSTGRES.getPassword()
        );

        pool = DatabasePool.create(vertx, config);
        credentialRepository = new CredentialRepository(pool);
        userRepository = new UserRepository(pool);
        organizationRepository = new OrganizationRepository(pool);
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
    void retrievesStoredPasswordHash() throws Exception {
        String username = randomUsername();
        String password = "SecurePassword123!";
        PasswordHasher hasher = new PasswordHasher();

        String hash = hasher.hash(password);
        User user = createUser(username, hash);

        StoredCredentials credentials = await(
                credentialRepository.findByUsername(username)
        ).orElseThrow();

        assertEquals(user.id(), credentials.userId());
        assertEquals(hash, credentials.passwordHash());
        assertEquals(UserStatus.ACTIVE, credentials.status());
        assertTrue(hasher.matches(password, credentials.passwordHash()));
    }

    @Test
    void findsCredentialsCaseInsensitively() throws Exception {
        String username = randomUsername();
        User user = createUser(username, "test-only-hash");

        Optional<StoredCredentials> result = await(
                credentialRepository.findByUsername(
                        username.toUpperCase(Locale.ROOT)
                )
        );

        assertTrue(result.isPresent());
        assertEquals(user.id(), result.orElseThrow().userId());
    }

    @Test
    void returnsEmptyForUnknownUsername() throws Exception {
        Optional<StoredCredentials> result = await(
                credentialRepository.findByUsername(randomUsername())
        );

        assertTrue(result.isEmpty());
    }

    @Test
    void retrievesBlockedUserStatus() throws Exception {
        String username = randomUsername();
        User user = createUser(username, "test-only-hash");

        await(
                pool.preparedQuery(
                        "UPDATE users SET status = $1 WHERE id = $2"
                ).execute(
                        Tuple.of(UserStatus.BLOCKED.name(), user.id())
                )
        );

        StoredCredentials credentials = await(
                credentialRepository.findByUsername(username)
        ).orElseThrow();

        assertEquals(UserStatus.BLOCKED, credentials.status());
    }

    @Test
    void doesNotExposePasswordHashInToString() {
        StoredCredentials credentials = new StoredCredentials(
                UUID.randomUUID(),
                "secret-stored-hash",
                UserStatus.ACTIVE
        );

        assertFalse(
                credentials.toString().contains("secret-stored-hash")
        );
    }

    private User createUser(
            String username,
            String passwordHash
    ) throws Exception {
        Organization organization = await(
                organizationRepository.create(
                        "Org " + UUID.randomUUID()
                )
        );

        return await(
                userRepository.create(
                        organization.id(),
                        username,
                        passwordHash,
                        Role.USER
                )
        );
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
