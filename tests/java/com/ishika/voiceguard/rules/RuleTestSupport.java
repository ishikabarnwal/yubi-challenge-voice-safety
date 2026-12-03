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
		return new Call("test-call", OffsetDateTime.parse("2026-01-15T10:30:00+05:30"), List.of(turns));
	}

	/** Runs the rule and checks every violation with {@link #assertViolationsAreExact}. */
	static List<Violation> check(Rule rule, Call call) {
		List<Violation> violations = rule.check(call);
		assertViolationsAreExact(rule, call, violations);
		return violations;
	}

	/**
	 * Every violation belongs to the rule, points to a real turn, quotes an exact substring
	 * of that turn's text, has a message, and no turn has more than one violation.
	 */
	static void assertViolationsAreExact(Rule rule, Call call, List<Violation> violations) {
		Set<Integer> turnsSeen = new HashSet<>();
		for (Violation v : violations) {
			assertThat(v.ruleId()).isEqualTo(rule.id());
			assertThat(v.severity()).isEqualTo(rule.severity());
			assertThat(v.turnIndex()).as("turnIndex of %s", v).isBetween(0, call.turns().size() - 1);
			assertThat(turnsSeen.add(v.turnIndex())).as("one violation per turn: %s", v).isTrue();
			String text = call.turns().get(v.turnIndex()).text();
			int at = text.indexOf(v.evidence());
			assertThat(at).as("evidence '%s' is in turn '%s'", v.evidence(), text).isNotNegative();
			assertThat(text.substring(at, at + v.evidence().length())).isEqualTo(v.evidence());
			assertThat(v.message()).isNotBlank();
		}
	}

}
