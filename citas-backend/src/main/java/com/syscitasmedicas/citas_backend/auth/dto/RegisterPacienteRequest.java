package com.syscitasmedicas.citas_backend.auth.dto;

import lombok.Data;

@Data
public class RegisterPacienteRequest {
    private Long idTipoDocumento;
    private String numeroDocumento;
    private String usuario;
    private String contrasena;
    private String nombres;
    private String apellidos;
    private String fechaNacimiento;
    private String grupoSanguineo;
    private Long idGenero;
    private String correo;
    private String telefono;
}
