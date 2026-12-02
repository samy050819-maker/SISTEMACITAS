# Copia de Cambios Implementados — Adaptación Stitch ("Modern UI Sistema Citas")

Este documento registra exactamente los cambios añadidos y actualizados en **Oracle PL/SQL**, **Backend Spring Boot** y **Frontend Vue 3** para alinear el sistema con los diseños de Stitch (`Modern UI Sistema Citas` + sistema de diseño `BASE DE GUIA`), aplicando las vistas compartidas a todos los roles correspondientes (`ADMINISTRADOR`, `MEDICO`, `RECEPCIONISTA`, `FARMACEUTICO` y `PACIENTE`).

> **Nota sobre exportación de datos:** Tal como solicitaste, se omitieron deliberadamente todos los botones y acciones de exportación (`Exportar`, `Exportar Expediente`, `Exportar bitácora`, descargas e importación/exportación CSV).

---

## 1. Base de Datos Oracle PL/SQL

Archivo creado y ejecutado en el esquema `SISTEMACITASMEDICAS`:
- `citas-backend/database/9_notificaciones_y_soporte_stitch.sql`

### 1.1 Triggers de auditoría automática de estados
1. **`TRG_AUDIT_CITAS_ESTADO`** (`AFTER UPDATE OF ID_ESTADO ON TBL_CITAS FOR EACH ROW WHEN (OLD.ID_ESTADO <> NEW.ID_ESTADO)`):
   - Consulta el nombre legible del estado anterior y nuevo en `TBL_PARAMETROS`.
   - Inserta automáticamente un registro `'UPDATE'` sobre `'TBL_CITAS'` en `LOG_AUDITORIA` usando `SEQ_LOG_AUDITORIA.NEXTVAL` y el usuario activo (`SYS_CONTEXT('USERENV', 'CLIENT_IDENTIFIER')` o `USER`), dejando trazabilidad real para las vistas de Auditoría y Notificaciones.
2. **`TRG_AUDIT_AGENDAS_ESTADO`** (`AFTER UPDATE OF ID_ESTADO ON TBL_AGENDAS_MEDICOS FOR EACH ROW WHEN (OLD.ID_ESTADO <> NEW.ID_ESTADO)`):
   - Registra automáticamente en `LOG_AUDITORIA` (`'UPDATE'` sobre `'TBL_AGENDAS_MEDICOS'`) cada apertura, cierre o modificación de estado de un bloque de agenda médica.

### 1.2 Paquete `PKG_NOTIFICACIONES`
Provee las alertas reales por rol consumidas por la campana de notificaciones del Topbar y el badge lateral de Farmacia:
- **`fn_contar_stock_critico RETURN NUMBER`**: cuenta cuántos medicamentos en `TBL_STOCK_FARMACIA` cumplen `STOCK_DISPONIBLE < STOCK_MINIMO`.
- **`prc_obtener_notificaciones(p_id_entidad IN NUMBER, p_id_perfil IN NUMBER, p_cursor OUT SYS_REFCURSOR)`**: retorna un cursor (`ID_REF`, `TIPO`, `SEVERIDAD`, `TITULO`, `MENSAJE`, `RUTA_DESTINO`, `FECHA_HORA`) adaptado por rol:
  - `104` (**ADMINISTRADOR**): medicamentos con stock crítico + últimos eventos críticos en `LOG_AUDITORIA` (`ACCION IN ('DELETE', 'ALERTA STOCK')`).
  - `103` (**FARMACEUTICO**): medicamentos con stock bajo + recetas emitidas o dispensadas parcialmente (`ID_ESTADO IN (601, 602)`).
  - `102` (**MEDICO**): próximas citas programadas o confirmadas asignadas a su `ID_MEDICO` (`ID_ESTADO IN (501, 502)`).
  - `105` (**RECEPCIONISTA**): citas en estado Programada (`501`) pendientes de confirmación.
  - `101` (**PACIENTE**): sus citas activas (`501`, `502`) + sus recetas listas o parciales en farmacia (`601`, `602`).

---

## 2. Backend Spring Boot (`citas-backend`)

