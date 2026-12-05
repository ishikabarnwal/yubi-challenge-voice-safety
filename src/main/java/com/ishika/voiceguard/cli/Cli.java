package com.ishika.voiceguard.cli;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.ishika.voiceguard.bench.Benchmark;
import com.ishika.voiceguard.bench.CallGenerator;
import com.ishika.voiceguard.bench.CallJson;
import com.ishika.voiceguard.bench.ErrorAnalysis;
import com.ishika.voiceguard.bench.Evaluator;
import com.ishika.voiceguard.bench.GeneratedCall;
import com.ishika.voiceguard.bench.Reports;
import com.ishika.voiceguard.bench.TemplateBank;
import com.ishika.voiceguard.engine.AuditEngine;
import com.ishika.voiceguard.engine.AuditSummary;
import com.ishika.voiceguard.io.JsonlCallReader;
import com.ishika.voiceguard.io.ParsedLine;
import com.ishika.voiceguard.model.CallReport;
import com.ishika.voiceguard.model.Violation;
import com.ishika.voiceguard.policy.Policy;
import com.ishika.voiceguard.policy.PolicyLoader;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Command-line entry point that runs without Spring: audit, generate, evaluate, analyze,
 * benchmark and demo. {@link #run(String...)} returns the exit code (0 ok, 1 runtime failure,
 * 2 usage error) and never calls {@code System.exit}.
 */
public final class Cli {

	public static final Set<String> COMMANDS = Set.of("audit", "generate", "evaluate", "analyze", "benchmark", "demo");

	public static final int OK = 0;

	public static final int FAILED = 1;

	public static final int USAGE = 2;

	static final String SAMPLE_RESOURCE = "samples/sample_calls.jsonl";

	private static final String USAGE_TEXT = """
			Usage: java -jar voiceguard.jar <command> [options]
			       (no command starts the web server on port 8080)

			Commands:
			  audit     --in <file> | --sample  [--out out/reports.jsonl] [--threads N] [--policy <path>]
			  generate  --count N --seed S [--bank tuning|validation|test] [--out out/generated.jsonl]
			  evaluate  --count N --seed S   (tuning, validation and test banks, N calls each)
			  analyze   --count N --seed S [--top 5]   (top false positives/negatives per rule; dev seeds only)
			  benchmark --count N --seed S [--threads-list 1,2,4,8]
			  demo      audit --sample, evaluate 5000 calls, benchmark 20000 calls
			""";

	private static final ObjectMapper COMPACT = JsonMapper.builder().build();

	private static final ObjectMapper PRETTY = JsonMapper.builder().enable(SerializationFeature.INDENT_OUTPUT).build();

	private final Path outDir;

	private final PrintStream out;

	private final PrintStream err;

	public Cli(Path outDir, PrintStream out, PrintStream err) {
		this.outDir = Objects.requireNonNull(outDir, "outDir");
		this.out = Objects.requireNonNull(out, "out");
		this.err = Objects.requireNonNull(err, "err");
	}

	/** True if {@code args} start with one of the CLI commands. */
	public static boolean isCommand(String[] args) {
		return args.length > 0 && COMMANDS.contains(args[0]);
	}

	public int run(String... args) {
		if (!isCommand(args)) {
			return usage(args.length == 0 ? "no command given" : "unknown command: " + args[0]);
		}
		Options options;
		try {
			options = Options.parse(args, 1);
		}
		catch (IllegalArgumentException ex) {
			return usage(ex.getMessage());
		}
		try {
			return switch (args[0]) {
				case "audit" -> audit(options);
				case "generate" -> generate(options);
				case "evaluate" -> evaluate(options);
				case "analyze" -> analyze(options);
				case "benchmark" -> benchmark(options);
				default -> demo(options);
			};
		}
		catch (IllegalArgumentException ex) {
			return usage(ex.getMessage());
		}
		catch (Exception ex) {
			this.err.println("error: " + ex.getMessage());
			return FAILED;
		}
	}

	// ---- commands ------------------------------------------------------------------

