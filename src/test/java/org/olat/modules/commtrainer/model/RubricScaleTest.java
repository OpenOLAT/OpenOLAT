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
package org.olat.modules.commtrainer.model;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.Test;

/**
 * The scale of a rubric row: the values of the steps by the scale type of
 * the forms, the level as index from the lowest value, the mapping of a
 * value of the model to a level. Plain unit test.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class RubricScaleTest {

	@Test
	public void values_perScaleType() {
		assertThat(scale(4, "zeroToMax").values()).containsExactly(0d, 1d, 2d, 3d);
		assertThat(scale(4, "oneToMax").values()).containsExactly(1d, 2d, 3d, 4d);
		assertThat(scale(4, "maxToOne").values()).containsExactly(1d, 2d, 3d, 4d);
		assertThat(scale(4, "maxToZero").values()).containsExactly(0d, 1d, 2d, 3d);
		assertThat(scale(5, "zeroBallanced").values()).containsExactly(-2d, -1d, 0d, 1d, 2d);
		assertThat(scale(4, "zeroBallanced").values()).containsExactly(-1.5d, -0.5d, 0.5d, 1.5d);
	}

	@Test
	public void ascendingAndDefault() {
		assertThat(scale(4, "oneToMax").isAscending()).isTrue();
		assertThat(scale(4, "maxToOne").isAscending()).isFalse();
		// an unknown or missing scale type is the default of the forms
		assertThat(scale(3, "unknown").values()).containsExactly(1d, 2d, 3d);
		assertThat(scale(3, null).values()).containsExactly(1d, 2d, 3d);
		assertThat(RubricScale.ofLevels(4)).isEqualTo(scale(4, "zeroToMax"));
	}

	@Test
	public void valueMinMax() {
		RubricScale scale = scale(5, "oneToMax");
		assertThat(scale.value(0)).isEqualTo(1d);
		assertThat(scale.value(4)).isEqualTo(5d);
		assertThat(scale.value(5)).isNull();
		assertThat(scale.value(-1)).isNull();
		assertThat(scale.min()).isEqualTo(1d);
		assertThat(scale.max()).isEqualTo(5d);
		RubricScale empty = scale(0, "oneToMax");
		assertThat(empty.values()).isEmpty();
		assertThat(empty.max()).isEqualTo(0d);
	}

	/**
	 * A discrete scale takes only its own values. A continuous scale takes
	 * the nearest step inside its range.
	 */
	@Test
	public void levelOf_discreteAndContinuous() {
		RubricScale discrete = scale(5, "zeroBallanced");
		assertThat(discrete.levelOf(-2)).isEqualTo(0);
		assertThat(discrete.levelOf(1)).isEqualTo(3);
		assertThat(discrete.levelOf(0.5)).isNull();
		assertThat(discrete.levelOf(3)).isNull();
		assertThat(discrete.levelOf(Double.NaN)).isNull();

		RubricScale continuous = new RubricScale(RubricScale.TYPE_CONTINUOUS, 5, "oneToMax");
		assertThat(continuous.isContinuous()).isTrue();
		assertThat(continuous.levelOf(3.4)).isEqualTo(2);
		assertThat(continuous.levelOf(3.6)).isEqualTo(3);
		assertThat(continuous.levelOf(1)).isEqualTo(0);
		assertThat(continuous.levelOf(0.5)).isNull();
		assertThat(continuous.levelOf(5.5)).isNull();
		assertThat(continuous.levelOf(Double.POSITIVE_INFINITY)).isNull();
	}

	@Test
	public void format_wholeOrOneDecimal() {
		assertThat(RubricScale.format(3)).isEqualTo("3");
		assertThat(RubricScale.format(-2)).isEqualTo("-2");
		assertThat(RubricScale.format(1.5)).isEqualTo("1.5");
		assertThat(RubricScale.format(2.25)).isEqualTo("2.3");
	}

	private static RubricScale scale(int steps, String scaleType) {
		return new RubricScale(RubricScale.TYPE_DISCRETE, steps, scaleType);
	}
}
