package com.ishika.voiceguard.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.ishika.voiceguard.engine.AuditEngine;
import com.ishika.voiceguard.policy.Policy;

/**
 * Exposes the {@link AuditEngine} and the audit settings as beans: the thread count
 * ({@code voiceguard.threads}, default 0 = one thread per processor) and the request line
 * limit ({@code voiceguard.max-lines}, default 200000) and the raw body limit
 * ({@code voiceguard.max-body-bytes}, default 50MB).
 */
@Configuration(proxyBeanMethods = false)
public class AuditConfiguration {

	@Bean
	public AuditEngine auditEngine(Policy policy) {
		return new AuditEngine(policy);
	}

	@Bean
	public AuditSettings auditSettings(@Value("${voiceguard.threads:0}") int threads,
			@Value("${voiceguard.max-lines:200000}") int maxLines,
			@Value("${voiceguard.max-body-bytes:52428800}") int maxBodyBytes) {
		return new AuditSettings(threads, maxLines, maxBodyBytes);
	}

}
