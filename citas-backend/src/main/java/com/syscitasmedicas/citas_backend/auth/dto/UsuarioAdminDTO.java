package com.syscitasmedicas.citas_backend.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UsuarioAdminDTO {
    private Long idUsuario;
    private String usuario;
    private Long idEntidad;
    private String rol;
    private Long idEstado;
    private String estado;
    private Long idTipoDocumento;
    private String tipoDocumento;
    private String numeroDocumento;
    private String nombreCompleto;
    private String correo;
    private String telefono;
    private String fechaCreacion;
}