	private int audit(Options options) throws IOException {
		options.allowOnly("--in", "--sample", "--out", "--threads", "--policy");
		boolean sample = options.flag("--sample");
		String in = options.get("--in");
		if (sample == (in != null)) {
			throw new IllegalArgumentException("audit needs exactly one of --in <file> or --sample");
		}
		Policy policy = loadPolicy(options.get("--policy"));
		int threads = options.intValue("--threads", 0, Integer.MIN_VALUE);
		Path reportsPath = options.path("--out", this.outDir.resolve("reports.jsonl"));

		List<ParsedLine> lines;
		if (sample) {
			try (InputStream stream = Cli.class.getClassLoader().getResourceAsStream(SAMPLE_RESOURCE)) {
				if (stream == null) {
					throw new IOException("classpath resource " + SAMPLE_RESOURCE + " not found");
				}
				lines = new JsonlCallReader().read(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
			}
		}
		else {
			try (BufferedReader reader = Files.newBufferedReader(Path.of(in), StandardCharsets.UTF_8)) {
				lines = new JsonlCallReader().read(reader);
			}
		}
		AuditEngine engine = new AuditEngine(policy);
		List<CallReport> reports = engine.auditAll(lines, threads);
		AuditSummary summary = engine.summarize(reports);

		List<String> jsonLines = new ArrayList<>(reports.size());
		for (CallReport report : reports) {
			jsonLines.add(COMPACT.writeValueAsString(report));
		}
		writeLines(reportsPath, jsonLines);
		Path summaryPath = this.outDir.resolve("summary.json");
		writeText(summaryPath, PRETTY.writeValueAsString(summary) + "\n");

		this.out.println("== audit: " + (sample ? "built-in sample" : in) + " ==");
		this.out.println(PRETTY.writeValueAsString(summary));
		this.out.println("Reports: " + reportsPath + "  Summary: " + summaryPath);
		return OK;
	}

	private int generate(Options options) throws IOException {
		options.allowOnly("--count", "--seed", "--bank", "--out");
		int count = options.intValue("--count", null, 1);
		long seed = options.longValue("--seed");
		String bank = options.get("--bank") == null ? TemplateBank.TUNING : options.get("--bank");
		Path callsPath = options.path("--out", this.outDir.resolve("generated.jsonl"));
		Path labelsPath = this.outDir.resolve("labels.jsonl");

		List<GeneratedCall> calls = CallGenerator.withBank(bank).generate(count, seed);
		List<String> callLines = new ArrayList<>(calls.size());
		List<String> labelLines = new ArrayList<>(calls.size());
		for (GeneratedCall generated : calls) {
			callLines.add(CallJson.toJsonLine(generated.call()));
			Map<String, Object> label = new LinkedHashMap<>();
			label.put("call_id", generated.call().callId());
			label.put("rules", generated.expectedRules());
			label.put("tiers", generated.tiers());
			labelLines.add(COMPACT.writeValueAsString(label));
		}
		writeLines(callsPath, callLines);
		writeLines(labelsPath, labelLines);
		this.out.println("Generated " + count + " calls (" + bank + " bank, seed " + seed + "): " + callsPath + "  Labels: " + labelsPath);
		return OK;
	}

	private int evaluate(Options options) throws IOException {
		options.allowOnly("--count", "--seed");
		int count = options.intValue("--count", null, 1);
		long seed = options.longValue("--seed");

		AuditEngine engine = new AuditEngine(new PolicyLoader().loadDefault());
		List<GeneratedCall> tuningCalls = CallGenerator.withBank(TemplateBank.TUNING).generate(count, seed);
		Evaluator.TieredEvaluation tuning = evaluateCalls(engine, tuningCalls);
		Evaluator.Evaluation validation = evaluateCalls(engine,
				CallGenerator.withBank(TemplateBank.VALIDATION).generate(count, seed)).overall();
		Evaluator.Evaluation test = evaluateCalls(engine,
				CallGenerator.withBank(TemplateBank.TEST).generate(count, seed)).overall();

		Map<String, Object> json = new LinkedHashMap<>();
		json.put("calls_per_bank", count);
		json.put("seed", seed);
		json.put("tuning_set", tuning.standard().toJson());
		json.put("test_set", test.toJson());
		json.put("validation_set", validation.toJson());
		json.put("paraphrase_stress_test", tuning.paraphrase().toJson());
		String markdown = Reports.evaluationMarkdown(test, validation, tuning.standard(), tuning.paraphrase(), count,
				seed);
		writeText(this.outDir.resolve("evaluation.json"), PRETTY.writeValueAsString(json) + "\n");
		writeText(this.outDir.resolve("evaluation.md"), markdown);
		this.out.println(markdown);
		return OK;
	}

	/** Audits generated calls and evaluates them by wording tier. */
	private static Evaluator.TieredEvaluation evaluateCalls(AuditEngine engine, List<GeneratedCall> calls) {
		List<CallReport> reports = engine.auditAll(toParsedLines(calls), 0);
		Map<String, Set<String>> expected = new HashMap<>();
		Map<String, GeneratedCall> byId = new HashMap<>();
		for (GeneratedCall generated : calls) {
			expected.put(generated.call().callId(), new LinkedHashSet<>(generated.expectedRules()));
			byId.put(generated.call().callId(), generated);
		}
		Map<String, Set<String>> predicted = new HashMap<>();
		for (CallReport report : reports) {
			Set<String> fired = new LinkedHashSet<>();
			for (Violation violation : report.violations()) {
				fired.add(violation.ruleId());
			}
			predicted.put(report.callId(), fired);
		}
		return Evaluator.evaluateByTier(engine.ruleIds(), expected, predicted,
				(callId, ruleId) -> byId.get(callId).tier(ruleId));
	}

	private int analyze(Options options) {
		options.allowOnly("--count", "--seed", "--top");
		int count = options.intValue("--count", null, 1);
		long seed = options.longValue("--seed");
		int top = options.intValue("--top", 5, 1);

		Policy policy = new PolicyLoader().loadDefault();
		List<GeneratedCall> calls = CallGenerator.withDefaultTemplates().generate(count, seed);
		AuditEngine engine = new AuditEngine(policy);
		List<CallReport> reports = engine.auditAll(toParsedLines(calls), 0);
		this.out.println("== error analysis: " + count + " calls, seed " + seed + ", top " + top + " ==");
		this.out.print(new ErrorAnalysis(policy).report(engine.ruleIds(), calls, reports, top));
		return OK;
	}

	private int benchmark(Options options) throws IOException {
		options.allowOnly("--count", "--seed", "--threads-list");
		int count = options.intValue("--count", null, 1);
		long seed = options.longValue("--seed");
		List<Integer> threadCounts = options.intList("--threads-list", List.of(1, 2, 4, 8));

		List<ParsedLine> lines = toParsedLines(CallGenerator.withDefaultTemplates().generate(count, seed));
		AuditEngine engine = new AuditEngine(new PolicyLoader().loadDefault());
		Benchmark.Result result = Benchmark.run(engine, lines, threadCounts);

		String markdown = Reports.benchmarkMarkdown(result, seed);
		writeText(this.outDir.resolve("benchmark.json"), PRETTY.writeValueAsString(result.toJson()) + "\n");
		writeText(this.outDir.resolve("benchmark.md"), markdown);
		this.out.println(markdown);
		return OK;
	}

	private int demo(Options options) {
		options.allowOnly();
		int code = run("audit", "--sample");
		code = Math.max(code, run("evaluate", "--count", "5000", "--seed", "2026"));
		code = Math.max(code, run("benchmark", "--count", "20000", "--seed", "7", "--threads-list", "1,4"));
		this.out.println(code == OK ? "Demo finished. Results are in " + this.outDir : "Demo finished with errors.");
		return code;
	}

	// ---- helpers -------------------------------------------------------------------

	private static List<ParsedLine> toParsedLines(List<GeneratedCall> calls) {
		List<ParsedLine> lines = new ArrayList<>(calls.size());
		for (int i = 0; i < calls.size(); i++) {
			lines.add(new ParsedLine.Valid(i + 1, calls.get(i).call()));
		}
		return lines;
	}

	private static Policy loadPolicy(String path) throws IOException {
		PolicyLoader loader = new PolicyLoader();
		if (path == null) {
			return loader.loadDefault();
		}
		try (InputStream in = Files.newInputStream(Path.of(path))) {
			return loader.load(in);
		}
	}

	private static void writeLines(Path path, List<String> lines) throws IOException {
		StringBuilder text = new StringBuilder();
		for (String line : lines) {
			text.append(line).append('\n');
		}
		writeText(path, text.toString());
	}

	private static void writeText(Path path, String text) throws IOException {
		Path parent = path.toAbsolutePath().getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
			writer.write(text);
		}
	}

