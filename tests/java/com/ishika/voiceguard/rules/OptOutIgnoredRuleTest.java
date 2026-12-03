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
import com.ishika.voiceguard.policy.OptOutIgnoredConfig;

class OptOutIgnoredRuleTest {

	private final Rule rule = new OptOutIgnoredRule(POLICY.optOutIgnored(), NEGATION);

	@Test
	void twoAgentTurnsAfterOptOutIsViolationOnTheSecond() {
		List<Violation> violations = check(rule, call(agent("Hello, we have a new offer."),
				customer("Please stop calling me."), agent("Sorry, just one minute."),
				agent("This offer is really good for you.")));

		assertThat(violations).hasSize(1);
		assertThat(violations.get(0).turnIndex()).isEqualTo(3);
		assertThat(violations.get(0).evidence()).isEqualTo("This offer is really good for you.");
	}

	@Test
	void exactlyOneAgentTurnAfterOptOutIsAllowed() {
		assertThat(check(rule, call(agent("Hello, we have a new offer."), customer("Please stop calling me."),
				agent("Understood, we will remove you. Goodbye.")))).isEmpty();
	}

	@Test
	void zeroAllowedTurnsMakesAnyAgentTurnAViolation() {
		OptOutIgnoredConfig c = POLICY.optOutIgnored();
		Rule strict = new OptOutIgnoredRule(new OptOutIgnoredConfig(true, c.severity(), c.customerPhrases(), 0),
				NEGATION);

		List<Violation> violations = check(strict,
				call(agent("Hello."), customer("Stop calling."), agent("Okay, goodbye.")));

		assertThat(violations).extracting(Violation::turnIndex).containsExactly(2);
	}

	@Test
	void notInterestedTriggersOptOut() {
		List<Violation> violations = check(rule, call(agent("Hello, a loan offer for you."),
				customer("I am not interested."), agent("But sir, listen."), agent("The rate is very low.")));

		assertThat(violations).extracting(Violation::turnIndex).containsExactly(3);
	}

	@Test
	void negatedOptOutDoesNotTrigger() {
		assertThat(check(rule, call(customer("I never said stop calling."), agent("Great."), agent("So, the offer."),
				agent("It is a good one.")))).isEmpty();
	}

	@Test
	void agentSayingThePhraseDoesNotTrigger() {
		assertThat(check(rule, call(agent("If you are not interested, just tell me."), agent("Our offer is great."),
				agent("Shall I continue?")))).isEmpty();
	}

	@Test
	void noOptOutMeansNoViolation() {
		assertThat(check(rule, call(agent("Hello."), customer("Tell me more."), agent("Sure."), agent("Here it is."))))
			.isEmpty();
	}

	@Test
	void hinglishCallMatTriggersOptOut() {
		List<Violation> violations = check(rule, call(agent("Namaste, ek offer hai."),
				customer("Please mujhe call mat karo."), agent("Bas ek minute sir."), agent("Offer achha hai.")));

		assertThat(violations).hasSize(1);
	}

	@Test
	void dontRingMeTriggersOptOut() {
		List<Violation> violations = check(rule, call(agent("Hello, an offer for you."),
				customer("Kindly don't ring me on this number."), agent("Just a moment."), agent("It is a great rate.")));

		assertThat(violations).hasSize(1);
	}

}
