package com.ishika.voiceguard.cli;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CliTest {

	@TempDir
	Path outDir;

	private final ByteArrayOutputStream stdout = new ByteArrayOutputStream();

	private final ByteArrayOutputStream stderr = new ByteArrayOutputStream();

	private int run(String... args) {
		Cli cli = new Cli(outDir, new PrintStream(stdout, true, StandardCharsets.UTF_8),
				new PrintStream(stderr, true, StandardCharsets.UTF_8));
		return cli.run(args);
	}

	private static long nonBlankSampleLines() throws IOException {
		try (InputStream in = CliTest.class.getClassLoader().getResourceAsStream(Cli.SAMPLE_RESOURCE)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().filter(l -> !l.isBlank()).count();
		}
	}

	@Test
	void auditSampleReturnsZeroAndWritesOneReportPerLine() throws IOException {
		assertThat(run("audit", "--sample")).isZero();

		List<String> reports = Files.readAllLines(outDir.resolve("reports.jsonl"), StandardCharsets.UTF_8);
		assertThat(reports).hasSize((int) nonBlankSampleLines());
		assertThat(reports).allMatch(line -> line.startsWith("{\"line_number\":"));
		assertThat(outDir.resolve("summary.json")).exists();
		assertThat(stdout.toString(StandardCharsets.UTF_8)).contains("total_calls");
	}

	@Test
	void auditOfAFileWritesToTheGivenOutPath() throws IOException {
		Path input = outDir.resolve("in.jsonl");
		Files.writeString(input, "{\"call_id\":\"a\",\"start_time\":\"2026-01-01T10:00:00Z\",\"turns\":[{\"speaker\":\"agent\",\"text\":\"Hi\"}]}\nnot json\n");
		Path reports = outDir.resolve("custom/reports.jsonl");

		assertThat(run("audit", "--in", input.toString(), "--out", reports.toString(), "--threads", "2")).isZero();

		assertThat(Files.readAllLines(reports)).hasSize(2);
	}

	@Test
	void unknownCommandReturnsTwoWithUsage() {
		assertThat(run("explode")).isEqualTo(Cli.USAGE);
		assertThat(stderr.toString(StandardCharsets.UTF_8)).contains("Usage:");
	}

	@Test
	void badArgumentsReturnTwo() {
		assertThat(run("generate", "--seed", "1")).isEqualTo(Cli.USAGE);
		assertThat(run("generate", "--count", "ten", "--seed", "1")).isEqualTo(Cli.USAGE);
		assertThat(run("audit")).isEqualTo(Cli.USAGE);
		assertThat(run("audit", "--sample", "--in", "x.jsonl")).isEqualTo(Cli.USAGE);
		assertThat(run("benchmark", "--count", "5", "--seed", "1", "--bogus", "1")).isEqualTo(Cli.USAGE);
	}

	@Test
	void missingInputFileReturnsOne() {
		assertThat(run("audit", "--in", outDir.resolve("missing.jsonl").toString())).isEqualTo(Cli.FAILED);
	}

	@Test
	void generateWritesCallsAndLabels() throws IOException {
		assertThat(run("generate", "--count", "50", "--seed", "3")).isZero();

		assertThat(Files.readAllLines(outDir.resolve("generated.jsonl"))).hasSize(50);
		assertThat(Files.readAllLines(outDir.resolve("labels.jsonl"))).hasSize(50)
			.allMatch(line -> line.contains("\"rules\":"));
	}

	@Test
	void evaluateAndBenchmarkWriteTheirReports() {
		assertThat(run("evaluate", "--count", "300", "--seed", "5")).isZero();
		assertThat(run("benchmark", "--count", "300", "--seed", "5", "--threads-list", "1,2")).isZero();

		assertThat(outDir.resolve("evaluation.json")).exists();
		assertThat(outDir.resolve("evaluation.md")).content().contains("Micro total");
		assertThat(outDir.resolve("benchmark.json")).exists();
		assertThat(outDir.resolve("benchmark.md")).content().contains("| 1 |").contains("| 2 |");
	}

	@Test
	void generateAcceptsEveryBankAndRejectsUnknownBanks() throws IOException {
		assertThat(run("generate", "--count", "20", "--seed", "3", "--bank", "validation")).isZero();
		assertThat(run("generate", "--count", "20", "--seed", "3", "--bank", "test")).isZero();
		assertThat(Files.readAllLines(outDir.resolve("generated.jsonl"))).hasSize(20);
		assertThat(run("generate", "--count", "20", "--seed", "3", "--bank", "other")).isEqualTo(Cli.USAGE);
	}

}
