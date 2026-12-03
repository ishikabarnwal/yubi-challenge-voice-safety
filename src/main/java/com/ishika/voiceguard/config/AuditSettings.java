package com.ishika.voiceguard.config;

/**
 * Settings for running audits. {@code threads <= 0} means one thread per available
 * processor; {@code maxLines} is the most non-blank JSONL lines accepted in one request.
 */
public record AuditSettings(int threads, int maxLines) {

	public AuditSettings {
		if (maxLines < 1) {
			throw new IllegalArgumentException("maxLines must be at least 1: " + maxLines);
		}
	}

}
