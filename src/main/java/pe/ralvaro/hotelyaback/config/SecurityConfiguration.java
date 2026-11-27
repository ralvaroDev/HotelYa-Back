package pe.ralvaro.hotelyaback.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import pe.ralvaro.hotelyaback.security.OwnerUserDetailsService;
import pe.ralvaro.hotelyaback.security.SessionJwtValidator;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Configuration
public class SecurityConfiguration {
    private static OAuth2TokenValidatorResult invalid() {
        return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Sesión no válida.", null));
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    @org.springframework.context.annotation.Primary
    AuthenticationManager authenticationManager(OwnerUserDetailsService users, PasswordEncoder passwords) {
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
    JwtEncoder jwtEncoder(@Value("${owner.jwt.secret}") String secret) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key(secret)));
    }

    @Bean
    @org.springframework.context.annotation.Primary
    JwtDecoder jwtDecoder(@Value("${owner.jwt.secret}") String secret, SessionJwtValidator sessionValidator) {
        var decoder = NimbusJwtDecoder.withSecretKey(key(secret)).macAlgorithm(MacAlgorithm.HS256).build();
        OAuth2TokenValidator<Jwt> audience = jwt -> jwt.getAudience().contains("hotelya-owner") ? OAuth2TokenValidatorResult.success() : invalid();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer("hotelya"), audience, sessionValidator));
        return decoder;
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, @Value("${owner.cookie.secure:false}") boolean secure, @org.springframework.beans.factory.annotation.Qualifier("corsConfigurationSource") CorsConfigurationSource source) throws Exception {
        var csrf = new CookieCsrfTokenRepository();
        csrf.setCookiePath("/api/auth");
        csrf.setCookieCustomizer(cookie -> cookie.httpOnly(true).secure(secure).sameSite(secure ? "None" : "Lax"));
        var reviewWrite = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/hotels/{hotelId}/reviews");
        var reservationWrite = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/api/reservations");
        return http.cors(c -> c.configurationSource(source)).sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(c -> c.csrfTokenRepository(csrf).ignoringRequestMatchers("/api/owner/**").ignoringRequestMatchers(reviewWrite, reservationWrite))
                .authorizeHttpRequests(a -> a.dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll().requestMatchers("/api/owner/**", "/api/auth/me", "/api/reservations", "/api/reservations/**").authenticated()
                        .requestMatchers(reviewWrite).authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/hotels/{hotelId}/reviews/me").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/hotels/**", "/api/media/**", "/api/auth/csrf").permitAll()
                        .requestMatchers("/api/auth/register", "/api/auth/login", "/api/auth/refresh", "/api/auth/logout").permitAll()
                        .anyRequest().denyAll())
                .oauth2ResourceServer(o -> o.jwt(j -> {
                }).authenticationEntryPoint((req, res, e) -> {
                    res.setStatus(401);
                    res.setContentType("application/json");
                    res.getWriter().write("{\"message\":\"Inicia sesión para continuar.\",\"fields\":{}}");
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

    @Bean
    CorsConfigurationSource corsConfigurationSource(@Value("${catalog.cors.allowed-origins}") String[] origins) {
        var config = new CorsConfiguration();
        config.setAllowedOrigins(List.of(origins));
        config.setAllowCredentials(true);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-XSRF-TOKEN"));
        config.setMaxAge(3600L);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
