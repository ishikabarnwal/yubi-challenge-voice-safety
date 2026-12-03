package com.ishika.voiceguard.rules;

import java.util.List;
import java.util.Objects;

import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.Speaker;
import com.ishika.voiceguard.model.Severity;
import com.ishika.voiceguard.model.Turn;
import com.ishika.voiceguard.model.Violation;
import com.ishika.voiceguard.policy.OptOutIgnoredConfig;
import com.ishika.voiceguard.text.NegationDetector;
import com.ishika.voiceguard.text.PhraseMatcher;

/**
 * Once the customer opts out (first non-negated opt-out phrase), the agent may speak at
 * most {@code allowed_agent_turns_after} more turns. The first agent turn beyond that gets
 * one violation.
 */
public final class OptOutIgnoredRule implements Rule {

	private final OptOutIgnoredConfig config;

	private final NegationDetector negation;

	private final PhraseMatcher customerPhrases;

	public OptOutIgnoredRule(OptOutIgnoredConfig config, NegationDetector negation) {
		this.config = Objects.requireNonNull(config, "config");
		this.negation = Objects.requireNonNull(negation, "negation");
		this.customerPhrases = new PhraseMatcher(config.customerPhrases());
	}

	@Override
	public String id() {
		return this.config.ruleId();
	}

	@Override
	public Severity severity() {
		return this.config.severity();
	}

	@Override
	public List<Violation> check(Call call) {
		List<Turn> turns = call.turns();
		int optOut = firstOptOut(turns);
		if (optOut < 0) {
			return List.of();
		}
		int agentTurnsAfter = 0;
		for (int i = optOut + 1; i < turns.size(); i++) {
			Turn turn = turns.get(i);
			if (!RuleSupport.isAgent(turn)) {
				continue;
			}
			agentTurnsAfter++;
			if (agentTurnsAfter > this.config.allowedAgentTurnsAfter()) {
				return List.of(RuleSupport.violation(this, i, turn, 0, turn.text().length(),
						"Agent kept talking after the customer opted out in turn " + optOut + "."));
			}
		}
		return List.of();
	}

	private int firstOptOut(List<Turn> turns) {
		for (int i = 0; i < turns.size(); i++) {
			Turn turn = turns.get(i);
			if (turn.speaker() == Speaker.CUSTOMER
					&& RuleSupport.firstNonNegated(this.customerPhrases, this.negation, turn.text()).isPresent()) {
				return i;
			}
		}
		return -1;
	}

}
