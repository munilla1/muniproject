package com.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.security.SpringSessionBackedSessionRegistry;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http, SpringSessionBackedSessionRegistry<?> registry) throws Exception {
        return http.authorizeHttpRequests(
                        auth ->
                                auth

                                        // Rutas públicas
                                        .requestMatchers(
                                                "/",
                                                "/pagPrincipalJuego",
                                                "/forgot-password",
                                                "/reset-password",
                                                "/registro-login",
                                                "/registro",
                                                "/guardar",
                                                "/css/**",
                                                "/js/**",
                                                "/imagenes/**",
                                                "/error")
                                        .permitAll()

                                        // Administración
                                        .requestMatchers("/admin/**")
                                        .hasRole("ADMIN")
                                        .anyRequest()
                                        .authenticated())
                .formLogin(
                        login ->
                                login.loginPage("/registro-login")
                                        .loginProcessingUrl("/login")
                                        .defaultSuccessUrl("/pagPrincipalJuego", false)
                                        .failureUrl("/registro-login?error=true")
                                        .permitAll())
                .logout(
                        logout ->
                                logout.logoutUrl("/logout")
                                        .logoutSuccessUrl("/pagPrincipalJuego")
                                        .invalidateHttpSession(true)
                                        .clearAuthentication(true)
                                        .deleteCookies("JSESSIONID", "SESSION")
                                        .permitAll())
                .sessionManagement(
                        session ->
                                session.sessionFixation()
                                        .migrateSession()
                                        .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                                        .maximumSessions(1)
                                        .sessionRegistry(registry)
                                        .maxSessionsPreventsLogin(false)
                                        .expiredUrl("/pagPrincipalJuego"))
                .build();
    }

    @Bean
    public SpringSessionBackedSessionRegistry<?> sessionRegistry(
            FindByIndexNameSessionRepository<?> sessionRepository) {
        return new SpringSessionBackedSessionRegistry<>(sessionRepository);
    }
}
