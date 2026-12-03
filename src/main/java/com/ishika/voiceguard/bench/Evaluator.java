package com.ishika.voiceguard.bench;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;

/**
 * Compares expected rule ids (labels) with predicted rule ids (rules that fired) per call
 * and computes per-rule and micro-averaged precision, recall and F1.
 * <p>
 * A value is {@code null} ("n/a") when it is undefined: precision with no predictions,
 * recall with no positives, F1 with neither. Nothing ever divides by zero.
 */
public final class Evaluator {

	private Evaluator() {
	}

	/**
	 * @param ruleIds rule ids to report, in output order
	 * @param expected call id to the rule ids that should fire; defines the set of calls
	 * @param predicted call id to the rule ids that did fire; missing means none
	 */
	public static Evaluation evaluate(List<String> ruleIds, Map<String, Set<String>> expected,
			Map<String, Set<String>> predicted) {
		return evaluate(ruleIds, expected, predicted, (callId, ruleId) -> true);
	}

	/**
	 * As {@link #evaluate(List, Map, Map)}, counting only the (call, rule) cells that
	 * {@code include} accepts.
	 */
	public static Evaluation evaluate(List<String> ruleIds, Map<String, Set<String>> expected,
			Map<String, Set<String>> predicted, BiPredicate<String, String> include) {
		Objects.requireNonNull(ruleIds, "ruleIds");
		Objects.requireNonNull(expected, "expected");
		Objects.requireNonNull(predicted, "predicted");
		Objects.requireNonNull(include, "include");
		List<RuleMetrics> rules = new ArrayList<>(ruleIds.size());
		int callsTotal = 0;
		int tpTotal = 0;
		int fpTotal = 0;
		int fnTotal = 0;
		for (String ruleId : ruleIds) {
			int calls = 0;
			int tp = 0;
			int fp = 0;
			int fn = 0;
			for (Map.Entry<String, Set<String>> entry : expected.entrySet()) {
				if (!include.test(entry.getKey(), ruleId)) {
					continue;
				}
				calls++;
				boolean shouldFire = entry.getValue().contains(ruleId);
				boolean fired = predicted.getOrDefault(entry.getKey(), Set.of()).contains(ruleId);
				if (shouldFire && fired) {
					tp++;
				}
				else if (fired) {
					fp++;
				}
				else if (shouldFire) {
					fn++;
				}
			}
			rules.add(new RuleMetrics(ruleId, tp, fp, fn, calls));
			callsTotal += calls;
			tpTotal += tp;
			fpTotal += fp;
			fnTotal += fn;
		}
		return new Evaluation(expected.size(), rules, new RuleMetrics("MICRO", tpTotal, fpTotal, fnTotal, callsTotal));
	}

	/**
	 * Evaluates three ways: only the cells whose wording tier is standard, only those that
	 * are paraphrase, and all of them. {@code tier} gives the tier of a (call id, rule id).
	 */
	public static TieredEvaluation evaluateByTier(List<String> ruleIds, Map<String, Set<String>> expected,
			Map<String, Set<String>> predicted, BiFunction<String, String, String> tier) {
		Objects.requireNonNull(tier, "tier");
		return new TieredEvaluation(
				evaluate(ruleIds, expected, predicted,
						(callId, ruleId) -> TemplateBank.STANDARD.equals(tier.apply(callId, ruleId))),
				evaluate(ruleIds, expected, predicted,
						(callId, ruleId) -> TemplateBank.PARAPHRASE.equals(tier.apply(callId, ruleId))),
				evaluate(ruleIds, expected, predicted));
	}

	/**
	 * Metrics for one rule; ratios are null when undefined. {@code calls} is the number of
	 * calls counted for this rule (for the micro total: the number of cells).
	 */
	public record RuleMetrics(String ruleId, int truePositives, int falsePositives, int falseNegatives, int calls) {

		public Double precision() {
			int predictions = this.truePositives + this.falsePositives;
			return predictions == 0 ? null : (double) this.truePositives / predictions;
		}

		public Double recall() {
			int positives = this.truePositives + this.falseNegatives;
			return positives == 0 ? null : (double) this.truePositives / positives;
		}

		/** 2TP / (2TP + FP + FN): equals the harmonic mean of P and R, and is n/a only when all are zero. */
		public Double f1() {
			int denominator = 2 * this.truePositives + this.falsePositives + this.falseNegatives;
			return denominator == 0 ? null : (2.0 * this.truePositives) / denominator;
		}

		Map<String, Object> toJson() {
			Map<String, Object> json = new LinkedHashMap<>();
			json.put("rule_id", this.ruleId);
			json.put("calls", this.calls);
			json.put("tp", this.truePositives);
			json.put("fp", this.falsePositives);
			json.put("fn", this.falseNegatives);
			json.put("precision", Reports.ratioOrNa(precision()));
			json.put("recall", Reports.ratioOrNa(recall()));
			json.put("f1", Reports.ratioOrNa(f1()));
			return json;
		}

	}

	/** The full evaluation: number of calls, one entry per rule, and the micro totals. */
	public record Evaluation(int calls, List<RuleMetrics> rules, RuleMetrics micro) {

		public Evaluation {
			rules = List.copyOf(rules);
		}

		public Map<String, Object> toJson() {
			Map<String, Object> json = new LinkedHashMap<>();
			json.put("calls", this.calls);
			json.put("rules", this.rules.stream().map(RuleMetrics::toJson).toList());
			json.put("micro", this.micro.toJson());
			return json;
		}

	}

	/** Standard-only, paraphrase-only and overall evaluations of the same calls. */
	public record TieredEvaluation(Evaluation standard, Evaluation paraphrase, Evaluation overall) {

		public Map<String, Object> toJson() {
			Map<String, Object> json = new LinkedHashMap<>();
			json.put("standard", this.standard.toJson());
			json.put("paraphrase", this.paraphrase.toJson());
			json.put("overall", this.overall.toJson());
			return json;
		}

	}

}
