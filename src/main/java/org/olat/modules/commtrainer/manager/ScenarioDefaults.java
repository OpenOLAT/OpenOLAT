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

import java.util.List;

import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Email;
import org.olat.modules.commtrainer.model.CommTrainerScenario.FacilitatorBriefing;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Frame;
import org.olat.modules.commtrainer.model.CommTrainerScenario.SimulatedPerson;

/**
 * The defaults of a scenario: the number of Learner turns per medium, the
 * empty scenario and the completion of a scenario with missing blocks, thus
 * the course editor can show it.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class ScenarioDefaults {

	/** The default of <code>frame.maxLearnerTurns</code> in a chat scenario */
	public static final int DEFAULT_MAX_LEARNER_TURNS = 6;
	/** The default of <code>frame.maxLearnerTurns</code> in an e-mail scenario */
	public static final int DEFAULT_EMAIL_MAX_LEARNER_TURNS = 3;

	private ScenarioDefaults() {
		//
	}

	/**
	 * @param medium The medium of the scenario
	 * @return The default number of Learner turns of the medium
	 */
	public static int defaultMaxLearnerTurns(CommTrainerMedium medium) {
		return medium == CommTrainerMedium.EMAIL ? DEFAULT_EMAIL_MAX_LEARNER_TURNS : DEFAULT_MAX_LEARNER_TURNS;
	}

	/**
	 * @param s A scenario, can be <code>null</code>
	 * @param language The language of the empty scenario for <code>null</code>
	 * @return The scenario with an empty block for each missing block of the
	 *         Simulated person, the Facilitator and the frame, thus the
	 *         course editor can show it. The empty scenario for
	 *         <code>null</code>.
	 */
	public static CommTrainerScenario complete(CommTrainerScenario s, String language) {
		if (s == null) {
			return empty(language);
		}
		if (s.simulatedPerson() != null && s.facilitatorBriefing() != null && s.frame() != null) {
			return s;
		}
		CommTrainerScenario e = empty(s.language());
		return new CommTrainerScenario(s.modelKey(), s.language(), s.title(), s.communicationModel(),
				s.setting(), s.learnerBriefing(), s.conversationGoal(), s.successConditions(),
				s.simulatedPerson() == null ? e.simulatedPerson() : s.simulatedPerson(),
				s.facilitatorBriefing() == null ? e.facilitatorBriefing() : s.facilitatorBriefing(),
				s.frame() == null ? e.frame() : s.frame(), s.criteria(), s.medium(), s.email());
	}

	/**
	 * @param language The language of the scenario
	 * @return A chat scenario without model, with blank texts, empty lists,
	 *         no criteria and the default number of Learner turns
	 */
	public static CommTrainerScenario empty(String language) {
		return empty(language, CommTrainerMedium.CHAT);
	}

	/**
	 * @param language The language of the scenario
	 * @param medium The medium of the scenario, <code>null</code> for the chat
	 * @return A scenario without model, with blank texts, empty lists, no
	 *         criteria and the default number of Learner turns of the medium.
	 *         An e-mail scenario has the block of the e-mail with blank texts.
	 */
	public static CommTrainerScenario empty(String language, CommTrainerMedium medium) {
		CommTrainerMedium m = medium == null ? CommTrainerMedium.CHAT : medium;
		SimulatedPerson person = new SimulatedPerson("", "", "", "", null, "", List.of(), List.of(), "", "", "", "", "",
				"", null, null);
		FacilitatorBriefing briefing = new FacilitatorBriefing(List.of(), List.of(), "", "", "");
		Frame frame = new Frame("", defaultMaxLearnerTurns(m), null);
		Email email = m == CommTrainerMedium.EMAIL ? new Email("", "", "", "", "") : null;
		return new CommTrainerScenario(null, language, "", null, "", "", "", List.of(), person, briefing, frame,
				List.<Criterion>of(), m, email);
	}
}
