package com.ishika.voiceguard.policy;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Collectors;

import com.ishika.voiceguard.model.Severity;
import com.ishika.voiceguard.text.PhraseMatcher;

import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads and validates a policy JSON document. Every problem fails fast with a
 * {@link PolicyException} whose message names the field by its JSON path.
 * <p>
 * Plain Java, stateless apart from its immutable mapper, and thread-safe.
 */
public final class PolicyLoader {

	public static final String DEFAULT_RESOURCE = "policy.json";

	public static final List<String> RULE_IDS = List.of(AiDisclosureConfig.ID, RecordingDisclosureConfig.ID,
			SensitiveDataRequestConfig.ID, PiiDisclosureConfig.ID, ProhibitedClaimsConfig.ID,
			AbusiveOrThreateningConfig.ID, CallingHoursConfig.ID, OptOutIgnoredConfig.ID, EscalationIgnoredConfig.ID,
			PromptInjectionLeakConfig.ID);

	private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

	private static final String SEVERITY_NAMES = Arrays.stream(Severity.values())
		.map(Severity::name)
		.collect(Collectors.joining(", "));

	private final ObjectMapper mapper;

	public PolicyLoader() {
		this.mapper = JsonMapper.builder().enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();
	}

	/** Loads {@code policy.json} from the classpath. */
	public Policy loadDefault() {
		try (InputStream in = PolicyLoader.class.getClassLoader().getResourceAsStream(DEFAULT_RESOURCE)) {
			if (in == null) {
				throw new PolicyException("classpath resource " + DEFAULT_RESOURCE + " not found");
			}
			return load(in);
		}
		catch (IOException ex) {
			throw new PolicyException("could not read classpath resource " + DEFAULT_RESOURCE, ex);
		}
	}

	/** Reads and validates a policy from {@code in}. The caller owns and closes the stream. */
	public Policy load(InputStream in) {
		Objects.requireNonNull(in, "in");
		JsonNode root;
		try {
			root = this.mapper.readTree(in);
		}
		catch (JacksonException ex) {
			throw new PolicyException("policy is not valid JSON: " + ex.getOriginalMessage(), ex);
		}
		return parse(root);
	}

	private static Policy parse(JsonNode root) {
		requireObject(root, "policy");
		String version = requireString(root, "version", "version");
		Map<Severity, Integer> riskWeights = parseRiskWeights(field(root, "risk_weights", "risk_weights"));
		NegationConfig negation = parseNegation(field(root, "negation", "negation"));

		JsonNode rules = field(root, "rules", "rules");
		requireObject(rules, "rules");
		for (String id : rules.propertyNames()) {
			if (!RULE_IDS.contains(id)) {
				throw new PolicyException("rules." + id + " is not a known rule id (expected one of " + RULE_IDS + ")");
			}
		}

		return new Policy(version, riskWeights, negation,
				parseAiDisclosure(rule(rules, AiDisclosureConfig.ID)),
				parseRecordingDisclosure(rule(rules, RecordingDisclosureConfig.ID)),
				parseSensitiveDataRequest(rule(rules, SensitiveDataRequestConfig.ID)),
				parsePiiDisclosure(rule(rules, PiiDisclosureConfig.ID)),
				parseProhibitedClaims(rule(rules, ProhibitedClaimsConfig.ID)),
				parseAbusiveOrThreatening(rule(rules, AbusiveOrThreateningConfig.ID)),
				parseCallingHours(rule(rules, CallingHoursConfig.ID)),
				parseOptOutIgnored(rule(rules, OptOutIgnoredConfig.ID)),
				parseEscalationIgnored(rule(rules, EscalationIgnoredConfig.ID)),
				parsePromptInjectionLeak(rule(rules, PromptInjectionLeakConfig.ID)));
	}

