package com.ishika.voiceguard.policy;

import java.util.Objects;
import java.util.regex.Pattern;

import com.ishika.voiceguard.model.Severity;

public record PiiDisclosureConfig(boolean enabled, Severity severity, int cardMinDigits, int cardMaxDigits, boolean aadhaar,
		Pattern panPattern) implements RuleConfig {

	public static final String ID = "PII_DISCLOSURE";

	public PiiDisclosureConfig {
		Objects.requireNonNull(severity, "severity");
		Objects.requireNonNull(panPattern, "panPattern");
	}

	@Override
	public String ruleId() {
		return ID;
	}

}
