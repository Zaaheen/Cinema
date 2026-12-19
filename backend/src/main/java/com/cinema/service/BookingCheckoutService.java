package com.cinema.service;

import com.cinema.dto.booking.BookingResponse;
import com.cinema.dto.booking.CheckoutRequest;
import com.cinema.entity.Booking;
import com.cinema.entity.BookingCombo;
import com.cinema.entity.BookingPromotion;
import com.cinema.entity.BookingPromotionId;
import com.cinema.entity.Combo;
import com.cinema.entity.Member;
import com.cinema.entity.Promotion;
import com.cinema.exception.BusinessException;
import com.cinema.repository.BookingComboRepository;
import com.cinema.repository.BookingPromotionRepository;
import com.cinema.repository.BookingRepository;
import com.cinema.repository.ComboRepository;
import com.cinema.repository.PaymentRepository;
import com.cinema.repository.PromotionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingCheckoutService {
    private final BookingRepository bookings;
    private final BookingComboRepository bookingCombos;
    private final BookingPromotionRepository bookingPromotions;
    private final ComboRepository combos;
    private final PromotionRepository promotions;
    private final PaymentRepository payments;
    private final PointLedgerService points;
    private final BookingService bookingService;

    public BookingCheckoutService(BookingRepository bookings, BookingComboRepository bookingCombos,
            BookingPromotionRepository bookingPromotions, ComboRepository combos,
            PromotionRepository promotions, PaymentRepository payments, PointLedgerService points,
            BookingService bookingService) {
        this.bookings = bookings;
        this.bookingCombos = bookingCombos;
        this.bookingPromotions = bookingPromotions;
        this.combos = combos;
        this.promotions = promotions;
        this.payments = payments;
        this.points = points;
        this.bookingService = bookingService;
    }

    @Transactional
    public BookingResponse update(String username, Long bookingId, CheckoutRequest request) {
        Booking booking = bookings.findByIdForUpdate(bookingId)
                .orElseThrow(() -> BusinessException.notFound("BOOKING_NOT_FOUND"));

        if (!"ONLINE".equals(booking.getChannel())
                || booking.getMember() == null
                || booking.getMember().getUser() == null
                || !booking.getMember().getUser().getUsername().equals(username)) {

            throw BusinessException.notFound("BOOKING_NOT_FOUND");
        }
        Instant now = Instant.now();
        if (!"PENDING_PAYMENT".equals(booking.getStatus()) || booking.getExpiresAt() == null
                || !now.isBefore(booking.getExpiresAt())) {
            throw BusinessException.conflict("BOOKING_NOT_EDITABLE");
        }
        if (!payments.findByBookingIdOrderByCreatedAtDescIdDesc(bookingId).isEmpty()) {
            throw BusinessException.conflict("PAYMENT_ALREADY_STARTED");
        }

        Member member = points.lockMember(booking.getMember().getId());
        BigDecimal ticketSubtotal = booking.getSubtotal();
        Promotion promotion = request.promotionId() == null ? null : promotions
                .findPublishedById(request.promotionId(), now)
                .orElseThrow(() -> BusinessException.conflict("PROMOTION_NOT_AVAILABLE"));
        BigDecimal discount = promotion == null ? BigDecimal.ZERO : discount(ticketSubtotal, promotion);
        BigDecimal ticketAfterPromotion = ticketSubtotal.subtract(discount);
        int pointsUsed = request.pointsUsed() == null ? 0 : request.pointsUsed();
        if (pointsUsed > 0) {
            if (points.debt(member.getId()) > 0) throw BusinessException.conflict("POINT_DEBT_OUTSTANDING");
            long available = points.spendableBalance(member.getId())
                    - bookings.reservedPoints(member.getId(), bookingId, now);
            if (pointsUsed > available || pointsUsed > points.maxRedeemForTicketAmount(ticketAfterPromotion)) {
                throw BusinessException.conflict("POINTS_NOT_AVAILABLE");
            }
        }
        BigDecimal pointsDiscount = PointLedgerService.REDEEM_VND_PER_POINT
                .multiply(BigDecimal.valueOf(pointsUsed));

        List<CheckoutRequest.ComboSelection> selected = request.combos() == null ? List.of() : request.combos();
        Set<Long> unique = new HashSet<>();
        BigDecimal comboSubtotal = BigDecimal.ZERO;
        for (CheckoutRequest.ComboSelection item : selected) {
            if (!unique.add(item.comboId())) throw BusinessException.badRequest("DUPLICATE_COMBO_ID");
            if (item.quantity() == 0) continue;
            Combo combo = combos.findById(item.comboId())
                    .filter(Combo::isActive)
                    .orElseThrow(() -> BusinessException.conflict("COMBO_NOT_AVAILABLE"));
            if (combo.getPrice().signum() < 0 || combo.getPrice().stripTrailingZeros().scale() > 0) {
                throw BusinessException.conflict("COMBO_PRICE_NOT_INTEGER_VND");
            }
            comboSubtotal = comboSubtotal.add(combo.getPrice().multiply(BigDecimal.valueOf(item.quantity())));
        }
        BigDecimal total = ticketAfterPromotion.subtract(pointsDiscount).add(comboSubtotal);
        if (total.signum() <= 0 || total.stripTrailingZeros().scale() > 0) {
            throw BusinessException.conflict("BOOKING_AMOUNT_NOT_PAYABLE");
        }

        bookingCombos.deleteByBookingId(bookingId);
        bookingCombos.flush();
        for (CheckoutRequest.ComboSelection item : selected) {
            if (item.quantity() == 0) continue;
            Combo combo = combos.findById(item.comboId()).orElseThrow();
            BookingCombo line = new BookingCombo();
            line.setBooking(booking);
            line.setCombo(combo);
            line.setNameSnapshot(combo.getName());
            line.setQuantity(item.quantity());
            line.setUnitPrice(combo.getPrice());
            bookingCombos.save(line);
        }
        bookingPromotions.deleteByBookingId(bookingId);
        bookingPromotions.flush();
        if (promotion != null) {
            BookingPromotion applied = new BookingPromotion();
            BookingPromotionId id = new BookingPromotionId();
            id.setBookingId(bookingId);
            id.setPromotionId(promotion.getId());
            applied.setId(id);
            applied.setBooking(booking);
            applied.setPromotion(promotion);
            applied.setDiscountAmount(discount);
            bookingPromotions.save(applied);
        }
        booking.setDiscountAmount(discount);
        booking.setComboSubtotal(comboSubtotal);
        booking.setPointsUsed(pointsUsed);
        booking.setPointsDiscountAmount(pointsDiscount);
        booking.setTotalAmount(total);
        bookings.flush();
        return bookingService.get(username, bookingId);
    }

    @Transactional
    public BookingResponse updateCounter(
            String employeeUsername,
            Long bookingId,
            CheckoutRequest request) {

        // Kiểm tra nhân viên có quyền thao tác đơn bán tại quầy này không.
        // Nhân viên tạo đơn hoặc ADMIN mới được phép thao tác.
        bookingService.getCounterSale(employeeUsername, bookingId);

        // Khóa booking để tránh hai yêu cầu cập nhật cùng lúc.
        Booking booking = bookings.findByIdForUpdate(bookingId)
                .orElseThrow(() ->
                        BusinessException.notFound("BOOKING_NOT_FOUND"));

        if (!"COUNTER".equals(booking.getChannel())) {
            throw BusinessException.notFound("BOOKING_NOT_FOUND");
        }

        Instant now = Instant.now();

        // Chỉ được cập nhật đơn đang chờ thanh toán và chưa hết hạn giữ ghế.
        if (!"PENDING_PAYMENT".equals(booking.getStatus())
                || booking.getExpiresAt() == null
                || !now.isBefore(booking.getExpiresAt())) {
            throw BusinessException.conflict("BOOKING_NOT_EDITABLE");
        }

        // Không cho sửa đơn khi đã bắt đầu thanh toán.
        if (!payments.findByBookingIdOrderByCreatedAtDescIdDesc(bookingId).isEmpty()) {
            throw BusinessException.conflict("PAYMENT_ALREADY_STARTED");
        }

        BigDecimal ticketSubtotal = booking.getSubtotal();

        // 1. Kiểm tra khuyến mãi.
        Promotion promotion = request.promotionId() == null
                ? null
                : promotions.findPublishedById(request.promotionId(), now)
                .orElseThrow(() ->
                        BusinessException.conflict("PROMOTION_NOT_AVAILABLE"));

        // Khuyến mãi chỉ giảm trên tiền vé.
        BigDecimal discount = promotion == null
                ? BigDecimal.ZERO
                : discount(ticketSubtotal, promotion);

        BigDecimal ticketAfterPromotion = ticketSubtotal.subtract(discount);

        // 2. Kiểm tra điểm thành viên.
        int pointsUsed = request.pointsUsed() == null
                ? 0
                : request.pointsUsed();

        if (pointsUsed > 0) {

            // Khách vãng lai không được sử dụng điểm.
            if (booking.getMember() == null) {
                throw BusinessException.conflict("MEMBER_REQUIRED_FOR_POINTS");
            }

            Long memberId = booking.getMember().getId();

            // Khóa thành viên để tránh sử dụng điểm đồng thời ở nhiều đơn.
            points.lockMember(memberId);

            // Thành viên còn nợ điểm thì không được đổi điểm.
            if (points.debt(memberId) > 0) {
                throw BusinessException.conflict("POINT_DEBT_OUTSTANDING");
            }

            // Trừ phần điểm đã được giữ cho các booking khác.
            long available = points.spendableBalance(memberId)
                    - bookings.reservedPoints(memberId, bookingId, now);

            // Kiểm tra số điểm có thể sử dụng.
            if (pointsUsed > available
                    || pointsUsed > points.maxRedeemForTicketAmount(ticketAfterPromotion)) {
                throw BusinessException.conflict("POINTS_NOT_AVAILABLE");
            }
        }

        BigDecimal pointsDiscount =
                PointLedgerService.REDEEM_VND_PER_POINT
                        .multiply(BigDecimal.valueOf(pointsUsed));

        // 3. Kiểm tra và tính tiền combo.
        List<CheckoutRequest.ComboSelection> selected =
                request.combos() == null ? List.of() : request.combos();

        Set<Long> unique = new HashSet<>();
        BigDecimal comboSubtotal = BigDecimal.ZERO;

        for (CheckoutRequest.ComboSelection item : selected) {

            if (!unique.add(item.comboId())) {
                throw BusinessException.badRequest("DUPLICATE_COMBO_ID");
            }

            if (item.quantity() == 0) {
                continue;
            }

            Combo combo = combos.findById(item.comboId())
                    .filter(Combo::isActive)
                    .orElseThrow(() ->
                            BusinessException.conflict("COMBO_NOT_AVAILABLE"));

            if (combo.getPrice().signum() < 0
                    || combo.getPrice().stripTrailingZeros().scale() > 0) {
                throw BusinessException.conflict("COMBO_PRICE_NOT_INTEGER_VND");
            }

            comboSubtotal = comboSubtotal.add(
                    combo.getPrice().multiply(
                            BigDecimal.valueOf(item.quantity())));
        }

        // 4. Tính tổng tiền.
        // Khuyến mãi và điểm chỉ áp dụng trên tiền vé.
        // Combo được cộng nguyên giá.
        BigDecimal total = ticketAfterPromotion
                .subtract(pointsDiscount)
                .add(comboSubtotal);

        if (total.signum() <= 0
                || total.stripTrailingZeros().scale() > 0) {
            throw BusinessException.conflict("BOOKING_AMOUNT_NOT_PAYABLE");
        }

        // 5. Xóa danh sách combo cũ của booking.
        bookingCombos.deleteByBookingId(bookingId);
        bookingCombos.flush();

        // Lưu lại combo mới theo giá tại thời điểm mua.
        for (CheckoutRequest.ComboSelection item : selected) {

            if (item.quantity() == 0) {
                continue;
            }

            Combo combo = combos.findById(item.comboId()).orElseThrow();

            BookingCombo line = new BookingCombo();
            line.setBooking(booking);
            line.setCombo(combo);
            line.setNameSnapshot(combo.getName());
            line.setQuantity(item.quantity());
            line.setUnitPrice(combo.getPrice());

            bookingCombos.save(line);
        }

        // 6. Xóa khuyến mãi cũ.
        bookingPromotions.deleteByBookingId(bookingId);
        bookingPromotions.flush();

        // Lưu khuyến mãi mới nếu có.
        if (promotion != null) {

            BookingPromotion applied = new BookingPromotion();

            BookingPromotionId id = new BookingPromotionId();
            id.setBookingId(bookingId);
            id.setPromotionId(promotion.getId());

            applied.setId(id);
            applied.setBooking(booking);
            applied.setPromotion(promotion);
            applied.setDiscountAmount(discount);

            bookingPromotions.save(applied);
        }

        // 7. Cập nhật số tiền vào booking.
        booking.setDiscountAmount(discount);
        booking.setComboSubtotal(comboSubtotal);
        booking.setPointsUsed(pointsUsed);
        booking.setPointsDiscountAmount(pointsDiscount);
        booking.setTotalAmount(total);

        bookings.flush();

        // Trả về thông tin đơn bán vé tại quầy.
        return bookingService.getCounterSale(employeeUsername, bookingId);
    }


    private static BigDecimal discount(
            BigDecimal ticketSubtotal,
            Promotion promotion) {

        BigDecimal value = promotion.getDiscountValue();

        if (value == null || value.signum() < 0) {
            throw BusinessException.conflict("PROMOTION_NOT_AVAILABLE");
        }

        BigDecimal calculated;

        if ("PERCENT".equals(promotion.getDiscountType())) {

            if (value.compareTo(new BigDecimal("100")) > 0) {
                throw BusinessException.conflict("PROMOTION_NOT_AVAILABLE");
            }

            calculated = ticketSubtotal
                    .multiply(value)
                    .divide(new BigDecimal("100"), 0, RoundingMode.DOWN);

        } else if ("FIXED".equals(promotion.getDiscountType())) {

            if (value.stripTrailingZeros().scale() > 0) {
                throw BusinessException.conflict(
                        "PROMOTION_AMOUNT_NOT_INTEGER_VND");
            }

            calculated = value;

        } else {
            throw BusinessException.conflict("PROMOTION_NOT_AVAILABLE");
        }

        // Không cho tiền giảm vượt quá tiền vé.
        return calculated.min(ticketSubtotal);
    }
}
