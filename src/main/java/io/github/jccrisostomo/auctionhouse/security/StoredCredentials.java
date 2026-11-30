package io.github.jccrisostomo.auctionhouse.security;

import io.github.jccrisostomo.auctionhouse.model.UserStatus;

import java.util.UUID;

public record StoredCredentials(
        UUID userId,
        String passwordHash,
        UserStatus status
) {

    @Override
    public String toString() {
        return "StoredCredentials[userId=" + userId
                + ", passwordHash=[REDACTED], status=" + status + "]";
    }
}