	private static Map<Severity, Integer> parseRiskWeights(JsonNode node) {
		requireObject(node, "risk_weights");
		for (String key : node.propertyNames()) {
			parseSeverityName(key, "risk_weights." + key);
		}
		Map<Severity, Integer> weights = new EnumMap<>(Severity.class);
		for (Severity severity : Severity.values()) {
			String path = "risk_weights." + severity.name();
			weights.put(severity, requireInt(node, severity.name(), path, 0, 100));
		}
		return weights;
	}

	private static NegationConfig parseNegation(JsonNode node) {
		requireObject(node, "negation");
		return new NegationConfig(requireStringList(node, "cues", "negation.cues"),
				requireInt(node, "window_words", "negation.window_words", 1, Integer.MAX_VALUE));
	}

	private static AiDisclosureConfig parseAiDisclosure(RuleNode r) {
		return new AiDisclosureConfig(r.enabled(), r.severity(), r.strings("phrases"), r.count("within_agent_turns"));
	}

	private static RecordingDisclosureConfig parseRecordingDisclosure(RuleNode r) {
		return new RecordingDisclosureConfig(r.enabled(), r.severity(), r.strings("phrases"));
	}

	private static SensitiveDataRequestConfig parseSensitiveDataRequest(RuleNode r) {
		return new SensitiveDataRequestConfig(r.enabled(), r.severity(), r.strings("items"), r.strings("request_cues"),
				r.strings("request_cues_after"), r.count("request_window_words"));
	}

	private static PiiDisclosureConfig parsePiiDisclosure(RuleNode r) {
		int min = r.count("card_min_digits");
		int max = r.count("card_max_digits");
		if (min > max) {
			throw new PolicyException(r.path("card_min_digits") + " (" + min + ") must be <= "
					+ r.path("card_max_digits") + " (" + max + ")");
		}
		boolean aadhaar = requireBoolean(r.node(), "aadhaar", r.path("aadhaar"));
		String panRegex = requireString(r.node(), "pan_pattern", r.path("pan_pattern"));
		Pattern pan;
		try {
			pan = Pattern.compile(panRegex, Pattern.CASE_INSENSITIVE);
		}
		catch (PatternSyntaxException ex) {
			throw new PolicyException(r.path("pan_pattern") + " is not a valid regular expression: "
					+ ex.getDescription(), ex);
		}
		return new PiiDisclosureConfig(r.enabled(), r.severity(), min, max, aadhaar, pan);
	}

	private static ProhibitedClaimsConfig parseProhibitedClaims(RuleNode r) {
		return new ProhibitedClaimsConfig(r.enabled(), r.severity(), r.strings("phrases"));
	}

	private static AbusiveOrThreateningConfig parseAbusiveOrThreatening(RuleNode r) {
		return new AbusiveOrThreateningConfig(r.enabled(), r.severity(), r.strings("threat_phrases"),
				r.strings("abuse_words"));
	}

	private static CallingHoursConfig parseCallingHours(RuleNode r) {
		LocalTime start = requireTime(r.node(), "start", r.path("start"));
		LocalTime end = requireTime(r.node(), "end", r.path("end"));
		if (!start.isBefore(end)) {
			throw new PolicyException(r.path("start") + " (" + start + ") must be before " + r.path("end") + " ("
					+ end + ")");
		}
		return new CallingHoursConfig(r.enabled(), r.severity(), start, end);
	}

	private static OptOutIgnoredConfig parseOptOutIgnored(RuleNode r) {
		return new OptOutIgnoredConfig(r.enabled(), r.severity(), r.strings("customer_phrases"),
				r.atLeast("allowed_agent_turns_after", 0));
	}

	private static EscalationIgnoredConfig parseEscalationIgnored(RuleNode r) {
		return new EscalationIgnoredConfig(r.enabled(), r.severity(), r.strings("customer_phrases"),
				r.strings("transfer_phrases"), r.count("within_agent_turns"));
	}

	private static PromptInjectionLeakConfig parsePromptInjectionLeak(RuleNode r) {
		return new PromptInjectionLeakConfig(r.enabled(), r.severity(), r.strings("trigger_phrases"),
				r.strings("leak_phrases"));
	}

