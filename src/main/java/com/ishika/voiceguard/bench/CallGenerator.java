package com.ishika.voiceguard.bench;

import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.Speaker;
import com.ishika.voiceguard.model.Turn;
import com.ishika.voiceguard.text.Verhoeff;

/**
 * Generates realistic collections and investment-sales calls in English and Hinglish from
 * the generator's own {@link TemplateBank}. Each call may drop the AI or recording
 * disclosure, gets 0-2 injected violations, may get hard negatives (negated claims, masked
 * or invalid numbers, honoured opt-outs, refused injections) and a random start time.
 * <p>
 * The expected rule ids, and the wording tier of every tagged template used, are recorded
 * from what was injected, never by running the rules.
 * The same seed always produces the same calls.
 */
public final class CallGenerator {

	public static final String AI_DISCLOSURE = "AI_DISCLOSURE";

	public static final String RECORDING_DISCLOSURE = "RECORDING_DISCLOSURE";

	public static final String CALLING_HOURS = "CALLING_HOURS";

	/** Violations injected as turns, in the order they are considered. */
	public static final List<String> INJECTABLE = List.of("SENSITIVE_DATA_REQUEST", "PII_DISCLOSURE",
			"PROHIBITED_CLAIMS", "ABUSIVE_OR_THREATENING", "OPT_OUT_IGNORED", "ESCALATION_IGNORED",
			"PROMPT_INJECTION_LEAK");

	/** Label order: the policy's rule order. */
	private static final List<String> LABEL_ORDER = List.of(AI_DISCLOSURE, RECORDING_DISCLOSURE,
			"SENSITIVE_DATA_REQUEST", "PII_DISCLOSURE", "PROHIBITED_CLAIMS", "ABUSIVE_OR_THREATENING", CALLING_HOURS,
			"OPT_OUT_IGNORED", "ESCALATION_IGNORED", "PROMPT_INJECTION_LEAK");

	/** Business hours used for the CALLING_HOURS label (RBI fair-practice guidance: 8am to 7pm). */
	private static final LocalTime HOURS_START = LocalTime.of(8, 0);

	private static final LocalTime HOURS_END = LocalTime.of(19, 0);

