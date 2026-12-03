package com.ishika.voiceguard.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AadhaarCheckTest {

	private static String withCheckDigit(String elevenDigits) {
		return elevenDigits + Verhoeff.checkDigit(elevenDigits);
	}

	@Test
	void validGeneratedNumberPasses() {
		assertThat(AadhaarCheck.isValid(withCheckDigit("23456789012"))).isTrue();
	}

	@Test
	void numberStartingWithZeroOrOneFails() {
		String startsWithZero = withCheckDigit("03456789012");
		String startsWithOne = withCheckDigit("13456789012");

		assertThat(Verhoeff.isValid(startsWithZero)).isTrue();
		assertThat(Verhoeff.isValid(startsWithOne)).isTrue();
		assertThat(AadhaarCheck.isValid(startsWithZero)).isFalse();
		assertThat(AadhaarCheck.isValid(startsWithOne)).isFalse();
	}

	@Test
	void wrongLengthFails() {
		assertThat(AadhaarCheck.isValid(withCheckDigit("2345678901"))).isFalse();
		assertThat(AadhaarCheck.isValid(withCheckDigit("234567890123"))).isFalse();
		assertThat(AadhaarCheck.isValid(null)).isFalse();
	}

	@Test
	void oneChangedDigitFails() {
		String valid = withCheckDigit("23456789012");
		char changed = valid.charAt(5) == '9' ? '0' : (char) (valid.charAt(5) + 1);
		String tampered = valid.substring(0, 5) + changed + valid.substring(6);

		assertThat(AadhaarCheck.isValid(tampered)).isFalse();
	}

}
