package com.dliciasfastfood.integrations;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

@Service
public class ConsultaDocumentoClient {

    private static final String VALIDO = "valido";
    private static final String MENSAJE = "mensaje";

    private static final ParameterizedTypeReference<Map<String, Object>> RESPUESTA_DOCUMENTO =
            new ParameterizedTypeReference<>() {};

    @Value("${decolecta.api.key}")
    private String decolectaApiKey;

    @Value("${decolecta.reniec.url}")
    private String reniecUrl;

    @Value("${decolecta.sunat.ruc.url}")
    private String sunatRucUrl;

    private final RestTemplate restTemplate = new RestTemplate();

    public Map<String, Object> consultarDocumento(String tipo, String numeroDocumento) {
        String urlBase = switch (tipo) {
            case "DNI" -> reniecUrl;
            case "RUC" -> sunatRucUrl;
            default -> null;
        };

        if (urlBase == null) {
            return Map.of(VALIDO, false, MENSAJE, "Tipo de documento no soportado.");
        }

        String urlCompleta = urlBase + numeroDocumento;

        HttpHeaders headers = new HttpHeaders();
        headers.set("Content-Type", "application/json");
        headers.set("Authorization", "Bearer " + this.decolectaApiKey);

        try {

            ResponseEntity<Map<String, Object>> response = restTemplate.exchange(
                    urlCompleta, HttpMethod.GET, new HttpEntity<>(headers), RESPUESTA_DOCUMENTO);

            if (response.getStatusCode().is2xxSuccessful()) {
                return Map.of(VALIDO, true, "data", response.getBody());
            }

        } catch (HttpClientErrorException e) {

            String mensaje = (e.getStatusCode() == HttpStatus.NOT_FOUND) ? tipo + " no existe."
                    : "Documento inválido o error en la consulta.";

            return Map.of(VALIDO, false, MENSAJE, mensaje);

        } catch (Exception e) {
            return Map.of(VALIDO, false, MENSAJE, "Error al comunicarse con la API de Decolecta.");
        }

        return Map.of(VALIDO, false, MENSAJE, "Respuesta inesperada.");
    }
}
