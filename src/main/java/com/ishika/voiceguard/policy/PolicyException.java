package com.ishika.voiceguard.policy;

/**
 * Thrown when a policy cannot be read or fails validation. The message names the
 * offending field using its JSON path, for example {@code rules.CALLING_HOURS.start}.
 */
public class PolicyException extends RuntimeException {

	public PolicyException(String message) {
		super(message);
	}

	public PolicyException(String message, Throwable cause) {
		super(message, cause);
	}

}
