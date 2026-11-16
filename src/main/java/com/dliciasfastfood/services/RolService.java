package com.dliciasfastfood.services;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;

import com.dliciasfastfood.entities.Rol;
import com.dliciasfastfood.repositories.RolRepository;

@Service
public class RolService {

    private final RolRepository rolRepository;

    public RolService(RolRepository rolRepository) {
        this.rolRepository = rolRepository;
    }

    public List<Rol> listarRoles() {
        Map<String, Rol> rolesUnicos = new LinkedHashMap<>();

        for (Rol rol : rolRepository.findAll()) {
            String nombre = rol.getNombreRol() == null ? "" : rol.getNombreRol().trim().toLowerCase();

            if (!nombre.isEmpty()) {
                rolesUnicos.putIfAbsent(nombre, rol);
            }
        }

        return new ArrayList<>(rolesUnicos.values());
    }

    // Crear un rol
    public Rol crearRol(String nombreRol) {
        Rol rol = new Rol();
        rol.setNombreRol(nombreRol);
        return rolRepository.save(rol);
    }

    // Eliminar un rol
    public boolean eliminarRol(Integer id) {
        rolRepository.deleteById(id);
        return true;
    }

    // Actualizar rol
    public Rol actualizarRol(Integer id, String nombreRol) {
        Rol rol2 = rolRepository.findById(id).get();
        rol2.setNombreRol(nombreRol);
        rolRepository.save(rol2);
        return rol2;
    }

    // Listar rol por ID
    public Optional<Rol> obtenerPorId(Integer id) {
        return rolRepository.findById(id);

    }
}
