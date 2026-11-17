package com.dliciasfastfood.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.dliciasfastfood.repositories.EmpleadoRepository;

import jakarta.servlet.http.HttpServletRequest;

import java.util.List;

@Configuration
@EnableWebSecurity
public class WebSecurityConfig {

    private static final String ADMINISTRADOR = "Administrador";
    private static final String CAJERO = "Cajero";
    private static final String CHEF = "Chef";
    private static final String DELIVERY = "Delivery";
    private static final String MESERO = "Mesero";
    private static final String LOGIN_EMPLEADOS = "/empleados/login";

        private final JwtAuthorizationFilter jwtAuthorizationFilter;
        private final AuthenticationConfiguration authenticationConfiguration;

        private final TokenUtils tokenUtils;
        private final List<String> frontendOrigins;

        private final EmpleadoRepository empleadoRepository;


        public WebSecurityConfig(
                        JwtAuthorizationFilter jwtAuthorizationFilter,
                        AuthenticationConfiguration authenticationConfiguration, TokenUtils tokenUtils,
                        EmpleadoRepository empleadoRepository,
                        @org.springframework.beans.factory.annotation.Value("${app.frontend.allowed-origins}") List<String> frontendOrigins) {
                this.jwtAuthorizationFilter = jwtAuthorizationFilter;
                this.authenticationConfiguration = authenticationConfiguration;
                this.tokenUtils = tokenUtils;
                this.empleadoRepository = empleadoRepository;
                this.frontendOrigins = frontendOrigins;
        }

