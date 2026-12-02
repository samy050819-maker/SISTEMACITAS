package com.syscitasmedicas.citas_backend.historia;

import lombok.Data;

@Data
public class EmitirIncapacidadRequest {
    private Long idHistoria;
    private String fechaInicio;
    private String fechaFin;
    private String motivo;
}
