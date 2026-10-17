package pe.ralvaro.hotelyaback.service;

import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.authentication.AuthenticationManager;
import pe.ralvaro.hotelyaback.dto.auth.AuthCredentials;
import pe.ralvaro.hotelyaback.exception.ApiFailure;
import pe.ralvaro.hotelyaback.model.AdminAccount;
import pe.ralvaro.hotelyaback.model.AdminSession;
import pe.ralvaro.hotelyaback.repository.AdminAccountRepository;
import pe.ralvaro.hotelyaback.repository.AdminSessionRepository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminAuthServiceTests {
    private final AuthenticationManager authentication = mock(AuthenticationManager.class);
    private final AdminJwtService jwt = mock(AdminJwtService.class);
    private final AdminAccountRepository accounts = mock(AdminAccountRepository.class);
    private final AdminSessionRepository sessions = mock(AdminSessionRepository.class);
    private final AdminRefreshTokenService refreshTokens = new AdminRefreshTokenService();
    private final AdminAuthService service = new AdminAuthService(authentication, jwt, accounts, sessions, refreshTokens);
    private AdminAccount account;

    @BeforeEach
    void setup() {
        account = new AdminAccount("owner@example.com", "encoded-password");
        account.id = 42L;
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"invalid", "a@b", "a b@example.com"})
    void invalidEmailsAreRejectedBeforePersistence(String email) {
        var failure = assertThrows(ApiFailure.class,
                () -> service.login(new AuthCredentials(email, "password123")));
        assertEquals(400, failure.status);
        assertTrue(failure.fields.containsKey("email"));
        verifyNoInteractions(accounts, sessions);
    }

    @Test
    void validRefreshRotatesTheTokenAndPreservesAbsoluteExpiry() {
        var session = new AdminSession(account.id);
        var previous = refreshTokens.rotate(session);
        var expiry = session.expiresAt;
        when(sessions.findByIdForUpdate(session.id)).thenReturn(Optional.of(session));
        when(accounts.findById(account.id)).thenReturn(Optional.of(account));
        when(jwt.generateToken(account.id, session.id)).thenReturn("new-access-token");

        var result = service.refresh(previous);

        assertNotNull(result);
        assertEquals("new-access-token", result.accessToken());
        assertNotEquals(previous, result.refreshToken());
        assertTrue(refreshTokens.matches(session, result.refreshToken()));
        assertEquals(expiry, result.refreshExpiresAt());
        assertFalse(session.revoked);
    }

    @Test
    void replayRevokesTheSessionAndDoesNotIssueAnotherJwt() {
        var session = new AdminSession(account.id);
        var stolen = refreshTokens.rotate(session);
        refreshTokens.rotate(session);
        when(sessions.findByIdForUpdate(session.id)).thenReturn(Optional.of(session));

        assertNull(service.refresh(stolen));
        assertTrue(session.revoked);
        verifyNoInteractions(jwt, accounts);
    }

    @Test
    void revokedAndExpiredSessionsCannotRefresh() {
        var session = new AdminSession(account.id);
        var token = refreshTokens.rotate(session);
        when(sessions.findByIdForUpdate(session.id)).thenReturn(Optional.of(session));
        session.revoked = true;
        assertNull(service.refresh(token));
        session.revoked = false;
        session.expiresAt = Instant.now().minusSeconds(60);
        assertNull(service.refresh(token));
        verifyNoInteractions(jwt, accounts);
    }

    @Test
    void missingSessionCannotRefresh() {
        assertNull(service.refresh(null));
        assertNull(service.refresh("invalid"));
        assertNull(service.refresh(refreshTokens.rotate(new AdminSession(42L))));
        verifyNoInteractions(jwt, accounts);
    }

    @Test
    void logoutRevokesOnlyTheMatchingSession() {
        var session = new AdminSession(account.id);
        var token = refreshTokens.rotate(session);
        when(sessions.findByIdForUpdate(session.id)).thenReturn(Optional.of(session));
        service.logout(session.id + ".wrong");
        assertFalse(session.revoked);
        service.logout(token);
        assertTrue(session.revoked);
    }

    @Test
    void logoutWithoutACookieDoesNothing() {
        service.logout(null);
        verifyNoInteractions(sessions);
    }

    @Test
    void currentUserRequiresAnExistingAccount() {
        when(accounts.findById(account.id)).thenReturn(Optional.of(account));
        assertEquals(account.email, service.user(account.id).email());
        assertEquals(401, assertThrows(ApiFailure.class, () -> service.user(99L)).status);
    }
}