        @Bean
        SecurityFilterChain filterChain(HttpSecurity http) {

                AuthenticationManager authManager = authenticationManager();

                JwtAuthenticationFilter jwtAuthenticationFilter = new JwtAuthenticationFilter(
                                authManager,
                                empleadoRepository,
                                tokenUtils);

                jwtAuthenticationFilter.setFilterProcessesUrl(LOGIN_EMPLEADOS);

                http
                                .csrf(WebSecurityConfig::configurarCsrf)
                                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                                .exceptionHandling(ex -> ex.authenticationEntryPoint(
                                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                                .authorizeHttpRequests(auth -> auth
                                        // Spring reenvía los errores a /error. Si no se permite, un 403 se convierte en 401
                                        // y el frontend lo interpreta como sesión vencida.
                                        .requestMatchers("/error").permitAll()
                                        .requestMatchers("/health", "/ready", "/horario", "/ws/pedidos", "/chat/enviar",
                                                "/clientes/crear", "/clientes/login", LOGIN_EMPLEADOS,
                                                "/clientes/existe/**", "/clientes/documento/existe/**",
                                                "/clientes/validar-documento/**", "/api/auth/**",
                                                "/pagos/niubiz/finalizar").permitAll()
                                        // "/horario" (estado público) se permite arriba; la configuración es solo del administrador.
                                        .requestMatchers("/horario/**").hasAuthority(ADMINISTRADOR)
                                        .requestMatchers("/caja/**").hasAnyAuthority(ADMINISTRADOR, CAJERO)
                                        .requestMatchers(HttpMethod.GET, "/productos/*/movimientos").hasAuthority(ADMINISTRADOR)
                                        .requestMatchers(HttpMethod.GET, "/productos", "/productos/**",
                                                "/categorias/listarCategoria", "/tipos/pagos", "/tipos/comprobantes").permitAll()
                                        .requestMatchers("/productos/**", "/empleados/crear",
                                                "/empleados/actualizarempleado/**", "/empleados/eliminarempleado/**",
                                                "/empleados/validar-admin", "/roles", "/roles/**",
                                                "/estadoempleado").hasAuthority(ADMINISTRADOR)
                                        .requestMatchers(HttpMethod.POST, "/empleados/logout/**")
                                                .hasAnyAuthority(ADMINISTRADOR, MESERO, CHEF, CAJERO, DELIVERY)
                                        .requestMatchers("/empleados", "/empleados/**").hasAuthority(ADMINISTRADOR)
                                        .requestMatchers("/clientes/perfil", "/clientes/cambiar-contrasena-perfil",
                                                "/pedidos/crear", "/pedidos/cobertura", "/pedidos/historial/**", "/pedidos/datos-frecuentes/**", "/pedidos/abandonar/**",
                                                "/pagos/niubiz/disponibilidad", "/pagos/niubiz/iniciar/**",
                                                "/pagos/niubiz/confirmar").hasAuthority("CLIENTE")
                                        .requestMatchers(HttpMethod.GET, "/comprobantes/ruc/**")
                                                .hasAnyAuthority("CLIENTE", CAJERO, ADMINISTRADOR)
                                        .requestMatchers(HttpMethod.GET, "/comprobantes/dni/**")
                                                .hasAnyAuthority(CAJERO, ADMINISTRADOR)
                                        .requestMatchers("/clientes").hasAuthority(ADMINISTRADOR)
                                        .requestMatchers("/clientes/*", "/pedidos/cancelar/**", "/pagos/porCliente/**")
                                                .hasAnyAuthority("CLIENTE", ADMINISTRADOR, CAJERO)
                                        .requestMatchers("/pedidos/crearMesero", "/pedidos/empleado/**").hasAnyAuthority(MESERO, ADMINISTRADOR)
                                        .requestMatchers("/pedidos/chef").hasAnyAuthority(CHEF, ADMINISTRADOR)
                                        .requestMatchers("/pedidos/delivery", "/pedidos/en-camino/**", "/pedidos/validar-dni-delivery/**")
                                                .hasAnyAuthority(DELIVERY, ADMINISTRADOR)
                                        .requestMatchers("/pedidos/cambiarEstado/**").hasAnyAuthority(CHEF, MESERO, CAJERO, ADMINISTRADOR)
                                        .requestMatchers("/pedidos/ListPedidos", "/pedidos/buscarPe/**", "/pedidos/buscar/**", "/pedidos/del-dia/**")
                                                .hasAnyAuthority(MESERO, CHEF, CAJERO, DELIVERY, ADMINISTRADOR)
                                        .requestMatchers("/pedidos/completar/**", "/pedidos/finalizar/**", "/pagos/**")
                                                .hasAnyAuthority(CAJERO, ADMINISTRADOR)
                                        .requestMatchers("/pedidos", "/pedidos/**").hasAuthority(ADMINISTRADOR)
                                        .anyRequest().authenticated())
                                .addFilterBefore(new LimiteIntentosFilter(), org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter.class)
                                .addFilter(jwtAuthenticationFilter)
                                .addFilterBefore(jwtAuthorizationFilter, CsrfFilter.class);

                return http.build();
        }

        // Los POST públicos no usan cookies para autenticar. El retorno de Niubiz verifica el token con el proveedor.
        // En las rutas protegidas se exige CSRF cuando hay cookies y falta un JWT validado.
        @SuppressWarnings("java:S4502")
        private static void configurarCsrf(CsrfConfigurer<HttpSecurity> csrf) {
                var rutas = PathPatternRequestMatcher.withDefaults();
                csrf.csrfTokenRepository(new CookieCsrfTokenRepository())
                        .ignoringRequestMatchers(WebSecurityConfig::solicitudSinCookiesOConBearerValidado,
                                rutas.matcher(HttpMethod.POST, "/clientes/crear"),
                                rutas.matcher(HttpMethod.POST, "/clientes/login"),
                                rutas.matcher(HttpMethod.POST, LOGIN_EMPLEADOS),
                                rutas.matcher(HttpMethod.POST, "/api/auth/recuperar-contrasena"),
                                rutas.matcher(HttpMethod.POST, "/api/auth/validar-codigo"),
                                rutas.matcher(HttpMethod.POST, "/api/auth/cambiar-contrasena"),
                                rutas.matcher(HttpMethod.POST, "/chat/enviar"),
                                rutas.matcher(HttpMethod.POST, "/pagos/niubiz/finalizar"));
        }

        private static boolean solicitudSinCookiesOConBearerValidado(HttpServletRequest request) {
                var cookies = request.getCookies();
                if (cookies == null || cookies.length == 0) {
                        return true;
                }
                String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
                var authentication = SecurityContextHolder.getContext().getAuthentication();
                return authorization != null && authorization.startsWith("Bearer ")
                        && authentication != null && authentication.isAuthenticated();
        }

        @Bean
        CorsConfigurationSource corsConfigurationSource() {
                CorsConfiguration config = new CorsConfiguration();
                config.setAllowedOrigins(frontendOrigins);
                config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
                config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Origin", "Accept"));
                config.setAllowCredentials(true);

                UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
                source.registerCorsConfiguration("/**", config);
                return source;
        }

        @Bean
        PasswordEncoder passwordEncoder() {
                return new BCryptPasswordEncoder();
        }

        @Bean
        AuthenticationManager authenticationManager() {
                return authenticationConfiguration.getAuthenticationManager();
        }
}
