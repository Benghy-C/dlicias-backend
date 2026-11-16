package com.dliciasfastfood.integrations;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Map;

@Component
public class NiubizClient {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(NiubizClient.class);
    private static final String CURRENCY = "PEN";
    private final RestTemplate http;
    private final boolean enabled;
    private final String securityUrl;
    private final String sessionUrl;
    private final String authorizationUrl;
    private final String merchantId;
    private final String user;
    private final String password;

    public NiubizClient(
            @Value("${app.payments.niubiz-enabled}") boolean enabled,
            @Value("${niubiz.url.security}") String securityUrl,
            @Value("${niubiz.url.session}") String sessionUrl,
            @Value("${niubiz.url.authorization}") String authorizationUrl,
            @Value("${niubiz.merchant.id}") String merchantId,
            @Value("${niubiz.user}") String user,
            @Value("${niubiz.password}") String password) {
        this.enabled = enabled;
        this.securityUrl = securityUrl;
        this.sessionUrl = sessionUrl;
        this.authorizationUrl = authorizationUrl;
        this.merchantId = merchantId;
        this.user = user;
        this.password = password;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(15_000);
        http = new RestTemplate(factory);
    }

    public boolean disponible() {
        return enabled && !merchantId.isBlank() && !user.isBlank() && !password.isBlank();
    }

    public String crearSesion(BigDecimal monto, String ip) {
        JsonNode respuesta = post(sessionUrl, Map.of(
                "channel", "web",
                "amount", monto,
                "antifraud", Map.of("clientIp", ip)));
        String sessionKey = respuesta.path("sessionKey").asString("");
        if (sessionKey.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Niubiz no devolvió una sesión de pago");
        }
        return sessionKey;
    }

    public String merchantId() {
        return merchantId;
    }

    public String autorizar(Integer idPedido, BigDecimal monto, String transactionToken) {
        JsonNode orden = post(authorizationUrl, Map.of(
                "channel", "web",
                "captureType", "manual",
                "countable", true,
                "order", Map.of("purchaseNumber", idPedido.toString(),
                        "amount", monto, "currency", CURRENCY, "tokenId", transactionToken))).path("order");

        String transactionId = orden.path("transactionId").asString("");
        String actionCode = orden.path("actionCode").asString("sin código");
        JsonNode montoAutorizado = orden.path("authorizedAmount");
        if (!"000".equals(actionCode)
                || !idPedido.toString().equals(orden.path("purchaseNumber").asString(""))
                || !CURRENCY.equals(orden.path("currency").asString(""))
                || !montoAutorizado.isNumber()
                || monto.compareTo(montoAutorizado.decimalValue()) != 0
                || transactionId.isBlank()) {
            log.warn("Respuesta de autorización Niubiz incompatible para el pedido {}. Código de acción: {}",
                    idPedido, codigoSeguro(actionCode));
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Niubiz no confirmó el pago del pedido");
        }
        return transactionId;
    }

    private JsonNode post(String url, Map<String, ?> datos) {
        if (!disponible()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Pago en línea no disponible");
        }
        try {
            var credenciales = new HttpHeaders();
            credenciales.setBasicAuth(user, password);
            String token = http.exchange(securityUrl, HttpMethod.GET, new HttpEntity<>(credenciales), String.class)
                    .getBody();
            if (token == null || token.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Niubiz no otorgó acceso");
            }

            var headers = new HttpHeaders();
            headers.set(HttpHeaders.AUTHORIZATION, token.trim());
            headers.setContentType(MediaType.APPLICATION_JSON);
            JsonNode respuesta = http.postForObject(url + merchantId, new HttpEntity<>(datos, headers), JsonNode.class);
            if (respuesta == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Niubiz devolvió una respuesta vacía");
            }
            return respuesta;
        } catch (RestClientResponseException e) {
            String codigo = "";
            try {
                JsonNode error = new ObjectMapper().readTree(e.getResponseBodyAsByteArray());
                codigo = error.path("data").path("ACTION_CODE").asString("");
            } catch (JacksonException ignored) {
                // La pasarela también puede responder sin JSON.
            }
            log.warn("Niubiz respondió HTTP {} con código de acción {}", e.getStatusCode().value(), codigoSeguro(codigo));
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "No se pudo validar la operación con Niubiz");
        } catch (RestClientException e) {
            log.warn("No se pudo conectar con Niubiz: {}", e.getClass().getSimpleName());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "No se pudo validar la operación con Niubiz");
        }
    }

    private String codigoSeguro(String codigo) {
        return codigo.matches("[0-9]{3}") ? codigo : "no disponible";
    }
}
