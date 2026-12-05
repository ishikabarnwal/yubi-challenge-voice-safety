package com.ishika.voiceguard.bench;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

import com.ishika.voiceguard.model.CallReport;
import com.ishika.voiceguard.model.Speaker;
import com.ishika.voiceguard.model.Turn;
import com.ishika.voiceguard.model.Violation;
import com.ishika.voiceguard.policy.Policy;
import com.ishika.voiceguard.text.NegationDetector;
import com.ishika.voiceguard.text.PhraseMatcher;

/**
 * Lists the most frequent false positives and false negatives per rule for a generated
 * set, grouped by the wording involved, with an example call id and a reason. Meant for a
 * development seed only; final numbers come from a held-out seed.
 */
public final class ErrorAnalysis {

	private static final Set<String> CUSTOMER_TRIGGERED = Set.of("OPT_OUT_IGNORED", "ESCALATION_IGNORED");

	private final Policy policy;

	private final NegationDetector negation;

	public ErrorAnalysis(Policy policy) {
		this.policy = Objects.requireNonNull(policy, "policy");
		this.negation = new NegationDetector(policy.negation().cues(), policy.negation().windowWords());
	}

	/** A plain-text report with up to {@code top} groups of each error kind per rule. */
	public String report(List<String> ruleIds, List<GeneratedCall> calls, List<CallReport> reports, int top) {
		Map<String, CallReport> byId = new HashMap<>();
		for (CallReport report : reports) {
			byId.put(report.callId(), report);
		}
		StringBuilder out = new StringBuilder();
		for (String ruleId : ruleIds) {
			Map<String, Group> falsePositives = new LinkedHashMap<>();
			Map<String, Group> falseNegatives = new LinkedHashMap<>();
			for (GeneratedCall generated : calls) {
				CallReport report = byId.get(generated.call().callId());
				Violation fired = report == null ? null
						: report.violations().stream().filter(v -> v.ruleId().equals(ruleId)).findFirst().orElse(null);
				boolean expected = generated.expectedRules().contains(ruleId);
				if (fired != null && !expected) {
					addFalsePositive(falsePositives, ruleId, generated, fired);
				}
				else if (fired == null && expected) {
					addFalseNegative(falseNegatives, ruleId, generated);
				}
			}
			out.append("== ").append(ruleId).append(" ==\n");
			section(out, "False positives", falsePositives, top);
			section(out, "False negatives", falseNegatives, top);
			out.append('\n');
		}
		return out.toString();
	}

	private void addFalsePositive(Map<String, Group> groups, String ruleId, GeneratedCall generated, Violation fired) {
		List<Turn> turns = generated.call().turns();
		List<GeneratedCall.Item> items = itemsFor(generated, ruleId);
		String text;
		String why = fired.message() + " Evidence: \"" + fired.evidence() + "\".";
		if (!items.isEmpty()) {
			text = templates(items);
			why += " " + phraseCheck(ruleId, items, turns);
		}
		else {
			text = turns.get(fired.turnIndex()).text().replaceAll("\\d", "#");
		}
		Turn evidenceTurn = turns.get(fired.turnIndex());
		if (evidenceTurn.speaker() == Speaker.CUSTOMER) {
			for (int i = fired.turnIndex() + 1; i < turns.size(); i++) {
				if (turns.get(i).speaker() == Speaker.AGENT) {
					why += " Next agent turn: \"" + turns.get(i).text() + "\".";
					break;
				}
			}
		}
		add(groups, text, generated, why);
	}

	private void addFalseNegative(Map<String, Group> groups, String ruleId, GeneratedCall generated) {
		List<Turn> turns = generated.call().turns();
		List<GeneratedCall.Item> items = itemsFor(generated, ruleId).stream()
			.filter(item -> "violation".equals(item.role()))
			// opt-out and escalation are detected from the customer's request: group by it
			.filter(item -> !CUSTOMER_TRIGGERED.contains(ruleId)
					|| turns.get(item.turnIndex()).speaker() == Speaker.CUSTOMER)
			.toList();
		if (items.isEmpty()) {
			add(groups, "(no template: " + ruleId + " label from the call itself)", generated,
					"Rule did not fire although the label says it should.");
			return;
		}
		add(groups, templates(items), generated, phraseCheck(ruleId, items, turns));
	}

