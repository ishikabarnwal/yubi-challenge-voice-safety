package com.ishika.voiceguard.engine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.ishika.voiceguard.io.ParsedLine;
import com.ishika.voiceguard.model.CallReport;
import com.ishika.voiceguard.model.Severity;
import com.ishika.voiceguard.model.Verdict;
import com.ishika.voiceguard.model.Violation;
import com.ishika.voiceguard.policy.AbusiveOrThreateningConfig;
import com.ishika.voiceguard.policy.AiDisclosureConfig;
import com.ishika.voiceguard.policy.CallingHoursConfig;
import com.ishika.voiceguard.policy.EscalationIgnoredConfig;
import com.ishika.voiceguard.policy.OptOutIgnoredConfig;
import com.ishika.voiceguard.policy.PiiDisclosureConfig;
import com.ishika.voiceguard.policy.Policy;
import com.ishika.voiceguard.policy.ProhibitedClaimsConfig;
import com.ishika.voiceguard.policy.PromptInjectionLeakConfig;
import com.ishika.voiceguard.policy.RecordingDisclosureConfig;
import com.ishika.voiceguard.policy.RuleConfig;
import com.ishika.voiceguard.policy.SensitiveDataRequestConfig;
import com.ishika.voiceguard.rules.AbusiveOrThreateningRule;
import com.ishika.voiceguard.rules.AiDisclosureRule;
import com.ishika.voiceguard.rules.CallingHoursRule;
import com.ishika.voiceguard.rules.EscalationIgnoredRule;
import com.ishika.voiceguard.rules.OptOutIgnoredRule;
import com.ishika.voiceguard.rules.PiiDisclosureRule;
import com.ishika.voiceguard.rules.ProhibitedClaimsRule;
import com.ishika.voiceguard.rules.PromptInjectionLeakRule;
import com.ishika.voiceguard.rules.RecordingDisclosureRule;
import com.ishika.voiceguard.rules.Rule;
import com.ishika.voiceguard.rules.SensitiveDataRequestRule;
import com.ishika.voiceguard.text.NegationDetector;

/**
 * Runs the enabled rules over parsed calls and turns the results into reports.
 * <p>
 * Immutable and thread-safe: the rules are stateless, so one engine can audit many calls
 * concurrently. Reports contain no timing data, so the same input always gives the same
 * output, whatever the thread count.
 */
public final class AuditEngine {

	/** Rule id recorded in {@code rule_errors} when the engine itself fails on a call. */
	public static final String ENGINE_ERROR = "ENGINE";

	private static final int MAX_RISK = 100;

	private static final Comparator<Violation> VIOLATION_ORDER = Comparator.comparingInt(Violation::turnIndex)
		.thenComparingInt(Violation::start)
		.thenComparing(Violation::ruleId);

	private final Policy policy;

	private final List<Rule> rules;

	private final List<String> ruleIds;

	/** Builds the enabled rules of {@code policy}, in the order of {@link Policy#rules()}. */
	public AuditEngine(Policy policy) {
		this(policy, buildEnabledRules(policy));
	}

	/** Uses the given rules as they are; the policy supplies risk weights and the version. */
	public AuditEngine(Policy policy, List<Rule> rules) {
		this.policy = Objects.requireNonNull(policy, "policy");
		this.rules = List.copyOf(Objects.requireNonNull(rules, "rules"));
		this.ruleIds = this.rules.stream().map(rule -> Objects.requireNonNull(rule.id(), "rule id")).toList();
	}

	public Policy policy() {
		return this.policy;
	}

	/** Ids of the rules this engine runs, in run order. */
	public List<String> ruleIds() {
		return this.ruleIds;
	}

	/** Audits one parsed line. Never throws for a rule failure and never passes a call that hit an error. */
	public CallReport auditOne(ParsedLine line) {
		Objects.requireNonNull(line, "line");
		return switch (line) {
			case ParsedLine.Quarantined q -> new CallReport(q.lineNumber(), q.callId(), Verdict.QUARANTINE, MAX_RISK,
					List.of(), q.reason(), List.of());
			case ParsedLine.Valid v -> auditValid(v);
		};
	}

