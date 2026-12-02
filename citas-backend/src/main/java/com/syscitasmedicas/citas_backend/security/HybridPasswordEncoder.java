package com.syscitasmedicas.citas_backend.security;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Codificador híbrido:
 * - Nuevas contraseñas se cifran con BCrypt ($2a$/$2b$).
 * - Verifica tanto BCrypt como el formato heredado $sha256$<salt>$<hex> de los datos semilla en Oracle.
 */
public class HybridPasswordEncoder implements PasswordEncoder {

    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder();

    @Override
    public String encode(CharSequence rawPassword) {
        return bcrypt.encode(rawPassword);
    }

    @Override
    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        if (rawPassword == null || encodedPassword == null || encodedPassword.isEmpty()) {
            return false;
        }
        if (encodedPassword.startsWith("$2a$") || encodedPassword.startsWith("$2b$") || encodedPassword.startsWith("$2y$")) {
            return bcrypt.matches(rawPassword, encodedPassword);
        }
        if (encodedPassword.startsWith("$sha256$")) {
            String[] parts = encodedPassword.split("\\$");
            // Formato esperado: ["", "sha256", "<salt>", "<hex>"]
            if (parts.length == 4) {
                String salt = parts[2];
                String expectedHex = parts[3].toLowerCase();
                String raw = rawPassword.toString();
                return constantTimeEquals(sha256Hex(salt + raw), expectedHex)
                        || constantTimeEquals(sha256Hex(raw + salt), expectedHex)
                        || constantTimeEquals(sha256Hex(salt + ":" + raw), expectedHex);
            }
        }
        return false;
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    private boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}
