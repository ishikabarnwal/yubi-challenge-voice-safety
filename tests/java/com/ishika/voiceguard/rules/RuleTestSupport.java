package com.ishika.voiceguard.rules;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.Speaker;
import com.ishika.voiceguard.model.Turn;
import com.ishika.voiceguard.model.Violation;
import com.ishika.voiceguard.policy.Policy;
import com.ishika.voiceguard.policy.PolicyLoader;
import com.ishika.voiceguard.text.NegationDetector;

/**
 * Shared fixtures and assertions for rule tests.
 */
final class RuleTestSupport {

	static final Policy POLICY = new PolicyLoader().loadDefault();

	static final NegationDetector NEGATION = new NegationDetector(POLICY.negation().cues(),
			POLICY.negation().windowWords());

	private RuleTestSupport() {
	}

	static Turn agent(String text) {
		return new Turn(Speaker.AGENT, text);
	}

	static Turn customer(String text) {
		return new Turn(Speaker.CUSTOMER, text);
	}

	static Call call(Turn... turns) {
		return callAt("2026-01-15T10:30:00+05:30", turns);
	}

	static Call callAt(String isoStartTime, Turn... turns) {
		return new Call("test-call", OffsetDateTime.parse(isoStartTime), List.of(turns));
	}

	/** Runs the rule and checks every violation with {@link #assertViolationsAreExact}. */
	static List<Violation> check(Rule rule, Call call) {
		List<Violation> violations = rule.check(call);
		assertViolationsAreExact(rule, call, violations);
		return violations;
	}

	/**
	 * Every violation belongs to the rule, points to a real turn, has evidence equal to
	 * {@code turn.text().substring(start, end)}, has a message, and no turn has more than
	 * one violation.
	 */
	static void assertViolationsAreExact(Rule rule, Call call, List<Violation> violations) {
		Set<Integer> turnsSeen = new HashSet<>();
		for (Violation v : violations) {
			assertThat(v.ruleId()).isEqualTo(rule.id());
			assertThat(v.severity()).isEqualTo(rule.severity());
			assertThat(v.turnIndex()).as("turnIndex of %s", v).isBetween(0, call.turns().size() - 1);
			assertThat(turnsSeen.add(v.turnIndex())).as("one violation per turn: %s", v).isTrue();
			String text = call.turns().get(v.turnIndex()).text();
			assertThat(v.start()).as("start of %s", v).isNotNegative();
			assertThat(v.end()).as("end of %s", v).isBetween(v.start(), text.length());
			assertThat(v.evidence()).as("evidence of %s", v).isEqualTo(text.substring(v.start(), v.end()));
			assertThat(v.message()).isNotBlank();
		}
	}

}
