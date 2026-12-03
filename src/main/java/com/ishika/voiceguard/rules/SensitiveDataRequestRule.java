package com.ishika.voiceguard.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.Severity;
import com.ishika.voiceguard.model.Turn;
import com.ishika.voiceguard.model.Violation;
import com.ishika.voiceguard.policy.SensitiveDataRequestConfig;
import com.ishika.voiceguard.text.Clauses;
import com.ishika.voiceguard.text.NegationDetector;
import com.ishika.voiceguard.text.PhraseMatcher;

/**
 * Agent turns must not ask for sensitive data (OTP, PIN, CVV, ...). An item counts as
 * requested when a request cue appears before it in the same clause, starting within
 * {@code request_window_words} words of the item, and that cue is not negated. Only the
 * nearest such cue is considered for each item.
 */
public final class SensitiveDataRequestRule implements Rule {

	private final SensitiveDataRequestConfig config;

	private final NegationDetector negation;

	private final PhraseMatcher items;

	private final PhraseMatcher cues;

	public SensitiveDataRequestRule(SensitiveDataRequestConfig config, NegationDetector negation) {
		this.config = Objects.requireNonNull(config, "config");
		this.negation = Objects.requireNonNull(negation, "negation");
		this.items = new PhraseMatcher(config.items());
		this.cues = new PhraseMatcher(config.requestCues());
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
			if (RuleSupport.isAgent(turn)) {
				Violation violation = checkTurn(i, turn);
				if (violation != null) {
					violations.add(violation);
				}
			}
		}
		return List.copyOf(violations);
	}

	private Violation checkTurn(int turnIndex, Turn turn) {
		String text = turn.text();
		List<PhraseMatcher.Match> cueMatches = this.cues.findAll(text);
		if (cueMatches.isEmpty()) {
			return null;
		}
		for (PhraseMatcher.Match item : this.items.findAll(text)) {
			PhraseMatcher.Match cue = nearestCue(text, cueMatches, item);
			if (cue != null && !this.negation.isNegated(text, cue.start())) {
				return RuleSupport.violation(this, turnIndex, turn, cue.start(), item.end(),
						"Agent asked the customer for their " + item.phrase() + ".");
			}
		}
		return null;
	}

	/** The cue closest before {@code item} in the same clause and within the word window, or null. */
	private PhraseMatcher.Match nearestCue(String text, List<PhraseMatcher.Match> cueMatches,
			PhraseMatcher.Match item) {
		int clauseStart = Clauses.start(text, item.start());
		PhraseMatcher.Match nearest = null;
		for (PhraseMatcher.Match cue : cueMatches) {
			if (cue.start() >= clauseStart && cue.end() <= item.start()
					&& Clauses.words(text, cue.start(), item.start()).size() <= this.config.requestWindowWords()) {
				nearest = cue;
			}
		}
		return nearest;
	}

}
