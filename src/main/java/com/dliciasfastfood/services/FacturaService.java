package com.dliciasfastfood.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.dliciasfastfood.entities.Cliente;
import com.dliciasfastfood.entities.DetallePedido;
import com.dliciasfastfood.entities.Pedido;
import com.dliciasfastfood.entities.SerieContador;
import com.dliciasfastfood.repositories.PedidoRepository;
import com.dliciasfastfood.repositories.SerieContadorRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class FacturaService {

    private static final String CLIENTE_TIPO_DOCUMENTO = "cliente_tipo_de_documento";
    private static final String CLIENTE_NUMERO_DOCUMENTO = "cliente_numero_de_documento";
    private static final String CLIENTE_DENOMINACION = "cliente_denominacion";
    private static final String TOTAL = "total";

    private static final Logger LOG = LoggerFactory.getLogger(FacturaService.class);

    /** Nubefact pide la fecha de emisión como DD-MM-AAAA. */
    private static final DateTimeFormatter FECHA_NUBEFACT = DateTimeFormatter.ofPattern("dd-MM-yyyy");

    /** Datos del comprador de una boleta que el cajero ingresa en caja (tipo SUNAT: 1 = DNI, 4 = CE). */
    public record Adquirente(int tipoSunat, String numero, String nombre) {
    }

    /** Comprobante emitido: número (BBB1-000123), enlace al PDF y si ya existía antes de este cobro. */
    public record ComprobanteEmitido(String numero, String pdf, boolean yaExistia) {
        public ComprobanteEmitido(String numero, String pdf) {
            this(numero, pdf, false);
        }
    }

    /** Nubefact no emitió el comprobante; el mensaje explica el motivo para mostrarlo al cajero. */
    public static class ComprobanteNoEmitido extends RuntimeException {
        public ComprobanteNoEmitido(String mensaje) {
            super(mensaje);
        }
    }

    @Value("${nubefact.api.url}")
    private String nubefactApiBaseUrl;

    @Value("${nubefact.api.ruc}")
    private String nubefactApiRuc;

    @Value("${nubefact.api.token.header}")
    private String nubefactApiTokenHeader;

    private final RestTemplate restTemplate;

    private final EmailService emailService;

    private final SerieContadorRepository serieContadorRepository;

    @org.springframework.beans.factory.annotation.Autowired
    private PedidoRepository pedidoRepository;

    public FacturaService(RestTemplate restTemplate,
            EmailService emailService,
            SerieContadorRepository serieContadorRepository) {
        this.restTemplate = restTemplate;
        this.emailService = emailService;
        this.serieContadorRepository = serieContadorRepository;
    }

    @Async
    @Transactional
    public void generarComprobante(Pedido pedido, List<DetallePedido> detalles, Integer idTipoComprobante,
            String metodoPago) {

        LOG.debug("Iniciando la generación del comprobante para el pedido {}.", pedido.getId());
        if (yaTieneComprobante(pedido)) {
            LOG.info("El pedido {} ya tiene el comprobante {}; no se emite otro.", pedido.getId(),
                    pedido.getComprobanteNumero());
            return;
        }
        Integer codigoNubefact;
        String serie;

        if (idTipoComprobante != null && idTipoComprobante.equals(2)) {
            // FACTURA
            codigoNubefact = 1;
            serie = "FFF1";
        } else {
            // BOLETA
            codigoNubefact = 2;
            serie = "BBB1";
        }

        Integer nuevoNumero;
        SerieContador contador = null;

        try {
            contador = serieContadorRepository.findBySerie(serie)
                    .orElseThrow(
                            () -> new RuntimeException("Error: La serie " + serie + " no existe en la base de datos."));
            nuevoNumero = contador.getUltimoNumero() + 1;
        } catch (RuntimeException e) {
            LOG.warn("No se pudo numerar el comprobante: {}", e.getClass().getSimpleName());
            return;
        }

        // Construccion del JSON para NubeFact
        String urlFinal = nubefactApiBaseUrl + nubefactApiRuc;
        LocalDate hoy = LocalDate.now(ZoneId.systemDefault());
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd-MM-yyyy");
        String fechaFormateada = hoy.format(formatter);

        Map<String, Object> jsonBody = new HashMap<>();
        jsonBody.put("operacion", "generar_comprobante");
        jsonBody.put("tipo_de_comprobante", codigoNubefact);
        jsonBody.put("serie", serie);
        jsonBody.put("numero", nuevoNumero);
        jsonBody.put("sunat_transaction", 1);
        jsonBody.put("fecha_de_emision", fechaFormateada);
        jsonBody.put("moneda", 1);

        // Datos del cliente (RUC real para factura, documento del cliente para boleta)
        Cliente cliente = pedido.getCliente();
        if (codigoNubefact.equals(1) && (pedido.getRucFactura() == null || pedido.getRucFactura().isBlank())) {
            LOG.warn("Pedido {}: se pidió factura sin RUC; no se emite el comprobante.", pedido.getId());
            return;
        }
        ponerDatosAdquirente(jsonBody, pedido, codigoNubefact);
        jsonBody.put("cliente_email", cliente.getCorreo());

        // Totales
        double totalConIgv = pedido.getTotalPedido();
        double totalSinIgv = totalConIgv / 1.18;
        double totalIgv = totalConIgv - totalSinIgv;

        jsonBody.put(TOTAL, Math.round(totalConIgv * 100.0) / 100.0);
        jsonBody.put("total_gravada", Math.round(totalSinIgv * 100.0) / 100.0);
        jsonBody.put("total_igv", Math.round(totalIgv * 100.0) / 100.0);

        // Items
        List<Map<String, Object>> items = new ArrayList<>();
        for (DetallePedido det : detalles) {
            Map<String, Object> item = new HashMap<>();
            double itemTotalConIgv = det.getSubtotal().doubleValue();
            double itemPrecioUnitario = itemTotalConIgv / det.getCantidad();
            double itemValorUnitario = itemPrecioUnitario / 1.18;
            double itemSubtotalSinIgv = itemValorUnitario * det.getCantidad();
            double itemIgv = itemTotalConIgv - itemSubtotalSinIgv;

            item.put("unidad_de_medida", "NIU");
            item.put("codigo", det.getProducto().getId().toString());
            item.put("descripcion", det.getProducto().getNombre());
            item.put("cantidad", det.getCantidad());
            item.put("valor_unitario", Math.round(itemValorUnitario * 10000.0) / 10000.0);
            item.put("precio_unitario", Math.round(itemPrecioUnitario * 10000.0) / 10000.0);
            item.put("subtotal", Math.round(itemSubtotalSinIgv * 100.0) / 100.0);
            item.put("tipo_de_igv", 1);
            item.put("igv", Math.round(itemIgv * 100.0) / 100.0);
            item.put(TOTAL, Math.round(itemTotalConIgv * 100.0) / 100.0);
            items.add(item);
        }
        jsonBody.put("items", items);

        // Enviar a NubeFact y enviar correo
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            // Nubefact espera el token directo en Authorization, sin el prefijo "Bearer".
            headers.set("Authorization", nubefactApiTokenHeader);

            EnvioNubefact envio = enviarConNumeroLibre(urlFinal, jsonBody, headers, contador, nuevoNumero);
            String jsonResponse = envio.respuesta();
            nuevoNumero = envio.numero();

            tools.jackson.databind.ObjectMapper mapper = new tools.jackson.databind.ObjectMapper();
            Map<String, Object> responseMap = mapper.readValue(jsonResponse,
                    new tools.jackson.core.type.TypeReference<Map<String, Object>>() {
                    });
            String pdfUrl = (String) responseMap.get("enlace_del_pdf");

            if (pdfUrl != null && !pdfUrl.isEmpty()) {
                String comprobante = serie + "-" + String.format("%06d", nuevoNumero);
                guardarComprobante(pedido, comprobante, pdfUrl);
                byte[] pdfBytes = restTemplate.getForObject(pdfUrl, byte[].class);
                CorreoPlantilla.Correo correo = correoComprobante(pedido, detalles, codigoNubefact, comprobante, metodoPago);
                emailService.enviarConAdjunto(pedido.getCliente().getCorreo(), correo, pdfBytes,
                        "Comprobante_" + comprobante + ".pdf");
            }

        } catch (Exception e) {
            LOG.warn("Falló el procesamiento del comprobante del pedido {} ({}: {}).",
                    pedido.getId(), e.getClass().getSimpleName(), e.getMessage());
        }
    }

    private CorreoPlantilla.Correo correoComprobante(Pedido pedido, List<DetallePedido> detalles,
            Integer codigoNubefact, String comprobante, String metodoPago) {
        String tipo = Integer.valueOf(1).equals(codigoNubefact) ? "Factura" : "Boleta";
        String numero = "#" + pedido.getCodigo();
        double total = pedido.getTotalPedido() != null ? pedido.getTotalPedido() : 0;

        List<CorreoPlantilla.Dato> datos = new ArrayList<>();
        datos.add(new CorreoPlantilla.Dato("Pedido", numero));
        datos.add(new CorreoPlantilla.Dato("Fecha", CorreoPlantilla.fecha(pedido.getFechaPedido())));
        datos.add(new CorreoPlantilla.Dato(tipo + " electrónica", comprobante));
        datos.add(new CorreoPlantilla.Dato("Método de pago", CorreoPlantilla.metodoPago(metodoPago)));

        String direccion = pedido.getDireccionEntrega();
        String nota = direccion != null && !direccion.isBlank()
                ? "Entregaremos tu pedido en: " + direccion + ". Si tienes alguna duda, responde a este correo o llámanos al +51 987 654 321."
                : "Si tienes alguna duda sobre tu pedido, responde a este correo o llámanos al +51 987 654 321.";

        return CorreoPlantilla.pedido(
                "Tu pedido " + numero + " está confirmado · " + tipo + " " + comprobante,
                "Recibimos tu pago de " + CorreoPlantilla.soles(total) + ". Adjuntamos tu " + tipo.toLowerCase() + " electrónica.",
                "¡Gracias por tu pedido, " + pedido.getCliente().getNombre() + "!",
                "Recibimos tu pago y ya estamos preparando tu pedido. Adjuntamos tu " + tipo.toLowerCase()
                        + " electrónica en PDF.",
                CorreoPlantilla.Estado.PAGADO,
                datos,
                CorreoPlantilla.lineasDe(detalles),
                "Total pagado",
                total,
                nota);
    }

    /**
     * Factura: RUC (código SUNAT 6) y razón social validados del pedido.
     * Boleta: documento del cliente (DNI → 1, CE → 4); sin documento, venta simple con "00000000".
     */
    private void ponerDatosAdquirente(Map<String, Object> jsonBody, Pedido pedido, Integer codigoNubefact) {
        ponerDatosAdquirente(jsonBody, pedido, codigoNubefact, null);
    }

    private void ponerDatosAdquirente(Map<String, Object> jsonBody, Pedido pedido, Integer codigoNubefact,
            Adquirente boleta) {
        Cliente cliente = pedido.getCliente();
        if (Integer.valueOf(1).equals(codigoNubefact)) {
            jsonBody.put(CLIENTE_TIPO_DOCUMENTO, 6);
            jsonBody.put(CLIENTE_NUMERO_DOCUMENTO, pedido.getRucFactura());
            jsonBody.put(CLIENTE_DENOMINACION, pedido.getRazonSocialFactura());
            jsonBody.put("cliente_direccion", pedido.getDireccionFactura() != null ? pedido.getDireccionFactura() : "");
            return;
        }
        if (boleta != null) {
            // Datos que el cajero ingresó (por ejemplo, el DNI de un cliente del salón).
            jsonBody.put(CLIENTE_TIPO_DOCUMENTO, boleta.tipoSunat());
            jsonBody.put(CLIENTE_NUMERO_DOCUMENTO, boleta.numero());
            jsonBody.put(CLIENTE_DENOMINACION, boleta.nombre());
            jsonBody.put("cliente_direccion", "");
            return;
        }
        String numero = cliente.getNumeroDocumento();
        Integer tipoInterno = cliente.getTipoDocumento() != null ? cliente.getTipoDocumento().getId() : null;
        int tipoSunat = Integer.valueOf(2).equals(tipoInterno) ? 4 : 1;
        if (numero == null || numero.isBlank()) {
            tipoSunat = 1;
            numero = "00000000";
        }
        String nombre = ((cliente.getNombre() != null ? cliente.getNombre() : "") + " "
                + (cliente.getApellido() != null ? cliente.getApellido() : "")).trim();
        jsonBody.put(CLIENTE_TIPO_DOCUMENTO, tipoSunat);
        jsonBody.put(CLIENTE_NUMERO_DOCUMENTO, numero);
        jsonBody.put(CLIENTE_DENOMINACION, nombre.isEmpty() ? "Clientes varios" : nombre);
        jsonBody.put("cliente_direccion", cliente.getDireccion() != null ? cliente.getDireccion() : "");
    }

    /**
     * Emite el comprobante en el momento (cobro en caja) y devuelve su número y PDF.
     * Si Nubefact lo rechaza, lanza ComprobanteNoEmitido con el motivo.
     */
    public ComprobanteEmitido emitirEnCaja(Pedido pedido, List<DetallePedido> detalles, Integer idTipoComprobante,
            Adquirente boleta) {
        try {
            // === Determinar tipo de comprobante y serie ===
            Integer codigoNubefact = (idTipoComprobante != null && idTipoComprobante.equals(2)) ? 1 : 2; // 1=Factura,
                                                                                                         // 2=Boleta
            String serie = (idTipoComprobante != null && idTipoComprobante.equals(2)) ? "FFF1" : "BBB1";

            // === Obtener y actualizar numeración desde la base de datos ===
            SerieContador contador = serieContadorRepository.findBySerie(serie)
                    .orElseThrow(() -> new RuntimeException("Serie no encontrada: " + serie));
            Integer nuevoNumero = contador.getUltimoNumero() + 1;

            // === Construcción del JSON para NubeFact ===
            Map<String, Object> jsonBody = new HashMap<>();
            jsonBody.put("operacion", "generar_comprobante");
            jsonBody.put("tipo_de_comprobante", codigoNubefact);
            jsonBody.put("serie", serie);
            jsonBody.put("numero", nuevoNumero);
            jsonBody.put("sunat_transaction", 1);
            jsonBody.put("fecha_de_emision", LocalDate.now(ZoneId.systemDefault()).format(FECHA_NUBEFACT));
            jsonBody.put("moneda", 1);

            // === Datos del cliente (RUC real para factura) ===
            Cliente cliente = pedido.getCliente();
            if (codigoNubefact == 1 && (pedido.getRucFactura() == null || pedido.getRucFactura().isBlank())) {
                throw new IllegalArgumentException("Ingresa el RUC del cliente para emitir la factura.");
            }
            ponerDatosAdquirente(jsonBody, pedido, codigoNubefact, codigoNubefact == 2 ? boleta : null);
            jsonBody.put("cliente_email", cliente.getCorreo());

            // === Totales ===
            double totalConIgv = pedido.getTotalPedido();
            double totalSinIgv = totalConIgv / 1.18;
            double totalIgv = totalConIgv - totalSinIgv;

            jsonBody.put(TOTAL, Math.round(totalConIgv * 100.0) / 100.0);
            jsonBody.put("total_gravada", Math.round(totalSinIgv * 100.0) / 100.0);
            jsonBody.put("total_igv", Math.round(totalIgv * 100.0) / 100.0);

            // === Detalle de ítems ===
            List<Map<String, Object>> items = new ArrayList<>();
            for (DetallePedido det : detalles) {
                Map<String, Object> item = new HashMap<>();
                double itemTotal = det.getSubtotal().doubleValue();
                double valorUnitario = (itemTotal / det.getCantidad()) / 1.18;
                double subtotal = valorUnitario * det.getCantidad();
                double igv = itemTotal - subtotal;

                item.put("unidad_de_medida", "NIU");
                item.put("codigo", det.getProducto().getId().toString());
                item.put("descripcion", det.getProducto().getNombre());
                item.put("cantidad", det.getCantidad());
                item.put("valor_unitario", Math.round(valorUnitario * 10000.0) / 10000.0);
                item.put("precio_unitario", Math.round(valorUnitario * 1.18 * 10000.0) / 10000.0);
                item.put("subtotal", Math.round(subtotal * 100.0) / 100.0);
                item.put("tipo_de_igv", 1);
                item.put("igv", Math.round(igv * 100.0) / 100.0);
                item.put(TOTAL, Math.round(itemTotal * 100.0) / 100.0);
                items.add(item);
            }
            jsonBody.put("items", items);

            // === Envío a Nubefact ===
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            // Nubefact espera el token directo en Authorization, sin el prefijo "Bearer".
            headers.set("Authorization", nubefactApiTokenHeader);

            EnvioNubefact envio = enviarConNumeroLibre(nubefactApiBaseUrl + nubefactApiRuc, jsonBody, headers,
                    contador, nuevoNumero);
            String jsonResponse = envio.respuesta();

            // === Procesar respuesta ===
            tools.jackson.databind.ObjectMapper mapper = new tools.jackson.databind.ObjectMapper();
            Map<String, Object> responseMap = mapper.readValue(jsonResponse,
                    new tools.jackson.core.type.TypeReference<Map<String, Object>>() {
                    });
            String pdfUrl = (String) responseMap.get("enlace_del_pdf");

            if (pdfUrl == null || pdfUrl.isEmpty()) {
                LOG.warn("Nubefact no devolvió un enlace de PDF para el pedido {}.", pedido.getId());
                throw new ComprobanteNoEmitido("Nubefact no devolvió el comprobante. Intenta de nuevo.");
            }

            String numero = serie + "-" + String.format("%06d", envio.numero());
            guardarComprobante(pedido, numero, pdfUrl);
            LOG.debug("Comprobante {} emitido para el pedido {}.", numero, pedido.getId());
            return new ComprobanteEmitido(numero, pdfUrl);

        } catch (IllegalArgumentException | ComprobanteNoEmitido e) {
            throw e;
        } catch (HttpClientErrorException e) {
            String motivo = motivoNubefact(e.getResponseBodyAsString());
            LOG.warn("Nubefact rechazó el comprobante del pedido {} ({}): {}", pedido.getId(), e.getStatusCode(), motivo);
            throw new ComprobanteNoEmitido("Nubefact rechazó el comprobante: " + motivo);
        } catch (Exception e) {
            LOG.warn("Falló la emisión del comprobante en Nubefact ({}: {}).", e.getClass().getSimpleName(), e.getMessage());
            throw new ComprobanteNoEmitido("No se pudo conectar con Nubefact. Revisa la conexión e intenta de nuevo.");
        }
    }

    /** Un pedido lleva un solo comprobante: se revisa en la base por si se emitió en otro momento (web, entrega). */
    private boolean yaTieneComprobante(Pedido pedido) {
        if (pedido.getComprobanteNumero() != null && !pedido.getComprobanteNumero().isBlank()) return true;
        return pedidoRepository.findById(pedido.getId())
                .map(p -> p.getComprobanteNumero() != null && !p.getComprobanteNumero().isBlank())
                .orElse(false);
    }

    /** Extrae el mensaje de error de la respuesta de Nubefact ({"errors": "...", "codigo": 20}). */
    private static String motivoNubefact(String cuerpo) {
        if (cuerpo == null || cuerpo.isBlank()) return "sin detalle";
        try {
            Map<String, Object> respuesta = new tools.jackson.databind.ObjectMapper().readValue(cuerpo,
                    new tools.jackson.core.type.TypeReference<Map<String, Object>>() {
                    });
            Object errores = respuesta.get("errors");
            Object codigo = respuesta.get("codigo");
            String texto = errores != null ? errores.toString() : cuerpo;
            return codigo != null ? texto + " (código " + codigo + ")" : texto;
        } catch (Exception e) {
            return cuerpo.length() > 200 ? cuerpo.substring(0, 200) : cuerpo;
        }
    }

    private static final String DOCUMENTO_DUPLICADO = "\"codigo\":23";
    private static final int REINTENTOS_NUMERACION = 50;

    private record EnvioNubefact(String respuesta, int numero) {
    }

    /**
     * Envía el comprobante a Nubefact. Si el número ya existe allí (código 23, por ejemplo tras pruebas
     * o una base de datos restaurada), avanza al siguiente número libre. El contador local solo se
     * actualiza cuando Nubefact acepta el comprobante, para no dejar huecos en la numeración.
     */
    private EnvioNubefact enviarConNumeroLibre(String url, Map<String, Object> jsonBody, HttpHeaders headers,
            SerieContador contador, int numero) {
        for (int intento = 0;; intento++) {
            jsonBody.put("numero", numero);
            try {
                String respuesta = restTemplate.postForObject(url, new HttpEntity<>(jsonBody, headers), String.class);
                contador.setUltimoNumero(numero);
                serieContadorRepository.save(contador);
                return new EnvioNubefact(respuesta, numero);
            } catch (HttpClientErrorException e) {
                boolean duplicado = e.getResponseBodyAsString().replace(" ", "").contains(DOCUMENTO_DUPLICADO);
                if (!duplicado || intento >= REINTENTOS_NUMERACION) {
                    throw e;
                }
                LOG.warn("El comprobante {}-{} ya existe en Nubefact; se usará el siguiente número.",
                        contador.getSerie(), numero);
                numero++;
            }
        }
    }

    /** Guarda el número y el PDF del comprobante en el pedido para mostrarlo en "Mis pedidos". */
    private void guardarComprobante(Pedido pedido, String numero, String url) {
        try {
            pedidoRepository.guardarComprobante(pedido.getId(), numero, url);
        } catch (RuntimeException e) {
            LOG.warn("No se pudo guardar el comprobante del pedido {} ({}).", pedido.getId(), e.getMessage());
        }
    }
}
