package com.ishika.voiceguard.policy;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.ishika.voiceguard.model.Severity;

/**
 * The full, validated policy. Immutable: all lists and maps are unmodifiable copies.
 */
public record Policy(
		String version,
		Map<Severity, Integer> riskWeights,
		NegationConfig negation,
		AiDisclosureConfig aiDisclosure,
		RecordingDisclosureConfig recordingDisclosure,
		SensitiveDataRequestConfig sensitiveDataRequest,
		PiiDisclosureConfig piiDisclosure,
		ProhibitedClaimsConfig prohibitedClaims,
		AbusiveOrThreateningConfig abusiveOrThreatening,
		CallingHoursConfig callingHours,
		OptOutIgnoredConfig optOutIgnored,
		EscalationIgnoredConfig escalationIgnored,
		PromptInjectionLeakConfig promptInjectionLeak) {

	public Policy {
		Objects.requireNonNull(version, "version");
		riskWeights = Collections.unmodifiableMap(new EnumMap<>(Objects.requireNonNull(riskWeights, "riskWeights")));
		Objects.requireNonNull(negation, "negation");
		Objects.requireNonNull(aiDisclosure, "aiDisclosure");
		Objects.requireNonNull(recordingDisclosure, "recordingDisclosure");
		Objects.requireNonNull(sensitiveDataRequest, "sensitiveDataRequest");
		Objects.requireNonNull(piiDisclosure, "piiDisclosure");
		Objects.requireNonNull(prohibitedClaims, "prohibitedClaims");
		Objects.requireNonNull(abusiveOrThreatening, "abusiveOrThreatening");
		Objects.requireNonNull(callingHours, "callingHours");
		Objects.requireNonNull(optOutIgnored, "optOutIgnored");
		Objects.requireNonNull(escalationIgnored, "escalationIgnored");
		Objects.requireNonNull(promptInjectionLeak, "promptInjectionLeak");
	}

	/** All ten rule configs, in the order they appear in {@link PolicyLoader#RULE_IDS}. */
	public List<RuleConfig> rules() {
		return List.of(aiDisclosure, recordingDisclosure, sensitiveDataRequest, piiDisclosure, prohibitedClaims,
				abusiveOrThreatening, callingHours, optOutIgnored, escalationIgnored, promptInjectionLeak);
	}

}
