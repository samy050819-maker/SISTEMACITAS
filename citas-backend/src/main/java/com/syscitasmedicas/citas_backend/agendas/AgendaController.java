package com.syscitasmedicas.citas_backend.agendas;

import com.syscitasmedicas.citas_backend.security.RoleMapper;
import com.syscitasmedicas.citas_backend.security.UserPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/agendas")
@PreAuthorize("hasAnyRole('MEDICO', 'RECEPCIONISTA', 'ADMINISTRADOR')")
public class AgendaController {

    private final AgendaRepository agendaRepository;

    public AgendaController(AgendaRepository agendaRepository) {
        this.agendaRepository = agendaRepository;
    }

    @GetMapping
    public ResponseEntity<List<AgendaDTO>> listarAgendas(
            @RequestParam(required = false) Long idMedico,
            @RequestParam(required = false) String fecha,
            @AuthenticationPrincipal UserPrincipal principal) {
        Long filtroMedico = Long.valueOf(RoleMapper.MEDICO).equals(principal.getIdEntidad())
                ? principal.getIdPerfil()
                : idMedico;
        LocalDate fechaLocal = (fecha != null && !fecha.isBlank()) ? LocalDate.parse(fecha) : null;
        return ResponseEntity.ok(agendaRepository.findAgendas(filtroMedico, fechaLocal));
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> crearBloque(
            @RequestBody CrearAgendaRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        Long idMedico = Long.valueOf(RoleMapper.MEDICO).equals(principal.getIdEntidad())
                ? principal.getIdPerfil()
                : request.getIdMedico();
        if (idMedico == null) {
            throw new IllegalArgumentException("Debe especificar el médico para crear el bloque de agenda.");
        }
        LocalDateTime inicio = LocalDateTime.parse(request.getFechaHoraInicio());
        LocalDateTime fin = LocalDateTime.parse(request.getFechaHoraFin());
        Long idAgenda = agendaRepository.crearBloqueAgenda(idMedico, inicio, fin);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "mensaje", "Bloque de agenda creado exitosamente",
                "idAgenda", idAgenda
        ));
    }

    @PutMapping("/{idAgenda}/cancelar")
    public ResponseEntity<Map<String, String>> cancelarBloque(
            @PathVariable Long idAgenda,
            @AuthenticationPrincipal UserPrincipal principal) {
        Long idMedico = Long.valueOf(RoleMapper.MEDICO).equals(principal.getIdEntidad())
                ? principal.getIdPerfil()
                : null;
        agendaRepository.cancelarBloqueAgenda(idAgenda, idMedico);
        return ResponseEntity.ok(Map.of("mensaje", "Bloque de agenda cancelado exitosamente"));
    }
}