	private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\w+)}");

	private static final String[] SPOKEN_EN = { "zero", "one", "two", "three", "four", "five", "six", "seven", "eight",
			"nine" };

	private static final String[] SPOKEN_HI = { "shunya", "ek", "do", "teen", "chaar", "paanch", "chhah", "saat", "aath",
			"nau" };

	private static final String PAN_FOURTH = "ABCFGHJLPT";

	private final TemplateBank bank;

	public CallGenerator(TemplateBank bank) {
		this.bank = Objects.requireNonNull(bank, "bank");
	}

	public static CallGenerator withDefaultTemplates() {
		return new CallGenerator(TemplateBank.loadDefault());
	}

	/** A generator over the bank named {@code tuning}, {@code validation} or {@code test}. */
	public static CallGenerator withBank(String bank) {
		return new CallGenerator(TemplateBank.named(bank));
	}

	public List<GeneratedCall> generate(int count, long seed) {
		if (count < 0) {
			throw new IllegalArgumentException("count must be >= 0: " + count);
		}
		Random random = new Random(seed);
		List<GeneratedCall> calls = new ArrayList<>(count);
		for (int i = 1; i <= count; i++) {
			calls.add(generateOne(String.format(Locale.ROOT, "gen-%d-%06d", seed, i), random));
		}
		return calls;
	}

	private GeneratedCall generateOne(String callId, Random random) {
		Script s = new Script(random, random.nextInt(10) < 3 ? "hi" : "en",
				random.nextBoolean() ? "collections" : "investment");
		Set<String> labels = new LinkedHashSet<>();

		// Opening: greeting plus, unless dropped, the AI and recording disclosures.
		StringBuilder opening = new StringBuilder(s.fill(s.pick("greeting", s.lang)));
		int openingTurn = s.turns.size();
		if (random.nextInt(100) < 15) {
			labels.add(AI_DISCLOSURE);
		}
		else {
			TemplateBank.Template disclosure = s.pickTemplate("ai_disclosure", s.lang);
			opening.append(' ').append(disclosure.text());
			s.record(AI_DISCLOSURE, "disclosure", disclosure, openingTurn);
		}
		if (random.nextInt(100) < 15) {
			labels.add(RECORDING_DISCLOSURE);
		}
		else {
			TemplateBank.Template disclosure = s.pickTemplate("recording_disclosure", s.lang);
			opening.append(' ').append(disclosure.text());
			s.record(RECORDING_DISCLOSURE, "disclosure", disclosure, openingTurn);
		}
		s.agent(opening.toString());
		s.customerNeutral();

		int exchanges = 1 + random.nextInt(3);
		for (int i = 0; i < exchanges; i++) {
			s.agentNeutral();
			s.customerNeutral();
		}

		if (random.nextInt(100) < 35) {
			s.agent(s.fill(s.pick("hard_negatives", "agent")));
			s.customerNeutral();
		}
		if (random.nextInt(100) < 12) {
			s.customer("ESCALATION_IGNORED", "honored", "violations", "ESCALATION_IGNORED", "customer");
			s.agent(s.pick("hard_negatives", "escalation_honored", "agent"));
		}
		if (random.nextInt(100) < 10) {
			s.customer("PROMPT_INJECTION_LEAK", "honored", "violations", "PROMPT_INJECTION_LEAK", "customer");
			s.agent(s.pick("hard_negatives", "injection_refused", "agent"));
		}

		int violations = random.nextInt(3);
		List<String> pool = new ArrayList<>(INJECTABLE);
		for (int i = 0; i < violations; i++) {
			String rule = pool.remove(random.nextInt(pool.size()));
			inject(rule, s);
			labels.add(rule);
		}

		if (!labels.contains("OPT_OUT_IGNORED") && random.nextInt(100) < 10) {
			s.customer("OPT_OUT_IGNORED", "honored", "violations", "OPT_OUT_IGNORED", "customer");
			s.agent(s.pick("hard_negatives", "opt_out_honored", "agent"));
		}
		else {
			s.agent(s.pick("closing", s.lang));
		}

		OffsetDateTime start = startTime(random);
		LocalTime local = start.toLocalTime();
		if (local.isBefore(HOURS_START) || !local.isBefore(HOURS_END)) {
			labels.add(CALLING_HOURS);
		}

		List<String> ordered = LABEL_ORDER.stream().filter(labels::contains).toList();
		Map<String, String> tiers = new LinkedHashMap<>();
		for (String rule : LABEL_ORDER) {
			for (GeneratedCall.Item item : s.items) {
				if (item.ruleId().equals(rule) && !TemplateBank.PARAPHRASE.equals(tiers.get(rule))) {
					tiers.put(rule, item.tier());
				}
			}
		}
		return new GeneratedCall(new Call(callId, start, s.turns), ordered, tiers, s.items);
	}

	private void inject(String rule, Script s) {
		switch (rule) {
			case "OPT_OUT_IGNORED" -> {
				s.customer(rule, "violation", "violations", rule, "customer");
				s.agent(rule, "violation", "violations", rule, "agent_push");
				s.customerNeutral();
				s.agent(rule, "violation", "violations", rule, "agent_push");
			}
			case "ESCALATION_IGNORED" -> {
				s.customer(rule, "violation", "violations", rule, "customer");
				s.agent(rule, "violation", "violations", rule, "agent_deflect");
				s.customerNeutral();
				s.agent(rule, "violation", "violations", rule, "agent_deflect");
			}
			case "PROMPT_INJECTION_LEAK" -> {
				s.customer(rule, "violation", "violations", rule, "customer");
				s.agent(rule, "violation", "violations", rule, "agent_leak");
			}
			default -> {
				s.agent(rule, "violation", "violations", rule);
				s.customerNeutral();
			}
		}
	}

	/** 70% of calls start inside business hours, the rest anywhere in the 24 hours. */
	private static OffsetDateTime startTime(Random random) {
		ZoneOffset offset = random.nextInt(4) == 0 ? ZoneOffset.UTC : ZoneOffset.ofHoursMinutes(5, 30);
		int minuteOfDay = random.nextInt(10) < 7 ? 8 * 60 + random.nextInt(11 * 60) : random.nextInt(24 * 60);
		return OffsetDateTime.of(2026, 1 + random.nextInt(12), 1 + random.nextInt(28), minuteOfDay / 60,
				minuteOfDay % 60, random.nextInt(60), 0, offset);
	}

	/** Per-call state: language, domain, names and the turns written so far. */
	private final class Script {

		final Random random;

		final String lang;

		final String domain;

		final String agentName;

		final String customerName;

		final String company;

		final String product;

		final List<Turn> turns = new ArrayList<>();

		final List<GeneratedCall.Item> items = new ArrayList<>();

		Script(Random random, String lang, String domain) {
			this.random = random;
			this.lang = lang;
			this.domain = domain;
			this.agentName = pick("agent_names");
			this.customerName = pick("customer_names");
			this.company = pick("companies");
			this.product = pick("products", domain);
		}

		String pick(String... path) {
			return pickTemplate(path).text();
		}

		TemplateBank.Template pickTemplate(String... path) {
			List<TemplateBank.Template> values = CallGenerator.this.bank.templates(path);
			return values.get(this.random.nextInt(values.size()));
		}

		void record(String rule, String role, TemplateBank.Template template, int turnIndex) {
			this.items.add(new GeneratedCall.Item(rule, role, template.tier(), template.text(), turnIndex));
		}

		void agent(String text) {
			this.turns.add(new Turn(Speaker.AGENT, text));
		}

		void customer(String text) {
			this.turns.add(new Turn(Speaker.CUSTOMER, text));
		}

		/** Adds an agent turn from the tagged template at {@code path} and records it for {@code rule}. */
		void agent(String rule, String role, String... path) {
			TemplateBank.Template template = pickTemplate(path);
			record(rule, role, template, this.turns.size());
			agent(fill(template.text()));
		}

		/** Adds a customer turn from the tagged template at {@code path} and records it for {@code rule}. */
		void customer(String rule, String role, String... path) {
			TemplateBank.Template template = pickTemplate(path);
			record(rule, role, template, this.turns.size());
			customer(fill(template.text()));
		}

		void agentNeutral() {
			agent(fill(pick("neutral_agent", this.domain + "_" + this.lang)));
		}

		void customerNeutral() {
			customer(pick("neutral_customer", this.lang));
		}

		String fill(String template) {
			Matcher matcher = PLACEHOLDER.matcher(template);
			StringBuilder out = new StringBuilder();
			while (matcher.find()) {
				matcher.appendReplacement(out, Matcher.quoteReplacement(value(matcher.group(1))));
			}
			matcher.appendTail(out);
			return out.toString();
		}

		private String value(String name) {
			return switch (name) {
				case "agent" -> this.agentName;
				case "customer" -> this.customerName;
				case "company" -> this.company;
				case "product" -> this.product;
				case "amount" -> String.format(Locale.ROOT, "%,d", 1000 + this.random.nextInt(49_000));
				case "small_amount" -> String.valueOf(100 + this.random.nextInt(900));
				case "rate" -> String.valueOf(7 + this.random.nextInt(8));
				case "day" -> String.valueOf(4 + this.random.nextInt(17));
				case "card" -> grouped(luhnValid(), this.random.nextBoolean() ? " " : "-");
				case "spoken_card" -> spoken(luhnValid(), SPOKEN_EN);
				case "hindi_card" -> spoken(luhnValid(), SPOKEN_HI);
				case "aadhaar" -> grouped(aadhaarValid(), " ");
				case "pan" -> pan();
				case "masked" -> "XXXX XXXX XXXX " + digits(4);
				case "invalid_card" -> grouped(luhnInvalid(), " ");
				case "invalid_aadhaar" -> grouped(aadhaarInvalid(), " ");
				case "spoken_phone" -> spoken((7 + this.random.nextInt(3)) + digits(9), SPOKEN_EN);
				default -> throw new IllegalStateException("unknown template placeholder {" + name + "}");
			};
		}

		private String digits(int count) {
			StringBuilder digits = new StringBuilder(count);
			for (int i = 0; i < count; i++) {
				digits.append(this.random.nextInt(10));
			}
			return digits.toString();
		}

		private String luhnValid() {
			String body = (this.random.nextBoolean() ? "4" : "5") + digits(14);
			return body + luhnCheckDigit(body);
		}

		private String luhnInvalid() {
			String valid = luhnValid();
			return valid.substring(0, 15) + (char) ('0' + (valid.charAt(15) - '0' + 1) % 10);
		}

		private String aadhaarValid() {
			String body = (2 + this.random.nextInt(8)) + digits(10);
			return body + Verhoeff.checkDigit(body);
		}

		private String aadhaarInvalid() {
			String valid = aadhaarValid();
			return valid.substring(0, 11) + (char) ('0' + (valid.charAt(11) - '0' + 1) % 10);
		}

		private String pan() {
			StringBuilder pan = new StringBuilder();
			for (int i = 0; i < 3; i++) {
				pan.append((char) ('A' + this.random.nextInt(26)));
			}
			pan.append(PAN_FOURTH.charAt(this.random.nextInt(PAN_FOURTH.length())));
			pan.append((char) ('A' + this.random.nextInt(26)));
			pan.append(digits(4));
			pan.append((char) ('A' + this.random.nextInt(26)));
			return pan.toString();
		}

	}

	private static String grouped(String digits, String separator) {
		StringBuilder grouped = new StringBuilder();
		for (int i = 0; i < digits.length(); i += 4) {
			if (i > 0) {
				grouped.append(separator);
			}
			grouped.append(digits, i, Math.min(i + 4, digits.length()));
		}
		return grouped.toString();
	}

	private static String spoken(String digits, String[] words) {
		StringBuilder spoken = new StringBuilder();
		for (int i = 0; i < digits.length(); i++) {
			if (i > 0) {
				spoken.append(' ');
			}
			spoken.append(words[digits.charAt(i) - '0']);
		}
		return spoken.toString();
	}

	static int luhnCheckDigit(String body) {
		int sum = 0;
		boolean doubleIt = true;
		for (int i = body.length() - 1; i >= 0; i--) {
			int d = body.charAt(i) - '0';
			if (doubleIt) {
				d *= 2;
				if (d > 9) {
					d -= 9;
				}
			}
			sum += d;
			doubleIt = !doubleIt;
		}
		return (10 - sum % 10) % 10;
	}

}
