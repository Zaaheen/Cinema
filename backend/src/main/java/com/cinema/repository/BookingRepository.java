package com.cinema.repository;

import com.cinema.entity.Booking;
import java.time.Instant;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, Long> {
    boolean existsByShowtimeId(Long showtimeId);

    Optional<Booking> findByBookingCodeIgnoreCase(String bookingCode);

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

    // =========================
    // BÁO CÁO ĐƠN HÀNG THEO NHÂN VIÊN TẠO
    // =========================

    @Query("""
            select count(b)
            from Booking b
            where b.channel = 'COUNTER'
              and b.status = 'PAID'
              and b.createdByUser.username = :username
              and b.createdAt >= :fromDate
              and b.createdAt < :toDate
              and exists (
                  select p.id
                  from Payment p
                  where p.booking = b
                    and p.status = 'SUCCESS'
              )
            """)
    Long countPaidCounterBookingsCreatedBy(
            @Param("username") String username,
            @Param("fromDate") Instant fromDate,
            @Param("toDate") Instant toDate
    );

    @Query("""
            select coalesce(sum(b.totalAmount), 0)
            from Booking b
            where b.channel = 'COUNTER'
              and b.status = 'PAID'
              and b.createdByUser.username = :username
              and b.createdAt >= :fromDate
              and b.createdAt < :toDate
              and exists (
                  select p.id
                  from Payment p
                  where p.booking = b
                    and p.status = 'SUCCESS'
              )
            """)
    BigDecimal sumPaidCounterRevenueCreatedBy(
            @Param("username") String username,
            @Param("fromDate") Instant fromDate,
            @Param("toDate") Instant toDate
    );


    // =========================
    // BÁO CÁO ĐƠN HÀNG THEO NHÂN VIÊN XÁC NHẬN
    // =========================

    @Query("""
            select count(b)
            from Booking b
            where b.channel = 'COUNTER'
              and b.status = 'PAID'
              and b.confirmedByUser.username = :username
              and b.confirmedAt is not null
              and b.confirmedAt >= :fromDate
              and b.confirmedAt < :toDate
              and exists (
                  select p.id
                  from Payment p
                  where p.booking = b
                    and p.status = 'SUCCESS'
                    and p.method = 'CASH'
              )
            """)
    Long countPaidCounterBookingsConfirmedBy(
            @Param("username") String username,
            @Param("fromDate") Instant fromDate,
            @Param("toDate") Instant toDate
    );

    @Query("""
            select coalesce(sum(b.totalAmount), 0)
            from Booking b
            where b.channel = 'COUNTER'
              and b.status = 'PAID'
              and b.confirmedByUser.username = :username
              and b.confirmedAt is not null
              and b.confirmedAt >= :fromDate
              and b.confirmedAt < :toDate
              and exists (
                  select p.id
                  from Payment p
                  where p.booking = b
                    and p.status = 'SUCCESS'
                    and p.method = 'CASH'
              )
            """)
    BigDecimal sumPaidCounterRevenueConfirmedBy(
            @Param("username") String username,
            @Param("fromDate") Instant fromDate,
            @Param("toDate") Instant toDate
    );

    // =========================
    // LỊCH SỬ BÁN VÉ CỦA NHÂN VIÊN
    // =========================

    @Query("""
            select distinct b
            from Booking b
            join fetch b.showtime s
            join fetch s.movie m
            join fetch s.room r
            left join fetch b.createdByUser creator
            left join fetch b.confirmedByUser confirmer
            where b.channel = 'COUNTER'
              and b.status = 'PAID'
              and (
                    creator.username = :username
                    or confirmer.username = :username
              )
              and b.createdAt >= :fromDate
              and b.createdAt < :toDate
              and exists (
                    select p.id
                    from Payment p
                    where p.booking = b
                      and p.status = 'SUCCESS'
              )
            order by b.createdAt desc
            """)
    List<Booking> findPaidCounterSalesHistory(
            @Param("username") String username,
            @Param("fromDate") Instant fromDate,
            @Param("toDate") Instant toDate
    );


}
