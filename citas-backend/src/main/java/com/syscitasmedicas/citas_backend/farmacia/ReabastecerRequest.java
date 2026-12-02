package com.syscitasmedicas.citas_backend.farmacia;

import lombok.Data;

@Data
public class ReabastecerRequest {
    private Long idMedicamento;
    private int cantidad;
}
