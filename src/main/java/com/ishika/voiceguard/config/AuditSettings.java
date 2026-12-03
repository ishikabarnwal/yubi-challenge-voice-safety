package com.ishika.voiceguard.config;

/**
 * Settings for running audits. {@code threads <= 0} means one thread per available
 * processor; {@code maxLines} is the most non-blank JSONL lines accepted in one request;
 * {@code maxBodyBytes} is the largest raw request body accepted by POST /api/audit.
 */
public record AuditSettings(int threads, int maxLines, int maxBodyBytes) {

	public AuditSettings {
		if (maxLines < 1) {
			throw new IllegalArgumentException("maxLines must be at least 1: " + maxLines);
		}
		if (maxBodyBytes < 1) {
			throw new IllegalArgumentException("maxBodyBytes must be at least 1: " + maxBodyBytes);
		}
	}

}