	private int usage(String problem) {
		this.err.println("error: " + problem);
		this.err.print(USAGE_TEXT);
		return USAGE;
	}

	/** Parsed {@code --key value} options and {@code --flag} switches. */
	private static final class Options {

		private static final Set<String> FLAGS = Set.of("--sample");

		private final Map<String, String> values = new HashMap<>();

		private final Set<String> flags = new LinkedHashSet<>();

		static Options parse(String[] args, int from) {
			Options options = new Options();
			for (int i = from; i < args.length; i++) {
				String arg = args[i];
				if (!arg.startsWith("--")) {
					throw new IllegalArgumentException("unexpected argument: " + arg);
				}
				if (FLAGS.contains(arg)) {
					options.flags.add(arg);
				}
				else if (i + 1 < args.length) {
					if (options.values.put(arg, args[++i]) != null) {
						throw new IllegalArgumentException("option given twice: " + arg);
					}
				}
				else {
					throw new IllegalArgumentException("option " + arg + " needs a value");
				}
			}
			return options;
		}

		void allowOnly(String... allowed) {
			Set<String> known = Set.of(allowed);
			for (String key : this.values.keySet()) {
				if (!known.contains(key)) {
					throw new IllegalArgumentException("unknown option: " + key);
				}
			}
			for (String flag : this.flags) {
				if (!known.contains(flag)) {
					throw new IllegalArgumentException("unknown option: " + flag);
				}
			}
		}

