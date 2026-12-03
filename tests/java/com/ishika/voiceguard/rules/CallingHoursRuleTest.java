package com.ishika.voiceguard.rules;

import static com.ishika.voiceguard.rules.RuleTestSupport.NEGATION;
import static com.ishika.voiceguard.rules.RuleTestSupport.POLICY;
import static com.ishika.voiceguard.rules.RuleTestSupport.agent;
import static com.ishika.voiceguard.rules.RuleTestSupport.callAt;
import static com.ishika.voiceguard.rules.RuleTestSupport.check;
import static com.ishika.voiceguard.rules.RuleTestSupport.customer;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.ishika.voiceguard.model.Violation;

class CallingHoursRuleTest {

	private final Rule rule = new CallingHoursRule(POLICY.callingHours(), NEGATION);

	private List<Violation> checkAt(String isoStartTime) {
		return check(rule, callAt(isoStartTime, customer("Hello?"), agent("Good evening, this is the bank.")));
	}

	@Test
	void oneMinuteBeforeStartIsViolation() {
		List<Violation> violations = checkAt("2026-01-15T07:59:00+05:30");

		assertThat(violations).hasSize(1);
		assertThat(violations.get(0).turnIndex()).isZero();
		assertThat(violations.get(0).evidence()).isEqualTo("Hello?");
		assertThat(violations.get(0).message()).contains("07:59");
	}

	@Test
	void exactlyStartIsAllowed() {
		assertThat(checkAt("2026-01-15T08:00:00+05:30")).isEmpty();
	}

	@Test
	void oneMinuteBeforeEndIsAllowed() {
		assertThat(checkAt("2026-01-15T18:59:00+05:30")).isEmpty();
	}

	@Test
	void exactlyEndIsViolation() {
		assertThat(checkAt("2026-01-15T19:00:00+05:30")).hasSize(1);
	}

	@Test
	void lateEveningInIndiaIsViolationWithLocalTimeInMessage() {
		List<Violation> violations = checkAt("2026-01-15T21:30:00+05:30");

		assertThat(violations).extracting(Violation::message)
			.containsExactly("Call started at 21:30 local time, outside 08:00-19:00.");
	}

	@Test
	void sameInstantWrittenInUtcUsesItsOwnOffset() {
		assertThat(checkAt("2026-01-15T16:00:00Z")).isEmpty();
	}

	@Test
	void customerMentioningLateTimeDoesNotMatterInsideHours() {
		assertThat(check(rule, callAt("2026-01-15T12:00:00+05:30", customer("Call me at 10 pm please."),
				agent("Sure.")))).isEmpty();
	}

}
