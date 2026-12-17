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
import static org.assertj.core.groups.Tuple.tuple;

import java.io.File;
import java.io.IOException;
import java.util.List;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.olat.core.util.xml.XStreamHelper;
import org.olat.modules.ceditor.model.ContainerElement;
import org.olat.modules.commtrainer.manager.ScenarioRubric.Reading;
import org.olat.modules.commtrainer.manager.ScenarioRubric.RubricCriterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.RubricScale;
import org.olat.modules.forms.model.xml.Container;
import org.olat.modules.forms.model.xml.Form;
import org.olat.modules.forms.model.xml.FormXStream;
import org.olat.modules.forms.model.xml.Rubric;
import org.olat.modules.forms.model.xml.Rubric.SliderType;
import org.olat.modules.forms.model.xml.ScaleType;
import org.olat.modules.forms.model.xml.Slider;
import org.olat.modules.forms.model.xml.StepLabel;

/**
 * The form that the course editor creates from the criteria of a scenario:
 * its structure, and that its rubric gives back the same criteria after the
 * XML file of OpenOlat. Plain unit test.
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class RubricFormBuilderTest {

	@Rule
	public TemporaryFolder folder = new TemporaryFolder();


	@Test
	public void build_structure() {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		Form form = RubricFormBuilder.build(s.criteria());

		// the container and the rubric only: the texts of the debriefing are no part of the form
		assertThat(form.getElements()).hasSize(2);
		Container container = (Container) form.getElements().get(0);
		Rubric rubric = (Rubric) form.getElements().get(1);
		assertThat(((ContainerElement) container).getContainerSettings().getAllElementIds())
			.containsExactly(rubric.getId());

		assertThat(rubric.getSliderType()).isEqualTo(SliderType.discrete);
		assertThat(rubric.getScaleType()).isEqualTo(ScaleType.zeroToMax);
		assertThat(rubric.getSteps()).isEqualTo(4);
		assertThat(rubric.getStart()).isEqualTo(1);
		assertThat(rubric.getEnd()).isEqualTo(4);
		assertThat(rubric.isSliderStepLabelsEnabled()).isTrue();
		// the trainer writes no comment into the form
		assertThat(rubric.isSliderCommentsEnabled()).isFalse();
		assertThat(rubric.isNoResponseEnabled()).isFalse();
		assertThat(rubric.getStepLabels()).extracting(StepLabel::getLabel).containsExactly("0", "1", "2", "3");
	}

	/**
	 * The rubric of the criteria has a name that identifies it in a form
	 * that an Author changed. The name shows nowhere, also after the form
	 * went through its XML.
	 */
	@Test
	public void build_rubricHasHiddenName() throws IOException {
		Form form = RubricFormBuilder.build(CommTrainerTestScenarios.activeListening().criteria());
		File formFile = folder.newFile();
		XStreamHelper.writeObject(FormXStream.getXStream(), formFile, form);
		Form read = (Form) XStreamHelper.readObject(FormXStream.getXStream(), formFile);

		for (Form f : List.of(form, read)) {
			Rubric rubric = (Rubric) f.getElements().get(1);
			assertThat(rubric.getName()).isEqualTo(ScenarioRubric.FEEDBACK_RUBRIC_NAME);
			assertThat(rubric.getNameDisplays()).isEmpty();
		}
	}

	@Test
	public void build_oneSliderPerCriterion() {
		List<Criterion> criteria = CommTrainerTestScenarios.activeListening().criteria();
		Rubric rubric = (Rubric) RubricFormBuilder.build(criteria).getElements().get(1);

		assertThat(rubric.getSliders()).extracting(Slider::getId)
			.containsExactlyElementsOf(criteria.stream().map(Criterion::id).toList());
		for (int i = 0; i < criteria.size(); i++) {
			Slider slider = rubric.getSliders().get(i);
			assertThat(slider.getStepLabels()).extracting(StepLabel::getLabel)
				.containsExactlyElementsOf(criteria.get(i).levels());
			assertThat(slider.getStepLabels()).extracting(StepLabel::getId).doesNotContainNull().doesNotHaveDuplicates();
		}
		// the name is HTML of the rich text editor
		assertThat(rubric.getSliders().get(2).getStartLabel()).isEqualTo("Gef&uuml;hle erkennen");
	}

	/**
	 * The form survives the XML file of OpenOlat, and its rubric gives back
	 * the ids, names and levels of the criteria: the snapshot of a new form
	 * keeps the settings of the criteria.
	 */
	@Test
	public void build_roundTripThroughFormXml() throws IOException {
		for (CommTrainerScenario s : List.of(CommTrainerTestScenarios.activeListening(), CommTrainerTestScenarios.email())) {
			File formFile = folder.newFile();
			XStreamHelper.writeObject(FormXStream.getXStream(), formFile, RubricFormBuilder.build(s.criteria()));
			Form read = (Form) XStreamHelper.readObject(FormXStream.getXStream(), formFile);

			Reading reading = ScenarioRubric.read(read);
			assertThat(reading.findings()).isEmpty();
			assertThat(reading.criteria()).extracting(RubricCriterion::id, RubricCriterion::name, RubricCriterion::levels)
				.containsExactlyElementsOf(s.criteria().stream().map(c -> tuple(c.id(), c.name(), c.levels())).toList());
			assertThat(reading.criteria()).allSatisfy(c -> {
				assertThat(c.scale()).isEqualTo(RubricScale.ofLevels(4));
				assertThat(c.weight()).isEqualTo(1);
			});
			// the settings that the form cannot hold come from the scenario
			assertThat(ScenarioRubric.merge(reading.criteria(), s.criteria()))
				.extracting(Criterion::id, Criterion::description, Criterion::focus, Criterion::spelling, Criterion::reaction)
				.containsExactlyElementsOf(s.criteria().stream()
						.map(c -> tuple(c.id(), c.description(), c.focus(), c.spelling(), c.reaction())).toList());
		}
	}
}
