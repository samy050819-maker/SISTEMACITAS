package com.syscitasmedicas.citas_backend.auth.dto;

import lombok.Data;

@Data
public class LoginRequest {
    private String identificador;
    private Long idTipoDocumento;
    private String contrasena;
}
