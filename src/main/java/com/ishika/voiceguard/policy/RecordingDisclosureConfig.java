package com.ishika.voiceguard.policy;

import java.util.List;
import java.util.Objects;

import com.ishika.voiceguard.model.Severity;

public record RecordingDisclosureConfig(boolean enabled, Severity severity, List<String> phrases) implements RuleConfig {

	public static final String ID = "RECORDING_DISCLOSURE";

	public RecordingDisclosureConfig {
		Objects.requireNonNull(severity, "severity");
		phrases = List.copyOf(Objects.requireNonNull(phrases, "phrases"));
	}

	@Override
	public String ruleId() {
		return ID;
	}

}
