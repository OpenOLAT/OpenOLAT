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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.olat.modules.forms.model.xml.ScaleType;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * The scale of one row of a rubric of the form, as the form defines it: the
 * type of the slider, the number of steps and the scale type. The value of a
 * step is the value that the forms module computes for it
 * ({@link ScaleType#getStepValue(int, double)} of step 1 to
 * <code>steps</code>), the value that its statistics and the score of the
 * course element "Task" sum up.
 * <p>
 * The trainer addresses a step by its level: the index of the step in the
 * order of the values, from 0 for the lowest value to <code>steps - 1</code>
 * for the highest value. The level texts of a criterion follow the same
 * order. A continuous slider has the steps of the form (100 by default) and
 * no level texts.
 *
 * @param type The type of the slider of the forms module, for example
 *        <code>discrete</code> or <code>continuous</code>
 * @param steps The number of steps, 1 or more
 * @param scaleType The name of the {@link ScaleType}, <code>null</code> for
 *        <code>oneToMax</code> as the forms module reads it
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public record RubricScale(String type, int steps, String scaleType) {

	public static final String TYPE_DISCRETE = "discrete";
	public static final String TYPE_CONTINUOUS = "continuous";

	/** Two values closer than this are the same value */
	private static final double EPSILON = 1e-6d;

	/**
	 * The scale of a criterion without a form: discrete, the levels 0 to
	 * <code>levels - 1</code> are the values. The form that the trainer
	 * creates for such criteria has the same scale.
	 *
	 * @param levels The number of levels, 1 or more
	 * @return The scale
	 */
	public static RubricScale ofLevels(int levels) {
		return new RubricScale(TYPE_DISCRETE, levels, ScaleType.zeroToMax.name());
	}

	/**
	 * @return true for a continuous slider: the AI gives any value of the
	 *         range, the trainer takes the nearest step
	 */
	@JsonIgnore
	public boolean isContinuous() {
		return TYPE_CONTINUOUS.equals(type);
	}

	/**
	 * @return true if the first step of the row (the left end, the label of
	 *         the start) has the lowest value
	 */
	@JsonIgnore
	public boolean isAscending() {
		ScaleType t = scaleTypeOrDefault();
		int n = Math.max(1, steps);
		return t.getStepValue(n, 1) <= t.getStepValue(n, n);
	}

	/**
	 * @return The scale type, <code>oneToMax</code> for an unknown name
	 */
	public ScaleType scaleTypeOrDefault() {
		if (scaleType != null) {
			for (ScaleType t : ScaleType.values()) {
				if (t.name().equals(scaleType)) {
					return t;
				}
			}
		}
		return ScaleType.oneToMax;
	}

	/**
	 * @return The values of the steps from the lowest to the highest, one
	 *         per level
	 */
	public List<Double> values() {
		int n = Math.max(0, steps);
		ScaleType t = scaleTypeOrDefault();
		List<Double> values = new ArrayList<>(n);
		for (int step = 1; step <= n; step++) {
			values.add(Double.valueOf(t.getStepValue(n, step)));
		}
		Collections.sort(values);
		return values;
	}

	/**
	 * @param level The level, 0 for the lowest value
	 * @return The value of the level, <code>null</code> if the scale has no
	 *         such level
	 */
	public Double value(int level) {
		List<Double> values = values();
		return level < 0 || level >= values.size() ? null : values.get(level);
	}

	/**
	 * @return The lowest value, 0 for a scale without steps
	 */
	public double min() {
		List<Double> values = values();
		return values.isEmpty() ? 0.0d : values.get(0).doubleValue();
	}

	/**
	 * @return The highest value, 0 for a scale without steps
	 */
	public double max() {
		List<Double> values = values();
		return values.isEmpty() ? 0.0d : values.get(values.size() - 1).doubleValue();
	}

	/**
	 * The level of a value that the AI gave. A discrete scale takes only the
	 * value of a step. A continuous scale takes a value of its range and
	 * gives the level of the nearest step.
	 *
	 * @param value The value
	 * @return The level, <code>null</code> for a value that the scale does not have
	 */
	public Integer levelOf(double value) {
		List<Double> values = values();
		if (values.isEmpty() || Double.isNaN(value) || Double.isInfinite(value)) {
			return null;
		}
		if (isContinuous()) {
			if (value < min() - EPSILON || value > max() + EPSILON) {
				return null;
			}
			int nearest = 0;
			for (int i = 1; i < values.size(); i++) {
				if (Math.abs(values.get(i).doubleValue() - value) < Math.abs(values.get(nearest).doubleValue() - value)) {
					nearest = i;
				}
			}
			return Integer.valueOf(nearest);
		}
		for (int i = 0; i < values.size(); i++) {
			if (Math.abs(values.get(i).doubleValue() - value) < EPSILON) {
				return Integer.valueOf(i);
			}
		}
		return null;
	}

	/**
	 * @param value A value of the scale
	 * @return The value as text: a whole number without decimals, else with
	 *         one decimal, for example <code>2</code> or <code>-1.5</code>
	 */
	public static String format(double value) {
		if (Math.abs(value - Math.rint(value)) < EPSILON) {
			return Long.toString(Math.round(value));
		}
		return String.format(java.util.Locale.ROOT, "%.1f", Double.valueOf(value));
	}
}
