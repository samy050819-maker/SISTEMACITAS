package com.syscitasmedicas.citas_backend.notificaciones;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class NotificacionDTO {
    private Long idRef;
    private String tipo;
    private String severidad;
    private String titulo;
    private String mensaje;
    private String rutaDestino;
    private String fechaHora;
}
