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
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation.CriterionFeedback;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.RubricScale;

/**
 * The points of an evaluation with the arithmetic of the forms: the sum of
 * weight times value, the maximum of weight times the highest value, the
 * average of the highest values. A row without a level gives no points. Plain unit test.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerPointsTest {

	private static final RubricScale ZERO_TO_THREE = RubricScale.ofLevels(4);
	private static final RubricScale ONE_TO_FIVE = new RubricScale(RubricScale.TYPE_DISCRETE, 5, "oneToMax");

	private final List<Criterion> criteria = List.of(
			criterion("K1", ZERO_TO_THREE, null),
			criterion("K2", ONE_TO_FIVE, Integer.valueOf(2)),
			criterion("K3", ZERO_TO_THREE, Integer.valueOf(3)));

	@Test
	public void sumAndMax_weighted() {
		// K1 level 2 = value 2, K2 level 4 = value 5 times 2, K3 level 1 = value 1 times 3
		CommTrainerEvaluation evaluation = evaluation(feedback("K1", 2), feedback("K2", 4), feedback("K3", 1));

		assertThat(CommTrainerPoints.sum(criteria, evaluation)).isEqualByComparingTo("15");
		assertThat(CommTrainerPoints.maxSum(criteria)).isEqualByComparingTo("22");
	}

	@Test
	public void maxAverage_ofTheHighestValues() {
		assertThat(CommTrainerPoints.maxAverage(criteria)).isEqualByComparingTo(new BigDecimal("3.667"));
		assertThat(CommTrainerPoints.maxAverage(List.of())).isEqualByComparingTo("0");
	}

	/**
	 * A row that is not observable, a missing row and an unknown id give no
	 * points. The ids match without case.
	 */
	@Test
	public void sum_unratedMissingAndUnknownRows() {
		CommTrainerEvaluation evaluation = evaluation(feedback("k2", 0), feedback("K3", null), feedback("K9", 3));

		assertThat(CommTrainerPoints.sum(criteria, evaluation)).isEqualByComparingTo("2");
		assertThat(CommTrainerPoints.sum(criteria, null)).isEqualByComparingTo("0");
		assertThat(CommTrainerPoints.value(criteria.get(1), feedback("K2", 7))).isNull();
		assertThat(CommTrainerPoints.value(criteria.get(1), null)).isNull();
	}

	/**
	 * A negative scale gives negative points: the arithmetic of the forms.
	 */
	@Test
	public void sum_negativeScale() {
		List<Criterion> balanced = List.of(criterion("K1", new RubricScale(RubricScale.TYPE_DISCRETE, 5, "zeroBallanced"), null));

		assertThat(CommTrainerPoints.sum(balanced, evaluation(feedback("K1", 0)))).isEqualByComparingTo("-2");
		assertThat(CommTrainerPoints.maxSum(balanced)).isEqualByComparingTo("2");
	}

	private static Criterion criterion(String id, RubricScale scale, Integer weight) {
		return new Criterion(id, id, "", false, List.of(), false, false, null, null, "r1", null, scale, weight);
	}

	private static CriterionFeedback feedback(String id, Integer level) {
		return new CriterionFeedback(id, id, level, "", "", "", null, "", "", false);
	}

	private static CommTrainerEvaluation evaluation(CriterionFeedback... feedbacks) {
		return new CommTrainerEvaluation("", List.of(feedbacks), "", "");
	}
}
