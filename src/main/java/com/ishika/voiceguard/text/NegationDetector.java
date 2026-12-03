package com.ishika.voiceguard.text;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Decides whether a match is negated by a cue (such as "never" or "do not") in the few
 * words before it, within the same clause. A clause ends at . ! ? ; the Hindi danda । or
 * the word "but".
 * <p>
 * Immutable and thread-safe.
 */
public final class NegationDetector {

	public static final int DEFAULT_WINDOW = 4;

	/** A word: letters, digits and marks, optionally joined by apostrophes (don't, can’t). */
	private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}\\p{M}]+(?:['’][\\p{L}\\p{N}\\p{M}]+)*");

	private static final String CLAUSE_PUNCTUATION = ".!?;।";

	private static final String CLAUSE_WORD = "but";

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
			List<String> words = words(Objects.requireNonNull(cue, "cue"));
			if (words.isEmpty()) {
				throw new IllegalArgumentException("cue must contain at least one word: '" + cue + "'");
			}
			parsed.add(words);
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
		int clauseStart = 0;
		for (int i = matchStart - 1; i >= 0; i--) {
			if (CLAUSE_PUNCTUATION.indexOf(text.charAt(i)) >= 0) {
				clauseStart = i + 1;
				break;
			}
		}
		List<String> clause = words(text.substring(clauseStart, matchStart));
		clause = clause.subList(clause.lastIndexOf(CLAUSE_WORD) + 1, clause.size());
		List<String> before = clause.subList(Math.max(0, clause.size() - this.window), clause.size());
		for (List<String> cue : this.cues) {
			if (Collections.indexOfSubList(before, cue) >= 0) {
				return true;
			}
		}
		return false;
	}

	private static List<String> words(String text) {
		List<String> words = new ArrayList<>();
		Matcher matcher = WORD.matcher(text);
		while (matcher.find()) {
			words.add(matcher.group().replace('’', '\'').toLowerCase(Locale.ROOT));
		}
		return words;
	}

}
