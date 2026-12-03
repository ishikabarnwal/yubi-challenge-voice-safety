package com.ishika.voiceguard.api;

import com.fasterxml.jackson.annotation.JsonProperty;

/** Error body returned by every failing endpoint. Never contains a stack trace. */
public record ApiError(@JsonProperty("error") String error, @JsonProperty("status") int status) {
}
