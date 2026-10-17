package pe.ralvaro.hotelyaback.service;

import java.time.Instant;
import java.util.Locale;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.ralvaro.hotelyaback.dto.auth.AuthCredentials;
import pe.ralvaro.hotelyaback.dto.auth.AuthTokens;
import pe.ralvaro.hotelyaback.dto.auth.AuthUser;
import pe.ralvaro.hotelyaback.exception.ApiFailure;
import pe.ralvaro.hotelyaback.model.AdminAccount;
import pe.ralvaro.hotelyaback.model.AdminSession;
import pe.ralvaro.hotelyaback.repository.AdminAccountRepository;
import pe.ralvaro.hotelyaback.repository.AdminSessionRepository;
import pe.ralvaro.hotelyaback.security.AdminPrincipal;

@Service
@Transactional
public class AdminAuthService {
    private final AuthenticationManager authenticationManager;
    private final AdminJwtService jwtService;
    private final AdminRefreshTokenService refreshTokens;
    private final AdminAccountRepository accounts;
    private final AdminSessionRepository sessions;

    public AdminAuthService(@org.springframework.beans.factory.annotation.Qualifier("adminAuthenticationManager") AuthenticationManager authenticationManager, AdminJwtService jwtService, AdminAccountRepository accounts, AdminSessionRepository sessions, AdminRefreshTokenService refreshTokens) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.accounts = accounts;
        this.sessions = sessions;
        this.refreshTokens = refreshTokens;
    }

    private String normalizedEmail(String email) {
        if (email == null || email.trim().length() > 254 || !email.trim().matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))
            throw ApiFailure.field("email", "Introduce un correo válido.");
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public AuthTokens login(AuthCredentials request) {
        String email = normalizedEmail(request.email());
        final AdminPrincipal principal;
        try {
            var authenticated = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(email, request.password()));
            principal = (AdminPrincipal) authenticated.getPrincipal();
        } catch (AuthenticationException e) {
            throw new ApiFailure(401, "Correo o contraseña incorrectos.");
        }
        return newSession(accounts.findById(principal.adminId()).orElseThrow(() -> new ApiFailure(401, "Inicia sesión para continuar.")));
    }

    private AuthTokens newSession(AdminAccount account) {
        var session = new AdminSession(account.id);
        String token = refreshTokens.rotate(session);
        session = sessions.save(session);
        return tokens(account, session, token);
    }

    private AuthTokens tokens(AdminAccount account, AdminSession session, String refresh) {
        String access = jwtService.generateToken(account.id, session.id);
        return new AuthTokens(access, AdminJwtService.ACCESS_TOKEN_TTL.toSeconds(), new AuthUser(account.id, account.email), refresh, session.expiresAt);
    }

    private AdminSession cookieSession(String token) {
        return refreshTokens.sessionId(token).flatMap(sessions::findByIdForUpdate).orElse(null);
    }

    public AuthTokens refresh(String token) {
        var session = cookieSession(token);
        if (session == null || session.revoked || !session.expiresAt.isAfter(Instant.now())) return null;
        if (!refreshTokens.matches(session, token)) {
            session.revoked = true;
            return null;
        }
        return tokens(accounts.findById(session.adminId).orElseThrow(() -> new ApiFailure(401, "Inicia sesión para continuar.")), session, refreshTokens.rotate(session));
    }

    public void logout(String token) {
        var session = cookieSession(token);
        if (session != null && refreshTokens.matches(session, token))
            session.revoked = true;
    }

    @Transactional(readOnly = true)
    public AuthUser user(Long id) {
        var a = accounts.findById(id).orElse(null);
        if (a == null) throw new ApiFailure(401, "Inicia sesión para continuar.");
        return new AuthUser(a.id, a.email);
    }

}
