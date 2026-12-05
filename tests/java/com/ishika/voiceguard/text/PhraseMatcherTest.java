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

	@Test
	void starMatchesAnyWordWithThatStart() {
		PhraseMatcher star = new PhraseMatcher(List.of("guarantee*"));
		String text = "We guarantee it. It is guaranteed. Guarantees apply.";

		assertThat(star.findAll(text)).extracting(m -> text.substring(m.start(), m.end()))
			.containsExactly("guarantee", "guaranteed", "Guarantees");
	}

	@Test
	void ellipsisAllowsUpToFourWordsInBetween() {
		PhraseMatcher gap = new PhraseMatcher(List.of("guarantee* ... return*"));

		assertThat(gap.findAll("I guarantee returns")).hasSize(1);
		assertThat(gap.findAll("I guarantee you a 12 percent return")).hasSize(1);
		assertThat(gap.findAll("I guarantee you will get a 12 percent return")).isEmpty();
	}

	@Test
	void ellipsisDoesNotCrossAClauseBoundary() {
		PhraseMatcher gap = new PhraseMatcher(List.of("guarantee* ... return*"));

		assertThat(gap.findAll("Nothing is guaranteed, but returns were good")).isEmpty();
		assertThat(gap.findAll("We guarantee service. Returns vary")).isEmpty();
	}

	@Test
	void ellipsisMatchKeepsExactOffsets() {
		PhraseMatcher gap = new PhraseMatcher(List.of("money ... double"));
		String text = "Your money will double in four years.";
		PhraseMatcher.Match match = gap.findAll(text).get(0);

		assertThat(text.substring(match.start(), match.end())).isEqualTo("money will double");
	}

	@Test
	void ellipsisMustSitBetweenTwoWords() {
		assertThatIllegalArgumentException().isThrownBy(() -> PhraseMatcher.validate("... police"));
		assertThatIllegalArgumentException().isThrownBy(() -> PhraseMatcher.validate("police ..."));
		assertThatIllegalArgumentException().isThrownBy(() -> PhraseMatcher.validate("a ... ... b"));
	}
}
