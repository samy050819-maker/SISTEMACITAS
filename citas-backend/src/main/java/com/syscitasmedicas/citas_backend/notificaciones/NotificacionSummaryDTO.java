package com.syscitasmedicas.citas_backend.notificaciones;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class NotificacionSummaryDTO {
    private int totalAlertas;
    private int stockCriticoCount;
    private int recetasPendientesCount;
    private List<NotificacionDTO> notificaciones;
}
