package com.dliciasfastfood.controllers;

import java.util.List;
import java.util.Optional;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dliciasfastfood.entities.Rol;
import com.dliciasfastfood.services.RolService;

@RestController
@RequestMapping("/roles")
public class RolController {

    private final RolService rolService;

    public RolController(RolService rolService) {
        this.rolService = rolService;
    }

    // Listar Roles
    @GetMapping
    public List<Rol> listarRoles() {
        return rolService.listarRoles();
    }

    // Crear un rol
    @PostMapping(path = "/crearrol")
    public Rol crearRol(@RequestBody RolRequest solicitud) {
        return rolService.crearRol(solicitud.nombreRol());
    }

    // Listar Roles por su ID
    @GetMapping(path = "/codigorol/{id}")
    public Optional<Rol> obtenerPorId(@PathVariable Integer id) {
        return rolService.obtenerPorId(id);
    }

    // Eliminar Rol
    @DeleteMapping(path = "/eliminarrol/{id}")
    public String eliminarRol(@PathVariable Integer id) {
        rolService.eliminarRol(id);
        return "success";
    }

    // Actualizar un rol.
    @PutMapping(path = "/actualizarrol/{id}")
    public Rol actualizar(@PathVariable Integer id, @RequestBody RolRequest solicitud) {
        return rolService.actualizarRol(id, solicitud.nombreRol());
    }

    public record RolRequest(String nombreRol) {}
}