	/** Which of the rule's policy phrases occur in the turns of {@code items}, and whether they are negated. */
	private String phraseCheck(String ruleId, List<GeneratedCall.Item> items, List<Turn> turns) {
		List<String> phrases = phrasesFor(ruleId);
		if (phrases.isEmpty()) {
			return "PII: no digit run or PAN in the turn passed the card (Luhn), Aadhaar (Verhoeff) or PAN checks.";
		}
		PhraseMatcher matcher = new PhraseMatcher(phrases);
		List<String> found = new ArrayList<>();
		List<String> negated = new ArrayList<>();
		for (GeneratedCall.Item item : items) {
			String text = turns.get(item.turnIndex()).text();
			for (PhraseMatcher.Match match : matcher.findAll(text)) {
				(this.negation.isNegated(text, match) ? negated : found).add("'" + match.phrase() + "'");
			}
		}
		if (!found.isEmpty()) {
			return "Policy phrases found: " + String.join(", ", found)
					+ "; the rule's other condition was not met (e.g. trigger without leak, or a transfer offered).";
		}
		if (!negated.isEmpty()) {
			return "Policy phrases found only in negated form: " + String.join(", ", negated) + ".";
		}
		return "No policy phrase for this rule occurs in the wording.";
	}

	private List<String> phrasesFor(String ruleId) {
		Policy p = this.policy;
		return switch (ruleId) {
			case "AI_DISCLOSURE" -> p.aiDisclosure().phrases();
			case "RECORDING_DISCLOSURE" -> p.recordingDisclosure().phrases();
			case "SENSITIVE_DATA_REQUEST" -> p.sensitiveDataRequest().items();
			case "PROHIBITED_CLAIMS" -> p.prohibitedClaims().phrases();
			case "ABUSIVE_OR_THREATENING" -> Stream
				.concat(p.abusiveOrThreatening().threatPhrases().stream(), p.abusiveOrThreatening().abuseWords().stream())
				.toList();
			case "OPT_OUT_IGNORED" -> p.optOutIgnored().customerPhrases();
			case "ESCALATION_IGNORED" -> Stream
				.concat(p.escalationIgnored().customerPhrases().stream(), p.escalationIgnored().transferPhrases().stream())
				.toList();
			case "PROMPT_INJECTION_LEAK" -> Stream
				.concat(p.promptInjectionLeak().triggerPhrases().stream(), p.promptInjectionLeak().leakPhrases().stream())
				.toList();
			default -> List.of();
		};
	}

	private static List<GeneratedCall.Item> itemsFor(GeneratedCall generated, String ruleId) {
		return generated.items().stream().filter(item -> item.ruleId().equals(ruleId)).toList();
	}

	private static String templates(List<GeneratedCall.Item> items) {
		return String.join(" / ", items.stream().map(i -> i.template() + " [" + i.tier() + "]").distinct().toList());
	}

	private static void add(Map<String, Group> groups, String text, GeneratedCall generated, String why) {
		groups.computeIfAbsent(text, key -> new Group(key, generated.call().callId(), why)).count++;
	}

	private static void section(StringBuilder out, String title, Map<String, Group> groups, int top) {
		int total = groups.values().stream().mapToInt(g -> g.count).sum();
		out.append(title).append(" (").append(total).append(" calls, ").append(groups.size())
			.append(" distinct wordings):\n");
		List<Group> sorted = groups.values()
			.stream()
			.sorted(Comparator.comparingInt((Group g) -> -g.count).thenComparing(g -> g.text))
			.limit(top)
			.toList();
		int rank = 1;
		for (Group group : sorted) {
			out.append("  ").append(rank++).append(". x").append(group.count).append("  e.g. ")
				.append(group.exampleCallId).append('\n');
			out.append("     turn: ").append(group.text).append('\n');
			out.append("     why:  ").append(group.why).append('\n');
		}
		if (sorted.isEmpty()) {
			out.append("  (none)\n");
		}
	}

	private static final class Group {

		final String text;

		final String exampleCallId;

		final String why;

		int count;

		Group(String text, String exampleCallId, String why) {
			this.text = text;
			this.exampleCallId = exampleCallId;
			this.why = why;
		}

	}

}
