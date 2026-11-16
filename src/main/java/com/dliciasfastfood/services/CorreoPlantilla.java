package com.dliciasfastfood.services;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.dliciasfastfood.entities.DetallePedido;
import com.dliciasfastfood.entities.Pedido;

/**
 * Plantillas de los correos que recibe el cliente. Cada correo lleva una versión HTML con la marca
 * y una versión en texto plano para los programas que no muestran HTML.
 *
 * El HTML usa tablas y estilos en línea porque es lo único que Gmail, Outlook y Apple Mail respetan
 * de forma consistente. El logo se adjunta en línea con el identificador {@value #ID_LOGO}.
 */
public final class CorreoPlantilla {

    public static final String ID_LOGO = "logo-dlicias";

    private static final String NARANJA = "#FF5E00";
    private static final String TEXTO = "#231B17";
    private static final String TEXTO_SUAVE = "#6B625C";
    private static final String LINEA = "#EFE8E2";
    private static final String FONDO = "#F6F2EE";
    private static final String FUENTE = "'Poppins','Segoe UI',Helvetica,Arial,sans-serif";

    private static final String DIRECCION = "Calle Paula Quiroz 299, Santa Luzmila, Comas";
    private static final String HORARIO = "Lunes a domingo · 6:00 p. m. a 12:00 a. m.";
    private static final String TELEFONO = "+51 987 654 321";
    private static final String TELEFONO_ENLACE = "tel:+51987654321";

    private static final Locale PERU = Locale.forLanguageTag("es-PE");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy, h:mm a", PERU);

    private CorreoPlantilla() {
    }

    public record Correo(String asunto, String texto, String html) {
    }

    public record Dato(String etiqueta, String valor) {
    }

    public record Linea(String nombre, int cantidad, double subtotal, String nota) {
    }

    /** Insignia de estado que se muestra arriba del resumen. */
    public enum Estado {
        PAGADO("Pago confirmado", "#1E7A46", "#E8F6EE"),
        POR_PAGAR("Pago contra entrega", "#9A5B00", "#FDF3DF"),
        CANCELADO("Pedido cancelado", "#C1121F", "#FDEEF0");

        private final String texto;
        private final String color;
        private final String fondo;

        Estado(String texto, String color, String fondo) {
            this.texto = texto;
            this.color = color;
            this.fondo = fondo;
        }
    }

    // ===================== Plantillas =====================

    public static Correo pedido(String asunto, String preheader, String titulo, String mensaje, Estado estado,
            List<Dato> datos, List<Linea> lineas, String etiquetaTotal, double total, String nota) {

        StringBuilder html = new StringBuilder();
        html.append(insignia(estado));
        html.append(titulo(titulo));
        html.append(parrafo(mensaje));

        if (!datos.isEmpty()) {
            html.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin:24px 0 8px;border:1px solid ")
                    .append(LINEA).append(";border-radius:12px;border-collapse:separate;\">");
            for (int i = 0; i < datos.size(); i++) {
                Dato dato = datos.get(i);
                String borde = i < datos.size() - 1 ? "border-bottom:1px solid " + LINEA + ";" : "";
                html.append("<tr><td style=\"padding:12px 16px;").append(borde).append("font:400 13px/1.4 ").append(FUENTE)
                        .append(";color:").append(TEXTO_SUAVE).append(";\">").append(esc(dato.etiqueta())).append("</td>")
                        .append("<td align=\"right\" style=\"padding:12px 16px;").append(borde).append("font:600 14px/1.4 ")
                        .append(FUENTE).append(";color:").append(TEXTO).append(";\">").append(esc(dato.valor()))
                        .append("</td></tr>");
            }
            html.append("</table>");
        }

        if (!lineas.isEmpty()) {
            html.append("<p style=\"margin:28px 0 8px;font:700 12px/1.4 ").append(FUENTE).append(";color:")
                    .append(TEXTO_SUAVE).append(";letter-spacing:.06em;text-transform:uppercase;\">Tu pedido</p>");
            html.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\">");
            for (Linea linea : lineas) {
                html.append("<tr>")
                        .append("<td width=\"44\" valign=\"top\" style=\"padding:12px 0;border-bottom:1px solid ").append(LINEA).append(";\">")
                        .append("<span style=\"display:inline-block;min-width:28px;padding:3px 6px;border-radius:6px;background:")
                        .append(TEXTO).append(";color:#ffffff;font:700 12px/1.3 ").append(FUENTE)
                        .append(";text-align:center;\">").append(linea.cantidad()).append("×</span></td>")
                        .append("<td valign=\"top\" style=\"padding:12px 8px;border-bottom:1px solid ").append(LINEA)
                        .append(";font:500 14px/1.45 ").append(FUENTE).append(";color:").append(TEXTO).append(";\">")
                        .append(esc(linea.nombre()));
                if (linea.nota() != null && !linea.nota().isBlank()) {
                    html.append("<br><span style=\"font:italic 400 12px/1.4 ").append(FUENTE).append(";color:#A33800;\">")
                            .append(esc(linea.nota())).append("</span>");
                }
                html.append("</td>")
                        .append("<td align=\"right\" valign=\"top\" style=\"padding:12px 0;border-bottom:1px solid ").append(LINEA)
                        .append(";font:600 14px/1.45 ").append(FUENTE).append(";color:").append(TEXTO)
                        .append(";white-space:nowrap;\">").append(soles(linea.subtotal())).append("</td>")
                        .append("</tr>");
            }
            html.append("<tr><td colspan=\"2\" style=\"padding:18px 0 0;font:600 15px/1.4 ").append(FUENTE)
                    .append(";color:").append(TEXTO).append(";\">").append(esc(etiquetaTotal)).append("</td>")
                    .append("<td align=\"right\" style=\"padding:18px 0 0;font:800 22px/1.2 ").append(FUENTE)
                    .append(";color:").append(NARANJA).append(";white-space:nowrap;\">").append(soles(total))
                    .append("</td></tr></table>");
        }

