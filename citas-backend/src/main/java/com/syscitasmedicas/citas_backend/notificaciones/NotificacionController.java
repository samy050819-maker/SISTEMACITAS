package com.syscitasmedicas.citas_backend.notificaciones;

import com.syscitasmedicas.citas_backend.security.UserPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notificaciones")
public class NotificacionController {

    private final NotificacionRepository notificacionRepository;

    public NotificacionController(NotificacionRepository notificacionRepository) {
        this.notificacionRepository = notificacionRepository;
    }

    @GetMapping
    public ResponseEntity<NotificacionSummaryDTO> getNotificaciones(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(notificacionRepository.obtenerResumenPorRol(
                principal.getIdEntidad(),
                principal.getIdPerfil()
        ));
    }
}
