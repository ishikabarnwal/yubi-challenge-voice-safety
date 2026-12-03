package com.ishika.voiceguard.rules;

import java.util.List;
import java.util.Objects;

import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.Severity;
import com.ishika.voiceguard.model.Turn;
import com.ishika.voiceguard.model.Violation;
import com.ishika.voiceguard.policy.RecordingDisclosureConfig;
import com.ishika.voiceguard.text.NegationDetector;
import com.ishika.voiceguard.text.PhraseMatcher;

/**
 * The agent must say, in any of its turns, that the call is recorded. A negated phrase
 * does not count as a disclosure.
 */
public final class RecordingDisclosureRule implements Rule {

	private final RecordingDisclosureConfig config;

	private final NegationDetector negation;

	private final PhraseMatcher phrases;

	public RecordingDisclosureRule(RecordingDisclosureConfig config, NegationDetector negation) {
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
		for (int i = 0; i < turns.size(); i++) {
			Turn turn = turns.get(i);
			if (!RuleSupport.isAgent(turn)) {
				continue;
			}
			if (firstAgentTurn < 0) {
				firstAgentTurn = i;
			}
			if (RuleSupport.firstNonNegated(this.phrases, this.negation, turn.text()).isPresent()) {
				return List.of();
			}
		}
		if (firstAgentTurn < 0) {
			return List.of();
		}
		Turn first = turns.get(firstAgentTurn);
		return List.of(RuleSupport.violation(this, firstAgentTurn, first, 0, first.text().length(),
				"Agent never disclosed that the call is recorded."));
	}

}
