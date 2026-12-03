package com.ishika.voiceguard.bench;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

class EvaluatorTest {

	@Test
	void computesCountsAndRatiosOnATinyCase() {
		Map<String, Set<String>> expected = Map.of("c1", Set.of("A"), "c2", Set.of("A", "B"), "c3", Set.of());
		Map<String, Set<String>> predicted = Map.of("c1", Set.of("A"), "c2", Set.of("A"), "c3", Set.of("B"));

		Evaluator.Evaluation evaluation = Evaluator.evaluate(List.of("A", "B", "C"), expected, predicted);

		Evaluator.RuleMetrics a = evaluation.rules().get(0);
		assertThat(List.of(a.truePositives(), a.falsePositives(), a.falseNegatives())).containsExactly(2, 0, 0);
		assertThat(a.precision()).isEqualTo(1.0);
		assertThat(a.recall()).isEqualTo(1.0);
		assertThat(a.f1()).isEqualTo(1.0);

		Evaluator.RuleMetrics b = evaluation.rules().get(1);
		assertThat(List.of(b.truePositives(), b.falsePositives(), b.falseNegatives())).containsExactly(0, 1, 1);
		assertThat(b.precision()).isEqualTo(0.0);
		assertThat(b.recall()).isEqualTo(0.0);
		assertThat(b.f1()).isEqualTo(0.0);

		Evaluator.RuleMetrics micro = evaluation.micro();
		assertThat(List.of(micro.truePositives(), micro.falsePositives(), micro.falseNegatives()))
			.containsExactly(2, 1, 1);
		assertThat(micro.precision()).isCloseTo(2.0 / 3, within(1e-9));
		assertThat(micro.recall()).isCloseTo(2.0 / 3, within(1e-9));
		assertThat(micro.f1()).isCloseTo(2.0 / 3, within(1e-9));
		assertThat(evaluation.calls()).isEqualTo(3);
	}

	@Test
	void ruleWithNoPositivesAndNoPredictionsIsNotApplicable() {
		Evaluator.Evaluation evaluation = Evaluator.evaluate(List.of("C"), Map.of("c1", Set.of()), Map.of());

		Evaluator.RuleMetrics c = evaluation.rules().get(0);
		assertThat(c.precision()).isNull();
		assertThat(c.recall()).isNull();
		assertThat(c.f1()).isNull();
		assertThat(c.toJson()).containsEntry("precision", "n/a").containsEntry("recall", "n/a")
			.containsEntry("f1", "n/a");
		assertThat(Reports.evaluationTable(evaluation)).contains("| C | 0 | 0 | 0 | n/a | n/a | n/a |");
	}

	@Test
	void missedPositivesGiveZeroRecallAndNotApplicablePrecision() {
		Evaluator.RuleMetrics m = Evaluator.evaluate(List.of("A"), Map.of("c1", Set.of("A")), Map.of()).rules().get(0);

		assertThat(m.precision()).isNull();
		assertThat(m.recall()).isEqualTo(0.0);
		assertThat(m.f1()).isEqualTo(0.0);
	}

}
