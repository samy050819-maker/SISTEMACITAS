package com.syscitasmedicas.citas_backend.farmacia;

import lombok.Data;

import java.util.List;

@Data
public class CrearRecetaRequest {
    private Long idHistoria;
    private List<ItemRecetaRequest> items;

    @Data
    public static class ItemRecetaRequest {
        private Long idMedicamento;
        private Integer cantidad;
        private String descripcionUso;
    }
}
