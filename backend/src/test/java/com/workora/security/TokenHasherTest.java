package com.workora.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class TokenHasherTest {

    private final TokenHasher hasher = new TokenHasher();

    @Test
    void hashesAreStableAndTokensAreUnique() {
        String token = hasher.newToken();
        assertEquals(hasher.hash(token), hasher.hash(token));
        assertNotEquals(token, hasher.newToken());
        assertEquals(64, hasher.hash(token).length());
    }
}
