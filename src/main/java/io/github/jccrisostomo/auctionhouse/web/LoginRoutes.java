package io.github.jccrisostomo.auctionhouse.web;

import io.github.jccrisostomo.auctionhouse.security.JwtTokenService;
import io.github.jccrisostomo.auctionhouse.service.AuthenticationService;
import io.vertx.core.json.DecodeException;
import io.vertx.core.json.JsonObject;
import io.vertx.ext.web.Router;
import io.vertx.ext.web.RoutingContext;
import io.vertx.ext.web.handler.BodyHandler;

public final class LoginRoutes {

    private LoginRoutes() {
    }

    public static void register(
            Router router,
            AuthenticationService authenticationService,
            JwtTokenService tokens
    ) {
        router.post("/auth/login")
                .handler(BodyHandler.create().setBodyLimit(4096))
                .handler(context ->
                        handleLogin(context, authenticationService, tokens)
                );
    }

    private static void handleLogin(
            RoutingContext context,
            AuthenticationService authenticationService,
            JwtTokenService tokens
    ) {
        String contentType = context.request()
                .getHeader("Content-Type");

        if (contentType == null
                || !contentType.split(";", 2)[0].trim()
                .equalsIgnoreCase("application/json")) {
            respond(context, 415, "Unsupported media type");
            return;
        }

        JsonObject body;

        try {
            body = context.body().asJsonObject();
        } catch (DecodeException exception) {
            respond(context, 400, "Invalid login request");
            return;
        }

        if (body == null
                || !(body.getValue("username") instanceof String username)
                || !(body.getValue("password") instanceof String password)
                || username.isBlank()
                || username.length() > 50
                || password.isEmpty()) {
            respond(context, 400, "Invalid login request");
            return;
        }

        authenticationService.authenticate(username, password)
                .onSuccess(result -> {
                    if (result.isEmpty()) {
                        respond(context, 401, "Invalid credentials");
                        return;
                    }

                    String token = tokens.issue(result.orElseThrow());

                    JsonObject response = new JsonObject()
                            .put("access_token", token)
                            .put("token_type", "Bearer")
                            .put(
                                    "expires_in",
                                    JwtTokenService.EXPIRATION_SECONDS
                            );

                    sendJson(context, 200, response);
                })
                .onFailure(error ->
                        respond(context, 503, "Authentication unavailable")
                );
    }

    private static void respond(
            RoutingContext context,
            int status,
            String message
    ) {
        sendJson(
                context,
                status,
                new JsonObject().put("error", message)
        );
    }

    private static void sendJson(
            RoutingContext context,
            int status,
            JsonObject body
    ) {
        context.response()
                .setStatusCode(status)
                .putHeader("Content-Type", "application/json")
                .putHeader("Cache-Control", "no-store")
                .putHeader("X-Content-Type-Options", "nosniff")
                .end(body.encode());
    }
}
