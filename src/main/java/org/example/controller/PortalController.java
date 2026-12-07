package org.example.controller;

import org.example.dto.ApiDtos.AuthResponse;
import org.example.dto.ApiDtos.FacturaN8nRequest;
import org.example.dto.ApiDtos.FacturaN8nResponse;
import org.example.dto.ApiDtos.LoginRequest;
import org.example.dto.ApiDtos.ProyectoResponse;
import org.example.dto.ApiDtos.SolicitarTokenRequest;
import org.example.dto.ApiDtos.TareaRequest;
import org.example.dto.ApiDtos.TareaResponse;
import org.example.dto.ApiDtos.ValidarTokenRequest;
import org.example.service.AuthService;
import org.example.service.FacturasN8nService;
import org.example.service.TareaService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class PortalController {

    private final AuthService authService;
    private final TareaService tareaService;
    private final FacturasN8nService facturasN8nService;

    public PortalController(
            AuthService authService,
            TareaService tareaService,
            FacturasN8nService facturasN8nService
    ) {
        this.authService = authService;
        this.tareaService = tareaService;
        this.facturasN8nService = facturasN8nService;
    }

    @PostMapping("/auth/login")
    public ResponseEntity<AuthResponse> login(@RequestBody LoginRequest req) {
        return ResponseEntity.ok(authService.login(req));
    }

    @PostMapping("/auth/solicitar-token")
    public ResponseEntity<?> solicitarToken(@RequestBody SolicitarTokenRequest req) {
        return ResponseEntity.ok(authService.solicitarToken(req));
    }

    @PostMapping("/auth/validar-token")
    public ResponseEntity<?> validarToken(@RequestBody ValidarTokenRequest req) {
        return ResponseEntity.ok(authService.validarTokenYActualizarPassword(req));
    }

    @GetMapping("/proyectos")
    public ResponseEntity<List<ProyectoResponse>> proyectos() {
        return ResponseEntity.ok(tareaService.listarProyectos());
    }

    @PostMapping("/proyectos")
    public ResponseEntity<ProyectoResponse> crearProyecto(@RequestBody Map<String, Object> body) {
        ProyectoResponse creado = tareaService.crearProyecto(body);
        return ResponseEntity.status(HttpStatus.CREATED).body(creado);
    }

    @GetMapping("/tareas")
    public ResponseEntity<List<TareaResponse>> tareas(
            @RequestParam(required = false) UUID proyectoId,
            @RequestParam(required = false) String estado
    ) {
        return ResponseEntity.ok(tareaService.listarTareas(proyectoId, estado));
    }

    @PostMapping("/tareas")
    public ResponseEntity<TareaResponse> crearTarea(
            @RequestBody TareaRequest req,
            @RequestParam(required = false) UUID creadoPor
    ) {
        return ResponseEntity.ok(tareaService.crearTarea(req, creadoPor));
    }

    @PatchMapping("/tareas/{id}/estado")
    public ResponseEntity<Void> actualizarEstado(
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body,
            @RequestParam(required = false) String estadoParam,
            @RequestParam(required = false) Integer orden
    ) {
        String nuevoEstado = estadoParam;
        if ((nuevoEstado == null || nuevoEstado.isBlank()) && body != null && body.get("estado") != null) {
            nuevoEstado = String.valueOf(body.get("estado"));
        }
        tareaService.actualizarEstadoYOrden(id, nuevoEstado, orden);
        return ResponseEntity.ok().build();
    }



    @PostMapping("/facturas/n8n")
    public ResponseEntity<FacturaN8nResponse> facturasN8n(@RequestBody FacturaN8nRequest req) {
        return ResponseEntity.ok(facturasN8nService.ejecutarEnN8n(req));
    }

    @PutMapping("/proyectos/{id}")
    public ResponseEntity<ProyectoResponse> actualizarProyecto(
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body
    ) {
        return ResponseEntity.ok(tareaService.actualizarProyecto(id, body));
    }

    @DeleteMapping("/proyectos/{id}")
    public ResponseEntity<Void> eliminarProyecto(@PathVariable UUID id) {
        tareaService.eliminarProyecto(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/usuarios")
    public ResponseEntity<?> listarUsuarios() {
        return ResponseEntity.ok(tareaService.listarUsuarios());
    }

    @GetMapping("/facturas")
    public ResponseEntity<?> listarFacturas() {
        return ResponseEntity.ok(tareaService.listarFacturas());
    }
    @PostMapping("/usuarios")
    public ResponseEntity<?> crearUsuario(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(tareaService.crearUsuario(body));
    }

    @PutMapping("/usuarios")
    public ResponseEntity<?> actualizarUsuario(
            @RequestParam String emailActual,
            @RequestBody Map<String, Object> body
    ) {
        return ResponseEntity.ok(tareaService.actualizarUsuario(emailActual, body));
    }

    @DeleteMapping("/usuarios")
    public ResponseEntity<Void> eliminarUsuario(@RequestParam String email) {
        tareaService.eliminarUsuario(email);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/tareas/{id}")
    public ResponseEntity<Void> eliminarTarea(@PathVariable UUID id) {
        tareaService.eliminarTarea(id);
        return ResponseEntity.ok().build();
    }

    @PutMapping("/tareas/{id}")
    public ResponseEntity<Void> actualizarTareaDetalle(
            @PathVariable UUID id,
            @RequestBody Map<String, Object> body
    ) {
        String estado = body != null && body.get("estado") != null ? String.valueOf(body.get("estado")) : null;
        Integer orden = body != null && body.get("orden") instanceof Number n ? n.intValue() : null;
        String titulo = body != null && body.get("titulo") != null ? String.valueOf(body.get("titulo")) : null;
        String descripcion = body != null && body.get("descripcion") != null ? String.valueOf(body.get("descripcion")) : null;
        Object responsable = body != null ? (body.get("responsable") != null ? body.get("responsable") : body.get("asignadoA")) : null;
        Object fechaEntrega = body != null ? (body.get("fechaEntrega") != null ? body.get("fechaEntrega") : body.get("fecha_entrega")) : null;
        tareaService.actualizarTareaDetalle(id, estado, orden, titulo, descripcion, responsable, fechaEntrega);
        tareaService.actualizarTareaDetalle(id, estado, orden, titulo, descripcion, responsable);
        return ResponseEntity.ok().build();
    }
}