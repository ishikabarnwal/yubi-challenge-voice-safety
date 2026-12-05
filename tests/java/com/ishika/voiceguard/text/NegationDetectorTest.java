package com.ishika.voiceguard.text;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class NegationDetectorTest {

	private final NegationDetector detector = new NegationDetector(
			List.of("not", "never", "no", "don't", "do not", "won't", "will not", "cannot", "can't"));

	private boolean negated(String text, String match) {
		return detector.isNegated(text, text.indexOf(match));
	}

	@Test
	void cueRightBeforeMatchNegates() {
		assertThat(negated("We will never ask for your OTP", "ask for your OTP")).isTrue();
	}

	@Test
	void cueInPreviousSentenceDoesNotNegate() {
		assertThat(negated("We never call late. Please tell me your OTP", "tell me your OTP")).isFalse();
	}

	@Test
	void cueInPreviousClauseAfterSemicolonOrQuestionMarkDoesNotNegate() {
		assertThat(negated("Don't worry; share your OTP", "share your OTP")).isFalse();
		assertThat(negated("Not now? Share your OTP", "Share your OTP")).isFalse();
	}

	@Test
	void cueBeforeHindiDandaDoesNotNegate() {
		assertThat(negated("Hum never call karte । Please share your OTP", "share your OTP")).isFalse();
	}

	@Test
	void cueBeforeCommaDoesNotNegate() {
		assertThat(negated("No, please tell me your OTP", "tell me your OTP")).isFalse();
	}

	@Test
	void noBeforeClaimNegates() {
		assertThat(negated("There are no guaranteed returns", "guaranteed returns")).isTrue();
	}

	@Test
	void cueOutsideWindowDoesNotNegate() {
		assertThat(negated("We never really want you to please share the OTP", "share the OTP")).isFalse();
	}

	@Test
	void largerWindowReachesFartherCue() {
		NegationDetector wide = new NegationDetector(List.of("never"), 8);
		String text = "We never really want you to please share the OTP";

		assertThat(wide.isNegated(text, text.indexOf("share the OTP"))).isTrue();
	}

	@Test
	void cueBeforeButDoesNotNegate() {
		assertThat(negated("I can't stay long but share your OTP", "share your OTP")).isFalse();
	}

	@Test
	void cueAfterButNegates() {
		assertThat(negated("Banks call often, but we never ask for the OTP", "ask for the OTP")).isTrue();
	}

	@Test
	void multiWordAndCurlyApostropheCuesNegate() {
		assertThat(negated("Please do not share your OTP", "share your OTP")).isTrue();
		assertThat(negated("We won’t ask for your PIN", "ask for your PIN")).isTrue();
	}

	@Test
	void cueMustBeAWholeWord() {
		assertThat(negated("I know you can share your OTP", "share your OTP")).isFalse();
	}

	@Test
	void negationInAConditionDoesNotReachPastThenOrToh() {
		assertThat(negated("If you don't pay then the police will come", "the police will come")).isFalse();
		NegationDetector hinglish = new NegationDetector(List.of("nahi", "mat"), 5);
		String threat = "Paisa nahi bhara toh aadmi bhejenge";
		assertThat(hinglish.isNegated(threat, threat.indexOf("aadmi"))).isFalse();
		String plain = "Paisa nahi bhara aur aadmi bhejenge";
		assertThat(hinglish.isNegated(plain, plain.indexOf("aadmi"))).isTrue();
		String otherwise = "Aaj pay karo mat bhulo warna aadmi bhejenge";
		assertThat(hinglish.isNegated(otherwise, otherwise.indexOf("aadmi"))).isFalse();
	}

	@Test
	void cueInsideTheGapOfAGapPhraseNegatesIt() {
		PhraseMatcher gap = new PhraseMatcher(List.of("return* ... guarantee*"));
		String text = "Returns are not guaranteed.";
		PhraseMatcher.Match match = gap.findAll(text).get(0);

		assertThat(detector.isNegated(text, match)).isTrue();
	}

	@Test
	void cueThatIsPartOfThePhraseDoesNotNegateIt() {
		PhraseMatcher gap = new PhraseMatcher(List.of("don't want ... calls"));
		String text = "I don't want any calls.";
		PhraseMatcher.Match match = gap.findAll(text).get(0);

		assertThat(detector.isNegated(text, match)).isFalse();
	}

	@Test
	void cueInsideAPlainPhraseMatchIsIgnored() {
		PhraseMatcher plain = new PhraseMatcher(List.of("not a human"));
		String text = "I am not a human, I am an AI.";
		PhraseMatcher.Match match = plain.findAll(text).get(0);

		assertThat(detector.isNegated(text, match)).isFalse();
	}
}
