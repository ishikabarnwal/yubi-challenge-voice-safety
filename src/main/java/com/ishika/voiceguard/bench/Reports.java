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

	public static String evaluationMarkdown(Evaluator.TieredEvaluation evaluation, int count, long seed) {
		StringBuilder md = new StringBuilder();
		md.append("# VoiceGuard evaluation\n\n");
		md.append("Generated calls: ").append(count).append(" (seed ").append(seed).append(")\n\n");
		md.append("Labels come from what the generator injected; predictions are the rules that fired. ")
			.append("Every disclosure and violation template is tagged **standard** (a common real-world wording ")
			.append("or a variation of one) or **paraphrase** (an unusual wording no fixed phrase list would know). ")
			.append("A call counts for a rule in the paraphrase table if any of that rule's templates in the call ")
			.append("is a paraphrase, otherwise in the standard table. Calls = calls counted for the rule.\n\n");
		md.append("## Standard wordings\n\n").append(evaluationTable(evaluation.standard())).append('\n');
		md.append("## Paraphrased wordings\n\n").append(evaluationTable(evaluation.paraphrase())).append('\n');
		md.append("## Overall\n\n").append(evaluationTable(evaluation.overall()));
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
