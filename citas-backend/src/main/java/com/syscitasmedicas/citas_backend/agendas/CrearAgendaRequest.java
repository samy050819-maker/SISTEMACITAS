package com.syscitasmedicas.citas_backend.agendas;

import lombok.Data;

@Data
public class CrearAgendaRequest {
    private Long idMedico;
    private String fechaHoraInicio;
    private String fechaHoraFin;
}
