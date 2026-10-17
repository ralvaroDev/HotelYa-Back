package pe.ralvaro.hotelyaback.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.web.cors.CorsConfigurationSource;
import pe.ralvaro.hotelyaback.security.AdminUserDetailsService;
import pe.ralvaro.hotelyaback.security.AdminSessionJwtValidator;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

@Configuration
public class AdminSecurityConfiguration {
    private static OAuth2TokenValidatorResult invalid() {
        return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Sesión no válida.", null));
    }

    @Bean
    AuthenticationManager adminAuthenticationManager(AdminUserDetailsService users, PasswordEncoder passwords) {
        var provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(passwords);
        return new ProviderManager(provider);
    }

    private SecretKeySpec key(String secret) {
        if (secret.getBytes(StandardCharsets.UTF_8).length < 32)
            throw new IllegalArgumentException("HOTELYA_JWT_SECRET debe contener al menos 32 bytes.");
        return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    JwtDecoder adminJwtDecoder(@Value("${owner.jwt.secret}") String secret, AdminSessionJwtValidator sessionValidator) {
        var decoder = NimbusJwtDecoder.withSecretKey(key(secret)).macAlgorithm(MacAlgorithm.HS256).build();
        OAuth2TokenValidator<Jwt> audience = jwt -> jwt.getAudience().contains("hotelya-admin") ? OAuth2TokenValidatorResult.success() : invalid();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer("hotelya"), audience, sessionValidator));
        return decoder;
    }

    @Bean
    @org.springframework.core.annotation.Order(1)
    SecurityFilterChain adminSecurity(HttpSecurity http, @org.springframework.beans.factory.annotation.Qualifier("adminJwtDecoder") JwtDecoder decoder, @Value("${owner.cookie.secure:false}") boolean secure, @org.springframework.beans.factory.annotation.Qualifier("corsConfigurationSource") CorsConfigurationSource source) throws Exception {
        var csrf = new CookieCsrfTokenRepository();
        csrf.setCookieName("HOTELYA_ADMIN_XSRF");
        csrf.setCookiePath("/api/admin/auth");
        csrf.setCookieCustomizer(cookie -> cookie.httpOnly(true).secure(secure).sameSite(secure ? "None" : "Lax"));
        return http.securityMatcher("/api/admin/**")
                .cors(c -> c.configurationSource(source))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(c -> c.csrfTokenRepository(csrf))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/api/admin/auth/csrf", "/api/admin/auth/login", "/api/admin/auth/refresh", "/api/admin/auth/logout").permitAll()
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/admin/auth/me", "/api/admin/hotels", "/api/admin/hotels/*").authenticated()
                        .anyRequest().denyAll())
                .oauth2ResourceServer(o -> o.jwt(j -> j.decoder(decoder))
                        .authenticationEntryPoint((req, res, e) -> {
                            res.setStatus(401);
                            res.setContentType("application/json");
                            res.getWriter().write("{\"message\":\"Inicia sesión como administrador.\",\"fields\":{}}");
                        }))
                .exceptionHandling(e -> e.authenticationEntryPoint((req, res, x) -> {
                            res.setStatus(401);
                            res.setContentType("application/json");
                            res.getWriter().write("{\"message\":\"Inicia sesión para continuar.\",\"fields\":{}}");
                        })
                        .accessDeniedHandler((req, res, x) -> {
                            res.setStatus(403);
                            res.setContentType("application/json");
                            res.getWriter().write("{\"message\":\"La solicitud no está autorizada.\",\"fields\":{}}");
                        }))
                .build();
    }

}
