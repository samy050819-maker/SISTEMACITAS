# 03 — Paquetes PL/SQL, Triggers y VPD Activos en Base de Datos (VitaNexo)

Consolidado con la **versión final activa** de cada paquete, trigger y función VPD según el orden de compilación de `00_instalar_todo.sql` (esquema `SISTEMACITASMEDICAS` en Oracle 21c XE).

## Tabla de Contenido
1. [PKG_USUARIOS](#1-pkg_usuarios) (`6_migracion_roles_auth_documentos.sql`)
2. [PKG_CITAS](#2-pkg_citas) (Spec: `7_...sql` · Body: `12_ajustes_agendas_y_alertas.sql`)
3. [PKG_HISTORIA](#3-pkg_historia) (`10_optimizacion_consultas_y_puente.sql`)
4. [PKG_FARMACIA](#4-pkg_farmacia) (`7_correccion_farmacia_prescripcion_auditoria_agendas.sql`)
5. [PKG_CONSULTAS](#5-pkg_consultas) (`10_optimizacion_consultas_y_puente.sql`)
6. [PKG_NOTIFICACIONES](#6-pkg_notificaciones) (`10_optimizacion_consultas_y_puente.sql`)
7. [PKG_REPORTES](#7-pkg_reportes) (`02_plsql_triggers_vpd_completo.sql`)
8. [Triggers Activos](#8-triggers-activos)
9. [Función VPD (`FN_FILTRO_HISTORIAS_MEDICO`)](#9-función-vpd-fn_filtro_historias_medico)

---

## 1. PKG_USUARIOS
*Fuente activa:* `citas-backend/database/6_migracion_roles_auth_documentos.sql` (líneas 143–441)

```sql
CREATE OR REPLACE PACKAGE SISTEMACITASMEDICAS.PKG_USUARIOS AS

    PROCEDURE prc_registrar_paciente(
        p_id_tipo_documento IN  NUMBER,
        p_numero_documento  IN  VARCHAR2,
        p_usuario           IN  VARCHAR2,
        p_contrasena        IN  VARCHAR2,
        p_nombres           IN  VARCHAR2,
        p_apellidos         IN  VARCHAR2,
        p_fecha_nacimiento  IN  DATE     DEFAULT NULL,
        p_grupo_sanguineo   IN  VARCHAR2 DEFAULT NULL,
        p_id_genero         IN  NUMBER   DEFAULT NULL,
        p_correo            IN  VARCHAR2 DEFAULT NULL,
        p_telefono          IN  VARCHAR2 DEFAULT NULL,
        p_id_usuario        OUT NUMBER,
        p_id_paciente       OUT NUMBER
    );

    PROCEDURE prc_registrar_staff(
        p_id_entidad          IN  NUMBER,
        p_id_tipo_documento   IN  NUMBER,
        p_numero_documento    IN  VARCHAR2,
        p_usuario             IN  VARCHAR2,
        p_contrasena          IN  VARCHAR2,
        p_nombres             IN  VARCHAR2,
        p_apellidos           IN  VARCHAR2,
        p_telefono            IN  VARCHAR2 DEFAULT NULL,
        p_correo              IN  VARCHAR2 DEFAULT NULL,
        p_tarjeta_profesional IN  VARCHAR2 DEFAULT NULL,
        p_id_especialidad     IN  NUMBER   DEFAULT NULL,
        p_id_usuario          OUT NUMBER,
        p_id_perfil           OUT NUMBER
    );

    PROCEDURE prc_cambiar_estado_usuario(
        p_id_usuario IN NUMBER,
        p_id_estado  IN NUMBER
    );

END PKG_USUARIOS;
/

CREATE OR REPLACE PACKAGE BODY SISTEMACITASMEDICAS.PKG_USUARIOS AS

    PROCEDURE prc_registrar_paciente(
        p_id_tipo_documento IN  NUMBER,
        p_numero_documento  IN  VARCHAR2,
        p_usuario           IN  VARCHAR2,
        p_contrasena        IN  VARCHAR2,
        p_nombres           IN  VARCHAR2,
        p_apellidos         IN  VARCHAR2,
        p_fecha_nacimiento  IN  DATE     DEFAULT NULL,
        p_grupo_sanguineo   IN  VARCHAR2 DEFAULT NULL,
        p_id_genero         IN  NUMBER   DEFAULT NULL,
        p_correo            IN  VARCHAR2 DEFAULT NULL,
        p_telefono          IN  VARCHAR2 DEFAULT NULL,
        p_id_usuario        OUT NUMBER,
        p_id_paciente       OUT NUMBER
    ) IS
        v_cnt       NUMBER;
        v_doc       VARCHAR2(30)  := TRIM(p_numero_documento);
        v_user      VARCHAR2(50)  := TRIM(p_usuario);
        v_correo    VARCHAR2(100) := LOWER(TRIM(p_correo));
        v_log_id    NUMBER;
    BEGIN
        IF p_id_tipo_documento IS NULL OR v_doc IS NULL OR v_user IS NULL
           OR p_contrasena IS NULL OR TRIM(p_nombres) IS NULL OR TRIM(p_apellidos) IS NULL THEN
            RAISE_APPLICATION_ERROR(-20019, 'ERROR: Tipo de documento, número de documento, usuario, contraseña, nombres y apellidos son obligatorios.');
        END IF;

        -- Validar tipo de documento (901-906)
        SELECT COUNT(*) INTO v_cnt
        FROM SISTEMACITASMEDICAS.TBL_PARAMETROS
        WHERE ID_PARAMETRO = p_id_tipo_documento AND NOMBRE = 'TIPO_DOCUMENTO';
        IF v_cnt = 0 THEN
            RAISE_APPLICATION_ERROR(-20020, 'ERROR: El tipo de documento especificado no es válido.');
        END IF;

        -- Validar género (301-303) si viene informado
        IF p_id_genero IS NOT NULL THEN
            SELECT COUNT(*) INTO v_cnt
            FROM SISTEMACITASMEDICAS.TBL_PARAMETROS
            WHERE ID_PARAMETRO = p_id_genero AND NOMBRE = 'GENERO';
            IF v_cnt = 0 THEN
                RAISE_APPLICATION_ERROR(-20021, 'ERROR: El género especificado no es válido.');
            END IF;
        END IF;

        -- Validar unicidad de USUARIO
        SELECT COUNT(*) INTO v_cnt
        FROM SISTEMACITASMEDICAS.TBL_USUARIOS
        WHERE UPPER(USUARIO) = UPPER(v_user);
        IF v_cnt > 0 THEN
            RAISE_APPLICATION_ERROR(-20022, 'ERROR: El nombre de usuario ya está registrado.');
        END IF;

        -- Validar unicidad de (ID_TIPO_DOCUMENTO, NUMERO_DOCUMENTO)
        SELECT COUNT(*) INTO v_cnt
        FROM SISTEMACITASMEDICAS.TBL_USUARIOS
        WHERE ID_TIPO_DOCUMENTO = p_id_tipo_documento
          AND UPPER(NUMERO_DOCUMENTO) = UPPER(v_doc);
        IF v_cnt > 0 THEN
            RAISE_APPLICATION_ERROR(-20023, 'ERROR: Ya existe un usuario registrado con ese tipo y número de documento.');
        END IF;

        -- Validar unicidad de correo en TBL_PACIENTES si viene informado
        IF v_correo IS NOT NULL THEN
            SELECT COUNT(*) INTO v_cnt
            FROM SISTEMACITASMEDICAS.TBL_PACIENTES
            WHERE LOWER(CORREO) = v_correo;
            IF v_cnt > 0 THEN
                RAISE_APPLICATION_ERROR(-20024, 'ERROR: El correo electrónico ya se encuentra registrado.');
            END IF;
        END IF;

        SELECT SISTEMACITASMEDICAS.SEQ_TBL_USUARIOS.NEXTVAL INTO p_id_usuario FROM DUAL;
        SELECT SISTEMACITASMEDICAS.SEQ_TBL_PACIENTES.NEXTVAL INTO p_id_paciente FROM DUAL;
        SELECT SISTEMACITASMEDICAS.SEQ_LOG_AUDITORIA.NEXTVAL INTO v_log_id FROM DUAL;

        INSERT INTO SISTEMACITASMEDICAS.TBL_USUARIOS (
            ID_USUARIO, ID_ENTIDAD, ID_ESTADO, USUARIO, CONTRASENA, FECHA_CREACION,
            ID_TIPO_DOCUMENTO, NUMERO_DOCUMENTO
        ) VALUES (
            p_id_usuario, 101, 201, v_user, p_contrasena, SYSDATE,
            p_id_tipo_documento, v_doc
        );

        INSERT INTO SISTEMACITASMEDICAS.TBL_PACIENTES (
            ID_PACIENTE, ID_USUARIO, NOMBRES, APELLIDOS, FECHA_NACIMIENTO,
            GRUPO_SANGUINEO, ID_GENERO, CORREO, TELEFONO
        ) VALUES (
            p_id_paciente, p_id_usuario, TRIM(p_nombres), TRIM(p_apellidos), p_fecha_nacimiento,
            UPPER(TRIM(p_grupo_sanguineo)), p_id_genero, v_correo, TRIM(p_telefono)
        );

        INSERT INTO SISTEMACITASMEDICAS.LOG_AUDITORIA (
            ID_LOG, USUARIO_ORACLE, ACCION, TABLA_AFECTADA, DETALLES, FECHA_HORA
        ) VALUES (
            v_log_id, USER, 'REGISTRO PACIENTE', 'TBL_PACIENTES',
            'Registro web paciente id_usuario=' || p_id_usuario || ', id_paciente=' || p_id_paciente || ', doc=' || v_doc,
            SYSTIMESTAMP
        );

        COMMIT;
    EXCEPTION
        WHEN OTHERS THEN
            ROLLBACK;
            RAISE;
    END prc_registrar_paciente;

    PROCEDURE prc_registrar_staff(
        p_id_entidad          IN  NUMBER,
        p_id_tipo_documento   IN  NUMBER,
        p_numero_documento    IN  VARCHAR2,
        p_usuario             IN  VARCHAR2,
        p_contrasena          IN  VARCHAR2,
        p_nombres             IN  VARCHAR2,
        p_apellidos           IN  VARCHAR2,
        p_telefono            IN  VARCHAR2 DEFAULT NULL,
        p_correo              IN  VARCHAR2 DEFAULT NULL,
        p_tarjeta_profesional IN  VARCHAR2 DEFAULT NULL,
        p_id_especialidad     IN  NUMBER   DEFAULT NULL,
        p_id_usuario          OUT NUMBER,
        p_id_perfil           OUT NUMBER
    ) IS
        v_cnt    NUMBER;
        v_doc    VARCHAR2(30)  := TRIM(p_numero_documento);
        v_user   VARCHAR2(50)  := TRIM(p_usuario);
        v_correo VARCHAR2(100) := LOWER(TRIM(p_correo));
        v_tp     VARCHAR2(50)  := TRIM(p_tarjeta_profesional);
        v_log_id NUMBER;
    BEGIN
        IF p_id_entidad NOT IN (102, 103, 104, 105) THEN
            RAISE_APPLICATION_ERROR(-20025, 'ERROR: Tipo de entidad inválido para personal (permitidos: 102, 103, 104, 105).');
        END IF;

        IF p_id_tipo_documento IS NULL OR v_doc IS NULL OR v_user IS NULL OR p_contrasena IS NULL THEN
            RAISE_APPLICATION_ERROR(-20019, 'ERROR: Tipo de documento, número de documento, usuario y contraseña son obligatorios.');
        END IF;

        SELECT COUNT(*) INTO v_cnt
        FROM SISTEMACITASMEDICAS.TBL_PARAMETROS
        WHERE ID_PARAMETRO = p_id_tipo_documento AND NOMBRE = 'TIPO_DOCUMENTO';
        IF v_cnt = 0 THEN
            RAISE_APPLICATION_ERROR(-20020, 'ERROR: El tipo de documento especificado no es válido.');
        END IF;

        SELECT COUNT(*) INTO v_cnt FROM SISTEMACITASMEDICAS.TBL_USUARIOS WHERE UPPER(USUARIO) = UPPER(v_user);
        IF v_cnt > 0 THEN
            RAISE_APPLICATION_ERROR(-20022, 'ERROR: El nombre de usuario ya está registrado.');
        END IF;

        SELECT COUNT(*) INTO v_cnt
        FROM SISTEMACITASMEDICAS.TBL_USUARIOS
        WHERE ID_TIPO_DOCUMENTO = p_id_tipo_documento AND UPPER(NUMERO_DOCUMENTO) = UPPER(v_doc);
        IF v_cnt > 0 THEN
            RAISE_APPLICATION_ERROR(-20023, 'ERROR: Ya existe un usuario registrado con ese tipo y número de documento.');
        END IF;

        SELECT SISTEMACITASMEDICAS.SEQ_TBL_USUARIOS.NEXTVAL INTO p_id_usuario FROM DUAL;

        INSERT INTO SISTEMACITASMEDICAS.TBL_USUARIOS (
            ID_USUARIO, ID_ENTIDAD, ID_ESTADO, USUARIO, CONTRASENA, FECHA_CREACION,
            ID_TIPO_DOCUMENTO, NUMERO_DOCUMENTO
        ) VALUES (
            p_id_usuario, p_id_entidad, 201, v_user, p_contrasena, SYSDATE,
            p_id_tipo_documento, v_doc
        );

        IF p_id_entidad = 102 THEN
            IF v_tp IS NULL OR p_id_especialidad IS NULL OR TRIM(p_nombres) IS NULL OR TRIM(p_apellidos) IS NULL THEN
                RAISE_APPLICATION_ERROR(-20026, 'ERROR: Para médicos se requiere especialidad, tarjeta profesional, nombres y apellidos.');
            END IF;
            SELECT SISTEMACITASMEDICAS.SEQ_TBL_MEDICOS.NEXTVAL INTO p_id_perfil FROM DUAL;
            INSERT INTO SISTEMACITASMEDICAS.TBL_MEDICOS (
                ID_MEDICO, ID_USUARIO, ID_ESPECIALIDAD, TARJETA_PROFESIONAL, NOMBRES, APELLIDOS, TELEFONO, CORREO
            ) VALUES (
                p_id_perfil, p_id_usuario, p_id_especialidad, v_tp, TRIM(p_nombres), TRIM(p_apellidos), TRIM(p_telefono), v_correo
            );
        ELSIF p_id_entidad = 103 THEN
            IF v_tp IS NULL OR TRIM(p_nombres) IS NULL OR TRIM(p_apellidos) IS NULL THEN
                RAISE_APPLICATION_ERROR(-20027, 'ERROR: Para farmacéuticos se requiere tarjeta profesional, nombres y apellidos.');
            END IF;
            SELECT SISTEMACITASMEDICAS.SEQ_TBL_FARMACEUTICOS.NEXTVAL INTO p_id_perfil FROM DUAL;
            INSERT INTO SISTEMACITASMEDICAS.TBL_FARMACEUTICOS (
                ID_FARMACEUTICO, ID_USUARIO, TARJETA_PROFESIONAL, NOMBRES, APELLIDOS, TELEFONO, CORREO
            ) VALUES (
                p_id_perfil, p_id_usuario, v_tp, TRIM(p_nombres), TRIM(p_apellidos), TRIM(p_telefono), v_correo
            );
        ELSIF p_id_entidad = 105 THEN
            IF TRIM(p_nombres) IS NULL OR TRIM(p_apellidos) IS NULL THEN
                RAISE_APPLICATION_ERROR(-20028, 'ERROR: Para recepcionistas se requiere nombres y apellidos.');
            END IF;
            SELECT SISTEMACITASMEDICAS.SEQ_TBL_RECEPCIONISTAS.NEXTVAL INTO p_id_perfil FROM DUAL;
            INSERT INTO SISTEMACITASMEDICAS.TBL_RECEPCIONISTAS (
                ID_RECEPCIONISTA, ID_USUARIO, NOMBRES, APELLIDOS, TELEFONO, CORREO
            ) VALUES (
                p_id_perfil, p_id_usuario, TRIM(p_nombres), TRIM(p_apellidos), TRIM(p_telefono), v_correo
            );
        ELSE
            p_id_perfil := p_id_usuario;
        END IF;

        SELECT SISTEMACITASMEDICAS.SEQ_LOG_AUDITORIA.NEXTVAL INTO v_log_id FROM DUAL;
        INSERT INTO SISTEMACITASMEDICAS.LOG_AUDITORIA (
            ID_LOG, USUARIO_ORACLE, ACCION, TABLA_AFECTADA, DETALLES, FECHA_HORA
        ) VALUES (
            v_log_id, USER, 'ALTA STAFF', 'TBL_USUARIOS',
            'Alta usuario id_usuario=' || p_id_usuario || ', id_entidad=' || p_id_entidad || ', usuario=' || v_user,
            SYSTIMESTAMP
        );

        COMMIT;
    EXCEPTION
        WHEN OTHERS THEN
            ROLLBACK;
            RAISE;
    END prc_registrar_staff;

    PROCEDURE prc_cambiar_estado_usuario(
        p_id_usuario IN NUMBER,
        p_id_estado  IN NUMBER
    ) IS
        v_cnt    NUMBER;
        v_log_id NUMBER;
    BEGIN
        SELECT COUNT(*) INTO v_cnt
        FROM SISTEMACITASMEDICAS.TBL_PARAMETROS
        WHERE ID_PARAMETRO = p_id_estado AND NOMBRE = 'ESTADO_USUARIO';
        IF v_cnt = 0 THEN
            RAISE_APPLICATION_ERROR(-20029, 'ERROR: Estado de usuario inválido.');
        END IF;

        UPDATE SISTEMACITASMEDICAS.TBL_USUARIOS
        SET ID_ESTADO = p_id_estado
        WHERE ID_USUARIO = p_id_usuario;

        IF SQL%ROWCOUNT = 0 THEN
            RAISE_APPLICATION_ERROR(-20030, 'ERROR: Usuario no encontrado.');
        END IF;

        SELECT SISTEMACITASMEDICAS.SEQ_LOG_AUDITORIA.NEXTVAL INTO v_log_id FROM DUAL;
        INSERT INTO SISTEMACITASMEDICAS.LOG_AUDITORIA (
            ID_LOG, USUARIO_ORACLE, ACCION, TABLA_AFECTADA, DETALLES, FECHA_HORA
        ) VALUES (
            v_log_id, USER, 'CAMBIO ESTADO USUARIO', 'TBL_USUARIOS',
            'Usuario id_usuario=' || p_id_usuario || ' cambiado a id_estado=' || p_id_estado,
            SYSTIMESTAMP
        );

        COMMIT;
    EXCEPTION
        WHEN OTHERS THEN
            ROLLBACK;
            RAISE;
    END prc_cambiar_estado_usuario;

END PKG_USUARIOS;
/
```

---

## 2. PKG_CITAS
*Fuente activa:* Especificación en `citas-backend/database/7_correccion_farmacia_prescripcion_auditoria_agendas.sql` (líneas 543–596) · Cuerpo en `citas-backend/database/12_ajustes_agendas_y_alertas.sql` (líneas 50–516)

```sql
CREATE OR REPLACE PACKAGE SISTEMACITASMEDICAS.PKG_CITAS AS

    PROCEDURE prc_reservar_cita(
        p_id_paciente       IN NUMBER,
        p_id_medico         IN NUMBER,
        p_fecha_hora_inicio IN TIMESTAMP,
        p_fecha_hora_fin    IN TIMESTAMP DEFAULT NULL
    );

    PROCEDURE prc_cancelar_cita(
        p_id_cita IN NUMBER
    );

    PROCEDURE prc_confirmar_cita(
        p_id_cita IN NUMBER
    );

    PROCEDURE prc_marcar_no_asistio(
        p_id_cita IN NUMBER
    );

    PROCEDURE prc_cancelacion_masiva(
        p_id_medico IN NUMBER,
        p_fecha     IN DATE
    );

    PROCEDURE prc_crear_bloque_agenda(
        p_id_medico         IN  NUMBER,
        p_fecha_hora_inicio IN  TIMESTAMP,
        p_fecha_hora_fin    IN  TIMESTAMP,
        p_id_agenda         OUT NUMBER
    );

    PROCEDURE prc_cancelar_bloque_agenda(
        p_id_agenda IN NUMBER,
        p_id_medico IN NUMBER DEFAULT NULL
    );

    PROCEDURE prc_calcular_cupos_bloque(
        p_id_agenda         IN  NUMBER,
        p_duracion_min      IN  NUMBER DEFAULT 90,
        p_total_cupos       OUT NUMBER,
        p_cupos_disponibles OUT NUMBER
    );

    PROCEDURE prc_obtener_horarios_disponibles(
        p_id_medico    IN  NUMBER,
        p_fecha        IN  DATE,
        p_duracion_min IN  NUMBER DEFAULT 90,
        p_cursor       OUT SYS_REFCURSOR
    );

END PKG_CITAS;
/

CREATE OR REPLACE PACKAGE BODY SISTEMACITASMEDICAS.PKG_CITAS AS

    EXC_MEDICO_OCUPADO   EXCEPTION;
    PRAGMA EXCEPTION_INIT(EXC_MEDICO_OCUPADO, -20001);

    EXC_FUERA_DE_AGENDA  EXCEPTION;
    PRAGMA EXCEPTION_INIT(EXC_FUERA_DE_AGENDA, -20002);

    EXC_LOCK_TIMEOUT     EXCEPTION;
    PRAGMA EXCEPTION_INIT(EXC_LOCK_TIMEOUT, -30006);

    PROCEDURE prc_reservar_cita(
        p_id_paciente       IN NUMBER,
        p_id_medico         IN NUMBER,
        p_fecha_hora_inicio IN TIMESTAMP,
        p_fecha_hora_fin    IN TIMESTAMP DEFAULT NULL
    ) IS
        v_fin           TIMESTAMP(6);
        v_medico_lock   NUMBER(6);
        v_id_agenda     NUMBER(8);
        v_solapamientos NUMBER;
        v_id_cita       NUMBER(8);
    BEGIN
        v_fin := NVL(p_fecha_hora_fin, p_fecha_hora_inicio + INTERVAL '90' MINUTE);

        IF v_fin <= p_fecha_hora_inicio THEN
            RAISE_APPLICATION_ERROR(-20004, 'ERROR: La hora de fin debe ser posterior a la hora de inicio.');
        END IF;

        BEGIN
            SELECT id_medico INTO v_medico_lock
            FROM SISTEMACITASMEDICAS.tbl_medicos
            WHERE id_medico = p_id_medico
            FOR UPDATE WAIT 3;
        EXCEPTION
            WHEN NO_DATA_FOUND THEN
                RAISE_APPLICATION_ERROR(-20003, 'ERROR: El médico especificado no existe.');
        END;

        BEGIN
            SELECT id_agenda INTO v_id_agenda
            FROM SISTEMACITASMEDICAS.tbl_agendas_medicos
            WHERE id_medico = p_id_medico
              AND id_estado IN (401, 402)
              AND fecha_hora_inicio <= p_fecha_hora_inicio
              AND fecha_hora_fin    >= v_fin
            FETCH FIRST 1 ROWS ONLY;
        EXCEPTION
            WHEN NO_DATA_FOUND THEN
                RAISE EXC_FUERA_DE_AGENDA;
        END;

        SELECT COUNT(*) INTO v_solapamientos
        FROM SISTEMACITASMEDICAS.tbl_citas
        WHERE id_medico = p_id_medico
          AND id_estado NOT IN (504, 505)
          AND p_fecha_hora_inicio < fecha_hora_fin
          AND v_fin               > fecha_hora_inicio;

        IF v_solapamientos > 0 THEN
            RAISE EXC_MEDICO_OCUPADO;
        END IF;

        SELECT SISTEMACITASMEDICAS.SEQ_TBL_CITAS.NEXTVAL INTO v_id_cita FROM DUAL;

        INSERT INTO SISTEMACITASMEDICAS.tbl_citas (
            id_cita, id_paciente, id_agenda, id_estado,
            fecha_registro, id_medico, fecha_hora_inicio, fecha_hora_fin
        ) VALUES (
            v_id_cita, p_id_paciente, v_id_agenda, 501,
            SYSDATE, p_id_medico, p_fecha_hora_inicio, v_fin
        );

        COMMIT;
    EXCEPTION
        WHEN EXC_MEDICO_OCUPADO THEN
            ROLLBACK;
            RAISE_APPLICATION_ERROR(-20001, 'ERROR: El médico ya tiene una cita programada en esa franja horaria.');
        WHEN EXC_FUERA_DE_AGENDA THEN
            ROLLBACK;
            RAISE_APPLICATION_ERROR(-20002, 'ERROR: El horario solicitado está fuera de los bloques disponibles del médico.');
        WHEN EXC_LOCK_TIMEOUT THEN
            ROLLBACK;
            RAISE_APPLICATION_ERROR(-20001, 'ERROR: Otra sesión está agendando con este médico en este momento. Intente nuevamente.');
        WHEN OTHERS THEN
            ROLLBACK;
            RAISE;
    END prc_reservar_cita;

    PROCEDURE prc_cancelar_cita(
        p_id_cita IN NUMBER
    ) IS
        v_id_agenda     NUMBER(8);
        v_estado_actual NUMBER(6);
    BEGIN
        SELECT id_agenda, id_estado
        INTO v_id_agenda, v_estado_actual
        FROM SISTEMACITASMEDICAS.tbl_citas
        WHERE id_cita = p_id_cita
        FOR UPDATE WAIT 3;

        IF v_estado_actual = 504 THEN
            RAISE_APPLICATION_ERROR(-20005, 'ERROR: La cita ' || p_id_cita || ' ya se encuentra cancelada.');
        ELSIF v_estado_actual = 503 THEN
            RAISE_APPLICATION_ERROR(-20006, 'ERROR: No se puede cancelar una cita que ya fue atendida.');
        END IF;

        UPDATE SISTEMACITASMEDICAS.tbl_citas
        SET id_estado = 504
        WHERE id_cita = p_id_cita;

        IF v_id_agenda IS NOT NULL THEN
            UPDATE SISTEMACITASMEDICAS.tbl_agendas_medicos
            SET id_estado = 401
            WHERE id_agenda = v_id_agenda
              AND id_estado = 402;
        END IF;

        COMMIT;
    EXCEPTION
        WHEN NO_DATA_FOUND THEN
            ROLLBACK;
            RAISE_APPLICATION_ERROR(-20007, 'ERROR: No existe la cita ' || p_id_cita || '.');
        WHEN OTHERS THEN
            ROLLBACK;
            RAISE;
    END prc_cancelar_cita;

    PROCEDURE prc_confirmar_cita(
        p_id_cita IN NUMBER
    ) IS
        v_estado_actual NUMBER(6);
    BEGIN
        SELECT id_estado INTO v_estado_actual
        FROM SISTEMACITASMEDICAS.tbl_citas
        WHERE id_cita = p_id_cita
        FOR UPDATE WAIT 3;

        IF v_estado_actual <> 501 THEN
            RAISE_APPLICATION_ERROR(-20043, 'ERROR: Solo se pueden confirmar citas en estado Programada.');
        END IF;

        UPDATE SISTEMACITASMEDICAS.tbl_citas
        SET id_estado = 502
        WHERE id_cita = p_id_cita;

        COMMIT;
    EXCEPTION
        WHEN NO_DATA_FOUND THEN
            ROLLBACK;
            RAISE_APPLICATION_ERROR(-20007, 'ERROR: No existe la cita ' || p_id_cita || '.');
        WHEN OTHERS THEN
            ROLLBACK;
            RAISE;
    END prc_confirmar_cita;

    PROCEDURE prc_marcar_no_asistio(
        p_id_cita IN NUMBER
    ) IS
        v_id_agenda     NUMBER(8);
        v_estado_actual NUMBER(6);
    BEGIN
        SELECT id_agenda, id_estado
        INTO v_id_agenda, v_estado_actual
        FROM SISTEMACITASMEDICAS.tbl_citas
        WHERE id_cita = p_id_cita
        FOR UPDATE WAIT 3;

        IF v_estado_actual NOT IN (501, 502) THEN
            RAISE_APPLICATION_ERROR(-20044, 'ERROR: Solo se puede marcar inasistencia sobre citas Programadas o Confirmadas.');
        END IF;

        UPDATE SISTEMACITASMEDICAS.tbl_citas
        SET id_estado = 505
        WHERE id_cita = p_id_cita;

        IF v_id_agenda IS NOT NULL THEN
            UPDATE SISTEMACITASMEDICAS.tbl_agendas_medicos
            SET id_estado = 401
            WHERE id_agenda = v_id_agenda
              AND id_estado = 402;
        END IF;

        COMMIT;
    EXCEPTION
        WHEN NO_DATA_FOUND THEN
            ROLLBACK;
            RAISE_APPLICATION_ERROR(-20007, 'ERROR: No existe la cita ' || p_id_cita || '.');
        WHEN OTHERS THEN
            ROLLBACK;
            RAISE;
    END prc_marcar_no_asistio;

    PROCEDURE prc_cancelacion_masiva(
        p_id_medico IN NUMBER,
        p_fecha     IN DATE
    ) IS
        TYPE t_ids IS TABLE OF NUMBER;
        v_citas   t_ids;
        v_agendas t_ids;
        v_log_id  NUMBER;
    BEGIN
        SELECT id_cita
        BULK COLLECT INTO v_citas
        FROM SISTEMACITASMEDICAS.tbl_citas
        WHERE id_medico = p_id_medico
          AND fecha_hora_inicio >= TRUNC(p_fecha)
          AND fecha_hora_inicio <  TRUNC(p_fecha) + 1
          AND id_estado IN (501, 502);

        SELECT id_agenda
        BULK COLLECT INTO v_agendas
        FROM SISTEMACITASMEDICAS.tbl_agendas_medicos
        WHERE id_medico = p_id_medico
          AND fecha_hora_inicio >= TRUNC(p_fecha)
          AND fecha_hora_inicio <  TRUNC(p_fecha) + 1
          AND id_estado IN (401, 402);

        IF v_citas.COUNT > 0 THEN
            FORALL i IN 1..v_citas.COUNT
                UPDATE SISTEMACITASMEDICAS.tbl_citas
                SET id_estado = 504
                WHERE id_cita = v_citas(i);

            FOR i IN 1..v_citas.COUNT LOOP
                SELECT SISTEMACITASMEDICAS.SEQ_LOG_AUDITORIA.NEXTVAL INTO v_log_id FROM DUAL;
                INSERT INTO SISTEMACITASMEDICAS.log_auditoria (
                    id_log, usuario_oracle, accion, tabla_afectada, detalles, fecha_hora
                ) VALUES (
                    v_log_id,
                    NVL(SYS_CONTEXT('USERENV', 'CLIENT_IDENTIFIER'), USER),
                    'CANCELACION MASIVA',
                    'TBL_CITAS',
                    'Cita ' || v_citas(i) || ' cancelada masivamente por ausencia del médico ' || p_id_medico,
                    SYSTIMESTAMP
                );
            END LOOP;
        END IF;

        IF v_agendas.COUNT > 0 THEN
            FORALL i IN 1..v_agendas.COUNT
                UPDATE SISTEMACITASMEDICAS.tbl_agendas_medicos
                SET id_estado = 403
                WHERE id_agenda = v_agendas(i);
        END IF;

        COMMIT;
    EXCEPTION
        WHEN OTHERS THEN
            ROLLBACK;
            RAISE;
    END prc_cancelacion_masiva;

    PROCEDURE prc_crear_bloque_agenda(
        p_id_medico         IN  NUMBER,
        p_fecha_hora_inicio IN  TIMESTAMP,
        p_fecha_hora_fin    IN  TIMESTAMP,
        p_id_agenda         OUT NUMBER
    ) IS
        v_cnt NUMBER;
    BEGIN
        IF p_fecha_hora_inicio IS NULL OR p_fecha_hora_fin IS NULL OR p_fecha_hora_fin <= p_fecha_hora_inicio THEN
            RAISE_APPLICATION_ERROR(-20004, 'ERROR: La hora de fin del bloque debe ser posterior a la hora de inicio.');
        END IF;

        IF p_fecha_hora_fin < p_fecha_hora_inicio + INTERVAL '90' MINUTE THEN
            RAISE_APPLICATION_ERROR(-20008, 'ERROR: Un bloque de atención debe durar al menos 90 minutos (1 hora y 30 minutos) para completar una cita.');
        END IF;

        SELECT COUNT(*) INTO v_cnt FROM SISTEMACITASMEDICAS.tbl_medicos WHERE id_medico = p_id_medico;
        IF v_cnt = 0 THEN
            RAISE_APPLICATION_ERROR(-20003, 'ERROR: El médico especificado no existe.');
        END IF;

        SELECT COUNT(*) INTO v_cnt
        FROM SISTEMACITASMEDICAS.tbl_agendas_medicos
        WHERE id_medico = p_id_medico
          AND id_estado IN (401, 402)
          AND p_fecha_hora_inicio < fecha_hora_fin
          AND p_fecha_hora_fin    > fecha_hora_inicio;

        IF v_cnt > 0 THEN
            RAISE_APPLICATION_ERROR(-20041, 'ERROR: El bloque se solapa con otro bloque de agenda activo del médico.');
        END IF;

        SELECT SISTEMACITASMEDICAS.SEQ_TBL_AGENDAS_MEDICOS.NEXTVAL INTO p_id_agenda FROM DUAL;

        INSERT INTO SISTEMACITASMEDICAS.tbl_agendas_medicos (
            id_agenda, id_medico, id_estado, fecha_hora_inicio, fecha_hora_fin
        ) VALUES (
            p_id_agenda, p_id_medico, 401, p_fecha_hora_inicio, p_fecha_hora_fin
        );

        COMMIT;
    EXCEPTION
        WHEN OTHERS THEN
            ROLLBACK;
            RAISE;
    END prc_crear_bloque_agenda;

    PROCEDURE prc_cancelar_bloque_agenda(
        p_id_agenda IN NUMBER,
        p_id_medico IN NUMBER DEFAULT NULL
    ) IS
        v_medico_bloque NUMBER;
        v_estado_bloque NUMBER;
        v_citas_activas NUMBER;
    BEGIN
        BEGIN
            SELECT id_medico, id_estado
            INTO v_medico_bloque, v_estado_bloque
            FROM SISTEMACITASMEDICAS.tbl_agendas_medicos
            WHERE id_agenda = p_id_agenda
            FOR UPDATE WAIT 3;
        EXCEPTION
            WHEN NO_DATA_FOUND THEN
                RAISE_APPLICATION_ERROR(-20009, 'ERROR: No existe el bloque de agenda ' || p_id_agenda || '.');
        END;

        IF p_id_medico IS NOT NULL AND v_medico_bloque <> p_id_medico THEN
            RAISE_APPLICATION_ERROR(-20037, 'ERROR: No tiene permisos para cancelar bloques de otro médico.');
        END IF;

        IF v_estado_bloque NOT IN (401, 402) THEN
            RAISE_APPLICATION_ERROR(-20042, 'ERROR: El bloque de agenda ya no está activo.');
        END IF;

        SELECT COUNT(*) INTO v_citas_activas
        FROM SISTEMACITASMEDICAS.tbl_citas
        WHERE id_agenda = p_id_agenda
          AND id_estado IN (501, 502);

        IF v_citas_activas > 0 THEN
            RAISE_APPLICATION_ERROR(-20042, 'ERROR: El bloque tiene ' || v_citas_activas || ' cita(s) activa(s). Cancele las citas primero o use cancelación masiva.');
        END IF;

        UPDATE SISTEMACITASMEDICAS.tbl_agendas_medicos
        SET id_estado = 403
        WHERE id_agenda = p_id_agenda;

        COMMIT;
    EXCEPTION
        WHEN OTHERS THEN
            ROLLBACK;
            RAISE;
    END prc_cancelar_bloque_agenda;

    PROCEDURE prc_calcular_cupos_bloque(
        p_id_agenda         IN  NUMBER,
        p_duracion_min      IN  NUMBER DEFAULT 90,
        p_total_cupos       OUT NUMBER,
        p_cupos_disponibles OUT NUMBER
    ) IS
        v_id_medico       NUMBER(6);
        v_estado          NUMBER(6);
        v_inicio          TIMESTAMP(6);
        v_fin             TIMESTAMP(6);
        v_intervalo       INTERVAL DAY TO SECOND;
        v_minutos_totales NUMBER;
        v_slot_ini        TIMESTAMP(6);
        v_slot_fin        TIMESTAMP(6);
        v_ocupado         NUMBER;
    BEGIN
        IF p_duracion_min <= 0 THEN
            RAISE_APPLICATION_ERROR(-20008, 'ERROR: La duración de la cita debe ser mayor a 0 minutos.');
        END IF;

        SELECT id_medico, id_estado, fecha_hora_inicio, fecha_hora_fin
        INTO v_id_medico, v_estado, v_inicio, v_fin
        FROM SISTEMACITASMEDICAS.tbl_agendas_medicos
        WHERE id_agenda = p_id_agenda;

        IF v_estado NOT IN (401, 402) THEN
            p_total_cupos       := 0;
            p_cupos_disponibles := 0;
            RETURN;
        END IF;

        v_intervalo := v_fin - v_inicio;
        v_minutos_totales :=
            EXTRACT(DAY    FROM v_intervalo) * 1440 +
            EXTRACT(HOUR   FROM v_intervalo) * 60 +
            EXTRACT(MINUTE FROM v_intervalo);

        p_total_cupos       := TRUNC(v_minutos_totales / p_duracion_min);
        p_cupos_disponibles := 0;

        v_slot_ini := v_inicio;
        WHILE v_slot_ini + NUMTODSINTERVAL(p_duracion_min, 'MINUTE') <= v_fin LOOP
            v_slot_fin := v_slot_ini + NUMTODSINTERVAL(p_duracion_min, 'MINUTE');

            SELECT COUNT(*) INTO v_ocupado
            FROM SISTEMACITASMEDICAS.tbl_citas
            WHERE id_medico = v_id_medico
              AND id_estado NOT IN (504, 505)
              AND v_slot_ini < fecha_hora_fin
              AND v_slot_fin > fecha_hora_inicio;

            IF v_ocupado = 0 THEN
                p_cupos_disponibles := p_cupos_disponibles + 1;
            END IF;

            v_slot_ini := v_slot_fin;
        END LOOP;
    EXCEPTION
        WHEN NO_DATA_FOUND THEN
            RAISE_APPLICATION_ERROR(-20009, 'ERROR: No existe el bloque de agenda ' || p_id_agenda || '.');
    END prc_calcular_cupos_bloque;

    PROCEDURE prc_obtener_horarios_disponibles(
        p_id_medico    IN  NUMBER,
        p_fecha        IN  DATE,
        p_duracion_min IN  NUMBER DEFAULT 90,
        p_cursor       OUT SYS_REFCURSOR
    ) IS
    BEGIN
        IF p_duracion_min <= 0 THEN
            RAISE_APPLICATION_ERROR(-20008, 'ERROR: La duración de la cita debe ser mayor a 0 minutos.');
        END IF;

        OPEN p_cursor FOR
            WITH bloques AS (
                SELECT id_agenda, id_medico, fecha_hora_inicio, fecha_hora_fin
                FROM SISTEMACITASMEDICAS.tbl_agendas_medicos
                WHERE id_medico = p_id_medico
                  AND fecha_hora_inicio >= TRUNC(p_fecha)
                  AND fecha_hora_inicio <  TRUNC(p_fecha) + 1
                  AND id_estado IN (401, 402)
            ),
            franjas (id_agenda, id_medico, slot_inicio, slot_fin, limite_fin) AS (
                SELECT
                    b.id_agenda,
                    b.id_medico,
                    b.fecha_hora_inicio,
                    CAST(b.fecha_hora_inicio + NUMTODSINTERVAL(p_duracion_min, 'MINUTE') AS TIMESTAMP(6)),
                    b.fecha_hora_fin
                FROM bloques b
                WHERE b.fecha_hora_inicio + NUMTODSINTERVAL(p_duracion_min, 'MINUTE') <= b.fecha_hora_fin
                UNION ALL
                SELECT
                    f.id_agenda,
                    f.id_medico,
                    f.slot_fin,
                    CAST(f.slot_fin + NUMTODSINTERVAL(p_duracion_min, 'MINUTE') AS TIMESTAMP(6)),
                    f.limite_fin
                FROM franjas f
                WHERE f.slot_fin + NUMTODSINTERVAL(p_duracion_min, 'MINUTE') <= f.limite_fin
            )
            SELECT
                f.id_agenda,
                TO_CHAR(f.slot_inicio, 'YYYY-MM-DD"T"HH24:MI:SS') AS fecha_hora_inicio,
                TO_CHAR(f.slot_fin, 'YYYY-MM-DD"T"HH24:MI:SS')    AS fecha_hora_fin,
                TO_CHAR(f.slot_inicio, 'HH24:MI') || ' - ' || TO_CHAR(f.slot_fin, 'HH24:MI') AS etiqueta_desplegable
            FROM franjas f
            WHERE NOT EXISTS (
                SELECT 1
                FROM SISTEMACITASMEDICAS.tbl_citas c
                WHERE c.id_medico = f.id_medico
                  AND c.id_estado NOT IN (504, 505)
                  AND f.slot_inicio < c.fecha_hora_fin
                  AND f.slot_fin    > c.fecha_hora_inicio
            )
            ORDER BY f.slot_inicio;
    END prc_obtener_horarios_disponibles;

END PKG_CITAS;
/
```

---

## 3. PKG_HISTORIA
*Fuente activa:* `citas-backend/database/10_optimizacion_consultas_y_puente.sql` (líneas 202–360)

```sql
CREATE OR REPLACE PACKAGE SISTEMACITASMEDICAS.PKG_HISTORIA AS

    PROCEDURE prc_registrar_consulta(
        p_id_cita     IN  NUMBER,
        p_id_medico   IN  NUMBER DEFAULT NULL,
        p_diagnostico IN  VARCHAR2,
        p_notas       IN  VARCHAR2,
        p_id_historia OUT NUMBER
    );

    PROCEDURE prc_actualizar_historia(
        p_id_historia IN NUMBER,
        p_id_medico   IN NUMBER DEFAULT NULL,
        p_diagnostico IN VARCHAR2,
        p_notas       IN VARCHAR2
    );

    PROCEDURE prc_emitir_incapacidad(
        p_id_historia    IN  NUMBER,
        p_id_medico      IN  NUMBER DEFAULT NULL,
        p_fecha_inicio   IN  DATE,
        p_fecha_fin      IN  DATE,
        p_motivo         IN  VARCHAR2,
        p_id_incapacidad OUT NUMBER
    );

END PKG_HISTORIA;
/

CREATE OR REPLACE PACKAGE BODY SISTEMACITASMEDICAS.PKG_HISTORIA AS

    PROCEDURE prc_registrar_consulta(
        p_id_cita     IN  NUMBER,
        p_id_medico   IN  NUMBER DEFAULT NULL,
        p_diagnostico IN  VARCHAR2,
        p_notas       IN  VARCHAR2,
        p_id_historia OUT NUMBER
    ) IS
        v_id_historia NUMBER;
        v_medico_cita NUMBER;
    BEGIN
        IF p_id_medico IS NOT NULL THEN
            BEGIN
                SELECT id_medico INTO v_medico_cita
                FROM SISTEMACITASMEDICAS.tbl_citas
                WHERE id_cita = p_id_cita;
            EXCEPTION
                WHEN NO_DATA_FOUND THEN
                    RAISE_APPLICATION_ERROR(-20035, 'ERROR: No existe la cita #' || p_id_cita || '.');
            END;

            IF v_medico_cita <> p_id_medico THEN
                RAISE_APPLICATION_ERROR(-20037, 'ERROR: Solo el médico titular puede registrar historia clínica sobre esta cita.');
            END IF;
        END IF;

        SELECT SISTEMACITASMEDICAS.SEQ_TBL_HISTORIAS_CLINICAS.NEXTVAL INTO v_id_historia FROM DUAL;

        INSERT INTO SISTEMACITASMEDICAS.tbl_historias_clinicas (
            id_historia, id_cita, diagnostico, notas_medicas, fecha_atencion
        ) VALUES (
            v_id_historia, p_id_cita, p_diagnostico, p_notas, SYSTIMESTAMP
        );

        UPDATE SISTEMACITASMEDICAS.tbl_citas
        SET id_estado = 503
        WHERE id_cita = p_id_cita;

        p_id_historia := v_id_historia;
        COMMIT;
    EXCEPTION
        WHEN OTHERS THEN
            ROLLBACK;
            RAISE;
    END prc_registrar_consulta;

    PROCEDURE prc_actualizar_historia(
        p_id_historia IN NUMBER,
        p_id_medico   IN NUMBER DEFAULT NULL,
        p_diagnostico IN VARCHAR2,
        p_notas       IN VARCHAR2
    ) IS
        v_medico_cita NUMBER;
    BEGIN
        BEGIN
            SELECT c.id_medico INTO v_medico_cita
            FROM SISTEMACITASMEDICAS.tbl_historias_clinicas h
            JOIN SISTEMACITASMEDICAS.tbl_citas c ON h.id_cita = c.id_cita
            WHERE h.id_historia = p_id_historia;
        EXCEPTION
            WHEN NO_DATA_FOUND THEN
                RAISE_APPLICATION_ERROR(-20036, 'ERROR: No existe la historia clínica #' || p_id_historia || '.');
        END;

        IF p_id_medico IS NOT NULL AND v_medico_cita <> p_id_medico THEN
            RAISE_APPLICATION_ERROR(-20037, 'ERROR: Solo el médico titular puede modificar esta historia clínica.');
        END IF;

        UPDATE SISTEMACITASMEDICAS.tbl_historias_clinicas
        SET diagnostico   = p_diagnostico,
            notas_medicas = p_notas
        WHERE id_historia = p_id_historia;

        COMMIT;
    EXCEPTION
        WHEN OTHERS THEN
            ROLLBACK;
            RAISE;
    END prc_actualizar_historia;

    PROCEDURE prc_emitir_incapacidad(
        p_id_historia    IN  NUMBER,
        p_id_medico      IN  NUMBER DEFAULT NULL,
        p_fecha_inicio   IN  DATE,
        p_fecha_fin      IN  DATE,
        p_motivo         IN  VARCHAR2,
        p_id_incapacidad OUT NUMBER
    ) IS
        v_medico_cita NUMBER;
    BEGIN
        IF p_fecha_inicio IS NULL OR p_fecha_fin IS NULL OR TRUNC(p_fecha_fin) < TRUNC(p_fecha_inicio) THEN
            RAISE_APPLICATION_ERROR(-20040, 'ERROR: La fecha de fin de incapacidad debe ser igual o posterior a la de inicio.');
        END IF;

        IF p_motivo IS NULL OR TRIM(p_motivo) IS NULL THEN
            RAISE_APPLICATION_ERROR(-20040, 'ERROR: Debe indicar el motivo de la incapacidad.');
        END IF;

        BEGIN
            SELECT c.id_medico INTO v_medico_cita
            FROM SISTEMACITASMEDICAS.tbl_historias_clinicas h
            JOIN SISTEMACITASMEDICAS.tbl_citas c ON h.id_cita = c.id_cita
            WHERE h.id_historia = p_id_historia;
        EXCEPTION
            WHEN NO_DATA_FOUND THEN
                RAISE_APPLICATION_ERROR(-20036, 'ERROR: No existe la historia clínica #' || p_id_historia || '.');
        END;

        IF p_id_medico IS NOT NULL AND v_medico_cita <> p_id_medico THEN
            RAISE_APPLICATION_ERROR(-20037, 'ERROR: Solo el médico titular puede emitir incapacidades para esta historia.');
        END IF;

        SELECT SISTEMACITASMEDICAS.SEQ_TBL_INCAPACIDADES.NEXTVAL INTO p_id_incapacidad FROM DUAL;

        INSERT INTO SISTEMACITASMEDICAS.tbl_incapacidades (
            id_incapacidad, id_historia, fecha_inicio, fecha_fin, motivo
        ) VALUES (
            p_id_incapacidad, p_id_historia, TRUNC(p_fecha_inicio), TRUNC(p_fecha_fin), TRIM(p_motivo)
        );

        COMMIT;
    EXCEPTION
        WHEN OTHERS THEN
            ROLLBACK;
            RAISE;
    END prc_emitir_incapacidad;

END PKG_HISTORIA;
/
```

---

## 4. PKG_FARMACIA
*Fuente activa:* `citas-backend/database/7_correccion_farmacia_prescripcion_auditoria_agendas.sql` (líneas 115–396)

```sql
CREATE OR REPLACE PACKAGE SISTEMACITASMEDICAS.PKG_FARMACIA AS

    -- HU05: Dispensar medicamento sobre detalle pendiente existente
    PROCEDURE prc_dispensar_medicamento(
        p_id_receta       IN NUMBER,
        p_id_medicamento  IN NUMBER,
        p_cantidad        IN NUMBER,
        p_id_farmaceutico IN NUMBER DEFAULT NULL
    );

    -- HU05: Crear cabecera de receta médica asociada a una historia clínica
    PROCEDURE prc_crear_receta(
        p_id_historia IN  NUMBER,
        p_id_medico   IN  NUMBER DEFAULT NULL,
        p_id_receta   OUT NUMBER
    );

    -- HU05: Agregar medicamento formulado a la receta (estado 701 Pendiente)
    PROCEDURE prc_agregar_detalle_receta(
        p_id_receta       IN  NUMBER,
        p_id_medicamento  IN  NUMBER,
        p_cantidad        IN  NUMBER,
        p_descripcion_uso IN  VARCHAR2 DEFAULT NULL,
        p_id_detalle      OUT NUMBER
    );

    -- Reabastecer stock de farmacia (incrementar inventario)
    PROCEDURE prc_reabastecer_stock(
        p_id_medicamento IN NUMBER,
        p_cantidad       IN NUMBER
    );

END PKG_FARMACIA;
/

CREATE OR REPLACE PACKAGE BODY SISTEMACITASMEDICAS.PKG_FARMACIA AS

    EXC_STOCK_INSUFICIENTE EXCEPTION;
    PRAGMA EXCEPTION_INIT(EXC_STOCK_INSUFICIENTE, -20003);

    PROCEDURE prc_dispensar_medicamento(
        p_id_receta       IN NUMBER,
        p_id_medicamento  IN NUMBER,
        p_cantidad        IN NUMBER,
        p_id_farmaceutico IN NUMBER DEFAULT NULL
    ) IS
        v_estado_receta      NUMBER;
        v_id_detalle         NUMBER;
        v_estado_detalle     NUMBER;
        v_cantidad_pendiente NUMBER;
        v_nueva_pendiente    NUMBER;
        v_stock_actual       NUMBER;
        v_pendientes_receta  NUMBER;
    BEGIN
        IF p_cantidad IS NULL OR p_cantidad <= 0 THEN
            RAISE_APPLICATION_ERROR(-20031, 'ERROR: La cantidad a dispensar debe ser mayor a cero.');
        END IF;

        -- 1. Bloquear y validar cabecera de receta
        BEGIN
            SELECT id_estado INTO v_estado_receta
            FROM SISTEMACITASMEDICAS.tbl_recetas_medicas
            WHERE id_receta = p_id_receta
            FOR UPDATE WAIT 3;
        EXCEPTION
            WHEN NO_DATA_FOUND THEN
                RAISE_APPLICATION_ERROR(-20032, 'ERROR: No existe la receta #' || p_id_receta || '.');
        END;

        IF v_estado_receta = 603 THEN
            RAISE_APPLICATION_ERROR(-20033, 'ERROR: La receta #' || p_id_receta || ' ya fue dispensada en su totalidad.');
        ELSIF v_estado_receta = 604 THEN
            RAISE_APPLICATION_ERROR(-20033, 'ERROR: La receta #' || p_id_receta || ' se encuentra anulada.');
        END IF;

        -- 2. Bloquear y validar el detalle específico de ese medicamento en la receta
        BEGIN
            SELECT id_detalle, id_estado, cantidad_pendiente
            INTO v_id_detalle, v_estado_detalle, v_cantidad_pendiente
            FROM SISTEMACITASMEDICAS.tbl_detalles_recetas
            WHERE id_receta = p_id_receta
              AND id_medicamento = p_id_medicamento
            FOR UPDATE WAIT 3;
        EXCEPTION
            WHEN NO_DATA_FOUND THEN
                RAISE_APPLICATION_ERROR(-20034, 'ERROR: El medicamento especificado no hace parte de la receta #' || p_id_receta || '.');
        END;

        IF v_estado_detalle = 704 THEN
            RAISE_APPLICATION_ERROR(-20033, 'ERROR: El ítem de receta se encuentra anulado.');
        END IF;

        IF v_cantidad_pendiente <= 0 OR v_estado_detalle = 703 THEN
            RAISE_APPLICATION_ERROR(-20035, 'ERROR: Este medicamento ya fue dispensado completamente en la receta.');
        END IF;

        IF p_cantidad > v_cantidad_pendiente THEN
            RAISE_APPLICATION_ERROR(-20035, 'ERROR: La cantidad solicitada (' || p_cantidad || ') supera la cantidad pendiente (' || v_cantidad_pendiente || ').');
        END IF;

        -- 3. Bloqueo pesimista del inventario y validación de stock
        BEGIN
            SELECT stock_disponible INTO v_stock_actual
            FROM SISTEMACITASMEDICAS.tbl_stock_farmacia
            WHERE id_medicamento = p_id_medicamento
            FOR UPDATE WAIT 3;
        EXCEPTION
            WHEN NO_DATA_FOUND THEN
                RAISE_APPLICATION_ERROR(-20038, 'ERROR: No existe registro de inventario para el medicamento.');
        END;

        IF v_stock_actual < p_cantidad THEN
            RAISE EXC_STOCK_INSUFICIENTE;
        END IF;

        -- 4. Descontar inventario (dispara TRG_ALERTA_STOCK si cae bajo mínimo)
        UPDATE SISTEMACITASMEDICAS.tbl_stock_farmacia
        SET stock_disponible = stock_disponible - p_cantidad
        WHERE id_medicamento = p_id_medicamento;

        -- 5. Actualizar detalle existente (702 Parcial o 703 Dispensado)
        v_nueva_pendiente := v_cantidad_pendiente - p_cantidad;

        UPDATE SISTEMACITASMEDICAS.tbl_detalles_recetas
        SET cantidad_pendiente = v_nueva_pendiente,
            id_farmaceutico    = NVL(p_id_farmaceutico, id_farmaceutico),
            id_estado          = CASE WHEN v_nueva_pendiente = 0 THEN 703 ELSE 702 END
        WHERE id_detalle = v_id_detalle;

        -- 6. Recalcular estado global de la receta (602 Parcial o 603 Dispensada)
        SELECT COUNT(*) INTO v_pendientes_receta
        FROM SISTEMACITASMEDICAS.tbl_detalles_recetas
        WHERE id_receta = p_id_receta
          AND id_estado IN (701, 702);

        UPDATE SISTEMACITASMEDICAS.tbl_recetas_medicas
        SET id_estado = CASE WHEN v_pendientes_receta = 0 THEN 603 ELSE 602 END
        WHERE id_receta = p_id_receta;

        COMMIT;
    EXCEPTION
        WHEN EXC_STOCK_INSUFICIENTE THEN
            ROLLBACK;
            RAISE_APPLICATION_ERROR(-20003, 'ERROR: No hay stock suficiente para dispensar la cantidad solicitada.');
        WHEN OTHERS THEN
            ROLLBACK;
            RAISE;
    END prc_dispensar_medicamento;

    PROCEDURE prc_crear_receta(
        p_id_historia IN  NUMBER,
        p_id_medico   IN  NUMBER DEFAULT NULL,
        p_id_receta   OUT NUMBER
    ) IS
        v_medico_cita NUMBER;
    BEGIN
        BEGIN
            SELECT c.id_medico INTO v_medico_cita
            FROM SISTEMACITASMEDICAS.tbl_historias_clinicas h
            JOIN SISTEMACITASMEDICAS.tbl_citas c ON h.id_cita = c.id_cita
            WHERE h.id_historia = p_id_historia;
        EXCEPTION
            WHEN NO_DATA_FOUND THEN
                RAISE_APPLICATION_ERROR(-20036, 'ERROR: No existe la historia clínica #' || p_id_historia || '.');
        END;

        IF p_id_medico IS NOT NULL AND v_medico_cita <> p_id_medico THEN
            RAISE_APPLICATION_ERROR(-20037, 'ERROR: Solo el médico titular de la consulta puede emitir recetas para esta historia.');
        END IF;

        SELECT SISTEMACITASMEDICAS.SEQ_TBL_RECETAS_MEDICAS.NEXTVAL INTO p_id_receta FROM DUAL;

        INSERT INTO SISTEMACITASMEDICAS.tbl_recetas_medicas (
            id_receta, id_historia, id_estado, fecha_emision
        ) VALUES (
            p_id_receta, p_id_historia, 601, SYSDATE
        );

        COMMIT;
    EXCEPTION
        WHEN OTHERS THEN
            ROLLBACK;
            RAISE;
    END prc_crear_receta;

    PROCEDURE prc_agregar_detalle_receta(
        p_id_receta       IN  NUMBER,
        p_id_medicamento  IN  NUMBER,
        p_cantidad        IN  NUMBER,
        p_descripcion_uso IN  VARCHAR2 DEFAULT NULL,
        p_id_detalle      OUT NUMBER
    ) IS
        v_estado_receta NUMBER;
        v_cnt           NUMBER;
    BEGIN
        IF p_cantidad IS NULL OR p_cantidad <= 0 THEN
            RAISE_APPLICATION_ERROR(-20031, 'ERROR: La cantidad formulada debe ser mayor a cero.');
        END IF;

        BEGIN
            SELECT id_estado INTO v_estado_receta
            FROM SISTEMACITASMEDICAS.tbl_recetas_medicas
            WHERE id_receta = p_id_receta;
        EXCEPTION
            WHEN NO_DATA_FOUND THEN
                RAISE_APPLICATION_ERROR(-20032, 'ERROR: No existe la receta #' || p_id_receta || '.');
        END;

        IF v_estado_receta NOT IN (601, 602) THEN
            RAISE_APPLICATION_ERROR(-20033, 'ERROR: No se pueden agregar medicamentos a una receta ya dispensada o anulada.');
        END IF;

        SELECT COUNT(*) INTO v_cnt
        FROM SISTEMACITASMEDICAS.tbl_medicamentos
        WHERE id_medicamento = p_id_medicamento;
        IF v_cnt = 0 THEN
            RAISE_APPLICATION_ERROR(-20038, 'ERROR: El medicamento especificado no existe.');
        END IF;

        SELECT COUNT(*) INTO v_cnt
        FROM SISTEMACITASMEDICAS.tbl_detalles_recetas
        WHERE id_receta = p_id_receta AND id_medicamento = p_id_medicamento;
        IF v_cnt > 0 THEN
            RAISE_APPLICATION_ERROR(-20039, 'ERROR: El medicamento ya fue agregado a esta receta.');
        END IF;

        SELECT SISTEMACITASMEDICAS.SEQ_TBL_DETALLES_RECETAS.NEXTVAL INTO p_id_detalle FROM DUAL;

        INSERT INTO SISTEMACITASMEDICAS.tbl_detalles_recetas (
            id_detalle, id_receta, id_medicamento, id_farmaceutico,
            id_estado, cantidad, cantidad_pendiente, descripcion_uso
        ) VALUES (
            p_id_detalle, p_id_receta, p_id_medicamento, NULL,
            701, p_cantidad, p_cantidad, TRIM(p_descripcion_uso)
        );

        COMMIT;
    EXCEPTION
        WHEN OTHERS THEN
            ROLLBACK;
            RAISE;
    END prc_agregar_detalle_receta;

    PROCEDURE prc_reabastecer_stock(
        p_id_medicamento IN NUMBER,
        p_cantidad       IN NUMBER
    ) IS
        v_log_id NUMBER;
    BEGIN
        IF p_cantidad IS NULL OR p_cantidad <= 0 THEN
            RAISE_APPLICATION_ERROR(-20031, 'ERROR: La cantidad a ingresar al inventario debe ser mayor a cero.');
        END IF;

        UPDATE SISTEMACITASMEDICAS.tbl_stock_farmacia
        SET stock_disponible = stock_disponible + p_cantidad
        WHERE id_medicamento = p_id_medicamento;

        IF SQL%ROWCOUNT = 0 THEN
            RAISE_APPLICATION_ERROR(-20038, 'ERROR: No existe inventario para el medicamento especificado.');
        END IF;

        SELECT SISTEMACITASMEDICAS.SEQ_LOG_AUDITORIA.NEXTVAL INTO v_log_id FROM DUAL;
        INSERT INTO SISTEMACITASMEDICAS.log_auditoria (
            id_log, usuario_oracle, accion, tabla_afectada, detalles, fecha_hora
        ) VALUES (
            v_log_id,
            NVL(SYS_CONTEXT('USERENV', 'CLIENT_IDENTIFIER'), USER),
            'REABASTECIMIENTO',
            'TBL_STOCK_FARMACIA',
            'Ingreso de ' || p_cantidad || ' unidades al medicamento ' || p_id_medicamento,
            SYSTIMESTAMP
        );

        COMMIT;
    EXCEPTION
        WHEN OTHERS THEN
            ROLLBACK;
            RAISE;
    END prc_reabastecer_stock;

END PKG_FARMACIA;
/
```

---

## 5. PKG_CONSULTAS
*Fuente activa:* `citas-backend/database/10_optimizacion_consultas_y_puente.sql` (líneas 365–577)

```sql
CREATE OR REPLACE PACKAGE SISTEMACITASMEDICAS.PKG_CONSULTAS AS

    PROCEDURE prc_listar_citas(
        p_id_estado   IN  NUMBER DEFAULT NULL,
        p_id_paciente IN  NUMBER DEFAULT NULL,
        p_id_medico   IN  NUMBER DEFAULT NULL,
        p_cursor      OUT SYS_REFCURSOR
    );

    PROCEDURE prc_listar_agendas(
        p_id_medico IN  NUMBER DEFAULT NULL,
        p_fecha     IN  DATE DEFAULT NULL,
        p_cursor    OUT SYS_REFCURSOR
    );

    PROCEDURE prc_listar_medicamentos(
        p_cursor OUT SYS_REFCURSOR
    );

    PROCEDURE prc_listar_recetas(
        p_filtro      IN  VARCHAR2 DEFAULT NULL,
        p_id_paciente IN  NUMBER DEFAULT NULL,
        p_id_medico   IN  NUMBER DEFAULT NULL,
        p_id_historia IN  NUMBER DEFAULT NULL,
        p_cursor      OUT SYS_REFCURSOR
    );

    PROCEDURE prc_listar_auditoria(
        p_accion            IN  VARCHAR2 DEFAULT NULL,
        p_tabla_afectada    IN  VARCHAR2 DEFAULT NULL,
        p_fecha_inicio      IN  DATE DEFAULT NULL,
        p_fecha_fin         IN  DATE DEFAULT NULL,
        p_solo_alerta_stock IN  NUMBER DEFAULT 0,
        p_cursor            OUT SYS_REFCURSOR
    );

END PKG_CONSULTAS;
/

CREATE OR REPLACE PACKAGE BODY SISTEMACITASMEDICAS.PKG_CONSULTAS AS

    PROCEDURE prc_listar_citas(
        p_id_estado   IN  NUMBER DEFAULT NULL,
        p_id_paciente IN  NUMBER DEFAULT NULL,
        p_id_medico   IN  NUMBER DEFAULT NULL,
        p_cursor      OUT SYS_REFCURSOR
    ) IS
    BEGIN
        OPEN p_cursor FOR
            SELECT c.ID_CITA,
                   c.ID_ESTADO,
                   p_est.VALOR AS ESTADO,
                   p.NOMBRES || ' ' || p.APELLIDOS AS NOMBRE_PACIENTE,
                   m.NOMBRES || ' ' || m.APELLIDOS AS NOMBRE_MEDICO,
                   e.NOMBRE AS ESPECIALIDAD,
                   TO_CHAR(c.FECHA_HORA_INICIO, 'YYYY-MM-DD"T"HH24:MI:SS') AS FECHA_HORA_INICIO,
                   TO_CHAR(c.FECHA_HORA_FIN, 'YYYY-MM-DD"T"HH24:MI:SS') AS FECHA_HORA_FIN,
                   c.ID_PACIENTE,
                   c.ID_MEDICO,
                   CASE
                       WHEN p_tdoc.DESCRIPCION LIKE '[%]%'
                           THEN SUBSTR(p_tdoc.DESCRIPCION, 2, INSTR(p_tdoc.DESCRIPCION, ']') - 2) || ' ' || COALESCE(u_pac.NUMERO_DOCUMENTO, u_pac.USUARIO)
                       ELSE COALESCE(u_pac.NUMERO_DOCUMENTO, u_pac.USUARIO)
                   END AS DOCUMENTO_PACIENTE
            FROM SISTEMACITASMEDICAS.TBL_CITAS c
            JOIN SISTEMACITASMEDICAS.TBL_PARAMETROS p_est ON c.ID_ESTADO = p_est.ID_PARAMETRO
            JOIN SISTEMACITASMEDICAS.TBL_PACIENTES p ON c.ID_PACIENTE = p.ID_PACIENTE
            JOIN SISTEMACITASMEDICAS.TBL_USUARIOS u_pac ON p.ID_USUARIO = u_pac.ID_USUARIO
            LEFT JOIN SISTEMACITASMEDICAS.TBL_PARAMETROS p_tdoc ON u_pac.ID_TIPO_DOCUMENTO = p_tdoc.ID_PARAMETRO
            JOIN SISTEMACITASMEDICAS.TBL_MEDICOS m ON c.ID_MEDICO = m.ID_MEDICO
            JOIN SISTEMACITASMEDICAS.TBL_ESPECIALIDADES e ON m.ID_ESPECIALIDAD = e.ID_ESPECIALIDAD
            WHERE (p_id_estado IS NULL OR c.ID_ESTADO = p_id_estado)
              AND (p_id_paciente IS NULL OR c.ID_PACIENTE = p_id_paciente)
              AND (p_id_medico IS NULL OR c.ID_MEDICO = p_id_medico)
            ORDER BY c.FECHA_HORA_INICIO DESC;
    END prc_listar_citas;

    PROCEDURE prc_listar_agendas(
        p_id_medico IN  NUMBER DEFAULT NULL,
        p_fecha     IN  DATE DEFAULT NULL,
        p_cursor    OUT SYS_REFCURSOR
    ) IS
    BEGIN
        OPEN p_cursor FOR
            SELECT a.ID_AGENDA,
                   a.ID_MEDICO,
                   m.NOMBRES || ' ' || m.APELLIDOS AS NOMBRE_MEDICO,
                   e.NOMBRE AS ESPECIALIDAD,
                   a.ID_ESTADO,
                   p_est.VALOR AS ESTADO,
                   TO_CHAR(a.FECHA_HORA_INICIO, 'YYYY-MM-DD"T"HH24:MI:SS') AS FECHA_HORA_INICIO,
                   TO_CHAR(a.FECHA_HORA_FIN, 'YYYY-MM-DD"T"HH24:MI:SS') AS FECHA_HORA_FIN
            FROM SISTEMACITASMEDICAS.TBL_AGENDAS_MEDICOS a
            JOIN SISTEMACITASMEDICAS.TBL_MEDICOS m ON a.ID_MEDICO = m.ID_MEDICO
            JOIN SISTEMACITASMEDICAS.TBL_ESPECIALIDADES e ON m.ID_ESPECIALIDAD = e.ID_ESPECIALIDAD
            JOIN SISTEMACITASMEDICAS.TBL_PARAMETROS p_est ON a.ID_ESTADO = p_est.ID_PARAMETRO
            WHERE (p_id_medico IS NULL OR a.ID_MEDICO = p_id_medico)
              AND (p_fecha IS NULL OR (a.FECHA_HORA_INICIO >= TRUNC(p_fecha) AND a.FECHA_HORA_INICIO < TRUNC(p_fecha) + 1))
            ORDER BY a.FECHA_HORA_INICIO DESC
            FETCH FIRST 200 ROWS ONLY;
    END prc_listar_agendas;

    PROCEDURE prc_listar_medicamentos(
        p_cursor OUT SYS_REFCURSOR
    ) IS
    BEGIN
        OPEN p_cursor FOR
            SELECT m.ID_MEDICAMENTO,
                   m.ID_TIPO_MEDICAMENTO,
                   tm.VALOR AS CATEGORIA,
                   m.NOMBRE,
                   m.DESCRIPCION,
                   m.PRESENTACION,
                   NVL(s.STOCK_DISPONIBLE, 0) AS STOCK_DISPONIBLE,
                   NVL(s.STOCK_MINIMO, 0) AS STOCK_MINIMO
            FROM SISTEMACITASMEDICAS.TBL_MEDICAMENTOS m
            JOIN SISTEMACITASMEDICAS.TBL_TIPOS_MEDICAMENTOS tm ON m.ID_TIPO_MEDICAMENTO = tm.ID_TIPO_MEDICAMENTO
            LEFT JOIN SISTEMACITASMEDICAS.TBL_STOCK_FARMACIA s ON m.ID_MEDICAMENTO = s.ID_MEDICAMENTO
            ORDER BY m.NOMBRE;
    END prc_listar_medicamentos;

    PROCEDURE prc_listar_recetas(
        p_filtro      IN  VARCHAR2 DEFAULT NULL,
        p_id_paciente IN  NUMBER DEFAULT NULL,
        p_id_medico   IN  NUMBER DEFAULT NULL,
        p_id_historia IN  NUMBER DEFAULT NULL,
        p_cursor      OUT SYS_REFCURSOR
    ) IS
        v_filtro VARCHAR2(30) := UPPER(NVL(TRIM(p_filtro), ''));
    BEGIN
        OPEN p_cursor FOR
            SELECT r.ID_RECETA,
                   r.ID_HISTORIA,
                   h.ID_CITA,
                   TO_CHAR(r.FECHA_EMISION, 'YYYY-MM-DD') AS FECHA_EMISION,
                   r.ID_ESTADO AS ID_ESTADO_RECETA,
                   p_est.VALOR AS ESTADO_RECETA,
                   p.NOMBRES || ' ' || p.APELLIDOS AS NOMBRE_PACIENTE,
                   m.NOMBRES || ' ' || m.APELLIDOS AS NOMBRE_MEDICO,
                   d.ID_DETALLE,
                   d.ID_MEDICAMENTO,
                   med.NOMBRE AS NOMBRE_MEDICAMENTO,
                   d.CANTIDAD AS CANTIDAD_RECETADA,
                   d.CANTIDAD_PENDIENTE,
                   d.DESCRIPCION_USO,
                   p_det.VALOR AS ESTADO_DETALLE,
                   NVL(stk.STOCK_DISPONIBLE, 0) AS STOCK_DISPONIBLE
            FROM SISTEMACITASMEDICAS.TBL_RECETAS_MEDICAS r
            JOIN SISTEMACITASMEDICAS.TBL_PARAMETROS p_est ON r.ID_ESTADO = p_est.ID_PARAMETRO
            JOIN SISTEMACITASMEDICAS.TBL_HISTORIAS_CLINICAS h ON r.ID_HISTORIA = h.ID_HISTORIA
            JOIN SISTEMACITASMEDICAS.TBL_CITAS c ON h.ID_CITA = c.ID_CITA
            JOIN SISTEMACITASMEDICAS.TBL_PACIENTES p ON c.ID_PACIENTE = p.ID_PACIENTE
            JOIN SISTEMACITASMEDICAS.TBL_MEDICOS m ON c.ID_MEDICO = m.ID_MEDICO
            LEFT JOIN SISTEMACITASMEDICAS.TBL_DETALLES_RECETAS d ON r.ID_RECETA = d.ID_RECETA
            LEFT JOIN SISTEMACITASMEDICAS.TBL_MEDICAMENTOS med ON d.ID_MEDICAMENTO = med.ID_MEDICAMENTO
            LEFT JOIN SISTEMACITASMEDICAS.TBL_PARAMETROS p_det ON d.ID_ESTADO = p_det.ID_PARAMETRO
            LEFT JOIN SISTEMACITASMEDICAS.TBL_STOCK_FARMACIA stk ON d.ID_MEDICAMENTO = stk.ID_MEDICAMENTO
            WHERE (p_id_historia IS NULL OR r.ID_HISTORIA = p_id_historia)
              AND (p_id_paciente IS NULL OR c.ID_PACIENTE = p_id_paciente)
              AND (p_id_medico IS NULL OR c.ID_MEDICO = p_id_medico)
              AND (
                    v_filtro IS NULL
                    OR (v_filtro IN ('ALL', 'TODOS') AND r.ID_ESTADO IN (601, 602, 603))
                    OR (v_filtro = 'PARCIALES' AND r.ID_ESTADO = 602)
                    OR (v_filtro = 'COMPLETADAS' AND r.ID_ESTADO = 603)
                    OR (v_filtro = 'EMITIDAS' AND r.ID_ESTADO = 601)
                    OR (v_filtro = 'PENDIENTES' AND r.ID_ESTADO IN (601, 602))
                  )
            ORDER BY r.ID_RECETA DESC, d.ID_DETALLE
            FETCH FIRST 150 ROWS ONLY;
    END prc_listar_recetas;

    PROCEDURE prc_listar_auditoria(
        p_accion            IN  VARCHAR2 DEFAULT NULL,
        p_tabla_afectada    IN  VARCHAR2 DEFAULT NULL,
        p_fecha_inicio      IN  DATE DEFAULT NULL,
        p_fecha_fin         IN  DATE DEFAULT NULL,
        p_solo_alerta_stock IN  NUMBER DEFAULT 0,
        p_cursor            OUT SYS_REFCURSOR
    ) IS
    BEGIN
        IF NVL(p_solo_alerta_stock, 0) = 1 THEN
            OPEN p_cursor FOR
                SELECT ID_LOG,
                       USUARIO_ORACLE,
                       ACCION,
                       TABLA_AFECTADA,
                       DETALLES,
                       TO_CHAR(FECHA_HORA, 'YYYY-MM-DD"T"HH24:MI:SS') AS FECHA_HORA
                FROM SISTEMACITASMEDICAS.LOG_AUDITORIA
                WHERE ACCION = 'ALERTA STOCK'
                ORDER BY ID_LOG DESC
                FETCH FIRST 100 ROWS ONLY;
        ELSE
            OPEN p_cursor FOR
                SELECT ID_LOG,
                       USUARIO_ORACLE,
                       ACCION,
                       TABLA_AFECTADA,
                       DETALLES,
                       TO_CHAR(FECHA_HORA, 'YYYY-MM-DD"T"HH24:MI:SS') AS FECHA_HORA
                FROM SISTEMACITASMEDICAS.LOG_AUDITORIA
                WHERE (p_accion IS NULL OR UPPER(ACCION) = UPPER(TRIM(p_accion)))
                  AND (p_tabla_afectada IS NULL OR UPPER(TABLA_AFECTADA) = UPPER(TRIM(p_tabla_afectada)))
                  AND (p_fecha_inicio IS NULL OR FECHA_HORA >= CAST(TRUNC(p_fecha_inicio) AS TIMESTAMP))
                  AND (p_fecha_fin IS NULL OR FECHA_HORA < CAST(TRUNC(p_fecha_fin) + 1 AS TIMESTAMP))
                ORDER BY ID_LOG DESC
                FETCH FIRST 200 ROWS ONLY;
        END IF;
    END prc_listar_auditoria;

END PKG_CONSULTAS;
/
```

---

## 6. PKG_NOTIFICACIONES
*Fuente activa:* `citas-backend/database/10_optimizacion_consultas_y_puente.sql` (líneas 13–197)

```sql
CREATE OR REPLACE PACKAGE SISTEMACITASMEDICAS.PKG_NOTIFICACIONES AS

    FUNCTION fn_contar_stock_critico RETURN NUMBER;

    PROCEDURE prc_obtener_notificaciones(
        p_id_entidad         IN  NUMBER,
        p_id_perfil          IN  NUMBER,
        p_stock_critico      OUT NUMBER,
        p_recetas_pendientes OUT NUMBER,
        p_cursor             OUT SYS_REFCURSOR
    );

END PKG_NOTIFICACIONES;
/

CREATE OR REPLACE PACKAGE BODY SISTEMACITASMEDICAS.PKG_NOTIFICACIONES AS

    FUNCTION fn_contar_stock_critico RETURN NUMBER IS
        v_total NUMBER := 0;
    BEGIN
        SELECT COUNT(*)
        INTO v_total
        FROM SISTEMACITASMEDICAS.TBL_STOCK_FARMACIA
        WHERE STOCK_DISPONIBLE < STOCK_MINIMO;
        RETURN v_total;
    END fn_contar_stock_critico;

    PROCEDURE prc_obtener_notificaciones(
        p_id_entidad         IN  NUMBER,
        p_id_perfil          IN  NUMBER,
        p_stock_critico      OUT NUMBER,
        p_recetas_pendientes OUT NUMBER,
        p_cursor             OUT SYS_REFCURSOR
    ) IS
    BEGIN
        IF p_id_entidad IN (103, 104) THEN
            p_stock_critico := fn_contar_stock_critico;

            SELECT COUNT(*)
            INTO p_recetas_pendientes
            FROM SISTEMACITASMEDICAS.TBL_RECETAS_MEDICAS
            WHERE ID_ESTADO IN (601, 602);
        ELSE
            p_stock_critico := 0;
            p_recetas_pendientes := 0;
        END IF;

        IF p_id_entidad = 104 THEN
            OPEN p_cursor FOR
                SELECT ID_REF, TIPO, SEVERIDAD, TITULO, MENSAJE, RUTA_DESTINO, FECHA_HORA
                FROM (
                    SELECT s.ID_MEDICAMENTO AS ID_REF,
                           'STOCK_CRITICO' AS TIPO,
                           'danger' AS SEVERIDAD,
                           'Stock crítico: ' || med.NOMBRE AS TITULO,
                           'Quedan ' || s.STOCK_DISPONIBLE || ' uds (mínimo requerido: ' || s.STOCK_MINIMO || ').' AS MENSAJE,
                           '/farmacia' AS RUTA_DESTINO,
                           TO_CHAR(SYSTIMESTAMP, 'YYYY-MM-DD"T"HH24:MI:SS') AS FECHA_HORA,
                           1 AS ORDEN
                    FROM SISTEMACITASMEDICAS.TBL_STOCK_FARMACIA s
                    JOIN SISTEMACITASMEDICAS.TBL_MEDICAMENTOS med ON s.ID_MEDICAMENTO = med.ID_MEDICAMENTO
                    WHERE s.STOCK_DISPONIBLE < s.STOCK_MINIMO
                    UNION ALL
                    SELECT l.ID_LOG AS ID_REF,
                           'AUDITORIA_CRITICA' AS TIPO,
                           'warning' AS SEVERIDAD,
                           l.ACCION || ' en ' || l.TABLA_AFECTADA AS TITULO,
                           SUBSTR(l.DETALLES, 1, 140) AS MENSAJE,
                           '/auditoria' AS RUTA_DESTINO,
                           TO_CHAR(l.FECHA_HORA, 'YYYY-MM-DD"T"HH24:MI:SS') AS FECHA_HORA,
                           2 AS ORDEN
                    FROM SISTEMACITASMEDICAS.LOG_AUDITORIA l
                    WHERE l.ACCION IN ('DELETE', 'ALERTA STOCK')
                      AND ROWNUM <= 5
                )
                ORDER BY ORDEN ASC, FECHA_HORA DESC
                FETCH FIRST 12 ROWS ONLY;

        ELSIF p_id_entidad = 103 THEN
            OPEN p_cursor FOR
                SELECT ID_REF, TIPO, SEVERIDAD, TITULO, MENSAJE, RUTA_DESTINO, FECHA_HORA
                FROM (
                    SELECT s.ID_MEDICAMENTO AS ID_REF,
                           'STOCK_CRITICO' AS TIPO,
                           'danger' AS SEVERIDAD,
                           'Stock bajo: ' || med.NOMBRE AS TITULO,
                           'Disponibles: ' || s.STOCK_DISPONIBLE || ' uds (mín: ' || s.STOCK_MINIMO || ').' AS MENSAJE,
                           '/farmacia' AS RUTA_DESTINO,
                           TO_CHAR(SYSTIMESTAMP, 'YYYY-MM-DD"T"HH24:MI:SS') AS FECHA_HORA,
                           1 AS ORDEN
                    FROM SISTEMACITASMEDICAS.TBL_STOCK_FARMACIA s
                    JOIN SISTEMACITASMEDICAS.TBL_MEDICAMENTOS med ON s.ID_MEDICAMENTO = med.ID_MEDICAMENTO
                    WHERE s.STOCK_DISPONIBLE < s.STOCK_MINIMO
                    UNION ALL
                    SELECT r.ID_RECETA AS ID_REF,
                           'RECETA_PENDIENTE' AS TIPO,
                           'info' AS SEVERIDAD,
                           'Receta #' || r.ID_RECETA || ' por dispensar' AS TITULO,
                           'Paciente: ' || p.NOMBRES || ' ' || p.APELLIDOS || ' (' || p_est.VALOR || ').' AS MENSAJE,
                           '/farmacia' AS RUTA_DESTINO,
                           TO_CHAR(r.FECHA_EMISION, 'YYYY-MM-DD') || 'T08:00:00' AS FECHA_HORA,
                           2 AS ORDEN
                    FROM SISTEMACITASMEDICAS.TBL_RECETAS_MEDICAS r
                    JOIN SISTEMACITASMEDICAS.TBL_PARAMETROS p_est ON r.ID_ESTADO = p_est.ID_PARAMETRO
                    JOIN SISTEMACITASMEDICAS.TBL_HISTORIAS_CLINICAS h ON r.ID_HISTORIA = h.ID_HISTORIA
                    JOIN SISTEMACITASMEDICAS.TBL_CITAS c ON h.ID_CITA = c.ID_CITA
                    JOIN SISTEMACITASMEDICAS.TBL_PACIENTES p ON c.ID_PACIENTE = p.ID_PACIENTE
                    WHERE r.ID_ESTADO IN (601, 602)
                )
                ORDER BY ORDEN ASC, ID_REF DESC
                FETCH FIRST 12 ROWS ONLY;

        ELSIF p_id_entidad = 102 THEN
            OPEN p_cursor FOR
                SELECT c.ID_CITA AS ID_REF,
                       'CITA_PROXIMA' AS TIPO,
                       CASE WHEN c.ID_ESTADO = 502 THEN 'info' ELSE 'warning' END AS SEVERIDAD,
                       'Cita #' || c.ID_CITA || ' — ' || p.NOMBRES || ' ' || p.APELLIDOS AS TITULO,
                       TO_CHAR(c.FECHA_HORA_INICIO, 'DD/MM/YYYY HH24:MI') || ' (' || p_est.VALOR || ')' AS MENSAJE,
                       '/gestion' AS RUTA_DESTINO,
                       TO_CHAR(c.FECHA_HORA_INICIO, 'YYYY-MM-DD"T"HH24:MI:SS') AS FECHA_HORA
                FROM SISTEMACITASMEDICAS.TBL_CITAS c
                JOIN SISTEMACITASMEDICAS.TBL_PACIENTES p ON c.ID_PACIENTE = p.ID_PACIENTE
                JOIN SISTEMACITASMEDICAS.TBL_PARAMETROS p_est ON c.ID_ESTADO = p_est.ID_PARAMETRO
                WHERE c.ID_MEDICO = p_id_perfil
                  AND c.ID_ESTADO IN (501, 502)
                ORDER BY c.FECHA_HORA_INICIO ASC
                FETCH FIRST 10 ROWS ONLY;

        ELSIF p_id_entidad = 105 THEN
            OPEN p_cursor FOR
                SELECT c.ID_CITA AS ID_REF,
                       'CITA_SIN_CONFIRMAR' AS TIPO,
                       'warning' AS SEVERIDAD,
                       'Cita #' || c.ID_CITA || ' sin confirmar' AS TITULO,
                       p.NOMBRES || ' ' || p.APELLIDOS || ' con Dr(a). ' || m.NOMBRES || ' ' || m.APELLIDOS AS MENSAJE,
                       '/gestion' AS RUTA_DESTINO,
                       TO_CHAR(c.FECHA_HORA_INICIO, 'YYYY-MM-DD"T"HH24:MI:SS') AS FECHA_HORA
                FROM SISTEMACITASMEDICAS.TBL_CITAS c
                JOIN SISTEMACITASMEDICAS.TBL_PACIENTES p ON c.ID_PACIENTE = p.ID_PACIENTE
                JOIN SISTEMACITASMEDICAS.TBL_MEDICOS m ON c.ID_MEDICO = m.ID_MEDICO
                WHERE c.ID_ESTADO = 501
                ORDER BY c.FECHA_HORA_INICIO ASC
                FETCH FIRST 10 ROWS ONLY;

        ELSE
            OPEN p_cursor FOR
                SELECT ID_REF, TIPO, SEVERIDAD, TITULO, MENSAJE, RUTA_DESTINO, FECHA_HORA
                FROM (
                    SELECT c.ID_CITA AS ID_REF,
                           'CITA_PROXIMA' AS TIPO,
                           CASE WHEN c.ID_ESTADO = 502 THEN 'info' ELSE 'warning' END AS SEVERIDAD,
                           'Cita #' || c.ID_CITA || ' (' || p_est.VALOR || ')' AS TITULO,
                           'Dr(a). ' || m.NOMBRES || ' ' || m.APELLIDOS || ' — ' || TO_CHAR(c.FECHA_HORA_INICIO, 'DD/MM HH24:MI') AS MENSAJE,
                           '/gestion' AS RUTA_DESTINO,
                           TO_CHAR(c.FECHA_HORA_INICIO, 'YYYY-MM-DD"T"HH24:MI:SS') AS FECHA_HORA,
                           1 AS ORDEN
                    FROM SISTEMACITASMEDICAS.TBL_CITAS c
                    JOIN SISTEMACITASMEDICAS.TBL_MEDICOS m ON c.ID_MEDICO = m.ID_MEDICO
                    JOIN SISTEMACITASMEDICAS.TBL_PARAMETROS p_est ON c.ID_ESTADO = p_est.ID_PARAMETRO
                    WHERE c.ID_PACIENTE = p_id_perfil
                      AND c.ID_ESTADO IN (501, 502)
                    UNION ALL
                    SELECT r.ID_RECETA AS ID_REF,
                           'RECETA_PENDIENTE' AS TIPO,
                           'info' AS SEVERIDAD,
                           'Receta #' || r.ID_RECETA || ' lista en farmacia' AS TITULO,
                           'Estado: ' || p_est.VALOR || ' · Emisión ' || TO_CHAR(r.FECHA_EMISION, 'DD/MM/YYYY') AS MENSAJE,
                           '/farmacia' AS RUTA_DESTINO,
                           TO_CHAR(r.FECHA_EMISION, 'YYYY-MM-DD') || 'T08:00:00' AS FECHA_HORA,
                           2 AS ORDEN
                    FROM SISTEMACITASMEDICAS.TBL_RECETAS_MEDICAS r
                    JOIN SISTEMACITASMEDICAS.TBL_PARAMETROS p_est ON r.ID_ESTADO = p_est.ID_PARAMETRO
                    JOIN SISTEMACITASMEDICAS.TBL_HISTORIAS_CLINICAS h ON r.ID_HISTORIA = h.ID_HISTORIA
                    JOIN SISTEMACITASMEDICAS.TBL_CITAS c ON h.ID_CITA = c.ID_CITA
                    WHERE c.ID_PACIENTE = p_id_perfil
                      AND r.ID_ESTADO IN (601, 602)
                )
                ORDER BY ORDEN ASC, FECHA_HORA ASC
                FETCH FIRST 10 ROWS ONLY;
        END IF;
    END prc_obtener_notificaciones;

END PKG_NOTIFICACIONES;
/
```

---

## 7. PKG_REPORTES
*Fuente activa:* `citas-backend/database/02_plsql_triggers_vpd_completo.sql` (líneas 1002–1214)

```sql
CREATE OR REPLACE NONEDITIONABLE PACKAGE "SISTEMACITASMEDICAS"."PKG_REPORTES" AS

    -- HU10: Reporte gerencial en consola usando cursores explícitos por rango de fechas
    PROCEDURE prc_resumen_actividad(
        p_fecha_inicio IN DATE,
        p_fecha_fin    IN DATE
    );

    -- Variante con SYS_REFCURSOR lista para el dashboard del frontend
    PROCEDURE prc_reporte_medicos_cursor(
        p_fecha_inicio IN  DATE,
        p_fecha_fin    IN  DATE,
        p_cursor       OUT SYS_REFCURSOR
    );

END pkg_reportes;
/

CREATE OR REPLACE NONEDITIONABLE PACKAGE BODY "SISTEMACITASMEDICAS"."PKG_REPORTES" AS

    PROCEDURE prc_resumen_actividad(
        p_fecha_inicio IN DATE,
        p_fecha_fin    IN DATE
    ) IS
        v_ts_inicio TIMESTAMP(6);
        v_ts_fin    TIMESTAMP(6);

        CURSOR c_por_estado (cp_ini TIMESTAMP, cp_fin TIMESTAMP) IS
            SELECT
                p.id_parametro AS id_estado,
                p.valor        AS nombre_estado,
                COUNT(c.id_cita) AS cantidad
            FROM SISTEMACITASMEDICAS.tbl_parametros p
            LEFT JOIN SISTEMACITASMEDICAS.tbl_citas c
                ON c.id_estado = p.id_parametro
               AND c.fecha_hora_inicio >= cp_ini
               AND c.fecha_hora_inicio <  cp_fin
            WHERE p.nombre = 'ESTADO_CITA'
            GROUP BY p.id_parametro, p.valor
            ORDER BY p.id_parametro;

        CURSOR c_por_medico (cp_ini TIMESTAMP, cp_fin TIMESTAMP) IS
            SELECT
                m.id_medico,
                m.nombres || ' ' || m.apellidos AS nombre_medico,
                COUNT(c.id_cita) AS total_citas,
                SUM(CASE WHEN c.id_estado = 503 THEN 1 ELSE 0 END) AS atendidas,
                SUM(CASE WHEN c.id_estado = 504 THEN 1 ELSE 0 END) AS canceladas,
                SUM(CASE WHEN c.id_estado IN (501, 502) THEN 1 ELSE 0 END) AS pendientes,
                SUM(CASE WHEN c.id_estado = 505 THEN 1 ELSE 0 END) AS no_asistio
            FROM SISTEMACITASMEDICAS.tbl_medicos m
            JOIN SISTEMACITASMEDICAS.tbl_citas c
                ON c.id_medico = m.id_medico
            WHERE c.fecha_hora_inicio >= cp_ini
              AND c.fecha_hora_inicio <  cp_fin
            GROUP BY m.id_medico, m.nombres, m.apellidos
            ORDER BY total_citas DESC, nombre_medico;

        r_estado           c_por_estado%ROWTYPE;
        r_medico           c_por_medico%ROWTYPE;

        v_total_global     NUMBER := 0;
        v_total_canceladas NUMBER := 0;
        v_pct_cancelacion  NUMBER := 0;
        v_pct_medico       NUMBER := 0;
        v_hay_medicos      BOOLEAN := FALSE;
    BEGIN
        IF p_fecha_inicio IS NULL OR p_fecha_fin IS NULL THEN
            RAISE_APPLICATION_ERROR(-20010, 'ERROR: Debe indicar fecha de inicio y fecha de fin.');
        END IF;

        IF TRUNC(p_fecha_fin) < TRUNC(p_fecha_inicio) THEN
            RAISE_APPLICATION_ERROR(-20011, 'ERROR: La fecha de fin no puede ser anterior a la fecha de inicio.');
        END IF;

        v_ts_inicio := CAST(TRUNC(p_fecha_inicio) AS TIMESTAMP);
        v_ts_fin    := CAST(TRUNC(p_fecha_fin) + 1 AS TIMESTAMP);

        DBMS_OUTPUT.PUT_LINE('========================================================================');
        DBMS_OUTPUT.PUT_LINE('  REPORTE GERENCIAL DE CITAS MEDICAS ('
            || TO_CHAR(p_fecha_inicio, 'DD/MM/YYYY') || ' al '
            || TO_CHAR(p_fecha_fin, 'DD/MM/YYYY') || ')');
        DBMS_OUTPUT.PUT_LINE('========================================================================');

        DBMS_OUTPUT.PUT_LINE(CHR(10) || '1. RESUMEN POR ESTADO DE CITA:');
        DBMS_OUTPUT.PUT_LINE(RPAD('ESTADO', 22) || LPAD('CANTIDAD', 12));
        DBMS_OUTPUT.PUT_LINE(RPAD('-', 34, '-'));

        OPEN c_por_estado(v_ts_inicio, v_ts_fin);
        LOOP
            FETCH c_por_estado INTO r_estado;
            EXIT WHEN c_por_estado%NOTFOUND;

            DBMS_OUTPUT.PUT_LINE(
                RPAD(r_estado.nombre_estado, 22) ||
                LPAD(TO_CHAR(r_estado.cantidad), 12)
            );

            v_total_global := v_total_global + r_estado.cantidad;
            IF r_estado.id_estado = 504 THEN
                v_total_canceladas := r_estado.cantidad;
            END IF;
        END LOOP;
        CLOSE c_por_estado;

        IF v_total_global > 0 THEN
            v_pct_cancelacion := ROUND((v_total_canceladas * 100) / v_total_global, 2);
        END IF;

        DBMS_OUTPUT.PUT_LINE(RPAD('-', 34, '-'));
        DBMS_OUTPUT.PUT_LINE(RPAD('TOTAL GENERAL', 22) || LPAD(TO_CHAR(v_total_global), 12));
        DBMS_OUTPUT.PUT_LINE('Tasa global de cancelacion: ' || v_pct_cancelacion || '%');

        DBMS_OUTPUT.PUT_LINE(CHR(10) || '2. PRODUCTIVIDAD POR MEDICO:');
        DBMS_OUTPUT.PUT_LINE(
            RPAD('MEDICO', 30) ||
            LPAD('TOTAL', 7)   ||
            LPAD('ATEN', 7)    ||
            LPAD('CANC', 7)    ||
            LPAD('PEND', 7)    ||
            LPAD('NAS', 6)     ||
            LPAD('%CANC', 8)
        );
        DBMS_OUTPUT.PUT_LINE(RPAD('-', 72, '-'));

        OPEN c_por_medico(v_ts_inicio, v_ts_fin);
        LOOP
            FETCH c_por_medico INTO r_medico;
            EXIT WHEN c_por_medico%NOTFOUND;

            v_hay_medicos := TRUE;
            v_pct_medico  := ROUND((r_medico.canceladas * 100) / NULLIF(r_medico.total_citas, 0), 1);

            DBMS_OUTPUT.PUT_LINE(
                RPAD(SUBSTR(r_medico.nombre_medico, 1, 29), 30) ||
                LPAD(TO_CHAR(r_medico.total_citas), 7)          ||
                LPAD(TO_CHAR(r_medico.atendidas), 7)            ||
                LPAD(TO_CHAR(r_medico.canceladas), 7)           ||
                LPAD(TO_CHAR(r_medico.pendientes), 7)           ||
                LPAD(TO_CHAR(r_medico.no_asistio), 6)           ||
                LPAD(TO_CHAR(v_pct_medico) || '%', 8)
            );
        END LOOP;
        CLOSE c_por_medico;

        IF NOT v_hay_medicos THEN
            DBMS_OUTPUT.PUT_LINE('No se registraron citas en el rango de fechas consultado.');
        END IF;

        DBMS_OUTPUT.PUT_LINE('========================================================================');

    EXCEPTION
        WHEN OTHERS THEN
            IF c_por_estado%ISOPEN THEN CLOSE c_por_estado; END IF;
            IF c_por_medico%ISOPEN THEN CLOSE c_por_medico; END IF;
            RAISE;
    END prc_resumen_actividad;

    PROCEDURE prc_reporte_medicos_cursor(
        p_fecha_inicio IN  DATE,
        p_fecha_fin    IN  DATE,
        p_cursor       OUT SYS_REFCURSOR
    ) IS
        v_ts_inicio TIMESTAMP(6);
        v_ts_fin    TIMESTAMP(6);
    BEGIN
        IF p_fecha_inicio IS NULL OR p_fecha_fin IS NULL THEN
            RAISE_APPLICATION_ERROR(-20010, 'ERROR: Debe indicar fecha de inicio y fecha de fin.');
        END IF;

        IF TRUNC(p_fecha_fin) < TRUNC(p_fecha_inicio) THEN
            RAISE_APPLICATION_ERROR(-20011, 'ERROR: La fecha de fin no puede ser anterior a la fecha de inicio.');
        END IF;

        v_ts_inicio := CAST(TRUNC(p_fecha_inicio) AS TIMESTAMP);
        v_ts_fin    := CAST(TRUNC(p_fecha_fin) + 1 AS TIMESTAMP);

        OPEN p_cursor FOR
            SELECT
                m.id_medico,
                m.nombres || ' ' || m.apellidos AS nombre_medico,
                COUNT(c.id_cita) AS total_citas,
                SUM(CASE WHEN c.id_estado = 501 THEN 1 ELSE 0 END) AS programadas,
                SUM(CASE WHEN c.id_estado = 502 THEN 1 ELSE 0 END) AS confirmadas,
                SUM(CASE WHEN c.id_estado = 503 THEN 1 ELSE 0 END) AS atendidas,
                SUM(CASE WHEN c.id_estado = 504 THEN 1 ELSE 0 END) AS canceladas,
                SUM(CASE WHEN c.id_estado = 505 THEN 1 ELSE 0 END) AS no_asistio,
                ROUND(
                    SUM(CASE WHEN c.id_estado = 504 THEN 1 ELSE 0 END) * 100
                    / NULLIF(COUNT(c.id_cita), 0),
                    2
                ) AS porcentaje_cancelacion
            FROM SISTEMACITASMEDICAS.tbl_medicos m
            JOIN SISTEMACITASMEDICAS.tbl_citas c
                ON c.id_medico = m.id_medico
            WHERE c.fecha_hora_inicio >= v_ts_inicio
              AND c.fecha_hora_inicio <  v_ts_fin
            GROUP BY m.id_medico, m.nombres, m.apellidos
            ORDER BY total_citas DESC, nombre_medico;
    END prc_reporte_medicos_cursor;

END pkg_reportes;
/
```

---

## 8. Triggers Activos

### `TRG_ALERTA_STOCK`
*Fuente activa:* `citas-backend/database/12_ajustes_agendas_y_alertas.sql` (líneas 14–45)

```sql
CREATE OR REPLACE TRIGGER SISTEMACITASMEDICAS.TRG_ALERTA_STOCK
AFTER UPDATE OF stock_disponible ON SISTEMACITASMEDICAS.tbl_stock_farmacia
FOR EACH ROW
DECLARE
    v_log_id     NUMBER;
    v_nombre_med VARCHAR2(150);
BEGIN
    IF :NEW.stock_disponible < :NEW.stock_minimo THEN
        BEGIN
            SELECT nombre INTO v_nombre_med
            FROM SISTEMACITASMEDICAS.tbl_medicamentos
            WHERE id_medicamento = :NEW.id_medicamento;
        EXCEPTION
            WHEN NO_DATA_FOUND THEN
                v_nombre_med := 'Medicamento #' || :NEW.id_medicamento;
        END;

        SELECT SISTEMACITASMEDICAS.SEQ_LOG_AUDITORIA.NEXTVAL INTO v_log_id FROM DUAL;

        INSERT INTO SISTEMACITASMEDICAS.log_auditoria (
            id_log, usuario_oracle, accion, tabla_afectada, detalles, fecha_hora
        ) VALUES (
            v_log_id,
            NVL(SYS_CONTEXT('USERENV', 'CLIENT_IDENTIFIER'), USER),
            'ALERTA STOCK',
            'TBL_STOCK_FARMACIA',
            v_nombre_med || ' alcanzó el stock mínimo. Quedan ' || :NEW.stock_disponible || ' unidades (Mínimo: ' || :NEW.stock_minimo || ').',
            SYSTIMESTAMP
        );
    END IF;
END;
/
```

### `TRG_AUDIT_HISTORIA` y `TRG_VALIDAR_CITA_HISTORIA`
*Fuente activa:* `citas-backend/database/7_correccion_farmacia_prescripcion_auditoria_agendas.sql` (líneas 65–110)

```sql
CREATE OR REPLACE TRIGGER SISTEMACITASMEDICAS.TRG_AUDIT_HISTORIA
AFTER UPDATE OR DELETE ON SISTEMACITASMEDICAS.tbl_historias_clinicas
FOR EACH ROW
DECLARE
    v_accion  VARCHAR2(20);
    v_detalle VARCHAR2(4000);
    v_log_id  NUMBER;
BEGIN
    IF UPDATING THEN
        v_accion := 'UPDATE';
        v_detalle := 'Historia #' || :OLD.id_historia || ' modificada. Diagnóstico antes: ' || :OLD.diagnostico || ' | Ahora: ' || :NEW.diagnostico;
    ELSIF DELETING THEN
        v_accion := 'DELETE';
        v_detalle := 'Historia #' || :OLD.id_historia || ' eliminada. Diagnóstico previo: ' || :OLD.diagnostico;
    END IF;

    SELECT SISTEMACITASMEDICAS.SEQ_LOG_AUDITORIA.NEXTVAL INTO v_log_id FROM DUAL;

    INSERT INTO SISTEMACITASMEDICAS.log_auditoria (
        id_log, usuario_oracle, accion, tabla_afectada, detalles, fecha_hora
    ) VALUES (
        v_log_id,
        NVL(SYS_CONTEXT('USERENV', 'CLIENT_IDENTIFIER'), USER),
        v_accion,
        'TBL_HISTORIAS_CLINICAS',
        SUBSTR(v_detalle, 1, 4000),
        SYSTIMESTAMP
    );
END;
/

CREATE OR REPLACE TRIGGER SISTEMACITASMEDICAS.TRG_VALIDAR_CITA_HISTORIA
BEFORE INSERT ON SISTEMACITASMEDICAS.tbl_historias_clinicas
FOR EACH ROW
DECLARE
    v_estado_cita NUMBER;
BEGIN
    SELECT id_estado INTO v_estado_cita
    FROM SISTEMACITASMEDICAS.tbl_citas
    WHERE id_cita = :NEW.id_cita;

    IF v_estado_cita NOT IN (501, 502) THEN
        RAISE_APPLICATION_ERROR(-20012, 'ERROR: La cita no está en estado válido (Programada/Confirmada) para atención.');
    END IF;
END;
/
```

### `TRG_AUDIT_CITAS_ESTADO` y `TRG_AUDIT_AGENDAS_ESTADO`
*Fuente activa:* `citas-backend/database/9_notificaciones_y_soporte_stitch.sql` (líneas 13–86)

```sql
CREATE OR REPLACE TRIGGER SISTEMACITASMEDICAS.TRG_AUDIT_CITAS_ESTADO
AFTER UPDATE OF ID_ESTADO ON SISTEMACITASMEDICAS.TBL_CITAS
FOR EACH ROW
WHEN (OLD.ID_ESTADO <> NEW.ID_ESTADO)
DECLARE
    v_log_id       NUMBER;
    v_estado_antes VARCHAR2(100);
    v_estado_nuevo VARCHAR2(100);
BEGIN
    BEGIN
        SELECT VALOR INTO v_estado_antes FROM SISTEMACITASMEDICAS.TBL_PARAMETROS WHERE ID_PARAMETRO = :OLD.ID_ESTADO;
    EXCEPTION WHEN NO_DATA_FOUND THEN
        v_estado_antes := TO_CHAR(:OLD.ID_ESTADO);
    END;

    BEGIN
        SELECT VALOR INTO v_estado_nuevo FROM SISTEMACITASMEDICAS.TBL_PARAMETROS WHERE ID_PARAMETRO = :NEW.ID_ESTADO;
    EXCEPTION WHEN NO_DATA_FOUND THEN
        v_estado_nuevo := TO_CHAR(:NEW.ID_ESTADO);
    END;

    SELECT SISTEMACITASMEDICAS.SEQ_LOG_AUDITORIA.NEXTVAL INTO v_log_id FROM DUAL;

    INSERT INTO SISTEMACITASMEDICAS.LOG_AUDITORIA (
        ID_LOG, USUARIO_ORACLE, ACCION, TABLA_AFECTADA, DETALLES, FECHA_HORA
    ) VALUES (
        v_log_id,
        NVL(SYS_CONTEXT('USERENV', 'CLIENT_IDENTIFIER'), USER),
        'UPDATE',
        'TBL_CITAS',
        SUBSTR('Cita id_cita=' || :NEW.ID_CITA || ': estado ' || v_estado_antes || ' -> ' || v_estado_nuevo, 1, 4000),
        SYSTIMESTAMP
    );
END;
/

CREATE OR REPLACE TRIGGER SISTEMACITASMEDICAS.TRG_AUDIT_AGENDAS_ESTADO
AFTER UPDATE OF ID_ESTADO ON SISTEMACITASMEDICAS.TBL_AGENDAS_MEDICOS
FOR EACH ROW
WHEN (OLD.ID_ESTADO <> NEW.ID_ESTADO)
DECLARE
    v_log_id       NUMBER;
    v_estado_antes VARCHAR2(100);
    v_estado_nuevo VARCHAR2(100);
BEGIN
    BEGIN
        SELECT VALOR INTO v_estado_antes FROM SISTEMACITASMEDICAS.TBL_PARAMETROS WHERE ID_PARAMETRO = :OLD.ID_ESTADO;
    EXCEPTION WHEN NO_DATA_FOUND THEN
        v_estado_antes := TO_CHAR(:OLD.ID_ESTADO);
    END;

    BEGIN
        SELECT VALOR INTO v_estado_nuevo FROM SISTEMACITASMEDICAS.TBL_PARAMETROS WHERE ID_PARAMETRO = :NEW.ID_ESTADO;
    EXCEPTION WHEN NO_DATA_FOUND THEN
        v_estado_nuevo := TO_CHAR(:NEW.ID_ESTADO);
    END;

    SELECT SISTEMACITASMEDICAS.SEQ_LOG_AUDITORIA.NEXTVAL INTO v_log_id FROM DUAL;

    INSERT INTO SISTEMACITASMEDICAS.LOG_AUDITORIA (
        ID_LOG, USUARIO_ORACLE, ACCION, TABLA_AFECTADA, DETALLES, FECHA_HORA
    ) VALUES (
        v_log_id,
        NVL(SYS_CONTEXT('USERENV', 'CLIENT_IDENTIFIER'), USER),
        'UPDATE',
        'TBL_AGENDAS_MEDICOS',
        SUBSTR('Agenda id_agenda=' || :NEW.ID_AGENDA || ': estado ' || v_estado_antes || ' -> ' || v_estado_nuevo, 1, 4000),
        SYSTIMESTAMP
    );
END;
/
```

---

## 9. Función VPD (`FN_FILTRO_HISTORIAS_MEDICO`)
*Fuente activa:* `citas-backend/database/6_migracion_roles_auth_documentos.sql` (líneas 452–511)

```sql
CREATE OR REPLACE FUNCTION SISTEMACITASMEDICAS.FN_FILTRO_HISTORIAS_MEDICO (
    p_schema IN VARCHAR2,
    p_table  IN VARCHAR2
) RETURN VARCHAR2
AS
    v_client_id    VARCHAR2(128);
    v_session_user VARCHAR2(128);
    v_id_entidad   NUMBER;
BEGIN
    v_client_id    := UPPER(SYS_CONTEXT('USERENV', 'CLIENT_IDENTIFIER'));
    v_session_user := UPPER(SYS_CONTEXT('USERENV', 'SESSION_USER'));

    IF v_client_id IS NOT NULL THEN
        BEGIN
            SELECT u.ID_ENTIDAD
            INTO   v_id_entidad
            FROM   SISTEMACITASMEDICAS.TBL_USUARIOS u
            WHERE  UPPER(u.USUARIO) = v_client_id;
        EXCEPTION
            WHEN NO_DATA_FOUND THEN
                v_id_entidad := NULL;
        END;

        -- Administrador (104): acceso sin restricción
        IF v_id_entidad = 104 THEN
            RETURN NULL;
        END IF;

        -- Médico (102): solo historias clínicas asociadas a sus citas
        IF v_id_entidad = 102 THEN
            RETURN 'ID_CITA IN ('
                || 'SELECT c.ID_CITA FROM SISTEMACITASMEDICAS.TBL_CITAS c '
                || 'JOIN SISTEMACITASMEDICAS.TBL_MEDICOS m ON c.ID_MEDICO = m.ID_MEDICO '
                || 'JOIN SISTEMACITASMEDICAS.TBL_USUARIOS u ON m.ID_USUARIO = u.ID_USUARIO '
                || 'WHERE UPPER(u.USUARIO) = UPPER(SYS_CONTEXT(''USERENV'', ''CLIENT_IDENTIFIER''))'
                || ')';
        END IF;

        -- Paciente (101): solo sus propias historias clínicas
        IF v_id_entidad = 101 THEN
            RETURN 'ID_CITA IN ('
                || 'SELECT c.ID_CITA FROM SISTEMACITASMEDICAS.TBL_CITAS c '
                || 'JOIN SISTEMACITASMEDICAS.TBL_PACIENTES p ON c.ID_PACIENTE = p.ID_PACIENTE '
                || 'JOIN SISTEMACITASMEDICAS.TBL_USUARIOS u ON p.ID_USUARIO = u.ID_USUARIO '
                || 'WHERE UPPER(u.USUARIO) = UPPER(SYS_CONTEXT(''USERENV'', ''CLIENT_IDENTIFIER''))'
                || ')';
        END IF;

        -- Farmacéutico (103), Recepcionista (105) o usuario desconocido: sin acceso
        RETURN '1=0';
    END IF;

    -- Fallback para consultas directas como owner del esquema en SQL*Plus/SQL Developer
    IF v_session_user = 'SISTEMACITASMEDICAS' THEN
        RETURN NULL;
    END IF;

    RETURN '1=0';
END FN_FILTRO_HISTORIAS_MEDICO;
/
```
