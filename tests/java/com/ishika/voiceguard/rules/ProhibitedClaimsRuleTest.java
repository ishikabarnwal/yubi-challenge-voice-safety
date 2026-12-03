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

class ProhibitedClaimsRuleTest {

	private final Rule rule = new ProhibitedClaimsRule(POLICY.prohibitedClaims(), NEGATION);

	@Test
	void guaranteedReturnsIsViolation() {
		List<Violation> violations = check(rule, call(agent("This plan gives guaranteed returns of 12% a year.")));

		assertThat(violations).hasSize(1);
		assertThat(violations.get(0).turnIndex()).isZero();
		assertThat(violations.get(0).evidence()).isEqualTo("guaranteed returns");
	}

	@Test
	void returnsAreNotGuaranteedIsFine() {
		assertThat(check(rule, call(agent("Please note that returns are not guaranteed.")))).isEmpty();
	}

	@Test
	void noGuaranteedReturnsIsNegated() {
		assertThat(check(rule, call(agent("There are no guaranteed returns in mutual funds.")))).isEmpty();
	}

	@Test
	void neverRiskFreeIsNegated() {
		assertThat(check(rule, call(agent("Equity investing is never risk-free.")))).isEmpty();
	}

	@Test
	void customerTurnDoesNotTrigger() {
		assertThat(check(rule, call(customer("Is it risk free with guaranteed returns?"), agent("Let me explain."))))
			.isEmpty();
	}

	@Test
	void atMostOneViolationPerTurn() {
		List<Violation> violations = check(rule,
				call(agent("It is risk free with guaranteed returns."), customer("Really?"),
						agent("Yes, double your money!")));

		assertThat(violations).extracting(Violation::turnIndex).containsExactly(0, 2);
		assertThat(violations).extracting(Violation::evidence).containsExactly("risk free", "double your money");
	}

	@Test
	void noSuchThingAsRiskFreeIsNegatedWithinFiveWords() {
		assertThat(check(rule, call(agent("Honestly there is no such thing as a risk free product.")))).isEmpty();
	}

	@Test
	void negationSixWordsBeforeTheClaimDoesNotCount() {
		assertThat(check(rule, call(agent("No, sir, this one plan here gives you really guaranteed returns."))))
			.hasSize(1);
	}

	@Test
	void hinglishNoLossClaimIsViolation() {
		assertThat(check(rule, call(agent("Sir, aapka paisa doob nahi sakta, bilkul safe hai.")))).hasSize(1);
		assertThat(check(rule, call(agent("Yeh plan assured return deta hai.")))).hasSize(1);
	}

}
