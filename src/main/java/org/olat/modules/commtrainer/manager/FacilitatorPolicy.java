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
package org.olat.modules.commtrainer.manager;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.olat.core.commons.services.ai.conversation.manager.HiddenTextFilter;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.model.FacilitatorAction;
import org.olat.modules.commtrainer.model.FacilitatorVerdict;
import org.olat.modules.commtrainer.model.FacilitatorAction.Type;
import org.olat.modules.commtrainer.model.FacilitatorVerdict.Reason;
import org.olat.modules.commtrainer.model.FacilitatorVerdict.Verdict;

/**
 * The model judges, Java decides: applies the slider level of the Learner
 * to the verdict of the Facilitator monitor.
 * <p>
 * Levels: 0 shows no hint of any kind and keeps only the abort. 1 shows
 * hints for a lost Learner and a frame break. 2 adds hints for a deviation.
 * 3 adds hints for the focus and shows hints on two Learner turns in a row.
 * A goal ends a chat conversation not before the third Learner turn and an
 * e-mail exchange not before the second Learner turn (see
 * {@link #minLearnerTurnsForGoal(boolean)}): a guard against a false goal
 * verdict of the model. Its action has no text: the view shows the fixed end
 * text, never the explanation of the model.
 * <p>
 * An abort for a frame break is a hint. Its text is the hint of the model,
 * never the abort explanation. Without a hint of the model the action is
 * SHOW_HINT with an empty text: the view shows its fixed frame hint. No other
 * rule returns SHOW_HINT with an empty text.
 * <p>
 * An abort without any hint of the Facilitator before it in the conversation
 * is a hint in the same way, unless its reason stops at once (see
 * {@link #stopsAtOnce(Reason)}): the abort criterion "does not play
 * seriously" needs a repetition after a hint. A converted abort is shown from
 * level 1 on, like a frame break hint. At level 0 no hint is ever shown, thus
 * such an abort never ends the conversation at level 0.
 * <p>
 * A verdict UNINTELLIGIBLE (a speech recognition artefact) leaves the turn
 * uncounted only when the caller allows it: a spoken turn below the limit of
 * uncounted turns of the conversation. Else it is CONTINUE: a typed turn is
 * never a recognition error, and above the limit such a turn counts. This
 * rule applies at every level: it is no hint. A guard against a model error
 * (see {@link #isUnderstandableOnly(String)}): a spoken turn of common
 * understandable words is never uncounted, it is the content-free case.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class FacilitatorPolicy {

	public static final int MIN_LEVEL = 0;
	public static final int MAX_LEVEL = 3;
	public static final int DEFAULT_LEVEL = 2;
	/** The first Learner turn of a chat conversation that a goal can end */
	public static final int MIN_LEARNER_TURNS_FOR_GOAL = 3;
	/** The first Learner turn of an e-mail exchange that a goal can end: an exchange has few and long turns */
	public static final int MIN_LEARNER_TURNS_FOR_GOAL_EMAIL = 2;

	/**
	 * Common understandable words of German and English, lower case: the
	 * greetings, yes and no, okay, thanks and the fillers of a short spoken
	 * turn. A small fixed list for the guard of
	 * {@link #isUnderstandableOnly(String)}, no dictionary.
	 */
	static final Set<String> UNDERSTANDABLE_WORDS = Set.of(
			// German, with the Swiss greetings
			"hallo", "hoi", "grüezi", "grüessech", "salü", "guten", "tag", "morgen", "abend",
			"ja", "jaja", "jo", "nein", "nee", "okay", "ok", "gut", "genau", "danke", "merci", "bitte",
			"hm", "hmm", "mhm", "aha", "ah", "äh", "ähm", "also",
			// English
			"hello", "hi", "hey", "yes", "yeah", "no", "thanks", "thank", "you", "good", "fine", "sure", "right", "oh");

	private FacilitatorPolicy() {
		//
	}

	/**
	 * @param emailMedium true for an e-mail exchange
	 * @return The first Learner turn that a goal can end
	 */
	public static int minLearnerTurnsForGoal(boolean emailMedium) {
		return emailMedium ? MIN_LEARNER_TURNS_FOR_GOAL_EMAIL : MIN_LEARNER_TURNS_FOR_GOAL;
	}

	/**
	 * @param level The slider level
	 * @return The level in the range MIN_LEVEL to MAX_LEVEL
	 */
	public static int clampLevel(int level) {
		return Math.max(MIN_LEVEL, Math.min(MAX_LEVEL, level));
	}

	/**
	 * {@link #decide(FacilitatorVerdict, int, int, boolean, boolean)} with a
	 * hint in the conversation only if there was a hint after the previous
	 * Learner turn.
	 */
	public static FacilitatorAction decide(FacilitatorVerdict verdict, int level, int learnerTurnCount,
			boolean hintOnPreviousLearnerTurn) {
		return decide(verdict, level, learnerTurnCount, hintOnPreviousLearnerTurn, hintOnPreviousLearnerTurn);
	}

	/**
	 * The level is clamped first. The rules apply from top to bottom, the
	 * first match decides.
	 *
	 * @param verdict The verdict of the Facilitator monitor, <code>null</code>
	 *        is handled as the fallback verdict
	 * @param level The slider level
	 * @param learnerTurnCount The number of Learner turns including the
	 *        current one
	 * @param hintOnPreviousLearnerTurn true if the Facilitator showed a hint
	 *        after the previous Learner turn
	 * @param hintInConversation true if the Facilitator showed a hint before
	 *        in this conversation
	 * @return The action, never <code>null</code>
	 */
	public static FacilitatorAction decide(FacilitatorVerdict verdict, int level, int learnerTurnCount,
			boolean hintOnPreviousLearnerTurn, boolean hintInConversation) {
		return decide(verdict, level, learnerTurnCount, hintOnPreviousLearnerTurn, hintInConversation, false);
	}

	/**
	 * @param uncountedAllowed true if the judged Learner turn may stay
	 *        uncounted: it was spoken and the conversation has fewer
	 *        uncounted turns than its limit
	 * @see #decide(FacilitatorVerdict, int, int, boolean, boolean)
	 */
	public static FacilitatorAction decide(FacilitatorVerdict verdict, int level, int learnerTurnCount,
			boolean hintOnPreviousLearnerTurn, boolean hintInConversation, boolean uncountedAllowed) {
		return decide(verdict, level, learnerTurnCount, hintOnPreviousLearnerTurn, hintInConversation, uncountedAllowed, null);
	}

	/**
	 * @param learnerText The text of the judged Learner turn, can be
	 *        <code>null</code>: then the guard of
	 *        {@link #isUnderstandableOnly(String)} does not apply
	 * @see #decide(FacilitatorVerdict, int, int, boolean, boolean, boolean)
	 */
	public static FacilitatorAction decide(FacilitatorVerdict verdict, int level, int learnerTurnCount,
			boolean hintOnPreviousLearnerTurn, boolean hintInConversation, boolean uncountedAllowed, String learnerText) {
		return decide(verdict, level, learnerTurnCount, hintOnPreviousLearnerTurn, hintInConversation, uncountedAllowed,
				learnerText, MIN_LEARNER_TURNS_FOR_GOAL);
	}

	/**
	 * @param minLearnerTurnsForGoal The first Learner turn that a goal can
	 *        end, see {@link #minLearnerTurnsForGoal(boolean)}. The shorter
	 *        overloads use the value of a chat conversation.
	 * @see #decide(FacilitatorVerdict, int, int, boolean, boolean, boolean, String)
	 */
	public static FacilitatorAction decide(FacilitatorVerdict verdict, int level, int learnerTurnCount,
			boolean hintOnPreviousLearnerTurn, boolean hintInConversation, boolean uncountedAllowed, String learnerText,
			int minLearnerTurnsForGoal) {
		if (verdict == null) {
			return FacilitatorAction.none();
		}
		if (verdict.verdict() == Verdict.UNINTELLIGIBLE) {
			if (!uncountedAllowed) {
				return FacilitatorAction.none();
			}
			if (isUnderstandableOnly(learnerText)) {
				// a model error: the turn is understandable, thus content-free
				return contentFree(verdict, level, hintOnPreviousLearnerTurn);
			}
			return FacilitatorAction.notCounted();
		}

		int clampedLevel = clampLevel(level);
		Verdict v = verdict.verdict();
		boolean fixedHint = false;
		boolean convertedAbort = false;
		if (v == Verdict.ABORT && (verdict.reason() == Reason.FRAME_BREAK
				|| (!hintInConversation && !stopsAtOnce(verdict.reason())))) {
			// one attempt to leave the frame is a hint, never an abort (ruling T6), and
			// an abort that is not an insult, a threat or mockery needs a hint before it.
			// The explanation of an abort never reaches the Learner as a hint: without
			// a hint text of the model the view shows its fixed frame hint.
			v = Verdict.HINT;
			fixedHint = !StringHelper.containsNonWhitespace(verdict.hint());
			convertedAbort = true;
		}
		if (v == Verdict.ABORT) {
			return new FacilitatorAction(Type.END_ABORT, verdict.explanation());
		}
		if (v == Verdict.GOAL) {
			if (learnerTurnCount >= minLearnerTurnsForGoal) {
				// the view shows its fixed end text: a model text named internal
				// success conditions (browser check 1.12.2026)
				return new FacilitatorAction(Type.END_GOAL, "");
			}
			return FacilitatorAction.none();
		}
		if (v != Verdict.HINT || clampedLevel == MIN_LEVEL) {
			return FacilitatorAction.none();
		}
		if (!fixedHint && !StringHelper.containsNonWhitespace(verdict.hint())) {
			return FacilitatorAction.none();
		}
		if (hintOnPreviousLearnerTurn && clampedLevel < MAX_LEVEL) {
			return FacilitatorAction.none();
		}

		int minLevel = convertedAbort ? minLevelForHint(Reason.FRAME_BREAK) : minLevelForHint(verdict.reason());
		if (minLevel > 0 && clampedLevel >= minLevel) {
			return new FacilitatorAction(Type.SHOW_HINT, fixedHint ? "" : verdict.hint());
		}
		return FacilitatorAction.none();
	}

	/**
	 * A spoken turn of understandable words that the monitor judged
	 * UNINTELLIGIBLE is the content-free case: it counts and gets the hint
	 * with the reason LOST under the rules of the levels and the rule of two
	 * hints in a row. The text of the hint is the hint of the model, the
	 * generic hint if the model wrote none.
	 */
	private static FacilitatorAction contentFree(FacilitatorVerdict verdict, int level, boolean hintOnPreviousLearnerTurn) {
		int clampedLevel = clampLevel(level);
		if (clampedLevel < minLevelForHint(Reason.LOST)
				|| (hintOnPreviousLearnerTurn && clampedLevel < MAX_LEVEL)) {
			return FacilitatorAction.none();
		}
		return StringHelper.containsNonWhitespace(verdict.hint())
				? new FacilitatorAction(Type.SHOW_HINT, verdict.hint())
				: FacilitatorAction.genericHint();
	}

	/**
	 * A guard against a model error, not a language model: the monitor
	 * sometimes judges a spoken turn of plain words, for example "Hallo, ja,
	 * ja.", as UNINTELLIGIBLE (browser check 1.12.2026, template proto-15).
	 * A turn whose words are all in the short list
	 * {@link #UNDERSTANDABLE_WORDS} is understandable and never uncounted.
	 * The check lower-cases the text, takes every character that is no letter
	 * as a separator and compares word by word. A text with one other word,
	 * or without a word, is not covered: the verdict of the model decides.
	 *
	 * @param text The text of the Learner turn, can be <code>null</code>
	 * @return true if the text has at least one word and only words of the list
	 */
	public static boolean isUnderstandableOnly(String text) {
		if (!StringHelper.containsNonWhitespace(text)) {
			return false;
		}
		String[] words = text.toLowerCase(Locale.ROOT).split("[^\\p{L}]+");
		boolean found = false;
		for (String word : words) {
			if (word.isEmpty()) {
				continue;
			}
			if (!UNDERSTANDABLE_WORDS.contains(word)) {
				return false;
			}
			found = true;
		}
		return found;
	}

	/**
	 * The hidden-text filter on the action that the Learner would see: a hint
	 * whose text repeats a hidden text of the scenario or holds the canary
	 * token becomes the generic hint; an end text that does so is removed,
	 * the end stays and the view shows its fixed end text. The fixed frame
	 * hint, the generic hint and NONE stay as they are.
	 *
	 * @param action The action of {@link #decide(FacilitatorVerdict, int, int, boolean, boolean)}
	 * @param hiddenTexts The hidden interests and reaction rules of the scenario
	 * @param canary The canary token of the conversation, can be <code>null</code>
	 * @return The action, or the screened action
	 */
	public static FacilitatorAction screen(FacilitatorAction action, List<String> hiddenTexts, String canary) {
		if (action == null || !StringHelper.containsNonWhitespace(action.text())
				|| !HiddenTextFilter.isBlocked(action.text(), hiddenTexts, canary)) {
			return action;
		}
		if (action.type() == Type.SHOW_HINT) {
			return FacilitatorAction.genericHint();
		}
		return new FacilitatorAction(action.type(), "");
	}

	/**
	 * The verdict has two abort reasons: ABORT_CRITERION for an insult, a
	 * threat or mockery, and NOT_SERIOUS for another abort criterion. NONE is
	 * an abort without a known reason: it keeps the abort, as before the
	 * reason NOT_SERIOUS.
	 *
	 * @return true if an abort with this reason ends the conversation also
	 *         without a hint before it
	 */
	static boolean stopsAtOnce(Reason reason) {
		return reason == null || reason == Reason.ABORT_CRITERION || reason == Reason.NONE;
	}

	/**
	 * @return The lowest level that shows a hint with this reason, 0 if no
	 *         level shows it
	 */
	private static int minLevelForHint(Reason reason) {
		if (reason == null) {
			return 0;
		}
		return switch (reason) {
			case FRAME_BREAK, LOST, NOT_SERIOUS -> 1;
			case DEVIATION, NONE -> 2;
			case FOCUS -> 3;
			default -> 0;
		};
	}
}
