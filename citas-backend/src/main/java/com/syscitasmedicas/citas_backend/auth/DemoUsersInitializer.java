package com.syscitasmedicas.citas_backend.auth;

import com.syscitasmedicas.citas_backend.auth.dto.RegisterPacienteRequest;
import com.syscitasmedicas.citas_backend.auth.dto.RegisterStaffRequest;
import com.syscitasmedicas.citas_backend.medicos.EspecialidadDTO;
import com.syscitasmedicas.citas_backend.medicos.MedicoRepository;
import com.syscitasmedicas.citas_backend.security.RoleMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Inicializador opcional para crear 5 cuentas de prueba (una por cada rol)
 * en desarrollo local usando PKG_USUARIOS. Se desactiva poniendo
 * app.demo-users.enabled=false en application.properties.
 */
@Component
@ConditionalOnProperty(name = "app.demo-users.enabled", havingValue = "true")
public class DemoUsersInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoUsersInitializer.class);
    private static final long TIPO_DOC_CEDULA = 901L;
    private static final String DEMO_PASSWORD = "Demo2026*";

    private final AuthRepository authRepository;
    private final MedicoRepository medicoRepository;
    private final PasswordEncoder passwordEncoder;

    public DemoUsersInitializer(
            AuthRepository authRepository,
            MedicoRepository medicoRepository,
            PasswordEncoder passwordEncoder) {
        this.authRepository = authRepository;
        this.medicoRepository = medicoRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureStaff(RoleMapper.ADMINISTRADOR, "9900000104", "demo.admin", "Admin", "MediCitas", "demo.admin@medicitas.local", null, null);
        ensureStaff(RoleMapper.RECEPCIONISTA, "9900000105", "demo.recepcion", "Laura", "Recepción", "demo.recepcion@medicitas.local", null, null);
        ensureStaff(RoleMapper.FARMACEUTICO, "9900000103", "demo.farmacia", "Carlos", "Farmacia", "demo.farmacia@medicitas.local", "TP-DEMO-FAR-103", null);

        Long idEspecialidad = resolveDefaultEspecialidadId();
        if (idEspecialidad != null) {
            ensureStaff(RoleMapper.MEDICO, "9900000102", "demo.medico", "Elena", "Médica", "demo.medico@medicitas.local", "TP-DEMO-MED-102", idEspecialidad);
        } else {
            log.warn("No se encontraron especialidades en TBL_ESPECIALIDADES; se omitió la cuenta demo.medico");
        }

        ensurePaciente("9900000101", "demo.paciente", "Mateo", "Paciente", "demo.paciente@medicitas.local");
    }

    private Long resolveDefaultEspecialidadId() {
        try {
            List<EspecialidadDTO> especialidades = medicoRepository.findEspecialidades();
            return especialidades.isEmpty() ? null : especialidades.get(0).getIdEspecialidad();
        } catch (Exception ex) {
            log.warn("No fue posible consultar especialidades para demo.medico: {}", ex.getMessage());
            return null;
        }
    }

    private void ensureStaff(
            Long idEntidad,
            String numeroDocumento,
            String usuario,
            String nombres,
            String apellidos,
            String correo,
            String tarjetaProfesional,
            Long idEspecialidad) {
        try {
            if (authRepository.findByUsername(usuario).isPresent()) {
                return;
            }
            RegisterStaffRequest req = new RegisterStaffRequest();
            req.setIdEntidad(idEntidad);
            req.setIdTipoDocumento(TIPO_DOC_CEDULA);
            req.setNumeroDocumento(numeroDocumento);
            req.setUsuario(usuario);
            req.setNombres(nombres);
            req.setApellidos(apellidos);
            req.setCorreo(correo);
            req.setTelefono("3000000000");
            req.setTarjetaProfesional(tarjetaProfesional);
            req.setIdEspecialidad(idEspecialidad);

            authRepository.registrarStaff(req, passwordEncoder.encode(DEMO_PASSWORD));
            log.info("Usuario de prueba '{}' creado para rol {}", usuario, RoleMapper.toRoleName(idEntidad));
        } catch (Exception ex) {
            log.warn("No se pudo asegurar usuario de prueba '{}': {}", usuario, ex.getMessage());
        }
    }

    private void ensurePaciente(
            String numeroDocumento,
            String usuario,
            String nombres,
            String apellidos,
            String correo) {
        try {
            if (authRepository.findByUsername(usuario).isPresent()) {
                return;
            }
            RegisterPacienteRequest req = new RegisterPacienteRequest();
            req.setIdTipoDocumento(TIPO_DOC_CEDULA);
            req.setNumeroDocumento(numeroDocumento);
            req.setUsuario(usuario);
            req.setNombres(nombres);
            req.setApellidos(apellidos);
            req.setCorreo(correo);
            req.setTelefono("3000000000");
            req.setFechaNacimiento("1995-05-15");
            req.setGrupoSanguineo("O+");

            authRepository.registrarPaciente(req, passwordEncoder.encode(DEMO_PASSWORD));
            log.info("Usuario de prueba '{}' creado para rol PACIENTE", usuario);
        } catch (Exception ex) {
            log.warn("No se pudo asegurar usuario de prueba '{}': {}", usuario, ex.getMessage());
        }
    }
}
