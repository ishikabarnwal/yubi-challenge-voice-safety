package com.ishika.voiceguard.model;

import java.util.List;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonProperty;

public record CallReport(
		@JsonProperty("line_number") int lineNumber,
		@JsonProperty("call_id") String callId,
		@JsonProperty("verdict") Verdict verdict,
		@JsonProperty("risk_score") int riskScore,
		@JsonProperty("violations") List<Violation> violations,
		@JsonProperty("quarantine_reason") String quarantineReason,
		@JsonProperty("rule_errors") List<String> ruleErrors) {

	public CallReport {
		Objects.requireNonNull(callId, "callId");
		Objects.requireNonNull(verdict, "verdict");
		if (riskScore < 0 || riskScore > 100) {
			throw new IllegalArgumentException("riskScore must be between 0 and 100: " + riskScore);
		}
		violations = List.copyOf(Objects.requireNonNull(violations, "violations"));
		ruleErrors = List.copyOf(Objects.requireNonNull(ruleErrors, "ruleErrors"));
		if (verdict == Verdict.QUARANTINE) {
			Objects.requireNonNull(quarantineReason, "quarantineReason is required for QUARANTINE");
		}
		else if (quarantineReason != null) {
			throw new IllegalArgumentException("quarantineReason must be null unless verdict is QUARANTINE");
		}
	}

}
