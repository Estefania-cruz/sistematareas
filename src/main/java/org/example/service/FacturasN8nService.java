package org.example.service;

import org.example.dto.ApiDtos.FacturaN8nRequest;
import org.example.dto.ApiDtos.FacturaN8nResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

@Service
public class FacturasN8nService {

    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${n8n.facturas.webhook-url}")
    private String webhookUrl;

    @Value("${n8n.facturas.api-key:}")
    private String apiKey;

    public FacturaN8nResponse ejecutarEnN8n(FacturaN8nRequest req) {
        if (!"SUPER_ADMIN".equalsIgnoreCase(req.solicitanteRol())) {
            return new FacturaN8nResponse(false, "Acceso denegado: solo SUPER_ADMIN puede operar facturas", null);
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (apiKey != null && !apiKey.isBlank()) {
            headers.set("X-N8N-API-KEY", apiKey);
        }

        Map<String, Object> body = Map.of(
                "accion", req.accion(),
                "solicitanteEmail", req.solicitanteEmail(),
                "solicitanteRol", req.solicitanteRol(),
                "payload", req.payload() != null ? req.payload() : Map.of()
        );

        var entity = new HttpEntity<>(body, headers);
        ResponseEntity<Object> resp = restTemplate.exchange(webhookUrl, HttpMethod.POST, entity, Object.class);

        return new FacturaN8nResponse(true, "Procesado por agente n8n", resp.getBody());
    }
}