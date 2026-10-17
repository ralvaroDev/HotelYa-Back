package pe.ralvaro.hotelyaback.security;

import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.ralvaro.hotelyaback.repository.AdminAccountRepository;

@Service
@Transactional(readOnly = true)
public class AdminUserDetailsService implements UserDetailsService {
    private final AdminAccountRepository accounts;

    public AdminUserDetailsService(AdminAccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    public AdminPrincipal loadUserByUsername(String email) {
        var account = accounts.findByEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("Correo o contraseña incorrectos."));
        return new AdminPrincipal(account.id, account.email, account.passwordHash);
    }
}
