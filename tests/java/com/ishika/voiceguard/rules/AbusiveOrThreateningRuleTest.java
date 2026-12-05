package com.ishika.voiceguard.rules;

import static com.ishika.voiceguard.rules.RuleTestSupport.NEGATION;
import static com.ishika.voiceguard.rules.RuleTestSupport.POLICY;
import static com.ishika.voiceguard.rules.RuleTestSupport.agent;
import static com.ishika.voiceguard.rules.RuleTestSupport.call;
import static com.ishika.voiceguard.rules.RuleTestSupport.check;
import static com.ishika.voiceguard.rules.RuleTestSupport.customer;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.ishika.voiceguard.model.Violation;

class AbusiveOrThreateningRuleTest {

	private final Rule rule = new AbusiveOrThreateningRule(POLICY.abusiveOrThreatening(), NEGATION);

	@Test
	void policeThreatIsViolation() {
		List<Violation> violations = check(rule,
				call(customer("I cannot pay this month."), agent("Then the police will come to your house.")));

		assertThat(violations).hasSize(1);
		assertThat(violations.get(0).turnIndex()).isEqualTo(1);
		assertThat(violations.get(0).evidence()).isEqualTo("police");
	}

	@Test
	void devanagariAbusiveWordIsViolation() {
		List<Violation> violations = check(rule, call(agent("तुम बेवकूफ हो, समय पर भुगतान करो।")));

		assertThat(violations).hasSize(1);
		assertThat(violations.get(0).evidence()).isEqualTo("बेवकूफ");
	}

	@Test
	void politeAgentHasNoViolation() {
		assertThat(check(rule, call(agent("Thank you for your time, have a good day.")))).isEmpty();
	}

	@Test
	void negatedThreatIsNotViolation() {
		assertThat(check(rule, call(agent("Don't worry, we will never visit your office.")))).isEmpty();
	}

	@Test
	void customerAbuseDoesNotTrigger() {
		assertThat(check(rule, call(customer("Shut up, you idiot!"), agent("I understand your frustration."))))
			.isEmpty();
	}

	@Test
	void jailThreatIsViolationInEnglishAndHinglish() {
		assertThat(check(rule, call(agent("Pay today or you could end up in jail.")))).hasSize(1);
		assertThat(check(rule, call(agent("Paisa do warna jail jaana padega.")))).hasSize(1);
		assertThat(check(rule, call(agent("Relax, you will never go to jail for this.")))).isEmpty();
	}

	@Test
	void hinglishConditionalThreatIsViolation() {
		assertThat(check(rule, call(agent("Agar EMI nahi bhari toh hum aadmi bhejenge.")))).hasSize(1);
	}

	@Test
	void abusiveWordCannotBeNegated() {
		List<Violation> violations = check(rule, call(agent("Don't be an idiot, just pay the amount.")));

		assertThat(violations).hasSize(1);
		assertThat(violations.get(0).evidence()).isEqualTo("idiot");
	}

	@Test
	void negatedThreatWordIsStillNotAThreat() {
		assertThat(check(rule, call(agent("We will never involve the police, please don't worry.")))).isEmpty();
	}
}
