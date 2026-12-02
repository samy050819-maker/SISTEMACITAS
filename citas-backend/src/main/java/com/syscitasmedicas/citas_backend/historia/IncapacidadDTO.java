package com.syscitasmedicas.citas_backend.historia;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class IncapacidadDTO {
    private Long idIncapacidad;
    private Long idHistoria;
    private Long idCita;
    private String fechaInicio;
    private String fechaFin;
    private String motivo;
    private String nombrePaciente;
    private String nombreMedico;
}
