package com.cinema.repository;

import com.cinema.entity.Payment;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByProviderReference(String reference);
    Optional<Payment> findFirstByBookingIdAndStatusOrderByCreatedAtDesc(Long bookingId, String status);
    boolean existsByBookingIdAndStatus(Long bookingId, String status);
    boolean existsByVnpTransactionNoAndStatusIn(String transactionNo, java.util.Collection<String> statuses);
    List<Payment> findByBookingIdOrderByCreatedAtDescIdDesc(Long bookingId);
}
