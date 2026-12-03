package com.ishika.voiceguard.io;

import java.util.Objects;

import com.ishika.voiceguard.model.Call;

/**
 * Result of parsing one non-blank JSONL line: either a valid call or a quarantined entry.
 */
public sealed interface ParsedLine permits ParsedLine.Valid, ParsedLine.Quarantined {

	int lineNumber();

	record Valid(int lineNumber, Call call) implements ParsedLine {

		public Valid {
			Objects.requireNonNull(call, "call");
		}

	}

	record Quarantined(int lineNumber, String callId, String reason) implements ParsedLine {

		public Quarantined {
			Objects.requireNonNull(callId, "callId");
			Objects.requireNonNull(reason, "reason");
		}

	}

}
