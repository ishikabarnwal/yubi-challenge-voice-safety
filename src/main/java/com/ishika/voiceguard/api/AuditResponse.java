package com.ishika.voiceguard.api;

import java.util.List;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.ishika.voiceguard.engine.AuditSummary;
import com.ishika.voiceguard.model.CallReport;

/** Response of the audit endpoints: the summary plus one report per non-blank input line. */
public record AuditResponse(
		@JsonProperty("summary") AuditSummary summary,
		@JsonProperty("reports") List<CallReport> reports) {

	public AuditResponse {
		Objects.requireNonNull(summary, "summary");
		reports = List.copyOf(Objects.requireNonNull(reports, "reports"));
	}

}
