package pe.ralvaro.hotelyaback.model;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "admin_session")
public class AdminSession {
    @Id
    public UUID id;
    @Column(name = "admin_id", nullable = false)
    public Long adminId;
    @Column(name = "refresh_hash", nullable = false, length = 64)
    public String refreshHash;
    @Column(name = "expires_at", nullable = false)
    public Instant expiresAt;
    @Column(nullable = false)
    public boolean revoked;

    protected AdminSession() {
    }

    public AdminSession(Long adminId) {
        id = UUID.randomUUID();
        this.adminId = adminId;
        expiresAt = Instant.now().plusSeconds(7 * 86400);
    }
}
