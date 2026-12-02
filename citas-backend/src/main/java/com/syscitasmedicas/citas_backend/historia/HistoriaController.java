package com.syscitasmedicas.citas_backend.historia;

import com.syscitasmedicas.citas_backend.security.RoleMapper;
import com.syscitasmedicas.citas_backend.security.UserPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/historias")
public class HistoriaController {

    private final HistoriaRepository historiaRepository;

    public HistoriaController(HistoriaRepository historiaRepository) {
        this.historiaRepository = historiaRepository;
    }

    /**
     * GET /api/historias
     * Aplica VPD usando el usuario autenticado en sesión (JWT -> CLIENT_IDENTIFIER).
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('MEDICO', 'ADMINISTRADOR', 'PACIENTE')")
    public ResponseEntity<List<HistoriaDTO>> getHistorias(@AuthenticationPrincipal UserPrincipal principal) {
        List<HistoriaDTO> historias = historiaRepository.findHistorias(principal.getUsuario());
        return ResponseEntity.ok(historias);
    }

    /**
     * POST /api/historias
     */
    @PostMapping
    @PreAuthorize("hasAnyRole('MEDICO', 'ADMINISTRADOR')")
    public ResponseEntity<Map<String, Object>> registrarConsulta(
            @RequestBody RegistrarConsultaRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        if (Long.valueOf(RoleMapper.MEDICO).equals(principal.getIdEntidad())) {
            Long ownerMedico = historiaRepository.findMedicoIdByCita(request.getIdCita()).orElse(null);
            if (ownerMedico != null && !ownerMedico.equals(principal.getIdPerfil())) {
                throw new AccessDeniedException("Solo puede registrar historia clínica sobre sus propias citas.");
            }
        }
        Long idHistoria = historiaRepository.registrarConsulta(
                request.getIdCita(),
                request.getDiagnostico(),
                request.getNotas()
        );
        Map<String, Object> body = new HashMap<>();
        body.put("mensaje", "Consulta registrada exitosamente en historia clínica");
        if (idHistoria != null) {
            body.put("idHistoria", idHistoria);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    /**
     * PUT /api/historias/{idHistoria} (dispara auditoría HU08)
     */
    @PutMapping("/{idHistoria}")
    @PreAuthorize("hasAnyRole('MEDICO', 'ADMINISTRADOR')")
    public ResponseEntity<Map<String, String>> actualizarHistoria(
            @PathVariable Long idHistoria,
            @RequestBody ActualizarHistoriaRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        Long idMedico = Long.valueOf(RoleMapper.MEDICO).equals(principal.getIdEntidad())
                ? principal.getIdPerfil()
                : null;
        historiaRepository.actualizarHistoria(idHistoria, idMedico, request.getDiagnostico(), request.getNotas());
        return ResponseEntity.ok(Map.of("mensaje", "Historia clínica actualizada exitosamente"));
    }

    /**
     * GET /api/historias/incapacidades
     */
    @GetMapping("/incapacidades")
    @PreAuthorize("hasAnyRole('MEDICO', 'ADMINISTRADOR', 'PACIENTE')")
    public ResponseEntity<List<IncapacidadDTO>> getIncapacidades(@AuthenticationPrincipal UserPrincipal principal) {
        Long idPaciente = Long.valueOf(RoleMapper.PACIENTE).equals(principal.getIdEntidad())
                ? principal.getIdPerfil()
                : null;
        Long idMedico = Long.valueOf(RoleMapper.MEDICO).equals(principal.getIdEntidad())
                ? principal.getIdPerfil()
                : null;
        return ResponseEntity.ok(historiaRepository.findIncapacidades(idPaciente, idMedico));
    }

    /**
     * POST /api/historias/incapacidades
     */
    @PostMapping("/incapacidades")
    @PreAuthorize("hasAnyRole('MEDICO', 'ADMINISTRADOR')")
    public ResponseEntity<Map<String, Object>> emitirIncapacidad(
            @RequestBody EmitirIncapacidadRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        Long idMedico = Long.valueOf(RoleMapper.MEDICO).equals(principal.getIdEntidad())
                ? principal.getIdPerfil()
                : null;
        LocalDate inicio = LocalDate.parse(request.getFechaInicio());
        LocalDate fin = LocalDate.parse(request.getFechaFin());
        Long idIncapacidad = historiaRepository.emitirIncapacidad(
                request.getIdHistoria(), idMedico, inicio, fin, request.getMotivo()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "mensaje", "Incapacidad emitida exitosamente",
                "idIncapacidad", idIncapacidad
        ));
    }
}
