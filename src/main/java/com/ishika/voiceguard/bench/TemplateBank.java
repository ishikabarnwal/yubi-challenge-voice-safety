package com.ishika.voiceguard.bench;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The generator's own sentence bank ({@code bench/generator_templates.json}). It is written
 * independently of policy.json: many sentences are paraphrases the policy phrases will not
 * match, so evaluation measures real recall rather than echoing the policy.
 * <p>
 * Disclosure and violation templates are objects {@code {"text": ..., "tier": ...}} where the
 * tier is {@value #STANDARD} (a common real-world wording or a variation of one) or
 * {@value #PARAPHRASE} (an unusual wording no fixed phrase list would know). Other lists are
 * plain strings.
 */
public final class TemplateBank {

	/** The tuning bank: the wordings the policy was built and checked against. */
	public static final String RESOURCE = "bench/generator_templates.json";

	/**
	 * The validation bank: fresh wordings first used as a held-out check, which then guided
	 * the second version of the matching (so it is no longer unseen).
	 */
	public static final String VALIDATION_RESOURCE = "bench/validation_templates.json";

	/** The test bank: written and frozen before the matching was changed, used only to report. */
	public static final String TEST_RESOURCE = "bench/test_templates.json";

	public static final String TUNING = "tuning";

	public static final String VALIDATION = "validation";

	public static final String TEST = "test";

	public static final String STANDARD = "standard";

	public static final String PARAPHRASE = "paraphrase";

	public static final Set<String> TIERS = Set.of(STANDARD, PARAPHRASE);

	private final JsonNode root;

	public TemplateBank(JsonNode root) {
		this.root = Objects.requireNonNull(root, "root");
	}

	public static TemplateBank loadDefault() {
		return load(RESOURCE);
	}

	/** The bank named {@value #TUNING}, {@value #VALIDATION} or {@value #TEST}. */
	public static TemplateBank named(String name) {
		return switch (Objects.requireNonNull(name, "name")) {
			case TUNING -> load(RESOURCE);
			case VALIDATION -> load(VALIDATION_RESOURCE);
			case TEST -> load(TEST_RESOURCE);
			default -> throw new IllegalArgumentException(
					"unknown bank '" + name + "', expected tuning, validation or test");
		};
	}

	/** Loads a bank from a classpath resource. */
	public static TemplateBank load(String resource) {
		try (InputStream in = TemplateBank.class.getClassLoader().getResourceAsStream(resource)) {
			if (in == null) {
				throw new IllegalStateException("classpath resource " + resource + " not found");
			}
			return new TemplateBank(JsonMapper.builder().build().readTree(in));
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	/** The texts at {@code path} (tagged templates contribute their text); fails if missing or empty. */
	public List<String> strings(String... path) {
		return templates(path).stream().map(Template::text).toList();
	}

	/**
	 * The templates at {@code path}, in file order. Plain strings come back with a null tier;
	 * tagged templates must have a known tier.
	 */
	public List<Template> templates(String... path) {
		JsonNode node = this.root;
		for (String key : path) {
			node = node.get(key);
			if (node == null) {
				throw new IllegalStateException("template bank has no " + String.join(".", path));
			}
		}
		List<Template> values = new ArrayList<>();
		collect(node, values);
		if (values.isEmpty()) {
			throw new IllegalStateException("template bank list " + String.join(".", path) + " is empty");
		}
		return List.copyOf(values);
	}

	/** Every sentence under "violations", customer and agent parts included. */
	public List<String> violationTemplates() {
		return strings("violations");
	}

	private static void collect(JsonNode node, List<Template> out) {
		if (node.isString()) {
			out.add(new Template(node.stringValue(), null));
		}
		else if (node.isObject() && node.has("text")) {
			JsonNode text = node.get("text");
			JsonNode tier = node.get("tier");
			if (!text.isString() || tier == null || !tier.isString() || !TIERS.contains(tier.stringValue())) {
				throw new IllegalStateException("template needs a text and a tier of " + TIERS + ": " + node);
			}
			out.add(new Template(text.stringValue(), tier.stringValue()));
		}
		else if (node.isArray() || node.isObject()) {
			for (JsonNode child : node.values()) {
				collect(child, out);
			}
		}
	}

	/** One template; {@code tier} is null for untagged lists. */
	public record Template(String text, String tier) {

		public Template {
			Objects.requireNonNull(text, "text");
		}

	}

}
