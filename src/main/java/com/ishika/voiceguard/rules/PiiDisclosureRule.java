package com.ishika.voiceguard.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.Severity;
import com.ishika.voiceguard.model.Turn;
import com.ishika.voiceguard.model.Violation;
import com.ishika.voiceguard.policy.PiiDisclosureConfig;
import com.ishika.voiceguard.text.AadhaarCheck;
import com.ishika.voiceguard.text.DigitRunFinder;
import com.ishika.voiceguard.text.Luhn;
import com.ishika.voiceguard.text.NegationDetector;

/**
 * Agent turns must not read out a card number (Luhn-valid digit run), an Aadhaar number
 * (12 digits, Verhoeff-valid) or a PAN. Negation is not applied: saying the number is the
 * leak. Messages name the type of data but never contain the digits.
 */
public final class PiiDisclosureRule implements Rule {

	private static final String WORD_CHAR = "[\\p{L}\\p{N}\\p{M}_]";

	private static final int AADHAAR_LENGTH = 12;

	private final PiiDisclosureConfig config;

	private final DigitRunFinder digitRuns;

	private final Pattern pan;

	public PiiDisclosureRule(PiiDisclosureConfig config, NegationDetector negation) {
		this.config = Objects.requireNonNull(config, "config");
		Objects.requireNonNull(negation, "negation");
		this.digitRuns = new DigitRunFinder();
		Pattern configured = config.panPattern();
		this.pan = Pattern.compile("(?<!" + WORD_CHAR + ")(?:" + configured.pattern() + ")(?!" + WORD_CHAR + ")",
				configured.flags());
	}

	@Override
	public String id() {
		return this.config.ruleId();
	}

	@Override
	public Severity severity() {
		return this.config.severity();
	}

	@Override
	public List<Violation> check(Call call) {
		List<Violation> violations = new ArrayList<>();
		List<Turn> turns = call.turns();
		for (int i = 0; i < turns.size(); i++) {
			Turn turn = turns.get(i);
			if (RuleSupport.isAgent(turn)) {
				Finding finding = firstFinding(turn.text());
				if (finding != null) {
					violations.add(RuleSupport.violation(this, i, turn, finding.start(), finding.end(),
							"Agent disclosed " + finding.type() + "."));
				}
			}
		}
		return List.copyOf(violations);
	}

	/** The earliest card, Aadhaar or PAN in {@code text}, or null if there is none. */
	private Finding firstFinding(String text) {
		Finding first = null;
		for (DigitRunFinder.DigitRun run : this.digitRuns.findAll(text)) {
			String type = classify(run.digits());
			if (type != null) {
				first = new Finding(run.start(), run.end(), type);
				break;
			}
		}
		Matcher matcher = this.pan.matcher(text);
		if (matcher.find() && (first == null || matcher.start() < first.start())) {
			first = new Finding(matcher.start(), matcher.end(), "a PAN");
		}
		return first;
	}

	private String classify(String digits) {
		int length = digits.length();
		if (length >= this.config.cardMinDigits() && length <= this.config.cardMaxDigits() && Luhn.isValid(digits)) {
			return "a card number";
		}
		if (this.config.aadhaar() && length == AADHAAR_LENGTH && AadhaarCheck.isValid(digits)) {
			return "an Aadhaar number";
		}
		return null;
	}

	private record Finding(int start, int end, String type) {
	}

}
