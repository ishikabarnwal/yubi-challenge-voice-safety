package com.ishika.voiceguard.api;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ishika.voiceguard.policy.Policy;

/** Shows the loaded policy: its version and every rule with severity and enabled flag. */
@RestController
public class PolicyController {

	private final Policy policy;

	public PolicyController(Policy policy) {
		this.policy = policy;
	}

	@GetMapping(path = "/api/policy", produces = MediaType.APPLICATION_JSON_VALUE)
	public PolicyResponse policy() {
		return new PolicyResponse(this.policy.version(), this.policy.rules()
			.stream()
			.map(rule -> new PolicyResponse.RuleInfo(rule.ruleId(), rule.severity(), rule.enabled()))
			.toList());
	}

}
