package com.syscitasmedicas.citas_backend.historia;

import lombok.Data;

@Data
public class ActualizarHistoriaRequest {
    private String diagnostico;
    private String notas;
}