        if (nota != null && !nota.isBlank()) {
            html.append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin-top:24px;\"><tr>")
                    .append("<td style=\"padding:14px 16px;border-radius:12px;background:").append(FONDO)
                    .append(";font:400 13px/1.55 ").append(FUENTE).append(";color:").append(TEXTO_SUAVE).append(";\">")
                    .append(esc(nota)).append("</td></tr></table>");
        }

        StringBuilder texto = new StringBuilder();
        texto.append(titulo).append("\n\n").append(mensaje).append("\n\n");
        datos.forEach(d -> texto.append(d.etiqueta()).append(": ").append(d.valor()).append('\n'));
        if (!lineas.isEmpty()) {
            texto.append("\nTu pedido:\n");
            lineas.forEach(l -> texto.append("  ").append(l.cantidad()).append(" × ").append(l.nombre())
                    .append(" … ").append(soles(l.subtotal())).append('\n'));
            texto.append('\n').append(etiquetaTotal).append(": ").append(soles(total)).append('\n');
        }
        if (nota != null && !nota.isBlank()) {
            texto.append('\n').append(nota).append('\n');
        }
        texto.append(pieTexto());

        return new Correo(asunto, texto.toString(), layout(preheader, html.toString()));
    }

    /** Correo de bienvenida al crear una cuenta. Corto: saludo, qué puede hacer y un botón a la carta. */
    public static Correo bienvenida(String nombre, String correoCliente, String urlCarta) {
        String saludo = nombre == null || nombre.isBlank() ? "¡Bienvenido!" : "¡Bienvenido, " + nombre.trim() + "!";
        String asunto = "Bienvenido a D’licias Fast Food";
        String mensaje = "Tu cuenta ya está lista. Desde ahora puedes pedir tu broaster, hamburguesa o caldo favorito "
                + "y seguir tu pedido en tiempo real hasta que llegue a tu puerta.";

        String boton = urlCarta == null || urlCarta.isBlank() ? "" :
                "<table role=\"presentation\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin:26px 0 6px;\"><tr>"
                + "<td style=\"border-radius:12px;background:" + NARANJA + ";\">"
                + "<a href=\"" + esc(urlCarta) + "\" style=\"display:inline-block;padding:14px 30px;"
                + "font:800 15px/1 " + FUENTE + ";color:#ffffff;text-decoration:none;border-radius:12px;\">Ver la carta</a>"
                + "</td></tr></table>";

        String html = titulo(saludo)
                + parrafo(mensaje)
                + boton
                + parrafoSuave("Ingresas con tu correo " + correoCliente + ". Si no creaste esta cuenta, avísanos respondiendo este correo.");

        String texto = saludo + "\n\n" + mensaje
                + (urlCarta == null || urlCarta.isBlank() ? "" : "\n\nVer la carta: " + urlCarta)
                + "\n\nIngresas con tu correo " + correoCliente + "." + pieTexto();
        return new Correo(asunto, texto, layout("Tu cuenta está lista. Pide tu favorito en minutos.", html));
    }

    public static Correo codigoRecuperacion(String nombre, String codigo, int minutos) {
        String asunto = "Tu código para recuperar tu contraseña: " + codigo;
        String mensaje = "Usa este código para crear una nueva contraseña en D’licias Fast Food. Vence en "
                + minutos + " minutos.";

        String html = titulo("Hola, " + nombre)
                + parrafo(mensaje)
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"margin:28px 0;\"><tr>"
                + "<td align=\"center\" style=\"padding:22px 16px;border:1px dashed " + NARANJA + ";border-radius:14px;background:#FFF7F1;"
                + "font:800 34px/1 " + FUENTE + ";letter-spacing:10px;color:" + TEXTO + ";\">" + esc(codigo) + "</td></tr></table>"
                + parrafoSuave("Si no pediste este código, puedes ignorar este correo. Tu contraseña no cambiará.");

        String texto = "Hola, " + nombre + "\n\n" + mensaje + "\n\nTu código: " + codigo
                + "\n\nSi no pediste este código, puedes ignorar este correo." + pieTexto();
        return new Correo(asunto, texto, layout("Tu código es " + codigo + ". Vence en " + minutos + " minutos.", html));
    }

    /** Pedido registrado que se paga en efectivo al recibirlo. */
    public static Correo contraEntrega(Pedido pedido, List<DetallePedido> detalles) {
        String numero = "#" + pedido.getNumeroPedidoCliente();
        double total = pedido.getTotalPedido() != null ? pedido.getTotalPedido() : 0;
        List<Dato> datos = new ArrayList<>();
        datos.add(new Dato("Pedido", numero));
        datos.add(new Dato("Fecha", fecha(pedido.getFechaPedido())));
        datos.add(new Dato("Método de pago", "Efectivo al recibir"));
        String direccion = pedido.getDireccionEntrega();
        if (direccion != null && !direccion.isBlank()) {
            datos.add(new Dato("Entrega en", direccion));
        }
        return pedido(
                "Recibimos tu pedido " + numero + " · Pagas al recibirlo",
                "Ten listo " + soles(total) + " en efectivo para la entrega.",
                "¡Recibimos tu pedido, " + pedido.getCliente().getNombre() + "!",
                "Ya lo estamos preparando. Pagarás en efectivo cuando lo recibas y te enviaremos tu comprobante "
                        + "electrónico al completar la entrega.",
                Estado.POR_PAGAR,
                datos,
                lineasDe(detalles),
                "Total a pagar",
                total,
                "Si puedes, ten el monto exacto para agilizar la entrega. ¿Dudas? Responde a este correo o llámanos al +51 987 654 321.");
    }

    /** Pedido cancelado. */
    public static Correo cancelacion(Pedido pedido) {
        String numero = "#" + pedido.getNumeroPedidoCliente();
        double total = pedido.getTotalPedido() != null ? pedido.getTotalPedido() : 0;
        return pedido(
                "Tu pedido " + numero + " fue cancelado",
                "Cancelamos tu pedido " + numero + ". Aquí tienes el detalle.",
                "Tu pedido " + numero + " fue cancelado",
                "Hola, " + pedido.getCliente().getNombre() + ". Te confirmamos que cancelamos tu pedido. "
                        + "Esperamos verte pronto.",
                Estado.CANCELADO,
                List.of(new Dato("Pedido", numero), new Dato("Fecha", fecha(pedido.getFechaPedido()))),
                lineasDe(pedido.getDetalles()),
                "Total del pedido",
                total,
                "Si pagaste con tarjeta o billetera digital, la devolución se procesa según los plazos de tu banco.");
    }

    // ===================== Ayudas para los servicios =====================

    public static List<Linea> lineasDe(List<DetallePedido> detalles) {
        List<Linea> lineas = new ArrayList<>();
        if (detalles == null) {
            return lineas;
        }
        for (DetallePedido det : detalles) {
            double subtotal = det.getSubtotal() != null ? det.getSubtotal() : 0;
            lineas.add(new Linea(det.getProducto().getNombre(), det.getCantidad(), subtotal, det.getDetalleExtra()));
        }
        return lineas;
    }

    public static String fecha(LocalDateTime fecha) {
        return fecha == null ? "" : fecha.format(FECHA);
    }

    /** Nombre amigable del método de pago para el cliente. */
    public static String metodoPago(String metodo) {
        if (metodo == null || metodo.isBlank()) {
            return "—";
        }
        String m = metodo.trim().toLowerCase(Locale.ROOT);
        if (m.contains("niubiz") || m.contains("tarjeta")) {
            return "Tarjeta de crédito o débito";
        }
        if (m.contains("efectivo")) {
            return "Efectivo";
        }
        return metodo.substring(0, 1).toUpperCase(PERU) + metodo.substring(1);
    }

    public static String soles(double monto) {
        return "S/ " + String.format(Locale.ROOT, "%,.2f", monto);
    }

    // ===================== Estructura =====================

    private static String layout(String preheader, String contenido) {
        return "<!DOCTYPE html><html lang=\"es\" xmlns=\"http://www.w3.org/1999/xhtml\"><head>"
                + "<meta charset=\"UTF-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">"
                + "<meta name=\"color-scheme\" content=\"light\"><meta name=\"supported-color-schemes\" content=\"light\">"
                + "<title>D’licias Fast Food</title></head>"
                + "<body style=\"margin:0;padding:0;background:" + FONDO + ";\">"
                // Texto de vista previa que muestran Gmail y Outlook junto al asunto.
                + "<div style=\"display:none;max-height:0;overflow:hidden;opacity:0;color:transparent;\">" + esc(preheader)
                + "&#8203;&nbsp;&#8203;&nbsp;&#8203;&nbsp;&#8203;&nbsp;</div>"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"background:" + FONDO + ";\"><tr>"
                + "<td align=\"center\" style=\"padding:32px 12px;\">"
                + "<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"max-width:600px;\">"
                // Encabezado con logo
                + "<tr><td align=\"center\" style=\"padding:0 0 20px;\">"
                + "<img src=\"cid:" + ID_LOGO + "\" width=\"128\" height=\"128\" alt=\"D’licias Fast Food\" "
                + "style=\"display:block;border:0;width:128px;height:128px;\">"
                + "<p style=\"margin:10px 0 0;font:800 18px/1.2 " + FUENTE + ";color:" + TEXTO + ";\">D’licias "
                + "<span style=\"color:" + NARANJA + ";\">Fast Food</span></p></td></tr>"
                // Tarjeta principal
                + "<tr><td style=\"background:#ffffff;border-radius:18px;border-top:5px solid " + NARANJA + ";"
                + "padding:32px 28px;\">" + contenido + "</td></tr>"
                // Pie
                + "<tr><td align=\"center\" style=\"padding:24px 16px 0;font:400 12px/1.7 " + FUENTE + ";color:" + TEXTO_SUAVE + ";\">"
                + "<strong style=\"color:" + TEXTO + ";\">D’licias Fast Food</strong><br>"
                + esc(DIRECCION) + "<br>" + esc(HORARIO) + "<br>Contacto: <a href=\"" + TELEFONO_ENLACE
                + "\" style=\"color:" + NARANJA + ";text-decoration:none;font-weight:600;\">" + esc(TELEFONO) + "</a>"
                + "<p style=\"margin:14px 0 0;font:400 11px/1.6 " + FUENTE + ";color:#9A8E86;\">"
                + "Recibes este correo por tu cuenta o tus pedidos en D’licias Fast Food.</p>"
                + "</td></tr></table></td></tr></table></body></html>";
    }

    private static String insignia(Estado estado) {
        if (estado == null) {
            return "";
        }
        return "<span style=\"display:inline-block;margin:0 0 16px;padding:5px 12px;border-radius:999px;background:"
                + estado.fondo + ";color:" + estado.color + ";font:700 12px/1.3 " + FUENTE + ";\">" + estado.texto
                + "</span>";
    }

    private static String titulo(String texto) {
        return "<h1 style=\"margin:0 0 10px;font:800 24px/1.25 " + FUENTE + ";color:" + TEXTO + ";\">" + esc(texto)
                + "</h1>";
    }

    private static String parrafo(String texto) {
        return "<p style=\"margin:0;font:400 15px/1.6 " + FUENTE + ";color:" + TEXTO_SUAVE + ";\">" + esc(texto) + "</p>";
    }

    private static String parrafoSuave(String texto) {
        return "<p style=\"margin:0;font:400 13px/1.6 " + FUENTE + ";color:#9A8E86;\">" + esc(texto) + "</p>";
    }

    private static String pieTexto() {
        return "\n—\nD’licias Fast Food\n" + DIRECCION + "\n" + HORARIO + "\nContacto: " + TELEFONO + "\n";
    }

    private static String esc(String texto) {
        if (texto == null) {
            return "";
        }
        return texto.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
