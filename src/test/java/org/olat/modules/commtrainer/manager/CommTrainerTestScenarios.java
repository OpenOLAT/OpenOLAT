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

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown.ImportRules;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown.Reading;
import org.olat.modules.commtrainer.model.CommTrainerScenario;

/**
 * The scenarios of the tests, without Spring: the examples of the release
 * ({@link ScenarioExamples#RELEASE_EXAMPLES}) read from the classpath with
 * every model of OpenOlat, and the test scenarios of the folder
 * <code>_resources</code> of the test sources.
 *
 * Initial date: 2026-11-20<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerTestScenarios {

	public static final String ACTIVE_LISTENING = "example-active-listening-de.md";
	public static final String MOTIVATIONAL_INTERVIEWING = "example-motivational-interviewing-de.md";
	public static final String NONVIOLENT_COMMUNICATION = "example-nonviolent-communication-de.md";
	public static final String FIVE_SENTENCE_ARGUMENTATION = "example-five-sentence-argumentation-de.md";
	static final String EMAIL_SCENARIO = "scenario-test-email.json";
	static final String MINIMAL_SCENARIO = "scenario-test-minimal.json";

	private CommTrainerTestScenarios() {
		//
	}

	/**
	 * @return What the import of a test accepts: every model of OpenOlat, the
	 *         languages de and en
	 */
	public static ImportRules rules() {
		List<CommunicationModel> models = CommunicationModels.createBuiltInModels();
		return ImportRules.of(models, models, List.of("de", "en"));
	}

	/**
	 * @param fileName A file of {@link ScenarioExamples#RELEASE_EXAMPLES}
	 * @return The scenario of the example of the release
	 */
	public static CommTrainerScenario example(String fileName) {
		Reading reading = ScenarioMarkdown.read(ScenarioExamples.releaseExample(fileName), rules());
		if (reading.problem() != null) {
			throw new IllegalStateException("Example " + fileName + " refused: " + reading.problem());
		}
		return ScenarioMarkdown.apply(reading.imported(), null, false).scenario();
	}

	/**
	 * @return The chat example of the active listening (Robin Meier), the
	 *         scenario of most tests
	 */
	public static CommTrainerScenario activeListening() {
		return example(ACTIVE_LISTENING);
	}

	/**
	 * @return The chat example of the nonviolent communication (Alex Steiner)
	 */
	public static CommTrainerScenario nonviolentCommunication() {
		return example(NONVIOLENT_COMMUNICATION);
	}

	/**
	 * @return The e-mail example of the five sentence argumentation (Nicola
	 *         Graf), with a spelling and a reaction criterion
	 */
	public static CommTrainerScenario fiveSentenceArgumentation() {
		return example(FIVE_SENTENCE_ARGUMENTATION);
	}

	/**
	 * @return The examples of the release in the order of
	 *         {@link ScenarioExamples#RELEASE_EXAMPLES}
	 */
	public static List<CommTrainerScenario> releaseExamples() {
		return ScenarioExamples.RELEASE_EXAMPLES.stream().map(CommTrainerTestScenarios::example).toList();
	}

	/**
	 * @return The e-mail test scenario <code>scenario-test-email.json</code>:
	 *         2 Learner e-mails, 8 criteria
	 */
	public static CommTrainerScenario email() {
		return testScenario(EMAIL_SCENARIO);
	}

	/**
	 * @return The minimal test scenario <code>scenario-test-minimal.json</code>
	 */
	public static CommTrainerScenario minimal() {
		return testScenario(MINIMAL_SCENARIO);
	}

	/**
	 * @param resourceName A JSON file of the folder <code>_resources</code> of
	 *        the test sources
	 * @return The scenario of the file
	 */
	static CommTrainerScenario testScenario(String resourceName) {
		try (InputStream in = CommTrainerTestScenarios.class.getResourceAsStream("_resources/" + resourceName)) {
			if (in == null) {
				throw new IllegalStateException("Test scenario not found: " + resourceName);
			}
			try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
				return ScenarioJson.read(reader);
			}
		} catch (IOException e) {
			throw new IllegalStateException("Test scenario cannot be read: " + resourceName, e);
		}
	}
}
