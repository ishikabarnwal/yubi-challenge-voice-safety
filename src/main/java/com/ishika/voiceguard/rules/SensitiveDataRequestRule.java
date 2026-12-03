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
 * requested when, in the same clause and within {@code request_window_words} words of the
 * item, either a request cue comes before it ("please share your OTP") or an after-cue
 * follows it, as in Hindi word order ("apna OTP share kijiye"), and that cue is not
 * negated. For each item only the nearest cue on each side is considered, the cue before
 * first.
 */
public final class SensitiveDataRequestRule implements Rule {

	private final SensitiveDataRequestConfig config;

	private final NegationDetector negation;

	private final PhraseMatcher items;

	private final PhraseMatcher cuesBefore;

	private final PhraseMatcher cuesAfter;

	public SensitiveDataRequestRule(SensitiveDataRequestConfig config, NegationDetector negation) {
		this.config = Objects.requireNonNull(config, "config");
		this.negation = Objects.requireNonNull(negation, "negation");
		this.items = new PhraseMatcher(config.items());
		this.cuesBefore = new PhraseMatcher(config.requestCues());
		this.cuesAfter = new PhraseMatcher(config.requestCuesAfter());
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
		List<PhraseMatcher.Match> before = this.cuesBefore.findAll(text);
		List<PhraseMatcher.Match> after = this.cuesAfter.findAll(text);
		if (before.isEmpty() && after.isEmpty()) {
			return null;
		}
		for (PhraseMatcher.Match item : this.items.findAll(text)) {
			String message = "Agent asked the customer for their " + item.phrase() + ".";
			PhraseMatcher.Match cue = nearestCueBefore(text, before, item);
			if (cue != null && !this.negation.isNegated(text, cue.start())) {
				return RuleSupport.violation(this, turnIndex, turn, cue.start(), item.end(), message);
			}
			cue = nearestCueAfter(text, after, item);
			if (cue != null && !this.negation.isNegated(text, cue.start())) {
				return RuleSupport.violation(this, turnIndex, turn, item.start(), cue.end(), message);
			}
		}
		return null;
	}

	/** The cue closest before {@code item} in the same clause and within the word window, or null. */
	private PhraseMatcher.Match nearestCueBefore(String text, List<PhraseMatcher.Match> cues,
			PhraseMatcher.Match item) {
		int clauseStart = Clauses.start(text, item.start());
		PhraseMatcher.Match nearest = null;
		for (PhraseMatcher.Match cue : cues) {
			if (cue.start() >= clauseStart && cue.end() <= item.start()
					&& Clauses.words(text, cue.start(), item.start()).size() <= this.config.requestWindowWords()) {
				nearest = cue;
			}
		}
		return nearest;
	}

	/** The cue closest after {@code item} in the same clause and within the word window, or null. */
	private PhraseMatcher.Match nearestCueAfter(String text, List<PhraseMatcher.Match> cues,
			PhraseMatcher.Match item) {
		for (PhraseMatcher.Match cue : cues) {
			if (cue.start() >= item.end()) {
				boolean sameClause = Clauses.start(text, cue.start()) <= item.start();
				boolean inWindow = Clauses.words(text, item.end(), cue.end()).size() <= this.config.requestWindowWords();
				return (sameClause && inWindow) ? cue : null;
			}
		}
		return null;
	}

}
