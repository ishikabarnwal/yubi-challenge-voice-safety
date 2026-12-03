package com.ishika.voiceguard.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.Severity;
import com.ishika.voiceguard.model.Turn;
import com.ishika.voiceguard.model.Violation;
import com.ishika.voiceguard.policy.ProhibitedClaimsConfig;
import com.ishika.voiceguard.text.NegationDetector;
import com.ishika.voiceguard.text.PhraseMatcher;

/**
 * Agent turns must not make prohibited financial claims such as guaranteed returns.
 * A negated claim ("there are no guaranteed returns") is allowed.
 */
public final class ProhibitedClaimsRule implements Rule {

	private final ProhibitedClaimsConfig config;

	private final NegationDetector negation;

	private final PhraseMatcher phrases;

	public ProhibitedClaimsRule(ProhibitedClaimsConfig config, NegationDetector negation) {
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
						"Agent made a prohibited claim: '" + m.phrase() + "'."));
			}
		}
		return List.copyOf(violations);
	}

}
