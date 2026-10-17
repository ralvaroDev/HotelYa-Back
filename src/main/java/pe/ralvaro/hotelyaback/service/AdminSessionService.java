package pe.ralvaro.hotelyaback.service;

import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.ralvaro.hotelyaback.repository.AdminSessionRepository;

@Service
@Transactional(readOnly = true)
public class AdminSessionService {
    private final AdminSessionRepository sessions;

    public AdminSessionService(AdminSessionRepository sessions) {
        this.sessions = sessions;
    }

    public boolean isSessionActive(UUID sessionId, String ownerSubject) {
        return sessions.findById(sessionId)
                .filter(session -> !session.revoked && session.expiresAt.isAfter(Instant.now())
                        && session.adminId.toString().equals(ownerSubject))
                .isPresent();
    }
}
