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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.Test;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.CommTrainerConfig;
import org.olat.modules.commtrainer.manager.ScenarioRubric.Reading;
import org.olat.modules.commtrainer.manager.ScenarioRubric.RubricCriterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.RubricScale;
import org.olat.modules.forms.model.xml.Form;
import org.olat.modules.forms.model.xml.Rubric;
import org.olat.modules.forms.model.xml.Rubric.SliderType;
import org.olat.modules.forms.model.xml.ScaleType;
import org.olat.modules.forms.model.xml.Slider;
import org.olat.modules.forms.model.xml.StepLabel;
import org.olat.modules.forms.model.xml.Title;

/**
 * The rubrics of the form of the evaluation: the rows of all rubrics with
 * their scales and weights, the few requirements, the snapshot of the
 * criteria, the merge with the settings of the scenario and the hash that
 * shows a changed rubric. Plain unit test.
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ScenarioRubricTest {


	/**
	 * @return A usable form: the default template as rubric
	 */
	/**
	 * @return The form of the trainer, with the same id of the rubric in
	 *         every form of the test: the hash covers the rubric
	 */
	private Form form() {
		Form form = RubricFormBuilder.build(CommTrainerTestScenarios.activeListening().criteria());
		rubric(form).setId("rubric-1");
		return form;
	}

	private static Rubric rubric(Form form) {
		return (Rubric) form.getElements().stream().filter(Rubric.class::isInstance).findFirst().orElseThrow();
	}

	private static List<String> messages(Reading reading) {
		return reading.findings().stream().map(ScenarioFinding::messageKey).toList();
	}

	@Test
	public void read_usableRubric() {
		Reading reading = ScenarioRubric.read(form());
		assertThat(reading.isUsable()).isTrue();
		assertThat(reading.criteria()).extracting(RubricCriterion::id).containsExactly("K1", "K2", "K3", "K4", "K5", "K6");
		assertThat(reading.criteria().get(2).name()).isEqualTo("Gefühle erkennen");
	}

	@Test
	public void read_formWithoutRubric() {
		Form form = new Form();
		form.addElement(new Title());
		assertThat(messages(ScenarioRubric.read(form))).containsExactly(ScenarioRubric.MSG_NONE);
		assertThat(messages(ScenarioRubric.read(null))).containsExactly(ScenarioRubric.MSG_UNREADABLE);
	}

	/**
	 * All rubrics of the form give criteria, in the order of the form: each
	 * row keeps its rubric, the name of a named rubric and the scale of its
	 * rubric.
	 */
	@Test
	public void read_severalRubrics() {
		List<Criterion> criteria = CommTrainerTestScenarios.activeListening().criteria();
		Form form = form();
		Rubric second = rubric(RubricFormBuilder.build(criteria.subList(0, 2).stream()
				.map(c -> c.withId(UUID.randomUUID().toString())).toList()));
		second.setName("Sprache");
		second.setScaleType(ScaleType.oneToMax);
		form.addElement(second);

		Reading reading = ScenarioRubric.read(form);
		assertThat(reading.isUsable()).isTrue();
		assertThat(reading.criteria()).hasSize(criteria.size() + 2);
		RubricCriterion first = reading.criteria().get(0);
		RubricCriterion last = reading.criteria().get(criteria.size() + 1);
		assertThat(first.rubricId()).isEqualTo(rubric(form).getId()).isNotEqualTo(last.rubricId());
		// the rubric of the trainer has no name of its own
		assertThat(first.rubricName()).isNull();
		assertThat(last.rubricName()).isEqualTo("Sprache");
		assertThat(first.scale().values()).containsExactly(0d, 1d, 2d, 3d);
		assertThat(last.scale().values()).containsExactly(1d, 2d, 3d, 4d);
	}

	/**
	 * Every type of rubric fits: a continuous row has no step texts, a
	 * discrete slider has them.
	 */
	@Test
	public void read_everySliderType() {
		Form continuous = form();
		rubric(continuous).setSliderType(SliderType.continuous);
		Reading reading = ScenarioRubric.read(continuous);
		assertThat(reading.isUsable()).isTrue();
		assertThat(reading.criteria().get(0).levels()).isEmpty();
		assertThat(reading.criteria().get(0).scale().isContinuous()).isTrue();

		Form slider = form();
		rubric(slider).setSliderType(SliderType.discrete_slider);
		assertThat(ScenarioRubric.read(slider).isUsable()).isTrue();
		assertThat(ScenarioRubric.read(slider).criteria().get(0).levels()).hasSize(4);
	}

	/**
	 * Any number of steps fits: a step without a text has an empty text.
	 */
	@Test
	public void read_otherNumberOfSteps() {
		Form form = form();
		rubric(form).setSteps(5);
		Reading reading = ScenarioRubric.read(form);
		assertThat(reading.isUsable()).isTrue();
		assertThat(reading.criteria().get(0).scale().steps()).isEqualTo(5);
		assertThat(reading.criteria().get(0).levels()).hasSize(5).endsWith("");
	}

	/**
	 * Without the step labels of the rows, the labels of the columns of the
	 * rubric are the step texts. Comments per row are not needed.
	 */
	@Test
	public void read_withoutStepLabelsOrComments() {
		Form form = form();
		rubric(form).setSliderStepLabelsEnabled(false);
		rubric(form).setSliderCommentsEnabled(false);
		Reading reading = ScenarioRubric.read(form);
		assertThat(reading.isUsable()).isTrue();
		assertThat(reading.criteria().get(0).levels()).containsExactly("0", "1", "2", "3");
	}

	/**
	 * One row is enough, at most {@link ScenarioFields#MAX_CRITERIA} rows
	 * of all rubrics together.
	 */
	@Test
	public void read_oneAndTooManyCriteria() {
		List<Criterion> criteria = CommTrainerTestScenarios.activeListening().criteria();
		assertThat(ScenarioRubric.read(RubricFormBuilder.build(criteria.subList(0, 1))).isUsable()).isTrue();

		List<Criterion> many = new ArrayList<>();
		for (int i = 0; i < ScenarioFields.MAX_CRITERIA + 1; i++) {
			Criterion c = criteria.get(i % criteria.size());
			many.add(new Criterion("C" + i, c.name(), c.description(), false, c.levels(), false, false, null));
		}
		assertThat(ScenarioRubric.read(RubricFormBuilder.build(many)).findings()).containsExactly(
				ScenarioFinding.of(ScenarioFields.CRITERIA, ScenarioRubric.MSG_CRITERIA_MAX, 21, 20));
	}

	@Test
	public void read_sliderWithoutLabelOrTooLong() {
		Form form = form();
		rubric(form).getSliders().get(1).setStartLabel("<p> </p>");
		rubric(form).getSliders().get(3).setStartLabel("x".repeat(ScenarioFields.MAX_CRITERION_NAME_LENGTH + 1));
		assertThat(ScenarioRubric.read(form).findings()).containsExactly(
				ScenarioFinding.of(ScenarioFields.CRITERIA, ScenarioRubric.MSG_LABEL, 2),
				ScenarioFinding.of(ScenarioFields.CRITERIA, ScenarioRubric.MSG_LABEL_TOO_LONG, 4,
						ScenarioFields.MAX_CRITERION_NAME_LENGTH));
	}

	@Test
	public void read_stepWithoutLabelOrTooLong() {
		Form form = form();
		rubric(form).getSliders().get(0).getStepLabels().get(2).setLabel(" ");
		rubric(form).getSliders().get(1).getStepLabels().remove(3);
		rubric(form).getSliders().get(2).getStepLabels().get(0).setLabel("y".repeat(ScenarioFields.MAX_LEVEL_LENGTH + 1));
		assertThat(ScenarioRubric.read(form).findings()).containsExactly(
				ScenarioFinding.of(ScenarioFields.CRITERIA, ScenarioRubric.MSG_LEVEL_TOO_LONG, 3, 1,
						ScenarioFields.MAX_LEVEL_LENGTH));
		// a step without a text is allowed
		rubric(form).getSliders().get(2).getStepLabels().get(0).setLabel("kurz");
		Reading reading = ScenarioRubric.read(form);
		assertThat(reading.isUsable()).isTrue();
		// the label of the column of the rubric is the fallback
		assertThat(reading.criteria().get(0).levels().get(2)).isEqualTo("2");
		assertThat(reading.criteria().get(1).levels().get(3)).isEqualTo("3");
	}

	@Test
	public void read_invalidOrDuplicateIds() {
		Form form = form();
		rubric(form).getSliders().get(1).setId("K1");
		rubric(form).getSliders().get(2).setId("no spaces");
		rubric(form).getSliders().get(3).setId(null);
		assertThat(ScenarioRubric.read(form).findings()).containsExactly(
				ScenarioFinding.of(ScenarioFields.CRITERIA, ScenarioRubric.MSG_ID, 2),
				ScenarioFinding.of(ScenarioFields.CRITERIA, ScenarioRubric.MSG_ID, 3),
				ScenarioFinding.of(ScenarioFields.CRITERIA, ScenarioRubric.MSG_ID, 4));
		// the ids that the form editor writes
		rubric(form).getSliders().get(1).setId(UUID.randomUUID().toString());
		rubric(form).getSliders().get(2).setId(UUID.randomUUID().toString());
		rubric(form).getSliders().get(3).setId(UUID.randomUUID().toString());
		assertThat(ScenarioRubric.read(form).isUsable()).isTrue();
	}

	/**
	 * The levels go from the lowest to the highest value of the scale: a
	 * descending scale gives the step labels in the reverse order.
	 */
	@Test
	public void read_levelsFromLowestToHighestValue() {
		Form form = form();
		Slider slider = rubric(form).getSliders().get(0);
		List<String> stepLabels = slider.getStepLabels().stream().map(StepLabel::getLabel).toList();
		assertThat(ScenarioRubric.read(form).criteria().get(0).levels()).containsExactlyElementsOf(stepLabels);

		for (ScaleType ascending : List.of(ScaleType.oneToMax, ScaleType.zeroBallanced)) {
			rubric(form).setScaleType(ascending);
			assertThat(ScenarioRubric.read(form).criteria().get(0).levels()).containsExactlyElementsOf(stepLabels);
		}
		for (ScaleType descending : List.of(ScaleType.maxToZero, ScaleType.maxToOne)) {
			rubric(form).setScaleType(descending);
			assertThat(ScenarioRubric.read(form).criteria().get(0).levels())
				.containsExactlyElementsOf(stepLabels.reversed());
		}
	}

	/**
	 * Names are HTML of the rich text editor, level texts are one line in
	 * the instructions.
	 */
	@Test
	public void read_plainTextOnOneLine() {
		Form form = form();
		Slider slider = rubric(form).getSliders().get(0);
		slider.setStartLabel("<p><strong>Verstehen</strong> &amp; zeigen</p>");
		slider.getStepLabels().get(1).setLabel("  erste Zeile\n\nzweite  Zeile ");
		RubricCriterion criterion = ScenarioRubric.read(form).criteria().get(0);
		assertThat(criterion.name()).isEqualTo("Verstehen & zeigen");
		assertThat(criterion.levels().get(1)).isEqualTo("erste Zeile zweite Zeile");
	}

	@Test
	public void hash_stableAndChangesWithTheRubric() {
		Reading reading = ScenarioRubric.read(form());
		assertThat(reading.hash()).hasSize(64).isEqualTo(ScenarioRubric.read(form()).hash());

		// the content of the rubric
		Form name = form();
		rubric(name).getSliders().get(0).setStartLabel("Anders");
		Form level = form();
		rubric(level).getSliders().get(5).getStepLabels().get(3).setLabel("Anders");
		Form id = form();
		rubric(id).getSliders().get(0).setId("K9");
		Form order = form();
		rubric(order).getSliders().add(0, rubric(order).getSliders().remove(1));
		Form weight = form();
		rubric(weight).getSliders().get(0).setWeight(3);
		Form scale = form();
		rubric(scale).setScaleType(ScaleType.oneToMax);
		Form otherRubric = form();
		rubric(otherRubric).setId("rubric-2");
		for (Form changed : List.of(name, level, id, order, weight, scale, otherRubric)) {
			assertThat(ScenarioRubric.read(changed).hash()).isNotEqualTo(reading.hash());
		}

		// not the settings that the snapshot does not copy
		Form other = form();
		rubric(other).setMandatory(true);
		// the step labels of the rows win over the labels of the columns
		rubric(other).getStepLabels().get(0).setLabel("niedrig");
		assertThat(ScenarioRubric.read(other).hash()).isEqualTo(reading.hash());

		// the length prefix keeps texts apart
		assertThat(ScenarioRubric.hash(List.of(new RubricCriterion("a", "bc", List.of()))))
			.isNotEqualTo(ScenarioRubric.hash(List.of(new RubricCriterion("ab", "c", List.of()))));
	}

	@Test
	public void merge_keepsSettingsOfTheSameIds() {
		List<Criterion> settings = CommTrainerTestScenarios.fiveSentenceArgumentation().criteria();
		Criterion spelling = settings.stream().filter(Criterion::spelling).findFirst().orElseThrow();
		Criterion focus = settings.stream().filter(Criterion::focus).findFirst().orElseThrow();
		List<String> levels = List.of("a", "b", "c", "d");
		List<RubricCriterion> rubric = List.of(
				new RubricCriterion("NEW", "Neu", levels),
				new RubricCriterion(spelling.id(), "Orthografie", levels),
				new RubricCriterion(focus.id(), focus.name(), focus.levels()));

		List<Criterion> merged = ScenarioRubric.merge(rubric, settings);
		assertThat(merged).extracting(Criterion::id).containsExactly("NEW", spelling.id(), focus.id());
		RubricScale four = RubricScale.ofLevels(4);
		assertThat(merged.get(0)).isEqualTo(new Criterion("NEW", "Neu", "", false, levels, false, false, null,
				null, null, null, four, null));
		assertThat(merged.get(1)).isEqualTo(new Criterion(spelling.id(), "Orthografie", spelling.description(),
				spelling.focus(), levels, true, spelling.reaction(), spelling.minFindings(), null, null, null, four, null));
		assertThat(merged.get(2)).isEqualTo(new Criterion(focus.id(), focus.name(), focus.description(), focus.focus(),
				focus.levels(), focus.spelling(), focus.reaction(), focus.minFindings(), null, null, null, four, null));
	}

	@Test
	public void storeSnapshot_andChangeDetection() {
		ModuleConfiguration config = new ModuleConfiguration();
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		Reading reading = ScenarioRubric.read(form());

		CommTrainerScenario stored = ScenarioRubric.storeSnapshot(config, scenario, "form-1", reading);
		// the snapshot copies the criteria with their scales, the rest of the scenario stays
		assertThat(stored).isEqualTo(ScenarioRubric.withCriteria(scenario,
				ScenarioRubric.merge(reading.criteria(), scenario.criteria())));
		assertThat(stored.criteria()).allSatisfy(c -> assertThat(c.scale()).isEqualTo(RubricScale.ofLevels(4)));
		// the single store path: the snapshot leaves a current record
		assertThat(InstructionGeneration.isCurrent(config)).isTrue();
		assertThat(ScenarioResolver.resolve(config).scenario()).isEqualTo(stored);
		assertThat(ScenarioRubric.getFormSoftkey(config)).isEqualTo("form-1");
		assertThat(config.getStringValue(CommTrainerConfig.CONFIG_KEY_RUBRIC_HASH)).isEqualTo(reading.hash());
		assertThat(ScenarioRubric.isSnapshotCurrent(config, "form-1", reading)).isTrue();
		assertThat(ScenarioRubric.isSnapshotCurrent(config, "form-2", reading)).isFalse();

		Form changed = form();
		rubric(changed).getSliders().get(0).setStartLabel("Anders");
		Reading changedReading = ScenarioRubric.read(changed);
		assertThat(ScenarioRubric.isSnapshotCurrent(config, "form-1", changedReading)).isFalse();
		ScenarioRubric.storeSnapshot(config, stored, "form-1", changedReading);
		assertThat(ScenarioRubric.isSnapshotCurrent(config, "form-1", changedReading)).isTrue();
		assertThat(InstructionGeneration.isCurrent(config)).isTrue();
		CommTrainerScenario updated = ScenarioResolver.resolve(config).scenario();
		assertThat(updated.criteria().get(0).name()).isEqualTo("Anders");
		assertThat(updated.criteria().get(0).description()).isEqualTo(scenario.criteria().get(0).description());
		assertThat(ScenarioResolver.getStoredVersion(config)).isEqualTo(2);

		Form unusable = form();
		rubric(unusable).getSliders().clear();
		assertThatThrownBy(() -> ScenarioRubric.storeSnapshot(config, stored, "form-1", ScenarioRubric.read(unusable)))
			.isInstanceOf(IllegalArgumentException.class);
	}

	/**
	 * A scenario of an earlier prototype: the block <code>feedback</code> and
	 * criteria without the id and the scale of their rubric row. It is read,
	 * but the snapshot is not current: the course element asks for "Update
	 * from form", which takes the rubric again.
	 */
	@Test
	public void isSnapshotCurrent_olderScenarioWithoutRubricData() {
		ModuleConfiguration config = new ModuleConfiguration();
		Reading reading = ScenarioRubric.read(form());
		CommTrainerScenario stored = ScenarioRubric.storeSnapshot(config, CommTrainerTestScenarios.activeListening(),
				"form-1", reading);
		assertThat(ScenarioRubric.hasRubricData(stored)).isTrue();
		assertThat(ScenarioRubric.isSnapshotCurrent(config, "form-1", reading)).isTrue();

		// the older prototype stored the scenario without the rubric data of the rows and with its feedback
		String json = ScenarioJson.toJson(CommTrainerTestScenarios.activeListening());
		String olderJson = "{\"feedback\":[{\"id\":\"e1\",\"kind\":\"TEXT\",\"text\":\"Zusammenfassung\"}],"
				+ json.substring(1);
		config.setStringValue(CommTrainerConfig.CONFIG_KEY_SCENARIO, olderJson);
		CommTrainerScenario older = ScenarioResolver.resolve(config).scenario();
		assertThat(older).isEqualTo(CommTrainerTestScenarios.activeListening());
		assertThat(ScenarioRubric.hasRubricData(older)).isFalse();
		assertThat(ScenarioRubric.isSnapshotCurrent(config, "form-1", reading)).isFalse();

		// "Update from form"
		ScenarioRubric.storeSnapshot(config, older, "form-1", reading);
		assertThat(ScenarioRubric.isSnapshotCurrent(config, "form-1", reading)).isTrue();
	}

	/**
	 * A selected form without a snapshot of its rubric, for example a form
	 * that does not fit, is not current.
	 */
	@Test
	public void setFormReference_keepsTheSnapshotOfTheOtherForm() {
		ModuleConfiguration config = new ModuleConfiguration();
		Reading reading = ScenarioRubric.read(form());
		ScenarioRubric.storeSnapshot(config, CommTrainerTestScenarios.activeListening(), "form-1", reading);
		ScenarioRubric.setFormReference(config, "form-2");
		assertThat(ScenarioRubric.getFormSoftkey(config)).isEqualTo("form-2");
		assertThat(ScenarioRubric.isSnapshotCurrent(config, "form-2", reading)).isFalse();
	}

	@Test
	public void replaceFormReference_snapshotFollowsTheCopy() {
		ModuleConfiguration config = new ModuleConfiguration();
		Reading reading = ScenarioRubric.read(form());
		ScenarioRubric.storeSnapshot(config, CommTrainerTestScenarios.activeListening(), "form-1", reading);
		ScenarioRubric.replaceFormReference(config, "copy-1");
		assertThat(ScenarioRubric.getFormSoftkey(config)).isEqualTo("copy-1");
		assertThat(ScenarioRubric.isSnapshotCurrent(config, "copy-1", reading)).isTrue();

		// a snapshot of another form stays with that form
		ScenarioRubric.setFormReference(config, "form-2");
		ScenarioRubric.replaceFormReference(config, "copy-2");
		assertThat(ScenarioRubric.isSnapshotCurrent(config, "copy-2", reading)).isFalse();
	}

	@Test
	public void removeFormReference_keepsTheCriteria() {
		ModuleConfiguration config = new ModuleConfiguration();
		Reading reading = ScenarioRubric.read(form());
		ScenarioRubric.storeSnapshot(config, CommTrainerTestScenarios.activeListening(), "form-1", reading);
		ScenarioRubric.removeFormReference(config);
		assertThat(ScenarioRubric.getFormSoftkey(config)).isNull();
		assertThat(config.has(CommTrainerConfig.CONFIG_KEY_RUBRIC_SOFTKEY)).isFalse();
		assertThat(config.has(CommTrainerConfig.CONFIG_KEY_RUBRIC_HASH)).isFalse();
		assertThat(ScenarioResolver.resolve(config).scenario().criteria())
			.isEqualTo(ScenarioRubric.merge(reading.criteria(), CommTrainerTestScenarios.activeListening().criteria()));
	}

	/**
	 * The scale of a rubric as the form defines it: the scale type gives the
	 * value of each step, the values go from the lowest to the highest.
	 */
	@Test
	public void scale_ofTheRubric() {
		Rubric rubric = rubric(form());
		assertThat(ScenarioRubric.scale(rubric).values()).containsExactly(0d, 1d, 2d, 3d);
		rubric.setScaleType(ScaleType.maxToOne);
		assertThat(ScenarioRubric.scale(rubric).values()).containsExactly(1d, 2d, 3d, 4d);
		assertThat(ScenarioRubric.scale(rubric).isAscending()).isFalse();
		rubric.setScaleType(ScaleType.zeroBallanced);
		rubric.setSteps(5);
		assertThat(ScenarioRubric.scale(rubric).values()).containsExactly(-2d, -1d, 0d, 1d, 2d);
	}

	@Test
	public void read_idLength() {
		// the comment of a slider is stored as id + "_comment" in a column of 64 characters
		Form form = form();
		rubric(form).getSliders().get(0).setId("K".repeat(56));
		assertThat(ScenarioRubric.read(form).isUsable()).isTrue();
		rubric(form).getSliders().get(0).setId("K".repeat(57));
		assertThat(ScenarioRubric.read(form).findings()).containsExactly(
				ScenarioFinding.of(ScenarioFields.CRITERIA, ScenarioRubric.MSG_ID, 1));
	}

	/**
	 * The label filter decodes the entities of the rich text: "&amp;lt;b&amp;gt;"
	 * becomes a tag. Such a form is not usable.
	 */
	@Test
	public void read_markupInTheCriteria() {
		Form form = form();
		rubric(form).getSliders().get(0).setStartLabel("<p>&lt;b&gt;Zuh\u00F6ren</p>");
		rubric(form).getSliders().get(2).getStepLabels().get(1).setLabel("<i>gut</i>");
		Reading reading = ScenarioRubric.read(form);
		assertThat(reading.isUsable()).isFalse();
		assertThat(reading.findings()).containsExactly(
				ScenarioFinding.of(ScenarioFields.CRITERIA, ScenarioRubric.MSG_MARKUP, 1, "&lt;b&gt;"),
				ScenarioFinding.of(ScenarioFields.CRITERIA, ScenarioRubric.MSG_MARKUP, 3, "&lt;i&gt;"));

		// a lone "<" is no markup
		Form comparison = form();
		rubric(comparison).getSliders().get(0).setStartLabel("<p>Weniger &lt; mehr</p>");
		assertThat(ScenarioRubric.read(comparison).isUsable()).isTrue();
	}
}
