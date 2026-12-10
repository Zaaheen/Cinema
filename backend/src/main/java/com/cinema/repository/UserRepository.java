package com.cinema.repository;

import com.cinema.entity.User;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    boolean existsByEmailAndIdNot(String email, Long id);

    boolean existsByPhone(String phone);

    boolean existsByPhoneAndIdNot(String phone, Long id);

    @Query("select u from User u where u.role.code = 'EMPLOYEE' "
            + "and (:status is null or u.status = :status) "
            + "and (:query is null or lower(u.username) like lower(concat('%', :query, '%')) "
            + "or lower(u.fullName) like lower(concat('%', :query, '%')) "
            + "or lower(u.email) like lower(concat('%', :query, '%')) "
            + "or u.phone like concat('%', :query, '%'))")
    Page<User> searchEmployees(@Param("query") String query, @Param("status") com.cinema.entity.UserStatus status,
            Pageable pageable);

    Optional<User> findByIdAndRole_Code(Long id, String roleCode);
}
