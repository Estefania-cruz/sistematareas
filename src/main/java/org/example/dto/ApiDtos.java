package org.example.dto;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

public class ApiDtos {

    public record LoginRequest(String email, String password) {}

    public record SolicitarTokenRequest(String email, String proposito) {}

    public record ValidarTokenRequest(String email, String codigoToken, String nuevaPassword) {}

    public record UsuarioResponse(
            UUID id,
            String nombre,
            String email,
            String rol,
            boolean activo
    ) {}

    public record AuthResponse(
            boolean ok,
            String mensaje,
            String tokenSimulado,
            UsuarioResponse usuario
    ) {}

    public record ProyectoResponse(
            UUID id,
            String clave,
            String nombre,
            String descripcion,
            String colorHex
    ) {}

    public record TareaRequest(
            UUID proyectoId,
            String titulo,
            String descripcion,
            String estado,
            String prioridad,
            Integer ordenColumna,
            LocalDate fechaEntrega,
            UUID asignadoA
    ) {}

    public record TareaResponse(
            UUID id,
            UUID proyectoId,
            String proyectoClave,
            String proyectoNombre,
            String titulo,
            String descripcion,
            String estado,
            String prioridad,
            Integer ordenColumna,
            LocalDate fechaEntrega,
            UUID asignadoA,
            String asignadoNombre
    ) {}

    public record FacturaN8nRequest(
            String accion,
            String solicitanteEmail,
            String solicitanteRol,
            Map<String, Object> payload
    ) {}

    public record FacturaN8nResponse(
            boolean ok,
            String mensaje,
            Object datos
    ) {}
}
