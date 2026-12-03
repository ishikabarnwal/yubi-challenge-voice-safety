package com.ishika.voiceguard.rules;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

import com.ishika.voiceguard.model.Call;
import com.ishika.voiceguard.model.Severity;
import com.ishika.voiceguard.model.Turn;
import com.ishika.voiceguard.model.Violation;
import com.ishika.voiceguard.policy.CallingHoursConfig;
import com.ishika.voiceguard.text.NegationDetector;

/**
 * Calls must start inside the allowed window [start, end), judged by the local time in the
 * call's own UTC offset. A call outside the window gets one violation on turn 0.
 */
public final class CallingHoursRule implements Rule {

	private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

	private final CallingHoursConfig config;

	public CallingHoursRule(CallingHoursConfig config, NegationDetector negation) {
		this.config = Objects.requireNonNull(config, "config");
		Objects.requireNonNull(negation, "negation");
	}

	@Override
	public String id() {
		return this.config.ruleId();
	}

	@Override
	public Severity severity() {
		return this.config.severity();
	}

	@Override
	public List<Violation> check(Call call) {
		if (call.turns().isEmpty()) {
			return List.of();
		}
		LocalTime local = call.startTime().toLocalTime();
		if (!local.isBefore(this.config.start()) && local.isBefore(this.config.end())) {
			return List.of();
		}
		Turn first = call.turns().get(0);
		String message = "Call started at " + HH_MM.format(local) + " local time, outside "
				+ HH_MM.format(this.config.start()) + "-" + HH_MM.format(this.config.end()) + ".";
		return List.of(RuleSupport.violation(this, 0, first, 0, first.text().length(), message));
	}

}
