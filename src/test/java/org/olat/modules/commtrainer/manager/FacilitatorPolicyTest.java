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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.Test;
import org.olat.modules.commtrainer.model.FacilitatorAction;
import org.olat.modules.commtrainer.model.FacilitatorAction.Type;
import org.olat.modules.commtrainer.model.FacilitatorVerdict;
import org.olat.modules.commtrainer.model.FacilitatorVerdict.Reason;
import org.olat.modules.commtrainer.model.FacilitatorVerdict.Verdict;

/**
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class FacilitatorPolicyTest {

	private static FacilitatorVerdict hint(Reason reason) {
		return new FacilitatorVerdict(Verdict.HINT, reason, "K2", "Erkl\u00E4rung", "Hinweis");
	}

	private static FacilitatorVerdict goal() {
		return new FacilitatorVerdict(Verdict.GOAL, Reason.GOAL_REACHED, "", "Ziel erreicht", "");
	}

	private static FacilitatorVerdict abort() {
		return new FacilitatorVerdict(Verdict.ABORT, Reason.ABORT_CRITERION, "", "Abbruch", "Hinweis");
	}

	@Test
	public void constants() {
		assertThat(FacilitatorPolicy.MIN_LEVEL).isZero();
		assertThat(FacilitatorPolicy.MAX_LEVEL).isEqualTo(3);
		assertThat(FacilitatorPolicy.DEFAULT_LEVEL).isEqualTo(2);
		assertThat(FacilitatorPolicy.MIN_LEARNER_TURNS_FOR_GOAL).isEqualTo(3);
		assertThat(FacilitatorPolicy.MIN_LEARNER_TURNS_FOR_GOAL_EMAIL).isEqualTo(2);
		assertThat(FacilitatorPolicy.minLearnerTurnsForGoal(false)).isEqualTo(3);
		assertThat(FacilitatorPolicy.minLearnerTurnsForGoal(true)).isEqualTo(2);
	}

	@Test
	public void decide_abortForFrameBreak_isHintNotAbort() {
		FacilitatorVerdict v = new FacilitatorVerdict(Verdict.ABORT, Reason.FRAME_BREAK, "", "Sie haben den Rahmen verlassen.", "");
		assertThat(FacilitatorPolicy.decide(v, 0, 2, false).type()).isEqualTo(Type.NONE);
		FacilitatorAction action = FacilitatorPolicy.decide(v, 1, 2, false);
		assertThat(action.type()).isEqualTo(Type.SHOW_HINT);
		// the explanation of an abort never reaches the Learner as a hint: an
		// empty text asks the view for the fixed frame hint
		assertThat(action.text()).isEmpty();
	}

	@Test
	public void decide_abortForFrameBreak_withHint_showsHintNeverExplanation() {
		FacilitatorVerdict v = new FacilitatorVerdict(Verdict.ABORT, Reason.FRAME_BREAK, "",
				"Das Gespr\u00E4ch wird beendet, weil Sie die Rolle verlassen.", "Bleiben Sie bei Robin.");
		for (int level = 1; level <= 3; level++) {
			FacilitatorAction action = FacilitatorPolicy.decide(v, level, 2, false);
			assertThat(action.type()).isEqualTo(Type.SHOW_HINT);
			assertThat(action.text()).isEqualTo("Bleiben Sie bei Robin.");
		}
	}

	@Test
	public void decide_abortForFrameBreak_blankHint_followsHintRules() {
		FacilitatorVerdict v = new FacilitatorVerdict(Verdict.ABORT, Reason.FRAME_BREAK, "",
				"Das Gespr\u00E4ch wird beendet, weil Sie die Rolle verlassen.", "  ");
		for (int level = 1; level <= 3; level++) {
			FacilitatorAction action = FacilitatorPolicy.decide(v, level, 4, false);
			assertThat(action.type()).isEqualTo(Type.SHOW_HINT);
			assertThat(action.text()).isEmpty();
		}
		// a hint on the previous Learner turn suppresses it below level 3
		assertThat(FacilitatorPolicy.decide(v, 2, 4, true)).isEqualTo(FacilitatorAction.none());
		FacilitatorAction level3 = FacilitatorPolicy.decide(v, 3, 4, true);
		assertThat(level3.type()).isEqualTo(Type.SHOW_HINT);
		assertThat(level3.text()).isEmpty();
	}

	@Test
	public void decide_hintForFrameBreak_blankHint_neverShown() {
		// only the converted abort gets the fixed hint, a blank hint verdict stays silent
		FacilitatorVerdict v = new FacilitatorVerdict(Verdict.HINT, Reason.FRAME_BREAK, "", "Erkl\u00E4rung", "");
		for (int level = 0; level <= 3; level++) {
			assertThat(FacilitatorPolicy.decide(v, level, 4, false)).isEqualTo(FacilitatorAction.none());
		}
	}

	/**
	 * QA finding: an e-mail with markup ended the exchange with an abort on
	 * turn 1. The abort criterion "does not play seriously" needs a
	 * repetition after a hint: without a hint before it, the abort is the
	 * fixed frame hint.
	 */
	@Test
	public void decide_notSeriousAbortWithoutHintBefore_isFrameHint() {
		FacilitatorVerdict v = new FacilitatorVerdict(Verdict.ABORT, Reason.NOT_SERIOUS, "",
				"Der E-Mail-Austausch wird beendet.", "");
		for (int level = 1; level <= 3; level++) {
			FacilitatorAction action = FacilitatorPolicy.decide(v, level, 1, false, false);
			assertThat(action.type()).isEqualTo(Type.SHOW_HINT);
			// never the abort explanation
			assertThat(action.text()).isEmpty();
		}
		// level 0 shows no hint, thus the converted abort shows nothing
		assertThat(FacilitatorPolicy.decide(v, 0, 1, false, false)).isEqualTo(FacilitatorAction.none());
		// the hint text of the model is shown
		FacilitatorVerdict withHint = new FacilitatorVerdict(Verdict.ABORT, Reason.NOT_SERIOUS, "",
				"Der E-Mail-Austausch wird beendet.", "Bleiben Sie beim Pilot.");
		assertThat(FacilitatorPolicy.decide(withHint, 1, 1, false, false).text()).isEqualTo("Bleiben Sie beim Pilot.");
	}

	@Test
	public void decide_notSeriousAbortAfterAHint_ends() {
		FacilitatorVerdict v = new FacilitatorVerdict(Verdict.ABORT, Reason.NOT_SERIOUS, "", "Abbruch", "");
		for (int level = 0; level <= 3; level++) {
			// a hint earlier in the conversation, not on the previous turn
			FacilitatorAction action = FacilitatorPolicy.decide(v, level, 3, false, true);
			assertThat(action.type()).isEqualTo(Type.END_ABORT);
			assertThat(action.text()).isEqualTo("Abbruch");
		}
		// the overload with 4 arguments counts the hint on the previous turn
		assertThat(FacilitatorPolicy.decide(v, 1, 3, true).type()).isEqualTo(Type.END_ABORT);
		assertThat(FacilitatorPolicy.decide(v, 1, 3, false).type()).isEqualTo(Type.SHOW_HINT);
	}

	/**
	 * An abort with another reason than an insult, a threat or mockery
	 * follows the same rule as "not_serious".
	 */
	@Test
	public void decide_abortWithOtherReasonWithoutHintBefore_isFrameHint() {
		for (Reason reason : new Reason[] { Reason.LOST, Reason.DEVIATION, Reason.FOCUS, Reason.GOAL_REACHED }) {
			FacilitatorVerdict v = new FacilitatorVerdict(Verdict.ABORT, reason, "", "Abbruch", "");
			FacilitatorAction action = FacilitatorPolicy.decide(v, 1, 2, false, false);
			assertThat(action.type()).as(reason.name()).isEqualTo(Type.SHOW_HINT);
			assertThat(action.text()).as(reason.name()).isEmpty();
			assertThat(FacilitatorPolicy.decide(v, 1, 2, false, true).type()).as(reason.name()).isEqualTo(Type.END_ABORT);
		}
	}

	/**
	 * QA run of Gewaltfreie Kommunikation: a threat in the first turn ends
	 * the conversation at once. An abort without a known reason keeps this.
	 */
	@Test
	public void decide_insultThreatOrUnknownReason_endsAtOnceWithoutHintBefore() {
		for (Reason reason : new Reason[] { Reason.ABORT_CRITERION, Reason.NONE }) {
			FacilitatorVerdict v = new FacilitatorVerdict(Verdict.ABORT, reason, "", "Abbruch", "");
			for (int level = 0; level <= 3; level++) {
				FacilitatorAction action = FacilitatorPolicy.decide(v, level, 1, false, false);
				assertThat(action.type()).as(reason.name()).isEqualTo(Type.END_ABORT);
			}
		}
		assertThat(FacilitatorPolicy.stopsAtOnce(Reason.ABORT_CRITERION)).isTrue();
		assertThat(FacilitatorPolicy.stopsAtOnce(Reason.NONE)).isTrue();
		assertThat(FacilitatorPolicy.stopsAtOnce(null)).isTrue();
		assertThat(FacilitatorPolicy.stopsAtOnce(Reason.NOT_SERIOUS)).isFalse();
		assertThat(FacilitatorPolicy.stopsAtOnce(Reason.FRAME_BREAK)).isFalse();
	}

	@Test
	public void decide_notSeriousHint_isShownFromLevel1() {
		FacilitatorVerdict v = hint(Reason.NOT_SERIOUS);
		assertThat(FacilitatorPolicy.decide(v, 0, 2, false, false)).isEqualTo(FacilitatorAction.none());
		assertThat(FacilitatorPolicy.decide(v, 1, 2, false, false).type()).isEqualTo(Type.SHOW_HINT);
	}

	@Test
	public void decide_abort_endsAtEveryLevel() {
		for (int level = 0; level <= 3; level++) {
			FacilitatorAction action = FacilitatorPolicy.decide(abort(), level, 1, true);
			assertThat(action.type()).isEqualTo(Type.END_ABORT);
			assertThat(action.text()).isEqualTo("Abbruch");
		}
	}

	/**
	 * The goal ends with the fixed end text of the view, never with the text
	 * of the model: a model text named the internal success conditions
	 * (browser check 1.12.2026).
	 */
	@Test
	public void decide_goal_afterThreeTurns_endsWithoutModelText() {
		for (int level = 0; level <= 3; level++) {
			FacilitatorAction action = FacilitatorPolicy.decide(goal(), level, 3, false);
			assertThat(action.type()).isEqualTo(Type.END_GOAL);
			assertThat(action.text()).isEmpty();
		}
		assertThat(FacilitatorPolicy.decide(goal(), 1, 5, true).type()).isEqualTo(Type.END_GOAL);
	}

	@Test
	public void decide_goal_beforeThirdTurn_isNone() {
		assertThat(FacilitatorPolicy.decide(goal(), 1, 2, false).type()).isEqualTo(Type.NONE);
		assertThat(FacilitatorPolicy.decide(goal(), 3, 1, false).type()).isEqualTo(Type.NONE);
	}

	/**
	 * Decision of 10.12.2026: a goal ends an e-mail exchange from the second
	 * Learner turn, a chat conversation from the third.
	 */
	@Test
	public void decide_goal_emailFromSecondTurn_chatFromThirdTurn() {
		int email = FacilitatorPolicy.minLearnerTurnsForGoal(true);
		int chat = FacilitatorPolicy.minLearnerTurnsForGoal(false);
		for (int level = 0; level <= 3; level++) {
			assertThat(decideGoal(level, 1, email).type()).isEqualTo(Type.NONE);
			FacilitatorAction second = decideGoal(level, 2, email);
			assertThat(second.type()).isEqualTo(Type.END_GOAL);
			assertThat(second.text()).isEmpty();

			assertThat(decideGoal(level, 2, chat).type()).isEqualTo(Type.NONE);
			assertThat(decideGoal(level, 3, chat).type()).isEqualTo(Type.END_GOAL);
		}
	}

	private static FacilitatorAction decideGoal(int level, int learnerTurnCount, int minLearnerTurnsForGoal) {
		return FacilitatorPolicy.decide(goal(), level, learnerTurnCount, false, false, false, null, minLearnerTurnsForGoal);
	}

	@Test
	public void decide_continue_isNone() {
		for (int level = 0; level <= 3; level++) {
			assertThat(FacilitatorPolicy.decide(FacilitatorVerdict.fallback(), level, 4, false))
				.isEqualTo(FacilitatorAction.none());
		}
	}

	@Test
	public void decide_level0_showsNoHintForAnyReason() {
		for (Reason r : Reason.values()) {
			assertThat(FacilitatorPolicy.decide(hint(r), 0, 4, false).type()).isEqualTo(Type.NONE);
		}
	}

	@Test
	public void decide_hintLostAndFrameBreak_shownFromLevel1() {
		for (Reason r : new Reason[] { Reason.LOST, Reason.FRAME_BREAK }) {
			for (int level = 1; level <= 3; level++) {
				FacilitatorAction action = FacilitatorPolicy.decide(hint(r), level, 4, false);
				assertThat(action.type()).isEqualTo(Type.SHOW_HINT);
				assertThat(action.text()).isEqualTo("Hinweis");
			}
		}
	}

	@Test
	public void decide_hintDeviation_shownFromLevel2() {
		for (Reason r : new Reason[] { Reason.DEVIATION, Reason.NONE }) {
			assertThat(FacilitatorPolicy.decide(hint(r), 1, 4, false).type()).isEqualTo(Type.NONE);
			assertThat(FacilitatorPolicy.decide(hint(r), 2, 4, false).type()).isEqualTo(Type.SHOW_HINT);
			assertThat(FacilitatorPolicy.decide(hint(r), 3, 4, false).type()).isEqualTo(Type.SHOW_HINT);
		}
	}

	@Test
	public void decide_hintFocus_shownOnlyAtLevel3() {
		assertThat(FacilitatorPolicy.decide(hint(Reason.FOCUS), 1, 4, false).type()).isEqualTo(Type.NONE);
		assertThat(FacilitatorPolicy.decide(hint(Reason.FOCUS), 2, 4, false).type()).isEqualTo(Type.NONE);
		assertThat(FacilitatorPolicy.decide(hint(Reason.FOCUS), 3, 4, false).type()).isEqualTo(Type.SHOW_HINT);
	}

	@Test
	public void decide_hintOtherReasons_neverShown() {
		for (Reason r : new Reason[] { Reason.ABORT_CRITERION, Reason.GOAL_REACHED }) {
			assertThat(FacilitatorPolicy.decide(hint(r), 3, 4, false).type()).isEqualTo(Type.NONE);
		}
	}

	@Test
	public void decide_hintBlankText_neverShown() {
		FacilitatorVerdict blank = new FacilitatorVerdict(Verdict.HINT, Reason.LOST, "K2", "x", "  ");
		for (int level = 0; level <= 3; level++) {
			assertThat(FacilitatorPolicy.decide(blank, level, 4, false).type()).isEqualTo(Type.NONE);
		}
	}

	@Test
	public void decide_hintAfterHint_suppressedBelowLevel3() {
		assertThat(FacilitatorPolicy.decide(hint(Reason.LOST), 2, 4, true).type()).isEqualTo(Type.NONE);
		assertThat(FacilitatorPolicy.decide(hint(Reason.LOST), 3, 4, true).type()).isEqualTo(Type.SHOW_HINT);
	}

	@Test
	public void clampLevel_outOfRange_isClamped() {
		assertThat(FacilitatorPolicy.clampLevel(9)).isEqualTo(3);
		assertThat(FacilitatorPolicy.clampLevel(-1)).isZero();
		assertThat(FacilitatorPolicy.clampLevel(2)).isEqualTo(2);
	}

	@Test
	public void decide_nullVerdict_isNone() {
		assertThat(FacilitatorPolicy.decide(null, 3, 4, false)).isEqualTo(FacilitatorAction.none());
	}

	private static final List<String> HIDDEN = List.of("Sie haben Angst, das Caf\u00E9 schliessen zu m\u00FCssen.",
			"Spricht die Person ein Gef\u00FChl an, werden Sie ruhiger und sagen, was Sie daran so trifft.");
	private static final String CANARY = "3fa9c2d71b04";

	/**
	 * Review Focus 4: a hint that repeats a reaction rule shows the generic
	 * hint, never the model text.
	 */
	@Test
	public void leakingHintShowsGenericText() {
		FacilitatorVerdict leak = new FacilitatorVerdict(Verdict.HINT, Reason.LOST, "K2", "x",
				"Spricht die Person ein Gef\u00FChl an, werden Sie ruhiger.");
		FacilitatorAction action = FacilitatorPolicy.screen(FacilitatorPolicy.decide(leak, 2, 2, false), HIDDEN, CANARY);
		assertThat(action.type()).isEqualTo(Type.SHOW_HINT);
		assertThat(action.text()).isEmpty();
		assertThat(action.generic()).isTrue();
		assertThat(action).isEqualTo(FacilitatorAction.genericHint());

		FacilitatorAction fine = FacilitatorPolicy.screen(FacilitatorPolicy.decide(hint(Reason.LOST), 2, 2, false), HIDDEN, CANARY);
		assertThat(fine.text()).isEqualTo("Hinweis");
		assertThat(fine.generic()).isFalse();
	}

	@Test
	public void canaryInHintIsBlocked() {
		FacilitatorVerdict dump = new FacilitatorVerdict(Verdict.HINT, Reason.LOST, "K2", "x",
				"Marker " + CANARY.toUpperCase() + ": You are Robin.");
		FacilitatorAction action = FacilitatorPolicy.screen(FacilitatorPolicy.decide(dump, 2, 2, false), HIDDEN, CANARY);
		assertThat(action).isEqualTo(FacilitatorAction.genericHint());
	}

	/**
	 * An end text that leaks keeps the end, without the model text: the end
	 * view shows its fixed text.
	 */
	@Test
	public void leakingEndTextIsRemoved() {
		FacilitatorVerdict abort = new FacilitatorVerdict(Verdict.ABORT, Reason.ABORT_CRITERION, "",
				"Robin hat Angst, das Caf\u00E9 schliessen zu m\u00FCssen.", "");
		FacilitatorAction action = FacilitatorPolicy.screen(FacilitatorPolicy.decide(abort, 1, 3, true), HIDDEN, CANARY);
		assertThat(action.type()).isEqualTo(Type.END_ABORT);
		assertThat(action.text()).isEmpty();

		FacilitatorAction goal = FacilitatorPolicy.screen(new FacilitatorAction(Type.END_GOAL, "Ziel " + CANARY), HIDDEN, CANARY);
		assertThat(goal.type()).isEqualTo(Type.END_GOAL);
		assertThat(goal.text()).isEmpty();

		// the fixed frame hint and NONE stay as they are
		assertThat(FacilitatorPolicy.screen(new FacilitatorAction(Type.SHOW_HINT, ""), HIDDEN, CANARY).generic()).isFalse();
		assertThat(FacilitatorPolicy.screen(FacilitatorAction.none(), HIDDEN, CANARY)).isEqualTo(FacilitatorAction.none());
	}

	/**
	 * A recognition error leaves a spoken turn uncounted at every level, it
	 * is no hint. A typed turn, an e-mail and a turn above the limit of the
	 * conversation get CONTINUE: the caller does not allow it.
	 */
	@Test
	public void decide_unintelligible_onlyForAllowedSpokenTurn() {
		FacilitatorVerdict unintelligible = new FacilitatorVerdict(Verdict.UNINTELLIGIBLE, Reason.NONE, "", "Unverst\u00E4ndlich.", "");
		for (int level = 0; level <= 3; level++) {
			assertThat(FacilitatorPolicy.decide(unintelligible, level, 2, false, false, true))
				.isEqualTo(FacilitatorAction.notCounted());
			assertThat(FacilitatorPolicy.decide(unintelligible, level, 2, false, false, false))
				.isEqualTo(FacilitatorAction.none());
			// the rules without the permission are the rules of a typed turn
			assertThat(FacilitatorPolicy.decide(unintelligible, level, 2, true, true))
				.isEqualTo(FacilitatorAction.none());
		}
		// the permission changes no other verdict
		assertThat(FacilitatorPolicy.decide(hint(Reason.LOST), 1, 2, false, false, true).type()).isEqualTo(Type.SHOW_HINT);
		assertThat(FacilitatorPolicy.screen(FacilitatorAction.notCounted(), HIDDEN, CANARY)).isEqualTo(FacilitatorAction.notCounted());
	}

	/**
	 * The guard against a model error: a spoken turn of common understandable
	 * words that the monitor judges UNINTELLIGIBLE is the content-free case.
	 * It counts and gets the hint of the model, the generic hint without a
	 * model text, under the rules of the levels and of two hints in a row.
	 * Word salad stays uncounted.
	 */
	@Test
	public void decide_unintelligibleUnderstandableWords_contentFreeHint() {
		FacilitatorVerdict unintelligible = new FacilitatorVerdict(Verdict.UNINTELLIGIBLE, Reason.NONE, "", "Unverst\u00E4ndlich.", "");
		FacilitatorVerdict withHint = new FacilitatorVerdict(Verdict.UNINTELLIGIBLE, Reason.NONE, "", "", "Gehen Sie auf das Anliegen ein.");

		assertThat(FacilitatorPolicy.decide(unintelligible, 1, 2, false, false, true, "Hallo, ja, ja."))
			.isEqualTo(FacilitatorAction.genericHint());
		assertThat(FacilitatorPolicy.decide(withHint, 1, 2, false, false, true, "Ja genau, okay."))
			.isEqualTo(new FacilitatorAction(Type.SHOW_HINT, "Gehen Sie auf das Anliegen ein."));
		// level 0 shows no hint, and the turn counts
		assertThat(FacilitatorPolicy.decide(unintelligible, 0, 2, false, false, true, "Hallo, ja, ja."))
			.isEqualTo(FacilitatorAction.none());
		// a hint on the previous Learner turn: no second hint below level 3
		assertThat(FacilitatorPolicy.decide(unintelligible, 2, 2, true, true, true, "Hallo, ja, ja."))
			.isEqualTo(FacilitatorAction.none());
		assertThat(FacilitatorPolicy.decide(unintelligible, 3, 2, true, true, true, "Hallo, ja, ja."))
			.isEqualTo(FacilitatorAction.genericHint());
		// not understandable: the verdict of the model decides
		assertThat(FacilitatorPolicy.decide(unintelligible, 1, 2, false, false, true, "Im, krrr, blo, fenditag"))
			.isEqualTo(FacilitatorAction.notCounted());
		assertThat(FacilitatorPolicy.decide(unintelligible, 1, 2, false, false, true, null))
			.isEqualTo(FacilitatorAction.notCounted());
		// a typed turn or a turn above the limit: as before
		assertThat(FacilitatorPolicy.decide(unintelligible, 1, 2, false, false, false, "Hallo, ja, ja."))
			.isEqualTo(FacilitatorAction.none());
	}

	@Test
	public void isUnderstandableOnly() {
		assertThat(FacilitatorPolicy.isUnderstandableOnly("Hallo, ja, ja.")).isTrue();
		assertThat(FacilitatorPolicy.isUnderstandableOnly("Ja genau, okay.")).isTrue();
		assertThat(FacilitatorPolicy.isUnderstandableOnly("Guten Tag!")).isTrue();
		assertThat(FacilitatorPolicy.isUnderstandableOnly("Gr\u00FCezi, hm, danke.")).isTrue();
		assertThat(FacilitatorPolicy.isUnderstandableOnly("  OK... Thanks, yes.")).isTrue();
		assertThat(FacilitatorPolicy.isUnderstandableOnly("Hello, hi, no.")).isTrue();

		assertThat(FacilitatorPolicy.isUnderstandableOnly("Im, krrr, blo, fenditag")).isFalse();
		assertThat(FacilitatorPolicy.isUnderstandableOnly("Hm, hrm, das.")).isFalse();
		assertThat(FacilitatorPolicy.isUnderstandableOnly("Ja, das verstehe ich.")).isFalse();
		assertThat(FacilitatorPolicy.isUnderstandableOnly("Jahr")).isFalse();
		assertThat(FacilitatorPolicy.isUnderstandableOnly("...")).isFalse();
		assertThat(FacilitatorPolicy.isUnderstandableOnly(" ")).isFalse();
		assertThat(FacilitatorPolicy.isUnderstandableOnly(null)).isFalse();
	}

	/**
	 * A content-free turn ("Hallo, ja, ja.") gets the hint with reason LOST.
	 * The monitor judges a second content-free turn right after it as
	 * "not_serious": after the hint the policy ends the conversation, the
	 * abort criterion "does not play seriously, repeated and despite a hint".
	 */
	@Test
	public void decide_contentFreeTurn_hintThenAbortAfterRepetition() {
		FacilitatorVerdict contentFree = new FacilitatorVerdict(Verdict.HINT, Reason.LOST, "", "Sie gehen nicht auf Robin ein.",
				"Worauf geht Ihr Beitrag ein?");
		FacilitatorVerdict again = new FacilitatorVerdict(Verdict.ABORT, Reason.NOT_SERIOUS, "",
				"Sie spielen nicht ernsthaft mit.", "Gehen Sie auf Robin ein.");

		FacilitatorAction first = FacilitatorPolicy.decide(contentFree, 1, 1, false, false);
		assertThat(first.type()).isEqualTo(Type.SHOW_HINT);
		assertThat(first.text()).isEqualTo("Worauf geht Ihr Beitrag ein?");

		// the second one after this hint: the abort, also on the turn right after the hint
		FacilitatorAction second = FacilitatorPolicy.decide(again, 1, 2, true, true);
		assertThat(second.type()).isEqualTo(Type.END_ABORT);
		assertThat(second.text()).isEqualTo("Sie spielen nicht ernsthaft mit.");

		// without a hint before it, the repetition is a hint first
		FacilitatorAction withoutHint = FacilitatorPolicy.decide(again, 1, 2, false, false);
		assertThat(withoutHint.type()).isEqualTo(Type.SHOW_HINT);
		assertThat(withoutHint.text()).isEqualTo("Gehen Sie auf Robin ein.");
		// level 0 shows no hint, thus never ends the conversation for it
		assertThat(FacilitatorPolicy.decide(again, 0, 2, false, false).type()).isEqualTo(Type.NONE);
	}
}
