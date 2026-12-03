package com.ishika.voiceguard.invariants;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.ishika.voiceguard.engine.AuditEngine;
import com.ishika.voiceguard.io.ParsedLine;
import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.CallReport;
import com.ishika.voiceguard.model.Violation;
import com.ishika.voiceguard.policy.PolicyLoader;

/** Every violation points to a real turn and quotes exactly turn.text().substring(start, end). */
class EvidenceIntegrityInvariantTest {

	@Test
	void evidenceIsAlwaysAnExactSubstringOfARealTurn() {
		AuditEngine engine = new AuditEngine(RandomCalls.POLICY);
		List<ParsedLine> lines = new RandomCalls(5001L).validLines(5000);
		List<CallReport> reports = engine.auditAll(lines, 8);

		Set<String> rulesSeen = new HashSet<>();
		for (int i = 0; i < lines.size(); i++) {
			Call call = ((ParsedLine.Valid) lines.get(i)).call();
			for (Violation v : reports.get(i).violations()) {
				assertThat(v.turnIndex()).as("%s %s", call.callId(), v).isBetween(0, call.turns().size() - 1);
				String text = call.turns().get(v.turnIndex()).text();
				assertThat(v.start()).as("%s %s", call.callId(), v).isBetween(0, text.length());
				assertThat(v.end()).as("%s %s", call.callId(), v).isBetween(v.start(), text.length());
				assertThat(v.evidence()).as("%s %s", call.callId(), v).isEqualTo(text.substring(v.start(), v.end()));
				rulesSeen.add(v.ruleId());
			}
		}
		assertThat(rulesSeen).as("random data triggers every rule").containsAll(PolicyLoader.RULE_IDS);
	}

}
