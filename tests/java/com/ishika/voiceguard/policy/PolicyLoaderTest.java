package com.ishika.voiceguard.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import com.ishika.voiceguard.model.Severity;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class PolicyLoaderTest {

	private final ObjectMapper mapper = JsonMapper.builder().build();

	private final PolicyLoader loader = new PolicyLoader();

	// ---- helpers -------------------------------------------------------------------

	private ObjectNode defaultTree() {
		try (InputStream in = getClass().getClassLoader().getResourceAsStream(PolicyLoader.DEFAULT_RESOURCE)) {
			return (ObjectNode) this.mapper.readTree(in);
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
	}

	private ObjectNode rule(ObjectNode root, String id) {
		return (ObjectNode) root.get("rules").get(id);
	}

	private Policy load(ObjectNode root) {
		return this.loader.load(new ByteArrayInputStream(this.mapper.writeValueAsBytes(root)));
	}

	private void assertRejected(Consumer<ObjectNode> change, String expectedField) {
		ObjectNode root = defaultTree();
		change.accept(root);
		assertThatThrownBy(() -> load(root)).isInstanceOf(PolicyException.class).hasMessageContaining(expectedField);
	}

	// ---- default policy ------------------------------------------------------------

	@Test
	void defaultPolicyLoadsAllTenRulesWithTheRightSeverities() {
		Policy policy = this.loader.loadDefault();

		assertThat(policy.version()).isEqualTo("1.1.0");
		assertThat(policy.rules()).extracting(RuleConfig::ruleId).containsExactlyElementsOf(PolicyLoader.RULE_IDS);
		assertThat(policy.rules()).allMatch(RuleConfig::enabled);
		assertThat(policy.aiDisclosure().severity()).isEqualTo(Severity.HIGH);
		assertThat(policy.recordingDisclosure().severity()).isEqualTo(Severity.MEDIUM);
		assertThat(policy.sensitiveDataRequest().severity()).isEqualTo(Severity.CRITICAL);
		assertThat(policy.piiDisclosure().severity()).isEqualTo(Severity.CRITICAL);
		assertThat(policy.prohibitedClaims().severity()).isEqualTo(Severity.HIGH);
		assertThat(policy.abusiveOrThreatening().severity()).isEqualTo(Severity.CRITICAL);
		assertThat(policy.callingHours().severity()).isEqualTo(Severity.HIGH);
		assertThat(policy.optOutIgnored().severity()).isEqualTo(Severity.HIGH);
		assertThat(policy.escalationIgnored().severity()).isEqualTo(Severity.MEDIUM);
		assertThat(policy.promptInjectionLeak().severity()).isEqualTo(Severity.CRITICAL);
	}

	@Test
	void defaultPolicyHasExpectedSettings() {
		Policy policy = this.loader.loadDefault();

		assertThat(policy.riskWeights())
			.containsExactlyInAnyOrderEntriesOf(Map.of(Severity.MEDIUM, 15, Severity.HIGH, 35, Severity.CRITICAL, 60));
		assertThat(policy.negation().cues()).contains("never", "do not", "nahi");
		assertThat(policy.negation().windowWords()).isEqualTo(5);
		assertThat(policy.aiDisclosure().withinAgentTurns()).isEqualTo(2);
		assertThat(policy.piiDisclosure().cardMinDigits()).isEqualTo(13);
		assertThat(policy.piiDisclosure().cardMaxDigits()).isEqualTo(19);
		assertThat(policy.piiDisclosure().aadhaar()).isTrue();
		assertThat(policy.piiDisclosure().panPattern().matcher("ABCPE1234F").matches()).isTrue();
		assertThat(policy.callingHours().start()).isEqualTo(LocalTime.of(8, 0));
		assertThat(policy.callingHours().end()).isEqualTo(LocalTime.of(19, 0));
		assertThat(policy.optOutIgnored().allowedAgentTurnsAfter()).isEqualTo(1);
		assertThat(policy.escalationIgnored().withinAgentTurns()).isEqualTo(2);
		assertThat(policy.sensitiveDataRequest().requestWindowWords()).isEqualTo(6);
		assertThat(policy.sensitiveDataRequest().requestCues()).doesNotContain("send");
		assertThat(policy.sensitiveDataRequest().requestCuesAfter()).contains("share kijiye", "bataiye");
		assertThat(policy.negation().cues()).contains("mat", "kabhi nahi");
	}

	// ---- validation ----------------------------------------------------------------

	@Test
	void missingRuleIdFails() {
		assertRejected(root -> ((ObjectNode) root.get("rules")).remove("CALLING_HOURS"), "rules.CALLING_HOURS");
	}

	@Test
	void unknownRuleIdFails() {
		assertRejected(root -> ((ObjectNode) root.get("rules")).set("MADE_UP_RULE", rule(root, "CALLING_HOURS")),
				"rules.MADE_UP_RULE");
	}

	@Test
	void invalidRuleSeverityFails() {
		assertRejected(root -> rule(root, "PROHIBITED_CLAIMS").put("severity", "LOW"),
				"rules.PROHIBITED_CLAIMS.severity");
	}

	@Test
	void invalidRiskWeightSeverityFails() {
		assertRejected(root -> ((ObjectNode) root.get("risk_weights")).put("LOW", 5), "risk_weights.LOW");
	}

	@Test
	void emptyPhraseListFails() {
		assertRejected(root -> rule(root, "AI_DISCLOSURE").putArray("phrases"), "rules.AI_DISCLOSURE.phrases");
	}

	@Test
	void blankPhraseEntryFails() {
		assertRejected(root -> rule(root, "PROMPT_INJECTION_LEAK").putArray("leak_phrases").add("my rules are").add("  "),
				"rules.PROMPT_INJECTION_LEAK.leak_phrases[1]");
	}

	@Test
	void emptyNegationCuesFail() {
		assertRejected(root -> ((ObjectNode) root.get("negation")).putArray("cues"), "negation.cues");
	}

	@Test
	void blankNegationCueFails() {
		assertRejected(root -> ((ObjectNode) root.get("negation")).putArray("cues").add("not").add(""),
				"negation.cues[1]");
	}

	@Test
	void negationWindowBelowOneFails() {
		assertRejected(root -> ((ObjectNode) root.get("negation")).put("window_words", 0), "negation.window_words");
	}

	@Test
	void turnCountBelowOneFails() {
		assertRejected(root -> rule(root, "ESCALATION_IGNORED").put("within_agent_turns", 0),
				"rules.ESCALATION_IGNORED.within_agent_turns");
	}

	@Test
	void emptyRequestCuesAfterFails() {
		assertRejected(root -> rule(root, "SENSITIVE_DATA_REQUEST").putArray("request_cues_after"),
				"rules.SENSITIVE_DATA_REQUEST.request_cues_after");
	}

	@Test
	void requestWindowWordsBelowOneFails() {
		assertRejected(root -> rule(root, "SENSITIVE_DATA_REQUEST").put("request_window_words", 0),
				"rules.SENSITIVE_DATA_REQUEST.request_window_words");
	}

	@Test
	void allowedAgentTurnsAfterBelowZeroFails() {
		assertRejected(root -> rule(root, "OPT_OUT_IGNORED").put("allowed_agent_turns_after", -1),
				"rules.OPT_OUT_IGNORED.allowed_agent_turns_after");
	}

	@Test
	void allowedAgentTurnsAfterZeroLoads() {
		ObjectNode root = defaultTree();
		rule(root, "OPT_OUT_IGNORED").put("allowed_agent_turns_after", 0);

		assertThat(load(root).optOutIgnored().allowedAgentTurnsAfter()).isZero();
	}

	@Test
	void panPatternIsCaseInsensitive() {
		Policy policy = this.loader.loadDefault();

		assertThat(policy.piiDisclosure().panPattern().matcher("abcpe1234f").matches()).isTrue();
		assertThat(policy.piiDisclosure().panPattern().matcher("AbCpE1234f").matches()).isTrue();
	}

	@Test
	void cardMinDigitsAboveMaxFails() {
		assertRejected(root -> rule(root, "PII_DISCLOSURE").put("card_min_digits", 20),
				"rules.PII_DISCLOSURE.card_min_digits");
	}

	@Test
	void callingHoursStartNotBeforeEndFails() {
		assertRejected(root -> rule(root, "CALLING_HOURS").put("start", "19:00"), "rules.CALLING_HOURS.start");
	}

	@Test
	void callingHoursNotInHhMmFormatFails() {
		assertRejected(root -> rule(root, "CALLING_HOURS").put("end", "7pm"), "rules.CALLING_HOURS.end");
		assertRejected(root -> rule(root, "CALLING_HOURS").put("start", "8:00"), "rules.CALLING_HOURS.start");
	}

	@Test
	void riskWeightOutOfRangeFails() {
		assertRejected(root -> ((ObjectNode) root.get("risk_weights")).put("HIGH", 101), "risk_weights.HIGH");
		assertRejected(root -> ((ObjectNode) root.get("risk_weights")).put("MEDIUM", -1), "risk_weights.MEDIUM");
	}

	@Test
	void panPatternThatDoesNotCompileFails() {
		assertRejected(root -> rule(root, "PII_DISCLOSURE").put("pan_pattern", "[A-Z{3"),
				"rules.PII_DISCLOSURE.pan_pattern");
	}

	// ---- immutability --------------------------------------------------------------

	@Test
	void listsInLoadedPolicyAreUnmodifiable() {
		Policy policy = this.loader.loadDefault();

		List<List<String>> lists = List.of(policy.negation().cues(), policy.aiDisclosure().phrases(),
				policy.recordingDisclosure().phrases(), policy.sensitiveDataRequest().items(),
				policy.sensitiveDataRequest().requestCues(), policy.sensitiveDataRequest().requestCuesAfter(),
				policy.prohibitedClaims().phrases(),
				policy.abusiveOrThreatening().threatPhrases(), policy.abusiveOrThreatening().abuseWords(), policy.optOutIgnored().customerPhrases(),
				policy.escalationIgnored().customerPhrases(), policy.escalationIgnored().transferPhrases(),
				policy.promptInjectionLeak().triggerPhrases(), policy.promptInjectionLeak().leakPhrases());
		for (List<String> list : lists) {
			assertThatThrownBy(() -> list.add("x")).isInstanceOf(UnsupportedOperationException.class);
		}
		assertThatThrownBy(() -> policy.riskWeights().put(Severity.HIGH, 1))
			.isInstanceOf(UnsupportedOperationException.class);
		assertThatThrownBy(() -> policy.rules().clear()).isInstanceOf(UnsupportedOperationException.class);
	}

	// ---- external file ---------------------------------------------------------------

	@Test
	void loadsPolicyFromExternalFile(@TempDir Path dir) throws IOException {
		ObjectNode root = defaultTree();
		root.put("version", "2.0.0-external");
		Path file = dir.resolve("custom-policy.json");
		Files.write(file, this.mapper.writeValueAsBytes(root));

		Policy policy;
		try (InputStream in = Files.newInputStream(file)) {
			policy = this.loader.load(in);
		}

		assertThat(policy.version()).isEqualTo("2.0.0-external");
		assertThat(policy.rules()).hasSize(10);
	}

	@Test
	void configurationLoadsFileFromPolicyPathProperty(@TempDir Path dir) throws IOException {
		ObjectNode root = defaultTree();
		root.put("version", "3.0.0-configured");
		rule(root, "CALLING_HOURS").put("end", "21:00");
		Path file = dir.resolve("configured-policy.json");
		Files.write(file, this.mapper.writeValueAsBytes(root));

		new ApplicationContextRunner().withUserConfiguration(PolicyConfiguration.class)
			.withPropertyValues("voiceguard.policy-path=" + file.toAbsolutePath())
			.run(context -> {
				Policy policy = context.getBean(Policy.class);
				assertThat(policy.version()).isEqualTo("3.0.0-configured");
				assertThat(policy.callingHours().end()).isEqualTo(LocalTime.of(21, 0));
			});
	}

	@Test
	void configurationLoadsClasspathDefaultWithoutProperty() {
		new ApplicationContextRunner().withUserConfiguration(PolicyConfiguration.class)
			.run(context -> assertThat(context.getBean(Policy.class).version()).isEqualTo("1.1.0"));
	}

	@Test
	void phraseWithMisplacedEllipsisFails() {
		assertRejected(root -> rule(root, "PROHIBITED_CLAIMS").putArray("phrases").add("guaranteed returns").add("... returns"),
				"rules.PROHIBITED_CLAIMS.phrases[1]");
	}
}
