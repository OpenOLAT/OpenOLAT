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
 * frentix GmbH, http://www.frentix.com
 * <p>
 */
package org.olat.modules.commtrainer.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;

import org.junit.Test;
import org.olat.core.commons.services.ai.AiUserPreference;
import org.olat.core.id.Identity;
import org.olat.core.id.Roles;
import org.olat.core.util.StringHelper;
import org.olat.core.util.filter.FilterFactory;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.CommTrainerConfig;
import org.olat.modules.commtrainer.manager.CommTrainerInputValidator;
import org.olat.modules.commtrainer.manager.CommTrainerInputValidator.Limits;
import org.olat.modules.commtrainer.manager.CommTrainerRunTarget;
import org.olat.modules.commtrainer.manager.CommTrainerTestScenarios;
import org.olat.modules.commtrainer.manager.ConversationAudioPlaylist;
import org.olat.modules.commtrainer.manager.ConversationAudioStore.AudioPart;
import org.olat.modules.commtrainer.manager.ConversationRuntime;
import org.olat.modules.commtrainer.manager.FacilitatorPolicy;
import org.olat.modules.commtrainer.manager.ScenarioResolver;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;
import org.olat.modules.commtrainer.model.CommTrainerEndReason;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerPhase;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerSession;
import org.olat.modules.commtrainer.model.CommTrainerSession.VoiceCheck;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;
import org.olat.modules.commtrainer.model.CommTrainerTurn;
import org.olat.modules.commtrainer.model.FacilitatorVerdict;
import org.olat.modules.commtrainer.model.FacilitatorVerdict.Reason;
import org.olat.modules.commtrainer.model.FacilitatorVerdict.Verdict;
import org.olat.modules.commtrainer.ui.CommTrainerRunController.AiConsent;
import org.olat.modules.commtrainer.ui.CommTrainerRunController.InputErrors;
import org.olat.modules.commtrainer.ui.CommTrainerVoiceMapper.UploadResult;
import org.olat.repository.RepositoryEntry;

