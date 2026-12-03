package com.ishika.voiceguard.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.ishika.voiceguard.engine.AuditEngine;
import com.ishika.voiceguard.io.JsonlCallReader;
import com.ishika.voiceguard.io.ParsedLine;
import com.ishika.voiceguard.model.CallReport;

/** The same input always produces byte-identical JSON, whatever the run or thread count. */
class DeterminismInvariantTest {

	private static byte[] auditToJson(String file, int threads) {
		AuditEngine engine = new AuditEngine(RandomCalls.POLICY);
		List<ParsedLine> parsed = new JsonlCallReader().read(file);
		List<CallReport> reports = engine.auditAll(parsed, threads);
		Map<String, Object> output = new LinkedHashMap<>();
		output.put("summary", engine.summarize(reports));
		output.put("reports", reports);
		return RandomCalls.MAPPER.writeValueAsBytes(output);
	}

	@Test
	void sameLinesAuditedTwiceAndWithOneOrEightThreadsGiveIdenticalBytes() {
		String file = String.join("\n", new RandomCalls(1001L).mixedJsonLines(2000));

		byte[] first = auditToJson(file, 1);
		byte[] second = auditToJson(file, 1);
		byte[] parallel = auditToJson(file, 8);

		assertThat(first).hasSizeGreaterThan(100_000);
		assertThat(second).isEqualTo(first);
		assertThat(parallel).isEqualTo(first);
	}

}
