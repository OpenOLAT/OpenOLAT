/**
 * <a href="http://www.openolat.org">
 * OpenOLAT - Online Learning and Training</a><br>
 * <p>
 * Licensed under the Apache License, Version 2.0 (the "License"); <br>
 * you may not use this file except in compliance with the License.<br>
 * You may obtain a copy of the License at the
 * <a href="http://www.apache.org/licenses/LICENSE-2.0">Apache homepage</a>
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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import org.olat.core.commons.services.ai.conversation.MarkupFilter;
import org.olat.core.util.StringHelper;
import org.olat.core.util.filter.FilterFactory;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.CommTrainerConfig;
import org.olat.modules.commtrainer.manager.ScenarioResolver.ResolvedScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario.FacilitatorBriefing;
import org.olat.modules.commtrainer.model.RubricScale;
import org.olat.modules.forms.model.xml.Form;
import org.olat.modules.forms.model.xml.Rubric;
import org.olat.modules.forms.model.xml.Rubric.SliderType;
import org.olat.modules.forms.model.xml.ScaleType;
import org.olat.modules.forms.model.xml.Slider;
import org.olat.modules.forms.model.xml.StepLabel;

/**
 * The rubrics of the form of the evaluation (a learning resource of the type
 * form) and their snapshot in the module configuration of the course element.
 * <p>
 * The form holds the rubrics of the evaluation and nothing else that the
 * trainer reads: the other elements of the form are ignored. {@link #read(Form)}
 * reads the rows of all rubrics of the form, in the order of the form: each
 * row is one criterion. The id of a slider is the id of the criterion, the
 * label of the slider its name, the step labels its level texts from the
 * lowest to the highest value, the scale, the weight and the rubric of the
 * row come along. Every type of rubric fits: discrete with and without step
 * labels, continuous, any number of steps, every scale type and weight. A
 * form without a row or with a row that the instructions cannot take gives
 * {@link ScenarioFinding}s that tell the Author what to change in the form
 * editor.
 * <p>
 * {@link #storeSnapshot(ModuleConfiguration, CommTrainerScenario, String, Reading)}
 * copies the criteria into the stored scenario and stores the identity of
 * the snapshot: the soft key of the form and the hash of the rubrics. The
 * conversation uses only the stored scenario and never reads the form. The
 * course editor compares the hash with the form to show a changed rubric.
 * <p>
 * The texts of the form are input of the Author for the instructions of the
 * AI: they stay data, with the limits of {@link ScenarioFields}.
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class ScenarioRubric {

	/**
	 * The name of the rubric that the trainer creates for the criteria. It
	 * identifies this rubric in a form that an Author changed. The rubric
	 * shows the name nowhere, only the form editor does.
	 */
	public static final String FEEDBACK_RUBRIC_NAME = "Communication Trainer criteria";

	/** The form has no rubric with a row */
	public static final String MSG_NONE = "rubric.error.none";
	/** Too many rows, {0} the rows of the rubrics, {1} the most */
	public static final String MSG_CRITERIA_MAX = "rubric.error.criteria.max";
	/** A slider without label, {0} the position of the criterion */
	public static final String MSG_LABEL = "rubric.error.label";
	/** A label too long, {0} the position of the criterion, {1} the most characters */
	public static final String MSG_LABEL_TOO_LONG = "rubric.error.label.toolong";
	/** A step label too long, {0} the position of the criterion, {1} the step, {2} the most characters */
	public static final String MSG_LEVEL_TOO_LONG = "rubric.error.level.toolong";
	/** A slider id that is invalid or used twice, {0} the position of the criterion */
	public static final String MSG_ID = "rubric.error.id";
	/** The form cannot be read */
	public static final String MSG_UNREADABLE = "rubric.error.unreadable";
	/**
	 * HTML markup in the name or a level of a criterion, {0} the criterion,
	 * {1} the excerpt: the text of the form can hold a tag after the entities
	 * are decoded
	 */
	public static final String MSG_MARKUP = "rubric.error.markup";

	/**
	 * The ids of the sliders that OpenOlat writes (UUID) and of the models
	 * (K1). At most 56 characters: the response of the comment of a slider
	 * has the identifier id + "_comment" in a column of 64 characters.
	 */
	private static final Pattern ID_PATTERN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,55}");
	private static final Pattern WHITESPACE = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);

	/**
	 * One row of a rubric as the form has it.
	 *
	 * @param id The id of the slider
	 * @param name The label of the slider as plain text: the start label, or
	 *        the end label of a row with an end label only
	 * @param endLabel The end label of a row with two labels, else <code>null</code>
	 * @param levels The texts of the steps from the lowest to the highest
	 *        value, empty for a row without texts
	 * @param rubricId The id of the rubric
	 * @param rubricName The name of the rubric, <code>null</code> for a
	 *        rubric without a name and for {@link #FEEDBACK_RUBRIC_NAME}
	 * @param scale The scale of the rubric
	 * @param weight The weight of the slider, <code>null</code> for 1
	 */
	public record RubricCriterion(String id, String name, String endLabel, List<String> levels, String rubricId,
			String rubricName, RubricScale scale, Integer weight) {

		public RubricCriterion {
			levels = levels == null ? List.of() : List.copyOf(levels);
		}

		/**
		 * A row of the rubric that the trainer creates: discrete, one step
		 * per level, the levels 0 to n - 1 are the values.
		 */
		public RubricCriterion(String id, String name, List<String> levels) {
			this(id, name, null, levels, null, null, levels == null || levels.isEmpty() ? null
					: RubricScale.ofLevels(levels.size()), null);
		}

		/**
		 * @return The criterion of the row with the settings that the form
		 *         cannot hold
		 */
		public Criterion toCriterion(String description, boolean focus, boolean spelling, boolean reaction,
				List<Integer> minFindings) {
			RubricScale rowScale = scale == null ? RubricScale.ofLevels(levels.isEmpty() ? 4 : levels.size()) : scale;
			// the numbers of findings belong to the levels: other levels drop them
			List<Integer> findings = spelling && minFindings != null && minFindings.size() == rowScale.steps()
					? minFindings : null;
			return new Criterion(id, name, description, focus, levels, spelling, reaction, findings, endLabel,
					rubricId, rubricName, rowScale, weight);
		}
	}

	/**
	 * The criteria of the rubrics and the requirements that the form misses.
	 *
	 * @param criteria The criteria that could be read, in the order of the form
	 * @param findings The requirements that the form misses, empty for a usable form
	 */
	public record Reading(List<RubricCriterion> criteria, List<ScenarioFinding> findings) {

		public Reading {
			criteria = List.copyOf(criteria);
			findings = List.copyOf(findings);
		}

		public boolean isUsable() {
			return findings.isEmpty();
		}

		/**
		 * @return The hash of the snapshot of the rubrics
		 */
		public String hash() {
			return ScenarioRubric.hash(criteria);
		}
	}

	private ScenarioRubric() {
		//
	}

	/**
	 * @param form The form, <code>null</code> if it cannot be read
	 * @return The rows of all rubrics of the form and the requirements that
	 *         the rubrics miss
	 */
	public static Reading read(Form form) {
		List<ScenarioFinding> findings = new ArrayList<>();
		if (form == null || form.getElements() == null) {
			findings.add(finding(MSG_UNREADABLE));
			return new Reading(List.of(), findings);
		}
		List<Rubric> rubrics = form.getElements().stream()
				.filter(Rubric.class::isInstance)
				.map(Rubric.class::cast)
				.toList();
		int rows = rubrics.stream().mapToInt(r -> r.getSliders() == null ? 0 : r.getSliders().size()).sum();
		if (rows == 0) {
			findings.add(finding(MSG_NONE));
			return new Reading(List.of(), findings);
		}
		if (rows > ScenarioFields.MAX_CRITERIA) {
			findings.add(finding(MSG_CRITERIA_MAX, rows, ScenarioFields.MAX_CRITERIA));
		}

		List<RubricCriterion> criteria = new ArrayList<>(rows);
		Set<String> ids = new HashSet<>();
		int position = 0;
		for (Rubric rubric : rubrics) {
			RubricScale scale = scale(rubric);
			List<Integer> stepOrder = stepOrder(rubric);
			boolean discrete = !scale.isContinuous();
			String rubricName = rubricName(rubric);
			if (rubricName != null) {
				addMarkupFinding(rubricName, position + 1, findings);
			}
			for (Slider slider : rubric.getSliders() == null ? List.<Slider>of() : rubric.getSliders()) {
				position++;
				String id = slider == null ? null : slider.getId();
				if (id == null || !ID_PATTERN.matcher(id).matches() || !ids.add(id)) {
					findings.add(finding(MSG_ID, position));
				}
				String startLabel = slider == null ? "" : plainText(slider.getStartLabel());
				String endLabel = slider == null ? "" : plainText(slider.getEndLabel());
				String name = startLabel.isEmpty() ? endLabel : startLabel;
				String end = startLabel.isEmpty() || endLabel.isEmpty() ? null : endLabel;
				checkLabel(name, position, findings);
				if (end != null) {
					checkLabel(end, position, findings);
				}
				List<String> levels = discrete ? levels(rubric, slider, stepOrder, position, findings) : List.of();
				Integer weight = slider == null ? null : slider.getWeight();
				criteria.add(new RubricCriterion(id, name, end, levels, rubric.getId(), rubricName, scale, weight));
			}
		}
		return new Reading(criteria, findings);
	}

	private static void checkLabel(String label, int position, List<ScenarioFinding> findings) {
		if (label.isEmpty()) {
			findings.add(finding(MSG_LABEL, position));
		} else if (label.length() > ScenarioFields.MAX_CRITERION_NAME_LENGTH) {
			findings.add(finding(MSG_LABEL_TOO_LONG, position, ScenarioFields.MAX_CRITERION_NAME_LENGTH));
		} else {
			addMarkupFinding(label, position, findings);
		}
	}

	/**
	 * The texts of the steps of a discrete row, from the lowest to the
	 * highest value: the step label of the slider if the rubric has them,
	 * else the label of the column of the rubric.
	 *
	 * @return The texts, empty if no step has a text
	 */
	private static List<String> levels(Rubric rubric, Slider slider, List<Integer> stepOrder, int position,
			List<ScenarioFinding> findings) {
		List<String> levels = new ArrayList<>(stepOrder.size());
		boolean any = false;
		for (Integer step : stepOrder) {
			String column = stepLabel(rubric.getStepLabels(), step.intValue());
			String row = slider != null && rubric.isSliderStepLabelsEnabled()
					? stepLabel(slider.getStepLabels(), step.intValue()) : "";
			// the step that the form editor shows, starting with 1
			int shownStep = step.intValue() + 1;
			for (String text : List.of(column, row)) {
				if (text.length() > ScenarioFields.MAX_LEVEL_LENGTH) {
					findings.add(finding(MSG_LEVEL_TOO_LONG, position, shownStep, ScenarioFields.MAX_LEVEL_LENGTH));
				} else if (!text.isEmpty()) {
					addMarkupFinding(text, position, findings);
				}
			}
			String level = row.isEmpty() ? column : row;
			any |= !level.isEmpty();
			levels.add(level);
		}
		return any ? levels : List.of();
	}

	/**
	 * @return The scale of the rubric: the type of the slider, the steps and
	 *         the scale type
	 */
	static RubricScale scale(Rubric rubric) {
		SliderType type = rubric.getSliderType() == null ? SliderType.discrete : rubric.getSliderType();
		ScaleType scaleType = rubric.getScaleType() == null ? ScaleType.oneToMax : rubric.getScaleType();
		return new RubricScale(type == SliderType.continuous ? RubricScale.TYPE_CONTINUOUS : type.name(),
				Math.max(1, rubric.getSteps()), scaleType.name());
	}

	/**
	 * @return The name of the rubric, <code>null</code> for a rubric without
	 *         a name and for the rubric that the trainer creates
	 */
	private static String rubricName(Rubric rubric) {
		String name = oneLine(rubric.getName());
		return name.isEmpty() || FEEDBACK_RUBRIC_NAME.equals(name) ? null : name;
	}

	/**
	 * @return The indexes of the steps from the lowest to the highest value
	 *         of the scale of the rubric
	 */
	private static List<Integer> stepOrder(Rubric rubric) {
		int steps = Math.max(0, rubric.getSteps());
		ScaleType scaleType = rubric.getScaleType() == null ? ScaleType.oneToMax : rubric.getScaleType();
		return IntStream.range(0, steps).boxed()
				.sorted(Comparator.comparingDouble(i -> scaleType.getStepValue(steps, i.intValue() + 1.0d)))
				.toList();
	}

	private static String stepLabel(List<StepLabel> labels, int index) {
		if (labels == null || index >= labels.size() || labels.get(index) == null) {
			return "";
		}
		return oneLine(labels.get(index).getLabel());
	}

	/**
	 * The label of a slider is HTML of the rich text editor.
	 */
	private static String plainText(String html) {
		if (!StringHelper.containsNonWhitespace(html)) {
			return "";
		}
		return oneLine(FilterFactory.getHtmlTagAndDescapingFilter().filter(html));
	}

	/**
	 * Each text is one line in the instructions of the AI.
	 */
	private static String oneLine(String text) {
		return text == null ? "" : WHITESPACE.matcher(text).replaceAll(" ").strip();
	}

	/**
	 * A form with HTML markup in a criterion is not usable: the label filter
	 * decodes the entities, thus "&amp;lt;b&amp;gt;" becomes a tag.
	 */
	private static void addMarkupFinding(String text, int position, List<ScenarioFinding> findings) {
		MarkupFilter.Match markup = MarkupFilter.find(text);
		if (markup != null) {
			findings.add(finding(MSG_MARKUP, position, InstructionInputGuard.excerpt(markup.text())));
		}
	}

	private static ScenarioFinding finding(String messageKey, Object... args) {
		return ScenarioFinding.of(ScenarioFields.CRITERIA, messageKey, args);
	}

	/**
	 * The hash of the content of the rubrics that the snapshot copies: per
	 * row the id, the labels, the level texts, the rubric, the scale and the
	 * weight. Each text is written with its length, thus two different
	 * rubrics never give the same input.
	 *
	 * @param criteria The rows of the rubrics
	 * @return The SHA-256, 64 lower case hex digits
	 */
	public static String hash(List<RubricCriterion> criteria) {
		StringBuilder sb = new StringBuilder(1024);
		sb.append(criteria.size()).append('\n');
		for (RubricCriterion criterion : criteria) {
			appendText(sb, criterion.id());
			appendText(sb, criterion.name());
			appendText(sb, criterion.endLabel());
			sb.append(criterion.levels().size()).append('\n');
			for (String level : criterion.levels()) {
				appendText(sb, level);
			}
			appendText(sb, criterion.rubricId());
			appendText(sb, criterion.rubricName());
			RubricScale scale = criterion.scale();
			appendText(sb, scale == null ? null : scale.type());
			appendText(sb, scale == null ? null : Integer.toString(scale.steps()));
			appendText(sb, scale == null ? null : scale.scaleType());
			appendText(sb, criterion.weight() == null ? null : criterion.weight().toString());
		}
		return ScenarioJson.hash(sb.toString());
	}

	private static void appendText(StringBuilder sb, String text) {
		String value = text == null ? "" : text;
		sb.append(value.length()).append(':').append(value).append('\n');
	}

	/**
	 * The criteria of the rubrics with the settings that the form cannot
	 * hold: a criterion with the id of a criterion of the settings keeps its
	 * description, focus and kind, and its <code>minFindings</code> if the
	 * number of levels did not change; a new criterion gets an empty
	 * description and no focus. A criterion that is no longer in the rubrics
	 * loses its settings.
	 *
	 * @param rubric The rows of the rubrics
	 * @param settings The criteria with the settings, the first criterion of an id wins
	 * @return The criteria in the order of the form
	 */
	public static List<Criterion> merge(List<RubricCriterion> rubric, List<Criterion> settings) {
		Map<String, Criterion> byId = new LinkedHashMap<>();
		if (settings != null) {
			for (Criterion criterion : settings) {
				if (criterion != null && criterion.id() != null) {
					byId.putIfAbsent(criterion.id(), criterion);
				}
			}
		}
		List<Criterion> merged = new ArrayList<>(rubric.size());
		for (RubricCriterion criterion : rubric) {
			Criterion current = byId.get(criterion.id());
			if (current == null) {
				merged.add(criterion.toCriterion("", false, false, false, null));
			} else {
				merged.add(criterion.toCriterion(current.description(), current.focus(), current.spelling(),
						current.reaction(), current.minFindings()));
			}
		}
		return merged;
	}

	/**
	 * @return The scenario with other criteria
	 */
	public static CommTrainerScenario withCriteria(CommTrainerScenario s, List<Criterion> criteria) {
		return new CommTrainerScenario(s.modelKey(), s.language(), s.title(), s.communicationModel(),
				s.setting(), s.learnerBriefing(), s.conversationGoal(), s.successConditions(), s.simulatedPerson(),
				s.facilitatorBriefing(), s.frame(), criteria, s.medium(), s.email());
	}

	/**
	 * @return The scenario with another briefing of the Facilitator
	 */
	public static CommTrainerScenario withBriefing(CommTrainerScenario s, FacilitatorBriefing briefing) {
		return new CommTrainerScenario(s.modelKey(), s.language(), s.title(), s.communicationModel(),
				s.setting(), s.learnerBriefing(), s.conversationGoal(), s.successConditions(), s.simulatedPerson(),
				briefing, s.frame(), s.criteria(), s.medium(), s.email());
	}

	/**
	 * Selects the form and copies the criteria of its rubric into the stored
	 * scenario, with the settings of the criteria of the scenario. The store
	 * generates the instructions, see
	 * {@link ScenarioResolver#store(ModuleConfiguration, CommTrainerScenario)}.
	 * The caller fires the change of the course element.
	 *
	 * @param config The module configuration of the course element
	 * @param scenario The scenario of the course element
	 * @param formSoftkey The soft key of the form
	 * @param reading The usable rubric of the form
	 * @return The stored scenario
	 */
	public static CommTrainerScenario storeSnapshot(ModuleConfiguration config, CommTrainerScenario scenario,
			String formSoftkey, Reading reading) {
		if (!reading.isUsable()) {
			throw new IllegalArgumentException("Communication Trainer: a rubric with findings cannot be stored");
		}
		CommTrainerScenario stored = withCriteria(scenario, merge(reading.criteria(), scenario.criteria()));
		setFormReference(config, formSoftkey);
		config.setStringValue(CommTrainerConfig.CONFIG_KEY_RUBRIC_SOFTKEY, formSoftkey);
		config.setStringValue(CommTrainerConfig.CONFIG_KEY_RUBRIC_HASH, reading.hash());
		ScenarioResolver.store(config, stored);
		return stored;
	}

	/**
	 * @return true if the snapshot of the configuration was taken from this
	 *         form, its rubric did not change since and every criterion of
	 *         the stored scenario has the data of its rubric row, see
	 *         {@link #hasRubricData(CommTrainerScenario)}
	 */
	public static boolean isSnapshotCurrent(ModuleConfiguration config, String formSoftkey, Reading reading) {
		if (formSoftkey == null || !reading.isUsable()
				|| !formSoftkey.equals(config.getStringValue(CommTrainerConfig.CONFIG_KEY_RUBRIC_SOFTKEY))
				|| !reading.hash().equals(config.getStringValue(CommTrainerConfig.CONFIG_KEY_RUBRIC_HASH))) {
			return false;
		}
		ResolvedScenario resolved = ScenarioResolver.resolve(config);
		return !resolved.isAvailable() || hasRubricData(resolved.scenario());
	}

	/**
	 * A scenario of an earlier prototype has criteria without the id and the
	 * scale of their rubric row: the points cannot be computed until
	 * "Update from form" takes the rubric again.
	 *
	 * @return true if every criterion has the id and the scale of its rubric row
	 */
	public static boolean hasRubricData(CommTrainerScenario scenario) {
		if (scenario == null || scenario.criteria() == null) {
			return true;
		}
		return scenario.criteria().stream()
				.allMatch(criterion -> criterion != null && criterion.rubricId() != null && criterion.scale() != null);
	}

	/**
	 * @return The soft key of the selected form, <code>null</code> without one
	 */
	public static String getFormSoftkey(ModuleConfiguration config) {
		String softkey = config == null ? null : config.getStringValue(CommTrainerConfig.CONFIG_KEY_FORM_SOFTKEY);
		return StringHelper.containsNonWhitespace(softkey) ? softkey : null;
	}

	/**
	 * Selects a form. The snapshot stays until the Author updates it.
	 */
	public static void setFormReference(ModuleConfiguration config, String formSoftkey) {
		config.setStringValue(CommTrainerConfig.CONFIG_KEY_FORM_SOFTKEY, formSoftkey);
	}

	/**
	 * Replaces the form by a copy of it, for example the form of an imported
	 * course: a snapshot of the old form becomes the snapshot of the copy.
	 * The course editor still compares the rubric of the copy with the hash.
	 */
	public static void replaceFormReference(ModuleConfiguration config, String formSoftkey) {
		String previous = getFormSoftkey(config);
		setFormReference(config, formSoftkey);
		if (previous != null && previous.equals(config.getStringValue(CommTrainerConfig.CONFIG_KEY_RUBRIC_SOFTKEY))) {
			config.setStringValue(CommTrainerConfig.CONFIG_KEY_RUBRIC_SOFTKEY, formSoftkey);
		}
	}

	/**
	 * Removes the form and the identity of the snapshot. The criteria stay
	 * in the scenario.
	 */
	public static void removeFormReference(ModuleConfiguration config) {
		config.remove(CommTrainerConfig.CONFIG_KEY_FORM_SOFTKEY);
		config.remove(CommTrainerConfig.CONFIG_KEY_RUBRIC_SOFTKEY);
		config.remove(CommTrainerConfig.CONFIG_KEY_RUBRIC_HASH);
	}
}
