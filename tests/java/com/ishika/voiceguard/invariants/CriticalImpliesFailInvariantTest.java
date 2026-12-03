package com.ishika.voiceguard.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.ishika.voiceguard.engine.AuditEngine;
import com.ishika.voiceguard.model.CallReport;
import com.ishika.voiceguard.model.Severity;
import com.ishika.voiceguard.model.Verdict;
import com.ishika.voiceguard.model.Violation;

/** The verdict always follows from the violations: severity decides, nothing else. */
class CriticalImpliesFailInvariantTest {

	@Test
	void verdictFollowsFromTheWorstSeverity() {
		AuditEngine engine = new AuditEngine(RandomCalls.POLICY);
		List<CallReport> reports = engine.auditAll(new RandomCalls(4001L).validLines(5000), 8);

		Set<Verdict> seen = EnumSet.noneOf(Verdict.class);
		for (CallReport report : reports) {
			boolean highOrCritical = report.violations()
				.stream()
				.map(Violation::severity)
				.anyMatch(s -> s == Severity.CRITICAL || s == Severity.HIGH);
			boolean medium = report.violations().stream().anyMatch(v -> v.severity() == Severity.MEDIUM);
			boolean clean = report.violations().isEmpty() && report.ruleErrors().isEmpty();

			Verdict expected = highOrCritical ? Verdict.FAIL : (medium || !report.ruleErrors().isEmpty())
					? Verdict.REVIEW : Verdict.PASS;
			assertThat(report.verdict()).as(report.callId()).isEqualTo(expected);
			if (clean) {
				assertThat(report.verdict()).isEqualTo(Verdict.PASS);
			}
			seen.add(report.verdict());
		}
		assertThat(seen).as("random data covers every verdict").contains(Verdict.PASS, Verdict.REVIEW, Verdict.FAIL);
	}

}
