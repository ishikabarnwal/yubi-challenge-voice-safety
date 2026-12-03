package com.ishika.voiceguard.api;

import java.util.List;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.ishika.voiceguard.model.Severity;

/** Response of GET /api/policy: the policy version and every rule with its severity and state. */
public record PolicyResponse(
		@JsonProperty("policy_version") String policyVersion,
		@JsonProperty("rules") List<RuleInfo> rules) {

	public PolicyResponse {
		Objects.requireNonNull(policyVersion, "policyVersion");
		rules = List.copyOf(Objects.requireNonNull(rules, "rules"));
	}

	public record RuleInfo(
			@JsonProperty("rule_id") String ruleId,
			@JsonProperty("severity") Severity severity,
			@JsonProperty("enabled") boolean enabled) {
	}

}
