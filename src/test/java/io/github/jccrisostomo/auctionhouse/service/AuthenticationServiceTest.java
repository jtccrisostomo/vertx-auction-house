package io.github.jccrisostomo.auctionhouse.service;

import io.github.jccrisostomo.auctionhouse.config.DatabaseConfig;
import io.github.jccrisostomo.auctionhouse.model.Organization;
import io.github.jccrisostomo.auctionhouse.model.Role;
import io.github.jccrisostomo.auctionhouse.model.User;
import io.github.jccrisostomo.auctionhouse.model.UserStatus;
import io.github.jccrisostomo.auctionhouse.persistence.CredentialRepository;
import io.github.jccrisostomo.auctionhouse.persistence.DatabasePool;
import io.github.jccrisostomo.auctionhouse.persistence.OrganizationRepository;
import io.github.jccrisostomo.auctionhouse.persistence.UserRepository;
import io.github.jccrisostomo.auctionhouse.security.PasswordHasher;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers
class AuthenticationServiceTest {

    @Container
    private static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:17")
                    .withDatabaseName("auction_house_test")
                    .withUsername("test_user")
                    .withPassword("test_password");

    private Vertx vertx;
    private Pool pool;
    private UserRepository userRepository;
    private OrganizationRepository organizationRepository;
    private PasswordHasher passwordHasher;
    private AuthenticationService authenticationService;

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
        userRepository = new UserRepository(pool);
        organizationRepository = new OrganizationRepository(pool);
        passwordHasher = new PasswordHasher();

        CredentialRepository credentialRepository =
                new CredentialRepository(pool);

        authenticationService = new AuthenticationService(
                vertx,
                credentialRepository,
                passwordHasher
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
    void authenticatesWithCorrectCredentials() throws Exception {
        String username = randomUsername();
        String password = "CorrectPassword123!";
        User user = createUser(username, password);

        Optional<UUID> result = await(
                authenticationService.authenticate(username, password)
        );

        assertEquals(Optional.of(user.id()), result);
    }

    @Test
    void rejectsIncorrectPassword() throws Exception {
        String username = randomUsername();
        createUser(username, "CorrectPassword123!");

        Optional<UUID> result = await(
                authenticationService.authenticate(
                        username,
                        "WrongPassword123!"
                )
        );

        assertTrue(result.isEmpty());
    }

    @Test
    void rejectsUnknownUsername() throws Exception {
        Optional<UUID> result = await(
                authenticationService.authenticate(
                        randomUsername(),
                        "SomePassword123!"
                )
        );

        assertTrue(result.isEmpty());
    }

    @Test
    void rejectsBlockedUser() throws Exception {
        String username = randomUsername();
        String password = "CorrectPassword123!";
        User user = createUser(username, password);

        await(
                pool.preparedQuery(
                        "UPDATE users SET status = $1 WHERE id = $2"
                ).execute(
                        Tuple.of(UserStatus.BLOCKED.name(), user.id())
                )
        );

        Optional<UUID> result = await(
                authenticationService.authenticate(username, password)
        );

        assertTrue(result.isEmpty());
    }

    @Test
    void authenticatesCaseInsensitively() throws Exception {
        String username = randomUsername();
        String password = "CorrectPassword123!";
        User user = createUser(username, password);

        Optional<UUID> result = await(
                authenticationService.authenticate(
                        username.toUpperCase(Locale.ROOT),
                        password
                )
        );

        assertEquals(Optional.of(user.id()), result);
    }

    private User createUser(
            String username,
            String rawPassword
    ) throws Exception {
        Organization organization = await(
                organizationRepository.create(
                        "Org " + UUID.randomUUID()
                )
        );

        String passwordHash = passwordHasher.hash(rawPassword);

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
                .get(20, TimeUnit.SECONDS);
    }
}
