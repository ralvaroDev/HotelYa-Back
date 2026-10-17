package pe.ralvaro.hotelyaback.model;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "admin_account")
public class AdminAccount {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;
    @Column(nullable = false, unique = true, length = 254)
    public String email;
    @Column(name = "password_hash", nullable = false, length = 100)
    public String passwordHash;
    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    protected AdminAccount() {
    }

    public AdminAccount(String email, String hash) {
        this.email = email;
        passwordHash = hash;
        createdAt = Instant.now();
    }
}
