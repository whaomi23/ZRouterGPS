package com.zrouter.gps.data;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;

public class LocalOperatorCredentialsTest {
    @Test
    public void derivesSameHashForSamePasswordAndSalt() throws Exception {
        char[] password = "operador-seguro".toCharArray();
        byte[] salt = new byte[16];
        Arrays.fill(salt, (byte) 7);

        byte[] firstHash = LocalOperatorCredentials.deriveHash(password, salt);
        byte[] secondHash = LocalOperatorCredentials.deriveHash(password, salt);

        assertArrayEquals(firstHash, secondHash);
    }

    @Test
    public void differentSaltProducesDifferentHash() throws Exception {
        char[] password = "operador-seguro".toCharArray();
        byte[] firstSalt = new byte[16];
        byte[] secondSalt = new byte[16];
        Arrays.fill(secondSalt, (byte) 1);

        byte[] firstHash = LocalOperatorCredentials.deriveHash(password, firstSalt);
        byte[] secondHash = LocalOperatorCredentials.deriveHash(password, secondSalt);

        assertFalse(Arrays.equals(firstHash, secondHash));
        assertFalse(Arrays.equals(firstSalt, secondSalt));
    }
}
