package com.bookworm.service;

import com.bookworm.config.PricingProperties;
import com.bookworm.exception.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** All price arithmetic for checkout. Amounts are INR with two decimals, rounded HALF_UP. */
@Service
public class PricingService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final PricingProperties props;

    public PricingService(PricingProperties props) {
        this.props = props;
    }

    /**
     * @param subtotal           sum of unit price x quantity
     * @param couponDiscount     percentage coupon applied on the subtotal
     * @param tax                tax on (subtotal - couponDiscount)
     * @param deliveryCharge     0 for eBook-only orders or when the subtotal reaches the free-delivery threshold
     * @param giftPointsRedeemed points actually used (capped so the total never goes below zero)
     * @param giftPointsDiscount value of the redeemed points
     * @param totalAmount        subtotal - couponDiscount + tax + deliveryCharge - giftPointsDiscount
     */
    public record Quote(BigDecimal subtotal, BigDecimal couponDiscount, BigDecimal tax, BigDecimal deliveryCharge,
                        int giftPointsRedeemed, BigDecimal giftPointsDiscount, BigDecimal totalAmount) {

        /** discount_amount column: coupon + gift point value. */
        public BigDecimal totalDiscount() {
            return couponDiscount.add(giftPointsDiscount);
        }
    }

    public Quote quote(BigDecimal subtotal, boolean hasPhysicalItems, String couponCode, int requestedPoints,
                       int pointsBalance) {
        if (requestedPoints > pointsBalance) {
            throw ApiException.unprocessable("INSUFFICIENT_GIFT_POINTS",
                    "You only have " + pointsBalance + " gift points");
        }
        BigDecimal couponDiscount = BigDecimal.ZERO.setScale(2);
        if (couponCode != null && !couponCode.isBlank()) {
            BigDecimal percent = couponPercent(couponCode)
                    .orElseThrow(() -> ApiException.unprocessable("INVALID_COUPON", "Coupon code is not valid"));
            couponDiscount = percentOf(subtotal, percent);
        }
        BigDecimal taxable = subtotal.subtract(couponDiscount);
        BigDecimal tax = taxable.multiply(props.taxRate()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal delivery = !hasPhysicalItems || subtotal.compareTo(props.freeDeliveryThreshold()) >= 0
                ? BigDecimal.ZERO.setScale(2)
                : props.deliveryCharge().setScale(2, RoundingMode.HALF_UP);

        BigDecimal payable = taxable.add(tax).add(delivery);
        // Never let points reduce the order below zero.
        int maxUsablePoints = payable.divideToIntegralValue(props.giftPointValue()).intValue();
        int points = Math.min(requestedPoints, maxUsablePoints);
        BigDecimal pointsDiscount = props.giftPointValue().multiply(BigDecimal.valueOf(points))
                .setScale(2, RoundingMode.HALF_UP);

        return new Quote(subtotal.setScale(2, RoundingMode.HALF_UP), couponDiscount, tax, delivery, points,
                pointsDiscount, payable.subtract(pointsDiscount).setScale(2, RoundingMode.HALF_UP));
    }

    /**
     * Gift points to give back when an order is cancelled. The schema stores only the combined
     * discount_amount, so the coupon part is recomputed from the stored coupon code and the rest is points.
     */
    public int pointsToRestore(BigDecimal subtotal, String couponCode, BigDecimal discountAmount) {
        BigDecimal coupon = couponCode == null ? BigDecimal.ZERO
                : couponPercent(couponCode).map(p -> percentOf(subtotal, p)).orElse(BigDecimal.ZERO);
        BigDecimal pointsValue = discountAmount.subtract(coupon);
        if (pointsValue.signum() <= 0) {
            return 0;
        }
        return pointsValue.divideToIntegralValue(props.giftPointValue()).intValue();
    }

    private Optional<BigDecimal> couponPercent(String code) {
        return Optional.ofNullable(props.coupons().get(code.trim().toUpperCase(Locale.ROOT)));
    }

    private static BigDecimal percentOf(BigDecimal amount, BigDecimal percent) {
        return amount.multiply(percent).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }
}
