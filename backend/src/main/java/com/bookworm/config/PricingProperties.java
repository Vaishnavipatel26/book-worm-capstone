package com.bookworm.config;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Pricing rules. The database has no tax/delivery/coupon tables, so they are configuration.
 *
 * @param taxRate               fraction applied to (subtotal - coupon discount), e.g. 0.05
 * @param deliveryCharge        flat charge for orders containing at least one physical book
 * @param freeDeliveryThreshold subtotal at or above which delivery is free
 * @param giftPointValue        INR value of one gift point
 * @param coupons               coupon code -> percentage off the subtotal (0-100)
 */
@Validated
@ConfigurationProperties(prefix = "bookworm.pricing")
public record PricingProperties(
        @NotNull @DecimalMin("0") BigDecimal taxRate,
        @NotNull @DecimalMin("0") BigDecimal deliveryCharge,
        @NotNull @DecimalMin("0") BigDecimal freeDeliveryThreshold,
        @NotNull @DecimalMin("0.01") BigDecimal giftPointValue,
        Map<String, BigDecimal> coupons) {

    public PricingProperties {
        Map<String, BigDecimal> normalised = new HashMap<>();
        if (coupons != null) {
            coupons.forEach((code, pct) -> normalised.put(code.toUpperCase(Locale.ROOT), pct));
        }
        coupons = Map.copyOf(normalised);
    }
}
