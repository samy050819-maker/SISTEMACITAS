package com.syscitasmedicas.citas_backend;

import com.syscitasmedicas.citas_backend.security.HybridPasswordEncoder;
import com.syscitasmedicas.citas_backend.security.JwtService;
import com.syscitasmedicas.citas_backend.security.RoleMapper;
import com.syscitasmedicas.citas_backend.security.UserPrincipal;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AuthSecurityUnitTests {

    @Test
    void hybridPasswordEncoderSupportsBcryptAndLegacySha256() throws Exception {
        HybridPasswordEncoder encoder = new HybridPasswordEncoder();

        String bcrypt = encoder.encode("ClaveSegura123");
        assertTrue(bcrypt.startsWith("$2"));
        assertTrue(encoder.matches("ClaveSegura123", bcrypt));
        assertFalse(encoder.matches("OtraClave", bcrypt));

        byte[] digest = MessageDigest.getInstance("SHA-256")
                .digest("s0001Demo123".getBytes(StandardCharsets.UTF_8));
        String legacy = "$sha256$s0001$" + HexFormat.of().formatHex(digest);
        assertTrue(encoder.matches("Demo123", legacy));
        assertFalse(encoder.matches("Wrong", legacy));
    }

    @Test
    void jwtServiceGeneratesAndValidatesToken() {
        JwtService jwtService = new JwtService(
                new ObjectMapper(),
                "MediCitasOracle2026ClaveSecretaSuperSeguraParaFirmarTokensHS256!",
                60000L
        );

        UserPrincipal principal = new UserPrincipal(
                10L, "juan.perez", RoleMapper.PACIENTE, "PACIENTE", 201L,
                901L, "Cédula de ciudadanía", "1107000111", 5L,
                "Juan Perez", "juan@test.com", "3001234567"
        );

        String token = jwtService.generateToken(principal);
        Map<String, Object> claims = jwtService.parseAndValidate(token);

        assertEquals("juan.perez", claims.get("sub"));
        assertEquals("PACIENTE", claims.get("rol"));
        assertEquals(101, ((Number) claims.get("idEntidad")).intValue());
    }

    @Test
    void roleMapperCoversAllFiveRoles() {
        assertEquals("PACIENTE", RoleMapper.toRoleName(101L));
        assertEquals("MEDICO", RoleMapper.toRoleName(102L));
        assertEquals("FARMACEUTICO", RoleMapper.toRoleName(103L));
        assertEquals("ADMINISTRADOR", RoleMapper.toRoleName(104L));
        assertEquals("RECEPCIONISTA", RoleMapper.toRoleName(105L));
    }
}
