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

import org.junit.Test;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Debriefing;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Frame;
import org.olat.modules.commtrainer.model.RubricScale;

/**
 * The JSON format of a stored scenario: a canonical string, a stable hash,
 * strict values.
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ScenarioJsonTest {


	/**
	 * @return The four examples of the release and the two test scenarios: chat, e-mail,
	 *         voice and mood, spelling criteria with <code>minFindings</code>
	 */
	private List<CommTrainerScenario> scenarios() {
		List<CommTrainerScenario> scenarios = new ArrayList<>();
		scenarios.addAll(CommTrainerTestScenarios.releaseExamples());
		scenarios.add(CommTrainerTestScenarios.email());
		scenarios.add(CommTrainerTestScenarios.minimal());
		return scenarios;
	}

	@Test
	public void roundTrip_allTemplatesWithAllFields() {
		assertThat(scenarios()).hasSize(6);
		for (CommTrainerScenario scenario : scenarios()) {
			String json = ScenarioJson.toJson(scenario);
			CommTrainerScenario read = ScenarioJson.fromJson(json);
			// record equality compares every field, the lists and the nested records
			assertThat(read).as(scenario.title()).isEqualTo(scenario);
			assertThat(ScenarioJson.toJson(read)).as(scenario.title()).isEqualTo(json);
			assertThat(ScenarioValidator.validate(read)).as(scenario.title()).isEmpty();
		}
	}

	@Test
	public void roundTrip_emailAndOptionalFields() {
		CommTrainerScenario email = CommTrainerTestScenarios.email();
		CommTrainerScenario read = ScenarioJson.fromJson(ScenarioJson.toJson(email));
		assertThat(read.isEmailMedium()).isTrue();
		assertThat(read.email()).isEqualTo(email.email());
		assertThat(read.criteria()).isEqualTo(email.criteria());
	}

	@Test
	public void toJson_canonical() {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		String json = ScenarioJson.toJson(scenario);
		// sorted fields, no indentation, no null field, the medium as code
		assertThat(json).startsWith("{\"communicationModel\":");
		assertThat(json).doesNotContain("\n  ").doesNotContain(":null").contains("\"medium\":\"chat\"");
		assertThat(json).doesNotContain("emailMedium").doesNotContain("minFindingsOrDefault");
		assertThat(ScenarioJson.toJson(CommTrainerTestScenarios.activeListening())).isEqualTo(json);
	}

	@Test
	public void hash_stableAndContentBound() {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		String hash = ScenarioJson.hash(ScenarioJson.toJson(scenario));
		assertThat(hash).hasSize(64).matches("[0-9a-f]{64}");
		assertThat(ScenarioJson.hash(ScenarioJson.toJson(ScenarioJson.fromJson(ScenarioJson.toJson(scenario))))).isEqualTo(hash);

		CommTrainerScenario changed = new CommTrainerScenario(scenario.modelKey(), scenario.language(),
				scenario.title() + "!", scenario.communicationModel(), scenario.setting(), scenario.learnerBriefing(),
				scenario.conversationGoal(), scenario.successConditions(), scenario.simulatedPerson(),
				scenario.facilitatorBriefing(), scenario.frame(), scenario.criteria(), scenario.medium(), scenario.email());
		assertThat(ScenarioJson.hash(ScenarioJson.toJson(changed))).isNotEqualTo(hash);
	}

	@Test
	public void fromJson_rejectsBadInput() {
		assertThatThrownBy(() -> ScenarioJson.fromJson(null)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> ScenarioJson.fromJson(" ")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> ScenarioJson.fromJson("null")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> ScenarioJson.fromJson("{\"unknownField\":1}")).isInstanceOf(IllegalArgumentException.class);
		String json = ScenarioJson.toJson(CommTrainerTestScenarios.activeListening());
		assertThatThrownBy(() -> ScenarioJson.fromJson(json + "{}")).isInstanceOf(IllegalArgumentException.class);
		// the message never quotes the content
		assertThatThrownBy(() -> ScenarioJson.fromJson("{\"title\": \"Secret text\", broken"))
			.isInstanceOf(IllegalArgumentException.class)
			.hasMessageNotContaining("Secret text");
	}

	/**
	 * The start value of the interventions is optional in the JSON: a
	 * scenario without it keeps its JSON and its hash.
	 */
	@Test
	public void interventionLevel_optionalAndBackwardCompatible() {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		assertThat(scenario.frame().interventionLevel()).isNull();
		assertThat(scenario.frame().interventionLevelOrDefault()).isEqualTo(FacilitatorPolicy.DEFAULT_LEVEL);
		String json = ScenarioJson.toJson(scenario);
		assertThat(json).doesNotContain("interventionLevel");

		CommTrainerScenario withLevel = new CommTrainerScenario(scenario.modelKey(), scenario.language(),
				scenario.title(), scenario.communicationModel(), scenario.setting(), scenario.learnerBriefing(),
				scenario.conversationGoal(), scenario.successConditions(), scenario.simulatedPerson(),
				scenario.facilitatorBriefing(), new Frame(scenario.frame().topicLimits(), scenario.frame().maxLearnerTurns(), 3),
				scenario.criteria(), scenario.medium(), scenario.email());
		String levelJson = ScenarioJson.toJson(withLevel);
		assertThat(levelJson).contains("\"interventionLevel\":3");
		assertThat(ScenarioJson.fromJson(levelJson)).isEqualTo(withLevel);
		assertThat(ScenarioJson.hash(levelJson)).isNotEqualTo(ScenarioJson.hash(json));

		// the JSON of a course element from before the field
		CommTrainerScenario read = ScenarioJson.fromJson(json);
		assertThat(read.frame().interventionLevel()).isNull();
		assertThat(ScenarioJson.hash(ScenarioJson.toJson(read))).isEqualTo(ScenarioJson.hash(json));
	}

	@Test
	public void medium_unknownValueIsRejected() {
		assertThat(CommTrainerMedium.fromCode("email")).isEqualTo(CommTrainerMedium.EMAIL);
		assertThat(CommTrainerMedium.fromCode(" Chat ")).isEqualTo(CommTrainerMedium.CHAT);
		assertThat(CommTrainerMedium.fromCode(null)).isNull();
		assertThatThrownBy(() -> CommTrainerMedium.fromCode("e-mail")).isInstanceOf(IllegalArgumentException.class)
			.hasMessageContaining("[chat, email]");

		assertThatThrownBy(() -> ScenarioJson.fromJson("{\"medium\": \"voice\"}"))
			.isInstanceOf(IllegalArgumentException.class);
		// unknown fields in the block email are rejected as everywhere
		assertThatThrownBy(() -> ScenarioJson.fromJson("{\"email\": {\"sender\": \"x\"}}"))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	public void json_voiceAndMood() {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		String json = ScenarioJson.toJson(s);
		assertThat(json).contains("\"voice\":\"male\"", "\"voiceMood\":\"frustrated\"");
		CommTrainerScenario read = ScenarioJson.fromJson(json.replace("\"voice\":\"male\"", "\"voice\":\"female\""));
		assertThat(read.simulatedPerson().voice()).isEqualTo("female");
		assertThat(read.simulatedPerson().voiceMood()).isEqualTo("frustrated");
		assertThat(ScenarioValidator.validate(read)).isEmpty();
	}

	/**
	 * The blocks of the debriefing and the scale of a criterion are stored
	 * and read back. A scenario without a setting of the blocks writes none.
	 * The structure of the feedback of an earlier prototype is no field of
	 * the scenario.
	 */
	@Test
	public void json_debriefingAndScale() {
		CommTrainerScenario plain = CommTrainerTestScenarios.activeListening();
		assertThat(ScenarioJson.toJson(plain)).doesNotContain("\"debriefing\"", "\"feedback\"");

		Criterion c = plain.criteria().get(0);
		Criterion scaled = new Criterion(c.id(), c.name(), c.description(), c.focus(), List.of("a", "b", "c", "d", "e"),
				c.spelling(), c.reaction(), null, "Ende", "r1", "Rubrik", new RubricScale(RubricScale.TYPE_DISCRETE, 5, "oneToMax"),
				Integer.valueOf(3));
		List<Criterion> criteria = new ArrayList<>(plain.criteria());
		criteria.set(0, scaled);
		CommTrainerScenario s = ScenarioRubric.withBriefing(ScenarioRubric.withCriteria(plain, criteria),
				plain.facilitatorBriefing().withDebriefing(new Debriefing(true, false, true)));
		String json = ScenarioJson.toJson(s);
		assertThat(json).contains("\"debriefing\":{\"nextTask\":true,\"simulatedPersonView\":false,\"summary\":true}",
				"\"scaleType\":\"oneToMax\"", "\"weight\":3");
		CommTrainerScenario back = ScenarioJson.fromJson(json);
		assertThat(back).isEqualTo(s);
		assertThat(back.criteria().get(0).scaleOrDefault().values()).containsExactly(1d, 2d, 3d, 4d, 5d);

	}

	/**
	 * A scenario of an earlier prototype stored the structure of the
	 * evaluation in the block <code>feedback</code>: reading ignores exactly
	 * this field. Every other unknown field is an error, also a similar name.
	 * Writing never writes the block.
	 */
	@Test
	public void json_olderFeedbackIgnoredOtherUnknownFieldsRejected() {
		CommTrainerScenario plain = CommTrainerTestScenarios.activeListening();
		String json = ScenarioJson.toJson(plain);
		String older = "{\"feedback\":[{\"id\":\"e1\",\"kind\":\"RUBRIC\",\"text\":\"\"},"
				+ "{\"id\":\"e2\",\"kind\":\"SINGLE_CHOICE\",\"text\":\"Wie?\",\"options\":[{\"id\":\"o1\",\"text\":\"gut\"}]}],"
				+ json.substring(1);

		CommTrainerScenario read = ScenarioJson.fromJson(older);
		assertThat(read).isEqualTo(plain);
		assertThat(ScenarioJson.toJson(read)).isEqualTo(json);
		assertThat(ScenarioJson.fromJson("{\"feedback\": []}")).isNotNull();

		assertThatThrownBy(() -> ScenarioJson.fromJson("{\"feedbacks\": []}")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> ScenarioJson.fromJson("{\"other\": 1}")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> ScenarioJson.fromJson("{\"frame\": {\"feedback\": []}}"))
			.isInstanceOf(IllegalArgumentException.class);
	}
}
