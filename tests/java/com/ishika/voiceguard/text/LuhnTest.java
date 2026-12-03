package com.ishika.voiceguard.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LuhnTest {

	@Test
	void validCardPasses() {
		assertThat(Luhn.isValid("4111111111111111")).isTrue();
	}

	@Test
	void wrongCheckDigitFails() {
		assertThat(Luhn.isValid("4111111111111112")).isFalse();
	}

	@Test
	void tooShortFails() {
		// "42" passes the Luhn sum but has fewer than 13 digits
		assertThat(Luhn.isValid("42")).isFalse();
		assertThat(Luhn.isValid("411111111111")).isFalse();
	}

	@Test
	void tooLongFails() {
		// 20 digits that pass the Luhn sum
		assertThat(Luhn.isValid("41111111111111111115")).isFalse();
	}

	@Test
	void nonDigitsAndNullFail() {
		assertThat(Luhn.isValid("4111-1111-1111-1111")).isFalse();
		assertThat(Luhn.isValid(null)).isFalse();
	}

}
