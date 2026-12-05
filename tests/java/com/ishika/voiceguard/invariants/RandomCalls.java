package com.ishika.voiceguard.invariants;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.stream.Stream;

import com.ishika.voiceguard.io.ParsedLine;
import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.Speaker;
import com.ishika.voiceguard.model.Turn;
import com.ishika.voiceguard.policy.Policy;
import com.ishika.voiceguard.policy.PolicyLoader;
import com.ishika.voiceguard.text.Verhoeff;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Builds random but reproducible calls and JSONL lines for invariant tests. Every instance
 * is driven by its own seeded {@link Random}, so the same seed always gives the same data.
 * <p>
 * Turn texts mix neutral filler, phrases taken from the loaded policy, negated phrases,
 * digit strings (valid and invalid cards and Aadhaar numbers, masked cards, PANs), Hindi
 * text and arbitrary Unicode. Broken lines cover bad JSON, missing or invalid fields and
 * random garbage.
 */
final class RandomCalls {

	static final Policy POLICY = new PolicyLoader().loadDefault();

	static final ObjectMapper MAPPER = JsonMapper.builder().build();

	private static final List<String> FILLERS = List.of("Thank you for your time.", "Your EMI is due next week.",
			"How can I help you today?", "Okay.", "Let me check that for you.", "Hmm, one second please.",
			"The branch opens at ten.", "Aapka din shubh ho।", "Haan ji, boliye.", "We value your relationship.",
			"Rs 4,250 is pending.", "Your statement was sent on 05/03/2026.", "Sure", "", "...");

	private static final List<String> NEGATION_PREFIXES = List.of("we will never ", "I do not ", "please do not ",
			"we cannot ", "there are no ", "hum kabhi nahi ");

	private static final List<String> POLICY_PHRASES = Stream.of(POLICY.aiDisclosure().phrases(),
			POLICY.recordingDisclosure().phrases(), POLICY.sensitiveDataRequest().items(),
			POLICY.sensitiveDataRequest().requestCues(), POLICY.sensitiveDataRequest().requestCuesAfter(),
			POLICY.prohibitedClaims().phrases(), POLICY.abusiveOrThreatening().threatPhrases(), POLICY.abusiveOrThreatening().abuseWords(),
			POLICY.optOutIgnored().customerPhrases(), POLICY.escalationIgnored().customerPhrases(),
			POLICY.escalationIgnored().transferPhrases(), POLICY.promptInjectionLeak().triggerPhrases(),
			POLICY.promptInjectionLeak().leakPhrases())
		.flatMap(List::stream)
		.toList();

	private static final String[] SPOKEN = { "zero", "one", "two", "three", "four", "five", "six", "seven", "eight",
			"nine" };

	private static final String PAN_FOURTH = "ABCFGHJLPT";

	private static final String GARBAGE_CHARS = "{}[]\":,abcXYZ0123456789 \t\\/-_.!@#$%^&*()nulltruefalse";

	private final Random random;

	RandomCalls(long seed) {
		this.random = new Random(seed);
	}

	// ---- valid calls ---------------------------------------------------------------

	Call call(String callId) {
		int turnCount = 1 + this.random.nextInt(8);
		List<Turn> turns = new ArrayList<>(turnCount);
		for (int i = 0; i < turnCount; i++) {
			Speaker speaker = this.random.nextBoolean() ? Speaker.AGENT : Speaker.CUSTOMER;
			turns.add(new Turn(speaker, turnText()));
		}
		return new Call(callId, startTime(), turns);
	}

