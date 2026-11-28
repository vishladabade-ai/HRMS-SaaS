package com.hrms.identity;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;

/** A throw-away RSA key pair written as PEM files, so tests use the real key-loading path. */
final class TestSigningKeys {

    private static Path privatePem;
    private static Path publicPem;

    private TestSigningKeys() {}

    static synchronized String privateLocation() {
        create();
        return "file:" + privatePem.toAbsolutePath();
    }

    static synchronized String publicLocation() {
        create();
        return "file:" + publicPem.toAbsolutePath();
    }

    private static void create() {
        if (privatePem != null) {
            return;
        }
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance("RSA");
            gen.initialize(2048);
            KeyPair pair = gen.generateKeyPair();
            privatePem = Files.createTempFile("identity-test-private", ".pem");
            publicPem = Files.createTempFile("identity-test-public", ".pem");
            privatePem.toFile().deleteOnExit();
            publicPem.toFile().deleteOnExit();
            Files.writeString(privatePem, pem("PRIVATE KEY", pair.getPrivate().getEncoded()));
            Files.writeString(publicPem, pem("PUBLIC KEY", pair.getPublic().getEncoded()));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String pem(String type, byte[] der) {
        return "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(der)
                + "\n-----END " + type + "-----\n";
    }
}
