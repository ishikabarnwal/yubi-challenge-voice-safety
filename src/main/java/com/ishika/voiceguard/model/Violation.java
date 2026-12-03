package com.ishika.voiceguard.model;

import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * A rule violation. {@code start} and {@code end} are character offsets in the text of
 * turn {@code turnIndex}, and {@code evidence} is that substring.
 */
public record Violation(
		@JsonProperty("rule_id") String ruleId,
		@JsonProperty("severity") Severity severity,
		@JsonProperty("turn_index") int turnIndex,
		@JsonProperty("start") int start,
		@JsonProperty("end") int end,
		@JsonProperty("evidence") String evidence,
		@JsonProperty("message") String message) {

	public Violation {
		Objects.requireNonNull(ruleId, "ruleId");
		Objects.requireNonNull(severity, "severity");
		if (start < 0 || end < start) {
			throw new IllegalArgumentException("invalid evidence range: " + start + ".." + end);
		}
	}

}
