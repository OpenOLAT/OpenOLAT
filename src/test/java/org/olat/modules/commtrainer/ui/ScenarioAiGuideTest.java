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
package org.olat.modules.commtrainer.ui;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.Test;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp.FileInput;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp.QuestionAnswer;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.ui.ScenarioAiGuide.Input;
import org.olat.modules.commtrainer.ui.ScenarioAiGuide.Move;
import org.olat.modules.commtrainer.ui.ScenarioAiGuide.Step;

/**
 * The adaptive guide of the AI help without GUI: the growing list, the
 * proposals, the answers, the change of an earlier answer with the
 * discarded later questions, the changed input and the hard cap.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ScenarioAiGuideTest {

	private static final Input INPUT = new Input("ActiveListening", null, "de", CommTrainerMedium.CHAT, "Am Schalter.");

	/**
	 * The path of the least effort: read, "Use the proposal", repeat until
	 * the AI is done. Each question is appended to the list.
	 */
	@Test
	public void useTheProposals_untilDone() {
		ScenarioAiGuide guide = new ScenarioAiGuide();
		assertThat(guide.step()).isEqualTo(Step.INPUT);
		assertThat(guide.start(INPUT)).isTrue();
		assertThat(guide.step()).isEqualTo(Step.INPUT);

		guide.addQuestion("Wer?", "Frau Huber.");
		assertThat(guide.step()).isEqualTo(Step.QUESTIONS);
		assertThat(guide.index()).isZero();
		assertThat(guide.isChanging()).isFalse();
		assertThat(guide.text()).isEmpty();
		assertThat(guide.answer(guide.proposal())).isEqualTo(Move.ASK_NEXT);
		assertThat(guide.isOpen()).isFalse();
		assertThat(guide.needsNext()).isTrue();
		assertThat(guide.pairs()).containsExactly(new QuestionAnswer("Wer?", "Frau Huber."));

		guide.addQuestion("Wo?", "Am Schalter.");
		assertThat(guide.index()).isEqualTo(1);
		assertThat(guide.rows()).containsExactly(new QuestionAnswer("Wer?", "Frau Huber."),
				new QuestionAnswer("Wo?", null));
		assertThat(guide.answer(guide.proposal())).isEqualTo(Move.ASK_NEXT);
		guide.finish();
		assertThat(guide.isComplete()).isTrue();
		assertThat(guide.isSufficient()).isFalse();
		assertThat(guide.isCapReached()).isFalse();
		assertThat(guide.pairs()).containsExactly(new QuestionAnswer("Wer?", "Frau Huber."),
				new QuestionAnswer("Wo?", "Am Schalter."));
	}

	/**
	 * The AI has no question: complete at once, with the message that the
	 * description is sufficient.
	 */
	@Test
	public void doneAtOnce() {
		ScenarioAiGuide guide = new ScenarioAiGuide();
		guide.start(INPUT);
		guide.finish();
		assertThat(guide.isComplete()).isTrue();
		assertThat(guide.isSufficient()).isTrue();
		assertThat(guide.pairs()).isEmpty();

		// back to the input and on with the same input: no new call
		guide.toInput();
		assertThat(guide.step()).isEqualTo(Step.INPUT);
		assertThat(guide.isComplete()).isFalse();
		assertThat(guide.start(INPUT)).isFalse();
		assertThat(guide.isComplete()).isTrue();
	}

	/**
	 * An own answer, another proposal; "Create now" leaves the open
	 * question to the AI.
	 */
	@Test
	public void ownAnswer_anotherProposal_createNow() {
		ScenarioAiGuide guide = new ScenarioAiGuide();
		guide.start(INPUT);
		guide.addQuestion("Wer?", "Frau Huber.");
		guide.setProposal("Herr Keller.");
		assertThat(guide.proposal()).isEqualTo("Herr Keller.");
		assertThat(guide.answer("  Nein, ein Kind von 12 Jahren. ")).isEqualTo(Move.ASK_NEXT);
		guide.addQuestion("Wo?", "Am Schalter.");
		guide.createNow();
		assertThat(guide.isComplete()).isTrue();

		assertThat(guide.pairs()).containsExactly(new QuestionAnswer("Wer?", "Nein, ein Kind von 12 Jahren."),
				new QuestionAnswer("Wo?", ""));
		assertThat(guide.pairs().get(1).isAnswered()).isFalse();
	}

	/**
	 * "Change" of an earlier answer with an open new question: the later
	 * questions stay until a changed answer is taken; the same answer or
	 * "Cancel the change" go back to the open new question with the kept
	 * text of the Author.
	 */
	@Test
	public void change_unchangedAnswerKeepsTheLaterQuestions() {
		ScenarioAiGuide guide = guideWithThreeAnswers();
		guide.addQuestion("Wann?", "Am Montag.");
		guide.keepDraft("Am Dienst");
		assertThat(guide.change(3)).isFalse();
		assertThat(guide.change(1)).isTrue();
		assertThat(guide.isChanging()).isTrue();
		assertThat(guide.laterCount()).isEqualTo(2);
		assertThat(guide.text()).isEqualTo("Wo: am Schalter.");
		assertThat(guide.earlierPairs()).containsExactly(new QuestionAnswer("Wer?", "Wer: Frau Huber."));

		assertThat(guide.answer("Wo: am Schalter.")).isEqualTo(Move.SHOW_OPEN);
		assertThat(guide.index()).isEqualTo(3);
		assertThat(guide.question()).isEqualTo("Wann?");
		assertThat(guide.text()).isEqualTo("Am Dienst");
		assertThat(guide.count()).isEqualTo(4);

		guide.change(0);
		guide.cancelChange();
		assertThat(guide.index()).isEqualTo(3);
		assertThat(guide.isChanging()).isFalse();
	}

	/**
	 * A changed earlier answer discards the later questions: the AI decides
	 * again from this answer.
	 */
	@Test
	public void changedEarlierAnswer_discardsTheLaterQuestions() {
		ScenarioAiGuide guide = guideWithThreeAnswers();
		guide.change(0);
		assertThat(guide.laterCount()).isEqualTo(2);

		assertThat(guide.answer("Wer: nein, Herr Keller.")).isEqualTo(Move.ASK_NEXT);
		assertThat(guide.count()).isEqualTo(1);
		assertThat(guide.pairs()).containsExactly(new QuestionAnswer("Wer?", "Wer: nein, Herr Keller."));
		guide.addQuestion("Warum?", "Er hat Angst.");
		assertThat(guide.index()).isEqualTo(1);
	}

	/**
	 * A change after the AI was done: the guide is not complete while the
	 * change is open; an unchanged answer completes it again, a changed one
	 * asks the AI.
	 */
	@Test
	public void changeAfterDone() {
		ScenarioAiGuide guide = guideWithThreeAnswers();
		guide.finish();
		guide.change(2);
		assertThat(guide.isComplete()).isFalse();
		assertThat(guide.laterCount()).isZero();
		assertThat(guide.answer(guide.text())).isEqualTo(Move.COMPLETE);
		assertThat(guide.isComplete()).isTrue();

		guide.change(2);
		assertThat(guide.answer("Wie: laut.")).isEqualTo(Move.ASK_NEXT);
		assertThat(guide.isComplete()).isFalse();
		assertThat(guide.needsNext()).isTrue();
	}

	/**
	 * After {@link ScenarioAiHelp#MAX_QUESTIONS} answers the guide is
	 * complete, without a further call.
	 */
	@Test
	public void hardCap() {
		ScenarioAiGuide guide = new ScenarioAiGuide();
		guide.start(INPUT);
		for (int i = 1; i < ScenarioAiHelp.MAX_QUESTIONS; i++) {
			guide.addQuestion("Frage " + i, "Vorschlag " + i);
			assertThat(guide.answer(guide.proposal())).isEqualTo(Move.ASK_NEXT);
		}
		guide.addQuestion("Frage 8", "Vorschlag 8");
		assertThat(guide.answer(guide.proposal())).isEqualTo(Move.COMPLETE);
		assertThat(guide.isComplete()).isTrue();
		assertThat(guide.isCapReached()).isTrue();
		assertThat(guide.pairs()).hasSize(ScenarioAiHelp.MAX_QUESTIONS);
	}

	/**
	 * "Back to the description": the same input goes on with the
	 * questions, a changed input discards them.
	 */
	@Test
	public void changedInput_discardsTheQuestions() {
		ScenarioAiGuide guide = guideWithThreeAnswers();
		guide.toInput();
		assertThat(guide.step()).isEqualTo(Step.INPUT);
		assertThat(guide.hasQuestions()).isTrue();

		assertThat(guide.start(INPUT)).isFalse();
		assertThat(guide.step()).isEqualTo(Step.QUESTIONS);
		assertThat(guide.needsNext()).isTrue();
		assertThat(guide.count()).isEqualTo(3);

		guide.toInput();
		Input changed = new Input("ActiveListening", null, "de", CommTrainerMedium.EMAIL, "Am Schalter.");
		assertThat(guide.start(changed)).isTrue();
		assertThat(guide.hasQuestions()).isFalse();
		assertThat(guide.pairs()).isEmpty();
		assertThat(guide.input()).isEqualTo(changed);
	}

	/**
	 * An imported file: the guide starts at its list, the AI decides the
	 * first step; the same file goes on with its questions, a reset forgets
	 * them.
	 */
	@Test
	public void fileInput_startsAtTheList() {
		Input input = new Input("ActiveListening", null, "de", CommTrainerMedium.CHAT, "", FileInput.ofText("Notizen"));
		ScenarioAiGuide guide = new ScenarioAiGuide();
		assertThat(guide.start(input)).isTrue();
		guide.toQuestions();
		assertThat(guide.step()).isEqualTo(Step.QUESTIONS);
		assertThat(guide.needsNext()).isTrue();
		guide.addQuestion("Wer?", "Frau Huber.");
		guide.toInput();
		assertThat(guide.start(input)).isFalse();
		assertThat(guide.count()).isEqualTo(1);
		guide.reset();
		assertThat(guide.input()).isNull();
		assertThat(guide.hasQuestions()).isFalse();
	}

	/**
	 * @return A guide with three answered questions, the AI not yet done
	 */
	private static ScenarioAiGuide guideWithThreeAnswers() {
		ScenarioAiGuide guide = new ScenarioAiGuide();
		guide.start(INPUT);
		guide.addQuestion("Wer?", "Frau Huber.");
		guide.answer("Wer: Frau Huber.");
		guide.addQuestion("Wo?", "Am Schalter.");
		guide.answer("Wo: am Schalter.");
		guide.addQuestion("Wie?", "Ruhig.");
		guide.answer("Wie: ruhig.");
		return guide;
	}
}
