package com.beentteum.common.security;

import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import com.beentteum.admin.config.CafeImageStorageProperties;
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /**
- 인증 없이 접근 가능한 경로.
- - 인증/가입/중복확인 endpoints: 비회원 접근
- - /error       : Spring Boot 기본 에러 경로. 막으면 404/500 이 401 로 가려진다.
- 비로그인 조회 API(예: 카페 목록)가 확정되면 여기에 추가한다.
     */
    private static final String[] PUBLIC_ENDPOINTS = {
            "/api/auth/signup",
            "/api/auth/login",
            "/api/auth/admin/login",
            "/api/auth/email-availability",
            "/api/auth/nickname-availability",
            "/error",
    };

    private static final String ADMIN_ENDPOINTS = "/api/admin/**";

@Bean
public SecurityFilterChain securityFilterChain(
        HttpSecurity http,
        JwtTokenProvider jwtTokenProvider,
        SecurityErrorHandler securityErrorHandler,
        CafeImageStorageProperties imageProperties
) throws Exception {
        String imageUrlPrefix = imageProperties.getUrlPrefix()
        .strip()
        .replaceAll("/+$", "");
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .anonymous(AbstractHttpConfigurer::disable)

.authorizeHttpRequests(auth -> auth
        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
        .requestMatchers(HttpMethod.GET, "/api/cafes").permitAll()
        .requestMatchers(HttpMethod.GET, "/api/cafes/comparison").permitAll()
        .requestMatchers(HttpMethod.GET, "/api/cafes/*").permitAll()
        .requestMatchers(ADMIN_ENDPOINTS).hasRole(Role.ADMIN.name())
        .requestMatchers(HttpMethod.GET, "/api/home/summary").permitAll()
        .requestMatchers(
                HttpMethod.GET,
                imageUrlPrefix + "/*/*"
        ).permitAll()
        .anyRequest().authenticated())

                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(securityErrorHandler)
                        .accessDeniedHandler(securityErrorHandler))
                .addFilterBefore(new JwtAuthenticationFilter(jwtTokenProvider), UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(CorsProperties corsProperties) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(corsProperties.allowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        config.setAllowCredentials(false);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}