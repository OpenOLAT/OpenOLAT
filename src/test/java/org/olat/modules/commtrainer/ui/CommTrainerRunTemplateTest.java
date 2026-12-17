/**
 * <a href="https://www.openolat.org">
 * OpenOlat - Online Learning and Training</a><br>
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
package org.olat.modules.commtrainer.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.olat.modules.commtrainer.model.CommTrainerSpeaker.FACILITATOR;
import static org.olat.modules.commtrainer.model.CommTrainerSpeaker.LEARNER;
import static org.olat.modules.commtrainer.model.CommTrainerSpeaker.SIMULATED_PERSON;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.logging.log4j.Level;
import org.apache.velocity.VelocityContext;
import org.apache.velocity.app.VelocityEngine;
import org.apache.velocity.runtime.RuntimeConstants;
import org.apache.velocity.runtime.resource.loader.ClasspathResourceLoader;
import org.junit.Test;
import org.olat.core.gui.components.sections.SectionHeaderRenderer;
import org.olat.core.gui.render.StringOutput;
import org.olat.core.gui.translator.Translator;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.manager.CommTrainerTestScenarios;
import org.olat.modules.commtrainer.manager.ConversationAudioPlaylist;
import org.olat.modules.commtrainer.manager.ConversationAudioStore.AudioPart;
import org.olat.modules.commtrainer.model.CommTrainerEndReason;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation.CriterionFeedback;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation.Quote;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation.SpellingFinding;
import org.olat.modules.commtrainer.model.CommTrainerPhase;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Email;
import org.olat.modules.commtrainer.model.CommTrainerScenario.SimulatedPerson;
import org.olat.modules.commtrainer.model.CommTrainerSession;
import org.olat.modules.commtrainer.model.CommTrainerTurn;
import org.olat.user.UserInfoProfileConfig;

/**
 * Model output and scenario content are untrusted. The run template renders
 * every model text and every scenario text escaped: the test renders the
 * real template with Velocity and a stand-in for the render decorator, with
 * a markup payload in each field. Each payload has its own id, thus the test
 * also proves that the field reached the page.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerRunTemplateTest {

	private static final String TEMPLATE = "_content/comm_trainer_run.html";

	@Test
	public void chatWithEvaluation_everyModelAndScenarioTextIsEscaped() throws IOException {
		CommTrainerScenario scenario = withPayload(CommTrainerTestScenarios.activeListening());
		List<CommTrainerTurn> turns = List.of(
				new CommTrainerTurn(1, SIMULATED_PERSON, payload("opening"), null),
				new CommTrainerTurn(2, LEARNER, payload("learner"), null),
				new CommTrainerTurn(3, SIMULATED_PERSON, payload("reply"), null),
				new CommTrainerTurn(3, FACILITATOR, payload("hint"), CommTrainerTurn.CATEGORY_HINT),
				new CommTrainerTurn(4, LEARNER, "Zweiter Beitrag", null),
				new CommTrainerTurn(5, SIMULATED_PERSON, "Antwort", null),
				new CommTrainerTurn(5, FACILITATOR, payload("goal"), CommTrainerTurn.CATEGORY_GOAL));
		CriterionFeedback k1 = new CriterionFeedback("K1", payload("criterion"), Integer.valueOf(2), payload("leveltext"),
				payload("assessment"), List.of(new Quote(payload("quote"), null, false)), payload("suggestion"),
				payload("better"), true, List.of(new SpellingFinding(payload("wrong"), payload("correct"), Integer.valueOf(2))),
				false);
		CommTrainerEvaluation evaluation = new CommTrainerEvaluation(payload("summary"), List.of(k1), payload("nexttask"),
				payload("personview"));
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.DONE,
				CommTrainerEndReason.GOAL, 1, turns, 2, 6, evaluation, null, false);

		String html = render(CommTrainerChatView.of(scenario, snapshot, new KeyTranslator()));

		assertEscaped(html, "title", "model", "setting", "briefing", "goalfield", "person", "opening", "learner", "reply",
				"hint", "goal", "criterion", "leveltext", "assessment", "quote", "suggestion", "better", "wrong", "correct",
				"summary", "nexttask", "personview");
	}

	@Test
	public void email_everyModelAndScenarioTextIsEscaped() throws IOException {
		CommTrainerScenario scenario = withPayload(CommTrainerTestScenarios.email());
		List<CommTrainerTurn> turns = List.of(
				new CommTrainerTurn(1, SIMULATED_PERSON, payload("opening"), null, payload("subject")),
				new CommTrainerTurn(2, LEARNER, payload("learner") + "\n> " + payload("quoteline"), null,
						payload("learnersubject")),
				new CommTrainerTurn(3, SIMULATED_PERSON, payload("reply"), null, payload("replysubject")));
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.CONVERSATION,
				null, 1, turns, 1, 2, null, null, false);

		String html = render(CommTrainerChatView.of(scenario, snapshot, new KeyTranslator(), payload("displayname")));

		assertEscaped(html, "title", "person", "opening", "subject", "learner", "quoteline", "learnersubject", "reply",
				"replysubject", "displayname", "learneraddress", "personaddress");
	}

	@Test
	public void earlyAbort_reasonIsEscaped() throws IOException {
		CommTrainerScenario scenario = withPayload(CommTrainerTestScenarios.activeListening());
		List<CommTrainerTurn> turns = List.of(
				new CommTrainerTurn(1, SIMULATED_PERSON, "Opening", null),
				new CommTrainerTurn(2, LEARNER, "Text", null),
				new CommTrainerTurn(2, FACILITATOR, payload("abort"), CommTrainerTurn.CATEGORY_ABORT));
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.DONE,
				CommTrainerEndReason.ABORT, 1, turns, 1, 6, null, null, true);

		String html = render(CommTrainerChatView.of(scenario, snapshot, new KeyTranslator()));

		assertEscaped(html, "abort");
	}

	/**
	 * The voice mode in a running chat: the indicator, the level meter and
	 * the switch "Auto" (the markup of the toggle switch of the form, without
	 * the hint text), the texts of the script, and the mark of the two turns
	 * that do not count.
	 */
	@Test
	public void voiceChat_controlsAndUncountedTurns() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		List<CommTrainerTurn> turns = List.of(
				new CommTrainerTurn(1, SIMULATED_PERSON, "Opening", null),
				new CommTrainerTurn(2, LEARNER, "Hm hrm", CommTrainerTurn.CATEGORY_UNCOUNTED),
				new CommTrainerTurn(3, SIMULATED_PERSON, "Wie bitte?", CommTrainerTurn.CATEGORY_UNCOUNTED),
				new CommTrainerTurn(4, LEARNER, "Was ist passiert?", null),
				new CommTrainerTurn(5, SIMULATED_PERSON, "Das Gesuch.", null));
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.CONVERSATION,
				null, 1, turns, 1, 6, null, null, false);
		CommTrainerChatView view = CommTrainerChatView.of(scenario, snapshot, new KeyTranslator());
		assertThat(view.getTurns()).extracting(CommTrainerChatView.TurnRow::isUncounted)
			.containsExactly(false, true, true, false, false);

		String html = render(view, true);

		assertThat(html).containsOnlyOnce("o_comm_trainer_voice_record o_sel_commtrainer_voice_record")
			.containsOnlyOnce("<button type=\"button\" role=\"switch\" aria-checked=\"false\" class=\"o_button_toggle o_toggle_off o_comm_trainer_voice_auto o_sel_commtrainer_voice_auto\" aria-labelledby=\"c1_auto\">")
			.contains("<span id=\"c1_auto\">voice.auto[]</span>", "<span class=\"o_on\">on[]</span><span class=\"o_off\">off[]</span>",
					"o_comm_trainer_voice_indicator",
					"o_comm_trainer_voice_meter", "data-msg-listening=\"voice.auto.listening[]\"",
					"data-msg-pending=\"voice.auto.pending[]\"", "data-msg-hidden=\"voice.auto.hidden[]\"",
					"data-label-cancel=\"voice.cancel[]\"", "data-state-recording=\"voice.state.recording[]\"",
					"data-msg-permission-timeout=\"voice.error.permission[]\"",
					"data-msg-permission-timeout-auto=\"voice.error.permission.auto[]\"",
					"data-upload-url=\"/m/voice/upload\"")
			.doesNotContain("voice.auto.hint", "type=\"checkbox\"");
		assertThat(html.split("turn\\.uncounted\\[\\]", -1)).hasSize(3);
		// the switch has no name: the form never sends it
		assertThat(html).doesNotContain("name=\"auto");
	}

	/**
	 * The level meter and the indicator are hidden until the script shows
	 * them, and [hidden] wins over the display rules of the trainer (browser
	 * check 1.12.2026: an empty grey bar while idle).
	 */
	@Test
	public void voice_meterAndIndicatorHiddenUntilTheScriptShowsThem() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.CONVERSATION,
				null, 1, turns(), 2, 6, null, null, false);

		String html = render(CommTrainerChatView.of(scenario, snapshot, new KeyTranslator()), true);

		assertThat(html).contains(".o_comm_trainer [hidden] { display: none !important; }",
				"<span class=\"progress o_comm_trainer_voice_meter\" aria-hidden=\"true\" hidden>",
				"<span class=\"o_comm_trainer_voice_indicator o_small\" hidden>")
			.doesNotContainPattern("voice_(meter|indicator)[^}]*display:\\s*inline-block");
	}

	/**
	 * The input area in its three states: audio off (text only, no speech
	 * controls, no texts of the voice script, no reply audio), audio on in
	 * the mode "Text" (the button group and the text field marked for the
	 * script, the reply audio stays) and in the mode "Speech" (the speech
	 * input in place of the text field and the send button).
	 */
	@Test
	public void inputArea_audioOffTextAndSpeech() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.CONVERSATION,
				null, 1, turnsWithUncounted(), 2, 6, null, null, false);
		CommTrainerChatView view = CommTrainerChatView.of(scenario, snapshot, new KeyTranslator());

		String off = render(view, true, Map.of("audioOn", Boolean.FALSE, "voiceMode", Boolean.FALSE));
		String text = render(view, true, Map.of("audioOn", Boolean.TRUE, "voiceMode", Boolean.FALSE));
		String speech = render(view, true, Map.of("audioOn", Boolean.TRUE, "voiceMode", Boolean.TRUE));

		assertThat(off).contains("o_comm_trainer_input o_sel_commtrainer_input form-group")
			.doesNotContain("class=\"o_comm_trainer_input_mode", "data-input-mode", "o_comm_trainer_voice_conf",
					"o_comm_trainer_voice_record", "o_sel_commtrainer_voice_auto", "o_comm_trainer_voice_play");
		assertInOrder(text, "o_comm_trainer_voice_conf", "o_comm_trainer_voice_play",
				"<div class=\"o_comm_trainer_input_mode\">",
				"o_comm_trainer_input o_sel_commtrainer_input form-group", "data-input-mode=\"text\"");
		assertThat(text).doesNotContain("o_comm_trainer_voice_record", "class=\"progress o_comm_trainer_voice_meter");
		assertInOrder(speech, "<div class=\"o_comm_trainer_input_mode\">",
				"o_comm_trainer_voice_input o_sel_commtrainer_voice_input\" data-input-mode=\"voice\"",
				"o_comm_trainer_voice_meter", "o_comm_trainer_voice_record", "o_comm_trainer_voice_auto",
				"o_comm_trainer_voice_status", "<div class=\"o_button_group\">");
		assertThat(speech).doesNotContain("o_comm_trainer_input o_sel_commtrainer_input form-group", "data-input-mode=\"text\"");
	}

	/**
	 * One generic AI notice with the AI icon, the same with and without the
	 * speech features: no provider, no model, no notice of speech. The
	 * preview adds that nothing is stored; a stored conversation shows the
	 * access notice instead, as the second paragraph of the same box.
	 */
	@Test
	public void aiNotice_genericWithAiIcon() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.CONVERSATION,
				null, 1, turns(), 2, 6, null, null, false);
		CommTrainerChatView view = CommTrainerChatView.of(scenario, snapshot, new KeyTranslator());

		for (String html : List.of(render(view, true), render(view, false))) {
			String notice = html.substring(html.indexOf("<div class=\"o_info o_block_with_icon_left o_sel_commtrainer_ai_notice\">"));
			notice = notice.substring(0, notice.indexOf("</div></div>"));
			assertThat(notice).contains("<i class=\"o_icon o_icon-lg o_icon_ai\" aria-hidden=\"true\"></i>");
			// one box: the AI notice first, the notice on storage as its second paragraph
			assertInOrder(notice, "<p>ai.notice[]</p>", "<p class=\"o_sel_commtrainer_preview_notice\">preview.notice[]</p>");
			assertThat(html).doesNotContain("voice.notice").doesNotContain("o_sel_commtrainer_access_notice");
		}

		String stored = render(view, false, Map.of("accessNoticeKey", "access.notice.EVALUATION",
				"accessNoticeSel", "o_sel_commtrainer_access_evaluation"));
		assertInOrder(stored, "o_sel_commtrainer_ai_notice", "<p>ai.notice[]</p>",
				"<p class=\"o_sel_commtrainer_access_notice o_sel_commtrainer_access_evaluation\">access.notice.EVALUATION[]</p>");
		assertThat(stored).containsOnlyOnce("o_block_with_icon_left");
		assertThat(stored).doesNotContain("preview.notice");

		// the e-mail scenario has its own wording
		CommTrainerChatView email = CommTrainerChatView.of(CommTrainerTestScenarios.email(), snapshot, new KeyTranslator());
		assertThat(render(email, false)).contains("ai.notice.email[]");
	}

	/**
	 * Without the consent to the AI the box replaces the start, the question
	 * on the entry and stands above a running conversation, exactly once per
	 * view. It has no button: as in the quiz, no button opens the consent
	 * dialog again. Only with "Off" it names the AI settings.
	 */
	@Test
	public void aiConsentBox_replacesTheStart() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CommTrainerChatView before = CommTrainerChatView.of(scenario, null, new KeyTranslator());
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.CONVERSATION,
				null, 1, turns(), 2, 6, null, null, false);
		CommTrainerChatView running = CommTrainerChatView.of(scenario, snapshot, new KeyTranslator());

		assertThat(render(before, false)).doesNotContain("o_sel_commtrainer_ai_consent");
		assertThat(render(running, false)).doesNotContain("o_sel_commtrainer_ai_consent");

		Map<String, Object> refused = Map.of("aiConsentBox", Boolean.TRUE);
		String start = render(before, false, refused);
		assertThat(start.split("o_sel_commtrainer_ai_consent", -1)).hasSize(2);
		assertInOrder(start, "o_sel_commtrainer_ai_notice", "o_comm_trainer_level", "o_sel_commtrainer_ai_consent",
				"ai.consent.required[]", "ai.consent.coach[]");
		assertThat(start).doesNotContain("ai.consent.settings").doesNotContain("ai.consent.open");
		String consentBox = start.substring(start.indexOf("o_sel_commtrainer_ai_consent"));
		consentBox = consentBox.substring(0, consentBox.indexOf("</div>"));
		assertThat(consentBox).doesNotContain("<a ").doesNotContain("o_button_group");

		String off = render(before, false, Map.of("aiConsentBox", Boolean.TRUE, "aiConsentOff", Boolean.TRUE));
		assertInOrder(off, "o_sel_commtrainer_ai_consent", "ai.consent.required[]", "ai.consent.coach[]",
				"ai.consent.settings[]");

		String resume = render(running, false, Map.of("aiConsentBox", Boolean.TRUE, "resumeText", "resume"));
		assertThat(resume.split("o_sel_commtrainer_ai_consent", -1)).hasSize(2);
		assertInOrder(resume, "o_comm_trainer_resume", "o_sel_commtrainer_ai_consent");

		String conversation = render(running, false, refused);
		assertThat(conversation.split("o_sel_commtrainer_ai_consent", -1)).hasSize(2);
		assertInOrder(conversation, "o_sel_commtrainer_ai_notice", "o_sel_commtrainer_ai_consent");
	}

	/**
	 * The footer of the conversation panel while the conversation runs: the
	 * button group of the input mode, the compact slider with the label that
	 * carries the context help, the switch "Audio", then the input. The
	 * heading keeps only the title and the counter. No footer at the end.
	 */
	@Test
	public void footer_sliderHelpAndAudio_notAtTheEnd() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CommTrainerSession.Snapshot running = new CommTrainerSession.Snapshot(CommTrainerPhase.CONVERSATION,
				null, 1, turns(), 2, 6, null, null, false);
		CommTrainerSession.Snapshot waiting = new CommTrainerSession.Snapshot(CommTrainerPhase.WAITING,
				null, 1, turns(), 2, 6, null, null, false);
		CommTrainerSession.Snapshot done = new CommTrainerSession.Snapshot(CommTrainerPhase.DONE,
				CommTrainerEndReason.LEARNER, 1, turns(), 2, 6, evaluation(), null, false);

		String during = render(CommTrainerChatView.of(scenario, running, new KeyTranslator()), true);
		String pending = render(CommTrainerChatView.of(scenario, waiting, new KeyTranslator()), true);
		String chat = render(CommTrainerChatView.of(scenario, running, new KeyTranslator()), false);
		String after = render(CommTrainerChatView.of(scenario, done, new KeyTranslator()), true);

		assertInOrder(during, "o_comm_trainer_transcript", "<div class=\"panel-heading\">", "transcript.title[",
				"o_comm_trainer_counter", "o_comm_trainer_messages",
				"<div class=\"panel-footer o_comm_trainer_footer\">", "o_comm_trainer_footer_tools",
				"<div class=\"o_comm_trainer_level o_sel_commtrainer_level\" data-help-label=\"level.help[]\">",
				"<div class=\"o_comm_trainer_audio\">", "<span aria-hidden=\"true\">audio[]</span>",
				"<div class=\"o_comm_trainer_input_frame\">", "<div class=\"o_comm_trainer_input_mode\">",
				"o_comm_trainer_voice_input");
		String heading = during.substring(during.indexOf("class=\"panel panel-default o_comm_trainer_transcript"),
				during.indexOf("o_comm_trainer_messages"));
		assertThat(heading).doesNotContain("o_sel_commtrainer_level", "class=\"o_comm_trainer_audio");
		// the slider stays while the reply is pending, without the input
		assertInOrder(pending, "panel-footer o_comm_trainer_footer", "o_sel_commtrainer_level");
		assertThat(pending).doesNotContain("class=\"o_comm_trainer_input_mode", "o_sel_commtrainer_voice_input",
				"o_comm_trainer_input o_sel_commtrainer_input form-group");
		// without the speech features: no switch "Audio"
		assertThat(chat).contains("o_comm_trainer_level o_sel_commtrainer_level")
			.doesNotContain("class=\"o_comm_trainer_audio", "class=\"o_comm_trainer_input_mode");
		assertThat(after).doesNotContain("panel-footer", "o_sel_commtrainer_level", "class=\"o_comm_trainer_audio",
				"class=\"o_comm_trainer_input_mode", "level.help");
	}

	/**
	 * The pending reply of the Simulated person: the small AI animation of
	 * OpenOlat in the row of the reply, with its live region, no spinner. The
	 * transcript is open and no toggle while the conversation runs.
	 */
	@Test
	public void waiting_smallAiAnimationInTheReplyRow() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.WAITING,
				null, 1, List.of(new CommTrainerTurn(1, SIMULATED_PERSON, "Opening", null),
						new CommTrainerTurn(2, LEARNER, "Text", null)), 1, 6, null, null, false);

		String html = render(CommTrainerChatView.of(scenario, snapshot, new KeyTranslator()));

		assertNoSpinner(html);
		assertThat(html).containsOnlyOnce("<svg class=\"o_ai_pulse o_ai_pulse_active o_ai_pulse_sm\"")
			.contains("aria-label=\"OpenOlat AI\"");
		assertInOrder(html, "o_comm_trainer_waiting\" role=\"status\"", "o_ai_pulse_sm", "thinking[");
		assertThat(html).contains("<div id=\"c1_transcript\">")
			.doesNotContain("c1_transcript_toggle", "panel panel-default o_comm_trainer_evaluation", "o_comm_trainer_conclusion");
	}

	/**
	 * The pending evaluation: the transcript collapsed, the panel of the
	 * evaluation with the placeholder of the large AI animation and the text
	 * below it, no spinner, no conclusion yet.
	 */
	@Test
	public void evaluating_placeholderWithLargeAiAnimation() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.EVALUATING,
				CommTrainerEndReason.LEARNER, 1, turns(), 2, 6, null, null, false);

		String html = render(CommTrainerChatView.of(scenario, snapshot, new KeyTranslator()));

		assertNoSpinner(html);
		assertCollapsedTranscript(html);
		assertInOrder(html, "o_comm_trainer_transcript", "o_comm_trainer_evaluation",
				"o_comm_trainer_ai_placeholder o_comm_trainer_waiting\" role=\"status\"",
				"<svg class=\"o_ai_pulse o_ai_pulse_active o_ai_pulse_lg\"", "evaluation.pending[]");
		assertThat(html).containsOnlyOnce("o_ai_pulse_active")
			.doesNotContain("o_comm_trainer_conclusion");
	}

	/**
	 * The end view: the collapsed transcript, the evaluation with the summary
	 * and a collapsible section header per chapter (chart and criteria, all
	 * open), then the conclusion in a panel of its own: the view of the
	 * Simulated person with the name in the heading and the next task.
	 */
	@Test
	public void done_threePanelsInOrder_chaptersWithSectionHeader() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CommTrainerEvaluation evaluation = evaluation();
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.DONE,
				CommTrainerEndReason.GOAL, 1, turns(), 2, 6, evaluation, null, false);
		CommTrainerChatView view = CommTrainerChatView.of(scenario, snapshot, new KeyTranslator());
		assertThat(view.getCriteriaCharts()).hasSize(1);

		String html = render(view);

		assertNoSpinner(html);
		assertCollapsedTranscript(html);
		assertInOrder(html, "o_comm_trainer_transcript", "c1_transcript_toggle",
				"panel panel-default o_comm_trainer_evaluation",
				"<h3 class=\"o_section_title h4 o_section_toggle o_link_plain\" id=\"c1_evaluation_toggle\"",
				"<div id=\"c1_evaluation\" class=\"panel-collapse collapse in o_section_content\" data-state-key=\"start:evaluation\">",
				"<p class=\"o_comm_trainer_summary\">Summary</p>", "c1_chart_0_toggle",
				"c1_criterion_0_toggle", "c1_criterion_1_toggle", "c1_criterion_2_toggle",
				"panel panel-info o_comm_trainer_conclusion", "evaluation.conclusion[]",
				"<h4>evaluation.simulated.view[" + scenario.simulatedPerson().name() + "]</h4>", "Person view",
				"<h4>evaluation.next.task[]</h4>", "Next task");
		// four chapters: h4 toggles, open, each with its collapsible body, in the open evaluation panel
		assertThat(html.split("<h4 class=\"o_section_title o_section_toggle o_link_plain\"", -1)).hasSize(5);
		assertThat(html.split("aria-expanded=\"true\"", -1)).hasSize(6);
		assertThat(html).contains("<div id=\"c1_chart_0\" class=\"collapse in o_section_content\"",
				"<div id=\"c1_criterion_2\" class=\"collapse in o_section_content\"", "data-state-key=\"start:criterion:2\"");
	}

	/**
	 * An evaluation without the blocks of the debriefing and with one rated
	 * criterion: the criteria only, no summary, no chart, no conclusion.
	 */
	@Test
	public void done_withoutBlocks_criteriaOnly() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CommTrainerEvaluation evaluation = new CommTrainerEvaluation("", List.of(criterion("K1", "Zuhoeren", 2)), "", "");
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.DONE,
				CommTrainerEndReason.LEARNER, 1, turns(), 2, 6, evaluation, null, false);

		String html = render(CommTrainerChatView.of(scenario, snapshot, new KeyTranslator()));

		assertThat(html).contains("c1_criterion_0_toggle")
			.doesNotContain("o_comm_trainer_conclusion", "c1_chart_0_toggle", "o_comm_trainer_summary");
	}

	/**
	 * An abort without evaluation and a failed evaluation: the panel of the
	 * evaluation holds the note or the error, no conclusion panel.
	 */
	@Test
	public void abortedAndFailed_evaluationPanelWithNoteOrError() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CommTrainerSession.Snapshot aborted = new CommTrainerSession.Snapshot(CommTrainerPhase.DONE,
				CommTrainerEndReason.ABORT, 1, List.of(new CommTrainerTurn(1, SIMULATED_PERSON, "Opening", null),
						new CommTrainerTurn(2, LEARNER, "Text", null),
						new CommTrainerTurn(2, FACILITATOR, "Beleidigung", CommTrainerTurn.CATEGORY_ABORT)),
				1, 6, null, null, true);
		CommTrainerSession.Snapshot failed = new CommTrainerSession.Snapshot(CommTrainerPhase.DONE,
				CommTrainerEndReason.LEARNER, 1, turns(), 2, 6, null, "evaluation.error", false);

		String abortedHtml = render(CommTrainerChatView.of(scenario, aborted, new KeyTranslator()));
		String failedHtml = render(CommTrainerChatView.of(scenario, failed, new KeyTranslator()));

		assertCollapsedTranscript(abortedHtml);
		assertInOrder(abortedHtml, "o_comm_trainer_evaluation", "class=\"o_note\"", "evaluation.aborted.early[Beleidigung.]");
		assertThat(abortedHtml).doesNotContain("o_comm_trainer_conclusion", "o_section_title o_section_toggle o_link_plain\" id=\"c1_criterion");
		assertCollapsedTranscript(failedHtml);
		assertInOrder(failedHtml, "o_comm_trainer_evaluation", "class=\"o_error\" role=\"alert\"", "evaluation.error[]");
		assertThat(failedHtml).doesNotContain("o_comm_trainer_conclusion");
	}

	/**
	 * The voice mode: the image of the AI animation at the record control
	 * (transcription) and at the button of the reply audio (synthesis), hidden
	 * until the script shows it, no spinner.
	 */
	@Test
	public void voice_aiAnimationAtRecordAndReplyHidden() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.CONVERSATION,
				null, 1, List.of(new CommTrainerTurn(1, SIMULATED_PERSON, "Opening", null)), 0, 6, null, null, false);

		String html = render(CommTrainerChatView.of(scenario, snapshot, new KeyTranslator()), true);

		assertNoSpinner(html);
		String image = "<img class=\"o_ai_pulse_xs o_comm_trainer_voice_ai\" src=\"/static/images/openolat/o_ai_pulse_icon_active.svg\" alt=\"OpenOlat AI\" hidden>";
		assertThat(html.split(java.util.regex.Pattern.quote(image), -1)).hasSize(3);
		assertInOrder(html, "o_comm_trainer_voice_play", image, "class=\"o_comm_trainer_voice_indicator",
				"o_comm_trainer_voice_record", image);
	}

	/**
	 * The end view with a spoken Learner turn: the replay in the footer of
	 * the conversation panel, below the end line, with its status line; each
	 * counted turn marked for the replay (with the index of its part if it has
	 * audio), the split button with the menu and the status of the audio
	 * download.
	 */
	@Test
	public void done_withAudio_replayAndSplitButton() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.DONE,
				CommTrainerEndReason.LEARNER, 1, turnsWithUncounted(), 2, 6, evaluation(), null, false);
		ConversationAudioPlaylist playlist = ConversationAudioPlaylist.of(List.of(
				new AudioPart(1, SIMULATED_PERSON, "audio/mpeg", 10), new AudioPart(2, LEARNER, "audio/webm", 10),
				new AudioPart(3, SIMULATED_PERSON, "audio/mpeg", 10), new AudioPart(4, LEARNER, "audio/webm", 10),
				new AudioPart(5, SIMULATED_PERSON, "audio/mpeg", 10), new AudioPart(7, SIMULATED_PERSON, "audio/mpeg", 10)),
				snapshot.turns());
		Map<String, Object> extra = new HashMap<>();
		extra.put("replayAvailable", Boolean.TRUE);
		extra.put("audioPlaylist", playlist);
		extra.put("audioFileName", "Trainer_<b>.wav");

		String html = render(CommTrainerChatView.of(scenario, snapshot, new KeyTranslator()), true, extra);

		assertInOrder(html, "o_comm_trainer_transcript", "c1_transcript_toggle",
				"<div id=\"c1_transcript\" class=\"panel-collapse collapse", "o_comm_trainer_end",
				"<div class=\"panel-footer o_comm_trainer_footer o_comm_trainer_replay_footer\">",
				"o_comm_trainer_replay o_sel_commtrainer_replay", "data-playlist-url=\"/m/voice/audio/conversation.m3u\"",
				"data-transcript-id=\"c1_transcript\"", "data-file-name=\"Trainer_&lt;b&gt;.wav\"", "data-msg-blocked=\"replay.error.blocked[]\"",
				"o_comm_trainer_replay_play", "replay.play[]", "o_comm_trainer_replay_stop",
				"<p class=\"o_comm_trainer_replay_status o_small\" role=\"status\"></p>", "</div>",
				"o_comm_trainer_evaluation");
		String heading = html.substring(html.indexOf("o_comm_trainer_transcript"), html.indexOf("id=\"c1_transcript\""));
		assertThat(heading).doesNotContain("o_comm_trainer_replay");
		// counted turns: the opening (part 0), the uncounted pair has no mark, the spoken turn
		// (part 1), its reply (part 2), the typed turn without audio, the last reply (part 3)
		assertInOrder(html, "data-replay-turn='1' data-audio-index='0'", "Hm hrm", "Wie bitte?",
				"data-replay-turn='4' data-audio-index='1'", "data-replay-turn='5' data-audio-index='2'",
				"data-replay-turn='6'>", "data-replay-turn='7' data-audio-index='3'");
		assertThat(html.split("data-replay-turn='", -1)).hasSize(6);
		assertInOrder(html, "<div class=\"o_button_group\">", "btn-group o_comm_trainer_download_group",
				"o_comm_trainer_download_status");
	}

	/**
	 * Without a spoken Learner turn: no replay, no marks, a plain download
	 * button without menu.
	 */
	@Test
	public void done_withoutAudio_plainDownloadButton() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.DONE,
				CommTrainerEndReason.LEARNER, 1, turns(), 2, 6, evaluation(), null, false);
		Map<String, Object> extra = new HashMap<>();
		extra.put("replayAvailable", Boolean.FALSE);
		extra.put("audioPlaylist", ConversationAudioPlaylist.empty());

		String html = render(CommTrainerChatView.of(scenario, snapshot, new KeyTranslator()), true, extra);

		assertThat(html).doesNotContain("o_comm_trainer_replay o_sel", "data-replay-turn='", "data-audio-index",
				"o_comm_trainer_download_group", "o_comm_trainer_download_status")
			.contains("<div class=\"o_button_group\">");
	}

	/**
	 * The briefing is a panel with the scenario title as h3 toggle: open
	 * before the start only, collapsed from the start of the conversation on,
	 * in the chat, with speech and in the e-mail, and at the end. It stays a
	 * toggle. The AI notice is above it, outside of anything that collapses.
	 */
	@Test
	public void briefingPanel_openOnlyBeforeTheStart() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CommTrainerSession.Snapshot running = new CommTrainerSession.Snapshot(CommTrainerPhase.CONVERSATION,
				null, 1, turns(), 2, 6, null, null, false);
		CommTrainerSession.Snapshot waiting = new CommTrainerSession.Snapshot(CommTrainerPhase.WAITING,
				null, 1, turns(), 2, 6, null, null, false);
		CommTrainerSession.Snapshot email = new CommTrainerSession.Snapshot(CommTrainerPhase.CONVERSATION,
				null, 1, List.of(new CommTrainerTurn(1, SIMULATED_PERSON, "Opening", null, "Anfrage")), 0, 2, null, null, false);
		CommTrainerSession.Snapshot done = new CommTrainerSession.Snapshot(CommTrainerPhase.DONE,
				CommTrainerEndReason.LEARNER, 1, turns(), 2, 6, evaluation(), null, false);

		String before = render(CommTrainerChatView.of(scenario, null, new KeyTranslator()));
		String during = render(CommTrainerChatView.of(scenario, running, new KeyTranslator()));
		String speech = render(CommTrainerChatView.of(scenario, waiting, new KeyTranslator()), true);
		String mail = render(CommTrainerChatView.of(CommTrainerTestScenarios.email(), email, new KeyTranslator()));
		String after = render(CommTrainerChatView.of(scenario, done, new KeyTranslator()));

		assertInOrder(before, "o_sel_commtrainer_ai_notice", "panel panel-default o_comm_trainer_briefing_panel",
				"<div class=\"panel-heading\">", "id=\"c1_briefing_toggle\"", "aria-expanded=\"true\"",
				"<div id=\"c1_briefing\" class=\"panel-collapse collapse o_section_content o_comm_trainer_briefing in\" data-state-key=\"start\">",
				"<div class=\"panel-body\">", "<dl>", "</dl>");
		for (String html : List.of(during, speech, mail, after)) {
			assertInOrder(html, "o_sel_commtrainer_ai_notice", "panel panel-default o_comm_trainer_briefing_panel",
					"<h3 class=\"o_section_title h4 o_section_toggle o_link_plain collapsed\" id=\"c1_briefing_toggle\"",
					"aria-expanded=\"false\"",
					"<div id=\"c1_briefing\" class=\"panel-collapse collapse o_section_content o_comm_trainer_briefing\" data-state-key=\"start\">",
					"<dl>", "</dl>");
		}
		// the notice is outside of the panel
		assertThat(before.indexOf("o_sel_commtrainer_ai_notice")).isLessThan(before.indexOf("o_comm_trainer_briefing_panel"));
		// the start: the slider and the button below the closed panel
		String afterPanel = before.substring(before.indexOf("</dl>"));
		assertInOrder(afterPanel, "</div>", "</div>", "</div>", "o_comm_trainer_level", "<div class=\"o_button_group\">");
	}

	/**
	 * The speech bubbles: the Simulated person in the soft swatch of the first
	 * theme colour, the Learner in the soft swatch of blue, no colour of their own.
	 */
	@Test
	public void chat_personBubbleWithSoftThemeSwatch() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.CONVERSATION,
				null, 1, turns(), 2, 6, null, null, false);

		String html = render(CommTrainerChatView.of(scenario, snapshot, new KeyTranslator()));

		assertThat(html.split("o_im_message_group o_comm_trainer_person o_color_background o_swatch_theme1 o_swatch_soft\"", -1))
			.hasSize(3);
		assertThat(html.split("o_im_message_group o_im_message_me o_comm_trainer_me o_color_background o_swatch_blue o_swatch_soft\"", -1))
			.hasSize(3);
		assertThat(html)
			.doesNotContainPattern("background(-color)?:\\s*#").doesNotContain("--o-theme1-50");
	}

	/**
	 * The print view: the same parts as the end view, all open, nothing to
	 * click, the turns that do not count with their mark, the print dialog
	 * only without the PDF service.
	 */
	@Test
	public void print_allPartsOpen_nothingInteractive() throws IOException {
		CommTrainerScenario scenario = withPayload(CommTrainerTestScenarios.activeListening());
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.DONE,
				CommTrainerEndReason.LEARNER, 1, turnsWithUncounted(), 2, 6, evaluation(), null, false);
		CommTrainerChatView view = CommTrainerChatView.of(scenario, snapshot, new KeyTranslator());

		String pdf = renderPrint(view, false);
		String print = renderPrint(view, true);

		assertInOrder(pdf, "o_print_brand", "<h2>Gespr&auml;ch &lt;&amp;&gt;</h2>",
				"<div class=\"o_block_large_bottom o_repo_user_header_container\">", "<div class=\"o_repo_user_header\">",
				"o_comm_trainer_briefing_panel", "<dl>", "config.model[]", "</dl>",
				"o_comm_trainer_transcript", "transcript.title[", "Opening", "Hm hrm", "turn.uncounted[]", "Antwort",
				"o_comm_trainer_end", "transcript.end[]",
				"o_comm_trainer_evaluation", "evaluation.title[", "o_comm_trainer_summary\">Summary", "c1_criterion_0",
				"Level text", "o_comm_trainer_conclusion", "Person view", "Next task");
		assertThat(pdf).doesNotContain("<button", "o_section_toggle", "collapse", "btn", "data-replay-turn",
				"o_comm_trainer_voice", "o_ai_pulse", "aria-expanded", "window.print()", "<img src=x")
			.contains("o_swatch_theme1 o_swatch_soft");
		assertThat(print).contains("window.print();");
		// A4: the page rule, no scroll block, the chart scales with the page, no break in a bubble
		assertThat(pdf).contains("@page { size: A4 portrait; }",
				".o_comm_trainer_print .o_scrollblock { overflow: visible; }",
				".o_comm_trainer_print .radarChart svg { max-width: 100%; height: auto; }",
				"this.setAttribute('viewBox', '0 0 ' + parseFloat(w) + ' ' + parseFloat(h));",
				"page-break-inside: avoid; break-inside: avoid;",
				// the commands of the user card are not printed
				".o_comm_trainer_print .o_user_info_profile_cmds { display: none !important; }");
		// the page rule leaves the margins and the 1240 px body of the theme print rules alone
		assertThat(pdf).doesNotContain("@page { size: A4 portrait; margin", "16cm");
		// the context card left, the person right
		assertInOrder(pdf, "<div class=\"o_repo_user_header\">", "</div>", "o_comm_trainer_briefing_panel");
		// the logo in the corner of the first page, as the print view of the member list sizes it
		assertThat(pdf).contains(".o_comm_trainer_print #o_print_brand { position: absolute; top: 1cm; right: 1cm; width: 5cm; height: 4cm; }",
				".o_comm_trainer_print #o_print_brand img { width: 100%;");
	}

	/**
	 * The print of a stored run for a coach with the access "Evaluation
	 * only": the briefing and the evaluation, no transcript. The view of such
	 * a run has no turns at all.
	 */
	@Test
	public void print_withoutConversation_evaluationOnly() throws IOException {
		CommTrainerScenario scenario = withPayload(CommTrainerTestScenarios.activeListening());
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.DONE,
				CommTrainerEndReason.LEARNER, 1, List.of(), 2, 6, evaluation(), null, false);
		CommTrainerChatView view = CommTrainerChatView.of(scenario, snapshot, new KeyTranslator());

		String pdf = renderPrint(view, false, false, null);

		assertInOrder(pdf, "o_comm_trainer_briefing_panel", "o_comm_trainer_evaluation", "c1_criterion_0",
				"o_comm_trainer_conclusion", "Person view");
		assertThat(pdf).doesNotContain("o_comm_trainer_transcript", "transcript.title[", "transcript.end[]");
	}

	/**
	 * The print of a stored run without evaluation: the note of the run in
	 * the evaluation panel, no conclusion.
	 */
	@Test
	public void print_storedRunWithoutEvaluation_reason() throws IOException {
		CommTrainerScenario scenario = withPayload(CommTrainerTestScenarios.activeListening());
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.DONE,
				CommTrainerEndReason.LEARNER, 1, turnsWithUncounted(), 2, 6, null, null, false);
		CommTrainerChatView view = CommTrainerChatView.of(scenario, snapshot, new KeyTranslator());

		String pdf = renderPrint(view, false, true, "Verworfen <&>");

		assertInOrder(pdf, "o_comm_trainer_transcript", "o_comm_trainer_evaluation",
				"<div class=\"o_note\">Verworfen &lt;&amp;&gt;</div>");
		assertThat(pdf).doesNotContain("o_comm_trainer_conclusion");
	}

	/**
	 * A quote that matches a Learner turn is the bubble of the Learner, as in
	 * the transcript: the label of the Learner, the soft swatch of blue and
	 * the note of the turn. A quote that does not match gets no bubble, only
	 * its note. The better wording stays plain text. Same in the print view,
	 * without portraits.
	 */
	@Test
	public void evaluation_learnerQuotesAsBubbles_unmatchedQuoteWithout() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CriterionFeedback k1 = new CriterionFeedback("K1", "Zuhoeren", Integer.valueOf(2), "Level text", "Assessment",
				List.of(new Quote("Was ist passiert?", Integer.valueOf(4), true), new Quote("Erfunden", null, false)), "",
				"Besser so", false, List.of(), false);
		CommTrainerEvaluation evaluation = withBlocks(List.of(k1));
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.DONE,
				CommTrainerEndReason.LEARNER, 1, List.of(new CommTrainerTurn(1, SIMULATED_PERSON, "Opening", null),
						new CommTrainerTurn(2, LEARNER, "Hm hrm", CommTrainerTurn.CATEGORY_UNCOUNTED),
						new CommTrainerTurn(3, SIMULATED_PERSON, "Wie bitte?", CommTrainerTurn.CATEGORY_UNCOUNTED),
						new CommTrainerTurn(4, LEARNER, "Was ist passiert?", null),
						new CommTrainerTurn(5, SIMULATED_PERSON, "Antwort", null)), 1, 6, evaluation, null, false);
		CommTrainerChatView view = CommTrainerChatView.of(scenario, snapshot, new KeyTranslator());

		for (String html : List.of(render(view, false), renderPrint(view, false))) {
			String chapter = html.substring(html.indexOf("c1_criterion_0"));
			assertInOrder(chapter, "<blockquote class=\"o_comm_trainer_quote\">",
					"<div class=\"o_comm_trainer_turn o_comm_trainer_turn_me\">", "<div class=\"o_im_from\">role.learner[]</div>",
					"o_im_message_group o_im_message_me o_comm_trainer_me o_color_background o_swatch_blue o_swatch_soft",
					"Was ist passiert?", "o_comm_trainer_quote_label\">evaluation.quote[1]</div>", "</blockquote>",
					"<blockquote class=\"o_comm_trainer_quote_unverified\">", "Erfunden",
					"evaluation.quote.unverified[]", "</blockquote>",
					"<dt>evaluation.better[]</dt>", "<dd class=\"o_markdown_striped\">Besser so</dd>");
			String unmatched = chapter.substring(chapter.indexOf("o_comm_trainer_quote_unverified"), chapter.indexOf("evaluation.better[]"));
			assertThat(unmatched).doesNotContain("o_swatch", "o_comm_trainer_turn", "o_im_message_group");
		}
	}

	/**
	 * The rows of the trainer on the context card of the print header, left:
	 * the scenario and the date, escaped, after the course and the course
	 * element. The card of the person on the right has no actions.
	 */
	@Test
	public void print_contextRowsEscaped_userCardWithoutActions() {
		List<CommTrainerInfoCardController.Row> rows = CommTrainerInfoCardController.trainerRows(new KeyTranslator(),
				"Szenario <b>\"x\"</b>", "01.12.2026 14:05");

		assertThat(rows).extracting(CommTrainerInfoCardController.Row::label).containsExactly("print.scenario[]", "print.date[]");
		assertThat(rows).extracting(CommTrainerInfoCardController.Row::value)
			.containsExactly("Szenario &lt;b&gt;&quot;x&quot;&lt;/b&gt;", "01.12.2026 14:05");
		assertThat(CommTrainerInfoCardController.trainerRows(new KeyTranslator(), "Szenario", "")).hasSize(1);

		UserInfoProfileConfig config = CommTrainerPrintController.printProfileConfig();
		assertThat(config.isChatEnabled()).isFalse();
		assertThat(config.isCoachingLinkEnabled()).isFalse();
		assertThat(config.isUserManagementLinkEnabled()).isFalse();
	}

	/**
	 * The hints of the Facilitator in the transcript are the box "important",
	 * in the run view and in the print view.
	 */
	@Test
	public void facilitatorHint_importantBox() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.DONE,
				CommTrainerEndReason.LEARNER, 1, turnsWithUncounted(), 2, 6, evaluation(), null, false);
		CommTrainerChatView view = CommTrainerChatView.of(scenario, snapshot, new KeyTranslator());

		for (String html : List.of(render(view), renderPrint(view, false))) {
			assertThat(html).contains("<div class=\"o_important_with_icon o_comm_trainer_facilitator\">")
				.doesNotContain("o_tip");
		}
	}

	/**
	 * A failed synthesis of the newest reply: the note instead of the button
	 * and the AI animation, the mark for the script; without a failure the
	 * button and the hidden note for the script. The texts of the script have
	 * the message for the status line.
	 */
	@Test
	public void voiceReply_failedSynthesisShowsTheNote() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.CONVERSATION,
				null, 1, List.of(new CommTrainerTurn(1, SIMULATED_PERSON, "Opening", null)), 0, 6, null, null, false);
		CommTrainerChatView view = CommTrainerChatView.of(scenario, snapshot, new KeyTranslator());

		String failed = render(view, true, Map.of("voiceReplyFailed", Boolean.TRUE));
		String ok = render(view, true);

		String reply = failed.substring(failed.indexOf("<div class=\"o_comm_trainer_voice_reply\""));
		reply = reply.substring(0, reply.indexOf("</div>"));
		assertThat(reply).contains("data-audio-failed=\"true\"",
				"<span class=\"o_small o_muted o_comm_trainer_voice_failed\"><i class=\"o_icon o_icon_warn\" aria-hidden=\"true\"> </i> voice.error.synthesis[]</span>")
			.doesNotContain("o_comm_trainer_voice_play", "o_comm_trainer_voice_ai");
		assertThat(ok).contains("o_comm_trainer_voice_play",
				"<span class=\"o_small o_muted o_comm_trainer_voice_failed\" hidden>",
				"data-msg-synthesis=\"voice.error.synthesis[]\"")
			.doesNotContain("data-audio-failed");
	}

	/**
	 * The end while the last reply is spoken: the conversation panel stays
	 * open as it ran, without the footer; no end line, no evaluation, no
	 * replay. The texts of the voice script carry the mark and the bound of
	 * the wait, the run template the function that reports the end.
	 */
	@Test
	public void endHold_conversationStaysUntilTheReplyIsSpoken() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		List<CommTrainerTurn> turns = List.of(new CommTrainerTurn(1, SIMULATED_PERSON, "Opening", null),
				new CommTrainerTurn(2, LEARNER, "Text", null), new CommTrainerTurn(3, SIMULATED_PERSON, "Reply", null),
				new CommTrainerTurn(3, FACILITATOR, "", CommTrainerTurn.CATEGORY_GOAL));
		CommTrainerSession.Snapshot snapshot = new CommTrainerSession.Snapshot(CommTrainerPhase.EVALUATING,
				CommTrainerEndReason.GOAL, 1, turns, 3, 6, null, null, false);
		CommTrainerChatView view = CommTrainerChatView.of(scenario, snapshot, new KeyTranslator());
		Map<String, Object> hold = new HashMap<>();
		hold.put("endHold", Boolean.TRUE);
		hold.put("endHoldMs", "60000");
		hold.put("replayAvailable", Boolean.TRUE);
		hold.put("audioPlaylist", ConversationAudioPlaylist.empty());
		hold.put("voiceReplyIndex", Integer.valueOf(2));

		String held = render(view, true, hold);
		String shown = render(view, true, Map.of("endHold", Boolean.FALSE));

		assertThat(held).contains("<div id=\"c1_transcript\">", "data-end-hold=\"true\" data-end-hold-ms=\"60000\"",
				"window.o_commTrainerEndHold = function() {", "o_ffXHREvent('endhold','played',false,false);",
				"o_comm_trainer_voice_play")
			.doesNotContain("c1_transcript_toggle", "panel-footer", "o_comm_trainer_end\"",
					"panel panel-default o_comm_trainer_evaluation", "o_comm_trainer_replay o_sel");
		assertCollapsedTranscript(shown);
		assertThat(shown).contains("panel panel-default o_comm_trainer_evaluation", "window.o_commTrainerEndHold = null;")
			.doesNotContain("data-end-hold");
	}

	/**
	 * The footer of the running conversation: the slider without scale ticks,
	 * aligned with the texts beside it; on a phone the input mode and "Audio"
	 * in the first row and the slider in the second. The radios of the input
	 * mode get the text of their label as accessible name. The newest row
	 * scrolls into view only if the newest Learner turn is in view. The focus
	 * stays on the heading of the evaluation across the redraws.
	 */
	@Test
	public void footerLayout_scrollAndFocusScripts() throws IOException {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		CommTrainerSession.Snapshot running = new CommTrainerSession.Snapshot(CommTrainerPhase.CONVERSATION,
				null, 1, turns(), 2, 6, null, null, false);

		String html = render(CommTrainerChatView.of(scenario, running, new KeyTranslator()), true);

		assertThat(html).contains(".o_comm_trainer_footer_tools .ui-slider-pip { display: none; }",
				".o_comm_trainer_footer_tools .ui-slider-horizontal.ui-slider-pips { margin-bottom: 0; }",
				".o_comm_trainer_footer_tools > div { display: flex; align-items: center; min-height: 2em; }",
				".o_comm_trainer_footer_tools .o_comm_trainer_level { order: 3; flex: 1 1 100%; margin: 0; }",
				"jQuery('.o_comm_trainer_input_mode input[type=\"radio\"]').each(function() {",
				"label.find('script, input').remove();",
				"var atEnd = !mine || mine === last || mine.getBoundingClientRect().top < viewport;",
				"if (focusState.key && focusState.key === evaluationKey) {",
				// the end view takes the focus once per change of the controller, without a scroll
				"var focusToken = '0';", "el.focus({ preventScroll: true });",
				// the input takes the focus only at the end of the conversation or from the input area
				"var toInput = atEnd || focusState.inInput;", "if (toInput) {");
		assertThat(html).doesNotContainPattern("textarea'\\)\\.focus\\(\\)");
	}

	private static String renderPrint(CommTrainerChatView view, boolean printDialog) throws IOException {
		return renderPrint(view, printDialog, true, null);
	}

	private static String renderPrint(CommTrainerChatView view, boolean printDialog, boolean showConversation,
			String reason) throws IOException {
		Map<String, Object> context = new HashMap<>();
		context.put("view", view);
		context.put("showConversation", Boolean.valueOf(showConversation));
		context.put("reason", reason);
		context.put("mediumKey", view.getMediumKey());
		context.put("briefingKey", "print");
		context.put("print", Boolean.TRUE);
		context.put("printDialog", Boolean.valueOf(printDialog));
		context.put("printTitle", "Gespr\u00E4ch <&>");
		return evaluate("_content/comm_trainer_print.html", context);
	}

	private static CommTrainerEvaluation evaluation() {
		return withBlocks(List.of(criterion("K1", "Zuhoeren", 2), criterion("K2", "Spiegeln", 1),
				criterion("K3", "Fragen", 3)));
	}

	/**
	 * @return The evaluation with the three blocks of the debriefing
	 */
	private static CommTrainerEvaluation withBlocks(List<CriterionFeedback> criteria) {
		return new CommTrainerEvaluation("Summary", criteria, "Next task", "Person view");
	}

	private static List<CommTrainerTurn> turnsWithUncounted() {
		return List.of(new CommTrainerTurn(1, SIMULATED_PERSON, "Opening", null),
				new CommTrainerTurn(2, LEARNER, "Hm hrm", CommTrainerTurn.CATEGORY_UNCOUNTED),
				new CommTrainerTurn(3, SIMULATED_PERSON, "Wie bitte?", CommTrainerTurn.CATEGORY_UNCOUNTED),
				new CommTrainerTurn(4, LEARNER, "Gesprochen", null),
				new CommTrainerTurn(5, SIMULATED_PERSON, "Antwort", null),
				new CommTrainerTurn(5, FACILITATOR, "Hinweis", CommTrainerTurn.CATEGORY_HINT),
				new CommTrainerTurn(6, LEARNER, "Getippt", null),
				new CommTrainerTurn(7, SIMULATED_PERSON, "Letzte Antwort", null));
	}

	private static List<CommTrainerTurn> turns() {
		return List.of(new CommTrainerTurn(1, SIMULATED_PERSON, "Opening", null),
				new CommTrainerTurn(2, LEARNER, "Text", null),
				new CommTrainerTurn(3, SIMULATED_PERSON, "Reply", null),
				new CommTrainerTurn(4, LEARNER, "Second", null));
	}

	private static CriterionFeedback criterion(String id, String name, int level) {
		return new CriterionFeedback(id, name, Integer.valueOf(level), "Level text", "Assessment", List.of(), "", "", false,
				List.of(), false);
	}

	private static void assertNoSpinner(String html) {
		assertThat(html).doesNotContain("o_icon-spin", "o_icon_pending");
	}

	/**
	 * The transcript at the end: a toggle in the heading, collapsed, and the
	 * end line below the collapsed body.
	 */
	private static void assertCollapsedTranscript(String html) {
		assertInOrder(html, "<h3 class=\"o_section_title h4 o_section_toggle o_link_plain collapsed\" id=\"c1_transcript_toggle\"",
				"aria-expanded=\"false\"", "<div id=\"c1_transcript\" class=\"panel-collapse collapse o_section_content\" data-state-key=\"start:transcript\">",
				"o_comm_trainer_end");
	}

	private static void assertInOrder(String html, String... parts) {
		int from = 0;
		for (String part : parts) {
			int index = html.indexOf(part, from);
			assertThat(index).as(part).isGreaterThanOrEqualTo(0);
			from = index + part.length();
		}
	}

	private static String payload(String id) {
		return "<img src=x data-f=" + id + " onerror=alert(1)>\"'";
	}

	private static void assertEscaped(String html, String... ids) {
		assertThat(html).doesNotContain("<img src=x");
		for (String id : ids) {
			assertThat(html).as(id).contains("&lt;img src=x data-f=" + id + " onerror=alert(1)&gt;");
		}
	}

	private static String render(CommTrainerChatView view) throws IOException {
		return render(view, false);
	}

	private static String render(CommTrainerChatView view, boolean voice) throws IOException {
		return render(view, voice, Map.of());
	}

	private static String render(CommTrainerChatView view, boolean voice, Map<String, Object> extra) throws IOException {
		Map<String, Object> context = new HashMap<>();
		context.put("view", view);
		context.put("mediumKey", view.getMediumKey());
		context.put("briefingKey", "start");
		context.put("levelIndex", Integer.valueOf(1));
		context.put("voiceAvailable", Boolean.valueOf(voice));
		// with the speech features: audio on and the input mode "Speech", the defaults
		context.put("audioOn", Boolean.valueOf(voice));
		context.put("voiceMode", Boolean.valueOf(voice));
		context.put("voiceUrl", "/m/voice");
		context.put("voiceMaxSeconds", "60");
		context.put("voiceReplyIndex", Integer.valueOf(view.getTurns().size() - 1));
		context.put("voiceReplyKey", "s1/5");
		context.put("readOnly", Boolean.FALSE);
		context.put("evaluationFocus", "0");
		context.put("focusInput", Boolean.TRUE);
		context.putAll(extra);
		return evaluate(TEMPLATE, context);
	}

	/**
	 * Renders a template of the trainer with Velocity: the shared parts and
	 * the AI animation are a #parse from the class path, as in the running
	 * system.
	 */
	private static String evaluate(String name, Map<String, Object> values) throws IOException {
		String template;
		try (InputStream in = CommTrainerRunController.class.getResourceAsStream(name)) {
			assertThat(in).as(name).isNotNull();
			template = new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		VelocityEngine engine = new VelocityEngine();
		engine.setProperty(RuntimeConstants.RESOURCE_LOADERS, "classpath");
		engine.setProperty("resource.loader.classpath.class", ClasspathResourceLoader.class.getName());
		engine.init();
		VelocityContext context = new VelocityContext();
		context.put("r", new RenderStub());
		context.put("f", new FormStub());
		values.forEach(context::put);
		StringWriter out = new StringWriter();
		engine.evaluate(context, out, name, template);
		return out.toString();
	}

	private static CommTrainerScenario withPayload(CommTrainerScenario s) {
		SimulatedPerson p = s.simulatedPerson();
		SimulatedPerson person = new SimulatedPerson(payload("person"), p.role(), p.situation(), p.persona(), p.register(),
				p.openingLine(), p.hiddenInterests(), p.responseRules(), p.learnerRole(), p.surfaceTopics(),
				p.disclosureBlockers(), p.antiPatterns(), p.restraintRule(), p.closingRule(), p.voice(), p.voiceMood());
		Email email = s.email() == null ? null : new Email(s.email().subject(), payload("personaddress"),
				s.email().simulatedPersonSignature(), s.email().learnerName(), payload("learneraddress"));
		return new CommTrainerScenario(s.modelKey(), s.language(), payload("title"), payload("model"),
				payload("setting"), payload("briefing"), payload("goalfield"), s.successConditions(), person,
				s.facilitatorBriefing(), s.frame(), s.criteria(), s.medium(), email);
	}

	/**
	 * The methods of the render decorator that the template calls. The
	 * section header is the markup of <code>SectionHeaderRenderer</code>; a
	 * translation returns the key with its arguments as they come.
	 */
	public static class RenderStub {

		public String escapeHtml(String text) {
			return StringHelper.escapeHtml(text);
		}

		public String translate(String key, Object... args) {
			StringBuilder sb = new StringBuilder(key).append('[');
			for (int i = 0; args != null && i < args.length; i++) {
				sb.append(i == 0 ? "" : "|").append(args[i]);
			}
			return sb.append(']').toString();
		}

		public boolean isTrue(Object value) {
			return Boolean.TRUE.equals(value);
		}

		public boolean isNotEmpty(Object value) {
			return value != null && !value.toString().isEmpty();
		}

		public boolean isEmpty(Object value) {
			return !isNotEmpty(value);
		}

		public String render(String name) {
			return "";
		}

		public String render(String name, String arg) {
			return "";
		}

		public boolean visible(String name) {
			return true;
		}

		public boolean available(String name) {
			return false;
		}

		public String getCId() {
			return "c1";
		}

		public String sectionHeader(String id, String title, int level, boolean collapsible, boolean expanded) {
			StringOutput sb = new StringOutput();
			SectionHeaderRenderer.render(sb, id, title, SectionHeaderRenderer.Level.TITLE, level, collapsible, expanded,
					new KeyTranslator());
			return sb.toString();
		}

		public String staticLink(String path) {
			return "/static/" + path;
		}
	}

	public static class FormStub {

		public boolean hasError(String name) {
			return false;
		}

		public String ffXHREvent(String key, String value, boolean dirtyCheck, boolean pushState) {
			return "o_ffXHREvent('" + key + "','" + value + "'," + dirtyCheck + "," + pushState + ")";
		}
	}

	private static class KeyTranslator implements Translator {

		@Override
		public String getPackageName() {
			return CommTrainerChatView.class.getPackageName();
		}

		@Override
		public String translate(String key) {
			return key + "[]";
		}

		@Override
		public String translate(String key, String... args) {
			return key + "[" + (args == null ? "" : String.join("|", args)) + "]";
		}

		@Override
		public String translate(String key, String[] args, Level missingTranslationLogLevel) {
			return translate(key, args);
		}

		@Override
		public String translate(String key, String[] args, int recursionLevel, boolean fallBackToDefaultLocale) {
			return translate(key, args);
		}

		@Override
		public Locale getLocale() {
			return Locale.GERMAN;
		}

		@Override
		public void setLocale(Locale locale) {
			//
		}
	}


}
