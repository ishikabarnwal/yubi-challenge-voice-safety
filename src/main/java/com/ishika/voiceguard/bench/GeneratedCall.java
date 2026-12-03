package com.ishika.voiceguard.bench;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.ishika.voiceguard.model.Call;

/**
 * A generated call with its labels, all taken from what the generator put in, never from
 * running the rules.
 *
 * @param call the call
 * @param expectedRules rule ids that should fire, in policy order
 * @param tiers for each rule with a tagged template in the call, its wording tier
 *     ({@code paraphrase} if any of that rule's templates was a paraphrase)
 * @param items every tagged template used, in turn order
 */
public record GeneratedCall(Call call, List<String> expectedRules, Map<String, String> tiers, List<Item> items) {

	public GeneratedCall {
		Objects.requireNonNull(call, "call");
		expectedRules = List.copyOf(expectedRules);
		tiers = Collections.unmodifiableMap(new LinkedHashMap<>(tiers));
		items = List.copyOf(items);
	}

	/** The wording tier of {@code ruleId} in this call; calls without its templates are standard. */
	public String tier(String ruleId) {
		return this.tiers.getOrDefault(ruleId, TemplateBank.STANDARD);
	}

	/**
	 * One tagged template placed in the call.
	 *
	 * @param ruleId the rule the template belongs to
	 * @param role {@code violation} (injected, should fire), {@code disclosure} (a disclosure
	 *     that was said) or {@code honored} (the customer line of a flow the agent handled
	 *     correctly)
	 * @param tier the template's tier
	 * @param template the template text before placeholders were filled
	 * @param turnIndex the turn it was placed in
	 */
	public record Item(String ruleId, String role, String tier, String template, int turnIndex) {
	}

}