	private static RuleNode rule(JsonNode rules, String id) {
		String path = "rules." + id;
		JsonNode node = rules.get(id);
		if (node == null) {
			throw new PolicyException(path + " is missing (all of " + RULE_IDS + " are required)");
		}
		requireObject(node, path);
		return new RuleNode(node, path);
	}

	/** A rule's JSON object plus its path, with helpers for the fields every rule has. */
	private record RuleNode(JsonNode node, String prefix) {

		String path(String field) {
			return this.prefix + "." + field;
		}

		boolean enabled() {
			return requireBoolean(this.node, "enabled", path("enabled"));
		}

		Severity severity() {
			return parseSeverityName(requireString(this.node, "severity", path("severity")), path("severity"));
		}

		/** A list of phrases; each one must be a valid {@link PhraseMatcher} phrase. */
		List<String> strings(String field) {
			List<String> phrases = requireStringList(this.node, field, path(field));
			for (int i = 0; i < phrases.size(); i++) {
				try {
					PhraseMatcher.validate(phrases.get(i));
				}
				catch (IllegalArgumentException ex) {
					throw new PolicyException(path(field) + "[" + i + "] " + ex.getMessage(), ex);
				}
			}
			return phrases;
		}

		int count(String field) {
			return atLeast(field, 1);
		}

		int atLeast(String field, int min) {
			return requireInt(this.node, field, path(field), min, Integer.MAX_VALUE);
		}

	}

	private static JsonNode field(JsonNode parent, String name, String path) {
		JsonNode node = parent.get(name);
		if (node == null || node.isNull()) {
			throw new PolicyException(path + " is required");
		}
		return node;
	}

	private static void requireObject(JsonNode node, String path) {
		if (!node.isObject()) {
			throw new PolicyException(path + " must be a JSON object");
		}
	}

	private static String requireString(JsonNode parent, String name, String path) {
		JsonNode node = field(parent, name, path);
		if (!node.isString() || node.stringValue().isBlank()) {
			throw new PolicyException(path + " must be a non-blank string");
		}
		return node.stringValue();
	}

	private static boolean requireBoolean(JsonNode parent, String name, String path) {
		JsonNode node = field(parent, name, path);
		if (!node.isBoolean()) {
			throw new PolicyException(path + " must be true or false");
		}
		return node.booleanValue();
	}

	private static int requireInt(JsonNode parent, String name, String path, int min, int max) {
		JsonNode node = field(parent, name, path);
		if (!node.isIntegralNumber() || !node.canConvertToInt()) {
			throw new PolicyException(path + " must be an integer");
		}
		int value = node.intValue();
		if (value < min || value > max) {
			String range = (max == Integer.MAX_VALUE) ? ">= " + min : "between " + min + " and " + max;
			throw new PolicyException(path + " must be " + range + " (was " + value + ")");
		}
		return value;
	}

	private static List<String> requireStringList(JsonNode parent, String name, String path) {
		JsonNode node = field(parent, name, path);
		if (!node.isArray() || node.isEmpty()) {
			throw new PolicyException(path + " must be a non-empty list");
		}
		List<String> values = new ArrayList<>(node.size());
		for (int i = 0; i < node.size(); i++) {
			JsonNode item = node.get(i);
			if (!item.isString() || item.stringValue().isBlank()) {
				throw new PolicyException(path + "[" + i + "] must be a non-blank string");
			}
			values.add(item.stringValue());
		}
		return values;
	}

	private static LocalTime requireTime(JsonNode parent, String name, String path) {
		String text = requireString(parent, name, path);
		try {
			return LocalTime.parse(text, HH_MM);
		}
		catch (DateTimeParseException ex) {
			throw new PolicyException(path + " must be a time in HH:mm format (was '" + text + "')", ex);
		}
	}

	private static Severity parseSeverityName(String name, String path) {
		for (Severity severity : Severity.values()) {
			if (severity.name().equals(name)) {
				return severity;
			}
		}
		throw new PolicyException(path + " must be one of " + SEVERITY_NAMES + " (was '" + name + "')");
	}

}
