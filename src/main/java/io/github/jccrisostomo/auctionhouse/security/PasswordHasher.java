
package io.github.jccrisostomo.auctionhouse.security;

import com.password4j.Argon2Function;
import com.password4j.Password;
import com.password4j.types.Argon2;

public final class PasswordHasher {

    private static final Argon2Function ARGON2 =
            Argon2Function.getInstance(
                    19456,
                    2,
                    1,
                    32,
                    Argon2.ID
            );

    public String hash(String rawPassword) {
        return Password.hash(rawPassword)
                .addRandomSalt(16)
                .with(ARGON2)
                .getResult();
    }

    public boolean matches(String rawPassword, String encodedHash) {
        Argon2Function function =
                Argon2Function.getInstanceFromHash(encodedHash);

        return Password.check(rawPassword, encodedHash)
                .with(function);
    }
}