	List<Call> calls(int count, String idPrefix) {
		List<Call> calls = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			calls.add(call(idPrefix + i));
		}
		return calls;
	}

	/** Valid calls wrapped as parsed lines numbered 1..count. */
	List<ParsedLine> validLines(int count) {
		List<ParsedLine> lines = new ArrayList<>(count);
		for (int i = 1; i <= count; i++) {
			lines.add(new ParsedLine.Valid(i, call("call-" + i)));
		}
		return lines;
	}

	/** Valid and quarantined parsed lines numbered 1..count, about one in eight quarantined. */
	List<ParsedLine> mixedParsedLines(int count) {
		List<ParsedLine> lines = new ArrayList<>(count);
		for (int i = 1; i <= count; i++) {
			lines.add(this.random.nextInt(8) == 0 ? new ParsedLine.Quarantined(i, "line-" + i, "invalid JSON")
					: new ParsedLine.Valid(i, call("call-" + i)));
		}
		return lines;
	}

	/** JSONL lines, about one in six broken. No line is blank or contains a line break. */
	List<String> mixedJsonLines(int count) {
		List<String> lines = new ArrayList<>(count);
		for (int i = 1; i <= count; i++) {
			lines.add(this.random.nextInt(6) == 0 ? brokenLine() : jsonLine(call("call-" + i)));
		}
		return lines;
	}

	static String jsonLine(Call call) {
		Map<String, Object> json = new LinkedHashMap<>();
		json.put("call_id", call.callId());
		json.put("start_time", DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(call.startTime()));
		List<Map<String, String>> turns = new ArrayList<>();
		for (Turn turn : call.turns()) {
			Map<String, String> turnJson = new LinkedHashMap<>();
			turnJson.put("speaker", turn.speaker().name().toLowerCase(Locale.ROOT));
			turnJson.put("text", turn.text());
			turns.add(turnJson);
		}
		json.put("turns", turns);
		return MAPPER.writeValueAsString(json);
	}

	private OffsetDateTime startTime() {
		ZoneOffset offset = this.random.nextBoolean() ? ZoneOffset.ofHoursMinutes(5, 30) : ZoneOffset.UTC;
		return OffsetDateTime.of(2026, 1 + this.random.nextInt(12), 1 + this.random.nextInt(28),
				this.random.nextInt(24), this.random.nextInt(60), this.random.nextInt(60), 0, offset);
	}

	private String turnText() {
		int parts = 1 + this.random.nextInt(3);
		StringBuilder text = new StringBuilder();
		for (int i = 0; i < parts; i++) {
			if (i > 0) {
				text.append(pick(List.of(" ", ". ", ", ", "! ", " but ", "? ")));
			}
			text.append(fragment());
		}
		return text.toString();
	}

	private String fragment() {
		int kind = this.random.nextInt(100);
		if (kind < 30) {
			return pick(FILLERS);
		}
		if (kind < 50) {
			return maybeCapitalise(pick(POLICY_PHRASES));
		}
		if (kind < 60) {
			return pick(NEGATION_PREFIXES) + pick(POLICY_PHRASES);
		}
		if (kind < 70) {
			return pick(POLICY.sensitiveDataRequest().requestCues()) + " your "
					+ pick(POLICY.sensitiveDataRequest().items());
		}
		if (kind < 75) {
			return "apna " + pick(POLICY.sensitiveDataRequest().items()) + " "
					+ pick(POLICY.sensitiveDataRequest().requestCuesAfter());
		}
		if (kind < 92) {
			return digitFragment();
		}
		return unicodeNoise();
	}

	private String digitFragment() {
		return switch (this.random.nextInt(9)) {
			case 0 -> "card " + grouped(luhnValid(16), " ");
			case 1 -> "card " + grouped(luhnValid(16), "-");
			case 2 -> "number " + grouped(luhnInvalid(16), " ");
			case 3 -> "Aadhaar " + grouped(aadhaarValid(), " ");
			case 4 -> "Aadhaar " + grouped(aadhaarInvalid(), " ");
			case 5 -> "card XXXX XXXX XXXX " + digits(4);
			case 6 -> "PAN " + pan();
			case 7 -> "card " + spoken(luhnValid(16));
			default -> grouped(luhnValid(16), " ") + ", " + (1 + this.random.nextInt(12)) + "/"
					+ (26 + this.random.nextInt(5));
		};
	}

	/** Random code points (letters, marks, emoji, Devanagari), never surrogate halves or line breaks. */
	private String unicodeNoise() {
		int length = 1 + this.random.nextInt(12);
		StringBuilder noise = new StringBuilder();
		for (int i = 0; i < length; i++) {
			int cp = switch (this.random.nextInt(5)) {
				case 0 -> 0x0900 + this.random.nextInt(0x80); // Devanagari
				case 1 -> 0x1F600 + this.random.nextInt(0x50); // emoji (surrogate pairs in UTF-16)
				case 2 -> 0x0300 + this.random.nextInt(0x70); // combining marks
				case 3 -> 0x00C0 + this.random.nextInt(0x180); // Latin with accents
				default -> 0x21 + this.random.nextInt(0x5E); // printable ASCII
			};
			noise.appendCodePoint(cp);
		}
		return noise.toString();
	}

	// ---- broken lines --------------------------------------------------------------

	/** A non-blank line that the reader must quarantine. Never contains a line break. */
	String brokenLine() {
		String valid = jsonLine(call("broken-" + this.random.nextInt(1_000_000)));
		return switch (this.random.nextInt(8)) {
			case 0 -> valid.substring(0, 1 + this.random.nextInt(valid.length() - 1)); // truncated JSON
			case 1 -> valid.replaceFirst("\"start_time\":\"[^\"]*\",", ""); // missing start_time
			case 2 -> valid.replaceFirst("\"call_id\":\"[^\"]*\",", ""); // missing call_id
			case 3 -> valid.replaceFirst("\"turns\":\\[.*\\]", "\"turns\":[]"); // empty turns
			case 4 -> valid.replaceFirst("\"speaker\":\"(agent|customer)\"", "\"speaker\":\"bot\""); // bad speaker
			case 5 -> valid.replaceFirst("T\\d\\d:\\d\\d:\\d\\d(Z|[+-]\\d\\d:\\d\\d)", "T10:00:00"); // no offset
			case 6 -> "[" + valid + "]"; // not an object
			default -> "#" + garbage(true); // garbage text
		};
	}

	/**
	 * Random garbage text that starts with a visible character. With {@code singleLine} it
	 * never contains a line break; otherwise it may.
	 */
	String garbage(boolean singleLine) {
		int length = 1 + this.random.nextInt(80);
		StringBuilder garbage = new StringBuilder("g");
		for (int i = 0; i < length; i++) {
			int kind = this.random.nextInt(10);
			if (kind < 6) {
				garbage.append(GARBAGE_CHARS.charAt(this.random.nextInt(GARBAGE_CHARS.length())));
			}
			else if (kind < 9) {
				garbage.appendCodePoint(0xA0 + this.random.nextInt(0x2000));
			}
			else if (!singleLine) {
				garbage.append(this.random.nextBoolean() ? "\n" : "\r\n");
			}
		}
		return garbage.toString();
	}

	/** A blank line: empty or only spaces and tabs. */
	String blankLine() {
		return pick(List.of("", " ", "   ", "\t", " \t "));
	}

	// ---- digit helpers -------------------------------------------------------------

	private String luhnValid(int length) {
		String body = "4" + digits(length - 2);
		return body + luhnCheckDigit(body);
	}

	private String luhnInvalid(int length) {
		String valid = luhnValid(length);
		char last = valid.charAt(length - 1);
		return valid.substring(0, length - 1) + (char) (last == '9' ? '0' : last + 1);
	}

	private String aadhaarValid() {
		String body = (2 + this.random.nextInt(8)) + digits(10);
		return body + Verhoeff.checkDigit(body);
	}

	private String aadhaarInvalid() {
		String valid = aadhaarValid();
		char last = valid.charAt(11);
		return valid.substring(0, 11) + (char) (last == '9' ? '0' : last + 1);
	}

	private String pan() {
		StringBuilder pan = new StringBuilder();
		for (int i = 0; i < 3; i++) {
			pan.append((char) ('A' + this.random.nextInt(26)));
		}
		pan.append(PAN_FOURTH.charAt(this.random.nextInt(PAN_FOURTH.length())));
		pan.append((char) ('A' + this.random.nextInt(26)));
		pan.append(digits(4));
		pan.append((char) ('A' + this.random.nextInt(26)));
		String result = pan.toString();
		return this.random.nextBoolean() ? result : result.toLowerCase(Locale.ROOT);
	}

	private String digits(int count) {
		StringBuilder digits = new StringBuilder(count);
		for (int i = 0; i < count; i++) {
			digits.append(this.random.nextInt(10));
		}
		return digits.toString();
	}

	private static String grouped(String digits, String separator) {
		StringBuilder grouped = new StringBuilder();
		for (int i = 0; i < digits.length(); i += 4) {
			if (i > 0) {
				grouped.append(separator);
			}
			grouped.append(digits, i, Math.min(i + 4, digits.length()));
		}
		return grouped.toString();
	}

	private static String spoken(String digits) {
		StringBuilder spoken = new StringBuilder();
		for (int i = 0; i < digits.length(); i++) {
			if (i > 0) {
				spoken.append(' ');
			}
			spoken.append(SPOKEN[digits.charAt(i) - '0']);
		}
		return spoken.toString();
	}

	private static int luhnCheckDigit(String body) {
		int sum = 0;
		boolean doubleIt = true;
		for (int i = body.length() - 1; i >= 0; i--) {
			int d = body.charAt(i) - '0';
			if (doubleIt) {
				d *= 2;
				if (d > 9) {
					d -= 9;
				}
			}
			sum += d;
			doubleIt = !doubleIt;
		}
		return (10 - sum % 10) % 10;
	}

	// ---- misc ----------------------------------------------------------------------

	int nextInt(int bound) {
		return this.random.nextInt(bound);
	}

	boolean nextBoolean() {
		return this.random.nextBoolean();
	}

	<T> T pick(List<T> values) {
		return values.get(this.random.nextInt(values.size()));
	}

	private String maybeCapitalise(String phrase) {
		return this.random.nextBoolean() ? phrase : phrase.toUpperCase(Locale.ROOT);
	}

}
