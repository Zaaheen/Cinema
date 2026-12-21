
package com.cinema.repository;

import com.cinema.entity.Member;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MemberRepository extends JpaRepository<Member, Long> {

    Optional<Member> findByUserUsername(String username);

    boolean existsByUserId(Long userId);

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Member m where m.id = :id")
    Optional<Member> findByIdForUpdate(@Param("id") Long id);

    Optional<Member> findByMemberCode(String memberCode);

    boolean existsByMemberCode(String memberCode);
    Optional<Member> findByUserPhone(String phone);

    Optional<Member> findByUserEmail(String email);
}
