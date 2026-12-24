package org.example.service;

import org.example.dto.ApiDtos.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class TareaService {

    private final JdbcTemplate jdbc;

    public TareaService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<ProyectoResponse> listarProyectos() {
        return jdbc.query("""
                SELECT id, clave, nombre, descripcion, color_hex
                FROM proyectos
                WHERE activo = TRUE
                ORDER BY nombre ASC
                """, (rs, rowNum) -> new ProyectoResponse(
                UUID.fromString(rs.getString("id")),
                rs.getString("clave"),
                rs.getString("nombre"),
                rs.getString("descripcion"),
                rs.getString("color_hex")
        ));
    }

    public ProyectoResponse crearProyecto(Map<String, Object> body) {
        String nombre = body != null && body.get("nombre") != null
                ? String.valueOf(body.get("nombre")).trim()
                : "";
        if (nombre.isEmpty()) {
            throw new IllegalArgumentException("El nombre del proyecto es obligatorio");
        }

        String descripcion = body != null && body.get("descripcion") != null
                ? String.valueOf(body.get("descripcion")).trim()
                : "";

        String responsable = body != null && body.get("responsable") != null
                ? String.valueOf(body.get("responsable")).trim()
                : null;

        String prioridad = body != null && body.get("prioridad") != null && !String.valueOf(body.get("prioridad")).isBlank()
                ? String.valueOf(body.get("prioridad")).trim().toUpperCase(Locale.ROOT)
                : "MEDIA";

        Date fechaInicio = parseSqlDate(body != null ? body.get("fechaInicio") : null);
        Date fechaCierre = parseSqlDate(body != null ? body.get("fechaCierreEstimada") : null);

        String claveBase = nombre.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_|_$", "");
        if (claveBase.isBlank()) {
            claveBase = "proyecto";
        }
        String clave = claveBase.length() > 45 ? claveBase.substring(0, 45) : claveBase;

        String colorHex = "#0F766E";

        UUID nuevoId = jdbc.queryForObject("""
                INSERT INTO proyectos (
                    clave, nombre, descripcion, color_hex, activo,
                    responsable, prioridad, fecha_inicio, fecha_cierre_estimada
                )
                VALUES (?, ?, ?, ?, TRUE, ?, ?, ?, ?)
                RETURNING id
                """, UUID.class,
                clave,
                nombre,
                descripcion,
                colorHex,
                (responsable != null && !responsable.isBlank()) ? responsable : null,
                prioridad,
                fechaInicio,
                fechaCierre
        );

        return new ProyectoResponse(nuevoId, clave, nombre, descripcion, colorHex);
    }

    private Date parseSqlDate(Object value) {
        if (value == null) {
            return null;
        }
        String str = String.valueOf(value).trim();
        if (str.isEmpty()) {
            return null;
        }
        try {
            return Date.valueOf(LocalDate.parse(str.substring(0, Math.min(10, str.length()))));
        } catch (Exception ex) {
            return null;
        }
    }

    public List<TareaResponse> listarTareas(UUID proyectoId, String estado) {
        StringBuilder sql = new StringBuilder("""
                SELECT t.id, t.proyecto_id, p.clave AS proyecto_clave, p.nombre AS proyecto_nombre,
                       t.titulo, t.descripcion, t.estado::text AS estado, t.prioridad::text AS prioridad,
                       t.orden_columna, t.fecha_entrega, t.asignado_a,
                       u.nombre AS asignado_nombre
                FROM tareas t
                JOIN proyectos p ON p.id = t.proyecto_id
                LEFT JOIN usuarios u ON u.id = t.asignado_a
                WHERE 1=1
                """);

        List<Object> params = new ArrayList<>();
        if (proyectoId != null) {
            sql.append(" AND t.proyecto_id = ?");
            params.add(proyectoId);
        }
        if (estado != null && !estado.isBlank() && !"TODAS".equalsIgnoreCase(estado)) {
            sql.append(" AND t.estado::text = ?");
            params.add(estado.trim().toUpperCase(Locale.ROOT));
        }
        sql.append(" ORDER BY t.orden_columna ASC, t.creado_en DESC");

        return jdbc.query(sql.toString(), (rs, rowNum) -> {
            Date fechaSql = rs.getDate("fecha_entrega");
            LocalDate fechaEntrega = fechaSql != null ? fechaSql.toLocalDate() : null;
            String asignadoStr = rs.getString("asignado_a");
            String asignadoNombre = rs.getString("asignado_nombre");

            return new TareaResponse(
                    UUID.fromString(rs.getString("id")),
                    UUID.fromString(rs.getString("proyecto_id")),
                    rs.getString("proyecto_clave"),
                    rs.getString("proyecto_nombre"),
                    rs.getString("titulo"),
                    rs.getString("descripcion"),
                    rs.getString("estado"),
                    rs.getString("prioridad"),
                    rs.getInt("orden_columna"),
                    fechaEntrega,
                    asignadoStr != null ? UUID.fromString(asignadoStr) : null,
                    asignadoNombre
            );
        }, params.toArray());
    }

    public TareaResponse crearTarea(TareaRequest req, UUID creadoPor) {
        String estado = (req.estado() == null || req.estado().isBlank()) ? "PENDIENTE" : req.estado().toUpperCase(Locale.ROOT);
        String prioridad = (req.prioridad() == null || req.prioridad().isBlank()) ? "MEDIA" : req.prioridad().toUpperCase(Locale.ROOT);
        int orden = req.ordenColumna() != null ? req.ordenColumna() : 1;

        UUID nuevaId = jdbc.queryForObject("""
                INSERT INTO tareas (proyecto_id, titulo, descripcion, estado, prioridad, orden_columna, fecha_entrega, asignado_a, creado_por)
                VALUES (?, ?, ?, ?::estado_tarea, ?::prioridad_tarea, ?, ?, ?, ?)
                RETURNING id
                """, UUID.class,
                req.proyectoId(),
                req.titulo(),
                req.descripcion(),
                estado,
                prioridad,
                orden,
                req.fechaEntrega() != null ? Date.valueOf(req.fechaEntrega()) : null,
                req.asignadoA(),
                creadoPor
        );

        return listarTareas(null, null).stream()
                .filter(t -> t.id().equals(nuevaId))
                .findFirst()
                .orElseThrow();
    }

    public void actualizarEstadoYOrden(UUID tareaId, String nuevoEstado, Integer nuevoOrden) {
        String estadoNormalizado = (nuevoEstado == null || nuevoEstado.isBlank()) ? "PENDIENTE" : nuevoEstado.trim().toUpperCase(Locale.ROOT);

        jdbc.update("""
                UPDATE tareas
                SET estado = ?::estado_tarea,
                    orden_columna = COALESCE(?, orden_columna),
                    actualizado_en = NOW()
                WHERE id = ?
                """, estadoNormalizado, nuevoOrden, tareaId);
    }

    public void eliminarTarea(UUID tareaId) {
        jdbc.update("DELETE FROM tareas WHERE id = ?", tareaId);
    }

    public ProyectoResponse actualizarProyecto(UUID id, Map<String, Object> body) {
        String nombre = body != null && body.get("nombre") != null
                ? String.valueOf(body.get("nombre")).trim()
                : "";
        if (nombre.isEmpty()) {
            throw new IllegalArgumentException("El nombre del proyecto es obligatorio");
        }
        String descripcion = body.get("descripcion") != null ? String.valueOf(body.get("descripcion")).trim() : "";
        String responsable = body.get("responsable") != null ? String.valueOf(body.get("responsable")).trim() : null;
        String prioridad = body.get("prioridad") != null && !String.valueOf(body.get("prioridad")).isBlank()
                ? String.valueOf(body.get("prioridad")).trim().toUpperCase(Locale.ROOT)
                : "MEDIA";
        Date fechaInicio = parseSqlDate(body.get("fechaInicio"));
        Date fechaCierre = parseSqlDate(body.get("fechaCierreEstimada"));

        jdbc.update("""
                UPDATE proyectos
                SET nombre = ?,
                    descripcion = ?,
                    responsable = ?,
                    prioridad = ?,
                    fecha_inicio = ?,
                    fecha_cierre_estimada = ?,
                    actualizado_en = NOW()
                WHERE id = ?
                """, nombre, descripcion, responsable, prioridad, fechaInicio, fechaCierre, id);

        return new ProyectoResponse(id, nombre.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_"), nombre, descripcion, "#0F766E");
    }

    public void eliminarProyecto(UUID id) {
        jdbc.update("DELETE FROM proyectos WHERE id = ?", id);
    }

    public List<?> listarUsuarios() {
        return jdbc.queryForList("""
                SELECT nombre, email,
                       COALESCE(rol::text, CASE WHEN LOWER(email) = 'amin@correo.com' THEN 'Super Admin' ELSE 'Usuario Normal' END) AS rol,
                       COALESCE(permisos, CASE WHEN LOWER(email) = 'amin@correo.com' THEN 'Facturación, Tareas y Usuarios' ELSE 'Solo Portal de Tareas' END) AS permisos
                FROM usuarios
                ORDER BY nombre ASC
                """);
    }

    public List<?> listarFacturas() {
        try {
            return jdbc.queryForList("SELECT * FROM facturas");
        } catch (Exception ex) {
            return List.of();
        }
    }
    public Map<String, Object> crearUsuario(Map<String, Object> body) {
        String nombre = body != null && body.get("nombre") != null
                ? String.valueOf(body.get("nombre")).trim()
                : "";
        String email = body != null && body.get("email") != null
                ? String.valueOf(body.get("email")).trim().toLowerCase(Locale.ROOT)
                : "";
        String password = body != null && body.get("password") != null && !String.valueOf(body.get("password")).isBlank()
                ? String.valueOf(body.get("password")).trim()
                : "123456";
        String rolTexto = body != null && body.get("rol") != null && !String.valueOf(body.get("rol")).isBlank()
                ? String.valueOf(body.get("rol")).trim()
                : (email.equals("amin@correo.com") ? "SUPER_ADMIN" : "USER");
        String permisos = body != null && body.get("permisos") != null && !String.valueOf(body.get("permisos")).isBlank()
                ? String.valueOf(body.get("permisos")).trim()
                : (("Super Admin".equalsIgnoreCase(rolTexto) || "SUPER_ADMIN".equalsIgnoreCase(rolTexto))
                   ? "Facturación, Tareas y Usuarios"
                   : "Solo Portal de Tareas");

        if (nombre.isEmpty() || email.isEmpty()) {
            throw new IllegalArgumentException("Nombre y correo son obligatorios");
        }

        String valorEnumRol = ("Super Admin".equalsIgnoreCase(rolTexto) || "SUPER_ADMIN".equalsIgnoreCase(rolTexto))
                ? "SUPER_ADMIN"
                : "USER";

        UUID nuevoId = jdbc.queryForObject("""
                INSERT INTO usuarios (nombre, email, password_hash, rol, permisos, activo)
                VALUES (?, ?, ?, ?::rol_usuario, ?, TRUE)
                RETURNING id
                """, UUID.class, nombre, email, password, valorEnumRol, permisos);

        return Map.of(
                "id", nuevoId,
                "nombre", nombre,
                "email", email,
                "rol", valorEnumRol,
                "permisos", permisos
        );
    }

    public Map<String, Object> actualizarUsuario(String emailActual, Map<String, Object> body) {
        String nuevoNombre = body != null && body.get("nombre") != null
                ? String.valueOf(body.get("nombre")).trim()
                : "";
        String nuevoEmail = body != null && body.get("email") != null
                ? String.valueOf(body.get("email")).trim().toLowerCase(Locale.ROOT)
                : emailActual;
        String rolTexto = body != null && body.get("rol") != null && !String.valueOf(body.get("rol")).isBlank()
                ? String.valueOf(body.get("rol")).trim()
                : "USER";
        String nuevosPermisos = body != null && body.get("permisos") != null && !String.valueOf(body.get("permisos")).isBlank()
                ? String.valueOf(body.get("permisos")).trim()
                : (("Super Admin".equalsIgnoreCase(rolTexto) || "SUPER_ADMIN".equalsIgnoreCase(rolTexto))
                   ? "Facturación, Tareas y Usuarios"
                   : "Solo Portal de Tareas");

        if (nuevoNombre.isEmpty() || nuevoEmail.isEmpty()) {
            throw new IllegalArgumentException("Nombre y correo son obligatorios");
        }

        String valorEnumRol = ("Super Admin".equalsIgnoreCase(rolTexto) || "SUPER_ADMIN".equalsIgnoreCase(rolTexto))
                ? "SUPER_ADMIN"
                : "USER";

        jdbc.update("""
                UPDATE usuarios
                SET nombre = ?,
                    email = ?,
                    rol = ?::rol_usuario,
                    permisos = ?
                WHERE LOWER(email) = LOWER(?)
                """, nuevoNombre, nuevoEmail, valorEnumRol, nuevosPermisos, emailActual);

        return Map.of(
                "nombre", nuevoNombre,
                "email", nuevoEmail,
                "rol", valorEnumRol,
                "permisos", nuevosPermisos
        );
    }

    public void eliminarUsuario(String email) {
        jdbc.update("DELETE FROM usuarios WHERE LOWER(email) = LOWER(?)", email);
    }

    private UUID resolverUsuarioId(Object valorResponsable) {
        if (valorResponsable == null) {
            return null;
        }
        String texto = String.valueOf(valorResponsable).trim();
        if (texto.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(texto);
        } catch (IllegalArgumentException ignored) {
            List<UUID> ids = jdbc.query(
                    """
                    SELECT id FROM usuarios
                    WHERE LOWER(nombre) = LOWER(?) OR LOWER(email) = LOWER(?)
                    LIMIT 1
                    """,
                    (rs, rowNum) -> UUID.fromString(rs.getString("id")),
                    texto,
                    texto
            );
            return ids.isEmpty() ? null : ids.get(0);
        }
    }

    public void actualizarTareaDetalle(UUID tareaId, String nuevoEstado, Integer nuevoOrden, String titulo, String descripcion, Object responsable) {
String estadoNormalizado = (nuevoEstado == null || nuevoEstado.isBlank()) ? "PENDIENTE" : nuevoEstado.trim().toUpperCase(Locale.ROOT);
        UUID asignadoUuid = resolverUsuarioId(responsable);

        jdbc.update("""
                UPDATE tareas
                SET estado = ?::estado_tarea,
                    orden_columna = COALESCE(?, orden_columna),
                    titulo = COALESCE(?, titulo),
                    descripcion = COALESCE(?, descripcion),
                    asignado_a = COALESCE(?, asignado_a),
                    actualizado_en = NOW()
                WHERE id = ?
                """, estadoNormalizado, nuevoOrden, titulo, descripcion, asignadoUuid, tareaId);
    }

    public void actualizarTareaDetalle(
            UUID tareaId,
            String nuevoEstado,
            Integer nuevoOrden,
            String titulo,
            String descripcion,
            Object responsable,
            Object fechaEntrega
    ) {
        String estadoNormalizado = (nuevoEstado == null || nuevoEstado.isBlank())
                ? "PENDIENTE"
                : nuevoEstado.trim().toUpperCase(Locale.ROOT);
        UUID asignadoUuid = resolverUsuarioId(responsable);
        Date fechaSql = parseSqlDate(fechaEntrega);

        jdbc.update("""
            UPDATE tareas
            SET estado = ?::estado_tarea,
                orden_columna = COALESCE(?, orden_columna),
                titulo = COALESCE(?, titulo),
                descripcion = COALESCE(?, descripcion),
                asignado_a = COALESCE(?, asignado_a),
                fecha_entrega = COALESCE(?, fecha_entrega),
                actualizado_en = NOW()
            WHERE id = ?
            """, estadoNormalizado, nuevoOrden, titulo, descripcion, asignadoUuid, fechaSql, tareaId);
    }

    private String normalizarEstadoTarea(String estado) {
    if (estado == null || estado.isBlank()) {
        return "PENDIENTE";
    }
    String limpio = estado.trim().toUpperCase(Locale.ROOT)
            .replace('Á', 'A')
            .replace('É', 'E')
            .replace('Í', 'I')
            .replace('Ó', 'O')
            .replace('Ú', 'U')
            .replace(' ', '_');

    return switch (limpio) {
        case "COMPLETADA", "COMPLETADO", "COMPLETADAS", "COMPLETADOS", "FINALIZADA", "FINALIZADO" -> "COMPLETADO";
        case "EN_PROCESO", "EN_PROGRESO", "PROGRESO" -> "EN_PROGRESO";
        case "POR_HACER", "TODO", "NUEVA", "NUEVO" -> "POR_HACER";
        case "PENDIENTE", "PENDIENTES" -> "PENDIENTE";
        default -> limpio;
    };
}

}
