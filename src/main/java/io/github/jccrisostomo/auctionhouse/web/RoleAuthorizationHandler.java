package io.github.jccrisostomo.auctionhouse.web;

import io.github.jccrisostomo.auctionhouse.model.Role;
import io.github.jccrisostomo.auctionhouse.model.User;
import io.vertx.core.Handler;
import io.vertx.ext.web.RoutingContext;

import java.util.Objects;

public final class RoleAuthorizationHandler {

    private RoleAuthorizationHandler() {
    }

    public static Handler<RoutingContext> require(Role requiredRole) {
        Objects.requireNonNull(requiredRole, "requiredRole");

        return ctx -> {
            User user = AccountAuthorizationHandler.currentUser(ctx);

            if (user == null || user.role() != requiredRole) {
                ctx.fail(403);
                return;
            }

            ctx.next();
        };
    }
}
