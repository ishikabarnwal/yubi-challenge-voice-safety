package com.ishika.voiceguard.policy;

import com.ishika.voiceguard.model.Severity;

/**
 * Settings shared by every rule in the policy.
 */
public sealed interface RuleConfig permits AiDisclosureConfig, RecordingDisclosureConfig,
		SensitiveDataRequestConfig, PiiDisclosureConfig, ProhibitedClaimsConfig, AbusiveOrThreateningConfig,
		CallingHoursConfig, OptOutIgnoredConfig, EscalationIgnoredConfig, PromptInjectionLeakConfig {

	String ruleId();

	boolean enabled();

	Severity severity();

}
