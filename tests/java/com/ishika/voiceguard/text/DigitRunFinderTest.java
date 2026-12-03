package com.ishika.voiceguard.text;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.junit.jupiter.api.Test;

class DigitRunFinderTest {

	private static final Set<String> DIGIT_WORDS = Set.of("zero", "oh", "one", "two", "three", "four", "five", "six",
			"seven", "eight", "nine", "double", "triple", "shunya", "ek", "do", "teen", "chaar", "char", "paanch", "panch",
			"chhah", "chhe", "saat", "aath", "nau");

	private final DigitRunFinder finder = new DigitRunFinder();

	@Test
	void spacedAndHyphenatedCard() {
		String text = "card 4 1 1 1-1111 1111 1111 ok";

		List<DigitRunFinder.DigitRun> runs = finder.findAll(text);

		assertThat(runs).hasSize(1);
		DigitRunFinder.DigitRun run = runs.get(0);
		assertThat(run.digits()).isEqualTo("4111111111111111");
		assertThat(text.substring(run.start(), run.end())).isEqualTo("4 1 1 1-1111 1111 1111");
	}

	@Test
	void fullySpokenCard() {
		String text = "my card is four one one one, one one one one, one one one one, one one one one thanks";

		List<DigitRunFinder.DigitRun> runs = finder.findAll(text);

		assertThat(runs).extracting(DigitRunFinder.DigitRun::digits).containsExactly("4111111111111111");
		assertThat(text.substring(runs.get(0).start(), runs.get(0).end())).startsWith("four").endsWith("one");
	}

	@Test
	void mixedDigitsAndWords() {
		String text = "pin is 4 two 9.seven-0 please";

		List<DigitRunFinder.DigitRun> runs = finder.findAll(text);

		assertThat(runs).hasSize(1);
		assertThat(runs.get(0).digits()).isEqualTo("42970");
		assertThat(text.substring(runs.get(0).start(), runs.get(0).end())).isEqualTo("4 two 9.seven-0");
	}

	@Test
	void doubleAndTripleRepeatTheNextDigit() {
		String text = "call nine double five 2 triple zero";

		List<DigitRunFinder.DigitRun> runs = finder.findAll(text);

		assertThat(runs).extracting(DigitRunFinder.DigitRun::digits).containsExactly("9552000");
	}

	@Test
	void doubleFiveAloneIsFiftyFive() {
		assertThat(finder.findAll("double five")).extracting(DigitRunFinder.DigitRun::digits)
			.containsExactly("55");
	}

	@Test
	void devanagariDigits() {
		String text = "आपका OTP ४५६७ है";

		List<DigitRunFinder.DigitRun> runs = finder.findAll(text);

		assertThat(runs).hasSize(1);
		assertThat(runs.get(0).digits()).isEqualTo("4567");
		assertThat(text.substring(runs.get(0).start(), runs.get(0).end())).isEqualTo("४५६७");
	}

	@Test
	void maskedCardGivesOnlyLastFour() {
		String text = "XXXX XXXX XXXX 1234";

		List<DigitRunFinder.DigitRun> runs = finder.findAll(text);

		assertThat(runs).containsExactly(new DigitRunFinder.DigitRun("1234", 15, 19));
	}

	@Test
	void otherCharactersEndTheRun() {
		assertThat(finder.findAll("12*34#56")).extracting(DigitRunFinder.DigitRun::digits)
			.containsExactly("12", "34", "56");
	}

	@Test
	void slashAndCommaBeforeSpaceSeparateCardFromExpiry() {
		List<DigitRunFinder.DigitRun> runs = finder.findAll("4111 1111 1111 1111, 12/27");

		assertThat(runs).extracting(DigitRunFinder.DigitRun::digits).containsExactly("4111111111111111", "12", "27");
	}

	@Test
	void ohCannotStartARun() {
		String text = "Oh, 4111 1111 1111 1111";

		List<DigitRunFinder.DigitRun> runs = finder.findAll(text);

		assertThat(runs).extracting(DigitRunFinder.DigitRun::digits).containsExactly("4111111111111111");
		assertThat(runs.get(0).start()).isEqualTo(text.indexOf('4'));
	}

	@Test
	void dotBeforeSpaceSeparatesRuns() {
		assertThat(finder.findAll("pin 1234. 5678")).extracting(DigitRunFinder.DigitRun::digits)
			.containsExactly("1234", "5678");
	}

	@Test
	void commaBeforeSpaceStillJoinsSpokenDigits() {
		assertThat(finder.findAll("four, one, one, one")).extracting(DigitRunFinder.DigitRun::digits)
			.containsExactly("4111");
	}

	@Test
	void ohAfterADigitWordIsZero() {
		assertThat(finder.findAll("one oh one")).extracting(DigitRunFinder.DigitRun::digits).containsExactly("101");
	}

	@Test
	void textWithoutDigitsGivesEmptyList() {
		assertThat(finder.findAll("someone gave notice, phone me tonight")).isEmpty();
		assertThat(finder.findAll("")).isEmpty();
	}

	@Test
	void everyRunStartsAndEndsWithDigitOrDigitWord() {
		List<String> texts = List.of("card 4 1 1 1-1111 1111 1111 ok", "pin 1234. Thanks, bye",
				"four, one; two - three ...", "call nine double five 2 triple zero.", "XXXX XXXX XXXX 1234",
				"आपका OTP ४५६७ है", " - 5 - ", "Double Five, then Oh, oh, seven/");

		for (String text : texts) {
			for (DigitRunFinder.DigitRun run : finder.findAll(text)) {
				String covered = text.substring(run.start(), run.end());
				assertThat(startsWithDigitOrWord(covered)).as("start of '%s' in '%s'", covered, text).isTrue();
				assertThat(endsWithDigitOrWord(covered)).as("end of '%s' in '%s'", covered, text).isTrue();
			}
		}
	}

	private static boolean startsWithDigitOrWord(String s) {
		if (Character.digit(s.codePointAt(0), 10) >= 0) {
			return true;
		}
		String lower = s.toLowerCase(Locale.ROOT);
		return DIGIT_WORDS.stream().anyMatch(lower::startsWith);
	}

	private static boolean endsWithDigitOrWord(String s) {
		if (Character.digit(s.codePointBefore(s.length()), 10) >= 0) {
			return true;
		}
		String lower = s.toLowerCase(Locale.ROOT);
		return DIGIT_WORDS.stream().anyMatch(lower::endsWith);
	}

	@Test
	void hinglishSpokenDigits() {
		String text = "number hai chaar paanch ek do teen shunya nau aath, theek hai";

		List<DigitRunFinder.DigitRun> runs = finder.findAll(text);

		assertThat(runs).extracting(DigitRunFinder.DigitRun::digits).containsExactly("45123098");
		assertThat(text.substring(runs.get(0).start(), runs.get(0).end())).isEqualTo("chaar paanch ek do teen shunya nau aath");
	}

}
