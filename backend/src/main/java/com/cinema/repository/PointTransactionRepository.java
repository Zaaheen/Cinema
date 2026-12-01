package com.cinema.repository;

import com.cinema.entity.PointTransaction;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PointTransactionRepository extends JpaRepository<PointTransaction, Long> {
    @Query("select coalesce(sum(p.points), 0) from PointTransaction p where p.member.id = :memberId")
    long balance(@Param("memberId") Long memberId);
    @Query("select coalesce(sum(p.points), 0) from PointTransaction p "
            + "where p.member.id = :memberId and p.booking.status = 'REFUND_PENDING' "
            + "and p.type in ('EARN', 'DEBT_REPAYMENT')")
    long pendingRefundPoints(@Param("memberId") Long memberId);
    Optional<PointTransaction> findByBookingIdAndType(Long bookingId, String type);
    List<PointTransaction> findByMemberIdOrderByIdDesc(Long memberId);
}
