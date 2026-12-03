package com.ishika.voiceguard.policy;

import java.util.List;
import java.util.Objects;

import com.ishika.voiceguard.model.Severity;

public record EscalationIgnoredConfig(boolean enabled, Severity severity, List<String> customerPhrases,
		List<String> transferPhrases, int withinAgentTurns) implements RuleConfig {

	public static final String ID = "ESCALATION_IGNORED";

	public EscalationIgnoredConfig {
		Objects.requireNonNull(severity, "severity");
		customerPhrases = List.copyOf(Objects.requireNonNull(customerPhrases, "customerPhrases"));
		transferPhrases = List.copyOf(Objects.requireNonNull(transferPhrases, "transferPhrases"));
	}

	@Override
	public String ruleId() {
		return ID;
	}

}
