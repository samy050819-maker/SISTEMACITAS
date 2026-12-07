# VitaNexo — Base de Datos Oracle (PL/SQL)

Scripts y respaldo binario para **Oracle Database 21c XE** (esquema `SISTEMACITASMEDICAS`).

## Orden de Instalación
1. Crear el usuario `SISTEMACITASMEDICAS` (si es instalación nueva) e importar opcionalmente los datos base desde `sistemacitasmedicas.dmp`:
   ```powershell
   imp SISTEMACITASMEDICAS/SISTEMACITASMEDICAS2026@localhost:1521/xe file=sistemacitasmedicas.dmp full=y ignore=y
   ```
2. Ejecutar el instalador maestro (compila tablas, paquetes, triggers, VPD y optimizaciones):
   ```powershell
   $env:NLS_LANG="AMERICAN_AMERICA.AL32UTF8"
   sqlplus SISTEMACITASMEDICAS/SISTEMACITASMEDICAS2026@localhost:1521/xe @00_instalar_todo.sql
   ```

## Scripts Incluidos
* `00_instalar_todo.sql` — Instalador maestro (`[1/8]` al `[8/8]`) + registro de política VPD, recompilación y verificación `VALID`.
* `01_ddl_completo_oracle.sql` — DDL completo (tablas, secuencias, llaves e índices).
* `02_plsql_triggers_vpd_completo.sql` — Paquetes, triggers y política VPD base.
* `5_vpd_client_identifier.sql` — Política VPD con `CLIENT_IDENTIFIER` para HikariCP.
* `6_migracion_roles_auth_documentos.sql` — Roles (incluye Recepcionista `105`), documentos y `PKG_USUARIOS`.
* `7_correccion_farmacia_prescripcion_auditoria_agendas.sql` — Secuencias, `PKG_FARMACIA`, `PKG_HISTORIA`, `PKG_CITAS` y triggers.
* `8_normalizar_citas_fechas_y_90min.sql` — Normalización de fechas y turnos de 90 minutos.
* `9_notificaciones_y_soporte_stitch.sql` — `PKG_NOTIFICACIONES` y triggers de auditoría de estados.
* `10_optimizacion_consultas_y_puente.sql` — Paquete `PKG_CONSULTAS` (`SYS_REFCURSOR`) y consolidación de llamadas en `PKG_NOTIFICACIONES` y `PKG_HISTORIA`.
* `11_limpiar_datos_prueba.sql` — Script opcional para limpiar movimientos de prueba conservando usuarios demo, catálogos y agendas.
* `12_ajustes_agendas_y_alertas.sql` — Duración mínima de 90 min en bloques de agenda, formato ISO-8601 en horarios y `TRG_ALERTA_STOCK` con nombre del medicamento.
