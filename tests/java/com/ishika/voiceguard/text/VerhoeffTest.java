package com.ishika.voiceguard.text;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Random;

import org.junit.jupiter.api.Test;

class VerhoeffTest {

	@Test
	void knownValidNumberPasses() {
		assertThat(Verhoeff.isValid("2363")).isTrue();
	}

	@Test
	void wrongCheckDigitFails() {
		assertThat(Verhoeff.isValid("2364")).isFalse();
	}

	@Test
	void checkDigitOfKnownPrefix() {
		assertThat(Verhoeff.checkDigit("236")).isEqualTo(3);
	}

	@Test
	void generatedCheckDigitIsAlwaysValid() {
		Random random = new Random(42);
		for (int n = 0; n < 1000; n++) {
			StringBuilder prefix = new StringBuilder();
			for (int i = 0; i < 11; i++) {
				prefix.append(random.nextInt(10));
			}
			String full = prefix.toString() + Verhoeff.checkDigit(prefix.toString());
			assertThat(Verhoeff.isValid(full)).as(full).isTrue();
		}
	}

}
