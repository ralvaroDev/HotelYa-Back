package pe.ralvaro.hotelyaback.security;

import java.util.List;

import org.springframework.security.core.userdetails.User;

public final class AdminPrincipal extends User {
    private final Long adminId;

    public AdminPrincipal(Long adminId, String email, String passwordHash) {
        super(email, passwordHash, List.of());
        this.adminId = adminId;
    }

    public Long adminId() {
        return adminId;
    }
}
