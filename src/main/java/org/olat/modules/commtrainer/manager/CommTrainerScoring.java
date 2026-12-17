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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.olat.core.util.StringHelper;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.CommTrainerConfig;
import org.olat.modules.commtrainer.manager.ScenarioResolver.ResolvedScenario;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;
import org.olat.modules.commtrainer.model.CommTrainerRun;
import org.olat.modules.commtrainer.model.CommTrainerRunState;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;

/**
 * The score of the Communication Trainer, set in the tab "Grading" of the
 * course element with the keys of the course element "Task" when its rubric
 * gives the score (<code>GTAEditAssessmentConfigController</code>):
 * <ul>
 * <li>{@link CommTrainerConfig#CONFIG_KEY_HAS_SCORE_FIELD}: the course element
 * gives a score, off by default.</li>
 * <li>{@link CommTrainerConfig#CONFIG_KEY_SCORE_EVAL_FORM}: the sum
 * ({@link CommTrainerConfig#CONFIG_VALUE_SCORE_EVAL_FORM_SUM}, default) or the
 * average ({@link CommTrainerConfig#CONFIG_VALUE_SCORE_EVAL_FORM_AVG}).</li>
 * <li>{@link CommTrainerConfig#CONFIG_KEY_EVAL_FORM_SCALE}: the scaling factor,
 * 1.0 by default.</li>
 * <li>{@link CommTrainerConfig#CONFIG_KEY_SCORE_MIN} and
 * {@link CommTrainerConfig#CONFIG_KEY_SCORE_MAX}: computed from the rubric of the
 * stored scenario, see {@link #updateMinMax(ModuleConfiguration)}.</li>
 * <li>{@link CommTrainerConfig#CONFIG_KEY_HAS_PASSED_FIELD} and
 * {@link CommTrainerConfig#CONFIG_KEY_PASSED_CUT_VALUE}: passed with a cut
 * value, optional.</li>
 * <li>{@link CommTrainerConfig#CONFIG_KEY_MAX_ATTEMPTS}: the maximum
 * number of attempts, 0 or missing for no limit.</li>
 * </ul>
 * The points of a run are always the sum of its rubric
 * ({@link CommTrainerPoints}); a correction of a coach replaces them
 * ({@link #effectivePoints(CommTrainerRun)}). The score of a run:
 * <ul>
 * <li>Sum: the points, times the scaling factor.</li>
 * <li>Average: the points on the range of the average of the rubric
 * (points times the highest average, divided by the most points), times the
 * scaling factor. With the same scale and weight in every row and every row
 * rated, this is the average of the values of the rows.</li>
 * </ul>
 * The score stays within the minimum and the maximum of the course element,
 * as in the course element "Task". Thus the points, the correction and the
 * cut value have one unit, and a later change from sum to average applies
 * to every run.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class CommTrainerScoring {

	/** The scale of a score, as the score of an assessment entry */
	private static final int SCALE = 3;
	/** The format of a score in the user interface, as the score of the assessment (<code>AssessmentHelper</code>) */
	private static final DecimalFormat SCORE_FORMAT = new DecimalFormat("#0.###", new DecimalFormatSymbols(Locale.ENGLISH));

	private CommTrainerScoring() {
		//
	}

	/**
	 * @return true if the course element gives a score
	 */
	public static boolean isScoring(ModuleConfiguration config) {
		return config != null && config.getBooleanSafe(CommTrainerConfig.CONFIG_KEY_HAS_SCORE_FIELD);
	}

	/**
	 * @return true for the score as average, false for the sum (default)
	 */
	public static boolean isAverage(ModuleConfiguration config) {
		return config != null && CommTrainerConfig.CONFIG_VALUE_SCORE_EVAL_FORM_AVG
				.equals(config.getStringValue(CommTrainerConfig.CONFIG_KEY_SCORE_EVAL_FORM));
	}

	/**
	 * @return The scaling factor, 1.0 without one or for a value that is not
	 *         a positive number
	 */
	public static BigDecimal getScale(ModuleConfiguration config) {
		String value = config == null ? null : config.getStringValue(CommTrainerConfig.CONFIG_KEY_EVAL_FORM_SCALE);
		BigDecimal scale = parsePositive(value);
		return scale == null ? BigDecimal.ONE : scale;
	}

	/**
	 * @return The positive number of the text, <code>null</code> for an
	 *         empty text, a text that is not a number and a number below or
	 *         equal to 0
	 */
	public static BigDecimal parsePositive(String value) {
		if (!StringHelper.containsNonWhitespace(value)) {
			return null;
		}
		try {
			BigDecimal number = new BigDecimal(value.trim());
			return number.signum() > 0 ? number : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/**
	 * @return The cut value, <code>null</code> if the score gives no passed
	 */
	public static Float getCutValue(ModuleConfiguration config) {
		if (!isScoring(config) || !config.getBooleanSafe(CommTrainerConfig.CONFIG_KEY_HAS_PASSED_FIELD)) {
			return null;
		}
		Object cut = config.get(CommTrainerConfig.CONFIG_KEY_PASSED_CUT_VALUE);
		return cut instanceof Float f ? f : null;
	}

	/**
	 * @return The maximum number of attempts, 0 for no limit
	 */
	public static int getMaxAttempts(ModuleConfiguration config) {
		int max = config == null ? 0 : config.getIntegerSafe(CommTrainerConfig.CONFIG_KEY_MAX_ATTEMPTS, 0);
		return Math.max(0, max);
	}

	/**
	 * @param attempts The attempts of the assessment entry, <code>null</code> for none
	 * @return true if the limit of the attempts is reached: no new conversation
	 */
	public static boolean isAttemptsExhausted(ModuleConfiguration config, Integer attempts) {
		int max = getMaxAttempts(config);
		return max > 0 && attempts != null && attempts.intValue() >= max;
	}

	/**
	 * The one rule for the access of the coaches to a new run: the setting of
	 * the course element; with a score at least
	 * {@link CommTrainerCoachAccess#EVALUATION}, as a coach must see what
	 * the score is based on.
	 *
	 * @return The access of the coaches to a new run
	 */
	public static CommTrainerCoachAccess coachAccess(ModuleConfiguration config) {
		CommTrainerCoachAccess access = CommTrainerCoachAccess.secureValueOf(config == null ? null
				: config.getStringValue(CommTrainerConfig.CONFIG_KEY_COACH_ACCESS,
						CommTrainerConfig.CONFIG_VALUE_COACH_ACCESS_DEFAULT));
		if (isScoring(config) && !access.includes(CommTrainerCoachAccess.EVALUATION)) {
			return CommTrainerCoachAccess.EVALUATION;
		}
		return access;
	}

	/**
	 * The minimum and the maximum of the score with the rubric of the stored
	 * scenario, with the arithmetic of the forms (<code>MSServiceImpl</code>):
	 * the minimum of each rubric is at most 0.
	 *
	 * @return The minimum and the maximum, <code>null</code> without a
	 *         readable scenario with criteria
	 */
	public static ScoreRange calculateMinMax(ModuleConfiguration config) {
		ResolvedScenario resolved = ScenarioResolver.resolve(config);
		if (!resolved.isAvailable() || resolved.scenario().criteria() == null
				|| resolved.scenario().criteria().isEmpty()) {
			return null;
		}
		return calculateMinMax(resolved.scenario().criteria(), isAverage(config), getScale(config));
	}

	/**
	 * @param criteria The criteria with their scales and weights
	 * @param average true for the average, false for the sum
	 * @param scale The scaling factor
	 * @return The minimum and the maximum of the score
	 */
	public static ScoreRange calculateMinMax(List<Criterion> criteria, boolean average, BigDecimal scale) {
		BigDecimal maxSum = CommTrainerPoints.maxSum(criteria);
		BigDecimal minSum = minSum(criteria);
		BigDecimal min = base(minSum, maxSum, criteria, average);
		BigDecimal max = base(maxSum, maxSum, criteria, average);
		return new ScoreRange(toFloat(min.multiply(scale)), toFloat(max.multiply(scale)));
	}

	/**
	 * The lowest points, the forms way: the sum of the lowest values, each
	 * multiplied by its weight, for each rubric at most 0.
	 */
	public static BigDecimal minSum(List<Criterion> criteria) {
		Map<String, Double> byRubric = new LinkedHashMap<>();
		for (Criterion criterion : criteria) {
			String rubricId = criterion.rubricId() == null ? "" : criterion.rubricId();
			double min = criterion.scaleOrDefault().min() * criterion.weightOrDefault();
			byRubric.merge(rubricId, Double.valueOf(min), Double::sum);
		}
		double sum = 0.0d;
		for (Double rubricMin : byRubric.values()) {
			sum += Math.min(0.0d, rubricMin.doubleValue());
		}
		return BigDecimal.valueOf(sum);
	}

	/**
	 * Writes the minimum and the maximum of the score into the configuration,
	 * as the course element "Task" does when its form changes: with a score,
	 * from the rubric of the stored scenario; without a score, none. The
	 * cut value stays.
	 *
	 * @return true if the configuration changed
	 */
	public static boolean updateMinMax(ModuleConfiguration config) {
		Object oldMin = config.get(CommTrainerConfig.CONFIG_KEY_SCORE_MIN);
		Object oldMax = config.get(CommTrainerConfig.CONFIG_KEY_SCORE_MAX);
		ScoreRange minMax = isScoring(config) ? calculateMinMax(config) : null;
		if (minMax == null) {
			config.remove(CommTrainerConfig.CONFIG_KEY_SCORE_MIN);
			config.remove(CommTrainerConfig.CONFIG_KEY_SCORE_MAX);
		} else {
			config.set(CommTrainerConfig.CONFIG_KEY_SCORE_MIN, minMax.getMin());
			config.set(CommTrainerConfig.CONFIG_KEY_SCORE_MAX, minMax.getMax());
		}
		return !java.util.Objects.equals(oldMin, config.get(CommTrainerConfig.CONFIG_KEY_SCORE_MIN))
				|| !java.util.Objects.equals(oldMax, config.get(CommTrainerConfig.CONFIG_KEY_SCORE_MAX));
	}

	/**
	 * @return The points that count: the correction of a coach if there is
	 *         one, else the points of the AI. <code>null</code> for a run
	 *         without evaluation.
	 */
	public static BigDecimal effectivePoints(CommTrainerRun run) {
		if (run == null) {
			return null;
		}
		return run.getCorrectedPoints() != null ? run.getCorrectedPoints() : run.getPoints();
	}

	/**
	 * @return true for a run that has a score: an evaluated run with points
	 */
	public static boolean hasScore(CommTrainerRun run) {
		return run != null && run.getState() == CommTrainerRunState.EVALUATED && effectivePoints(run) != null;
	}

	/**
	 * @param config The configuration of the course element
	 * @param points The points of the run, the sum of its rubric
	 * @param criteria The criteria that the run was scored with
	 * @return The score, within the minimum and the maximum of the course
	 *         element, <code>null</code> without points
	 */
	public static Float score(ModuleConfiguration config, BigDecimal points, List<Criterion> criteria) {
		if (points == null) {
			return null;
		}
		List<Criterion> rows = criteria == null ? List.of() : criteria;
		BigDecimal base = base(points, CommTrainerPoints.maxSum(rows), rows, isAverage(config));
		float score = toFloat(base.multiply(getScale(config))).floatValue();
		Object min = config.get(CommTrainerConfig.CONFIG_KEY_SCORE_MIN);
		Object max = config.get(CommTrainerConfig.CONFIG_KEY_SCORE_MAX);
		if (max instanceof Float maxScore && score > maxScore.floatValue()) {
			score = maxScore.floatValue();
		}
		if (min instanceof Float minScore && score < minScore.floatValue()) {
			score = minScore.floatValue();
		}
		return Float.valueOf(score);
	}

	/**
	 * @return Passed for a score from the cut value on, <code>null</code>
	 *         without a cut value or without a score
	 */
	public static Boolean passed(ModuleConfiguration config, Float score) {
		Float cut = getCutValue(config);
		if (cut == null || score == null) {
			return null;
		}
		return Boolean.valueOf(score.floatValue() >= cut.floatValue());
	}

	private static BigDecimal base(BigDecimal points, BigDecimal maxSum, List<Criterion> criteria, boolean average) {
		if (!average) {
			return points;
		}
		if (maxSum.signum() == 0) {
			return BigDecimal.ZERO;
		}
		// points * (sum of the highest values / rows) / maxSum, without the rounded average
		BigDecimal highest = BigDecimal.ZERO;
		for (Criterion criterion : criteria) {
			highest = highest.add(BigDecimal.valueOf(criterion.scaleOrDefault().max()));
		}
		return points.multiply(highest)
				.divide(maxSum.multiply(BigDecimal.valueOf(criteria.size())), 10, RoundingMode.HALF_UP);
	}

	/**
	 * A score for the user interface, rounded as the assessment of a course
	 * rounds it (<code>AssessmentHelper.getRoundedScore(Float)</code>).
	 *
	 * @param score The score
	 * @return The rounded score, <code>null</code> without a score
	 */
	public static String formatScore(Float score) {
		if (score == null) {
			return null;
		}
		synchronized (SCORE_FORMAT) {
			return SCORE_FORMAT.format(score);
		}
	}

	/**
	 * The lowest and the highest score of the course element.
	 *
	 * @param min The lowest score
	 * @param max The highest score
	 */
	public record ScoreRange(Float min, Float max) {

		public Float getMin() {
			return min;
		}

		public Float getMax() {
			return max;
		}
	}

	private static Float toFloat(BigDecimal value) {
		return Float.valueOf(value.setScale(SCALE, RoundingMode.HALF_UP).floatValue());
	}
}
