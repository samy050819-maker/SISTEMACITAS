package com.syscitasmedicas.citas_backend.medicos;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class EspecialidadDTO {
    private Long idEspecialidad;
    private String nombre;
    private String descripcion;
}
