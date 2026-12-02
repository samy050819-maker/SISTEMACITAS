package com.syscitasmedicas.citas_backend.auditoria;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class AuditoriaDTO {
    private Long idLog;
    private String usuarioOracle;
    private String accion;
    private String tablaAfectada;
    private String detalles;
    private String fechaHora;
}
