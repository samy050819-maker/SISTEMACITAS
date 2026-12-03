package com.syscitasmedicas.citas_backend.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.nio.charset.StandardCharsets;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new HybridPasswordEncoder();
    }

    @Bean
    public UserDetailsService userDetailsService() {
        return username -> {
            throw new UsernameNotFoundException("Autenticación gestionada por /api/auth/login");
        };
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((req, res, authEx) -> {
                            res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                            res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            res.setCharacterEncoding(StandardCharsets.UTF_8.name());
                            res.getWriter().write("{\"codigoOracle\":0,\"mensaje\":\"No autenticado. Inicie sesión para continuar.\"}");
                        })
                        .accessDeniedHandler((req, res, accessEx) -> {
                            res.setStatus(HttpServletResponse.SC_FORBIDDEN);
                            res.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            res.setCharacterEncoding(StandardCharsets.UTF_8.name());
                            res.getWriter().write("{\"codigoOracle\":0,\"mensaje\":\"No tiene permisos suficientes para acceder a este recurso.\"}");
                        })
                )
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/api/auth/login", "/api/auth/register").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/parametros/**").permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMINISTRADOR")
                        .requestMatchers("/api/reportes/**").hasRole("ADMINISTRADOR")
                        .requestMatchers("/api/auditoria/alertas-stock").hasAnyRole("ADMINISTRADOR", "FARMACEUTICO")
                        .requestMatchers("/api/auditoria/**").hasRole("ADMINISTRADOR")
                        .requestMatchers("/api/citas/cancelacion-masiva").hasRole("ADMINISTRADOR")
                        .requestMatchers("/api/agendas/**").hasAnyRole("MEDICO", "RECEPCIONISTA", "ADMINISTRADOR")
                        .requestMatchers("/api/pacientes/**").hasAnyRole("ADMINISTRADOR", "RECEPCIONISTA", "MEDICO")
                        .requestMatchers("/api/farmacia/mis-recetas").hasRole("PACIENTE")
                        .requestMatchers("/api/farmacia/recetas/historia/**").hasAnyRole("MEDICO", "ADMINISTRADOR", "PACIENTE")
                        .requestMatchers(HttpMethod.POST, "/api/farmacia/recetas").hasAnyRole("MEDICO", "ADMINISTRADOR")
                        .requestMatchers(HttpMethod.POST, "/api/farmacia/dispensar", "/api/farmacia/stock/reabastecer").hasAnyRole("FARMACEUTICO", "ADMINISTRADOR")
                        .requestMatchers("/api/farmacia/**").hasAnyRole("FARMACEUTICO", "ADMINISTRADOR", "MEDICO")
                        .requestMatchers(HttpMethod.GET, "/api/historias/incapacidades").hasAnyRole("MEDICO", "ADMINISTRADOR", "PACIENTE")
                        .requestMatchers(HttpMethod.POST, "/api/historias/**").hasAnyRole("MEDICO", "ADMINISTRADOR")
                        .requestMatchers(HttpMethod.PUT, "/api/historias/**").hasAnyRole("MEDICO", "ADMINISTRADOR")
                        .requestMatchers("/api/historias/**").hasAnyRole("MEDICO", "ADMINISTRADOR", "PACIENTE")
                        .requestMatchers("/api/citas/**").hasAnyRole("PACIENTE", "MEDICO", "RECEPCIONISTA", "ADMINISTRADOR")
                        .anyRequest().authenticated()
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
