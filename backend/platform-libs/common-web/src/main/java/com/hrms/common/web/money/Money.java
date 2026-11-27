package com.hrms.common.web.money;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Money on the API (ADR 0004): amount serialized as a string so no client ever parses it as a
 * floating-point number. {@code {"amount": "12500.00", "currency": "INR"}}.
 */
public record Money(@JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal amount, String currency) {

    private static final Pattern CURRENCY = Pattern.compile("^[A-Z]{3}$");

    public Money {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currency, "currency");
        if (!CURRENCY.matcher(currency).matches()) {
            throw new IllegalArgumentException("currency must be an ISO-4217 code, got '" + currency + "'");
        }
        amount = amount.setScale(2, RoundingMode.HALF_UP);
    }

    public static Money inr(String amount) {
        return new Money(new BigDecimal(amount), "INR");
    }
}
