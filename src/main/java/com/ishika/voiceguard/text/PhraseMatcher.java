package com.ishika.voiceguard.text;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds configured phrases in text. Matching is case-insensitive (Unicode), requires a
 * word boundary at both ends, and allows any run of whitespace or punctuation between the
 * words of a phrase. Returned positions always refer to the original text.
 * <p>
 * Two small additions let one phrase cover common variations:
 * <ul>
 * <li>A word ending in {@code *} matches any word starting with it: {@code guarantee*}
 * matches "guarantee", "guaranteed" and "guarantees".</li>
 * <li>A {@code ...} between words allows up to {@value #MAX_GAP_WORDS} other words in
 * between, inside the same clause (no . , ; ! ? or danda in the gap): {@code guarantee* ... return*}
 * matches "guarantee you a return" and "guaranteed 12 percent return".</li>
 * </ul>
 * Immutable and thread-safe: every phrase is compiled once in the constructor.
 */
public final class PhraseMatcher {

	/** Characters that separate words, both inside a phrase and in the matched text. */
	private static final String GAP = "[\\s\\p{Z}\\p{P}]+";

	private static final Pattern GAP_PATTERN = Pattern.compile(GAP);

	private static final String WORD_CHAR = "[\\p{L}\\p{N}\\p{M}_]";

	private static final String BOUNDARY_BEFORE = "(?<!" + WORD_CHAR + ")";

	private static final String BOUNDARY_AFTER = "(?!" + WORD_CHAR + ")";

	/** Most words a {@code ...} in a phrase may skip. */
	public static final int MAX_GAP_WORDS = 4;

	/** The {@code ...} token: up to {@value #MAX_GAP_WORDS} words, spaces, hyphens or apostrophes only. */
	private static final String SKIP = "(?:[\\s\\p{Z}\\-'\u2019]+" + WORD_CHAR + "+){0," + MAX_GAP_WORDS
			+ "}[\\s\\p{Z}\\-'\u2019]+";

	private static final String ELLIPSIS = "...";

	private final List<String> phrases;

	private final List<Pattern> patterns;

	public PhraseMatcher(List<String> phrases) {
		Objects.requireNonNull(phrases, "phrases");
		this.phrases = List.copyOf(phrases);
		this.patterns = this.phrases.stream().map(PhraseMatcher::compile).toList();
	}

	public List<String> phrases() {
		return this.phrases;
	}

	/**
	 * Returns every match of every phrase, ordered by start position (then end position,
	 * then phrase order). {@code text.substring(start, end)} is the exact matched text.
	 */
	public List<Match> findAll(String text) {
		Objects.requireNonNull(text, "text");
		List<Match> matches = new ArrayList<>();
		for (int i = 0; i < this.patterns.size(); i++) {
			Matcher matcher = this.patterns.get(i).matcher(text);
			while (matcher.find()) {
				matches.add(new Match(matcher.start(), matcher.end(), this.phrases.get(i)));
			}
		}
		matches.sort(Comparator.comparingInt(Match::start).thenComparingInt(Match::end));
		return List.copyOf(matches);
	}

	/** Throws IllegalArgumentException if {@code phrase} is not a valid phrase. */
	public static void validate(String phrase) {
		compile(phrase);
	}

	private static Pattern compile(String phrase) {
		Objects.requireNonNull(phrase, "phrase");
		List<String> tokens = Arrays.stream(phrase.strip().split("\\s+")).filter(t -> !t.isEmpty()).toList();
		StringBuilder regex = new StringBuilder(BOUNDARY_BEFORE);
		boolean wordBefore = false;
		boolean skipBefore = false;
		for (String token : tokens) {
			if (token.equals(ELLIPSIS)) {
				if (!wordBefore || skipBefore) {
					throw new IllegalArgumentException("'...' must sit between two words: '" + phrase + "'");
				}
				regex.append(SKIP);
				skipBefore = true;
				continue;
			}
			boolean wildcard = token.endsWith("*");
			List<String> words = Arrays.stream(GAP_PATTERN.split(wildcard ? token.substring(0, token.length() - 1) : token))
				.filter(word -> !word.isEmpty())
				.toList();
			if (words.isEmpty()) {
				throw new IllegalArgumentException("phrase has an empty part: '" + phrase + "'");
			}
			for (String word : words) {
				if (wordBefore && !skipBefore) {
					regex.append(GAP);
				}
				regex.append(Pattern.quote(word));
				wordBefore = true;
				skipBefore = false;
			}
			if (wildcard) {
				regex.append(WORD_CHAR).append('*');
			}
		}
		if (!wordBefore) {
			throw new IllegalArgumentException("phrase must contain at least one word: '" + phrase + "'");
		}
		if (skipBefore) {
			throw new IllegalArgumentException("'...' must sit between two words: '" + phrase + "'");
		}
		regex.append(BOUNDARY_AFTER);
		return Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
	}

	/** A phrase occurrence; start and end are offsets in the original text. */
	public record Match(int start, int end, String phrase) {

		public Match {
			Objects.requireNonNull(phrase, "phrase");
			if (start < 0 || end < start) {
				throw new IllegalArgumentException("invalid range: " + start + ".." + end);
			}
		}

	}

}
