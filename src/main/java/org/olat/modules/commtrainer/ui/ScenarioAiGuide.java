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

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.olat.modules.commtrainer.manager.ScenarioAiHelp;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp.FileInput;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp.QuestionAnswer;
import org.olat.modules.commtrainer.model.CommTrainerMedium;

/**
 * The state of the adaptive guide of the AI help, without GUI: the input of
 * the Author, the questions of the AI with their proposals and the answers,
 * the open question and the step.
 * <p>
 * The AI asks one question at a time ({@link ScenarioAiHelp#next}); the
 * dialog lists all questions in their order. The open question is the new
 * last one, or an earlier one that the Author changes. A changed answer to
 * an earlier question discards the later questions, because they depended
 * on it, and the AI decides again. A changed input discards all questions.
 * The guide is complete when the AI has no further question, after
 * {@link ScenarioAiHelp#MAX_QUESTIONS} questions without a further call, or
 * when the Author creates now.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
final class ScenarioAiGuide {

	enum Step {
		/** The description, the model, the language and the medium */
		INPUT,
		/** The list of the questions with the open one */
		QUESTIONS
	}

	/** What the dialog does after an answer */
	enum Move {
		/** Ask the AI for the next step */
		ASK_NEXT,
		/** Show the open question, already asked */
		SHOW_OPEN,
		/** The guide is complete */
		COMPLETE
	}

	/**
	 * The input of the Author that the questions depend on.
	 *
	 * @param description The description of the Author, empty for a file
	 * @param file The imported file in place of the description,
	 *        <code>null</code> without
	 */
	record Input(String modelKey, String modelName, String language, CommTrainerMedium medium, String description,
			FileInput file) {

		Input(String modelKey, String modelName, String language, CommTrainerMedium medium, String description) {
			this(modelKey, modelName, language, medium, description, null);
		}
	}

	private static final class Item {

		private final String question;
		private String proposal;
		/** The confirmed answer, an empty text if the AI decides, <code>null</code> while open */
		private String answer;
		/** The text of the Author in the field of an open new question, kept while elsewhere */
		private String draft;

		Item(String question, String proposal) {
			this.question = question;
			this.proposal = proposal;
		}
	}

	private Step step = Step.INPUT;
	private Input input;
	private final List<Item> items = new ArrayList<>();
	/** The position of the open question, -1 without one */
	private int index = -1;
	/** true if the AI has no further question or the Author creates now */
	private boolean complete;

	Step step() {
		return step;
	}

	Input input() {
		return input;
	}

	/**
	 * @return true if the guide has questions for an input
	 */
	boolean hasQuestions() {
		return !items.isEmpty();
	}

	/**
	 * @return The number of the asked questions
	 */
	int count() {
		return items.size();
	}

	/**
	 * @return The position of the open question, from 0, -1 without one
	 */
	int index() {
		return index;
	}

	/**
	 * @return true if a question is open
	 */
	boolean isOpen() {
		return index >= 0;
	}

	/**
	 * @return true if the guide is complete: the dialog offers the creation
	 */
	boolean isComplete() {
		return step == Step.QUESTIONS && complete && index < 0;
	}

	/**
	 * @return true if the AI has no question for the description
	 */
	boolean isSufficient() {
		return complete && items.isEmpty();
	}

	/**
	 * @return true if all {@link ScenarioAiHelp#MAX_QUESTIONS} questions are
	 *         answered
	 */
	boolean isCapReached() {
		return items.size() >= ScenarioAiHelp.MAX_QUESTIONS;
	}

	/**
	 * @return true if the AI must decide the next step: no open question,
	 *         not complete
	 */
	boolean needsNext() {
		return step == Step.QUESTIONS && !complete && index < 0;
	}

	/**
	 * @return true if the Author changes an answered question
	 */
	boolean isChanging() {
		return index >= 0 && items.get(index).answer != null;
	}

	/**
	 * @return The number of the questions after the open one, which a
	 *         changed answer discards
	 */
	int laterCount() {
		return index < 0 ? 0 : items.size() - index - 1;
	}

	String question() {
		return current().question;
	}

	String proposal() {
		return current().proposal;
	}

	/**
	 * @return The text for the field of the open question: its confirmed
	 *         answer, or the kept text of the Author of a new question
	 */
	String text() {
		Item item = current();
		if (item.answer != null) {
			return item.answer;
		}
		return item.draft == null ? "" : item.draft;
	}

	/**
	 * Keeps the text of the Author in the field of an open new question
	 * before the dialog shows something else ("Change", "Back to the
	 * description").
	 *
	 * @param text The value of the field
	 */
	void keepDraft(String text) {
		if (index >= 0 && current().answer == null) {
			current().draft = text;
		}
	}

	/**
	 * @param position A position from 0
	 * @return true if the question at the position has an answer
	 */
	boolean isAnswered(int position) {
		return position >= 0 && position < items.size() && items.get(position).answer != null;
	}

	/**
	 * "Continue" in the step of the input.
	 *
	 * @param newInput The input of the Author
	 * @return true if the AI must decide the first step: the input is new
	 *         or changed, and all questions are discarded
	 */
	boolean start(Input newInput) {
		if (input != null && input.equals(newInput) && (!items.isEmpty() || complete)) {
			step = Step.QUESTIONS;
			return false;
		}
		input = newInput;
		items.clear();
		index = -1;
		complete = false;
		step = Step.INPUT;
		return true;
	}

	/**
	 * The result of the AI: the next question with its proposal, appended
	 * to the list.
	 */
	void addQuestion(String question, String proposal) {
		items.add(new Item(question, proposal));
		index = items.size() - 1;
		complete = false;
		step = Step.QUESTIONS;
	}

	/**
	 * The result of the AI: no further question.
	 */
	void finish() {
		complete = true;
		index = -1;
		step = Step.QUESTIONS;
	}

	/**
	 * @param proposal Another proposal of the AI for the open question
	 */
	void setProposal(String proposal) {
		current().proposal = proposal;
	}

	/**
	 * "Change" of an answered question: it becomes the open question. The
	 * later questions stay until the Author takes a changed answer.
	 *
	 * @return true if the question can be changed
	 */
	boolean change(int position) {
		if (!isAnswered(position)) {
			return false;
		}
		index = position;
		step = Step.QUESTIONS;
		return true;
	}

	/**
	 * "Cancel" of a change: back to the open new question, or to the list.
	 */
	void cancelChange() {
		if (!isChanging()) {
			return;
		}
		index = -1;
		Item last = items.get(items.size() - 1);
		if (last.answer == null) {
			index = items.size() - 1;
		}
	}

	/**
	 * "Use the proposal" or "Use my answer": confirms the answer to the open
	 * question. A changed answer discards the later questions.
	 *
	 * @param text The answer
	 * @return What the dialog does next
	 */
	Move answer(String text) {
		confirm(text);
		index = -1;
		if (!items.isEmpty() && items.get(items.size() - 1).answer == null) {
			// an unchanged earlier answer: the new question is open again
			index = items.size() - 1;
			return Move.SHOW_OPEN;
		}
		if (complete) {
			return Move.COMPLETE;
		}
		if (isCapReached()) {
			complete = true;
			return Move.COMPLETE;
		}
		return Move.ASK_NEXT;
	}

	/**
	 * "Create now": an open new question without an answer is left to the
	 * AI, a change in progress is cancelled; the AI decides the rest.
	 */
	void createNow() {
		cancelChange();
		if (index >= 0) {
			current().answer = "";
		}
		finish();
	}

	private void confirm(String text) {
		Item item = current();
		String answer = text == null ? "" : text.strip();
		if (!answer.equals(item.answer)) {
			item.answer = answer;
			// the later questions depended on the earlier answer
			items.subList(index + 1, items.size()).clear();
			complete = false;
		}
	}

	/**
	 * The list of the questions without a further step of the input: an
	 * imported file has no description to write. Before the first question
	 * the AI decides the next step ({@link #needsNext()}).
	 */
	void toQuestions() {
		step = Step.QUESTIONS;
	}

	/**
	 * Forgets the input and all questions: another way or another file.
	 */
	void reset() {
		step = Step.INPUT;
		input = null;
		items.clear();
		index = -1;
		complete = false;
	}

	/**
	 * Back to the input: "Back to the description", or another way.
	 */
	void toInput() {
		cancelChange();
		step = Step.INPUT;
	}

	/**
	 * @return The questions with their confirmed answers, in their order:
	 *         the input of the next step and of the creation
	 */
	List<QuestionAnswer> pairs() {
		return pairs(items.size());
	}

	/**
	 * @return The questions before the open one with their answers: the
	 *         input of another proposal
	 */
	List<QuestionAnswer> earlierPairs() {
		return pairs(Math.max(0, index));
	}

	/**
	 * @return All questions in their order, an open new question with a
	 *         <code>null</code> answer: the rows of the list
	 */
	List<QuestionAnswer> rows() {
		List<QuestionAnswer> rows = new ArrayList<>(items.size());
		for (Item item : items) {
			rows.add(new QuestionAnswer(item.question, item.answer));
		}
		return rows;
	}

	private List<QuestionAnswer> pairs(int end) {
		List<QuestionAnswer> pairs = new ArrayList<>(end);
		for (Item item : items.subList(0, Math.min(end, items.size()))) {
			if (item.answer != null) {
				pairs.add(new QuestionAnswer(item.question, item.answer));
			}
		}
		return pairs;
	}

	private Item current() {
		return Objects.requireNonNull(items.get(index));
	}
}
