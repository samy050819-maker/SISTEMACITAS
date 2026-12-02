package com.syscitasmedicas.citas_backend.auth;

import com.syscitasmedicas.citas_backend.auth.dto.AuthResponse;
import com.syscitasmedicas.citas_backend.auth.dto.LoginRequest;
import com.syscitasmedicas.citas_backend.auth.dto.RegisterPacienteRequest;
import com.syscitasmedicas.citas_backend.config.OracleErrorResponse;
import com.syscitasmedicas.citas_backend.security.JwtService;
import com.syscitasmedicas.citas_backend.security.UserPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final long ESTADO_ACTIVO = 201L;
    private static final long ESTADO_INACTIVO = 202L;
    private static final long ESTADO_BLOQUEADO = 203L;

    private final AuthRepository authRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthController(
            AuthRepository authRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {
        this.authRepository = authRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request) {
        if (request.getIdentificador() == null || request.getIdentificador().isBlank()
                || request.getContrasena() == null || request.getContrasena().isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(new OracleErrorResponse(0, "Debe ingresar usuario/documento y contraseña."));
        }

        Optional<AuthRepository.UserAuthRecord> found = authRepository
                .findByLoginIdentifier(request.getIdentificador(), request.getIdTipoDocumento());

        if (found.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new OracleErrorResponse(0, "Credenciales inválidas."));
        }

        AuthRepository.UserAuthRecord record = found.get();
        UserPrincipal principal = record.principal();

        if (!passwordEncoder.matches(request.getContrasena(), record.encodedPassword())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new OracleErrorResponse(0, "Credenciales inválidas."));
        }

        if (Long.valueOf(ESTADO_INACTIVO).equals(principal.getIdEstado())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(new OracleErrorResponse(0, "La cuenta se encuentra inactiva. Contacte al administrador."));
        }
        if (Long.valueOf(ESTADO_BLOQUEADO).equals(principal.getIdEstado())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(new OracleErrorResponse(0, "La cuenta se encuentra bloqueada. Contacte al administrador."));
        }
        if (!Long.valueOf(ESTADO_ACTIVO).equals(principal.getIdEstado())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(new OracleErrorResponse(0, "Estado de usuario no habilitado para iniciar sesión."));
        }

        String token = jwtService.generateToken(principal);
        return ResponseEntity.ok(new AuthResponse(token, "Bearer", principal));
    }

    @PostMapping("/register")
    public ResponseEntity<?> registerPaciente(@RequestBody RegisterPacienteRequest request) {
        if (request.getContrasena() == null || request.getContrasena().length() < 6) {
            return ResponseEntity.badRequest()
                    .body(new OracleErrorResponse(0, "La contraseña debe tener al menos 6 caracteres."));
        }

        String encoded = passwordEncoder.encode(request.getContrasena());
        Map<String, Long> ids = authRepository.registrarPaciente(request, encoded);

        UserPrincipal principal = authRepository.findByUsername(request.getUsuario().trim())
                .orElseThrow(() -> new IllegalStateException("No fue posible recuperar el perfil recién creado."));
        String token = jwtService.generateToken(principal);

        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "mensaje", "Paciente registrado exitosamente",
                "idUsuario", ids.get("idUsuario"),
                "idPaciente", ids.get("idPaciente"),
                "token", token,
                "tokenType", "Bearer",
                "usuario", principal
        ));
    }

    @GetMapping("/me")
    public ResponseEntity<UserPrincipal> me(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(principal);
    }
}
