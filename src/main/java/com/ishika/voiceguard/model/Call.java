package com.ishika.voiceguard.model;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonProperty;

public record Call(
		@JsonProperty("call_id") String callId,
		@JsonProperty("start_time") OffsetDateTime startTime,
		@JsonProperty("turns") List<Turn> turns) {

	public Call {
		Objects.requireNonNull(callId, "callId");
		Objects.requireNonNull(startTime, "startTime");
		turns = List.copyOf(Objects.requireNonNull(turns, "turns"));
	}

}
