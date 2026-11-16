package com.dliciasfastfood.services;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CoberturaEntregaService {
    private final RestTemplate rutas;
    private final String url;
    private final double latitudLocal;
    private final double longitudLocal;
    private final int limiteMetros;
    private final ObjectMapper json;

    public CoberturaEntregaService(@Value("${entrega.rutas.url}") String url,
            @Value("${entrega.local.latitud}") double latitudLocal,
            @Value("${entrega.local.longitud}") double longitudLocal,
            @Value("${entrega.limite-metros}") int limiteMetros, ObjectMapper json) {
        this.url = url;
        this.latitudLocal = latitudLocal;
        this.longitudLocal = longitudLocal;
        this.limiteMetros = limiteMetros;
        this.json = json;
        var conexion = new SimpleClientHttpRequestFactory();
        conexion.setConnectTimeout(2500);
        conexion.setReadTimeout(4000);
        rutas = new RestTemplate(conexion);
    }

    public Resultado consultar(Double latitud, Double longitud) {
        if (latitud == null || longitud == null || !Double.isFinite(latitud) || !Double.isFinite(longitud)
                || Math.abs(latitud) > 90 || Math.abs(longitud) > 180) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Marca el punto de entrega en el mapa.");
        }
        // Una ruta nunca puede ser más corta que la distancia directa entre los puntos.
        double latDelta = Math.toRadians(latitud - latitudLocal);
        double lonDelta = Math.toRadians(longitud - longitudLocal);
        double a = Math.pow(Math.sin(latDelta / 2), 2) + Math.cos(Math.toRadians(latitudLocal))
                * Math.cos(Math.toRadians(latitud)) * Math.pow(Math.sin(lonDelta / 2), 2);
        if (12_742_000 * Math.asin(Math.sqrt(Math.min(1, a))) > limiteMetros) {
            return new Resultado(false, null);
        }

        URI ruta = URI.create(url + longitudLocal + "," + latitudLocal + ";" + longitud + "," + latitud
                + "?overview=false&radiuses=80;80");
        JsonNode respuesta;
        try {
            respuesta = rutas.getForObject(ruta, JsonNode.class);
        } catch (HttpClientErrorException.BadRequest error) {
            try {
                respuesta = json.readTree(error.getResponseBodyAsByteArray());
            } catch (JacksonException invalida) {
                respuesta = null;
            }
        } catch (RestClientException error) {
            respuesta = null;
        }
        String codigo = respuesta == null ? "" : respuesta.path("code").asString("");
        if ("NoRoute".equals(codigo) || "NoSegment".equals(codigo)) {
            return new Resultado(false, null);
        }
        if ("Ok".equals(codigo)) {
            double distancia = respuesta.path("routes").path(0).path("distance").asDouble(Double.NaN);
            if (Double.isFinite(distancia) && distancia >= 0) {
                return new Resultado(distancia <= limiteMetros, (int) Math.round(distancia));
            }
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "No pudimos verificar la cobertura. Intenta de nuevo.");
    }

    public record Resultado(boolean disponible, Integer distanciaMetros) {}
}
