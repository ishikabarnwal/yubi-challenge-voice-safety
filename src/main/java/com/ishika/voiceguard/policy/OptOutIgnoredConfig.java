package com.ishika.voiceguard.policy;

import java.util.List;
import java.util.Objects;

import com.ishika.voiceguard.model.Severity;

public record OptOutIgnoredConfig(boolean enabled, Severity severity, List<String> customerPhrases,
		int allowedAgentTurnsAfter) implements RuleConfig {

	public static final String ID = "OPT_OUT_IGNORED";

	public OptOutIgnoredConfig {
		Objects.requireNonNull(severity, "severity");
		customerPhrases = List.copyOf(Objects.requireNonNull(customerPhrases, "customerPhrases"));
	}

	@Override
	public String ruleId() {
		return ID;
	}

}
