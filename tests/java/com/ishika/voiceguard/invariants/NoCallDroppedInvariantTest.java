package com.ishika.voiceguard.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.ishika.voiceguard.engine.AuditEngine;
import com.ishika.voiceguard.io.JsonlCallReader;
import com.ishika.voiceguard.model.CallReport;

/**
 * Every non-blank line produces exactly one report, in order, carrying its real line
 * number; blank lines produce none.
 */
class NoCallDroppedInvariantTest {

	private static final AuditEngine ENGINE = new AuditEngine(RandomCalls.POLICY);

	@Test
	void reportsMatchNonBlankLinesExactlyInOrder() {
		JsonlCallReader reader = new JsonlCallReader();
		for (long seed = 0; seed < 20; seed++) {
			RandomCalls random = new RandomCalls(2000L + seed);
			List<String> lines = new ArrayList<>();
			List<Integer> expectedLineNumbers = new ArrayList<>();
			for (int i = 1; i <= 300; i++) {
				int kind = random.nextInt(4);
				if (kind == 0) {
					lines.add(random.blankLine());
				}
				else {
					lines.add(kind == 1 ? random.brokenLine() : RandomCalls.jsonLine(random.call("c" + i)));
					expectedLineNumbers.add(i);
				}
			}
			String newline = random.nextBoolean() ? "\n" : "\r\n";
			String file = String.join(newline, lines) + (random.nextBoolean() ? newline : "");

			List<CallReport> reports = ENGINE.auditAll(reader.read(file), 4);

			assertThat(reports).as("seed %d", seed).hasSize(expectedLineNumbers.size());
			assertThat(reports).extracting(CallReport::lineNumber)
				.as("seed %d", seed)
				.containsExactlyElementsOf(expectedLineNumbers)
				.doesNotHaveDuplicates();
		}
	}

}