		boolean flag(String name) {
			return this.flags.contains(name);
		}

		String get(String name) {
			return this.values.get(name);
		}

		Path path(String name, Path fallback) {
			String value = this.values.get(name);
			return value == null ? fallback : Path.of(value);
		}

		int intValue(String name, Integer fallback, int min) {
			String value = this.values.get(name);
			if (value == null) {
				if (fallback == null) {
					throw new IllegalArgumentException("missing required option " + name);
				}
				return fallback;
			}
			try {
				int parsed = Integer.parseInt(value);
				if (parsed < min) {
					throw new IllegalArgumentException(name + " must be >= " + min);
				}
				return parsed;
			}
			catch (NumberFormatException ex) {
				throw new IllegalArgumentException(name + " must be an integer: " + value);
			}
		}

		long longValue(String name) {
			String value = this.values.get(name);
			if (value == null) {
				throw new IllegalArgumentException("missing required option " + name);
			}
			try {
				return Long.parseLong(value);
			}
			catch (NumberFormatException ex) {
				throw new IllegalArgumentException(name + " must be an integer: " + value);
			}
		}

		List<Integer> intList(String name, List<Integer> fallback) {
			String value = this.values.get(name);
			if (value == null) {
				return fallback;
			}
			List<Integer> list = new ArrayList<>();
			for (String part : value.split(",")) {
				try {
					int parsed = Integer.parseInt(part.trim());
					if (parsed < 1) {
						throw new IllegalArgumentException(name + " values must be >= 1");
					}
					list.add(parsed);
				}
				catch (NumberFormatException ex) {
					throw new IllegalArgumentException(name + " must be a comma-separated list of integers: " + value);
				}
			}
			return list;
		}

	}

}
