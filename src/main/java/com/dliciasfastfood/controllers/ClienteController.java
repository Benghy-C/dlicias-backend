package com.dliciasfastfood.controllers;

import com.dliciasfastfood.security.AccesoCliente;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import com.dliciasfastfood.entities.Cliente;
import com.dliciasfastfood.entities.TipoDocumento;
import com.dliciasfastfood.contracts.ReferenciaId;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.dliciasfastfood.security.TokenUtils;
import com.dliciasfastfood.services.ClienteService;
import com.dliciasfastfood.integrations.ConsultaDocumentoClient;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/clientes")
public class ClienteController {
    private final AccesoCliente accesoCliente;

    private final ClienteService clienteService;
    private final PasswordEncoder passwordEncoder;
    private final ConsultaDocumentoClient consultaDocumentoClient;
    private final TokenUtils tokenUtils;

    public ClienteController(AccesoCliente accesoCliente,
        ClienteService clienteService,
        PasswordEncoder passwordEncoder,
        ConsultaDocumentoClient consultaDocumentoClient,
        TokenUtils tokenUtils) {
        this.accesoCliente = accesoCliente;
        this.clienteService = clienteService;
        this.passwordEncoder = passwordEncoder;
        this.consultaDocumentoClient = consultaDocumentoClient;
        this.tokenUtils = tokenUtils;
    }

    @GetMapping("/perfil")
    public ResponseEntity<Object> obtenerPerfil() {
        try {

            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            String email = auth.getName();

            Optional<Cliente> cliente = clienteService.buscarPorCorreo(email);

            if (cliente.isPresent()) {
                return ResponseEntity.ok(cliente.get());
            } else {
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Usuario no encontrado");
            }
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Token inválido o sesión expirada");
        }
    }

    @GetMapping("/validar-documento/{tipo}/{numero}")
    public ResponseEntity<Map<String, Object>> validarDocumento(
            @PathVariable String tipo,
            @PathVariable String numero) {

        // Se llama al servicio seguro
        Map<String, Object> resultado = consultaDocumentoClient.consultarDocumento(tipo, numero);

        return ResponseEntity.ok(resultado);
    }

    // Listar todos
    @GetMapping
    public List<Cliente> listar() {
        return clienteService.listarTodos();
    }

    // Obtener por ID
    @GetMapping("/{id}")
    public Optional<Cliente> obtenerPorId(@PathVariable Integer id) {
        accesoCliente.verificarCliente(id);
        return clienteService.buscarPorId(id);
    }

    // Crear nuevo cliente
    @PostMapping("/crear")
    public Cliente crear(@RequestBody DatosCliente solicitud) {
        return clienteService.guardar(solicitud.aCliente(null));
    }

    // Actualizar cliente
    @PutMapping("/{id}")
    public Cliente actualizar(@PathVariable Integer id, @RequestBody DatosCliente solicitud) {
        accesoCliente.verificarCliente(id);
        return clienteService.guardar(solicitud.aCliente(id));
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DatosCliente(String nombre, String apellido, String direccion, Integer telefono,
            String numeroDocumento, String correo, String contrasena, ReferenciaId tipoDocumento) {
        Cliente aCliente(Integer id) {
            Cliente cliente = new Cliente();
            cliente.setId(id);
            cliente.setNombre(nombre);
            cliente.setApellido(apellido);
            cliente.setDireccion(direccion);
            cliente.setTelefono(telefono);
            cliente.setNumeroDocumento(numeroDocumento);
            cliente.setCorreo(correo);
            cliente.setContrasena(contrasena);
            if (tipoDocumento != null) {
                TipoDocumento documento = new TipoDocumento();
                documento.setId(tipoDocumento.id());
                cliente.setTipoDocumento(documento);
            }
            return cliente;
        }
    }

    private static final String HASH_SIMULADO =
            new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().encode("contrasena-simulada");

    // Solo el administrador elimina clientes directamente. El cliente usa "eliminar-cuenta" con su contraseña.
    @DeleteMapping("/{id}")
    public ResponseEntity<Object> eliminar(@PathVariable Integer id) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getAuthorities().stream().anyMatch(a -> "CLIENTE".equals(a.getAuthority()))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("mensaje", "Confirma con tu contraseña."));
        }
        clienteService.anonimizar(id);
        return ResponseEntity.noContent().build();
    }

    /** El cliente elimina su cuenta confirmando su contraseña. Sus pedidos se conservan sin datos personales. */
    @PostMapping("/eliminar-cuenta")
    public ResponseEntity<Object> eliminarCuenta(@RequestBody Map<String, Object> datos) {
        Integer id = datos.get("id") instanceof Number n ? n.intValue() : null;
        if (id == null) {
            return ResponseEntity.badRequest().body(Map.of("mensaje", "Solicitud incompleta."));
        }
        accesoCliente.verificarCliente(id);
        Optional<Cliente> cliente = clienteService.buscarPorId(id);
        String contrasena = datos.get("contrasena") instanceof String s ? s : "";
        if (cliente.isEmpty() || !passwordEncoder.matches(contrasena, cliente.get().getContrasena())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("mensaje", "La contraseña no es correcta."));
        }
        clienteService.anonimizar(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> loginCliente(@RequestBody Map<String, String> datosLogin) {
        String correo = datosLogin.get("correo");
        String contrasena = datosLogin.get("contrasena");

        Optional<Cliente> clienteOpt = clienteService.buscarPorCorreo(correo);

        if (clienteOpt.isPresent()) {
            Cliente cliente = clienteOpt.get();

            if (passwordEncoder.matches(contrasena, cliente.getContrasena())) {
                // Generamos el Token JWT
                String token = tokenUtils.generarToken(
                        cliente.getNombre(),
                        cliente.getCorreo(),
                        "CLIENTE",
                        cliente.getId());

                // Preparamos la respuesta con el Token y los datos del usuario
                Map<String, Object> respuesta = new HashMap<>();
                respuesta.put("token", token);
                respuesta.put("cliente", cliente);

                return ResponseEntity.ok(respuesta);

            }
        } else {
            // Compara igual con un hash cualquiera para que el tiempo de respuesta no delate si el correo existe.
            passwordEncoder.matches(contrasena == null ? "" : contrasena, HASH_SIMULADO);
        }
        // Mismo mensaje si el correo no existe o la contraseña es incorrecta.
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("mensaje", "El correo o la contraseña son incorrectos."));
    }

    @GetMapping("/existe/{correo}")
    public ResponseEntity<Boolean> existeCorreo(@PathVariable String correo) {
        boolean existe = clienteService.existeCorreo(correo);
        return ResponseEntity.ok(existe);
    }

    @GetMapping("/documento/existe/{numeroDocumento}")
    public ResponseEntity<Boolean> existeDocumento(@PathVariable String numeroDocumento) {
        boolean existe = clienteService.existeNumeroDocumento(numeroDocumento);
        return ResponseEntity.ok(existe);
    }

    @PutMapping("/cambiar-contrasena-perfil")
    public ResponseEntity<String> cambiarContrasenaPerfil(@RequestBody Map<String, String> datos) {
        try {
            Integer id = Integer.parseInt(datos.get("id"));
            accesoCliente.verificarCliente(id);
            String actual = datos.get("contrasenaActual");
            String nueva = datos.get("contrasenaNueva");

            boolean exito = clienteService.cambiarContrasenaPerfil(id, actual, nueva);

            if (exito) {
                return ResponseEntity.ok("Contraseña actualizada correctamente");
            } else {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("La contraseña actual es incorrecta");
            }
        } catch (org.springframework.web.server.ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error en la solicitud");
        }
    }
}
