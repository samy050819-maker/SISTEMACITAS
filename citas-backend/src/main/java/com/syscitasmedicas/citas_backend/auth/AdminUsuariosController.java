package com.syscitasmedicas.citas_backend.auth;

import com.syscitasmedicas.citas_backend.auth.dto.RegisterStaffRequest;
import com.syscitasmedicas.citas_backend.auth.dto.UsuarioAdminDTO;
import com.syscitasmedicas.citas_backend.config.OracleErrorResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/usuarios")
@PreAuthorize("hasRole('ADMINISTRADOR')")
public class AdminUsuariosController {

    private final AuthRepository authRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminUsuariosController(AuthRepository authRepository, PasswordEncoder passwordEncoder) {
        this.authRepository = authRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping
    public ResponseEntity<List<UsuarioAdminDTO>> listarUsuarios(@RequestParam(required = false) Long idEntidad) {
        return ResponseEntity.ok(authRepository.findAllUsuarios(idEntidad));
    }

    @PostMapping("/staff")
    public ResponseEntity<?> crearStaff(@RequestBody RegisterStaffRequest request) {
        if (request.getContrasena() == null || request.getContrasena().length() < 6) {
            return ResponseEntity.badRequest()
                    .body(new OracleErrorResponse(0, "La contraseña debe tener al menos 6 caracteres."));
        }
        String encoded = passwordEncoder.encode(request.getContrasena());
        Map<String, Long> ids = authRepository.registrarStaff(request, encoded);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "mensaje", "Usuario de personal creado exitosamente",
                "idUsuario", ids.get("idUsuario"),
                "idPerfil", ids.get("idPerfil")
        ));
    }

    @PutMapping("/{idUsuario}/estado")
    public ResponseEntity<Map<String, String>> cambiarEstado(
            @PathVariable Long idUsuario,
            @RequestBody Map<String, Long> body) {
        Long idEstado = body.get("idEstado");
        authRepository.cambiarEstadoUsuario(idUsuario, idEstado);
        return ResponseEntity.ok(Map.of("mensaje", "Estado del usuario actualizado exitosamente"));
    }
}
