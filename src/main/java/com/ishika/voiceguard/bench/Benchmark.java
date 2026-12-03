package com.ishika.voiceguard.bench;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.ishika.voiceguard.engine.AuditEngine;
import com.ishika.voiceguard.io.ParsedLine;

/**
 * Times {@link AuditEngine#auditOne} over a fixed list of calls for several thread counts.
 * Timing lives only here, in the harness ({@code System.nanoTime} around each call); the
 * reports themselves never carry timing data.
 */
public final class Benchmark {

	private Benchmark() {
	}

	/** Runs one untimed warm-up pass, then one timed pass per thread count. */
	public static Result run(AuditEngine engine, List<ParsedLine> lines, List<Integer> threadCounts) {
		Objects.requireNonNull(engine, "engine");
		Objects.requireNonNull(lines, "lines");
		if (threadCounts.isEmpty()) {
			throw new IllegalArgumentException("threadCounts must not be empty");
		}
		timedPass(engine, lines, threadCounts.stream().mapToInt(Integer::intValue).max().orElse(1));

		List<Run> runs = new ArrayList<>();
		Double baseline = null;
		for (int threads : threadCounts) {
			Pass pass = timedPass(engine, lines, threads);
			if (threads == 1 && baseline == null) {
				baseline = pass.totalSeconds();
			}
			runs.add(new Run(threads, pass, null));
		}
		List<Run> withSpeedup = new ArrayList<>(runs.size());
		for (Run run : runs) {
			Double speedup = (baseline == null) ? null : baseline / run.pass().totalSeconds();
			withSpeedup.add(new Run(run.threads(), run.pass(), speedup));
		}
		return new Result(lines.size(), Environment.current(), withSpeedup);
	}

	private static Pass timedPass(AuditEngine engine, List<ParsedLine> lines, int threads) {
		long[] latencies = new long[lines.size()];
		long violations = 0;
		long start = System.nanoTime();
		if (threads == 1) {
			for (int i = 0; i < lines.size(); i++) {
				long t0 = System.nanoTime();
				violations += engine.auditOne(lines.get(i)).violations().size();
				latencies[i] = System.nanoTime() - t0;
			}
		}
		else {
			try (ExecutorService executor = Executors.newFixedThreadPool(threads)) {
				List<Future<Integer>> futures = new ArrayList<>(lines.size());
				for (int i = 0; i < lines.size(); i++) {
					int index = i;
					futures.add(executor.submit(() -> {
						long t0 = System.nanoTime();
						int found = engine.auditOne(lines.get(index)).violations().size();
						latencies[index] = System.nanoTime() - t0;
						return found;
					}));
				}
				for (Future<Integer> future : futures) {
					violations += future.get();
				}
			}
			catch (InterruptedException ex) {
				Thread.currentThread().interrupt();
				throw new IllegalStateException("benchmark interrupted", ex);
			}
			catch (ExecutionException ex) {
				throw new IllegalStateException("benchmark task failed", ex.getCause());
			}
		}
		double totalSeconds = (System.nanoTime() - start) / 1e9;
		Arrays.sort(latencies);
		return new Pass(totalSeconds, lines.size() / totalSeconds, millis(percentile(latencies, 50)),
				millis(percentile(latencies, 95)), millis(percentile(latencies, 99)),
				millis(latencies.length == 0 ? 0 : latencies[latencies.length - 1]), violations);
	}

	/** Nearest-rank percentile of a sorted array. */
	static long percentile(long[] sorted, int p) {
		if (sorted.length == 0) {
			return 0;
		}
		int rank = (int) Math.ceil(p / 100.0 * sorted.length);
		return sorted[Math.max(0, Math.min(sorted.length - 1, rank - 1))];
	}

	private static double millis(long nanos) {
		return nanos / 1e6;
	}

	/** Timings of one pass. */
	public record Pass(double totalSeconds, double callsPerSecond, double p50Ms, double p95Ms, double p99Ms,
			double maxMs, long violations) {
	}

	/** One thread count; speedup is relative to the 1-thread pass, null if none was run. */
	public record Run(int threads, Pass pass, Double speedup) {

		Map<String, Object> toJson() {
			Map<String, Object> json = new LinkedHashMap<>();
			json.put("threads", this.threads);
			json.put("total_seconds", this.pass.totalSeconds());
			json.put("calls_per_second", this.pass.callsPerSecond());
			json.put("p50_ms", this.pass.p50Ms());
			json.put("p95_ms", this.pass.p95Ms());
			json.put("p99_ms", this.pass.p99Ms());
			json.put("max_ms", this.pass.maxMs());
			json.put("speedup_vs_1_thread", Reports.ratioOrNa(this.speedup));
			json.put("violations_found", this.pass.violations());
			return json;
		}

	}

	/**
	 * Where the benchmark ran. {@code container} describes the container's CPU and memory
	 * limits (from cgroup v2) and what the JVM sees, or is null outside a container.
	 */
	public record Environment(String os, int logicalCores, String javaVersion, long maxHeapMb, String container) {

		static Environment current() {
			return new Environment(
					System.getProperty("os.name") + " " + System.getProperty("os.version") + " ("
							+ System.getProperty("os.arch") + ")",
					Runtime.getRuntime().availableProcessors(),
					System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")",
					Runtime.getRuntime().maxMemory() / (1024 * 1024), containerDescription());
		}

		private static String containerDescription() {
			if (!Files.exists(Path.of("/.dockerenv")) && !Files.exists(Path.of("/run/.containerenv"))) {
				return null;
			}
			String cpu = "unknown";
			String cpuMax = readFirstLine("/sys/fs/cgroup/cpu.max");
			if (cpuMax != null) {
				String[] parts = cpuMax.trim().split("\\s+");
				cpu = "max".equals(parts[0]) || parts.length < 2 ? "none"
						: String.format(Locale.ROOT, "%.2f CPUs", Double.parseDouble(parts[0]) / Double.parseDouble(parts[1]));
			}
			String memory = "unknown";
			String memoryMax = readFirstLine("/sys/fs/cgroup/memory.max");
			if (memoryMax != null) {
				memory = "max".equals(memoryMax.trim()) ? "none" : Long.parseLong(memoryMax.trim()) / (1024 * 1024) + " MB";
			}
			long visible = ((com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean())
				.getTotalMemorySize() / (1024 * 1024);
			return "CPU limit " + cpu + " (" + Runtime.getRuntime().availableProcessors() + " CPUs visible), memory limit "
					+ memory + " (" + visible + " MB visible)";
		}

		private static String readFirstLine(String file) {
			try {
				List<String> lines = Files.readAllLines(Path.of(file));
				return lines.isEmpty() ? null : lines.get(0);
			}
			catch (IOException | RuntimeException ex) {
				return null;
			}
		}

		Map<String, Object> toJson() {
			Map<String, Object> json = new LinkedHashMap<>();
			json.put("os", this.os);
			json.put("logical_cores", this.logicalCores);
			json.put("java_version", this.javaVersion);
			json.put("max_heap_mb", this.maxHeapMb);
			json.put("container", this.container == null ? "none" : this.container);
			return json;
		}

	}

	/** The full benchmark result. */
	public record Result(int calls, Environment environment, List<Run> runs) {

		public Result {
			runs = List.copyOf(runs);
		}

		public Map<String, Object> toJson() {
			Map<String, Object> json = new LinkedHashMap<>();
			json.put("calls", this.calls);
			json.put("environment", this.environment.toJson());
			json.put("runs", this.runs.stream().map(Run::toJson).toList());
			return json;
		}

	}

}
