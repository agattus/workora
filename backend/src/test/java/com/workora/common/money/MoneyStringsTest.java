package com.workora.common.money;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MoneyStringsTest {

    @Test
    void formatsHalfUpToTwoDecimalPlaces() {
        assertEquals("10.25", MoneyStrings.format(new BigDecimal("10.2500")));
        assertEquals("10.26", MoneyStrings.format(new BigDecimal("10.255")));
        assertEquals("10.20", MoneyStrings.parse("10.2", "Amount").toPlainString());
        assertEquals("INR", MoneyStrings.currency("inr"));
        assertEquals(null, MoneyStrings.parseOptional("  ", "Amount"));
        assertEquals("12.50", MoneyStrings.formatOptional(new BigDecimal("12.5")));
    }
}
