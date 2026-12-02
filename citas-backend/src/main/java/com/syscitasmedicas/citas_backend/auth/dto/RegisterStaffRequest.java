package com.syscitasmedicas.citas_backend.auth.dto;

import lombok.Data;

@Data
public class RegisterStaffRequest {
    private Long idEntidad;
    private Long idTipoDocumento;
    private String numeroDocumento;
    private String usuario;
    private String contrasena;
    private String nombres;
    private String apellidos;
    private String telefono;
    private String correo;
    private String tarjetaProfesional;
    private Long idEspecialidad;
}
