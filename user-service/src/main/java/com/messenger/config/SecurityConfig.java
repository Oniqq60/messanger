package com.messenger.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, AppProperties appProperties) throws Exception {
        http
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        // ✅ Публичные эндпоинты (в порядке приоритета!)
                        .requestMatchers("/actuator/**").permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers("/actuator/info").permitAll()
                        .requestMatchers("/actuator/metrics").permitAll()
                        .requestMatchers("/actuator/prometheus").permitAll()
                        .requestMatchers("/grpc.health.v1.Health/**").permitAll()
                        .requestMatchers("/grpc.reflection.v1alpha.ServerReflection/**").permitAll()
                        // ✅ Регистрация и логин — публичные
                        .requestMatchers("/messenger.user.v1.UserService/Register").permitAll()
                        .requestMatchers("/messenger.user.v1.UserService/Login").permitAll()
                        // ✅ Все остальные gRPC методы — требуют токен
                        .requestMatchers("/messenger.user.v1.UserService/**").authenticated()
                        // ✅ Всё остальное — защищено
                        .anyRequest().authenticated()
                )
                .oauth2ResourceServer(oauth2 ->
                        oauth2.jwt(jwt -> jwt.jwkSetUri(
                                appProperties.getSecurity().getJwkSetUri()
                        ))
                );
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }
}