/**
 * The choice of the scenario in the run view, without a GUI: a running
 * session keeps its scenario, a new start plays the configured one. The
 * e-mail form: the subject comes from its field, each error goes to its
 * field, the text field follows the limits of the medium.
 *
 * Initial date: 2026-11-20<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerRunControllerTest {

	private static final Limits CHAT = CommTrainerInputValidator.limits(CommTrainerMedium.CHAT, 2000, 3000);
	private static final Limits EMAIL = CommTrainerInputValidator.limits(CommTrainerMedium.EMAIL, 2000, 3000);

	private final CommTrainerScenario defaultScenario = CommTrainerTestScenarios.activeListening();

	/**
	 * The notice of a started conversation shows the access of the coaches
	 * that the start read, the one the run is stored with, also if the course
	 * element sets another access now. Before the start, and for a preview
	 * without run target, the setting of the course element.
	 */
	@Test
	public void noticeAccess_startValueOfTheConversation() {
		ModuleConfiguration config = new ModuleConfiguration();
		config.setStringValue(CommTrainerConfig.CONFIG_KEY_COACH_ACCESS, CommTrainerCoachAccess.PRIVATE.name());
		ConversationRuntime started = ConversationRuntime.start(defaultScenario, 1);
		started.setRunTarget(new CommTrainerRunTarget(mock(Identity.class), mock(RepositoryEntry.class), "node",
				CommTrainerCoachAccess.CONVERSATION));
		ConversationRuntime preview = ConversationRuntime.start(defaultScenario, 1);

		assertThat(CommTrainerRunController.noticeAccess(started, config)).isEqualTo(CommTrainerCoachAccess.CONVERSATION);
		assertThat(CommTrainerRunController.noticeAccess(null, config)).isEqualTo(CommTrainerCoachAccess.PRIVATE);
		assertThat(CommTrainerRunController.noticeAccess(preview, config)).isEqualTo(CommTrainerCoachAccess.PRIVATE);
	}

	/**
	 * A course element without a stored scenario is not configured: nothing
	 * to play, no fallback.
	 */
	@Test
	public void scenarioToPlay_withoutScenarioPlaysNothing() {
		assertThat(CommTrainerRunController.scenarioToPlay(null, new ModuleConfiguration())).isNull();
		assertThat(CommTrainerRunController.scenarioToPlay(null, null)).isNull();
		ModuleConfiguration unreadable = new ModuleConfiguration();
		unreadable.setStringValue(CommTrainerConfig.CONFIG_KEY_SCENARIO, "{broken");
		assertThat(CommTrainerRunController.scenarioToPlay(null, unreadable)).isNull();
	}

	/**
	 * Nothing to play: a Learner gets one neutral message; an administrator,
	 * owner or coach gets the case (no scenario, unreadable, incomplete or
	 * invalid), with the course editor and the publishing, in German and in
	 * English, and no text of the scenario.
	 */
	@Test
	public void notConfiguredKey_byCaseAndRole() throws IOException {
		ModuleConfiguration missing = new ModuleConfiguration();
		ModuleConfiguration unreadable = new ModuleConfiguration();
		unreadable.setStringValue(CommTrainerConfig.CONFIG_KEY_SCENARIO, "{broken");
		CommTrainerScenario s = defaultScenario;
		CommTrainerScenario untitled = new CommTrainerScenario(s.modelKey(), s.language(), " ", s.communicationModel(),
				s.setting(), s.learnerBriefing(), s.conversationGoal(), s.successConditions(), s.simulatedPerson(),
				s.facilitatorBriefing(), s.frame(), s.criteria(), s.medium(), s.email());
		ModuleConfiguration invalid = stored(untitled);
		assertThat(ScenarioResolver.playable(invalid)).isNull();

		for (ModuleConfiguration config : List.of(missing, unreadable, invalid)) {
			assertThat(CommTrainerRunController.notConfiguredKey(config, false))
					.isEqualTo(CommTrainerRunController.ERROR_NOT_CONFIGURED);
		}
		assertThat(CommTrainerRunController.notConfiguredKey(missing, true))
				.isEqualTo(CommTrainerRunController.ERROR_NOT_CONFIGURED_MISSING);
		assertThat(CommTrainerRunController.notConfiguredKey(null, true))
				.isEqualTo(CommTrainerRunController.ERROR_NOT_CONFIGURED_MISSING);
		assertThat(CommTrainerRunController.notConfiguredKey(unreadable, true))
				.isEqualTo(CommTrainerRunController.ERROR_NOT_CONFIGURED_UNREADABLE);
		assertThat(CommTrainerRunController.notConfiguredKey(invalid, true))
				.isEqualTo(CommTrainerRunController.ERROR_NOT_CONFIGURED_INVALID);

		for (String lang : List.of("de", "en")) {
			Properties props = new Properties();
			try (InputStream in = CommTrainerRunController.class.getResourceAsStream("_i18n/LocalStrings_" + lang + ".properties")) {
				props.load(in);
			}
			String publish = "de".equals(lang) ? "publizieren Sie danach den Kurs erneut" : "then publish the course again";
			String editor = "de".equals(lang) ? "Kurseditor" : "course editor";
			for (String key : List.of(CommTrainerRunController.ERROR_NOT_CONFIGURED_MISSING,
					CommTrainerRunController.ERROR_NOT_CONFIGURED_UNREADABLE, CommTrainerRunController.ERROR_NOT_CONFIGURED_INVALID)) {
				assertThat(props.getProperty(key)).as(lang + ": " + key).contains(editor, publish).doesNotContain("{0}");
			}
			assertThat(props.getProperty(CommTrainerRunController.ERROR_NOT_CONFIGURED)).as(lang)
					.doesNotContain(editor, "publi");
		}
	}

	/**
	 * The Author chose another scenario after the start: the running session
	 * plays and evaluates the scenario it started with.
	 */
	@Test
	public void scenarioToPlay_runningSessionKeepsItsScenario() {
		CommTrainerScenario other = otherScenario();
		ConversationRuntime running = ConversationRuntime.start(other, 1);
		CommTrainerScenario s = CommTrainerRunController.scenarioToPlay(running, stored(defaultScenario));
		assertThat(s).isSameAs(other);
	}

	@Test
	public void scenarioToPlay_endedSessionKeepsItsScenarioForTheEvaluation() {
		CommTrainerScenario other = otherScenario();
		ConversationRuntime ended = ConversationRuntime.start(other, 1);
		ended.endByLearner();
		assertThat(ended.getPhase()).isNotEqualTo(CommTrainerPhase.CONVERSATION);
		assertThat(CommTrainerRunController.scenarioToPlay(ended, new ModuleConfiguration())).isSameAs(other);
	}

	/**
	 * The voice gate of the view and of the voice mapper handler: never for
	 * an e-mail scenario.
	 */
	@Test
	public void isVoiceAllowed_onlyForTheChat() {
		assertThat(CommTrainerRunController.isVoiceAllowed(defaultScenario)).isTrue();
		assertThat(CommTrainerRunController.isVoiceAllowed(CommTrainerTestScenarios.email())).isFalse();
		assertThat(CommTrainerRunController.isVoiceAllowed(null)).isFalse();
		assertThat(CommTrainerRunController.ERROR_VOICE_MEDIUM).isEqualTo("voice.error.medium");
	}

	/**
	 * The subject of a Learner e-mail is the value of the subject field, also
	 * when the Learner changed the prefilled subject. The chat has no subject.
	 */
	@Test
	public void learnerSubject_fromTheFieldInEmail() {
		assertThat(CommTrainerRunController.learnerSubject(CommTrainerMedium.EMAIL, "Mein Betreff")).isEqualTo("Mein Betreff");
		assertThat(CommTrainerRunController.learnerSubject(CommTrainerMedium.EMAIL, "")).isEmpty();
		assertThat(CommTrainerRunController.learnerSubject(CommTrainerMedium.CHAT, "Mein Betreff")).isNull();

		ConversationRuntime session = ConversationRuntime.start(CommTrainerTestScenarios.email(), 1);
		assertThat(session.nextLearnerSubject()).isEqualTo("Re: Mahnung vom 3. November");
		String subject = CommTrainerRunController.learnerSubject(CommTrainerMedium.EMAIL, "Ihre Mahnung: Grund");
		assertThat(CommTrainerRunController.validateInput(EMAIL, subject, "Guten Tag").isValid()).isTrue();
		assertThat(session.addLearnerTurn(subject, "Guten Tag")).isTrue();
		assertThat(session.getTurns().get(1).subject()).isEqualTo("Ihre Mahnung: Grund");
		// the prefill of the next e-mail answers the subject that the Learner sent
		assertThat(session.nextLearnerSubject()).isEqualTo("Re: Ihre Mahnung: Grund");
	}

	/**
	 * A subject error goes to the subject field, a body error to the text
	 * field; both show after one send.
	 */
	@Test
	public void validateInput_routesErrorsToTheirField() {
		InputErrors subjectOnly = CommTrainerRunController.validateInput(EMAIL, "  ", "Guten Tag");
		assertThat(subjectOnly.subjectError()).isEqualTo(CommTrainerInputValidator.ERROR_SUBJECT_EMPTY);
		assertThat(subjectOnly.textError()).isNull();
		assertThat(subjectOnly.isValid()).isFalse();

		InputErrors textOnly = CommTrainerRunController.validateInput(EMAIL, "Re: Mahnung", " \n ");
		assertThat(textOnly.subjectError()).isNull();
		assertThat(textOnly.textError()).isEqualTo(CommTrainerInputValidator.ERROR_EMPTY);

		InputErrors both = CommTrainerRunController.validateInput(EMAIL, "x".repeat(151), "y".repeat(3001));
		assertThat(both.subjectError()).isEqualTo(CommTrainerInputValidator.ERROR_SUBJECT_TOO_LONG);
		assertThat(both.textError()).isEqualTo(CommTrainerInputValidator.ERROR_EMAIL_TOO_LONG);

		InputErrors valid = CommTrainerRunController.validateInput(EMAIL, "x".repeat(150), "y".repeat(3000));
		assertThat(valid.isValid()).isTrue();

		// the chat ignores the subject and keeps its character limit
		InputErrors chat = CommTrainerRunController.validateInput(CHAT, null, "a".repeat(2001));
		assertThat(chat.subjectError()).isNull();
		assertThat(chat.textError()).isEqualTo(CommTrainerInputValidator.ERROR_TOO_LONG);
		assertThat(CommTrainerRunController.validateInput(CHAT, null, "Hallo").isValid()).isTrue();

		// the reply to an e-mail: a typed quote line counts, a verified one does not
		String answered = "z".repeat(3000);
		assertThat(CommTrainerRunController.validateInput(EMAIL, "Re: Mahnung", "Guten Tag\n> " + answered, answered).isValid()).isTrue();
		assertThat(CommTrainerRunController.validateInput(EMAIL, "Re: Mahnung", "Guten Tag\n> " + "w".repeat(3000), answered).textError())
			.isEqualTo(CommTrainerInputValidator.ERROR_EMAIL_TOO_LONG);
	}

	/**
	 * The text field follows the limits of the medium: an e-mail longer than
	 * the 2000 characters of the chat field is valid, the larger field has no
	 * length check of its own (the browser counts a line break twice).
	 */
	@Test
	public void limits_byMedium() {
		Limits email = EMAIL;
		Limits chat = CHAT;
		assertThat(CommTrainerRunController.inputRows(email)).isEqualTo(CommTrainerRunController.EMAIL_INPUT_ROWS)
			.isBetween(10, 12);
		assertThat(CommTrainerRunController.inputRows(chat)).isEqualTo(CommTrainerRunController.CHAT_INPUT_ROWS).isEqualTo(3);
		assertThat(CommTrainerRunController.textLengthCheck(email)).isEqualTo(-1);
		assertThat(CommTrainerRunController.textLengthCheck(chat)).isEqualTo(2000);
		// the limit of the administration
		assertThat(CommTrainerRunController.textLengthCheck(CommTrainerInputValidator.limits(CommTrainerMedium.CHAT, 500, 3000)))
			.isEqualTo(500);

		String body = "Guten Tag\r\n\r\n" + "Ein Satz mit Inhalt. ".repeat(130);
		assertThat(body.length()).isGreaterThan(2000);
		assertThat(CommTrainerRunController.validateInput(EMAIL, "Re: Mahnung", body).isValid()).isTrue();
	}

	/**
	 * The entry asks only for a running conversation with a Learner turn:
	 * not without a session, not before the first Learner turn, not after
	 * the end.
	 */
	@Test
	public void isResumeQuestion_runningVsFinishedVsNone() {
		assertThat(CommTrainerRunController.isResumeQuestion(null)).isFalse();
		ConversationRuntime s = ConversationRuntime.start(defaultScenario, 1);
		assertThat(CommTrainerRunController.isResumeQuestion(s.snapshot())).isFalse();

		assertThat(s.addLearnerTurn("Guten Tag")).isTrue();
		// the reply is pending
		assertThat(s.getPhase()).isEqualTo(CommTrainerPhase.WAITING);
		assertThat(CommTrainerRunController.isResumeQuestion(s.snapshot())).isTrue();
		s.failTurn("error.turn");
		assertThat(s.getPhase()).isEqualTo(CommTrainerPhase.TURN_FAILED);
		assertThat(CommTrainerRunController.isResumeQuestion(s.snapshot())).isTrue();
		assertThat(s.retryLastTurn()).isTrue();
		s.applyTurnResult("Was wollen Sie?", null);
		assertThat(s.getPhase()).isEqualTo(CommTrainerPhase.CONVERSATION);
		assertThat(CommTrainerRunController.isResumeQuestion(s.snapshot())).isTrue();

		// ended: too short (DONE) and with an evaluation pending (EVALUATING)
		// too short: no evaluation, the phase is DONE
		assertThat(s.endByLearner()).isFalse();
		assertThat(s.getPhase()).isEqualTo(CommTrainerPhase.DONE);
		assertThat(CommTrainerRunController.isResumeQuestion(s.snapshot())).isFalse();
		ConversationRuntime two = ConversationRuntime.start(defaultScenario, 1);
		two.addLearnerTurn("Eins");
		two.applyTurnResult("Antwort", null);
		two.addLearnerTurn("Zwei");
		two.applyTurnResult("Antwort", null);
		assertThat(two.endByLearner()).isTrue();
		assertThat(two.getPhase()).isEqualTo(CommTrainerPhase.EVALUATING);
		assertThat(CommTrainerRunController.isResumeQuestion(two.snapshot())).isFalse();
	}

	@Test
	public void isScenarioChanged() {
		CommTrainerScenario email = CommTrainerTestScenarios.email();
		assertThat(CommTrainerRunController.isScenarioChanged(defaultScenario, defaultScenario)).isFalse();
		assertThat(CommTrainerRunController.isScenarioChanged(defaultScenario, email)).isTrue();
		assertThat(CommTrainerRunController.isScenarioChanged(null, email)).isFalse();
		// a stored scenario keeps the id of its template: the content counts
		assertThat(CommTrainerRunController.isScenarioChanged(defaultScenario, withTitle(defaultScenario, "Neu"))).isTrue();
		assertThat(CommTrainerRunController.isScenarioChanged(defaultScenario, CommTrainerTestScenarios.activeListening())).isFalse();
	}

	/**
	 * A new start plays the scenario stored in the course element.
	 */
	@Test
	public void scenarioToPlay_storedScenario() {
		CommTrainerScenario stored = withTitle(defaultScenario, "Eigenes Szenario");
		assertThat(CommTrainerRunController.scenarioToPlay(null, stored(stored))).isEqualTo(stored);
	}

	/**
	 * The Author saves a changed scenario after the start: the running
	 * conversation keeps the scenario it started with, for the turns and for
	 * the evaluation.
	 */
	@Test
	public void scenarioToPlay_runningConversationKeepsTheStoredScenarioItStartedWith() {
		ModuleConfiguration config = new ModuleConfiguration();
		CommTrainerScenario first = withTitle(defaultScenario, "Erste Fassung");
		ScenarioResolver.store(config, first);
		ConversationRuntime running = ConversationRuntime.start(
				CommTrainerRunController.scenarioToPlay(null, config), 1);

		ScenarioResolver.store(config, withTitle(defaultScenario, "Zweite Fassung"));
		assertThat(running.getScenario()).isEqualTo(first);
		assertThat(CommTrainerRunController.scenarioToPlay(running, config)).isEqualTo(first);
		assertThat(CommTrainerRunController.scenarioToPlay(null, config).title())
			.isEqualTo("Zweite Fassung");
	}

	private static CommTrainerScenario withTitle(CommTrainerScenario s, String title) {
		return new CommTrainerScenario(s.modelKey(), s.language(), title, s.communicationModel(), s.setting(),
				s.learnerBriefing(), s.conversationGoal(), s.successConditions(), s.simulatedPerson(),
				s.facilitatorBriefing(), s.frame(), s.criteria(), s.medium(), s.email());
	}

	/**
	 * The reply dialog quotes the newest e-mail of the Simulated person with
	 * a body; without one the Learner writes a new e-mail.
	 */
	@Test
	public void lastReceivedEmail_newestPersonTurnWithText() {
		List<CommTrainerTurn> turns = List.of(
				new CommTrainerTurn(1, CommTrainerSpeaker.SIMULATED_PERSON, "Erste", null, "Anfrage"),
				new CommTrainerTurn(2, CommTrainerSpeaker.LEARNER, "Antwort", null, "Re: Anfrage"),
				new CommTrainerTurn(3, CommTrainerSpeaker.SIMULATED_PERSON, "Zweite", null, "Re: Re: Anfrage"),
				new CommTrainerTurn(3, CommTrainerSpeaker.FACILITATOR, "Hinweis", CommTrainerTurn.CATEGORY_HINT));
		assertThat(CommTrainerRunController.lastReceivedEmail(turns).number()).isEqualTo(3);
		assertThat(CommTrainerRunController.lastReceivedEmail(List.of(
				new CommTrainerTurn(1, CommTrainerSpeaker.SIMULATED_PERSON, " ", null, "Anfrage")))).isNull();
		assertThat(CommTrainerRunController.lastReceivedEmail(List.of())).isNull();
	}

	@Test
	public void nameWithAddress() {
		assertThat(CommTrainerRunController.nameWithAddress("Kim Muster", "kim.muster@example.ch"))
			.isEqualTo("Kim Muster <kim.muster@example.ch>");
		assertThat(CommTrainerRunController.nameWithAddress(" Kim Muster ", "")).isEqualTo("Kim Muster");
		assertThat(CommTrainerRunController.nameWithAddress("", "kim.muster@example.ch")).isEqualTo("kim.muster@example.ch");
		assertThat(CommTrainerRunController.nameWithAddress(null, null)).isEmpty();
	}

	private static ModuleConfiguration stored(CommTrainerScenario scenario) {
		ModuleConfiguration config = new ModuleConfiguration();
		ScenarioResolver.store(config, scenario);
		return config;
	}

	private CommTrainerScenario otherScenario() {
		CommTrainerScenario s = defaultScenario;
		return new CommTrainerScenario("other.model", s.language(), "Other title",
				s.communicationModel(), s.setting(), s.learnerBriefing(), s.conversationGoal(), s.successConditions(),
				s.simulatedPerson(), s.facilitatorBriefing(), s.frame(), s.criteria(), s.medium(), s.email());
	}

	/**
	 * Review section 5 (T19): guests never see the element; without the AI
	 * feature the view shows the disabled text.
	 */
	@Test
	public void entryBlockKey_guestsAndFeatureOff() {
		assertThat(CommTrainerRunController.entryBlockKey(Roles.guestRoles(), true)).isEqualTo("error.guest");
		assertThat(CommTrainerRunController.entryBlockKey(null, true)).isEqualTo("error.guest");
		assertThat(CommTrainerRunController.entryBlockKey(Roles.userRoles(), false)).isEqualTo("error.ai.disabled");
		assertThat(CommTrainerRunController.entryBlockKey(Roles.userRoles(), true)).isNull();
	}

	/**
	 * WP5, architecture review T20: in a read-only course no action starts a
	 * model call (start, turn, retry, end with evaluation, evaluation retry,
	 * voice upload and reply audio all use this check).
	 */
	@Test
	public void readOnlyCourseBlocksStartAndTurn() {
		assertThat(CommTrainerRunController.actionRefusalKey(true, true, true)).isEqualTo("error.course.readonly");
		assertThat(CommTrainerRunController.actionRefusalKey(true, false, true)).isEqualTo("error.course.readonly");
		assertThat(CommTrainerRunController.actionRefusalKey(false, false, true)).isEqualTo("error.ai.disabled");
		assertThat(CommTrainerRunController.actionRefusalKey(false, true, true)).isNull();
	}

	/**
	 * No model call without the consent of the person to the AI: every
	 * action of the run view checks it after the read-only course and the
	 * switched off feature.
	 */
	@Test
	public void actionRefusalKey_withoutConsent() {
		assertThat(CommTrainerRunController.actionRefusalKey(false, true, false)).isEqualTo("ai.consent.required");
		assertThat(CommTrainerRunController.actionRefusalKey(true, true, false)).isEqualTo("error.course.readonly");
		assertThat(CommTrainerRunController.actionRefusalKey(false, false, false)).isEqualTo("error.ai.disabled");
	}

	/**
	 * The consent of the AI settings (OO-9784), decided as the quiz decides
	 * the AI correction: "On" (always) needs no dialog, no stored choice
	 * asks, "Off" (never) refuses. The answer of the dialog belongs to the
	 * view: "Allow once" grants, "Not now" and the closed dialog refuse. No
	 * entry of the user session takes part.
	 */
	@Test
	public void aiConsent_alwaysAskNeverDeclined() {
		// always
		assertThat(CommTrainerRunController.aiConsent(AiUserPreference.ON, null)).isEqualTo(AiConsent.GRANTED);
		// ask: also on a new visit of the course element, a new view has no answer
		assertThat(CommTrainerRunController.aiConsent(AiUserPreference.DEFAULT, null)).isEqualTo(AiConsent.ASK);
		assertThat(CommTrainerRunController.aiConsent(null, null)).isEqualTo(AiConsent.ASK);
		// only this time
		assertThat(CommTrainerRunController.aiConsent(AiUserPreference.DEFAULT, Boolean.TRUE)).isEqualTo(AiConsent.GRANTED);
		// declined in the dialog
		assertThat(CommTrainerRunController.aiConsent(AiUserPreference.DEFAULT, Boolean.FALSE)).isEqualTo(AiConsent.REFUSED);
		// never
		assertThat(CommTrainerRunController.aiConsent(AiUserPreference.OFF, null)).isEqualTo(AiConsent.REFUSED);
	}

	/**
	 * "Off" is final for the view: the decision is REFUSED, never ASK, so
	 * the dialog never opens and no "Allow once" can follow. Only "Off" adds
	 * the sentence on the AI settings to the box, "Not now" does not.
	 */
	@Test
	public void aiConsent_offNotOverridable() {
		assertThat(CommTrainerRunController.aiConsent(AiUserPreference.OFF, null)).isNotEqualTo(AiConsent.ASK);
		assertThat(CommTrainerRunController.isAiConsentOff(AiUserPreference.OFF, null)).isTrue();
		assertThat(CommTrainerRunController.isAiConsentOff(AiUserPreference.DEFAULT, Boolean.FALSE)).isFalse();
		assertThat(CommTrainerRunController.isAiConsentOff(AiUserPreference.DEFAULT, null)).isFalse();
		assertThat(CommTrainerRunController.isAiConsentOff(AiUserPreference.ON, null)).isFalse();
	}

	/**
	 * Architecture review M6: with a connected WebSocket the push shows the
	 * result and the poll is a safety net; without it the poll runs every
	 * 1.5 s. Browser check 1.12.2026 (replies after 10 to 15 s): the safety
	 * net must differ from the default poll period of the window (5000 ms,
	 * <code>AjaxController</code>). Only a change of the period restarts the
	 * poller of the browser; without a restart its period grows by 0.5 % per
	 * tick since the page was loaded.
	 */
	/**
	 * The audio choice of the user session is untrusted data of the session
	 * map: only Boolean.FALSE switches the default off, anything else keeps
	 * audio on.
	 */
	@Test
	public void audioDefault_onUnlessFalse() {
		assertThat(CommTrainerRunController.audioDefault(null)).isTrue();
		assertThat(CommTrainerRunController.audioDefault(Boolean.TRUE)).isTrue();
		assertThat(CommTrainerRunController.audioDefault(Boolean.FALSE)).isFalse();
		assertThat(CommTrainerRunController.audioDefault("false")).isTrue();
		assertThat(CommTrainerRunController.audioDefault(Integer.valueOf(0))).isTrue();
	}

	/**
	 * Each refusal of the conversation has its status and message for the
	 * voice mapper; audio off is a conflict with its own message.
	 */
	@Test
	public void uploadRefusal_perCheck() {
		assertThat(CommTrainerRunController.uploadRefusal(VoiceCheck.ACCEPTED)).isNull();
		assertThat(CommTrainerRunController.uploadRefusal(VoiceCheck.AUDIO_OFF))
			.isEqualTo(UploadResult.error(409, CommTrainerRunController.ERROR_AUDIO_OFF));
		assertThat(CommTrainerRunController.uploadRefusal(VoiceCheck.TOO_SOON).status()).isEqualTo(429);
		assertThat(CommTrainerRunController.uploadRefusal(VoiceCheck.BUDGET_EXHAUSTED).status()).isEqualTo(429);
		assertThat(CommTrainerRunController.uploadRefusal(VoiceCheck.WRONG_PHASE))
			.isEqualTo(UploadResult.error(409, "voice.error.busy"));
	}

	@Test
	public void pollIntervalWithWebSocket() {
		assertThat(CommTrainerRunController.pollInterval(true)).isNotEqualTo(5000).isLessThanOrEqualTo(2000);
		assertThat(CommTrainerRunController.pollInterval(false)).isEqualTo(1500);
	}

	/**
	 * A criterion name with markup reaches the radar chart as text: the
	 * renderer of the chart decodes the escaped label and escapes it as a
	 * JavaScript string, thus the label cannot end the script block or the
	 * string; the chart script sets it with <code>text()</code>, never as
	 * markup.
	 */
	@Test
	public void chartAxis_markupStaysText() {
		String payload = "</script><img src=x onerror=alert(1)>'\"";
		String axis = CommTrainerRunController.chartAxis(payload);
		assertThat(axis).doesNotContain("<");
		String rendered = StringHelper.escapeJavaScript(FilterFactory.getHtmlTagAndDescapingFilter().filter(axis));
		// no end of the script block, no quote without a backslash
		assertThat(rendered).doesNotContain("</").doesNotContainPattern("(?<!\\\\)['\"]");
	}
	/**
	 * The early synthesis takes the newest reply only while no Learner turn
	 * follows it: a Learner who waits for the next reply gets no synthesis of
	 * the older one.
	 */
	@Test
	public void newestReply() {
		CommTrainerTurn opening = new CommTrainerTurn(1, CommTrainerSpeaker.SIMULATED_PERSON, "Opening", null);
		CommTrainerTurn learner = new CommTrainerTurn(2, CommTrainerSpeaker.LEARNER, "Text", null);
		CommTrainerTurn reply = new CommTrainerTurn(3, CommTrainerSpeaker.SIMULATED_PERSON, "Reply", null);
		CommTrainerTurn hint = new CommTrainerTurn(3, CommTrainerSpeaker.FACILITATOR, "Hint",
				CommTrainerTurn.CATEGORY_HINT);

		assertThat(CommTrainerRunController.newestReply(List.of(opening, learner, reply, hint))).isSameAs(reply);
		assertThat(CommTrainerRunController.newestReply(List.of(opening, learner))).isNull();
		assertThat(CommTrainerRunController.newestReply(List.of(opening))).isSameAs(opening);
		assertThat(CommTrainerRunController.newestReply(List.of(opening, learner,
				new CommTrainerTurn(3, CommTrainerSpeaker.SIMULATED_PERSON, " ", null)))).isNull();
		assertThat(CommTrainerRunController.newestReply(List.of())).isNull();
	}

	/**
	 * The name of the downloads: title of the course element, name of the
	 * user, time stamp, letters, digits and underscores only.
	 */
	@Test
	public void downloadName() {
		java.util.Date date = java.util.Date.from(java.time.LocalDateTime.of(2026, 12, 1, 14, 5, 9)
				.atZone(java.time.ZoneId.systemDefault()).toInstant());

		String name = CommTrainerRunController.downloadName("Gespr\u00E4ch \u00FCben", "Lang", "J\u00FCrg M\u00FCller / ../x", date);

		assertThat(name).isEqualTo("Gespraech_ueben_Juerg_Mueller____x_20261201T140509_000");
		assertThat(name).matches("[A-Za-z0-9_]+");
		assertThat(CommTrainerRunController.downloadName(" ", "Langer Titel", null, date))
			.isEqualTo("Langer_Titel_20261201T140509_000");
	}
	/**
	 * The end waits for the audio of the last reply only in the view that saw
	 * the turn running, only after a turn that ended the conversation with a
	 * visible reply (goal, last turn) and only with audio on. Never after an
	 * abort (hidden reply), an end by the Learner or a late goal (no new
	 * reply), and never in a new view of the ended conversation.
	 */
	@Test
	public void isEndHoldStart() {
		List<CommTrainerTurn> withReply = List.of(person(1, "Opening"), learner(2, "Text"), person(3, "Reply"),
				new CommTrainerTurn(3, CommTrainerSpeaker.FACILITATOR, "", CommTrainerTurn.CATEGORY_GOAL));
		List<CommTrainerTurn> withoutReply = List.of(person(1, "Opening"), learner(2, "Text"),
				new CommTrainerTurn(2, CommTrainerSpeaker.FACILITATOR, "Abbruch", CommTrainerTurn.CATEGORY_ABORT));
		CommTrainerSession.Snapshot goal = ended(CommTrainerPhase.EVALUATING, CommTrainerEndReason.GOAL, withReply);
		CommTrainerSession.Snapshot lastTurn = ended(CommTrainerPhase.DONE, CommTrainerEndReason.MAX_TURNS, withReply);

		assertThat(CommTrainerRunController.isEndHoldStart(CommTrainerPhase.WAITING, goal, true)).isTrue();
		assertThat(CommTrainerRunController.isEndHoldStart(CommTrainerPhase.WAITING, lastTurn, true)).isTrue();
		// audio off, a new view, a reload of another controller
		assertThat(CommTrainerRunController.isEndHoldStart(CommTrainerPhase.WAITING, goal, false)).isFalse();
		assertThat(CommTrainerRunController.isEndHoldStart(null, goal, true)).isFalse();
		assertThat(CommTrainerRunController.isEndHoldStart(CommTrainerPhase.EVALUATING, goal, true)).isFalse();
		// an abort hides the reply, the Learner ends without a new reply, a late goal has no reply
		assertThat(CommTrainerRunController.isEndHoldStart(CommTrainerPhase.WAITING,
				ended(CommTrainerPhase.DONE, CommTrainerEndReason.ABORT, withoutReply), true)).isFalse();
		assertThat(CommTrainerRunController.isEndHoldStart(CommTrainerPhase.CONVERSATION,
				ended(CommTrainerPhase.EVALUATING, CommTrainerEndReason.LEARNER, withReply), true)).isFalse();
		assertThat(CommTrainerRunController.isEndHoldStart(CommTrainerPhase.WAITING,
				ended(CommTrainerPhase.EVALUATING, CommTrainerEndReason.GOAL, List.of(person(1, "Opening"),
						learner(2, "Text"), new CommTrainerTurn(2, CommTrainerSpeaker.FACILITATOR, "",
								CommTrainerTurn.CATEGORY_GOAL))), true)).isFalse();
		// still running
		assertThat(CommTrainerRunController.isEndHoldStart(CommTrainerPhase.WAITING,
				new CommTrainerSession.Snapshot(CommTrainerPhase.CONVERSATION, null, 1, withReply, 1, 6, null, null, false),
				true)).isFalse();
		assertThat(CommTrainerRunController.END_HOLD_MAX_MS).isEqualTo(60000L);
	}

	/**
	 * An abort of the Facilitator hides the reply of the judged turn: it never
	 * becomes a turn, thus the early synthesis finds no reply, the voice
	 * mapper has no text for it, the audio store keeps no part of it and the
	 * playlist has none. After the abort no reply audio is served at all.
	 */
	@Test
	public void abort_hiddenReplyIsNeverSynthesisedServedOrStored() {
		ConversationRuntime s = ConversationRuntime.start(defaultScenario, 1, 15, 3);
		assertThat(s.addSpokenLearnerTurn("Sie sind unf\u00E4hig.", false)).isTrue();

		s.applyTurnResult("Versteckte Antwort", abort());

		assertHidden(s, "Versteckte Antwort", 3);
		// the reply of the opening is no reply to speak after the abort
		assertThat(CommTrainerRunController.newestReply(s.getTurns())).isNull();
	}

	/**
	 * The late verdict: the monitor of the previous turn took longer than the
	 * grace period (9.7 s in the browser check of 1.12.2026), the reply of
	 * that turn was shown with the fallback verdict. The late abort ends the
	 * conversation before the reply of the next turn: that reply is hidden,
	 * never synthesised, served or stored. The shown reply stays a turn, but
	 * no audio is served after the abort.
	 */
	@Test
	public void lateAbort_hiddenReplyIsNeverSynthesisedServedOrStored() {
		ConversationRuntime s = ConversationRuntime.start(defaultScenario, 1, 15, 3);
		assertThat(s.addSpokenLearnerTurn("Erste Frage", false)).isTrue();
		CompletableFuture<FacilitatorVerdict> late =
				new CompletableFuture<>();
		s.applyTurnResult("Sichtbare Antwort", FacilitatorVerdict.fallback(), late);
		assertThat(CommTrainerRunController.isVisibleReply(s.getTurns(), 3)).isTrue();
		assertThat(CommTrainerRunController.isReplyAudioAllowed(s.snapshot())).isTrue();

		late.complete(abort());
		assertThat(s.addSpokenLearnerTurn("Zweite Frage", false)).isTrue();
		// as the turn runner: the reply of the second turn has arrived, the late abort first
		assertThat(s.applyLateEndVerdict()).isTrue();
		assertThat(s.applyTurnResult("Versteckte Antwort", FacilitatorVerdict.fallback())).isFalse();

		assertHidden(s, "Versteckte Antwort", 5);
		assertThat(s.getTurns()).extracting(CommTrainerTurn::text).contains("Sichtbare Antwort");
		assertThat(CommTrainerRunController.newestReply(s.getTurns())).isNull();
	}

	private static void assertHidden(ConversationRuntime s, String hiddenText, int hiddenNumber) {
		List<CommTrainerTurn> turns = s.getTurns();
		assertThat(turns).extracting(CommTrainerTurn::text).doesNotContain(hiddenText);
		assertThat(CommTrainerRunController.isVisibleReply(turns, hiddenNumber)).isFalse();
		assertThat(CommTrainerVoiceState.currentReplyText(s.getId(), turns, s.getId(), hiddenNumber)).isNull();
		assertThat(CommTrainerRunController.isReplyAudioAllowed(s.snapshot())).isFalse();
		// a part with the number of the hidden reply would not be in the playlist of the replay
		ConversationAudioPlaylist playlist =
				ConversationAudioPlaylist.of(List.of(
						new AudioPart(hiddenNumber,
								CommTrainerSpeaker.SIMULATED_PERSON, "audio/mpeg", 10)), turns);
		assertThat(playlist.indexOf(hiddenNumber)).isNegative();
		assertThat(s.getAudio().parts()).extracting(AudioPart::turnNumber)
			.doesNotContain(Integer.valueOf(hiddenNumber));
	}

	@Test
	public void isVisibleReply() {
		List<CommTrainerTurn> turns = List.of(person(1, "Opening"), learner(2, "Text"), person(3, " "));
		assertThat(CommTrainerRunController.isVisibleReply(turns, 1)).isTrue();
		assertThat(CommTrainerRunController.isVisibleReply(turns, 2)).isFalse();
		assertThat(CommTrainerRunController.isVisibleReply(turns, 3)).isFalse();
		assertThat(CommTrainerRunController.isVisibleReply(turns, 4)).isFalse();
		assertThat(CommTrainerRunController.isReplyAudioAllowed(null)).isFalse();
	}

	private static FacilitatorVerdict abort() {
		return new FacilitatorVerdict(
				Verdict.ABORT,
				Reason.ABORT_CRITERION, "", "Beleidigung.", "");
	}

	private static CommTrainerSession.Snapshot ended(CommTrainerPhase phase, CommTrainerEndReason reason,
			List<CommTrainerTurn> turns) {
		return new CommTrainerSession.Snapshot(phase, reason, 1, turns, 3, 6, null, null, false);
	}

	private static CommTrainerTurn person(int number, String text) {
		return new CommTrainerTurn(number, CommTrainerSpeaker.SIMULATED_PERSON, text, null);
	}

	private static CommTrainerTurn learner(int number, String text) {
		return new CommTrainerTurn(number, CommTrainerSpeaker.LEARNER, text, null);
	}

	/**
	 * Every change of the view into the end view moves the focus to the
	 * heading of the evaluation: the end by the Learner, an abort, a goal, the
	 * last turn and the end of the wait for the last reply. Not the first view
	 * of an ended conversation and not a redraw of the end view.
	 */
	@Test
	public void isEndViewChange() {
		assertThat(CommTrainerRunController.isEndViewChange(true, false, true)).isTrue();
		assertThat(CommTrainerRunController.isEndViewChange(false, false, true)).isFalse();
		assertThat(CommTrainerRunController.isEndViewChange(true, true, true)).isFalse();
		assertThat(CommTrainerRunController.isEndViewChange(true, false, false)).isFalse();
	}

	/**
	 * The input mode and the switch "Audio" do not mark the form as unsaved
	 * while the text field is empty; a typed text that is not sent keeps the
	 * mark and the warning on leaving the page.
	 */
	@Test
	public void isWithoutUnsavedText() {
		assertThat(CommTrainerRunController.isWithoutUnsavedText(true, "")).isTrue();
		assertThat(CommTrainerRunController.isWithoutUnsavedText(true, " \n ")).isTrue();
		assertThat(CommTrainerRunController.isWithoutUnsavedText(true, null)).isTrue();
		assertThat(CommTrainerRunController.isWithoutUnsavedText(true, "Getippt")).isFalse();
		assertThat(CommTrainerRunController.isWithoutUnsavedText(false, "")).isFalse();
	}

	/**
	 * The slider starts at the level of the scenario; a scenario without
	 * level starts at the default of the Facilitator policy.
	 */
	@Test
	public void startLevel_ofTheScenario() {
		CommTrainerScenario scenario = CommTrainerTestScenarios.activeListening();
		assertThat(CommTrainerRunController.startLevel(scenario)).isEqualTo(FacilitatorPolicy.DEFAULT_LEVEL);
		assertThat(CommTrainerRunController.startLevel(null)).isEqualTo(FacilitatorPolicy.DEFAULT_LEVEL);
		for (int level = FacilitatorPolicy.MIN_LEVEL; level <= FacilitatorPolicy.MAX_LEVEL; level++) {
			assertThat(CommTrainerRunController.startLevel(CommTrainerScenarioViewTest.withInterventionLevel(scenario, level)))
				.isEqualTo(level);
		}
	}

	/**
	 * A finished conversation is an attempt of a participant only: not in the
	 * preview of the coach view or of the course, not for a guest and not in
	 * a read-only course.
	 */
	@Test
	public void countsAttempts_participantOutsideOfThePreviews() {
		assertThat(CommTrainerRunController.countsAttempts(false, true, false, false, false)).isTrue();
		assertThat(CommTrainerRunController.countsAttempts(true, true, false, false, false)).isFalse();
		assertThat(CommTrainerRunController.countsAttempts(false, false, false, false, false)).isFalse();
		assertThat(CommTrainerRunController.countsAttempts(false, true, true, false, false)).isFalse();
		assertThat(CommTrainerRunController.countsAttempts(false, true, false, true, false)).isFalse();
		assertThat(CommTrainerRunController.countsAttempts(false, true, false, false, true)).isFalse();
	}
}
