package com.ishika.voiceguard.bench;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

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
	 * verbatim (case-insensitive substring) or as the rules match it. Standard-tier templates
	 * may. Negation cues and the generic request verbs of SENSITIVE_DATA_REQUEST ("tell me",
	 * "dijiye") are grammar, not detection phrases, and never make a rule fire on their own.
	 */
	@Test
	void noParaphraseTemplateContainsAPolicyPhrase() {
		Policy policy = new PolicyLoader().loadDefault();
		List<String> policyPhrases = Stream.of(policy.aiDisclosure().phrases(), policy.recordingDisclosure().phrases(),
				policy.sensitiveDataRequest().items(), policy.prohibitedClaims().phrases(),
				policy.abusiveOrThreatening().phrases(), policy.optOutIgnored().customerPhrases(),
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
			String lower = template.text().toLowerCase(Locale.ROOT);
			Set<String> hits = new TreeSet<>();
			policyPhrases.stream().filter(phrase -> lower.contains(phrase.toLowerCase(Locale.ROOT))).forEach(hits::add);
			matcher.findAll(template.text()).forEach(match -> hits.add(match.phrase()));
			assertThat(hits).as("policy phrases in paraphrase template '%s'", template.text()).isEmpty();
		}
	}

}
