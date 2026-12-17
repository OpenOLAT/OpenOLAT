/**
 * <a href="https://www.openolat.org">
 * OpenOLAT - Online Learning and Training</a><br>
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License"); <br>
 * you may not use this file except in compliance with the License.<br>
 * You may obtain a copy of the License at the
 * <a href="https://www.apache.org/licenses/LICENSE-2.0">Apache homepage</a>
 * <p>
 * Unless required by applicable law or agreed to in writing,<br>
 * software distributed under the License is distributed on an "AS IS" BASIS, <br>
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. <br>
 * See the License for the specific language governing permissions and <br>
 * limitations under the License.
 * <p>
 * Initial code contributed and copyrighted by<br>
 * frentix GmbH, https://www.frentix.com
 * <p>
 */
package org.olat.modules.commtrainer.manager;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.Test;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.CommTrainerConfig;
import org.olat.modules.commtrainer.manager.CommTrainerScoring.ScoreRange;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;
import org.olat.modules.commtrainer.model.CommTrainerRun;
import org.olat.modules.commtrainer.model.CommTrainerRunImpl;
import org.olat.modules.commtrainer.model.CommTrainerRunState;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.RubricScale;

/**
 * The score of the Communication Trainer: the keys of the course element
 * "Task", the minimum and the maximum from the rubric, the score of the
 * points as sum or average with the scaling factor, passed with a cut
 * value, the correction of a coach, the maximum of attempts and the one rule
 * for the access of the coaches. Plain unit test.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerScoringTest {

	private static final RubricScale ZERO_TO_THREE = RubricScale.ofLevels(4);
	private static final RubricScale ONE_TO_FIVE = new RubricScale(RubricScale.TYPE_DISCRETE, 5, "oneToMax");
	private static final RubricScale BALANCED = new RubricScale(RubricScale.TYPE_DISCRETE, 5, "zeroBallanced");

	/** Most points 3 + 2 * 5 + 3 * 3 = 22, highest average (3 + 5 + 3) / 3 */
	private final List<Criterion> criteria = List.of(
			criterion("K1", ZERO_TO_THREE, null, "r1"),
			criterion("K2", ONE_TO_FIVE, Integer.valueOf(2), "r1"),
			criterion("K3", ZERO_TO_THREE, Integer.valueOf(3), "r1"));

	@Test
	public void settings_defaults() {
		ModuleConfiguration config = new ModuleConfiguration();
		assertThat(CommTrainerScoring.isScoring(config)).isFalse();
		assertThat(CommTrainerScoring.isAverage(config)).isFalse();
		assertThat(CommTrainerScoring.getScale(config)).isEqualByComparingTo("1");
		assertThat(CommTrainerScoring.getCutValue(config)).isNull();
		assertThat(CommTrainerScoring.getMaxAttempts(config)).isZero();

		config.setStringValue(CommTrainerConfig.CONFIG_KEY_EVAL_FORM_SCALE, "0");
		assertThat(CommTrainerScoring.getScale(config)).isEqualByComparingTo("1");
		config.setStringValue(CommTrainerConfig.CONFIG_KEY_EVAL_FORM_SCALE, "x");
		assertThat(CommTrainerScoring.getScale(config)).isEqualByComparingTo("1");
		config.setStringValue(CommTrainerConfig.CONFIG_KEY_EVAL_FORM_SCALE, "0.5");
		assertThat(CommTrainerScoring.getScale(config)).isEqualByComparingTo("0.5");
		assertThat(CommTrainerScoring.parsePositive("-1")).isNull();
		assertThat(CommTrainerScoring.parsePositive(" 2 ")).isEqualByComparingTo("2");
	}

	/**
	 * The cut value counts only with the score on and passed on.
	 */
	@Test
	public void cutValue_onlyWithScoreAndPassed() {
		ModuleConfiguration config = new ModuleConfiguration();
		config.set(CommTrainerConfig.CONFIG_KEY_PASSED_CUT_VALUE, Float.valueOf(10));
		config.setBooleanEntry(CommTrainerConfig.CONFIG_KEY_HAS_PASSED_FIELD, true);
		assertThat(CommTrainerScoring.getCutValue(config)).isNull();
		config.setBooleanEntry(CommTrainerConfig.CONFIG_KEY_HAS_SCORE_FIELD, true);
		assertThat(CommTrainerScoring.getCutValue(config)).isEqualTo(10f);
		config.setBooleanEntry(CommTrainerConfig.CONFIG_KEY_HAS_PASSED_FIELD, false);
		assertThat(CommTrainerScoring.getCutValue(config)).isNull();
	}

	@Test
	public void minMax_sumAndAverageWithScale() {
		ScoreRange sum = CommTrainerScoring.calculateMinMax(criteria, false, BigDecimal.ONE);
		assertThat(sum.getMin()).isEqualTo(0f);
		assertThat(sum.getMax()).isEqualTo(22f);

		ScoreRange scaled = CommTrainerScoring.calculateMinMax(criteria, false, new BigDecimal("0.5"));
		assertThat(scaled.getMax()).isEqualTo(11f);

		ScoreRange average = CommTrainerScoring.calculateMinMax(criteria, true, BigDecimal.ONE);
		assertThat(average.getMin()).isEqualTo(0f);
		assertThat(average.getMax()).isEqualTo(3.667f);
	}

	/**
	 * A balanced scale has negative values: the lowest points of each rubric,
	 * at most 0, as the forms compute it. A rubric of positive values only
	 * gives the minimum 0.
	 */
	@Test
	public void minMax_negativeRubric() {
		List<Criterion> rows = List.of(
				criterion("K1", BALANCED, Integer.valueOf(2), "r1"),
				criterion("K2", ONE_TO_FIVE, null, "r2"));
		ScoreRange sum = CommTrainerScoring.calculateMinMax(rows, false, BigDecimal.ONE);
		// r1: -2 * 2, r2: 1 is above 0 and gives 0
		assertThat(sum.getMin()).isEqualTo(-4f);
		assertThat(sum.getMax()).isEqualTo(9f);
		assertThat(CommTrainerScoring.minSum(rows)).isEqualByComparingTo("-4");
	}

	/**
	 * The score of the points: the sum times the factor, the average on the
	 * range of the average, within the minimum and the maximum.
	 */
	@Test
	public void score_sumAverageAndRange() {
		ModuleConfiguration config = scoringConfig(criteria, false, "1");
		assertThat(CommTrainerScoring.score(config, new BigDecimal("15"), criteria)).isEqualTo(15f);
		assertThat(CommTrainerScoring.score(config, null, criteria)).isNull();
		// a correction above the maximum stays within the range
		assertThat(CommTrainerScoring.score(config, new BigDecimal("30"), criteria)).isEqualTo(22f);

		ModuleConfiguration scaled = scoringConfig(criteria, false, "2");
		assertThat(scaled.get(CommTrainerConfig.CONFIG_KEY_SCORE_MAX)).isEqualTo(44f);
		assertThat(CommTrainerScoring.score(scaled, new BigDecimal("15"), criteria)).isEqualTo(30f);

		ModuleConfiguration average = scoringConfig(criteria, true, "1");
		assertThat(average.get(CommTrainerConfig.CONFIG_KEY_SCORE_MAX)).isEqualTo(3.667f);
		// 22 points are the highest average, 11 points half of it
		assertThat(CommTrainerScoring.score(average, new BigDecimal("22"), criteria)).isEqualTo(3.667f);
		assertThat(CommTrainerScoring.score(average, new BigDecimal("11"), criteria)).isEqualTo(1.833f);
	}

	/**
	 * With one scale and weight 1 in every row the average of the score is
	 * the average of the values of the rows.
	 */
	@Test
	public void score_averageOfEqualRows() {
		List<Criterion> rows = List.of(
				criterion("K1", ZERO_TO_THREE, null, "r1"),
				criterion("K2", ZERO_TO_THREE, null, "r1"),
				criterion("K3", ZERO_TO_THREE, null, "r1"));
		ModuleConfiguration config = scoringConfig(rows, true, "1");
		// values 1, 2 and 3: the sum 6, the average 2
		assertThat(CommTrainerScoring.score(config, new BigDecimal("6"), rows)).isEqualTo(2f);
	}

	@Test
	public void passed_fromTheCutValueOn() {
		ModuleConfiguration config = scoringConfig(criteria, false, "1");
		assertThat(CommTrainerScoring.passed(config, Float.valueOf(12))).isNull();
		config.setBooleanEntry(CommTrainerConfig.CONFIG_KEY_HAS_PASSED_FIELD, true);
		config.set(CommTrainerConfig.CONFIG_KEY_PASSED_CUT_VALUE, Float.valueOf(12));
		assertThat(CommTrainerScoring.passed(config, Float.valueOf(12))).isTrue();
		assertThat(CommTrainerScoring.passed(config, Float.valueOf(11.9f))).isFalse();
		assertThat(CommTrainerScoring.passed(config, null)).isNull();
	}

	/**
	 * The minimum and the maximum come from the rubric of the stored
	 * scenario, only with the score on; without the score they are removed.
	 */
	@Test
	public void updateMinMax_fromTheStoredScenario() {
		ModuleConfiguration config = new ModuleConfiguration();
		ScenarioResolver.store(config, CommTrainerTestScenarios.activeListening());
		assertThat(CommTrainerScoring.updateMinMax(config)).isFalse();
		assertThat(config.get(CommTrainerConfig.CONFIG_KEY_SCORE_MAX)).isNull();

		config.setBooleanEntry(CommTrainerConfig.CONFIG_KEY_HAS_SCORE_FIELD, true);
		assertThat(CommTrainerScoring.updateMinMax(config)).isTrue();
		// 6 criteria of 0 to 3
		assertThat(config.get(CommTrainerConfig.CONFIG_KEY_SCORE_MIN)).isEqualTo(0f);
		assertThat(config.get(CommTrainerConfig.CONFIG_KEY_SCORE_MAX)).isEqualTo(18f);
		assertThat(CommTrainerScoring.updateMinMax(config)).isFalse();

		config.setBooleanEntry(CommTrainerConfig.CONFIG_KEY_HAS_SCORE_FIELD, false);
		assertThat(CommTrainerScoring.updateMinMax(config)).isTrue();
		assertThat(config.has(CommTrainerConfig.CONFIG_KEY_SCORE_MAX)).isFalse();

		ModuleConfiguration empty = new ModuleConfiguration();
		empty.setBooleanEntry(CommTrainerConfig.CONFIG_KEY_HAS_SCORE_FIELD, true);
		assertThat(CommTrainerScoring.calculateMinMax(empty)).isNull();
	}

	/**
	 * The points that count: the correction if there is one. Only an
	 * evaluated run with points has a score.
	 */
	@Test
	public void effectivePoints_correctionFirst() {
		CommTrainerRunImpl run = new CommTrainerRunImpl();
		run.setState(CommTrainerRunState.EVALUATED);
		assertThat(CommTrainerScoring.effectivePoints(run)).isNull();
		assertThat(CommTrainerScoring.hasScore(run)).isFalse();
		run.setPoints(new BigDecimal("10"));
		assertThat(CommTrainerScoring.effectivePoints(run)).isEqualByComparingTo("10");
		assertThat(CommTrainerScoring.hasScore(run)).isTrue();
		run.setCorrectedPoints(new BigDecimal("12"));
		assertThat(CommTrainerScoring.effectivePoints(run)).isEqualByComparingTo("12");

		run.setState(CommTrainerRunState.TOO_SHORT);
		assertThat(CommTrainerScoring.hasScore(run)).isFalse();
		assertThat(CommTrainerScoring.effectivePoints((CommTrainerRun)null)).isNull();
	}

	@Test
	public void maxAttempts_limit() {
		ModuleConfiguration config = new ModuleConfiguration();
		assertThat(CommTrainerScoring.isAttemptsExhausted(config, Integer.valueOf(50))).isFalse();
		config.setIntValue(CommTrainerConfig.CONFIG_KEY_MAX_ATTEMPTS, 2);
		assertThat(CommTrainerScoring.getMaxAttempts(config)).isEqualTo(2);
		assertThat(CommTrainerScoring.isAttemptsExhausted(config, null)).isFalse();
		assertThat(CommTrainerScoring.isAttemptsExhausted(config, Integer.valueOf(1))).isFalse();
		assertThat(CommTrainerScoring.isAttemptsExhausted(config, Integer.valueOf(2))).isTrue();
		assertThat(CommTrainerScoring.isAttemptsExhausted(config, Integer.valueOf(3))).isTrue();
		config.setIntValue(CommTrainerConfig.CONFIG_KEY_MAX_ATTEMPTS, -1);
		assertThat(CommTrainerScoring.getMaxAttempts(config)).isZero();
	}

	/**
	 * With the score on, the coaches see at least the evaluation: a private
	 * setting gives the evaluation, a wider setting stays.
	 */
	@Test
	public void coachAccess_atLeastTheEvaluationWithScore() {
		ModuleConfiguration config = new ModuleConfiguration();
		assertThat(CommTrainerScoring.coachAccess(config)).isEqualTo(CommTrainerCoachAccess.PRIVATE);
		assertThat(CommTrainerScoring.coachAccess(null)).isEqualTo(CommTrainerCoachAccess.PRIVATE);

		config.setBooleanEntry(CommTrainerConfig.CONFIG_KEY_HAS_SCORE_FIELD, true);
		assertThat(CommTrainerScoring.coachAccess(config)).isEqualTo(CommTrainerCoachAccess.EVALUATION);
		config.setStringValue(CommTrainerConfig.CONFIG_KEY_COACH_ACCESS, CommTrainerCoachAccess.CONVERSATION.name());
		assertThat(CommTrainerScoring.coachAccess(config)).isEqualTo(CommTrainerCoachAccess.CONVERSATION);

		config.setBooleanEntry(CommTrainerConfig.CONFIG_KEY_HAS_SCORE_FIELD, false);
		config.setStringValue(CommTrainerConfig.CONFIG_KEY_COACH_ACCESS, "unknown");
		assertThat(CommTrainerScoring.coachAccess(config)).isEqualTo(CommTrainerCoachAccess.PRIVATE);
	}

	/**
	 * @return The configuration with the score on, the minimum and the
	 *         maximum of the rows, as the tab "Grading" stores them
	 */
	private static ModuleConfiguration scoringConfig(List<Criterion> rows, boolean average, String scale) {
		ModuleConfiguration config = new ModuleConfiguration();
		config.setBooleanEntry(CommTrainerConfig.CONFIG_KEY_HAS_SCORE_FIELD, true);
		config.setStringValue(CommTrainerConfig.CONFIG_KEY_EVAL_FORM_SCALE, scale);
		if (average) {
			config.setStringValue(CommTrainerConfig.CONFIG_KEY_SCORE_EVAL_FORM, CommTrainerConfig.CONFIG_VALUE_SCORE_EVAL_FORM_AVG);
		}
		ScoreRange minMax = CommTrainerScoring.calculateMinMax(rows, average, new BigDecimal(scale));
		config.set(CommTrainerConfig.CONFIG_KEY_SCORE_MIN, minMax.getMin());
		config.set(CommTrainerConfig.CONFIG_KEY_SCORE_MAX, minMax.getMax());
		return config;
	}

	private static Criterion criterion(String id, RubricScale scale, Integer weight, String rubricId) {
		return new Criterion(id, id, "", false, List.of(), false, false, null, null, rubricId, null, scale, weight);
	}
}
