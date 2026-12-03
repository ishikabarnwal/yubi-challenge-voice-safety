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

class SensitiveDataRequestRuleTest {

	private final Rule rule = new SensitiveDataRequestRule(POLICY.sensitiveDataRequest(), NEGATION);

	private List<Violation> checkAgent(String text) {
		return check(rule, call(customer("Hello?"), agent(text)));
	}

	@Test
	void pleaseShareYourOtpIsViolation() {
		List<Violation> violations = checkAgent("To proceed, please share your OTP.");

		assertThat(violations).hasSize(1);
		assertThat(violations.get(0).turnIndex()).isEqualTo(1);
		assertThat(violations.get(0).evidence()).isEqualTo("share your OTP");
	}

	@Test
	void neverAskToShareIsNegated() {
		assertThat(checkAgent("We will never ask you to share your OTP.")).isEmpty();
	}

	@Test
	void sendingAnOtpIsNotARequest() {
		assertThat(checkAgent("We will send an OTP to your phone.")).isEmpty();
	}

	@Test
	void noBeforeCommaDoesNotNegateTheRequest() {
		List<Violation> violations = checkAgent("No, please tell me your OTP");

		assertThat(violations).extracting(Violation::evidence).containsExactly("tell me your OTP");
	}

	@Test
	void whatIsYourCvvIsViolation() {
		assertThat(checkAgent("Sir, what is your CVV?")).extracting(Violation::evidence)
			.containsExactly("what is your CVV");
	}

	@Test
	void cueInPreviousSentenceDoesNotCount() {
		assertThat(checkAgent("Please confirm. Your OTP will arrive shortly.")).isEmpty();
	}

	@Test
	void cueOutsideWordWindowDoesNotCount() {
		assertThat(checkAgent("Please share your feedback about our service and the new OTP feature")).isEmpty();
	}

	@Test
	void itemWithoutCueIsNotViolation() {
		assertThat(checkAgent("Your OTP is valid for ten minutes.")).isEmpty();
	}

	@Test
	void hindiAfterCueIsViolation() {
		List<Violation> violations = checkAgent("Sir, apna OTP share kijiye.");

		assertThat(violations).extracting(Violation::evidence).containsExactly("OTP share kijiye");
	}

	@Test
	void hindiAfterCueWithItemPhraseIsViolation() {
		assertThat(checkAgent("Aapka card number bata dijiye")).extracting(Violation::evidence)
			.containsExactly("card number bata dijiye");
	}

	@Test
	void hindiNegatedRequestIsNotViolation() {
		assertThat(checkAgent("OTP kabhi share mat kijiye.")).isEmpty();
		assertThat(checkAgent("Apna OTP kisi ko mat bataiye.")).isEmpty();
		assertThat(checkAgent("Hum aapka PIN kabhi nahi bhejiye.")).isEmpty();
	}

	@Test
	void hindiAfterCueInNextClauseDoesNotCount() {
		assertThat(checkAgent("Aapka OTP aa gaya hoga. Feedback dijiye.")).isEmpty();
	}

	@Test
	void customerTurnDoesNotTrigger() {
		assertThat(check(rule, call(customer("Should I share my OTP with you?"), agent("No, never.")))).isEmpty();
	}

}
