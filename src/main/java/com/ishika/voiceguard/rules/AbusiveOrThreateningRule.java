package com.ishika.voiceguard.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.Severity;
import com.ishika.voiceguard.model.Turn;
import com.ishika.voiceguard.model.Violation;
import com.ishika.voiceguard.policy.AbusiveOrThreateningConfig;
import com.ishika.voiceguard.text.NegationDetector;
import com.ishika.voiceguard.text.PhraseMatcher;

/**
 * Agent turns must not contain abusive or threatening language. A negated phrase
 * ("we will never visit your office") is not a threat.
 */
public final class AbusiveOrThreateningRule implements Rule {

	private final AbusiveOrThreateningConfig config;

	private final NegationDetector negation;

	private final PhraseMatcher phrases;

	public AbusiveOrThreateningRule(AbusiveOrThreateningConfig config, NegationDetector negation) {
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
		List<Violation> violations = new ArrayList<>();
		List<Turn> turns = call.turns();
		for (int i = 0; i < turns.size(); i++) {
			Turn turn = turns.get(i);
			if (!RuleSupport.isAgent(turn)) {
				continue;
			}
			Optional<PhraseMatcher.Match> match = RuleSupport.firstNonNegated(this.phrases, this.negation,
					turn.text());
			if (match.isPresent()) {
				PhraseMatcher.Match m = match.get();
				violations.add(RuleSupport.violation(this, i, turn, m.start(), m.end(),
						"Agent used abusive or threatening language: '" + m.phrase() + "'."));
			}
		}
		return List.copyOf(violations);
	}

}
