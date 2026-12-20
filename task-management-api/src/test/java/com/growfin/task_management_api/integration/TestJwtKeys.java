package com.growfin.task_management_api.integration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;

// A fresh RSA key pair for each test run, written as PEM files exactly like the real keys.
// No private key is ever committed to the repository.
final class TestJwtKeys {
    static final Path PUBLIC_KEY;
    static final Path PRIVATE_KEY;

    static {
        try {
            KeyPair pair = newKeyPair();
            Path folder = Files.createTempDirectory("growfin-jwt-test-keys");
            PUBLIC_KEY = writePem(folder.resolve("jwt-public.pem"), "PUBLIC KEY", pair.getPublic().getEncoded());
            PRIVATE_KEY = writePem(folder.resolve("jwt-private.pem"), "PRIVATE KEY", pair.getPrivate().getEncoded());
        } catch (GeneralSecurityException | IOException exception) {
            throw new IllegalStateException("Could not create the test JWT keys", exception);
        }
    }

    private TestJwtKeys() {
    }

    static KeyPair newKeyPair() throws GeneralSecurityException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private static Path writePem(Path file, String type, byte[] der) throws IOException {
        String base64 = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(der);
        Files.writeString(file, "-----BEGIN " + type + "-----\n" + base64 + "\n-----END " + type + "-----\n");
        return file;
    }
}
