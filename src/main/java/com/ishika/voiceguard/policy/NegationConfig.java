package com.ishika.voiceguard.policy;

import java.util.List;
import java.util.Objects;

public record NegationConfig(List<String> cues, int windowWords) {

	public NegationConfig {
		cues = List.copyOf(Objects.requireNonNull(cues, "cues"));
	}

}
