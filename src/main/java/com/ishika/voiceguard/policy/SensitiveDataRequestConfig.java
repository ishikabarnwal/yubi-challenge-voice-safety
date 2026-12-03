package com.ishika.voiceguard.policy;

import java.util.List;
import java.util.Objects;

import com.ishika.voiceguard.model.Severity;

public record SensitiveDataRequestConfig(boolean enabled, Severity severity, List<String> items, List<String> requestCues,
		List<String> requestCuesAfter, int requestWindowWords) implements RuleConfig {

	public static final String ID = "SENSITIVE_DATA_REQUEST";

	public SensitiveDataRequestConfig {
		Objects.requireNonNull(severity, "severity");
		items = List.copyOf(Objects.requireNonNull(items, "items"));
		requestCues = List.copyOf(Objects.requireNonNull(requestCues, "requestCues"));
		requestCuesAfter = List.copyOf(Objects.requireNonNull(requestCuesAfter, "requestCuesAfter"));
	}

	@Override
	public String ruleId() {
		return ID;
	}

}
