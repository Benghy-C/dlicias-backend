package com.dliciasfastfood.services;

import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.dliciasfastfood.entities.Pedido;
import com.dliciasfastfood.integrations.ConsultaDocumentoClient;

/**
 * Valida el RUC del adquirente antes de emitir una factura.
 * Comprueba el formato y el dígito verificador, y si hay clave de Decolecta consulta SUNAT
 * para usar la razón social y la dirección oficiales en lugar de lo que escribió el usuario.
 */
@Service
public class DatosFacturaService {

    public record DatosFactura(String ruc, String razonSocial, String direccion) {
    }

    private static final Pattern FORMATO_RUC = Pattern.compile("^(10|15|16|17|20)\\d{9}$");
    private static final int[] PESOS = { 5, 4, 3, 2, 7, 6, 5, 4, 3, 2 };

    private final ConsultaDocumentoClient consultaDocumento;

    @Value("${decolecta.api.key:}")
    private String claveDecolecta;

    public DatosFacturaService(ConsultaDocumentoClient consultaDocumento) {
        this.consultaDocumento = consultaDocumento;
    }

    /** Indica si hay un servicio configurado para consultar la razón social en SUNAT. */
    public boolean consultaDisponible() {
        return claveDecolecta != null && !claveDecolecta.isBlank();
    }

    /** Valida formato y dígito verificador. Devuelve el RUC solo con números. */
    public String validarFormato(String ruc) {
        String numero = ruc == null ? "" : ruc.replaceAll("\\D", "");
        if (!FORMATO_RUC.matcher(numero).matches() || !digitoVerificadorValido(numero)) {
            throw new IllegalArgumentException("El RUC no es válido. Revisa los 11 dígitos.");
        }
        return numero;
    }

    public DatosFactura validar(String ruc, String razonSocialIngresada, String direccionIngresada) {
        String numero = validarFormato(ruc);

        if (!consultaDisponible()) {
            // Sin servicio de consulta configurado: se acepta lo ingresado, que debe traer la razón social.
            if (razonSocialIngresada == null || razonSocialIngresada.isBlank()) {
                throw new IllegalArgumentException("Ingresa la razón social del RUC " + numero + ".");
            }
            return new DatosFactura(numero, razonSocialIngresada.trim(), limpio(direccionIngresada));
        }

        Map<String, Object> respuesta = consultaDocumento.consultarDocumento("RUC", numero);
        if (!Boolean.TRUE.equals(respuesta.get("valido"))) {
            Object mensaje = respuesta.get("mensaje");
            throw new IllegalArgumentException(mensaje != null ? mensaje.toString() : "No se pudo validar el RUC.");
        }
        Map<?, ?> datos = respuesta.get("data") instanceof Map<?, ?> mapa ? mapa : Map.of();

        String estado = texto(datos, "estado");
        if (estado != null && !"ACTIVO".equalsIgnoreCase(estado)) {
            throw new IllegalArgumentException("El RUC " + numero + " no está activo en SUNAT (" + estado + ").");
        }
        String razonSocial = primero(texto(datos, "razon_social"), texto(datos, "razonSocial"), texto(datos, "nombre"));
        if (razonSocial == null) {
            throw new IllegalArgumentException("SUNAT no devolvió la razón social del RUC " + numero + ".");
        }
        String direccion = primero(texto(datos, "direccion"), limpio(direccionIngresada));
        return new DatosFactura(numero, razonSocial, direccion);
    }

    /**
     * Consulta un DNI en RENIEC (Decolecta) para emitir una boleta a nombre del cliente.
     * Devuelve el nombre completo tal como figura en RENIEC.
     */
    public String nombreDni(String dni) {
        String numero = dni == null ? "" : dni.replaceAll("\\D", "");
        if (!numero.matches("\\d{8}")) {
            throw new IllegalArgumentException("El DNI debe tener 8 dígitos.");
        }
        Map<String, Object> respuesta = consultaDocumento.consultarDocumento("DNI", numero);
        if (!Boolean.TRUE.equals(respuesta.get("valido"))) {
            Object mensaje = respuesta.get("mensaje");
            throw new IllegalArgumentException(mensaje != null ? mensaje.toString() : "No se pudo validar el DNI.");
        }
        Map<?, ?> datos = respuesta.get("data") instanceof Map<?, ?> mapa ? mapa : Map.of();
        // Decolecta devuelve full_name; por si acaso se arma con los nombres y apellidos.
        String compuesto = String.join(" ", java.util.stream.Stream.of(
                primero(texto(datos, "first_name"), texto(datos, "nombres")),
                primero(texto(datos, "first_last_name"), texto(datos, "apellido_paterno"), texto(datos, "apellidoPaterno")),
                primero(texto(datos, "second_last_name"), texto(datos, "apellido_materno"), texto(datos, "apellidoMaterno")))
                .filter(java.util.Objects::nonNull).toList()).trim();
        String nombre = primero(texto(datos, "full_name"), texto(datos, "nombre_completo"), compuesto.isEmpty() ? null : compuesto);
        if (nombre == null) {
            throw new IllegalArgumentException("RENIEC no devolvió el nombre del DNI " + numero + ".");
        }
        return nombre.replaceAll("\\s+", " ");
    }

    public void aplicar(Pedido pedido, DatosFactura datos) {
        pedido.setRucFactura(datos.ruc());
        pedido.setRazonSocialFactura(datos.razonSocial());
        pedido.setDireccionFactura(datos.direccion());
    }

    /** Algoritmo de SUNAT: módulo 11 sobre los 10 primeros dígitos. */
    static boolean digitoVerificadorValido(String ruc) {
        int suma = 0;
        for (int i = 0; i < PESOS.length; i++) {
            suma += Character.getNumericValue(ruc.charAt(i)) * PESOS[i];
        }
        int resultado = 11 - (suma % 11);
        int esperado = resultado == 10 ? 0 : resultado == 11 ? 1 : resultado;
        return esperado == Character.getNumericValue(ruc.charAt(10));
    }

    private static String texto(Map<?, ?> datos, String clave) {
        Object valor = datos.get(clave);
        return valor == null || valor.toString().isBlank() || "-".equals(valor.toString().trim()) ? null : valor.toString().trim();
    }

    private static String primero(String... valores) {
        for (String valor : valores) {
            if (valor != null && !valor.isBlank()) {
                return valor;
            }
        }
        return null;
    }

    private static String limpio(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }
}
