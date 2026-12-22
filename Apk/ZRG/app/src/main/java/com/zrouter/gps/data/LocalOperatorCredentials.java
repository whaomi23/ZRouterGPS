package com.zrouter.gps.data;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

final class LocalOperatorCredentials {
    private static final int SALT_SIZE_BYTES = 16;
    private static final int HASH_SIZE_BITS = 256;
    private static final int ITERATIONS = 120_000;

    private LocalOperatorCredentials() {
    }

    static byte[] createSalt() {
        byte[] salt = new byte[SALT_SIZE_BYTES];
        new SecureRandom().nextBytes(salt);
        return salt;
    }

    static byte[] deriveHash(char[] password, byte[] salt)
            throws GeneralSecurityException {
        PBEKeySpec keySpec = new PBEKeySpec(password, salt, ITERATIONS, HASH_SIZE_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(keySpec)
                    .getEncoded();
        } finally {
            keySpec.clearPassword();
        }
    }

    static void clear(byte[] value) {
        Arrays.fill(value, (byte) 0);
    }
}
