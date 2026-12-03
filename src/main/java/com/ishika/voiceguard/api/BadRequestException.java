package com.ishika.voiceguard.api;

/** The request cannot be audited as sent (for example an empty body). Mapped to 400. */
public class BadRequestException extends RuntimeException {

	public BadRequestException(String message) {
		super(message);
	}

}
