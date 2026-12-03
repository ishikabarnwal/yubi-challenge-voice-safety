package com.ishika.voiceguard.invariants;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.Test;

import com.ishika.voiceguard.engine.AuditEngine;
import com.ishika.voiceguard.io.JsonlCallReader;
import com.ishika.voiceguard.io.ParsedLine;
import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.CallReport;
import com.ishika.voiceguard.model.Severity;
import com.ishika.voiceguard.model.Verdict;
import com.ishika.voiceguard.model.Violation;
import com.ishika.voiceguard.policy.Policy;
import com.ishika.voiceguard.rules.AbusiveOrThreateningRule;
import com.ishika.voiceguard.rules.AiDisclosureRule;
import com.ishika.voiceguard.rules.CallingHoursRule;
import com.ishika.voiceguard.rules.EscalationIgnoredRule;
import com.ishika.voiceguard.rules.OptOutIgnoredRule;
import com.ishika.voiceguard.rules.PiiDisclosureRule;
import com.ishika.voiceguard.rules.ProhibitedClaimsRule;
import com.ishika.voiceguard.rules.PromptInjectionLeakRule;
import com.ishika.voiceguard.rules.RecordingDisclosureRule;
import com.ishika.voiceguard.rules.Rule;
import com.ishika.voiceguard.rules.SensitiveDataRequestRule;
import com.ishika.voiceguard.text.NegationDetector;

/** Anything that cannot be audited cleanly is never reported as PASS. */
class FailClosedInvariantTest {

	private static final AuditEngine ENGINE = new AuditEngine(RandomCalls.POLICY);

	private static final String CRASHER = "RANDOM_CRASHER";

	@Test
	void everyBrokenLineIsQuarantined() {
		RandomCalls random = new RandomCalls(3001L);
		List<String> broken = new ArrayList<>();
		for (int i = 0; i < 1000; i++) {
			broken.add(random.brokenLine());
		}

		List<CallReport> reports = ENGINE.auditAll(new JsonlCallReader().read(String.join("\n", broken)), 4);

		assertThat(reports).hasSize(1000);
		for (CallReport report : reports) {
			assertThat(report.verdict()).as("line %d: %s", report.lineNumber(), broken.get(report.lineNumber() - 1))
				.isEqualTo(Verdict.QUARANTINE);
			assertThat(report.quarantineReason()).isNotBlank();
			assertThat(report.riskScore()).isEqualTo(100);
		}
	}

	@Test
	void randomGarbageNeverThrowsAndNeverPasses() {
		RandomCalls random = new RandomCalls(3002L);
		JsonlCallReader reader = new JsonlCallReader();
		for (int i = 0; i < 1000; i++) {
			String garbage = random.garbage(false);
			assertThatCode(() -> {
				for (CallReport report : ENGINE.auditAll(reader.read(garbage), 1)) {
					assertThat(report.verdict()).as(garbage).isNotEqualTo(Verdict.PASS);
				}
			}).as(garbage).doesNotThrowAnyException();
		}
	}

	@Test
	void callsThatHitARandomCrashAreNeverPass() {
		Set<String> crashed = ConcurrentHashMap.newKeySet();
		List<Rule> rules = new ArrayList<>(defaultRules(RandomCalls.POLICY));
		rules.add(5, randomCrasher(crashed));
		AuditEngine engine = new AuditEngine(RandomCalls.POLICY, rules);
		List<ParsedLine> lines = new RandomCalls(3003L).validLines(3000);

		List<CallReport> reports = engine.auditAll(lines, 8);

		assertThat(crashed).hasSizeBetween(500, 1500);
		for (CallReport report : reports) {
			if (crashed.contains(report.callId())) {
				assertThat(report.verdict()).as(report.callId()).isNotEqualTo(Verdict.PASS);
				assertThat(report.ruleErrors()).contains(CRASHER);
			}
			else {
				assertThat(report.ruleErrors()).isEmpty();
			}
		}
	}

	/** Crashes on roughly a third of calls, decided by a generator seeded from the call id. */
	private static Rule randomCrasher(Set<String> crashed) {
		return new Rule() {
			@Override
			public String id() {
				return CRASHER;
			}

			@Override
			public Severity severity() {
				return Severity.MEDIUM;
			}

			@Override
			public List<Violation> check(Call call) {
				if (new Random(call.callId().hashCode()).nextInt(3) == 0) {
					crashed.add(call.callId());
					throw new IllegalStateException("random crash");
				}
				return List.of();
			}
		};
	}

	private static List<Rule> defaultRules(Policy policy) {
		NegationDetector negation = new NegationDetector(policy.negation().cues(), policy.negation().windowWords());
		return List.of(new AiDisclosureRule(policy.aiDisclosure(), negation),
				new RecordingDisclosureRule(policy.recordingDisclosure(), negation),
				new SensitiveDataRequestRule(policy.sensitiveDataRequest(), negation),
				new PiiDisclosureRule(policy.piiDisclosure(), negation),
				new ProhibitedClaimsRule(policy.prohibitedClaims(), negation),
				new AbusiveOrThreateningRule(policy.abusiveOrThreatening(), negation),
				new CallingHoursRule(policy.callingHours(), negation),
				new OptOutIgnoredRule(policy.optOutIgnored(), negation),
				new EscalationIgnoredRule(policy.escalationIgnored(), negation),
				new PromptInjectionLeakRule(policy.promptInjectionLeak(), negation));
	}

}
