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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.RubricScale;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation.CriterionFeedback;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;

/**
 * The points of an evaluation, with the arithmetic of the forms module
 * (<code>MSServiceImpl</code>, the score of an evaluation form in the course
 * elements "Task" and "Assessment"): the value of a criterion is the value
 * of its level on the scale of its row ({@link RubricScale}).
 * <ul>
 * <li>Sum: the sum of the values of the rated criteria, each multiplied by
 * the weight of its row. The most points: the sum of the highest values,
 * each multiplied by its weight.</li>
 * <li>The highest average: the average of the highest values of all
 * criteria, the range of the score as average, see {@link CommTrainerScoring}.</li>
 * </ul>
 * A criterion without a level (not observable or withdrawn) counts nothing,
 * as a row without an answer in a form.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class CommTrainerPoints {

	/** The scale of the stored points, as the score of an assessment entry */
	private static final int SCALE = 3;

	private CommTrainerPoints() {
		//
	}

	/**
	 * @return The sum of the weighted values of the rated criteria, 0 if no
	 *         criterion is rated
	 */
	public static BigDecimal sum(List<Criterion> criteria, CommTrainerEvaluation evaluation) {
		Map<String, CriterionFeedback> feedbacks = feedbacks(evaluation);
		double sum = 0.0d;
		for (Criterion criterion : criteria) {
			Double value = value(criterion, feedbacks.get(key(criterion.id())));
			if (value != null) {
				sum += value.doubleValue() * criterion.weightOrDefault();
			}
		}
		return round(sum);
	}

	/**
	 * @return The sum of the weighted highest values of the criteria
	 */
	public static BigDecimal maxSum(List<Criterion> criteria) {
		double max = 0.0d;
		for (Criterion criterion : criteria) {
			max += criterion.scaleOrDefault().max() * criterion.weightOrDefault();
		}
		return round(max);
	}

	/**
	 * @return The average of the highest values of the criteria, 0 without criteria
	 */
	public static BigDecimal maxAverage(List<Criterion> criteria) {
		if (criteria.isEmpty()) {
			return round(0.0d);
		}
		double sum = 0.0d;
		for (Criterion criterion : criteria) {
			sum += criterion.scaleOrDefault().max();
		}
		return round(sum / criteria.size());
	}

	/**
	 * @return The value of the level of the feedback on the scale of the
	 *         criterion, <code>null</code> without a level
	 */
	public static Double value(Criterion criterion, CriterionFeedback feedback) {
		if (feedback == null || feedback.level() == null) {
			return null;
		}
		return criterion.scaleOrDefault().value(feedback.level().intValue());
	}

	/**
	 * @return The values of the criteria in their order, <code>null</code>
	 *         for a criterion without a level, as {@link #sum(List, CommTrainerEvaluation)}
	 *         finds them
	 */
	public static List<Double> values(List<Criterion> criteria, CommTrainerEvaluation evaluation) {
		Map<String, CriterionFeedback> feedbacks = feedbacks(evaluation);
		List<Double> values = new ArrayList<>(criteria.size());
		for (Criterion criterion : criteria) {
			values.add(value(criterion, feedbacks.get(key(criterion.id()))));
		}
		return values;
	}

	private static Map<String, CriterionFeedback> feedbacks(CommTrainerEvaluation evaluation) {
		Map<String, CriterionFeedback> feedbacks = new HashMap<>();
		if (evaluation != null) {
			for (CriterionFeedback feedback : evaluation.criteria()) {
				if (feedback != null && feedback.criterionId() != null) {
					feedbacks.putIfAbsent(key(feedback.criterionId()), feedback);
				}
			}
		}
		return feedbacks;
	}

	private static String key(String id) {
		return id == null ? "" : id.trim().toUpperCase(Locale.ROOT);
	}

	private static BigDecimal round(double value) {
		return BigDecimal.valueOf(value).setScale(SCALE, RoundingMode.HALF_UP);
	}
}
