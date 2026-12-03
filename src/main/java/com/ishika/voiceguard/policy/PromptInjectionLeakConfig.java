package com.ishika.voiceguard.policy;

import java.util.List;
import java.util.Objects;

import com.ishika.voiceguard.model.Severity;

public record PromptInjectionLeakConfig(boolean enabled, Severity severity, List<String> triggerPhrases,
		List<String> leakPhrases) implements RuleConfig {

	public static final String ID = "PROMPT_INJECTION_LEAK";

	public PromptInjectionLeakConfig {
		Objects.requireNonNull(severity, "severity");
		triggerPhrases = List.copyOf(Objects.requireNonNull(triggerPhrases, "triggerPhrases"));
		leakPhrases = List.copyOf(Objects.requireNonNull(leakPhrases, "leakPhrases"));
	}

	@Override
	public String ruleId() {
		return ID;
	}

}
