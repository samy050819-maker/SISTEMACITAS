package com.syscitasmedicas.citas_backend.notificaciones;

import com.syscitasmedicas.citas_backend.security.RoleMapper;
import com.syscitasmedicas.citas_backend.security.UserPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/notificaciones")
public class NotificacionController {

    private final NotificacionRepository notificacionRepository;

    public NotificacionController(NotificacionRepository notificacionRepository) {
        this.notificacionRepository = notificacionRepository;
    }

    @GetMapping
    public ResponseEntity<NotificacionSummaryDTO> getNotificaciones(@AuthenticationPrincipal UserPrincipal principal) {
        List<NotificacionDTO> items = notificacionRepository.obtenerNotificacionesPorRol(
                principal.getIdEntidad(),
                principal.getIdPerfil()
        );

        boolean veFarmacia = Long.valueOf(RoleMapper.ADMINISTRADOR).equals(principal.getIdEntidad())
                || Long.valueOf(RoleMapper.FARMACEUTICO).equals(principal.getIdEntidad());

        int stockCritico = veFarmacia ? notificacionRepository.contarStockCritico() : 0;
        int recetasPendientes = veFarmacia ? notificacionRepository.contarRecetasPendientes() : 0;

        return ResponseEntity.ok(new NotificacionSummaryDTO(
                items.size(),
                stockCritico,
                recetasPendientes,
                items
        ));
    }
}
