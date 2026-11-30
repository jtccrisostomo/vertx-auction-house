package io.github.jccrisostomo.auctionhouse.web;

import io.github.jccrisostomo.auctionhouse.security.JwtTokenService;
import io.github.jccrisostomo.auctionhouse.service.AuthenticationService;
import io.vertx.ext.web.Router;

public final class LoginRoutes {

    private LoginRoutes() {
    }

    public static void register(
            Router router,
            AuthenticationService authenticationService,
            JwtTokenService tokens
    ) {
        router.post("/auth/login").handler(context ->
                context.fail(
                        new UnsupportedOperationException("Not implemented")
                )
        );
    }
}
