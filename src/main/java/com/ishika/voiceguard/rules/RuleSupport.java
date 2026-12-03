package com.ishika.voiceguard.rules;

import java.util.Optional;

import com.ishika.voiceguard.model.Speaker;
import com.ishika.voiceguard.model.Turn;
import com.ishika.voiceguard.model.Violation;
import com.ishika.voiceguard.text.NegationDetector;
import com.ishika.voiceguard.text.PhraseMatcher;

/**
 * Helpers shared by the rules. Stateless.
 */
final class RuleSupport {

	private RuleSupport() {
	}

	static boolean isAgent(Turn turn) {
		return turn.speaker() == Speaker.AGENT;
	}

	/** The first phrase match in {@code text} that is not negated, if any. */
	static Optional<PhraseMatcher.Match> firstNonNegated(PhraseMatcher matcher, NegationDetector negation,
			String text) {
		for (PhraseMatcher.Match match : matcher.findAll(text)) {
			if (!negation.isNegated(text, match.start())) {
				return Optional.of(match);
			}
		}
		return Optional.empty();
	}

	/**
	 * Builds a violation whose evidence is always {@code text.substring(start, end)} of the
	 * turn at {@code turnIndex}, with the same offsets recorded on the violation.
	 */
	static Violation violation(Rule rule, int turnIndex, Turn turn, int start, int end, String message) {
		return new Violation(rule.id(), rule.severity(), turnIndex, start, end, turn.text().substring(start, end),
				message);
	}

}
