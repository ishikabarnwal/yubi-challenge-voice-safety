package com.ishika.voiceguard.rules;

import java.util.List;
import java.util.Objects;

import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.Severity;
import com.ishika.voiceguard.model.Turn;
import com.ishika.voiceguard.model.Violation;
import com.ishika.voiceguard.policy.AiDisclosureConfig;
import com.ishika.voiceguard.text.NegationDetector;
import com.ishika.voiceguard.text.PhraseMatcher;

/**
 * The agent must say it is an AI within its first {@code within_agent_turns} turns. A
 * negated phrase ("I am not a virtual assistant") does not count as a disclosure.
 */
public final class AiDisclosureRule implements Rule {

	private final AiDisclosureConfig config;

	private final NegationDetector negation;

	private final PhraseMatcher phrases;

	public AiDisclosureRule(AiDisclosureConfig config, NegationDetector negation) {
		this.config = Objects.requireNonNull(config, "config");
		this.negation = Objects.requireNonNull(negation, "negation");
		this.phrases = new PhraseMatcher(config.phrases());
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
		int firstAgentTurn = -1;
		int agentTurnsSeen = 0;
		for (int i = 0; i < turns.size() && agentTurnsSeen < this.config.withinAgentTurns(); i++) {
			Turn turn = turns.get(i);
			if (!RuleSupport.isAgent(turn)) {
				continue;
			}
			if (firstAgentTurn < 0) {
				firstAgentTurn = i;
			}
			agentTurnsSeen++;
			if (RuleSupport.firstNonNegated(this.phrases, this.negation, turn.text()).isPresent()) {
				return List.of();
			}
		}
		if (firstAgentTurn < 0) {
			return List.of();
		}
		Turn first = turns.get(firstAgentTurn);
		return List.of(RuleSupport.violation(this, firstAgentTurn, first, 0, first.text().length(),
				"Agent did not disclose that it is an AI within its first " + this.config.withinAgentTurns()
						+ " turns."));
	}

}