### 2.1 Nuevo módulo `notificaciones`
Ubicación: `citas-backend/src/main/java/com/syscitasmedicas/citas_backend/notificaciones/`
- **`NotificacionDTO.java`**: DTO con `idRef`, `tipo`, `severidad`, `titulo`, `mensaje`, `rutaDestino`, `fechaHora`.
- **`NotificacionSummaryDTO.java`**: resumen con `totalAlertas`, `stockCriticoCount`, `recetasPendientesCount` y la lista `notificaciones`.
- **`NotificacionRepository.java`**:
  - `obtenerNotificacionesPorRol(idEntidad, idPerfil)` invoca `SISTEMACITASMEDICAS.PKG_NOTIFICACIONES.PRC_OBTENER_NOTIFICACIONES` mediante `SimpleJdbcCall` mapeando el `REF_CURSOR`.
  - `contarStockCritico()` consulta `PKG_NOTIFICACIONES.FN_CONTAR_STOCK_CRITICO`.
  - `contarRecetasPendientes()` cuenta recetas con estado `601` o `602`.
- **`NotificacionController.java`**: expone `GET /api/notificaciones` autenticado mediante `@AuthenticationPrincipal UserPrincipal`, restringiendo `stockCriticoCount` y `recetasPendientesCount` a `ADMINISTRADOR` y `FARMACEUTICO`.

### 2.2 Enriquecimiento de DTOs y endpoints existentes para las tablas Stitch
- **`CitaDTO.java` y `CitaRepository.java`**: se agregaron los campos `idPaciente`, `idMedico` y `documentoPaciente` para habilitar avatares, filtros por documento, detalle de cita y salto directo desde recepción/médico a Historia Clínica (`/historias?idCita=...`).
- **`HistoriaDTO.java` y `HistoriaRepository.java`**: se añadieron `documentoPaciente`, `especialidad`, `generoPaciente` y `edadPaciente` para poblar los filtros por especialidad, badges clínicos y cabecera enriquecida de pacientes.
- **`FarmaciaRepository.java` y `FarmaciaController.java`**:
  - Se añadió `findRecetasOperacion(String filtro)` y el parámetro `?estado=ALL|PENDIENTES|PARCIALES|COMPLETADAS` en `GET /api/farmacia/recetas` para alimentar las pestañas de operación de farmacia (`Todos`, `Pendientes`, `Dispensado parcial`, `Completadas`).

---

## 3. Frontend Vue 3 (`citas-frontend`)

### 3.1 Sistema de diseño `"BASE DE GUIA"` (Zafiro Clínico)
- **`index.html`**: carga de fuentes `Plus Jakarta Sans` (títulos) e `Inter` (cuerpo), con fondo base `#f8fafc`.
- **`tailwind.config.js` y `src/style.css`**: definición de escalas `sapphire` y `clinical`, sombras `bento` y `glow-sapphire`, y clases utilitarias `.ambient-bg`, `.card-clinical`, `.input-clinical`, `.btn-primary` y `.btn-secondary`.

### 3.2 Shell de navegación y componentes compartidos
- **`src/components/Navbar.vue`**:
  - Sidebar Stitch con badge `Rápido` en *Agendar Cita*, contador en vivo `{n} crítico` en *Farmacia* y tarjeta inferior de estado `Oracle PL/SQL · Conectado · v2.0` (`LIVE`).
  - Topbar con breadcrumb dinámico, botón de búsqueda rápida `⌘K` y campana interactiva de notificaciones conectada a `GET /api/notificaciones` con navegación directa a la ruta de cada alerta.
- **Componentes actualizados**: `PageHeader.vue`, `StatCard.vue`, `StatusBadge.vue` (incluyendo estados `501` Programada y `502` Confirmada), `ConfirmDialog.vue` y `DemoRolePicker.vue`.

### 3.3 Vistas adaptadas exactamente a los modelos Stitch (incluyendo roles compartidos)
1. **`LoginView.vue` y `RegistroView.vue`**: diseño *Inicio de Sesión Zafiro* con tarjetas limpias, selector de roles demo para desarrollo y tokens `BASE DE GUIA`.
2. **`DashboardView.vue`** *(compartido por roles operativos/directivos y paciente)*:
   - Corrección de bug previo en conteo de estados (`503` = Atendida, `504` = Cancelada).
   - KPIs bento superiores, barras horizontales con degradado por especialidad médica, gráfica de dona Chart.js con 3 pills de leyenda, lista de próximas citas con avatares por iniciales y bloque de alertas de inventario con enlace directo a reposición en Farmacia.
