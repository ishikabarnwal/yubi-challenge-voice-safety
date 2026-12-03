package com.ishika.voiceguard.model;

import java.util.Objects;

public record Turn(Speaker speaker, String text) {

	public Turn {
		Objects.requireNonNull(speaker, "speaker");
		Objects.requireNonNull(text, "text");
	}

}
