package com.syscitasmedicas.citas_backend.farmacia;

import com.syscitasmedicas.citas_backend.security.RoleMapper;
import com.syscitasmedicas.citas_backend.security.UserPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/farmacia")
public class FarmaciaController {

    private final FarmaciaRepository farmaciaRepository;

    public FarmaciaController(FarmaciaRepository farmaciaRepository) {
        this.farmaciaRepository = farmaciaRepository;
    }

    /**
     * GET /api/farmacia/medicamentos
     */
    @GetMapping("/medicamentos")
    @PreAuthorize("hasAnyRole('FARMACEUTICO', 'ADMINISTRADOR', 'MEDICO')")
    public ResponseEntity<List<MedicamentoDTO>> getMedicamentos() {
        return ResponseEntity.ok(farmaciaRepository.findMedicamentos());
    }

    /**
     * GET /api/farmacia/recetas-pendientes
     */
    @GetMapping("/recetas-pendientes")
    @PreAuthorize("hasAnyRole('FARMACEUTICO', 'ADMINISTRADOR')")
    public ResponseEntity<List<RecetaPendienteDTO>> getRecetasPendientes() {
        return ResponseEntity.ok(farmaciaRepository.findRecetasPendientes());
    }

    /**
     * GET /api/farmacia/recetas?estado=ALL|PENDIENTES|PARCIALES|COMPLETADAS
     */
    @GetMapping("/recetas")
    @PreAuthorize("hasAnyRole('FARMACEUTICO', 'ADMINISTRADOR')")
    public ResponseEntity<List<RecetaPendienteDTO>> getRecetasOperacion(
            @RequestParam(defaultValue = "ALL") String estado) {
        return ResponseEntity.ok(farmaciaRepository.findRecetasOperacion(estado));
    }

    /**
     * GET /api/farmacia/mis-recetas (Paciente consulta sus recetas formuladas)
     */
    @GetMapping("/mis-recetas")
    @PreAuthorize("hasRole('PACIENTE')")
    public ResponseEntity<List<RecetaPendienteDTO>> getMisRecetas(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(farmaciaRepository.findRecetasByPaciente(principal.getIdPerfil()));
    }

    /**
     * GET /api/farmacia/recetas/historia/{idHistoria}
     */
    @GetMapping("/recetas/historia/{idHistoria}")
    @PreAuthorize("hasAnyRole('MEDICO', 'ADMINISTRADOR', 'PACIENTE')")
    public ResponseEntity<List<RecetaPendienteDTO>> getRecetasPorHistoria(
            @PathVariable Long idHistoria,
            @AuthenticationPrincipal UserPrincipal principal) {
        Long idPacienteFiltro = Long.valueOf(RoleMapper.PACIENTE).equals(principal.getIdEntidad())
                ? principal.getIdPerfil()
                : null;
        Long idMedicoFiltro = Long.valueOf(RoleMapper.MEDICO).equals(principal.getIdEntidad())
                ? principal.getIdPerfil()
                : null;
        return ResponseEntity.ok(farmaciaRepository.findRecetasByHistoria(idHistoria, idPacienteFiltro, idMedicoFiltro));
    }

    /**
     * POST /api/farmacia/recetas (HU05 - Médico prescribe receta con medicamentos)
     */
    @PostMapping("/recetas")
    @PreAuthorize("hasAnyRole('MEDICO', 'ADMINISTRADOR')")
    public ResponseEntity<Map<String, Object>> crearReceta(
            @RequestBody CrearRecetaRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        if (request.getIdHistoria() == null || request.getItems() == null || request.getItems().isEmpty()) {
            throw new IllegalArgumentException("Debe indicar la historia clínica y al menos un medicamento.");
        }
        Long idMedico = Long.valueOf(RoleMapper.MEDICO).equals(principal.getIdEntidad())
                ? principal.getIdPerfil()
                : null;
        Long idReceta = farmaciaRepository.crearRecetaConDetalles(request.getIdHistoria(), idMedico, request.getItems());
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "mensaje", "Receta médica creada exitosamente",
                "idReceta", idReceta
        ));
    }

    /**
     * POST /api/farmacia/dispensar (HU05 - Farmacéutico dispensa medicamento)
     */
    @PostMapping("/dispensar")
    @PreAuthorize("hasAnyRole('FARMACEUTICO', 'ADMINISTRADOR')")
    public ResponseEntity<Map<String, String>> dispensarMedicamento(
            @RequestBody DispensarRequest request,
            @AuthenticationPrincipal UserPrincipal principal) {
        Long idFarmaceutico = Long.valueOf(RoleMapper.FARMACEUTICO).equals(principal.getIdEntidad())
                ? principal.getIdPerfil()
                : null;
        farmaciaRepository.dispensarMedicamento(
                request.getIdReceta(),
                request.getIdMedicamento(),
                request.getCantidad(),
                idFarmaceutico
        );
        return ResponseEntity.ok(Map.of("mensaje", "Medicamento dispensado exitosamente"));
    }

    /**
     * POST /api/farmacia/stock/reabastecer
     */
    @PostMapping("/stock/reabastecer")
    @PreAuthorize("hasAnyRole('FARMACEUTICO', 'ADMINISTRADOR')")
    public ResponseEntity<Map<String, String>> reabastecerStock(@RequestBody ReabastecerRequest request) {
        farmaciaRepository.reabastecerStock(request.getIdMedicamento(), request.getCantidad());
        return ResponseEntity.ok(Map.of("mensaje", "Inventario actualizado exitosamente"));
    }
}
