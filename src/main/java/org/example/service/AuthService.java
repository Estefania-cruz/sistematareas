package org.example.service;

import org.example.dto.ApiDtos.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {

    private final JdbcTemplate jdbc;
    private final SecureRandom random = new SecureRandom();

    public AuthService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private String resolverRolPorCorreo(String email, String rolActual) {
        if ("amin@correo.com".equalsIgnoreCase(email.trim())) {
            return "SUPER_ADMIN";
        }
        return (rolActual != null && !rolActual.isBlank()) ? rolActual : "USER";
    }

    public AuthResponse login(LoginRequest req) {
        if (req == null || req.email() == null || req.email().isBlank()
                || req.password() == null || req.password().isBlank()) {
            return new AuthResponse(false, "Debes ingresar correo y contraseña", null, null);
        }

        String email = req.email().trim().toLowerCase();

        var rows = jdbc.queryForList("""
                SELECT id, nombre, email, rol::text AS rol, activo,
                       (password_hash = crypt(?, password_hash)) AS password_valida
                FROM usuarios
                WHERE LOWER(email) = ?
                """, req.password(), email);

        if (rows.isEmpty()) {
            return new AuthResponse(false, "Correo no registrado", null, null);
        }

        Map<String, Object> u = rows.get(0);
        boolean activo = Boolean.TRUE.equals(u.get("activo"));
        boolean valida = Boolean.TRUE.equals(u.get("password_valida"));

        if (!activo) {
            return new AuthResponse(false, "Usuario inactivo", null, null);
        }
        if (!valida) {
            return new AuthResponse(false, "Contraseña incorrecta", null, null);
        }

        UUID id = (UUID) u.get("id");
        String rolFinal = resolverRolPorCorreo(email, (String) u.get("rol"));

        jdbc.update("""
                UPDATE usuarios
                SET rol = ?::rol_usuario, ultimo_acceso = NOW(), actualizado_en = NOW()
                WHERE id = ?
                """, rolFinal, id);

        UsuarioResponse usuario = new UsuarioResponse(
                id,
                (String) u.get("nombre"),
                (String) u.get("email"),
                rolFinal,
                true
        );

        return new AuthResponse(
                true,
                "Inicio de sesión exitoso",
                "session_" + UUID.randomUUID(),
                usuario
        );
    }

    public Map<String, Object> solicitarToken(SolicitarTokenRequest req) {
        if (req == null || req.email() == null || req.email().isBlank()) {
            return Map.of("ok", false, "mensaje", "Debes ingresar un correo electrónico");
        }

        String email = req.email().trim().toLowerCase();
        var ids = jdbc.queryForList(
                "SELECT id FROM usuarios WHERE LOWER(email) = ? AND activo = TRUE",
                UUID.class,
                email
        );

        if (ids.isEmpty()) {
            return Map.of("ok", false, "mensaje", "No existe un usuario activo con ese correo");
        }

        UUID usuarioId = ids.get(0);
        String codigo = String.format("%06d", random.nextInt(1_000_000));
        String proposito = (req.proposito() == null || req.proposito().isBlank())
                ? "RECUPERAR_PASSWORD"
                : req.proposito().trim();

        jdbc.update("""
                UPDATE tokens_acceso SET usado = TRUE, usado_en = NOW()
                WHERE usuario_id = ? AND proposito = ? AND usado = FALSE
                """, usuarioId, proposito);

        jdbc.update("""
                INSERT INTO tokens_acceso (usuario_id, codigo_token, proposito, expira_en)
                VALUES (?, ?, ?, NOW() + INTERVAL '10 minutes')
                """, usuarioId, codigo, proposito);

        return Map.of(
                "ok", true,
                "mensaje", "Token generado correctamente",
                "codigoSimulado", codigo,
                "vigenciaMinutos", 10
        );
    }

    public Map<String, Object> validarTokenYActualizarPassword(ValidarTokenRequest req) {
        if (req == null || req.email() == null || req.email().isBlank()
                || req.codigoToken() == null || req.codigoToken().isBlank()) {
            return Map.of("ok", false, "mensaje", "Debes ingresar el correo y el código token");
        }

        String email = req.email().trim().toLowerCase();
        String codigo = req.codigoToken().trim();

        var rows = jdbc.queryForList("""
                SELECT t.id AS token_id, u.id AS usuario_id
                FROM tokens_acceso t
                JOIN usuarios u ON u.id = t.usuario_id
                WHERE LOWER(u.email) = ?
                  AND t.codigo_token = ?
                  AND t.usado = FALSE
                  AND t.expira_en > NOW()
                ORDER BY t.creado_en DESC
                LIMIT 1
                """, email, codigo);

        if (rows.isEmpty()) {
            return Map.of("ok", false, "mensaje", "Token inválido, expirado o ya utilizado");
        }

        UUID tokenId = (UUID) rows.get(0).get("token_id");
        UUID usuarioId = (UUID) rows.get(0).get("usuario_id");

        jdbc.update("UPDATE tokens_acceso SET usado = TRUE, usado_en = NOW() WHERE id = ?", tokenId);

        if (req.nuevaPassword() != null && !req.nuevaPassword().isBlank()) {
            jdbc.update("""
                    UPDATE usuarios
                    SET password_hash = crypt(?, gen_salt('bf')), actualizado_en = NOW()
                    WHERE id = ?
                    """, req.nuevaPassword(), usuarioId);
        }

        return Map.of("ok", true, "mensaje", "Token validado correctamente");
    }
}