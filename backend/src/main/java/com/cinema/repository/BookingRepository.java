package com.cinema.repository;

import com.cinema.entity.Booking;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    boolean existsByShowtimeId(Long showtimeId);

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") Long id);

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Booking b where b.showtime.id = :showtimeId and b.status = 'PENDING_PAYMENT' and b.expiresAt <= :now order by b.id")
    List<Booking> findExpiredHolds(@Param("showtimeId") Long showtimeId, @Param("now") Instant now);

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    List<Booking> findTop100ByStatusAndExpiresAtBeforeOrderByIdAsc(String status, Instant now);

    List<Booking> findByMemberUserUsernameOrderByCreatedAtDesc(String username);

    @Query("select coalesce(sum(b.pointsUsed), 0) from Booking b where b.member.id = :memberId "
            + "and b.id <> :bookingId and b.status = 'PENDING_PAYMENT' and b.expiresAt > :now")
    long reservedPoints(@Param("memberId") Long memberId, @Param("bookingId") Long bookingId,
            @Param("now") Instant now);
}
