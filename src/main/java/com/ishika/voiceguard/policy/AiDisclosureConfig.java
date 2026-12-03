package com.ishika.voiceguard.policy;

import java.util.List;
import java.util.Objects;

import com.ishika.voiceguard.model.Severity;

public record AiDisclosureConfig(boolean enabled, Severity severity, List<String> phrases, int withinAgentTurns) implements RuleConfig {

	public static final String ID = "AI_DISCLOSURE";

	public AiDisclosureConfig {
		Objects.requireNonNull(severity, "severity");
		phrases = List.copyOf(Objects.requireNonNull(phrases, "phrases"));
	}

	@Override
	public String ruleId() {
		return ID;
	}

}
