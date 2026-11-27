package com.bookworm.controller;

import com.bookworm.dto.PaymentDto.ConfirmPaymentRequest;
import com.bookworm.dto.PaymentDto.InitiatePaymentRequest;
import com.bookworm.dto.PaymentDto.PaymentResponse;
import com.bookworm.security.CurrentUser;
import com.bookworm.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payments")
@CrossOrigin(origins = "*")
@Tag(name = "Payments")
public class PaymentController {

    private final PaymentService payments;
    private final CurrentUser currentUser;

    public PaymentController(PaymentService payments, CurrentUser currentUser) {
        this.payments = payments;
        this.currentUser = currentUser;
    }

    @PostMapping("/initiate")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a payment intent for an order (CARD, UPI, NET_BANKING, COD)",
            description = "Returns an INITIATED payment with a generated transactionId (TXN-XXXXXXXX). "
                    + "Calling it again for an unpaid order re-uses the open intent.")
    public PaymentResponse initiate(@Valid @RequestBody InitiatePaymentRequest request) {
        return payments.initiate(currentUser.requireRegistered(), request);
    }

    @PostMapping("/confirm")
    @Operation(summary = "Process the payment details and mark the payment SUCCESS or FAILED",
            description = "Demo gateway: a card number ending in 0000 is declined (status FAILED, HTTP 200). "
                    + "On SUCCESS the order's paymentStatus becomes PAID.")
    public PaymentResponse confirm(@Valid @RequestBody ConfirmPaymentRequest request) {
        return payments.confirm(currentUser.requireRegistered(), request);
    }
}
