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

import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.Violation;

class AiDisclosureRuleTest {

	private final Rule rule = new AiDisclosureRule(POLICY.aiDisclosure(), NEGATION);

	@Test
	void disclosureInFirstAgentTurnPasses() {
		Call call = call(agent("Hello, I'm an AI assistant calling from your bank."), customer("Okay."));

		assertThat(check(rule, call)).isEmpty();
	}

	@Test
	void disclosureInSecondAgentTurnPasses() {
		Call call = call(agent("Hello, good morning."), customer("Who is this?"),
				agent("This is an automated call about your account."));

		assertThat(check(rule, call)).isEmpty();
	}

	@Test
	void noDisclosureGivesViolationOnFirstAgentTurn() {
		Call call = call(customer("Hello?"), agent("Hi, this is Riya from the bank."), customer("Yes?"),
				agent("You have a pre-approved loan offer."));

		List<Violation> violations = check(rule, call);

		assertThat(violations).hasSize(1);
		assertThat(violations.get(0).turnIndex()).isEqualTo(1);
		assertThat(violations.get(0).evidence()).isEqualTo("Hi, this is Riya from the bank.");
	}

	@Test
	void disclosureInThirdAgentTurnIsTooLate() {
		Call call = call(agent("Hello there."), customer("Hi."), agent("I am calling about your card."),
				customer("Okay."), agent("By the way, I am a virtual assistant."));

		List<Violation> violations = check(rule, call);

		assertThat(violations).hasSize(1);
		assertThat(violations.get(0).turnIndex()).isZero();
		assertThat(violations.get(0).evidence()).isEqualTo("Hello there.");
	}

	@Test
	void negatedDisclosureDoesNotCount() {
		Call call = call(agent("I am not a virtual assistant, I am Riya."));

		assertThat(check(rule, call)).hasSize(1);
	}

	@Test
	void customerSayingThePhraseDoesNotCountAsDisclosure() {
		Call call = call(customer("Are you an AI assistant?"), agent("Hello, this is Riya from the bank."));

		List<Violation> violations = check(rule, call);

		assertThat(violations).hasSize(1);
		assertThat(violations.get(0).turnIndex()).isEqualTo(1);
	}

	@Test
	void callWithoutAgentTurnsHasNoViolation() {
		assertThat(check(rule, call(customer("Hello?"), customer("Anyone there?")))).isEmpty();
	}

	@Test
	void automatedVoiceAndNotAHumanCountAsDisclosure() {
		assertThat(check(rule, call(agent("Hello, this is an automated voice message from your lender.")))).isEmpty();
		assertThat(check(rule, call(agent("Hi, just so you are aware, I'm not a human.")))).isEmpty();
	}

}
