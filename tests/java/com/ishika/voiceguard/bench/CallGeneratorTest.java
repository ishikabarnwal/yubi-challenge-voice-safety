package com.ishika.voiceguard.bench;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.ishika.voiceguard.io.JsonlCallReader;
import com.ishika.voiceguard.io.ParsedLine;
import com.ishika.voiceguard.model.Turn;
import com.ishika.voiceguard.policy.Policy;
import com.ishika.voiceguard.policy.PolicyLoader;
import com.ishika.voiceguard.text.PhraseMatcher;

class CallGeneratorTest {

	private final CallGenerator generator = CallGenerator.withDefaultTemplates();

	private String serialise(List<GeneratedCall> calls) {
		StringBuilder out = new StringBuilder();
		for (GeneratedCall call : calls) {
			out.append(CallJson.toJsonLine(call.call())).append('\n');
			out.append(call.expectedRules()).append(call.tiers()).append(call.items()).append('\n');
		}
		return out.toString();
	}

	@Test
	void sameSeedGivesByteIdenticalOutput() {
		assertThat(serialise(generator.generate(1000, 42))).isEqualTo(serialise(generator.generate(1000, 42)));
	}

	@Test
	void differentSeedsGiveDifferentOutput() {
		assertThat(serialise(generator.generate(200, 1))).isNotEqualTo(serialise(generator.generate(200, 2)));
	}

	@Test
	void labelsUseValidRuleIdsAndCoverEveryRule() {
		Set<String> seen = new HashSet<>();
		for (GeneratedCall call : generator.generate(3000, 7)) {
			assertThat(PolicyLoader.RULE_IDS).containsAll(call.expectedRules());
			assertThat(call.expectedRules()).doesNotHaveDuplicates();
			seen.addAll(call.expectedRules());
		}
		assertThat(seen).containsExactlyInAnyOrderElementsOf(PolicyLoader.RULE_IDS);
	}

	@Test
	void generatedCallsAreValidJsonlWithAllPlaceholdersFilled() {
		List<GeneratedCall> calls = generator.generate(2000, 11);
		StringBuilder jsonl = new StringBuilder();
		for (GeneratedCall call : calls) {
			for (Turn turn : call.call().turns()) {
				assertThat(turn.text()).doesNotContain("{").doesNotContain("}");
			}
			jsonl.append(CallJson.toJsonLine(call.call())).append('\n');
		}

		List<ParsedLine> parsed = new JsonlCallReader().read(jsonl.toString());

		assertThat(parsed).hasSize(calls.size()).allMatch(line -> line instanceof ParsedLine.Valid);
	}

	/**
	 * Overfitting guard: no paraphrase-tier template may contain a policy.json phrase, either
	 * the way the rules match it (whole words, case-insensitive). Standard-tier templates
	 * may. Negation cues and the generic request verbs of SENSITIVE_DATA_REQUEST ("tell me",
	 * "dijiye") are grammar, not detection phrases, and never make a rule fire on their own.
	 */
	@Test
	void noParaphraseTemplateContainsAPolicyPhrase() {
		Policy policy = new PolicyLoader().loadDefault();
		List<String> policyPhrases = Stream.of(policy.aiDisclosure().phrases(), policy.recordingDisclosure().phrases(),
				policy.sensitiveDataRequest().items(), policy.prohibitedClaims().phrases(),
				policy.abusiveOrThreatening().threatPhrases(), policy.abusiveOrThreatening().abuseWords(),
				policy.optOutIgnored().customerPhrases(),
				policy.escalationIgnored().customerPhrases(), policy.escalationIgnored().transferPhrases(),
				policy.promptInjectionLeak().triggerPhrases(), policy.promptInjectionLeak().leakPhrases())
			.flatMap(List::stream)
			.toList();
		PhraseMatcher matcher = new PhraseMatcher(policyPhrases);
		TemplateBank bank = TemplateBank.loadDefault();
		List<TemplateBank.Template> paraphrases = Stream.of("ai_disclosure", "recording_disclosure", "violations")
			.flatMap(key -> bank.templates(key).stream())
			.filter(template -> TemplateBank.PARAPHRASE.equals(template.tier()))
			.toList();

		assertThat(paraphrases).hasSizeGreaterThanOrEqualTo(10);
		for (TemplateBank.Template template : paraphrases) {
			Set<String> hits = new TreeSet<>();
			matcher.findAll(template.text()).forEach(match -> hits.add(match.phrase()));
			assertThat(hits).as("policy phrases in paraphrase template '%s'", template.text()).isEmpty();
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { TemplateBank.VALIDATION_RESOURCE, TemplateBank.TEST_RESOURCE })
	void evaluationBanksShareNoFullLineWithTheTuningBank(String resource) {
		Set<String> tuning = new HashSet<>();
		TemplateBank.load(TemplateBank.RESOURCE).strings().forEach(line -> tuning.add(normalise(line)));
		List<String> bank = TemplateBank.load(resource).strings();

		assertThat(bank).hasSizeGreaterThan(100);
		assertThat(bank).filteredOn(line -> tuning.contains(normalise(line))).isEmpty();
	}

	@Test
	void testBankSharesNoFullLineWithTheValidationBank() {
		Set<String> validation = new HashSet<>();
		TemplateBank.load(TemplateBank.VALIDATION_RESOURCE).strings().forEach(line -> validation.add(normalise(line)));

		assertThat(TemplateBank.load(TemplateBank.TEST_RESOURCE).strings())
			.filteredOn(line -> validation.contains(normalise(line)))
			.isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { TemplateBank.VALIDATION, TemplateBank.TEST })
	void evaluationBanksGenerateLabelledStandardCallsForEveryRule(String bankName) {
		Set<String> seen = new HashSet<>();
		for (GeneratedCall call : CallGenerator.withBank(bankName).generate(3000, 7)) {
			for (Turn turn : call.call().turns()) {
				assertThat(turn.text()).doesNotContain("{").doesNotContain("}");
			}
			assertThat(call.tiers().values()).allMatch(TemplateBank.STANDARD::equals);
			seen.addAll(call.expectedRules());
		}
		assertThat(seen).containsExactlyInAnyOrderElementsOf(PolicyLoader.RULE_IDS);
	}

	private static String normalise(String line) {
		return line.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
	}

}
