package com.ishika.voiceguard.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.ishika.voiceguard.engine.AuditEngine;
import com.ishika.voiceguard.io.ParsedLine;
import com.ishika.voiceguard.model.CallReport;

/** The thread count never changes the reports or their order. */
class ParallelEqualsSequentialInvariantTest {

	@Test
	void oneTwoEightAndSixteenThreadsGiveEqualReports() {
		AuditEngine engine = new AuditEngine(RandomCalls.POLICY);
		List<ParsedLine> lines = new RandomCalls(7001L).mixedParsedLines(10_000);

		List<CallReport> sequential = engine.auditAll(lines, 1);

		assertThat(sequential).hasSize(10_000);
		for (int threads : new int[] { 2, 8, 16 }) {
			assertThat(engine.auditAll(lines, threads)).as("%d threads", threads).isEqualTo(sequential);
		}
	}

}
