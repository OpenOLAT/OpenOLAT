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
package org.olat.course.nodes.commtrainer.ui;

import java.math.BigDecimal;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FormToggle;
import org.olat.core.gui.components.form.flexible.elements.SingleSelection;
import org.olat.core.gui.components.form.flexible.elements.SpacerElement;
import org.olat.core.gui.components.form.flexible.elements.StaticTextElement;
import org.olat.core.gui.components.form.flexible.elements.TextElement;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.form.flexible.impl.FormLayoutContainer;
import org.olat.core.gui.components.util.SelectionValues;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.util.StringHelper;
import org.olat.core.util.Util;
import org.olat.course.assessment.AssessmentHelper;
import org.olat.course.nodes.MSCourseNode;
import org.olat.course.nodes.gta.ui.GTAEditController;
import org.olat.course.nodes.ms.MSEditFormController;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.CommTrainerConfig;
import org.olat.modules.commtrainer.manager.CommTrainerScoring;
import org.olat.modules.commtrainer.manager.CommTrainerScoring.ScoreRange;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;
import org.olat.modules.commtrainer.ui.CommTrainerRunController;

/**
 * The tab "Grading" of the course element: the score from the rubric of the
 * evaluation as in the course element "Task" (sum or average, scaling
 * factor, the minimum and the maximum from the rubric, passed with a cut
 * value), the access of the coaches to the runs and the maximum number of
 * attempts. The access is a section of this tab as the score limits it:
 * with a score the coaches see at least the evaluation
 * ({@link CommTrainerScoring#coachAccess}), and the form switches the
 * access when the score is switched on. The labels are the labels of
 * the course elements "Task" and "Assessment". The configuration keys, see
 * {@link CommTrainerScoring}.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerScoreConfigController extends FormBasicController {

	/** The most attempts that the setting accepts */
	static final int MAX_ATTEMPTS = 100;

	private FormToggle scoreEl;
	private SingleSelection scoreTypeEl;
	private TextElement scaleEl;
	private StaticTextElement minEl;
	private StaticTextElement maxEl;
	private StaticTextElement noRubricEl;
	private SpacerElement passedSpacer;
	private FormToggle passedEl;
	private TextElement cutEl;
	private SingleSelection coachAccessEl;
	private FormToggle attemptsEl;
	private TextElement maxAttemptsEl;

	private final ModuleConfiguration config;

	public CommTrainerScoreConfigController(UserRequest ureq, WindowControl wControl, ModuleConfiguration config) {
		super(ureq, wControl, LAYOUT_BAREBONE);
		// the own texts first, then the labels of the course elements "Task" and "Assessment"
		setTranslator(Util.createPackageTranslator(CommTrainerRunController.class, getLocale(),
				Util.createPackageTranslator(GTAEditController.class, getLocale(),
						Util.createPackageTranslator(MSEditFormController.class, getLocale(), getTranslator()))));
		this.config = config;
		initForm(ureq);
		updateUI();
		validateCut();
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		FormLayoutContainer scoreCont = uifactory.addDefaultFormLayout("scoreCont", null, formLayout);
		scoreCont.setFormTitle(translate("score.title"));
		scoreCont.setFormInfo(translate("score.intro"));

		scoreEl = uifactory.addToggleButton("form.score", "form.score", translate("on"), translate("off"), scoreCont);
		scoreEl.toggle(CommTrainerScoring.isScoring(config));
		scoreEl.addActionListener(FormEvent.ONCHANGE);
		scoreEl.setElementCssClass("o_sel_commtrainer_score");

		SelectionValues scoreTypeSV = new SelectionValues();
		scoreTypeSV.add(SelectionValues.entry(MSCourseNode.CONFIG_VALUE_SCORE_EVAL_FORM_SUM, translate("score.evaluation.points.sum")));
		scoreTypeSV.add(SelectionValues.entry(MSCourseNode.CONFIG_VALUE_SCORE_EVAL_FORM_AVG, translate("score.evaluation.points.avg")));
		scoreTypeEl = uifactory.addRadiosVertical("score.evaluation.scoring", "score.evaluation.scoring", scoreCont,
				scoreTypeSV.keys(), scoreTypeSV.values());
		scoreTypeEl.select(CommTrainerScoring.isAverage(config) ? MSCourseNode.CONFIG_VALUE_SCORE_EVAL_FORM_AVG
				: MSCourseNode.CONFIG_VALUE_SCORE_EVAL_FORM_SUM, true);
		scoreTypeEl.addActionListener(FormEvent.ONCHANGE);

		String scale = config.getStringValue(MSCourseNode.CONFIG_KEY_EVAL_FORM_SCALE, MSCourseNode.CONFIG_DEFAULT_EVAL_FORM_SCALE);
		scaleEl = uifactory.addTextElement("form.score.type.scoring.scale", "form.score.type.scoring.scale", 8, scale, scoreCont);
		scaleEl.setDisplaySize(5);
		scaleEl.setMandatory(true);
		scaleEl.setElementCssClass("o_sel_commtrainer_scale");
		scaleEl.addActionListener(FormEvent.ONCHANGE);

		minEl = uifactory.addStaticTextElement("form.min", "form.min", "", scoreCont);
		maxEl = uifactory.addStaticTextElement("form.max", "form.max", "", scoreCont);
		noRubricEl = uifactory.addStaticTextElement("score.no.rubric", null, translate("score.no.rubric"), scoreCont);
		noRubricEl.setElementCssClass("o_warning");

		passedSpacer = uifactory.addSpacerElement("passedSpacer", scoreCont, false);
		passedEl = uifactory.addToggleButton("form.passed", "form.passed", translate("on"), translate("off"), scoreCont);
		passedEl.toggle(config.getBooleanSafe(MSCourseNode.CONFIG_KEY_HAS_PASSED_FIELD));
		passedEl.setElementCssClass("o_sel_commtrainer_passed");
		passedEl.addActionListener(FormEvent.ONCHANGE);
		Object cut = config.get(MSCourseNode.CONFIG_KEY_PASSED_CUT_VALUE);
		String cutValue = cut instanceof Float f ? AssessmentHelper.getRoundedScore(f) : "";
		cutEl = uifactory.addTextElement("form.cut", "form.cut", 8, cutValue, scoreCont);
		cutEl.setDisplaySize(5);
		cutEl.setElementCssClass("o_sel_commtrainer_cut");

		FormLayoutContainer accessCont = uifactory.addDefaultFormLayout("accessCont", null, formLayout);
		accessCont.setFormTitle(translate("coach.access.title"));
		accessCont.setFormInfo(translate("coach.access.intro"));
		SelectionValues accessSV = new SelectionValues();
		for (CommTrainerCoachAccess access : new CommTrainerCoachAccess[] { CommTrainerCoachAccess.CONVERSATION,
				CommTrainerCoachAccess.EVALUATION, CommTrainerCoachAccess.PRIVATE }) {
			accessSV.add(SelectionValues.entry(access.name(), translate("coach.access." + access.name()),
					translate("coach.access." + access.name() + ".desc"), null, null, true));
		}
		coachAccessEl = uifactory.addCardSingleSelectHorizontal("coach.access", "coach.access", accessCont, accessSV);
		coachAccessEl.setElementCssClass("o_sel_commtrainer_coach_access");
		coachAccessEl.select(CommTrainerScoring.coachAccess(config).name(), true);

		FormLayoutContainer attemptsCont = uifactory.addDefaultFormLayout("attemptsCont", null, formLayout);
		attemptsCont.setFormTitle(translate("attempts.title"));
		int maxAttempts = CommTrainerScoring.getMaxAttempts(config);
		attemptsEl = uifactory.addToggleButton("attempts.limit", "attempts.limit", translate("on"), translate("off"), attemptsCont);
		attemptsEl.toggle(maxAttempts > 0);
		attemptsEl.setElementCssClass("o_sel_commtrainer_attempts");
		attemptsEl.addActionListener(FormEvent.ONCHANGE);
		maxAttemptsEl = uifactory.addTextElement("attempts.max", "attempts.max", 4,
				maxAttempts > 0 ? Integer.toString(maxAttempts) : "", attemptsCont);
		maxAttemptsEl.setDisplaySize(4);
		maxAttemptsEl.setElementCssClass("o_sel_commtrainer_max_attempts");
		maxAttemptsEl.setExampleKey("attempts.max.hint", null);

		FormLayoutContainer buttonsCont = uifactory.addButtonsFormLayout("buttons", null, attemptsCont);
		uifactory.addFormSubmitButton("save", buttonsCont);
	}

	private void updateUI() {
		boolean scoring = scoreEl.isOn();
		scoreTypeEl.setVisible(scoring);
		scaleEl.setVisible(scoring);
		ScoreRange minMax = scoring ? uiMinMax() : null;
		minEl.setVisible(minMax != null);
		maxEl.setVisible(minMax != null);
		if (minMax != null) {
			minEl.setValue(AssessmentHelper.getRoundedScore(minMax.getMin()));
			maxEl.setValue(AssessmentHelper.getRoundedScore(minMax.getMax()));
		}
		noRubricEl.setVisible(scoring && minMax == null);
		passedSpacer.setVisible(scoring);
		passedEl.setVisible(scoring);
		cutEl.setVisible(scoring && passedEl.isOn());
		cutEl.setMandatory(cutEl.isVisible());
		// with a score the coaches see at least the evaluation: private is not possible
		int privateIndex = coachAccessIndex(CommTrainerCoachAccess.PRIVATE);
		coachAccessEl.setEnabled(privateIndex, !scoring);
		coachAccessEl.setHelpText(scoring ? translate("coach.access.scoring") : null);
		maxAttemptsEl.setVisible(attemptsEl.isOn());
		maxAttemptsEl.setMandatory(maxAttemptsEl.isVisible());
	}

	/**
	 * @return The minimum and the maximum with the values of the form, with
	 *         the factor 1 for a factor that is not valid
	 */
	private ScoreRange uiMinMax() {
		ModuleConfiguration preview = new ModuleConfiguration();
		preview.setConfigurationVersion(config.getConfigurationVersion());
		preview.putAll(config);
		apply(preview);
		return CommTrainerScoring.calculateMinMax(preview);
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if (source == scoreEl && scoreEl.isOn() && coachAccessEl.isOneSelected()
				&& CommTrainerCoachAccess.PRIVATE.name().equals(coachAccessEl.getSelectedKey())) {
			coachAccessEl.select(CommTrainerCoachAccess.EVALUATION.name(), true);
			showInfo("coach.access.switched");
		}
		if (source == scoreEl || source == scoreTypeEl || source == scaleEl || source == passedEl || source == attemptsEl) {
			updateUI();
			validateCut();
		}
		super.formInnerEvent(ureq, source, event);
	}

	@Override
	protected boolean validateFormLogic(UserRequest ureq) {
		boolean allOk = super.validateFormLogic(ureq);

		scaleEl.clearError();
		if (scaleEl.isVisible() && CommTrainerScoring.parsePositive(scaleEl.getValue()) == null) {
			scaleEl.setErrorKey("form.error.wrongFloat");
			allOk &= false;
		}

		allOk &= validateCut();

		maxAttemptsEl.clearError();
		if (maxAttemptsEl.isVisible()) {
			int attempts = parseAttempts(maxAttemptsEl.getValue());
			if (attempts < 1) {
				maxAttemptsEl.setErrorKey("attempts.max.error", Integer.toString(MAX_ATTEMPTS));
				allOk &= false;
			}
		}
		return allOk;
	}

	/**
	 * The cut value between the minimum and the maximum of the form. Also
	 * when the tab opens and after a change of the rubric or of the score:
	 * a cut value that a new rubric put out of range shows the error before
	 * the save.
	 *
	 * @return true if the cut value is valid or not used
	 */
	private boolean validateCut() {
		cutEl.clearError();
		if (!cutEl.isVisible()) {
			return true;
		}
		Float cut = parseFloat(cutEl.getValue());
		if (cut == null) {
			if (StringHelper.containsNonWhitespace(cutEl.getValue())) {
				cutEl.setErrorKey("form.error.wrongFloat");
			} else {
				cutEl.setErrorKey("form.legende.mandatory");
			}
			return false;
		}
		ScoreRange minMax = uiMinMax();
		if (minMax != null && (cut.floatValue() < minMax.getMin().floatValue()
				|| cut.floatValue() > minMax.getMax().floatValue())) {
			cutEl.setErrorKey("form.error.cutOutOfRange");
			return false;
		}
		return true;
	}

	private int coachAccessIndex(CommTrainerCoachAccess access) {
		String[] keys = coachAccessEl.getKeys();
		for (int i = 0; i < keys.length; i++) {
			if (keys[i].equals(access.name())) {
				return i;
			}
		}
		return -1;
	}

	/**
	 * @return The number of attempts from 1 to {@link #MAX_ATTEMPTS}, 0 for
	 *         a text that is no such number
	 */
	static int parseAttempts(String value) {
		if (!StringHelper.isLong(value == null ? null : value.trim())) {
			return 0;
		}
		try {
			int attempts = Integer.parseInt(value.trim());
			return attempts >= 1 && attempts <= MAX_ATTEMPTS ? attempts : 0;
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private static Float parseFloat(String value) {
		if (!StringHelper.containsNonWhitespace(value)) {
			return null;
		}
		try {
			return Float.valueOf(new BigDecimal(value.trim()).floatValue());
		} catch (NumberFormatException e) {
			return null;
		}
	}

	@Override
	protected void formOK(UserRequest ureq) {
		apply(config);
		CommTrainerScoring.updateMinMax(config);
		updateUI();
		fireEvent(ureq, Event.CHANGED_EVENT);
	}

	/**
	 * Writes the values of the form into a configuration, the keys of the
	 * course element "Task".
	 */
	private void apply(ModuleConfiguration target) {
		boolean scoring = scoreEl.isOn();
		target.setBooleanEntry(MSCourseNode.CONFIG_KEY_HAS_SCORE_FIELD, scoring);
		if (scoring) {
			target.setStringValue(MSCourseNode.CONFIG_KEY_SCORE_EVAL_FORM, scoreTypeEl.isOneSelected()
					? scoreTypeEl.getSelectedKey() : MSCourseNode.CONFIG_VALUE_SCORE_EVAL_FORM_SUM);
			BigDecimal scale = CommTrainerScoring.parsePositive(scaleEl.getValue());
			target.setStringValue(MSCourseNode.CONFIG_KEY_EVAL_FORM_SCALE,
					scale == null ? MSCourseNode.CONFIG_DEFAULT_EVAL_FORM_SCALE : scale.toPlainString());
			Float cut = passedEl.isOn() ? parseFloat(cutEl.getValue()) : null;
			target.setBooleanEntry(MSCourseNode.CONFIG_KEY_HAS_PASSED_FIELD, cut != null);
			if (cut != null) {
				target.set(MSCourseNode.CONFIG_KEY_PASSED_CUT_VALUE, cut);
			} else {
				target.remove(MSCourseNode.CONFIG_KEY_PASSED_CUT_VALUE);
			}
		} else {
			target.remove(MSCourseNode.CONFIG_KEY_SCORE_EVAL_FORM);
			target.remove(MSCourseNode.CONFIG_KEY_EVAL_FORM_SCALE);
			target.setBooleanEntry(MSCourseNode.CONFIG_KEY_HAS_PASSED_FIELD, false);
			target.remove(MSCourseNode.CONFIG_KEY_PASSED_CUT_VALUE);
		}
		CommTrainerCoachAccess access = coachAccessEl.isOneSelected()
				? CommTrainerCoachAccess.secureValueOf(coachAccessEl.getSelectedKey()) : CommTrainerCoachAccess.PRIVATE;
		if (scoring && !access.includes(CommTrainerCoachAccess.EVALUATION)) {
			access = CommTrainerCoachAccess.EVALUATION;
		}
		target.setStringValue(CommTrainerConfig.CONFIG_KEY_COACH_ACCESS, access.name());
		int attempts = attemptsEl.isOn() ? parseAttempts(maxAttemptsEl.getValue()) : 0;
		if (attempts > 0) {
			target.setIntValue(CommTrainerConfig.CONFIG_KEY_MAX_ATTEMPTS, attempts);
		} else {
			target.remove(CommTrainerConfig.CONFIG_KEY_MAX_ATTEMPTS);
		}
	}

	/**
	 * Shows the minimum and the maximum again: a new rubric of the tab
	 * "Evaluation" can change them, see {@link CommTrainerScoring#updateMinMax(ModuleConfiguration)}.
	 */
	public void reload() {
		updateUI();
		validateCut();
	}
}
