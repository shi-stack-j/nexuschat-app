package com.shiv.chat_bakend.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PhoneNumberServiceTest {

    private final PhoneNumberService service = new PhoneNumberService();

    @Test
    void acceptsAndNormalizesValidIndianMobileFormatsToE164() {
        assertEquals("+919876543210", service.validateAndNormalizeIndianMobile("9876543210"));
        assertEquals("+919876543210", service.validateAndNormalizeIndianMobile("+919876543210"));
        assertEquals("+919876543210", service.validateAndNormalizeIndianMobile("919876543210"));
        assertEquals("+919876543210", service.validateAndNormalizeIndianMobile("+91 98765 43210"));
    }

    @Test
    void rejectsInvalidMalformedLandlineTollFreeAndNonIndianNumbers() {
        assertThrows(IllegalArgumentException.class, () -> service.validateAndNormalizeIndianMobile(""));
        assertThrows(IllegalArgumentException.class, () -> service.validateAndNormalizeIndianMobile("   "));
        assertThrows(IllegalArgumentException.class, () -> service.validateAndNormalizeIndianMobile("12345"));
        assertThrows(IllegalArgumentException.class, () -> service.validateAndNormalizeIndianMobile("abcdefghij"));
        assertThrows(IllegalArgumentException.class, () -> service.validateAndNormalizeIndianMobile("02222661234")); // landline
        assertThrows(IllegalArgumentException.class, () -> service.validateAndNormalizeIndianMobile("18001234567")); // toll-free
        assertThrows(IllegalArgumentException.class, () -> service.validateAndNormalizeIndianMobile("+14155552671")); // US number
        assertThrows(IllegalArgumentException.class, () -> service.validateAndNormalizeIndianMobile("1234567890")); // invalid range
    }
}
