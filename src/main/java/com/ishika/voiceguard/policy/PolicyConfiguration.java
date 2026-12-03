package com.ishika.voiceguard.policy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Exposes the {@link Policy} as a bean. If {@code voiceguard.policy-path} is set, that file
 * is loaded; otherwise the classpath {@code policy.json} is used.
 */
@Configuration(proxyBeanMethods = false)
public class PolicyConfiguration {

	@Bean
	public Policy policy(@Value("${voiceguard.policy-path:}") String policyPath) {
		PolicyLoader loader = new PolicyLoader();
		if (policyPath == null || policyPath.isBlank()) {
			return loader.loadDefault();
		}
		Path path = Path.of(policyPath);
		try (InputStream in = Files.newInputStream(path)) {
			return loader.load(in);
		}
		catch (IOException ex) {
			throw new PolicyException("could not read policy file " + path.toAbsolutePath(), ex);
		}
	}

}