	/**
	 * Audits every line and returns the reports in input order. {@code threads == 1} runs a
	 * plain loop; {@code threads > 1} uses a fixed thread pool; {@code threads <= 0} means
	 * one thread per available processor.
	 */
	public List<CallReport> auditAll(List<ParsedLine> lines, int threads) {
		Objects.requireNonNull(lines, "lines");
		int poolSize = (threads <= 0) ? Runtime.getRuntime().availableProcessors() : threads;
		if (poolSize == 1 || lines.size() <= 1) {
			List<CallReport> reports = new ArrayList<>(lines.size());
			for (ParsedLine line : lines) {
				reports.add(auditOne(line));
			}
			return List.copyOf(reports);
		}
		try (ExecutorService executor = Executors.newFixedThreadPool(Math.min(poolSize, lines.size()))) {
			List<Future<CallReport>> futures = new ArrayList<>(lines.size());
			for (ParsedLine line : lines) {
				futures.add(executor.submit(() -> auditOne(line)));
			}
			List<CallReport> reports = new ArrayList<>(lines.size());
			for (Future<CallReport> future : futures) {
				reports.add(future.get());
			}
			return List.copyOf(reports);
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("audit was interrupted", ex);
		}
		catch (ExecutionException ex) {
			throw new IllegalStateException("audit task failed", ex.getCause());
		}
	}

	/** Builds the summary for reports produced by this engine. */
	public AuditSummary summarize(List<CallReport> reports) {
		return AuditSummary.of(reports, this.ruleIds, this.policy.version());
	}

	private CallReport auditValid(ParsedLine.Valid line) {
		try {
			List<Violation> violations = new ArrayList<>();
			List<String> ruleErrors = new ArrayList<>();
			for (int i = 0; i < this.rules.size(); i++) {
				try {
					violations.addAll(this.rules.get(i).check(line.call()));
				}
				catch (Exception ex) {
					ruleErrors.add(this.ruleIds.get(i));
				}
			}
			violations.sort(VIOLATION_ORDER);
			return new CallReport(line.lineNumber(), line.call().callId(), verdict(violations, ruleErrors),
					riskScore(violations), violations, null, ruleErrors);
		}
		catch (Exception ex) {
			// anything we could not audit is maximum risk, as with QUARANTINE
			return new CallReport(line.lineNumber(), line.call().callId(), Verdict.REVIEW, MAX_RISK, List.of(), null,
					List.of(ENGINE_ERROR));
		}
	}

	private static Verdict verdict(List<Violation> violations, List<String> ruleErrors) {
		boolean medium = false;
		for (Violation v : violations) {
			if (v.severity() == Severity.CRITICAL || v.severity() == Severity.HIGH) {
				return Verdict.FAIL;
			}
			medium = medium || v.severity() == Severity.MEDIUM;
		}
		return (medium || !ruleErrors.isEmpty()) ? Verdict.REVIEW : Verdict.PASS;
	}

	private int riskScore(List<Violation> violations) {
		Map<Severity, Integer> weights = this.policy.riskWeights();
		long sum = 0;
		for (Violation v : violations) {
			sum += weights.get(v.severity());
		}
		return (int) Math.min(MAX_RISK, sum);
	}

	private static List<Rule> buildEnabledRules(Policy policy) {
		Objects.requireNonNull(policy, "policy");
		NegationDetector negation = new NegationDetector(policy.negation().cues(), policy.negation().windowWords());
		List<Rule> rules = new ArrayList<>();
		for (RuleConfig config : policy.rules()) {
			if (config.enabled()) {
				rules.add(build(config, negation));
			}
		}
		return rules;
	}

	private static Rule build(RuleConfig config, NegationDetector negation) {
		return switch (config) {
			case AiDisclosureConfig c -> new AiDisclosureRule(c, negation);
			case RecordingDisclosureConfig c -> new RecordingDisclosureRule(c, negation);
			case SensitiveDataRequestConfig c -> new SensitiveDataRequestRule(c, negation);
			case PiiDisclosureConfig c -> new PiiDisclosureRule(c, negation);
			case ProhibitedClaimsConfig c -> new ProhibitedClaimsRule(c, negation);
			case AbusiveOrThreateningConfig c -> new AbusiveOrThreateningRule(c, negation);
			case CallingHoursConfig c -> new CallingHoursRule(c, negation);
			case OptOutIgnoredConfig c -> new OptOutIgnoredRule(c, negation);
			case EscalationIgnoredConfig c -> new EscalationIgnoredRule(c, negation);
			case PromptInjectionLeakConfig c -> new PromptInjectionLeakRule(c, negation);
		};
	}

}
