package com.syscitasmedicas.citas_backend.security;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UserPrincipal {
    private Long idUsuario;
    private String usuario;
    private Long idEntidad;
    private String rol;
    private Long idEstado;
    private Long idTipoDocumento;
    private String tipoDocumento;
    private String numeroDocumento;
    private Long idPerfil;
    private String nombreCompleto;
    private String correo;
    private String telefono;
}
