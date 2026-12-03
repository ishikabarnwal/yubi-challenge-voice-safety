package com.ishika.voiceguard.text;

/**
 * Structural check for Aadhaar numbers. Stateless and thread-safe.
 */
public final class AadhaarCheck {

	private static final int LENGTH = 12;

	private AadhaarCheck() {
	}

	/** True only for exactly 12 ASCII digits, first digit 2-9, that pass the Verhoeff check. */
	public static boolean isValid(String digits) {
		if (digits == null || digits.length() != LENGTH) {
			return false;
		}
		char first = digits.charAt(0);
		if (first < '2' || first > '9') {
			return false;
		}
		return Verhoeff.isValid(digits);
	}

}
