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

import java.util.List;

import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.manager.ScenarioRubric.RubricCriterion;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;

/**
 * The new scenario of a course element, built from the start that the
 * Author selects in the dialog "Create scenario": a Markdown file, an
 * example or the empty scenario, with the communication model, the
 * language, the medium and the rubric of the form of the evaluation. No GUI,
 * no Spring, nothing stored: the course editor stores the result with
 * {@link ScenarioResolver#store(org.olat.modules.ModuleConfiguration, CommTrainerScenario)}.
 * <p>
 * A model of OpenOlat gives the name of the model in the language of the
 * scenario; the user defined model keeps the name of the file. With a form,
 * the criteria are the rubric of the form with the settings (description,
 * focus, kind) of the criteria of the same name: the criteria of the file or
 * the example, else the criteria of the model
 * ({@link CommunicationModelForms#mergeByName(List, List)}). Without a form,
 * the criteria of the file or the example stay, else the criteria of the
 * model.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class ScenarioCreation {

	/**
	 * What the new scenario starts from.
	 *
	 * @param scenario The scenario of the file or the example, with its
	 *        criteria; <code>null</code> for the empty scenario
	 * @param model The communication model, not <code>null</code>
	 * @param language The language of the scenario
	 * @param medium The medium of the empty scenario; a file or an example
	 *        keeps its own medium
	 */
	public record Source(CommTrainerScenario scenario, CommunicationModel model, String language,
			CommTrainerMedium medium) {
		//
	}

	/**
	 * @param scenario The new scenario
	 * @param ignoredCriteria The names of the criteria of the file or the
	 *        example that the rubric of the form does not have
	 */
	public record Created(CommTrainerScenario scenario, List<String> ignoredCriteria) {

		public Created {
			ignoredCriteria = List.copyOf(ignoredCriteria);
		}
	}

	private ScenarioCreation() {
		//
	}

	/**
	 * @param source What the scenario starts from
	 * @param rubric The criteria of the usable rubric of the selected form,
	 *        <code>null</code> without a form
	 * @return The new scenario and the criteria of the source that the rubric
	 *         does not have
	 */
	public static Created build(Source source, List<RubricCriterion> rubric) {
		CommunicationModel model = source.model();
		String language = source.language();
		CommTrainerScenario base = source.scenario() == null
				? ScenarioDefaults.empty(language, source.medium())
				: ScenarioDefaults.complete(source.scenario(), language);

		String name = model.isCustom() ? base.communicationModel() : model.getInstructionName(language);
		List<Criterion> own = base.criteria() == null ? List.of() : base.criteria();
		List<Criterion> settings = own.isEmpty() ? model.getCriteria(language) : own;
		List<Criterion> criteria;
		List<String> ignored;
		if (rubric == null) {
			criteria = settings;
			ignored = List.of();
		} else {
			criteria = CommunicationModelForms.mergeByName(rubric, settings);
			ignored = own.isEmpty() ? List.of() : CommunicationModelForms.unmatchedNames(rubric, own);
		}

		CommTrainerScenario scenario = new CommTrainerScenario(model.getKey(), language, base.title(),
				StringHelper.containsNonWhitespace(name) ? name : null, base.setting(), base.learnerBriefing(),
				base.conversationGoal(), base.successConditions(), base.simulatedPerson(), base.facilitatorBriefing(),
				base.frame(), criteria, base.medium(), base.email());
		return new Created(scenario, ignored);
	}
}
