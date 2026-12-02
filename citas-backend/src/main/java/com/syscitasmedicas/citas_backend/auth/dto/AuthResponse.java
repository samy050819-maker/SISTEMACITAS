package com.syscitasmedicas.citas_backend.auth.dto;

import com.syscitasmedicas.citas_backend.security.UserPrincipal;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class AuthResponse {
    private String token;
    private String tokenType;
    private UserPrincipal usuario;
}
