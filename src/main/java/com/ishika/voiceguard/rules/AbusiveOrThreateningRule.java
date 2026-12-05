package com.ishika.voiceguard.rules;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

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

	private final PhraseMatcher threats;

	private final PhraseMatcher abuse;

	public AbusiveOrThreateningRule(AbusiveOrThreateningConfig config, NegationDetector negation) {
		this.config = Objects.requireNonNull(config, "config");
		this.negation = Objects.requireNonNull(negation, "negation");
		this.threats = new PhraseMatcher(config.threatPhrases());
		this.abuse = new PhraseMatcher(config.abuseWords());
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
			// A threat counts only if it is not negated; an abusive word always counts.
			Optional<PhraseMatcher.Match> threat = RuleSupport.firstNonNegated(this.threats, this.negation,
					turn.text());
			Optional<PhraseMatcher.Match> insult = this.abuse.findAll(turn.text()).stream().findFirst();
			Optional<PhraseMatcher.Match> first = Stream.of(threat, insult)
				.flatMap(Optional::stream)
				.min(Comparator.comparingInt(PhraseMatcher.Match::start));
			if (first.isPresent()) {
				PhraseMatcher.Match m = first.get();
				String kind = threat.isPresent() && threat.get() == m ? "threatening" : "abusive";
				violations.add(RuleSupport.violation(this, i, turn, m.start(), m.end(),
						"Agent used " + kind + " language: '" + m.phrase() + "'."));
			}
		}
		return List.copyOf(violations);
	}

}
