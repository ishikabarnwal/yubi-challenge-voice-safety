package com.ishika.voiceguard.text;

/**
 * Verhoeff check digit algorithm using the standard dihedral group D5 tables.
 * Stateless and thread-safe: the tables are private and never modified.
 */
public final class Verhoeff {

	private static final int[][] MULTIPLICATION = {
			{ 0, 1, 2, 3, 4, 5, 6, 7, 8, 9 },
			{ 1, 2, 3, 4, 0, 6, 7, 8, 9, 5 },
			{ 2, 3, 4, 0, 1, 7, 8, 9, 5, 6 },
			{ 3, 4, 0, 1, 2, 8, 9, 5, 6, 7 },
			{ 4, 0, 1, 2, 3, 9, 5, 6, 7, 8 },
			{ 5, 9, 8, 7, 6, 0, 4, 3, 2, 1 },
			{ 6, 5, 9, 8, 7, 1, 0, 4, 3, 2 },
			{ 7, 6, 5, 9, 8, 2, 1, 0, 4, 3 },
			{ 8, 7, 6, 5, 9, 3, 2, 1, 0, 4 },
			{ 9, 8, 7, 6, 5, 4, 3, 2, 1, 0 } };

	private static final int[][] PERMUTATION = {
			{ 0, 1, 2, 3, 4, 5, 6, 7, 8, 9 },
			{ 1, 5, 7, 6, 2, 8, 3, 0, 9, 4 },
			{ 5, 8, 0, 3, 7, 9, 6, 1, 4, 2 },
			{ 8, 9, 1, 6, 0, 4, 3, 5, 2, 7 },
			{ 9, 4, 5, 3, 1, 2, 8, 7, 6, 0 },
			{ 4, 2, 8, 6, 5, 7, 3, 9, 0, 1 },
			{ 2, 7, 9, 3, 8, 0, 6, 4, 1, 5 },
			{ 7, 0, 4, 6, 9, 1, 3, 2, 5, 8 } };

	private static final int[] INVERSE = { 0, 4, 3, 2, 1, 5, 6, 7, 8, 9 };

	private Verhoeff() {
	}

	/** True if {@code digits} is a non-empty ASCII digit string whose last digit is a valid Verhoeff check digit. */
	public static boolean isValid(String digits) {
		if (!isAsciiDigits(digits)) {
			return false;
		}
		int c = 0;
		int length = digits.length();
		for (int i = 0; i < length; i++) {
			int d = digits.charAt(length - 1 - i) - '0';
			c = MULTIPLICATION[c][PERMUTATION[i % 8][d]];
		}
		return c == 0;
	}

	/**
	 * Returns the Verhoeff check digit for {@code digitsWithoutCheck}.
	 * @throws IllegalArgumentException if the input is null, empty or not all ASCII digits
	 */
	public static int checkDigit(String digitsWithoutCheck) {
		if (!isAsciiDigits(digitsWithoutCheck)) {
			throw new IllegalArgumentException("input must be a non-empty string of ASCII digits");
		}
		int c = 0;
		int length = digitsWithoutCheck.length();
		for (int i = 0; i < length; i++) {
			int d = digitsWithoutCheck.charAt(length - 1 - i) - '0';
			c = MULTIPLICATION[c][PERMUTATION[(i + 1) % 8][d]];
		}
		return INVERSE[c];
	}

	private static boolean isAsciiDigits(String s) {
		if (s == null || s.isEmpty()) {
			return false;
		}
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c < '0' || c > '9') {
				return false;
			}
		}
		return true;
	}

}
