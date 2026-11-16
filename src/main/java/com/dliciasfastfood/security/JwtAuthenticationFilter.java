package com.dliciasfastfood.security;

import java.io.IOException;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import com.dliciasfastfood.entities.Empleado;
import com.dliciasfastfood.entities.EstadoEmpleado;
import com.dliciasfastfood.repositories.EmpleadoRepository;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

public class JwtAuthenticationFilter extends UsernamePasswordAuthenticationFilter {

    private final AuthenticationManager authenticationManager;
    private final EmpleadoRepository empleadoRepository;

    private final TokenUtils tokenUtils;

    public JwtAuthenticationFilter(
            AuthenticationManager authenticationManager,
            EmpleadoRepository empleadoRepository,
            TokenUtils tokenUtils) {
        this.authenticationManager = authenticationManager;
        this.empleadoRepository = empleadoRepository;
        this.tokenUtils = tokenUtils;
    }

    @Override
    public Authentication attemptAuthentication(HttpServletRequest request, HttpServletResponse response)
            throws AuthenticationException {

        AuthCredentials authCredentials;
        try {
            authCredentials = new ObjectMapper().readValue(request.getReader(), AuthCredentials.class);
        } catch (IOException | JacksonException e) {
            throw new org.springframework.security.authentication.BadCredentialsException("Solicitud de acceso inválida", e);
        }

        UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                authCredentials.getUsuarioLogin(),
                authCredentials.getContrasenaHash());

        Authentication authentication = authenticationManager.authenticate(authToken);
        UserDetailsImpl user = (UserDetailsImpl) authentication.getPrincipal();
        if ("CLIENTE".equals(user.getRol())) {
            throw new org.springframework.security.authentication.BadCredentialsException("Cuenta de empleado requerida");
        }
        return authentication;
    }

    @Override
    protected void successfulAuthentication(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain,
            Authentication authResult) throws IOException, ServletException {

        UserDetailsImpl user = (UserDetailsImpl) authResult.getPrincipal();

        Empleado empleado = empleadoRepository.findById(user.getIdEmpleado())
                .orElseThrow(() -> new org.springframework.security.authentication.BadCredentialsException("Cuenta de empleado requerida"));

        EstadoEmpleado estadoActivo = new EstadoEmpleado();
        estadoActivo.setIdEstadoEmpleado(1); // 1 = Activo
        empleado.setEstado(estadoActivo);

        empleadoRepository.save(empleado);

        String token = tokenUtils.generarToken(
                user.getNombre(),
                user.getUsername(),
                user.getRol(),
                user.getIdEmpleado());

        String json = String.format(
                "{\"token\":\"%s\", \"rol\":\"%s\", \"usuarioLogin\":\"%s\", \"idEmpleado\": %d}",
                token,
                user.getRol(),
                user.getUsername(),
                user.getIdEmpleado());

        response.setContentType("application/json");
        response.getWriter().write(json);
        response.getWriter().flush();
    }
}
