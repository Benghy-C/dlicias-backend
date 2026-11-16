package com.dliciasfastfood.services;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Sube las fotos de los productos a Supabase Storage (bucket público) y devuelve su enlace.
 * Con claves nuevas (sb_secret_…) basta el encabezado apikey; con las antiguas (JWT) también va Authorization.
 */
@Service
public class ImagenProductoService {

    private static final Map<String, String> EXTENSIONES = Map.of(
            "image/webp", "webp", "image/jpeg", "jpg", "image/png", "png");
    private static final long MAXIMO_BYTES = 4L * 1024 * 1024;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @Value("${app.storage.url:}")
    private String url;

    @Value("${app.storage.key:}")
    private String clave;

    @Value("${app.storage.bucket:productos}")
    private String bucket;

    public boolean configurado() {
        return url != null && !url.isBlank() && clave != null && !clave.isBlank();
    }

    public String subir(Integer idProducto, byte[] contenido, String tipo) {
        if (!configurado()) {
            throw new IllegalStateException("Falta configurar SUPABASE_URL y SUPABASE_SECRET_KEY para subir fotos.");
        }
        String extension = EXTENSIONES.get(tipo);
        if (extension == null) {
            throw new IllegalArgumentException("Formato no permitido. Usa JPG, PNG o WebP.");
        }
        if (contenido.length == 0 || contenido.length > MAXIMO_BYTES) {
            throw new IllegalArgumentException("La foto debe pesar menos de 4 MB.");
        }

        String base = url.replaceAll("/+$", "");
        String ruta = "producto-" + idProducto + "-" + System.currentTimeMillis() + "." + extension;
        HttpRequest.Builder solicitud = HttpRequest.newBuilder(URI.create(base + "/storage/v1/object/" + bucket + "/" + ruta))
                .timeout(Duration.ofSeconds(30))
                .header("apikey", clave)
                .header("Content-Type", tipo)
                .header("Cache-Control", "max-age=31536000")
                .header("x-upsert", "true")
                .POST(HttpRequest.BodyPublishers.ofByteArray(contenido));
        if (!clave.startsWith("sb_")) {
            solicitud.header("Authorization", "Bearer " + clave);
        }
        try {
            HttpResponse<String> respuesta = http.send(solicitud.build(), HttpResponse.BodyHandlers.ofString());
            if (respuesta.statusCode() / 100 != 2) {
                throw new IllegalStateException("Supabase rechazó la foto (" + respuesta.statusCode() + "): " + respuesta.body());
            }
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo conectar con Supabase Storage.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Subida interrumpida.", e);
        }
        return base + "/storage/v1/object/public/" + bucket + "/" + ruta;
    }
}
