package com.dliciasfastfood.security;

import java.util.Collection;
import java.util.Collections;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.dliciasfastfood.entities.Cliente;
import com.dliciasfastfood.entities.Empleado;

public class UserDetailsImpl implements UserDetails {

    private final String usuario;
    private final String nombre;
    private final String rol;
    private final String contrasena;
    private final Integer idUsuario;
    private final boolean esEmpleado;

    // Constructor para Empleados
    public UserDetailsImpl(Empleado empleado) {
        this(empleado.getUsuarioLogin(), empleado.getNombre(), empleado.getRol().getNombreRol(),
                empleado.getContrasenaHash(), empleado.getIdEmpleado(), true);
    }

    // Constructor para Clientes
    public UserDetailsImpl(Cliente cliente) {
        this(cliente.getCorreo(), cliente.getNombre(), "CLIENTE", cliente.getContrasena(), cliente.getId(), false);
    }

    private UserDetailsImpl(String usuario, String nombre, String rol, String contrasena,
            Integer idUsuario, boolean esEmpleado) {
        this.usuario = usuario;
        this.nombre = nombre;
        this.rol = rol;
        this.contrasena = contrasena;
        this.idUsuario = idUsuario;
        this.esEmpleado = esEmpleado;
    }

    @Override
    public String getUsername() {
        return usuario;
    }

    public String getNombre() {
        return nombre;
    }

    public String getRol() {
        return rol;
    }

    public Integer getIdEmpleado() {
        return esEmpleado ? idUsuario : null;
    }

    public Integer getIdCliente() {
        return esEmpleado ? null : idUsuario;
    }

    public Integer getIdUsuario() {
        return idUsuario;
    }

    @Override
    public String getPassword() {
        return contrasena;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        if (rol != null) {
            return Collections.singletonList(new SimpleGrantedAuthority(rol));
        }
        return Collections.emptyList();
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}
