package com.ishika.voiceguard.text;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Finds runs of digits in text. A run can mix ASCII digits, other Unicode decimal digits
 * (for example Devanagari), spoken digit words in English ("zero", "oh", "one" ... "nine") or
 * romanised Hindi ("shunya", "ek", "do" ... "nau") and
 * "double X" / "triple X". Spaces, hyphens, dots and commas may appear inside a run;
 * anything else (including "/") ends it. A "." or "," followed by whitespace also ends the
 * run unless the next token is a digit word, so "four, one, one" joins but "1234. 5678"
 * does not. "oh" counts as 0 only after a digit already in the run; it never starts one.
 * Returned positions always refer to the original text.
 * <p>
 * Stateless and thread-safe.
 */
public final class DigitRunFinder {

	private static final Map<String, String> SPOKEN_DIGITS = Map.ofEntries(Map.entry("zero", "0"),
			Map.entry("one", "1"), Map.entry("two", "2"), Map.entry("three", "3"),
			Map.entry("four", "4"), Map.entry("five", "5"), Map.entry("six", "6"), Map.entry("seven", "7"),
			Map.entry("eight", "8"), Map.entry("nine", "9"),
			// Hindi digit words as commonly romanised in Hinglish
			Map.entry("shunya", "0"), Map.entry("ek", "1"), Map.entry("do", "2"), Map.entry("teen", "3"),
			Map.entry("chaar", "4"), Map.entry("char", "4"), Map.entry("paanch", "5"), Map.entry("panch", "5"),
			Map.entry("chhah", "6"), Map.entry("chhe", "6"), Map.entry("saat", "7"), Map.entry("aath", "8"),
			Map.entry("nau", "9"));

	/** Spoken zero that is only accepted after a digit already in the run. */
	private static final String OH = "oh";

	private static final Map<String, Integer> REPEATERS = Map.of("double", 2, "triple", 3);

	/**
	 * Returns every digit run in order of position. {@code text.substring(start, end)}
	 * starts at the first digit or digit word and ends at the last one.
	 */
	public List<DigitRun> findAll(String text) {
		Objects.requireNonNull(text, "text");
		List<Token> tokens = tokenize(text);
		List<DigitRun> runs = new ArrayList<>();
		int i = 0;
		while (i < tokens.size()) {
			Unit first = unitAt(tokens, i, false);
			if (first == null) {
				i++;
				continue;
			}
			StringBuilder digits = new StringBuilder(first.digits());
			int start = tokens.get(i).start();
			int end = tokens.get(first.lastToken()).end();
			int next = first.lastToken() + 1;
			while (true) {
				int candidate = next;
				boolean clauseBreak = false;
				if (candidate < tokens.size() && tokens.get(candidate).kind() == Kind.SEPARATOR) {
					clauseBreak = hasPunctuationBeforeWhitespace(tokens.get(candidate).value());
					candidate++;
				}
				Unit unit = unitAt(tokens, candidate, true);
				if (unit == null || (clauseBreak && tokens.get(candidate).kind() != Kind.WORD)) {
					break;
				}
				digits.append(unit.digits());
				end = tokens.get(unit.lastToken()).end();
				next = unit.lastToken() + 1;
			}
			runs.add(new DigitRun(digits.toString(), start, end));
			i = next;
		}
		return List.copyOf(runs);
	}

	/**
	 * Returns the digit unit starting at token {@code index}, or null if there is none.
	 * {@code inRun} is true when a digit has already been taken into the current run.
	 */
	private static Unit unitAt(List<Token> tokens, int index, boolean inRun) {
		String single = singleDigitAt(tokens, index, inRun);
		if (single != null) {
			return new Unit(single, index);
		}
		if (index >= tokens.size() || tokens.get(index).kind() != Kind.WORD) {
			return null;
		}
		Integer times = REPEATERS.get(tokens.get(index).value());
		if (times == null) {
			return null;
		}
		int target = index + 1;
		if (target < tokens.size() && tokens.get(target).kind() == Kind.SEPARATOR) {
			target++;
		}
		String repeated = singleDigitAt(tokens, target, inRun);
		return (repeated != null) ? new Unit(repeated.repeat(times), target) : null;
	}

	private static String singleDigitAt(List<Token> tokens, int index, boolean inRun) {
		if (index >= tokens.size()) {
			return null;
		}
		Token token = tokens.get(index);
		return switch (token.kind()) {
			case DIGIT -> token.value();
			case WORD -> (inRun && OH.equals(token.value())) ? "0" : SPOKEN_DIGITS.get(token.value());
			default -> null;
		};
	}

	private static List<Token> tokenize(String text) {
		List<Token> tokens = new ArrayList<>();
		int i = 0;
		while (i < text.length()) {
			int cp = text.codePointAt(i);
			int next = i + Character.charCount(cp);
			int digit = Character.digit(cp, 10);
			if (digit >= 0) {
				tokens.add(new Token(Kind.DIGIT, i, next, String.valueOf(digit)));
			}
			else if (isWordChar(cp)) {
				while (next < text.length() && isWordChar(text.codePointAt(next))) {
					next += Character.charCount(text.codePointAt(next));
				}
				tokens.add(new Token(Kind.WORD, i, next, text.substring(i, next).toLowerCase(Locale.ROOT)));
			}
			else if (isSeparator(cp)) {
				while (next < text.length() && isSeparator(text.codePointAt(next))) {
					next += Character.charCount(text.codePointAt(next));
				}
				tokens.add(new Token(Kind.SEPARATOR, i, next, text.substring(i, next)));
			}
			else {
				tokens.add(new Token(Kind.OTHER, i, next, null));
			}
			i = next;
		}
		return tokens;
	}

	private static boolean isWordChar(int cp) {
		if (Character.digit(cp, 10) >= 0) {
			return false;
		}
		int type = Character.getType(cp);
		return Character.isLetter(cp) || type == Character.NON_SPACING_MARK
				|| type == Character.COMBINING_SPACING_MARK || type == Character.ENCLOSING_MARK;
	}

	private static boolean isSeparator(int cp) {
		return Character.isWhitespace(cp) || Character.isSpaceChar(cp) || cp == '.' || cp == ','
				|| Character.getType(cp) == Character.DASH_PUNCTUATION;
	}

	/** True if the separator text contains a "." or "," directly followed by whitespace. */
	private static boolean hasPunctuationBeforeWhitespace(String separator) {
		for (int i = 0; i + 1 < separator.length(); i++) {
			char c = separator.charAt(i);
			char after = separator.charAt(i + 1);
			if ((c == '.' || c == ',') && (Character.isWhitespace(after) || Character.isSpaceChar(after))) {
				return true;
			}
		}
		return false;
	}

	/** A digit run: plain ASCII digits plus its start and end offsets in the original text. */
	public record DigitRun(String digits, int start, int end) {

		public DigitRun {
			Objects.requireNonNull(digits, "digits");
			if (start < 0 || end < start) {
				throw new IllegalArgumentException("invalid range: " + start + ".." + end);
			}
		}

	}

	private enum Kind {

		DIGIT, WORD, SEPARATOR, OTHER

	}

	private record Token(Kind kind, int start, int end, String value) {
	}

	private record Unit(String digits, int lastToken) {
	}

}
