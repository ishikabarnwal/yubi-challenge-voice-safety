package com.ishika.voiceguard.engine;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.ishika.voiceguard.model.CallReport;
import com.ishika.voiceguard.model.Verdict;
import com.ishika.voiceguard.model.Violation;

/**
 * Totals over a list of reports. Map keys have a fixed order: verdicts in enum order, rule
 * ids in engine order (followed by any other rule id seen, in order of first appearance).
 */
public record AuditSummary(
		@JsonProperty("total_calls") int totalCalls,
		@JsonProperty("verdict_counts") Map<Verdict, Integer> verdictCounts,
		@JsonProperty("violations_by_rule") Map<String, Integer> violationsByRule,
		@JsonProperty("rule_errors") int ruleErrors,
		@JsonProperty("policy_version") String policyVersion) {

	public AuditSummary {
		verdictCounts = Collections.unmodifiableMap(new LinkedHashMap<>(Objects.requireNonNull(verdictCounts)));
		violationsByRule = Collections.unmodifiableMap(new LinkedHashMap<>(Objects.requireNonNull(violationsByRule)));
		Objects.requireNonNull(policyVersion, "policyVersion");
	}

	/**
	 * Builds a summary. Every verdict and every id in {@code ruleIds} is present, with 0 when
	 * nothing was counted. {@code ruleErrors} counts every entry in every report's rule_errors.
	 */
	public static AuditSummary of(List<CallReport> reports, List<String> ruleIds, String policyVersion) {
		Objects.requireNonNull(reports, "reports");
		Objects.requireNonNull(ruleIds, "ruleIds");
		Map<Verdict, Integer> verdicts = new LinkedHashMap<>();
		for (Verdict verdict : Verdict.values()) {
			verdicts.put(verdict, 0);
		}
		Map<String, Integer> byRule = new LinkedHashMap<>();
		for (String id : ruleIds) {
			byRule.put(id, 0);
		}
		int errors = 0;
		for (CallReport report : reports) {
			verdicts.merge(report.verdict(), 1, Integer::sum);
			for (Violation v : report.violations()) {
				byRule.merge(v.ruleId(), 1, Integer::sum);
			}
			errors += report.ruleErrors().size();
		}
		return new AuditSummary(reports.size(), verdicts, byRule, errors, policyVersion);
	}

}
