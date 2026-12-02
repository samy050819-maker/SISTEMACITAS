package com.syscitasmedicas.citas_backend.security;

import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.Map;

public final class RoleMapper {

    public static final long PACIENTE = 101L;
    public static final long MEDICO = 102L;
    public static final long FARMACEUTICO = 103L;
    public static final long ADMINISTRADOR = 104L;
    public static final long RECEPCIONISTA = 105L;

    private static final Map<Long, String> ROLE_NAMES = Map.of(
            PACIENTE, "PACIENTE",
            MEDICO, "MEDICO",
            FARMACEUTICO, "FARMACEUTICO",
            ADMINISTRADOR, "ADMINISTRADOR",
            RECEPCIONISTA, "RECEPCIONISTA"
    );

    private RoleMapper() {
    }

    public static String toRoleName(Long idEntidad) {
        if (idEntidad == null) {
            throw new IllegalArgumentException("idEntidad no puede ser nulo");
        }
        String role = ROLE_NAMES.get(idEntidad);
        if (role == null) {
            throw new IllegalArgumentException("Tipo de entidad no reconocido: " + idEntidad);
        }
        return role;
    }

    public static SimpleGrantedAuthority toAuthority(Long idEntidad) {
        return new SimpleGrantedAuthority("ROLE_" + toRoleName(idEntidad));
    }
}
