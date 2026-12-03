package com.ishika.voiceguard.text;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Decides whether a match is negated by a cue (such as "never" or "do not") in the few
 * words before it, within the same clause. Clause boundaries are defined by
 * {@link Clauses}: {@code . ! ? ; ,}, the Hindi danda {@code ।}, or the words "but", "then",
 * "otherwise", "toh" and "warna".
 * <p>
 * Immutable and thread-safe.
 */
public final class NegationDetector {

	public static final int DEFAULT_WINDOW = 4;

	private final List<List<String>> cues;

	private final int window;

	public NegationDetector(List<String> cues) {
		this(cues, DEFAULT_WINDOW);
	}

	public NegationDetector(List<String> cues, int windowWords) {
		Objects.requireNonNull(cues, "cues");
		if (windowWords < 1) {
			throw new IllegalArgumentException("windowWords must be at least 1: " + windowWords);
		}
		List<List<String>> parsed = new ArrayList<>();
		for (String cue : cues) {
			List<String> words = Clauses.words(Objects.requireNonNull(cue, "cue"));
			if (words.isEmpty()) {
				throw new IllegalArgumentException("cue must contain at least one word: '" + cue + "'");
			}
			parsed.add(List.copyOf(words));
		}
		this.cues = List.copyOf(parsed);
		this.window = windowWords;
	}

	/**
	 * True if a negation cue appears entirely within the {@code window} words before
	 * {@code matchStart}, without crossing a clause boundary.
	 */
	public boolean isNegated(String text, int matchStart) {
		Objects.requireNonNull(text, "text");
		if (matchStart < 0 || matchStart > text.length()) {
			throw new IllegalArgumentException("matchStart out of range: " + matchStart);
		}
		List<String> clause = Clauses.words(text, Clauses.start(text, matchStart), matchStart);
		List<String> before = clause.subList(Math.max(0, clause.size() - this.window), clause.size());
		for (List<String> cue : this.cues) {
			if (Collections.indexOfSubList(before, cue) >= 0) {
				return true;
			}
		}
		return false;
	}

}
