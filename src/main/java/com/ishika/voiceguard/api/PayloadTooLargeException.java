package com.ishika.voiceguard.api;

/** The request has more lines than {@code voiceguard.max-lines}. Mapped to 413. */
public class PayloadTooLargeException extends RuntimeException {

	public PayloadTooLargeException(String message) {
		super(message);
	}

}
