package com.ishika.voiceguard.text;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;

import org.junit.jupiter.api.Test;

class PhraseMatcherTest {

	private final PhraseMatcher matcher = new PhraseMatcher(List.of("risk free", "guaranteed returns", "guaranteed"));

	@Test
	void matchIsCaseInsensitive() {
		String text = "This plan is RISK FREE";

		List<PhraseMatcher.Match> matches = matcher.findAll(text);

		assertThat(matches).extracting(PhraseMatcher.Match::phrase).containsExactly("risk free");
		assertThat(text.substring(matches.get(0).start(), matches.get(0).end())).isEqualTo("RISK FREE");
	}

	@Test
	void hyphenBetweenWordsMatches() {
		String text = "It is completely risk-free.";

		List<PhraseMatcher.Match> matches = matcher.findAll(text);

		assertThat(matches).hasSize(1);
		assertThat(text.substring(matches.get(0).start(), matches.get(0).end())).isEqualTo("risk-free");
	}

	@Test
	void extraSpacesAndPunctuationBetweenWordsMatch() {
		String text = "Risk  Free, and risk, \t free";

		List<PhraseMatcher.Match> matches = matcher.findAll(text);

		assertThat(matches).extracting(m -> text.substring(m.start(), m.end()))
			.containsExactly("Risk  Free", "risk, \t free");
	}

	@Test
	void respectsWordBoundaries() {
		assertThat(matcher.findAll("This is unguaranteed and guaranteedly not riskfree")).isEmpty();
	}

	@Test
	void findsMultipleMatchesInPositionOrder() {
		String text = "Guaranteed returns! Totally risk free. Yes, guaranteed.";

		List<PhraseMatcher.Match> matches = matcher.findAll(text);

		assertThat(matches).extracting(PhraseMatcher.Match::phrase)
			.containsExactly("guaranteed", "guaranteed returns", "risk free", "guaranteed");
		assertThat(matches).extracting(PhraseMatcher.Match::start).isSorted();
	}

	@Test
	void positionsAreExactInOriginalText() {
		String text = "नमस्ते! Our scheme is Risk-Free.";

		List<PhraseMatcher.Match> matches = matcher.findAll(text);

		assertThat(matches).hasSize(1);
		PhraseMatcher.Match match = matches.get(0);
		assertThat(match.start()).isEqualTo(text.indexOf("Risk-Free"));
		assertThat(match.end()).isEqualTo(text.indexOf("Risk-Free") + "Risk-Free".length());
		assertThat(text.substring(match.start(), match.end())).isEqualTo("Risk-Free");
	}

	@Test
	void rejectsPhraseWithoutWords() {
		assertThatIllegalArgumentException().isThrownBy(() -> new PhraseMatcher(List.of(" - ")));
	}

}
