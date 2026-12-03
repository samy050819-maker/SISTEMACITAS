package com.syscitasmedicas.citas_backend.citas;

import com.syscitasmedicas.citas_backend.citas.dto.*;
import com.syscitasmedicas.citas_backend.security.RoleMapper;
import com.syscitasmedicas.citas_backend.security.UserPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/citas")
public class CitaController {

    private final CitaRepository citaRepository;

    public CitaController(CitaRepository citaRepository) {
        this.citaRepository = citaRepository;
    }

    /**
     * GET /api/citas?idEstado=501
     * Paciente ve solo sus citas, Médico ve solo sus citas, Recepcionista/Admin ven todas.
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('PACIENTE', 'MEDICO', 'RECEPCIONISTA', 'ADMINISTRADOR')")
    public ResponseEntity<List<CitaDTO>> listarCitas(
            @RequestParam(required = false) Long idEstado,
            @AuthenticationPrincipal UserPrincipal principal) {
        Long idPaciente = Long.valueOf(RoleMapper.PACIENTE).equals(principal.getIdEntidad())
                ? principal.getIdPerfil()
                : null;
        Long idMedico = Long.valueOf(RoleMapper.MEDICO).equals(principal.getIdEntidad())
                ? principal.getIdPerfil()
                : null;
        return ResponseEntity.ok(citaRepository.findFiltered(idEstado, idPaciente, idMedico));
    }

    /**
     * GET /api/citas/horarios-disponibles?idMedico=&fecha=&duracionMin=90
     */
    @GetMapping("/horarios-disponibles")
    @PreAuthorize("hasAnyRole('PACIENTE', 'MEDICO', 'RECEPCIONISTA', 'ADMINISTRADOR')")
    public ResponseEntity<List<HorarioDisponibleDTO>> getHorariosDisponibles(
            @RequestParam Long idMedico,
            @RequestParam String fecha,
            @RequestParam(defaultValue = "90") int duracionMin) {

        LocalDate fechaLocal = LocalDate.parse(fecha);
        List<HorarioDisponibleDTO> horarios = citaRepository.obtenerHorariosDisponibles(idMedico, fechaLocal, duracionMin);
        return ResponseEntity.ok(horarios);
    }

    /**
     * GET /api/citas/cupos/{idAgenda}?duracionMin=90
     */
    @GetMapping("/cupos/{idAgenda}")
    @PreAuthorize("hasAnyRole('PACIENTE', 'MEDICO', 'RECEPCIONISTA', 'ADMINISTRADOR')")
    public ResponseEntity<CuposDTO> getCupos(
            @PathVariable Long idAgenda,
            @RequestParam(defaultValue = "90") int duracionMin) {

        CuposDTO cupos = citaRepository.calcularCuposBloque(idAgenda, duracionMin);
        return ResponseEntity.ok(cupos);
    }

    /**
     * POST /api/citas/reservar
     */
    @PostMapping("/reservar")
    @PreAuthorize("hasAnyRole('PACIENTE', 'RECEPCIONISTA', 'ADMINISTRADOR')")
    public ResponseEntity<Map<String, String>> reservarCita(
            @RequestBody ReservarCitaRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        LocalDateTime inicio = parseFlexibleDateTime(request.getFechaHoraInicio());
        LocalDateTime fin = request.getFechaHoraFin() != null
                ? parseFlexibleDateTime(request.getFechaHoraFin())
                : null;

        Long idPaciente = Long.valueOf(RoleMapper.PACIENTE).equals(principal.getIdEntidad())
                ? principal.getIdPerfil()
                : request.getIdPaciente();

        if (idPaciente == null) {
            throw new IllegalArgumentException("Debe especificar el paciente para reservar la cita.");
        }

        citaRepository.reservarCita(idPaciente, request.getIdMedico(), inicio, fin);
        return ResponseEntity.ok(Map.of("mensaje", "Cita reservada exitosamente"));
    }

    /**
     * PUT /api/citas/{idCita}/cancelar
     */
    @PutMapping("/{idCita}/cancelar")
    @PreAuthorize("hasAnyRole('PACIENTE', 'RECEPCIONISTA', 'ADMINISTRADOR')")
    public ResponseEntity<Map<String, String>> cancelarCita(
            @PathVariable Long idCita,
            @AuthenticationPrincipal UserPrincipal principal) {
        if (Long.valueOf(RoleMapper.PACIENTE).equals(principal.getIdEntidad())) {
            Long ownerPaciente = citaRepository.findPacienteIdByCita(idCita).orElse(null);
            if (ownerPaciente != null && !ownerPaciente.equals(principal.getIdPerfil())) {
                throw new AccessDeniedException("Solo puede cancelar sus propias citas.");
            }
        }
        citaRepository.cancelarCita(idCita);
        return ResponseEntity.ok(Map.of("mensaje", "Cita cancelada exitosamente"));
    }

    /**
     * PUT /api/citas/{idCita}/confirmar
     */
    @PutMapping("/{idCita}/confirmar")
    @PreAuthorize("hasAnyRole('PACIENTE', 'RECEPCIONISTA', 'ADMINISTRADOR')")
    public ResponseEntity<Map<String, String>> confirmarCita(
            @PathVariable Long idCita,
            @AuthenticationPrincipal UserPrincipal principal) {
        if (Long.valueOf(RoleMapper.PACIENTE).equals(principal.getIdEntidad())) {
            Long ownerPaciente = citaRepository.findPacienteIdByCita(idCita).orElse(null);
            if (ownerPaciente != null && !ownerPaciente.equals(principal.getIdPerfil())) {
                throw new AccessDeniedException("Solo puede confirmar sus propias citas.");
            }
        }
        citaRepository.confirmarCita(idCita);
        return ResponseEntity.ok(Map.of("mensaje", "Cita confirmada exitosamente"));
    }

    /**
     * PUT /api/citas/{idCita}/no-asistio
     */
    @PutMapping("/{idCita}/no-asistio")
    @PreAuthorize("hasAnyRole('MEDICO', 'RECEPCIONISTA', 'ADMINISTRADOR')")
    public ResponseEntity<Map<String, String>> marcarNoAsistio(
            @PathVariable Long idCita,
            @AuthenticationPrincipal UserPrincipal principal) {
        if (Long.valueOf(RoleMapper.MEDICO).equals(principal.getIdEntidad())) {
            Long ownerMedico = citaRepository.findMedicoIdByCita(idCita).orElse(null);
            if (ownerMedico != null && !ownerMedico.equals(principal.getIdPerfil())) {
                throw new AccessDeniedException("Solo puede marcar inasistencia sobre sus propias citas.");
            }
        }
        citaRepository.marcarNoAsistio(idCita);
        return ResponseEntity.ok(Map.of("mensaje", "Cita marcada como No asistió"));
    }

    private static LocalDateTime parseFlexibleDateTime(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("La fecha y hora de la cita son obligatorias.");
        }
        String normalized = raw.trim().replace(' ', 'T');
        int dotIdx = normalized.indexOf('.');
        if (dotIdx > 0) {
            normalized = normalized.substring(0, dotIdx);
        }
        return LocalDateTime.parse(normalized);
    }

    /**
     * POST /api/citas/cancelacion-masiva
     */
    @PostMapping("/cancelacion-masiva")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<Map<String, String>> cancelacionMasiva(@RequestBody CancelacionMasivaRequest request) {
        LocalDate fecha = LocalDate.parse(request.getFecha());
        citaRepository.cancelacionMasiva(request.getIdMedico(), fecha);
        return ResponseEntity.ok(Map.of("mensaje", "Cancelación masiva ejecutada exitosamente"));
    }
}
