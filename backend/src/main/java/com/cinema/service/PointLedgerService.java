package com.cinema.service;

import com.cinema.dto.booking.PointSummaryResponse;
import com.cinema.entity.Booking;
import com.cinema.entity.Member;
import com.cinema.entity.MemberPointDebt;
import com.cinema.entity.PointTransaction;
import com.cinema.exception.BusinessException;
import com.cinema.repository.MemberPointDebtRepository;
import com.cinema.repository.MemberRepository;
import com.cinema.repository.PointTransactionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PointLedgerService {
    public static final BigDecimal EARN_VND_PER_POINT = new BigDecimal("20000");
    public static final BigDecimal REDEEM_VND_PER_POINT = new BigDecimal("500");
    public static final BigDecimal MAX_REDEEM_PERCENT = new BigDecimal("20");

    private final MemberRepository members;
    private final PointTransactionRepository transactions;
    private final MemberPointDebtRepository debts;

    public PointLedgerService(MemberRepository members, PointTransactionRepository transactions,
            MemberPointDebtRepository debts) {
        this.members = members;
        this.transactions = transactions;
        this.debts = debts;
    }

    public Member lockMember(Long id) { return members.findByIdForUpdate(id).orElseThrow(); }

    public long balance(Long memberId) { return transactions.balance(memberId); }

    public long pendingRefundPoints(Long memberId) { return Math.max(0, transactions.pendingRefundPoints(memberId)); }

    public long spendableBalance(Long memberId) {
        return Math.max(0, balance(memberId) - pendingRefundPoints(memberId));
    }

    public long debt(Long memberId) {
        return openDebts(memberId).stream().mapToLong(MemberPointDebt::getRemainingPoints).sum();
    }

    public List<PointTransaction> history(Long memberId) {
        return transactions.findByMemberIdOrderByIdDesc(memberId);
    }

    @Transactional(readOnly = true)
    public PointSummaryResponse summary(String username) {
        Member member = members.findByUserUsername(username)
                .orElseThrow(() -> BusinessException.forbidden("MEMBER_REQUIRED"));
        long debtPoints = debt(member.getId());
        return new PointSummaryResponse(debtPoints > 0 ? 0 : spendableBalance(member.getId()),
                pendingRefundPoints(member.getId()), debtPoints,
                EARN_VND_PER_POINT.intValueExact(), REDEEM_VND_PER_POINT.intValueExact(),
                MAX_REDEEM_PERCENT.intValueExact(),
                history(member.getId()).stream().map(PointSummaryResponse.Entry::from).toList());
    }

    public int maxRedeemForTicketAmount(BigDecimal ticketAfterPromotion) {
        return ticketAfterPromotion.multiply(MAX_REDEEM_PERCENT)
                .divide(new BigDecimal("100")).divide(REDEEM_VND_PER_POINT, 0, RoundingMode.DOWN)
                .intValueExact();
    }

    public void recordPaid(Booking booking) {

        // Khách vãng lai không có tài khoản Member nên không ghi nhận điểm.
        if (booking.getMember() == null) {
            return;
        }

        Member member = lockMember(booking.getMember().getId());
        if (booking.getPointsUsed() > 0) {
            record(member, booking, "REDEEM", -booking.getPointsUsed(), "Điểm dùng cho đơn đặt vé");
        }
        BigDecimal paidTickets = booking.getSubtotal().subtract(booking.getDiscountAmount())
                .subtract(booking.getPointsDiscountAmount());
        int earned = paidTickets.divide(EARN_VND_PER_POINT, 0, RoundingMode.DOWN).intValueExact();
        if (earned <= 0) return;
        record(member, booking, "EARN", earned, "Điểm từ tiền vé thực trả");
        int left = earned;
        for (MemberPointDebt debt : openDebts(member.getId())) {
            int applied = Math.min(left, debt.getRemainingPoints());
            debt.setRemainingPoints(debt.getRemainingPoints() - applied);
            left -= applied;
            if (left == 0) break;
        }
        if (left != earned) {
            record(member, booking, "DEBT_REPAYMENT", left - earned, "Bù nợ điểm từ giao dịch mới");
        }
    }

    public void reverseAfterRefund(Booking booking) {

        // Khách vãng lai không có điểm thành viên để hoàn hoặc thu hồi.
        if (booking.getMember() == null) {
            return;
        }

        Member member = lockMember(booking.getMember().getId());
        if (booking.getPointsUsed() > 0) {
            record(member, booking, "REDEEM_REFUND", booking.getPointsUsed(), "Hoàn điểm đã dùng khi hoàn tiền");
        }
        int earned = transactions.findByBookingIdAndType(booking.getId(), "EARN")
                .map(PointTransaction::getPoints).orElse(0);
        int debtRepaid = -transactions.findByBookingIdAndType(booking.getId(), "DEBT_REPAYMENT")
                .map(PointTransaction::getPoints).orElse(0);
        int earnedAvailable = earned - debtRepaid;
        int recovered = (int) Math.min(earnedAvailable, Math.max(0, balance(member.getId())));
        if (recovered > 0) {
            record(member, booking, "EARN_REVERSAL", -recovered, "Thu hồi điểm khi hoàn tiền");
        }
        int shortfall = earned - recovered;
        if (shortfall > 0) {
            MemberPointDebt debt = new MemberPointDebt();
            debt.setMember(member);
            debt.setBooking(booking);
            debt.setOriginalPoints(shortfall);
            debt.setRemainingPoints(shortfall);
            debts.save(debt);
        }
    }

    private List<MemberPointDebt> openDebts(Long memberId) {
        return debts.findByMemberIdAndRemainingPointsGreaterThanOrderByIdAsc(memberId, 0);
    }

    private void record(Member member, Booking booking, String type, int points, String description) {
        PointTransaction entry = new PointTransaction();
        entry.setMember(member);
        entry.setBooking(booking);
        entry.setType(type);
        entry.setPoints(points);
        entry.setDescription(description);
        transactions.save(entry);
    }
}
