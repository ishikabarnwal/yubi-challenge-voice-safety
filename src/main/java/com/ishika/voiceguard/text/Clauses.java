package com.ishika.voiceguard.text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Clause and word helpers shared by negation and rule checks. A clause ends at
 * {@code . ! ? ; ,}, the Hindi danda {@code ।}, or one of the words "but", "then", "otherwise",
 * "toh" or "warna". The last four start the consequence of a condition, so a negation in
 * "if you don't pay then ..." or "paisa nahi diya toh ..." does not reach past them.
 * <p>
 * Stateless and thread-safe.
 */
public final class Clauses {

	/** A word: letters, digits and marks, optionally joined by apostrophes (don't, can’t). */
	private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}\\p{M}]+(?:['’][\\p{L}\\p{N}\\p{M}]+)*");

	private static final String CLAUSE_PUNCTUATION = ".!?;,।";

	private static final Set<String> CLAUSE_WORDS = Set.of("but", "then", "otherwise", "toh", "warna");

	private Clauses() {
	}

	/**
	 * Returns the offset where the clause containing {@code index} starts: just after the
	 * nearest clause punctuation or clause word before {@code index}, or 0 if there is none.
	 */
	public static int start(String text, int index) {
		Objects.requireNonNull(text, "text");
		if (index < 0 || index > text.length()) {
			throw new IllegalArgumentException("index out of range: " + index);
		}
		int start = 0;
		for (int i = index - 1; i >= 0; i--) {
			if (CLAUSE_PUNCTUATION.indexOf(text.charAt(i)) >= 0) {
				start = i + 1;
				break;
			}
		}
		Matcher matcher = WORD.matcher(text).region(start, index);
		int afterBut = start;
		while (matcher.find()) {
			if (CLAUSE_WORDS.contains(normalize(matcher.group()))) {
				afterBut = matcher.end();
			}
		}
		return afterBut;
	}

	/** The words of {@code text}, lower-cased, with the curly apostrophe written as {@code '}. */
	public static List<String> words(String text) {
		Objects.requireNonNull(text, "text");
		return words(text, 0, text.length());
	}

	/** The words in {@code text} between {@code from} and {@code to}, normalised as in {@link #words(String)}. */
	public static List<String> words(String text, int from, int to) {
		Objects.requireNonNull(text, "text");
		List<String> words = new ArrayList<>();
		Matcher matcher = WORD.matcher(text).region(from, to);
		while (matcher.find()) {
			words.add(normalize(matcher.group()));
		}
		return words;
	}

	private static String normalize(String word) {
		return word.replace('’', '\'').toLowerCase(Locale.ROOT);
	}

}
