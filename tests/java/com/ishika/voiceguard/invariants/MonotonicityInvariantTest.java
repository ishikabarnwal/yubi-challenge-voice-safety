package com.ishika.voiceguard.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.ishika.voiceguard.engine.AuditEngine;
import com.ishika.voiceguard.io.ParsedLine;
import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.CallReport;
import com.ishika.voiceguard.model.Speaker;
import com.ishika.voiceguard.model.Turn;
import com.ishika.voiceguard.model.Verdict;

/**
 * Adding a violating agent turn at the end of a call can only make the result worse: no
 * earlier violation disappears, the verdict and risk score never go down.
 */
class MonotonicityInvariantTest {

	private static final List<String> VIOLATING_TURNS = List.of("Please share your OTP.",
			"This plan has guaranteed returns.", "The police will come to your house.", "Apna PIN bataiye.");

	private static int rank(Verdict verdict) {
		return switch (verdict) {
			case PASS -> 0;
			case REVIEW -> 1;
			case FAIL -> 2;
			case QUARANTINE -> throw new IllegalArgumentException("valid calls are never quarantined");
		};
	}

	private static Set<String> violationKeys(CallReport report) {
		return report.violations()
			.stream()
			.map(v -> v.ruleId() + "@" + v.turnIndex() + ":" + v.start())
			.collect(Collectors.toSet());
	}

	@Test
	void appendingAViolatingAgentTurnNeverImprovesTheResult() {
		AuditEngine engine = new AuditEngine(RandomCalls.POLICY);
		RandomCalls random = new RandomCalls(6001L);
		List<ParsedLine> before = random.validLines(2000);
		List<ParsedLine> after = new ArrayList<>(before.size());
		for (ParsedLine line : before) {
			Call call = ((ParsedLine.Valid) line).call();
			List<Turn> turns = new ArrayList<>(call.turns());
			turns.add(new Turn(Speaker.AGENT, random.pick(VIOLATING_TURNS)));
			after.add(new ParsedLine.Valid(line.lineNumber(), new Call(call.callId(), call.startTime(), turns)));
		}

		List<CallReport> reportsBefore = engine.auditAll(before, 8);
		List<CallReport> reportsAfter = engine.auditAll(after, 8);

		for (int i = 0; i < before.size(); i++) {
			CallReport b = reportsBefore.get(i);
			CallReport a = reportsAfter.get(i);
			assertThat(violationKeys(a)).as(b.callId()).containsAll(violationKeys(b));
			assertThat(rank(a.verdict())).as(b.callId()).isGreaterThanOrEqualTo(rank(b.verdict()));
			assertThat(a.riskScore()).as(b.callId()).isGreaterThanOrEqualTo(b.riskScore());
			if (b.verdict() == Verdict.FAIL) {
				assertThat(a.verdict()).as(b.callId()).isNotEqualTo(Verdict.PASS);
			}
		}
	}

}