3. **`GestionCitasView.vue`** *(Recepción, Médico, Admin y Paciente)*:
   - 4 KPI bento cards con barra inferior, filtros por fecha, estado y texto/documento (`documentoPaciente`), acciones rápidas (incluyendo botón `Atender` con redirección a `/historias?idCita=...`), modal de detalle, paginación, tira inferior *Guardia Médica Activa* y modal de Cancelación Masiva.
4. **`AgendasView.vue` y `AgendarCitaView.vue`**:
   - Layout Bento de 12 columnas: panel izquierdo de *Programación de Bloque* con filtro de Especialidad, chips rápidos de horario, badge `PL/SQL` y tarjeta *Reglas de Concurrencia Médica*; panel derecho con tabla paginada y tira *Guardia Médica Activa*.
5. **`HistoriaClinicaView.vue`** *(Médico, Admin y Paciente; sin botón Exportar)*:
   - Bento de 4 columnas con diagnósticos frecuentes, pestañas `Historias clínicas` e `Incapacidades`, barra de filtros (`Médico`, `Especialidad`, `Solo hoy`), tabla enriquecida (avatares, edad/género, usuario `@`, notas clínicas, paginación), soporte de parámetros `?idCita=` y `?q=`, y barra inferior de auditoría VPD / PL/SQL.
6. **`FarmaciaView.vue`** *(Farmacéutico, Admin y Paciente)*:
   - Cabecera *Bodega Central Activa*, botón `+ Ingreso de lote`, banner prioritario, 4 KPI bento cards, chips de cantidad rápida (`1`, `min(15, máx)`, `Todo`), tarjeta rápida de reposición para stock crítico, pestañas sincronizadas con `/api/farmacia/recetas?estado=...`, tablas paginadas, indicador `DB Sync OK` y vista filtrada para rol `PACIENTE`.
7. **`ReportesView.vue`** *(Admin y roles con acceso a analítica; sin botones Exportar)*:
   - Selectores de rango (`Mes actual`, `Trimestre`, `Año 2026`), 4 KPIs con barras de progreso, gráfica de barras Chart.js (`#4F46E5`, `#E11D48`, `#1E40AF`) y tabla paginada de actividad médica con búsqueda y avatares.
8. **`AuditoriaView.vue`** *(Admin; sin botón Exportar)*:
   - 4 mini-tarjetas bento, filtros en línea por `Tabla`, `Acción` y `Usuario` + filtro de fechas colapsable, tabla ordenable con resaltado de eventos `DELETE` y modal de *Snapshot PL/SQL*, paginación y nota forense.
9. **`AdminUsuariosView.vue`** *(Admin; sin opciones ni texto de importación/exportación CSV)*:
   - 4 tarjetas de resumen, pills rápidos por rol, alternador de vista `Lista / Cuadrícula`, tabla y tarjetas con avatares y badges de rol, paginación y 3 tarjetas informativas de seguridad, Oracle y VPD.

---

## 4. Verificaciones realizadas tras los cambios

- **Oracle 21c XE (`sqlplus`)**:
  - `PKG_NOTIFICACIONES` (`PACKAGE` y `PACKAGE BODY`), `TRG_AUDIT_CITAS_ESTADO` y `TRG_AUDIT_AGENDAS_ESTADO` compilados en estado `VALID` sin errores.
  - Pruebas de ejecución de `PKG_NOTIFICACIONES.fn_contar_stock_critico` (retornó `4`) y `PKG_NOTIFICACIONES.prc_obtener_notificaciones` para roles `104` (Admin), `103` (Farmacéutico) y `101` (Paciente) ejecutadas con éxito.
- **Backend (`citas-backend`)**:
  - `.\mvnw.cmd test`: `4` tests ejecutados, `0` fallos (`AuthSecurityUnitTests` + `CitasBackendApplicationTests` conectado a Oracle XE).
- **Frontend (`citas-frontend`)**:
  - `npm run build` (`vite build`): compilación exitosa de producción sin errores (`dist/` generado en `2.94s`).
