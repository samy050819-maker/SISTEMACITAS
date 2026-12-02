package com.syscitasmedicas.citas_backend.agendas;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class AgendaDTO {
    private Long idAgenda;
    private Long idMedico;
    private String nombreMedico;
    private String especialidad;
    private Long idEstado;
    private String estado;
    private String fechaHoraInicio;
    private String fechaHoraFin;
}
