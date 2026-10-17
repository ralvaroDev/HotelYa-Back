package pe.ralvaro.hotelyaback.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import pe.ralvaro.hotelyaback.model.AdminAccount;

public interface AdminAccountRepository extends JpaRepository<AdminAccount, Long> {
    Optional<AdminAccount> findByEmail(String email);
}
