package com.logistics.platform.auth.util;

import com.logistics.platform.common.exception.ApiException;
import org.springframework.http.HttpStatus;

import java.util.regex.Pattern;

/**
 * Normalizes and validates Indian 10-digit mobile numbers (+91 E.164 format).
 */
public final class PhoneNumberUtils {

    private static final Pattern INDIAN_MOBILE_DIGITS = Pattern.compile("^[6-9][0-9]{9}$");

    private PhoneNumberUtils() {
    }

    public static String normalizeToTenDigits(String rawPhone) {
        if (rawPhone == null || rawPhone.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PHONE", "Enter a valid 10-digit Indian mobile number.");
        }
        String digits = rawPhone.replaceAll("\\D", "");
        if (digits.length() == 12 && digits.startsWith("91")) {
            digits = digits.substring(2);
        } else if (digits.length() == 11 && digits.startsWith("0")) {
            digits = digits.substring(1);
        }
        if (!INDIAN_MOBILE_DIGITS.matcher(digits).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PHONE", "Enter a valid 10-digit Indian mobile number starting with 6-9.");
        }
        return digits;
    }

    public static String toE164(String tenDigits) {
        return "+91" + normalizeToTenDigits(tenDigits);
    }

    public static String maskPhone(String rawPhone) {
        if (rawPhone == null || rawPhone.isBlank()) {
            return "";
        }
        String digits = rawPhone.replaceAll("\\D", "");
        if (digits.length() < 4) {
            return "****";
        }
        return "******" + digits.substring(digits.length() - 4);
    }
}
