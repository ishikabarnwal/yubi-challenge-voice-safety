package com.ishika.voiceguard.bench;

import java.util.Locale;

/**
 * Markdown and JSON formatting for evaluation and benchmark results. Markdown always uses
 * "\n" line endings so files are identical on every platform.
 */
public final class Reports {

	public static final String NA = "n/a";

	private Reports() {
	}

	/** A ratio rounded to 4 decimals, or "n/a" when undefined. */
	static Object ratioOrNa(Double value) {
		return value == null ? NA : Math.round(value * 10_000) / 10_000.0;
	}

	private static String ratio(Double value) {
		return value == null ? NA : String.format(Locale.ROOT, "%.3f", value);
	}

	public static String evaluationMarkdown(Evaluator.Evaluation test, Evaluator.Evaluation validation,
			Evaluator.Evaluation tuning, Evaluator.Evaluation paraphrase, int count, long seed) {
		StringBuilder md = new StringBuilder();
		md.append("# VoiceGuard evaluation\n\n");
		md.append("Generated calls: ").append(count).append(" per bank (seed ").append(seed).append(")\n\n");
		md.append("Labels come from what the generator injected; predictions are the rules that fired. ")
			.append("A call counts for a rule in the paraphrase table if any of that rule's templates in the call ")
			.append("is a paraphrase. Calls = calls counted for the rule.\n\n");
		md.append("## Test set (headline result)\n\n");
		md.append("Wordings from test_templates.json, written and frozen before the matching was last changed ")
			.append("and never used to change it: the best estimate of accuracy on unseen, common wordings.\n\n");
		md.append(evaluationTable(test)).append('\n');
		md.append("## Validation set\n\n");
		md.append("Wordings from validation_templates.json. They were unseen at first, then used to find gaps ")
			.append("and improve the matching, so this table is optimistic.\n\n");
		md.append(evaluationTable(validation)).append('\n');
		md.append("## Tuning set (wordings used to build the policy)\n\n");
		md.append("Standard-tier wordings from generator_templates.json, the bank the policy was tuned on: ")
			.append("this measures coverage of known wordings, not generalisation.\n\n");
		md.append(evaluationTable(tuning)).append('\n');
		md.append("## Paraphrase stress test\n\n");
		md.append("Deliberately unusual wordings from the tuning bank that no policy phrase contains: ")
			.append("this shows how a fixed phrase list fails when the wording is unexpected.\n\n");
		md.append(evaluationTable(paraphrase));
		return md.toString();
	}

	/** One markdown table: a row per rule plus the micro total. */
	public static String evaluationTable(Evaluator.Evaluation evaluation) {
		StringBuilder md = new StringBuilder();
		md.append("| Rule | TP | FP | FN | Precision | Recall | F1 | Calls |\n");
		md.append("|---|---:|---:|---:|---:|---:|---:|---:|\n");
		for (Evaluator.RuleMetrics m : evaluation.rules()) {
			row(md, m.ruleId(), m, String.valueOf(m.calls()));
		}
		row(md, "**Micro total**", evaluation.micro(), "-");
		return md.toString();
	}

	private static void row(StringBuilder md, String name, Evaluator.RuleMetrics m, String calls) {
		md.append("| ").append(name).append(" | ").append(m.truePositives()).append(" | ").append(m.falsePositives())
			.append(" | ").append(m.falseNegatives()).append(" | ").append(ratio(m.precision())).append(" | ")
			.append(ratio(m.recall())).append(" | ").append(ratio(m.f1())).append(" | ").append(calls).append(" |\n");
	}

	public static String benchmarkMarkdown(Benchmark.Result result, long seed) {
		StringBuilder md = new StringBuilder();
		md.append("# VoiceGuard benchmark\n\n");
		md.append("Calls: ").append(result.calls()).append(" (generated, seed ").append(seed)
			.append("), one untimed warm-up pass before the timed passes.\n\n");
		Benchmark.Environment env = result.environment();
		md.append("Environment: ").append(env.os()).append(", ").append(env.logicalCores())
			.append(" logical cores, Java ").append(env.javaVersion()).append(", max heap ").append(env.maxHeapMb())
			.append(" MB");
		if (env.container() != null) {
			md.append(", container: ").append(env.container());
		}
		md.append("\n\n");
		md.append("| Threads | Total (s) | Calls/s | p50 (ms) | p95 (ms) | p99 (ms) | Max (ms) | Speedup vs 1 thread |\n");
		md.append("|---:|---:|---:|---:|---:|---:|---:|---:|\n");
		for (Benchmark.Run run : result.runs()) {
			Benchmark.Pass p = run.pass();
			md.append(String.format(Locale.ROOT, "| %d | %.3f | %,.0f | %.3f | %.3f | %.3f | %.3f | %s |\n",
					run.threads(), p.totalSeconds(), p.callsPerSecond(), p.p50Ms(), p.p95Ms(), p.p99Ms(), p.maxMs(),
					run.speedup() == null ? NA : String.format(Locale.ROOT, "%.2fx", run.speedup())));
		}
		md.append("\nLatency is measured per call around AuditEngine.auditOne; with several threads it ")
			.append("includes time spent waiting for a CPU.\n");
		return md.toString();
	}

}
