package com.dliciasfastfood.controllers;

import com.dliciasfastfood.entities.Empleado;
import com.dliciasfastfood.contracts.EmpleadoRequest;
import com.dliciasfastfood.services.EmpleadoService;
import com.dliciasfastfood.repositories.EmpleadoRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/empleados")
public class EmpleadoController {

    private final EmpleadoService empleadoService;
    private final EmpleadoRepository empleadoRepository;

    public EmpleadoController(EmpleadoService empleadoService, EmpleadoRepository empleadoRepository) {
        this.empleadoService = empleadoService;
        this.empleadoRepository = empleadoRepository;
    }

    // Listar todos
    @GetMapping
    public List<Empleado> listar() {
        return empleadoService.listarTodos();
    }

    // Buscar por ID
    @GetMapping("/{id}")
    public Optional<Empleado> obtenerPorId(@PathVariable Integer id) {
        return empleadoService.buscarPorId(id);
    }

    // Crear nuevo empleado
    @PostMapping("/crear")
    public Empleado crear(@RequestBody EmpleadoRequest solicitud) {
        return empleadoService.crearEmpleado(solicitud);
    }

    // Actualizar Empleado
    @PutMapping(path = "/actualizarempleado/{id}")
    public Empleado actualizar(@PathVariable Integer id, @RequestBody EmpleadoRequest solicitud) {
        return empleadoService.actualizarEmpleado(id, solicitud);
    }

    // Eliminar empleado
    @DeleteMapping(path = "/eliminarempleado/{id}")
    public String eliminarEmpleado(@PathVariable Integer id) {
        empleadoService.eliminarEmpleado(id);
        return "success";
    }

    @GetMapping("/por-usuario/{usuarioLogin}")
    public ResponseEntity<Empleado> obtenerPorUsuario(@PathVariable String usuarioLogin) {
        return empleadoRepository.findByUsuarioLogin(usuarioLogin)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // LOGOUT
    @PostMapping("/logout/{id}")
    public ResponseEntity<String> logoutEmpleado(@PathVariable Integer id, Authentication authentication) {
        if (!id.equals(authentication.getDetails())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        empleadoService.logoutEmpleado(id);
        return ResponseEntity.ok("Empleado desconectado correctamente");
    }

    // Validar contraseña en la gestión de empleados.
    @PostMapping("/validar-admin")
    public ResponseEntity<Boolean> validarAdmin(@RequestBody Map<String, String> datos) {

        String usuario = datos.get("usuarioLogin");
        String contrasena = datos.get("contrasena");

        Optional<Empleado> empleadoOpt = empleadoService.buscarPorUsuario(usuario);

        if (empleadoOpt.isEmpty()) {
            return ResponseEntity.status(404).body(false);
        }

        Empleado empleado = empleadoOpt.get();

        if (!empleado.getRol().getNombreRol().equalsIgnoreCase("Administrador")) {
            return ResponseEntity.status(403).body(false);
        }
        boolean ok = empleadoService.validarPassword(empleado, contrasena);
        return ResponseEntity.ok(ok);
    }
}
