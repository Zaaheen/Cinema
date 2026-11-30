package com.cinema.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "booking_cancellations")
@Getter @Setter @NoArgsConstructor
public class BookingCancellation {
    @Id @Column(name = "booking_id") private Long bookingId;
    @OneToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "booking_id", insertable = false, updatable = false) private Booking booking;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "cancelled_by_user_id", nullable = false) private User cancelledBy;
    @Column(length = 500) private String reason;
    @Column(name = "cancelled_at", nullable = false) private Instant cancelledAt;
    @Column(name = "refund_amount", nullable = false, precision = 12, scale = 2) private BigDecimal refundAmount;
    @Column(name = "refund_status", nullable = false, length = 20) private String refundStatus;
    @Column(name = "refund_reference", length = 120) private String refundReference;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "refund_confirmed_by_user_id") private User refundConfirmedBy;
    @Column(name = "refund_confirmed_at") private Instant refundConfirmedAt;
}
