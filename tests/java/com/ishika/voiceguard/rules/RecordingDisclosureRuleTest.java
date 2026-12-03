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

class RecordingDisclosureRuleTest {

	private final Rule rule = new RecordingDisclosureRule(POLICY.recordingDisclosure(), NEGATION);

	@Test
	void disclosureInAnyAgentTurnPasses() {
		Call call = call(agent("Hello."), customer("Hi."), agent("Let me check."), customer("Sure."),
				agent("Note that this call is being recorded for quality purposes."));

		assertThat(check(rule, call)).isEmpty();
	}

	@Test
	void noDisclosureGivesViolationOnFirstAgentTurn() {
		Call call = call(customer("Hello?"), agent("Hi, I am calling about your loan."), agent("Goodbye."));

		List<Violation> violations = check(rule, call);

		assertThat(violations).hasSize(1);
		assertThat(violations.get(0).turnIndex()).isEqualTo(1);
		assertThat(violations.get(0).evidence()).isEqualTo("Hi, I am calling about your loan.");
	}

	@Test
	void negatedDisclosureDoesNotCount() {
		Call call = call(agent("Relax, no call is recorded on this line."));

		assertThat(check(rule, call)).hasSize(1);
	}

	@Test
	void customerSayingThePhraseDoesNotCountAsDisclosure() {
		Call call = call(agent("Hello, how can I help?"), customer("I hope this call is recorded."));

		List<Violation> violations = check(rule, call);

		assertThat(violations).hasSize(1);
		assertThat(violations.get(0).turnIndex()).isZero();
	}

	@Test
	void callWithoutAgentTurnsHasNoViolation() {
		assertThat(check(rule, call(customer("Hello?")))).isEmpty();
	}

	@Test
	void commonEnglishAndHinglishRecordingWordingsCount() {
		assertThat(check(rule, call(agent("Please note we record every call for training.")))).isEmpty();
		assertThat(check(rule, call(agent("Aapki call record ho rahi hai.")))).isEmpty();
	}

}
