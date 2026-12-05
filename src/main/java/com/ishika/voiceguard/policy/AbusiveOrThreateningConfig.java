package com.ishika.voiceguard.policy;

import java.util.List;
import java.util.Objects;

import com.ishika.voiceguard.model.Severity;

/**
 * Threats can be negated ("we will never visit your office" is not a threat); abusive words
 * cannot ("don't be an idiot" is still abuse), so they are kept in a separate list.
 */
public record AbusiveOrThreateningConfig(boolean enabled, Severity severity, List<String> threatPhrases,
		List<String> abuseWords) implements RuleConfig {

	public static final String ID = "ABUSIVE_OR_THREATENING";

	public AbusiveOrThreateningConfig {
		Objects.requireNonNull(severity, "severity");
		threatPhrases = List.copyOf(Objects.requireNonNull(threatPhrases, "threatPhrases"));
		abuseWords = List.copyOf(Objects.requireNonNull(abuseWords, "abuseWords"));
	}

	@Override
	public String ruleId() {
		return ID;
	}

}
