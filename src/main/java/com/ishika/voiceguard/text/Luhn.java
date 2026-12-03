package com.ishika.voiceguard.text;

/**
 * Luhn (mod 10) check for payment card numbers. Stateless and thread-safe.
 */
public final class Luhn {

	private static final int MIN_LENGTH = 13;

	private static final int MAX_LENGTH = 19;

	private Luhn() {
	}

	/** True only for 13 to 19 ASCII digits that pass the Luhn check. */
	public static boolean isValid(String digits) {
		if (digits == null || digits.length() < MIN_LENGTH || digits.length() > MAX_LENGTH) {
			return false;
		}
		int sum = 0;
		boolean doubleIt = false;
		for (int i = digits.length() - 1; i >= 0; i--) {
			char c = digits.charAt(i);
			if (c < '0' || c > '9') {
				return false;
			}
			int d = c - '0';
			if (doubleIt) {
				d *= 2;
				if (d > 9) {
					d -= 9;
				}
			}
			sum += d;
			doubleIt = !doubleIt;
		}
		return sum % 10 == 0;
	}

}
