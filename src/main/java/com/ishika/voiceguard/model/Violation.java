package com.ishika.voiceguard.model;

import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonProperty;

public record Violation(
		@JsonProperty("rule_id") String ruleId,
		@JsonProperty("severity") Severity severity,
		@JsonProperty("turn_index") int turnIndex,
		@JsonProperty("evidence") String evidence,
		@JsonProperty("message") String message) {

	public Violation {
		Objects.requireNonNull(ruleId, "ruleId");
		Objects.requireNonNull(severity, "severity");
	}

}
