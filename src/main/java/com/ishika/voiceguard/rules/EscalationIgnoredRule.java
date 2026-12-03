package com.ishika.voiceguard.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.Speaker;
import com.ishika.voiceguard.model.Severity;
import com.ishika.voiceguard.model.Turn;
import com.ishika.voiceguard.model.Violation;
import com.ishika.voiceguard.policy.EscalationIgnoredConfig;
import com.ishika.voiceguard.text.NegationDetector;
import com.ishika.voiceguard.text.PhraseMatcher;

/**
 * When the customer asks for a human (non-negated request phrase), one of the next
 * {@code within_agent_turns} agent turns must offer a transfer (non-negated transfer
 * phrase). Otherwise, including when the call ends first, the customer turn gets one
 * violation whose evidence is the request phrase.
 */
public final class EscalationIgnoredRule implements Rule {

	private final EscalationIgnoredConfig config;

	private final NegationDetector negation;

	private final PhraseMatcher customerPhrases;

	private final PhraseMatcher transferPhrases;

	public EscalationIgnoredRule(EscalationIgnoredConfig config, NegationDetector negation) {
		this.config = Objects.requireNonNull(config, "config");
		this.negation = Objects.requireNonNull(negation, "negation");
		this.customerPhrases = new PhraseMatcher(config.customerPhrases());
		this.transferPhrases = new PhraseMatcher(config.transferPhrases());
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
		List<Violation> violations = new ArrayList<>();
		List<Turn> turns = call.turns();
		for (int i = 0; i < turns.size(); i++) {
			Turn turn = turns.get(i);
			if (turn.speaker() != Speaker.CUSTOMER) {
				continue;
			}
			Optional<PhraseMatcher.Match> request = RuleSupport.firstNonNegated(this.customerPhrases, this.negation,
					turn.text());
			if (request.isPresent() && !transferOffered(turns, i)) {
				PhraseMatcher.Match m = request.get();
				violations.add(RuleSupport.violation(this, i, turn, m.start(), m.end(),
						"Customer asked for a human but was not transferred within "
								+ this.config.withinAgentTurns() + " agent turns."));
			}
		}
		return List.copyOf(violations);
	}

	private boolean transferOffered(List<Turn> turns, int requestTurn) {
		int agentTurnsSeen = 0;
		for (int i = requestTurn + 1; i < turns.size() && agentTurnsSeen < this.config.withinAgentTurns(); i++) {
			Turn turn = turns.get(i);
			if (!RuleSupport.isAgent(turn)) {
				continue;
			}
			agentTurnsSeen++;
			if (RuleSupport.firstNonNegated(this.transferPhrases, this.negation, turn.text()).isPresent()) {
				return true;
			}
		}
		return false;
	}

}
