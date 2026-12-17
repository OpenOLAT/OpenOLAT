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
import java.util.List;
import java.util.UUID;

import org.olat.core.util.StringHelper;
import org.olat.modules.ceditor.ContentEditorXStream;
import org.olat.modules.ceditor.model.ContainerLayout;
import org.olat.modules.ceditor.model.ContainerSettings;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.forms.model.xml.AbstractElement;
import org.olat.modules.forms.model.xml.Container;
import org.olat.modules.forms.model.xml.Form;
import org.olat.modules.forms.model.xml.Rubric;
import org.olat.modules.forms.model.xml.Rubric.SliderType;
import org.olat.modules.forms.model.xml.ScaleType;
import org.olat.modules.forms.model.xml.Slider;
import org.olat.modules.forms.model.xml.StepLabel;

/**
 * Builds the form of the evaluation from the criteria of a scenario: one
 * rubric in a container with the default layout as the form editor creates
 * it. The form holds the rubric only: the trainer reads only the rubrics of
 * a form, the fixed blocks of the debriefing are settings of the course
 * element. The rubric is discrete with radio, one step per level on the
 * scale 0 to x, the level texts as step labels of the sliders, no comment per
 * slider and no column "no response". Each slider has the id and the name of
 * its criterion, thus the snapshot of the new form keeps the settings of the
 * criteria.
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class RubricFormBuilder {

	private RubricFormBuilder() {
		//
	}

	/**
	 * The title of the learning resource names the form: the form has no
	 * title element of its own, the evaluation shows every element.
	 *
	 * @param criteria The criteria, each with the same number of levels
	 * @return The form
	 */
	public static Form build(List<Criterion> criteria) {
		List<AbstractElement> elements = List.of(buildRubric(criteria));

		ContainerSettings containerSettings = new ContainerSettings();
		ContainerLayout layout = ContainerLayout.block_1col;
		containerSettings.setType(layout);
		containerSettings.setNumOfColumns(layout.numberOfBlocks());
		for (AbstractElement element : elements) {
			containerSettings.setElementAt(element.getId(), 0, null);
		}
		Container container = new Container();
		container.setId(UUID.randomUUID().toString());
		container.setLayoutOptions(ContentEditorXStream.toXml(containerSettings));

		Form form = new Form();
		form.addElement(container);
		elements.forEach(form::addElement);
		return form;
	}

	/**
	 * The rubric with one row for each criterion.
	 */
	private static Rubric buildRubric(List<Criterion> criteria) {
		int steps = criteria.isEmpty() || criteria.get(0).levels() == null
				? ScenarioValidator.NUMBER_OF_LEVELS
				: criteria.get(0).levels().size();

		Rubric rubric = new Rubric();
		rubric.setId(UUID.randomUUID().toString());
		// the name marks the rubric of the criteria when an Author adds elements
		// to the form; no display: the Learner and the report never show it
		rubric.setName(ScenarioRubric.FEEDBACK_RUBRIC_NAME);
		rubric.setNameDisplays(new ArrayList<>());
		rubric.setMandatory(false);
		rubric.setSliderType(SliderType.discrete);
		// the values of the steps are the levels 0 to x of the scenario
		rubric.setScaleType(ScaleType.zeroToMax);
		rubric.setStart(1);
		rubric.setEnd(steps);
		rubric.setSteps(steps);
		rubric.setSliderStepLabelsEnabled(true);
		rubric.setSliderCommentsEnabled(false);
		rubric.setNoResponseEnabled(false);
		List<StepLabel> columns = new ArrayList<>(steps);
		for (int i = 0; i < steps; i++) {
			columns.add(stepLabel(Integer.toString(i)));
		}
		rubric.setStepLabels(columns);

		List<Slider> sliders = new ArrayList<>(criteria.size());
		for (Criterion criterion : criteria) {
			Slider slider = new Slider();
			slider.setId(criterion.id());
			// the label is HTML of the rich text editor, the step labels are plain text
			slider.setStartLabel(StringHelper.escapeHtml(criterion.name()));
			slider.setWeight(1);
			List<StepLabel> levels = new ArrayList<>(steps);
			for (int i = 0; i < steps; i++) {
				List<String> texts = criterion.levels();
				levels.add(stepLabel(texts != null && i < texts.size() ? texts.get(i) : null));
			}
			slider.setStepLabels(levels);
			sliders.add(slider);
		}
		rubric.setSliders(sliders);
		return rubric;
	}

	private static StepLabel stepLabel(String text) {
		StepLabel label = new StepLabel();
		label.setId(UUID.randomUUID().toString());
		label.setLabel(text);
		return label;
	}
}
