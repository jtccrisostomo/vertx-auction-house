package io.github.jccrisostomo.auctionhouse.web;

import io.github.jccrisostomo.auctionhouse.model.User;
import io.github.jccrisostomo.auctionhouse.model.UserStatus;
import io.github.jccrisostomo.auctionhouse.persistence.UserRepository;
import io.vertx.core.Handler;
import io.vertx.ext.web.RoutingContext;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

public final class AccountAuthorizationHandler {

    private static final String CURRENT_USER = "authenticatedUser";

    private AccountAuthorizationHandler() {
    }

    public static Handler<RoutingContext> create(
            UserRepository userRepository
    ) {
        return ctx -> authorize(ctx, userRepository);
    }

    private static void authorize(
            RoutingContext ctx,
            UserRepository userRepository
    ) {
        if (!ctx.userContext().authenticated()) {
            unauthorized(ctx);
            return;
        }

        Object subject = ctx.userContext()
                .get()
                .principal()
                .getValue("sub");

        if (!(subject instanceof String userId)) {
            unauthorized(ctx);
            return;
        }

        UUID id;

        try {
            id = UUID.fromString(userId);
        } catch (IllegalArgumentException exception) {
            unauthorized(ctx);
            return;
        }

        userRepository.findById(id)
                .timeout(5, TimeUnit.SECONDS)
                .onSuccess(result -> {
                    if (result.isEmpty()) {
                        unauthorized(ctx);
                        return;
                    }

                    User user = result.orElseThrow();

                    if (user.status() != UserStatus.ACTIVE) {
                        ctx.fail(403);
                        return;
                    }

                    ctx.put(CURRENT_USER, user);
                    ctx.next();
                })
                .onFailure(error -> ctx.fail(503));
    }

    public static User currentUser(RoutingContext ctx) {
        return ctx.get(CURRENT_USER);
    }

    private static void unauthorized(RoutingContext ctx) {
        ctx.response().putHeader("WWW-Authenticate", "Bearer");
        ctx.fail(401);
    }
}
