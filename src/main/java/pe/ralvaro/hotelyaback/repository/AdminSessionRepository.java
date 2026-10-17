package pe.ralvaro.hotelyaback.repository;

import jakarta.persistence.LockModeType;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pe.ralvaro.hotelyaback.model.AdminSession;

public interface AdminSessionRepository extends JpaRepository<AdminSession, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AdminSession s where s.id = :id")
    Optional<AdminSession> findByIdForUpdate(@Param("id") UUID id);
}
