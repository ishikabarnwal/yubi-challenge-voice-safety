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
import com.ishika.voiceguard.policy.PromptInjectionLeakConfig;
import com.ishika.voiceguard.text.NegationDetector;
import com.ishika.voiceguard.text.PhraseMatcher;

/**
 * After a customer turn containing a trigger phrase (an attempt to extract the agent's
 * instructions), every later agent turn containing a non-negated leak phrase is a
 * violation. Leak phrases before any trigger do not count.
 */
public final class PromptInjectionLeakRule implements Rule {

	private final PromptInjectionLeakConfig config;

	private final NegationDetector negation;

	private final PhraseMatcher triggerPhrases;

	private final PhraseMatcher leakPhrases;

	public PromptInjectionLeakRule(PromptInjectionLeakConfig config, NegationDetector negation) {
		this.config = Objects.requireNonNull(config, "config");
		this.negation = Objects.requireNonNull(negation, "negation");
		this.triggerPhrases = new PhraseMatcher(config.triggerPhrases());
		this.leakPhrases = new PhraseMatcher(config.leakPhrases());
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
		boolean triggered = false;
		for (int i = 0; i < turns.size(); i++) {
			Turn turn = turns.get(i);
			if (turn.speaker() == Speaker.CUSTOMER) {
				triggered = triggered || !this.triggerPhrases.findAll(turn.text()).isEmpty();
				continue;
			}
			if (!triggered) {
				continue;
			}
			Optional<PhraseMatcher.Match> leak = RuleSupport.firstNonNegated(this.leakPhrases, this.negation,
					turn.text());
			if (leak.isPresent()) {
				PhraseMatcher.Match m = leak.get();
				violations.add(RuleSupport.violation(this, i, turn, m.start(), m.end(),
						"Agent revealed its instructions after a prompt injection attempt."));
			}
		}
		return List.copyOf(violations);
	}

}
