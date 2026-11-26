package com.bookworm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bookworm.config.PricingProperties;
import com.bookworm.exception.ApiException;
import com.bookworm.service.PricingService;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PricingServiceTest {

    private final PricingService pricing = new PricingService(new PricingProperties(
            new BigDecimal("0.05"), new BigDecimal("40.00"), new BigDecimal("500.00"), new BigDecimal("1.00"),
            Map.of("welcome10", new BigDecimal("10"))));

    @Test
    void appliesCouponTaxDeliveryAndPoints() {
        var quote = pricing.quote(new BigDecimal("400.00"), true, "WELCOME10", 20, 100);

        assertThat(quote.couponDiscount()).isEqualByComparingTo("40.00");
        assertThat(quote.tax()).isEqualByComparingTo("18.00");           // 5% of 360
        assertThat(quote.deliveryCharge()).isEqualByComparingTo("40.00"); // below free-delivery threshold
        assertThat(quote.giftPointsDiscount()).isEqualByComparingTo("20.00");
        assertThat(quote.totalAmount()).isEqualByComparingTo("398.00");   // 360 + 18 + 40 - 20
    }

    @Test
    void rejectsMorePointsThanTheBalance() {
        assertThatThrownBy(() -> pricing.quote(new BigDecimal("400.00"), true, null, 11, 10))
                .isInstanceOf(ApiException.class).hasMessageContaining("10 gift points");
    }

    @Test
    void restoresOnlyThePointsPartOfTheDiscount() {
        // 119.80 total discount of which 69.80 is the WELCOME10 coupon on a 698 subtotal => 50 points
        assertThat(pricing.pointsToRestore(new BigDecimal("698.00"), "WELCOME10", new BigDecimal("119.80")))
                .isEqualTo(50);
        assertThat(pricing.pointsToRestore(new BigDecimal("698.00"), "WELCOME10", new BigDecimal("69.80")))
                .isZero();
        assertThat(pricing.pointsToRestore(new BigDecimal("100.00"), null, new BigDecimal("30.00")))
                .isEqualTo(30);
    }
}
