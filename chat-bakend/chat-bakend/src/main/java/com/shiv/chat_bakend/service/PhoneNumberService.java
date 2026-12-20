package com.shiv.chat_bakend.service;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat;
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberType;
import com.google.i18n.phonenumbers.Phonenumber.PhoneNumber;
import org.springframework.stereotype.Service;

/**
 * Validates and normalizes mobile numbers using Google libphonenumber.
 *
 * <p>Important limitation: libphonenumber validates numbering plans and plausibility only.
 * It does NOT verify whether a number is active, reachable, or owned by the registering user.
 * {@code phoneVerified} must remain {@code false} until an ownership check is implemented.</p>
 */
@Service
public class PhoneNumberService {

    public static final String DEFAULT_REGION = "IN";

    private final PhoneNumberUtil phoneNumberUtil = PhoneNumberUtil.getInstance();

    /**
     * Parses, validates (requiring a valid Indian mobile number), and returns E.164 format (e.g., {@code +919876543210}).
     *
     * @throws IllegalArgumentException with a safe user-facing message when invalid
     */
    public String validateAndNormalizeIndianMobile(String rawPhoneNumber) {
        if (rawPhoneNumber == null || rawPhoneNumber.isBlank()) {
            throw new IllegalArgumentException("Mobile number is required.");
        }

        String candidate = rawPhoneNumber.trim();
        PhoneNumber parsed;
        try {
            parsed = phoneNumberUtil.parse(candidate, DEFAULT_REGION);
        } catch (NumberParseException ex) {
            throw new IllegalArgumentException("Please enter a valid Indian mobile number.");
        }

        if (!phoneNumberUtil.isPossibleNumber(parsed)) {
            throw new IllegalArgumentException("Please enter a valid Indian mobile number.");
        }

        if (!phoneNumberUtil.isValidNumberForRegion(parsed, DEFAULT_REGION)) {
            throw new IllegalArgumentException("Only valid Indian (+91) mobile numbers are supported.");
        }

        PhoneNumberType numberType = phoneNumberUtil.getNumberType(parsed);
        if (numberType != PhoneNumberType.MOBILE && numberType != PhoneNumberType.FIXED_LINE_OR_MOBILE) {
            throw new IllegalArgumentException("Please enter a valid mobile number (landline, toll-free, or special numbers are not supported).");
        }

        return phoneNumberUtil.format(parsed, PhoneNumberFormat.E164);
    }
}
