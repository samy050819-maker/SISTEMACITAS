-- =============================================================================
-- 00_instalar_todo.sql
-- Script maestro de instalación y compilación completa de la base de datos
-- Sistema VitaNexo (Oracle 21c XE - esquema SISTEMACITASMEDICAS)
--
-- USO RECOMENDADO (desde esquema nuevo con soporte UTF-8 para tildes y ñ):
--   set NLS_LANG=AMERICAN_AMERICA.AL32UTF8
--   sqlplus SISTEMACITASMEDICAS/SISTEMACITASMEDICAS2026@localhost:1521/xe @00_instalar_todo.sql
--
-- Nota: Si prefieres importar esquema + datos iniciales desde el binario
-- sistemacitasmedicas.dmp, primero ejecuta `imp` y luego este script para
-- asegurar todas las migraciones, paquetes y triggers actualizados.
-- Opcional al finalizar pruebas: ejecutar @11_limpiar_datos_prueba.sql.
-- =============================================================================

SET DEFINE OFF;
SET SQLBLANKLINES ON;
SET SERVEROUTPUT ON;

PROMPT >>> [1/8] Creando tablas, secuencias, indices y restricciones (01_ddl_completo_oracle.sql)...
@@01_ddl_completo_oracle.sql

PROMPT >>> [2/8] Compilando paquetes PL/SQL, triggers y funcion VPD (02_plsql_triggers_vpd_completo.sql)...
@@02_plsql_triggers_vpd_completo.sql

PROMPT >>> [3/8] Aplicando migracion de roles, auth y documentos (6_migracion_roles_auth_documentos.sql)...
@@6_migracion_roles_auth_documentos.sql

PROMPT >>> [4/8] Aplicando correcciones de farmacia, prescripcion, auditoria y agendas (7_correccion_farmacia_prescripcion_auditoria_agendas.sql)...
@@7_correccion_farmacia_prescripcion_auditoria_agendas.sql

PROMPT >>> [5/8] Normalizando citas y bloques de 90 minutos (8_normalizar_citas_fechas_y_90min.sql)...
@@8_normalizar_citas_fechas_y_90min.sql

PROMPT >>> [6/8] Compilando PKG_NOTIFICACIONES y triggers de auditoria de estados (9_notificaciones_y_soporte_stitch.sql)...
@@9_notificaciones_y_soporte_stitch.sql

PROMPT >>> [7/8] Aplicando optimizaciones de consultas y puente PL/SQL (10_optimizacion_consultas_y_puente.sql)...
@@10_optimizacion_consultas_y_puente.sql

PROMPT >>> [8/8] Aplicando ajustes de agendas (90 min) y alertas con nombre (12_ajustes_agendas_y_alertas.sql)...
@@12_ajustes_agendas_y_alertas.sql

PROMPT >>> Verificando politica VPD sobre TBL_HISTORIAS_CLINICAS...
DECLARE
    v_cnt NUMBER;
BEGIN
    SELECT COUNT(*) INTO v_cnt
    FROM USER_POLICIES
    WHERE OBJECT_NAME = 'TBL_HISTORIAS_CLINICAS'
      AND POLICY_NAME = 'POL_HISTORIAS_MEDICO';

    IF v_cnt = 0 THEN
        DBMS_RLS.ADD_POLICY(
            object_schema   => USER,
            object_name     => 'TBL_HISTORIAS_CLINICAS',
            policy_name     => 'POL_HISTORIAS_MEDICO',
            function_schema => USER,
            policy_function => 'FN_FILTRO_HISTORIAS_MEDICO',
            statement_types => 'SELECT'
        );
    END IF;
EXCEPTION
    WHEN OTHERS THEN
        DBMS_OUTPUT.PUT_LINE('AVISO VPD: No se pudo registrar POL_HISTORIAS_MEDICO automaticamente (' || SQLERRM || ').');
END;
/

PROMPT >>> Recompilando esquema completo para asegurar objetos VALID...
BEGIN
    DBMS_UTILITY.COMPILE_SCHEMA(schema => USER, compile_all => FALSE);
END;
/

PROMPT >>> Estado final de paquetes, funciones y triggers:
SELECT OBJECT_NAME, OBJECT_TYPE, STATUS
FROM USER_OBJECTS
WHERE OBJECT_TYPE IN ('PACKAGE', 'PACKAGE BODY', 'TRIGGER', 'FUNCTION', 'PROCEDURE')
ORDER BY OBJECT_TYPE, OBJECT_NAME;

PROMPT >>> Instalacion y compilacion finalizada.
