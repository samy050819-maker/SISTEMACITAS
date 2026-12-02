package com.syscitasmedicas.citas_backend.auditoria;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/auditoria")
public class AuditoriaController {

    private final AuditoriaRepository auditoriaRepository;

    public AuditoriaController(AuditoriaRepository auditoriaRepository) {
        this.auditoriaRepository = auditoriaRepository;
    }

    /**
     * GET /api/auditoria (HU08 - Administrador / Auditor)
     */
    @GetMapping
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<List<AuditoriaDTO>> listarAuditoria(
            @RequestParam(required = false) String accion,
            @RequestParam(required = false) String tablaAfectada,
            @RequestParam(required = false) String fechaInicio,
            @RequestParam(required = false) String fechaFin) {
        LocalDate ini = (fechaInicio != null && !fechaInicio.isBlank()) ? LocalDate.parse(fechaInicio) : null;
        LocalDate fin = (fechaFin != null && !fechaFin.isBlank()) ? LocalDate.parse(fechaFin) : null;
        return ResponseEntity.ok(auditoriaRepository.findAll(accion, tablaAfectada, ini, fin));
    }

    /**
     * GET /api/auditoria/alertas-stock (HU06 - Alertas de stock mínimo)
     */
    @GetMapping("/alertas-stock")
    @PreAuthorize("hasAnyRole('ADMINISTRADOR', 'FARMACEUTICO')")
    public ResponseEntity<List<AuditoriaDTO>> listarAlertasStock() {
        return ResponseEntity.ok(auditoriaRepository.findAlertasStock());
    }
}
