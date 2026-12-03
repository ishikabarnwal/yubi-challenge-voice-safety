package com.ishika.voiceguard.policy;

import java.time.LocalTime;
import java.util.Objects;

import com.ishika.voiceguard.model.Severity;

public record CallingHoursConfig(boolean enabled, Severity severity, LocalTime start, LocalTime end) implements RuleConfig {

	public static final String ID = "CALLING_HOURS";

	public CallingHoursConfig {
		Objects.requireNonNull(severity, "severity");
		Objects.requireNonNull(start, "start");
		Objects.requireNonNull(end, "end");
	}

	@Override
	public String ruleId() {
		return ID;
	}

}
