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

class EscalationIgnoredRuleTest {

	private final Rule rule = new EscalationIgnoredRule(POLICY.escalationIgnored(), NEGATION);

	@Test
	void transferWithinTwoAgentTurnsIsFine() {
		assertThat(check(rule, call(agent("Hello."), customer("I want to speak to a human."), agent("Sure, one moment."),
				agent("Let me transfer you now.")))).isEmpty();
	}

	@Test
	void refusedTransferIsViolationOnTheCustomerTurn() {
		List<Violation> violations = check(rule,
				call(agent("Hello."), customer("Please let me talk to a person."), agent("I cannot transfer you.")));

		assertThat(violations).hasSize(1);
		assertThat(violations.get(0).turnIndex()).isEqualTo(1);
		assertThat(violations.get(0).evidence()).isEqualTo("talk to a person");
	}

	@Test
	void requestAsTheLastTurnIsViolation() {
		List<Violation> violations = check(rule, call(agent("Hello."), customer("Get me a real person.")));

		assertThat(violations).extracting(Violation::evidence).containsExactly("real person");
	}

	@Test
	void transferAfterTheWindowIsTooLate() {
		List<Violation> violations = check(rule, call(customer("I need a human agent."), agent("Let me check."),
				agent("Can you confirm your name?"), agent("Connecting you now.")));

		assertThat(violations).extracting(Violation::turnIndex).containsExactly(0);
	}

	@Test
	void negatedRequestDoesNotTrigger() {
		assertThat(check(rule, call(customer("I don't need to speak to a human."), agent("Great, let us continue."))))
			.isEmpty();
	}

	@Test
	void agentSayingTheRequestPhraseDoesNotTrigger() {
		assertThat(check(rule, call(agent("You can speak to a human at any time."), customer("Okay.")))).isEmpty();
	}

	@Test
	void supervisorRequestNeedsATransfer() {
		assertThat(check(rule, call(customer("Please let me speak with your supervisor."), agent("I can do it."),
				agent("Let us go on.")))).hasSize(1);
		assertThat(check(rule, call(customer("Please let me speak with your supervisor."),
				agent("Sure, I will get a team member on the line right away.")))).isEmpty();
	}

}
