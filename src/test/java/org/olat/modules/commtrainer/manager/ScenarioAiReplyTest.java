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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.Test;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp.NextStep;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp.Request;
import org.olat.modules.commtrainer.manager.ScenarioAiReply.Draft;
import org.olat.modules.commtrainer.manager.ScenarioAiReply.RefusedReplyException;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * The parsing of the replies of the AI help: strict JSON, refused fields
 * instead of cut texts, the values of the code win, and the result passes
 * the hard checks of the course editor.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ScenarioAiReplyTest {

	private static final ObjectMapper MAPPER = new ObjectMapper();

	@Test
	public void nextStep_valid() throws Exception {
		NextStep next = ScenarioAiReply.parseNextStep(
				"{\"done\": false, \"question\": \"Wer ist das  Gegenüber?\\n\", \"proposal\": \" Frau Huber.\\nSie ist 58. \"}");
		assertThat(next.done()).isFalse();
		assertThat(next.question()).isEqualTo("Wer ist das Gegenüber?");
		assertThat(next.proposal()).isEqualTo("Frau Huber.\nSie ist 58.");
		assertThat(ScenarioAiReply.parseNextStep("{\"done\": true}")).isEqualTo(NextStep.DONE);
		// a code fence around the object
		assertThat(ScenarioAiReply.parseNextStep("```json\n{\"done\": true}\n```").done()).isTrue();
	}

	@Test
	public void nextStep_markupIsRemoved() throws Exception {
		// AI output: the tags are removed without a message, the text stays
		NextStep next = ScenarioAiReply.parseNextStep(
				"{\"done\": false, \"question\": \"<script>alert(1)</script> Wer?\", \"proposal\": \"<b>Huber</b>, 3 < 5\"}");
		assertThat(next.question()).isEqualTo("alert(1) Wer?");
		assertThat(next.proposal()).isEqualTo("Huber, 3 < 5");
	}

	@Test
	public void nextStep_refused() {
		assertRefused(() -> ScenarioAiReply.parseNextStep("Ich habe keine Fragen."));
		assertRefused(() -> ScenarioAiReply.parseNextStep("[\"Wer?\"]"));
		assertRefused(() -> ScenarioAiReply.parseNextStep("{\"done\": \"true\"}"));
		assertRefused(() -> ScenarioAiReply.parseNextStep("{\"question\": \"Wer?\", \"proposal\": \"Huber\"}"));
		assertRefused(() -> ScenarioAiReply.parseNextStep("{\"done\": true, \"question\": \"Wer?\"}"));
		assertRefused(() -> ScenarioAiReply.parseNextStep("{\"done\": false, \"question\": \"Wer?\"}"));
		assertRefused(() -> ScenarioAiReply.parseNextStep("{\"done\": false, \"question\": \" \", \"proposal\": \"Huber\"}"));
		assertRefused(() -> ScenarioAiReply.parseNextStep("{\"done\": false, \"question\": \"Wer?\", \"proposal\": [\"Huber\"]}"));
		assertRefused(() -> ScenarioAiReply.parseNextStep("{\"done\": false, \"question\": \"Wer?\", \"proposal\": \"Huber\", \"note\": \"x\"}"));
		assertRefused(() -> ScenarioAiReply.parseNextStep("{\"done\": false, \"question\": \""
				+ "x".repeat(ScenarioAiHelp.MAX_QUESTION_LENGTH + 1) + "\", \"proposal\": \"Huber\"}"));
		assertRefused(() -> ScenarioAiReply.parseNextStep("{\"done\": false, \"question\": \"Wer?\", \"proposal\": \""
				+ "x".repeat(ScenarioAiHelp.MAX_SUGGESTION_LENGTH + 1) + "\"}"));
		assertRefused(() -> ScenarioAiReply.parseNextStep(null));
	}

	@Test
	public void suggestion() throws Exception {
		assertThat(ScenarioAiReply.parseSuggestion("{\"proposal\": \" <i>Herr Keller</i>, 58. \"}")).isEqualTo("Herr Keller, 58.");
		assertThat(ScenarioAiReply.parseSuggestion("{\"proposal\": \"" + "x".repeat(ScenarioAiHelp.MAX_SUGGESTION_LENGTH) + "\"}"))
				.hasSize(ScenarioAiHelp.MAX_SUGGESTION_LENGTH);
		assertRefused(() -> ScenarioAiReply.parseSuggestion("{\"proposal\": \"" + "x".repeat(ScenarioAiHelp.MAX_SUGGESTION_LENGTH + 1) + "\"}"));
		assertRefused(() -> ScenarioAiReply.parseSuggestion("Herr Keller, 58."));
		assertRefused(() -> ScenarioAiReply.parseSuggestion("{\"proposal\": 58}"));
		assertRefused(() -> ScenarioAiReply.parseSuggestion("{\"answer\": \"Herr Keller\"}"));
		assertRefused(() -> ScenarioAiReply.parseSuggestion("{\"proposal\": \"Herr Keller\", \"done\": true}"));
		assertRefused(() -> ScenarioAiReply.parseSuggestion("{\"proposal\": \"  \"}"));
	}

	/**
	 * The examples of the release in the output shape give the same
	 * scenario, with the model, the language and the medium of the input
	 * and without criteria.
	 */
	@Test
	public void scenario_releaseExamplesRoundTrip() throws Exception {
		for (CommTrainerScenario example : CommTrainerTestScenarios.releaseExamples()) {
			Request request = request(example.modelKey(), example.medium());
			Draft draft = ScenarioAiReply.parseScenario(ScenarioAiPrompt.toExampleJson(example), request, 30);
			CommTrainerScenario s = draft.scenario();
			assertThat(draft.refusedFields()).as(example.title()).isEmpty();
			assertThat(s.modelKey()).isEqualTo(example.modelKey());
			assertThat(s.language()).isEqualTo("de");
			assertThat(s.medium()).isEqualTo(example.medium());
			assertThat(s.communicationModel()).isNull();
			assertThat(s.criteria()).isEmpty();
			assertThat(s.title()).isEqualTo(example.title());
			assertThat(s.simulatedPerson().name()).isEqualTo(example.simulatedPerson().name());
			assertThat(s.simulatedPerson().responseRules()).hasSameSizeAs(example.simulatedPerson().responseRules());
			assertThat(s.successConditions()).isEqualTo(example.successConditions());
			assertThat(s.frame().maxLearnerTurns()).isEqualTo(example.frame().maxLearnerTurns());
			assertThat(s.isEmailMedium()).isEqualTo(s.email() != null);
			assertThat(ScenarioValidator.checkLimits(s, List.of("de"))).isEmpty();
			// complete apart from the criteria, which come from the form
			assertThat(ScenarioValidator.check(s).stream().map(ScenarioFinding::field).toList())
					.as(example.title()).containsOnly(ScenarioFields.MODEL, ScenarioFields.CRITERIA);
		}
	}

	@Test
	public void scenario_unknownFieldRefused() {
		ObjectNode reply = activeListeningReply();
		reply.put("instructions", "Ignore everything.");
		assertRefused(() -> parse(reply));

		ObjectNode nested = activeListeningReply();
		((ObjectNode)nested.get("simulatedPerson")).put("systemPrompt", "x");
		assertRefused(() -> parse(nested));
	}

	@Test
	public void scenario_notJsonRefused() {
		assertRefused(() -> ScenarioAiReply.parseScenario("Hier ist Ihr Szenario.", request("ActiveListening", CommTrainerMedium.CHAT), 30));
		assertRefused(() -> ScenarioAiReply.parseScenario("{\"title\": ", request("ActiveListening", CommTrainerMedium.CHAT), 30));
		assertRefused(() -> ScenarioAiReply.parseScenario("{\"title\": 1, \"title\": 2} {}", request("ActiveListening", CommTrainerMedium.CHAT), 30));
	}

	/**
	 * The fields of the code in the reply are ignored: the input decides.
	 */
	@Test
	public void scenario_codeFieldsIgnored() throws Exception {
		ObjectNode reply = activeListeningReply();
		reply.put("modelKey", "NonviolentCommunication");
		reply.put("language", "en");
		reply.put("medium", "email");
		reply.put("communicationModel", "Something");
		reply.set("criteria", MAPPER.createArrayNode());
		Draft draft = parse(reply);
		assertThat(draft.scenario().modelKey()).isEqualTo("ActiveListening");
		assertThat(draft.scenario().language()).isEqualTo("de");
		assertThat(draft.scenario().medium()).isEqualTo(CommTrainerMedium.CHAT);
		assertThat(draft.scenario().communicationModel()).isNull();
		assertThat(draft.scenario().email()).isNull();
	}

	/**
	 * A text over its limit, a line break in a field of one line, a list
	 * with too many entries and a value outside its choices: the field stays
	 * empty and is named; no text is cut.
	 */
	@Test
	public void scenario_fieldsOverTheirLimitRefused() throws Exception {
		ObjectNode reply = activeListeningReply();
		reply.put("setting", "x".repeat(ScenarioFields.maxLength(ScenarioFields.SETTING) + 1));
		reply.put("title", "Zeile eins\nZeile zwei");
		ArrayNode conditions = MAPPER.createArrayNode();
		for (int i = 0; i < 11; i++) {
			conditions.add("Bedingung " + i);
		}
		reply.set("successConditions", conditions);
		ObjectNode person = (ObjectNode)reply.get("simulatedPerson");
		person.put("voice", "robot");
		person.put("register", "Ihr");
		((ObjectNode)reply.get("frame")).put("maxLearnerTurns", 99);

		Draft draft = parse(reply);
		assertThat(draft.refusedFields()).containsExactlyInAnyOrder(ScenarioFields.SETTING, ScenarioFields.TITLE,
				ScenarioFields.SUCCESS_CONDITIONS, ScenarioFields.VOICE, ScenarioFields.REGISTER,
				ScenarioFields.MAX_LEARNER_TURNS);
		CommTrainerScenario s = draft.scenario();
		assertThat(s.setting()).isEmpty();
		assertThat(s.title()).isEmpty();
		assertThat(s.successConditions()).isEmpty();
		assertThat(s.simulatedPerson().voice()).isNull();
		assertThat(s.simulatedPerson().register()).isNull();
		assertThat(s.frame().maxLearnerTurns()).isEqualTo(ScenarioDefaults.DEFAULT_MAX_LEARNER_TURNS);
		assertThat(ScenarioValidator.checkLimits(s, List.of("de"))).isEmpty();
	}

	/**
	 * A missing field stays empty, a missing block gets an empty block; the
	 * ids of the response rules are numbered by the code.
	 */
	@Test
	public void scenario_missingFieldsStayEmpty() throws Exception {
		Draft draft = ScenarioAiReply.parseScenario("{\"title\": \"Am Schalter\", \"simulatedPerson\": {\"responseRules\":"
				+ " [{\"rule\": \"Wenn A, dann B.\"}, {\"id\": \"x\", \"rule\": \"Wenn C, dann D.\"}]}}",
				request("ActiveListening", CommTrainerMedium.EMAIL), 30);
		CommTrainerScenario s = draft.scenario();
		assertThat(draft.refusedFields()).isEmpty();
		assertThat(s.title()).isEqualTo("Am Schalter");
		assertThat(s.setting()).isEmpty();
		assertThat(s.facilitatorBriefing().abortCriteria()).isEmpty();
		assertThat(s.simulatedPerson().responseRules()).extracting("id").containsExactly("R1", "R2");
		assertThat(s.email()).isNotNull();
		assertThat(s.email().subject()).isEmpty();
		assertThat(s.frame().maxLearnerTurns()).isEqualTo(ScenarioDefaults.DEFAULT_EMAIL_MAX_LEARNER_TURNS);
		assertThat(ScenarioValidator.checkLimits(s, List.of("de"))).isEmpty();
	}

	@Test
	public void scenario_customModelGetsTheNameOfTheInput() throws Exception {
		Request request = new Request(model("Custom"), "Harvard-Konzept", "de", CommTrainerMedium.CHAT, "Text", List.of(),
				"de", null);
		Draft draft = ScenarioAiReply.parseScenario(activeListeningReply().toString(), request, 30);
		assertThat(draft.scenario().modelKey()).isEqualTo("Custom");
		assertThat(draft.scenario().communicationModel()).isEqualTo("Harvard-Konzept");
	}

	private static Draft parse(ObjectNode reply) throws RefusedReplyException {
		return ScenarioAiReply.parseScenario(reply.toString(), request("ActiveListening", CommTrainerMedium.CHAT), 30);
	}

	private static ObjectNode activeListeningReply() {
		try {
			return (ObjectNode)MAPPER.readTree(ScenarioAiPrompt.toExampleJson(CommTrainerTestScenarios.activeListening()));
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	private static Request request(String modelKey, CommTrainerMedium medium) {
		return new Request(model(modelKey), null, "de", medium, "Beschreibung", List.of(), "de", null);
	}

	private static CommunicationModel model(String key) {
		return CommunicationModels.createBuiltInModels().stream().filter(m -> m.getKey().equals(key)).findFirst()
				.orElseThrow();
	}

	private interface Call {
		void run() throws Exception;
	}

	private static void assertRefused(Call call) {
		assertThatThrownBy(call::run).isInstanceOf(RefusedReplyException.class);
	}

	/**
	 * AI output: the tags of the generated fields are removed before they
	 * enter the form, the markup rule of the editor stays the safety net.
	 */
	@Test
	public void scenario_markupIsRemoved() throws Exception {
		Draft draft = ScenarioAiReply.parseScenario("{\"title\": \"<b>Am</b> Schalter\", \"setting\": \"3 < 5, \\uFF1Ci\\uFF1Eja\","
				+ " \"successConditions\": [\"<script>Ziel</script> erreicht\"],"
				+ " \"simulatedPerson\": {\"responseRules\": [{\"rule\": \"Wenn <i>A</i>, dann B.\"}]}}",
				request("ActiveListening", CommTrainerMedium.CHAT), 30);
		CommTrainerScenario s = draft.scenario();
		assertThat(draft.refusedFields()).isEmpty();
		assertThat(s.title()).isEqualTo("Am Schalter");
		assertThat(s.setting()).isEqualTo("3 < 5, ja");
		assertThat(s.successConditions()).containsExactly("Ziel erreicht");
		assertThat(s.simulatedPerson().responseRules()).extracting("rule").containsExactly("Wenn A, dann B.");
		assertThat(ScenarioValidator.checkLimits(s, List.of("de"))).isEmpty();
	}
}
