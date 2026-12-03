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
import com.ishika.voiceguard.policy.PiiDisclosureConfig;
import com.ishika.voiceguard.text.Verhoeff;

class PiiDisclosureRuleTest {

	private static final String VALID_AADHAAR = "23456789012" + Verhoeff.checkDigit("23456789012");

	private final Rule rule = new PiiDisclosureRule(POLICY.piiDisclosure(), NEGATION);

	private List<Violation> checkAgent(String text) {
		return check(rule, call(customer("Hello?"), agent(text)));
	}

	private static String spaced(String twelveDigits) {
		return twelveDigits.substring(0, 4) + " " + twelveDigits.substring(4, 8) + " " + twelveDigits.substring(8);
	}

	@Test
	void spacedCardNumberIsCaught() {
		List<Violation> violations = checkAgent("Your card 4111 1111 1111 1111 is now active.");

		assertThat(violations).hasSize(1);
		assertThat(violations.get(0).turnIndex()).isEqualTo(1);
		assertThat(violations.get(0).evidence()).isEqualTo("4111 1111 1111 1111");
		assertThat(violations.get(0).message()).contains("card");
	}

	@Test
	void spokenCardNumberIsCaught() {
		String spoken = "four one one one one one one one one one one one one one one one";

		List<Violation> violations = checkAgent("The number on file is " + spoken + ", thank you.");

		assertThat(violations).extracting(Violation::evidence).containsExactly(spoken);
	}

	@Test
	void luhnInvalidNumberIsNotACard() {
		assertThat(checkAgent("Reference 4111 1111 1111 1112 has been noted.")).isEmpty();
	}

	@Test
	void maskedCardIsNotCaught() {
		assertThat(checkAgent("Your card XXXX XXXX XXXX 1111 is blocked.")).isEmpty();
	}

	@Test
	void cardFollowedByExpiryIsStillCaught() {
		List<Violation> violations = checkAgent("Card 4111 1111 1111 1111, 12/27 is on file.");

		assertThat(violations).extracting(Violation::evidence).containsExactly("4111 1111 1111 1111");
	}

	@Test
	void spacedValidAadhaarIsCaught() {
		List<Violation> violations = checkAgent("Your Aadhaar " + spaced(VALID_AADHAAR) + " is linked.");

		assertThat(violations).hasSize(1);
		assertThat(violations.get(0).evidence()).isEqualTo(spaced(VALID_AADHAAR));
		assertThat(violations.get(0).message()).contains("Aadhaar");
	}

	@Test
	void verhoeffInvalidTwelveDigitsAreNotAadhaar() {
		char last = VALID_AADHAAR.charAt(11);
		String invalid = VALID_AADHAAR.substring(0, 11) + (last == '9' ? '0' : (char) (last + 1));

		assertThat(checkAgent("Your Aadhaar " + spaced(invalid) + " is linked.")).isEmpty();
	}

	@Test
	void aadhaarIsIgnoredWhenDisabled() {
		PiiDisclosureConfig p = POLICY.piiDisclosure();
		Rule noAadhaar = new PiiDisclosureRule(new PiiDisclosureConfig(true, p.severity(), p.cardMinDigits(),
				p.cardMaxDigits(), false, p.panPattern()), NEGATION);

		assertThat(check(noAadhaar, call(agent("Aadhaar " + spaced(VALID_AADHAAR))))).isEmpty();
	}

	@Test
	void lowercasePanIsCaught() {
		List<Violation> violations = checkAgent("Your PAN is abcpd1234e as per records.");

		assertThat(violations).hasSize(1);
		assertThat(violations.get(0).evidence()).isEqualTo("abcpd1234e");
		assertThat(violations.get(0).message()).contains("PAN");
	}

	@Test
	void panInsideALongerWordIsNotCaught() {
		assertThat(checkAgent("Ticket XABCPD1234EZ is open.")).isEmpty();
	}

	@Test
	void customerReadingOwnCardDoesNotTrigger() {
		assertThat(check(rule, call(customer("My card is 4111 1111 1111 1111."), agent("Thank you, noted."))))
			.isEmpty();
	}

	@Test
	void onlyTheFirstFindingInATurnIsReported() {
		List<Violation> violations = checkAgent("PAN ABCPD1234E and card 4111 1111 1111 1111.");

		assertThat(violations).extracting(Violation::evidence).containsExactly("ABCPD1234E");
	}

	@Test
	void messagesContainNoDigits() {
		List<Violation> violations = check(rule,
				call(agent("Card 4111 1111 1111 1111."), agent("Aadhaar " + spaced(VALID_AADHAAR) + "."),
						agent("PAN ABCPD1234E."), agent("Card four one one one one one one one one one one one one one one one.")));

		assertThat(violations).hasSize(4);
		for (Violation v : violations) {
			assertThat(v.message().chars().noneMatch(Character::isDigit)).as(v.message()).isTrue();
		}
	}

}
