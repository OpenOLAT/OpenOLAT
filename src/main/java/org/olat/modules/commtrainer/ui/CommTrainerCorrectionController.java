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

import java.math.BigDecimal;
import java.util.List;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.core.gui.components.form.flexible.elements.StaticTextElement;
import org.olat.core.gui.components.form.flexible.elements.TextElement;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.form.flexible.impl.FormLayoutContainer;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.util.Formatter;
import org.olat.core.util.StringHelper;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.CommTrainerCoachRights;
import org.olat.modules.commtrainer.CommTrainerConfig;
import org.olat.modules.commtrainer.CommTrainerRunService;
import org.olat.modules.commtrainer.manager.CommTrainerScoring;
import org.olat.modules.commtrainer.model.CommTrainerRun;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.user.UserManager;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The correction of the points of one evaluated run by a coach: the points
 * of the AI and the correction side by side, who corrected and when. The
 * coach enters points of the rubric, the unit that the run stores (sum of
 * the rubric, from its minimum to its maximum); the score that follows from
 * sum or average and the scaling factor is shown next to it when it
 * differs. The assessment entry follows through
 * {@link CommTrainerRunService#setCorrection}. The rights are checked again
 * on save.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerCorrectionController extends FormBasicController {

	private StaticTextElement aiEl;
	private StaticTextElement currentEl;
	private TextElement pointsEl;
	private StaticTextElement resultEl;
	private FormLink removeLink;

	private CommTrainerRun run;
	private final ModuleConfiguration config;
	private final List<Criterion> criteria;
	private final CommTrainerCoachRights coachRights;
	private final BigDecimal minPoints;

	@Autowired
	private UserManager userManager;
	@Autowired
	private CommTrainerRunService runService;

	/**
	 * @param config The configuration of the trainer, it sets the score
	 * @param criteria The criteria that the run was scored with
	 * @param coachRights The rights of the coach, checked again on save
	 */
	public CommTrainerCorrectionController(UserRequest ureq, WindowControl wControl, CommTrainerRun run,
			ModuleConfiguration config, List<Criterion> criteria, CommTrainerCoachRights coachRights) {
		super(ureq, wControl);
		this.run = run;
		this.config = config;
		this.criteria = criteria == null ? List.of() : criteria;
		this.coachRights = coachRights;
		this.minPoints = CommTrainerScoring.minSum(this.criteria);
		initForm(ureq);
		updateUI();
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		setFormTitle("correction.title");
		setFormDescription("correction.description");

		aiEl = uifactory.addStaticTextElement("correction.ai", "correction.ai", "", formLayout);
		currentEl = uifactory.addStaticTextElement("correction.current", "correction.current", "", formLayout);
		pointsEl = uifactory.addTextElement("correction.points", "correction.points", 8, "", formLayout);
		pointsEl.setDisplaySize(6);
		pointsEl.setMandatory(true);
		pointsEl.setExampleKey("correction.points.example", new String[] { points(minPoints), points(run.getMaxPoints()) });
		pointsEl.addActionListener(FormEvent.ONCHANGE);
		pointsEl.setElementCssClass("o_sel_commtrainer_correction_points");
		resultEl = uifactory.addStaticTextElement("correction.result", "correction.result", "", formLayout);

		FormLayoutContainer buttonsCont = uifactory.addButtonsFormLayout("buttons", null, formLayout);
		uifactory.addFormSubmitButton("correction.save", buttonsCont);
		removeLink = uifactory.addFormLink("correction.remove", buttonsCont, Link.BUTTON);
	}

	private void updateUI() {
		aiEl.setValue(StringHelper.escapeHtml(pointsAndScore(run.getPoints())));
		boolean corrected = run.getCorrectedPoints() != null;
		currentEl.setVisible(corrected);
		removeLink.setVisible(corrected);
		if (corrected) {
			String by = run.getCorrectedBy() == null ? "-" : userManager.getUserDisplayName(run.getCorrectedBy());
			String date = run.getCorrectedDate() == null ? "-"
					: Formatter.getInstance(getLocale()).formatDateAndTime(run.getCorrectedDate());
			currentEl.setValue(StringHelper.escapeHtml(translate("correction.current.value",
					pointsAndScore(run.getCorrectedPoints()), by, date)));
			if (!StringHelper.containsNonWhitespace(pointsEl.getValue())) {
				pointsEl.setValue(points(run.getCorrectedPoints()));
			}
		}
		BigDecimal entered = parse(pointsEl.getValue());
		boolean differs = entered != null && isScoreDifferent(config);
		resultEl.setVisible(differs);
		if (differs) {
			resultEl.setValue(StringHelper.escapeHtml(scoreText(entered)));
		}
	}

	/**
	 * @return The points, with the score of the course element when sum or
	 *         average and the scaling factor make it differ
	 */
	private String pointsAndScore(BigDecimal value) {
		if (value == null) {
			return "-";
		}
		String text = translate("correction.points.value", points(value));
		if (isScoreDifferent(config)) {
			text += " (" + scoreText(value) + ")";
		}
		return text;
	}

	private String scoreText(BigDecimal value) {
		Float score = CommTrainerScoring.score(config, value, criteria);
		Object max = config.get(CommTrainerConfig.CONFIG_KEY_SCORE_MAX);
		String maxText = max instanceof Float maxScore ? CommTrainerScoring.formatScore(maxScore) : "-";
		return translate("evaluation.score", score == null ? "-" : CommTrainerScoring.formatScore(score), maxText);
	}

	/**
	 * @return true if the score is not the sum of the rubric: average or a
	 *         scaling factor other than 1
	 */
	static boolean isScoreDifferent(ModuleConfiguration config) {
		return CommTrainerScoring.isAverage(config) || CommTrainerScoring.getScale(config).compareTo(BigDecimal.ONE) != 0;
	}

	private static String points(BigDecimal value) {
		return value == null ? "-" : CommTrainerScoring.formatScore(Float.valueOf(value.floatValue()));
	}

	private static BigDecimal parse(String value) {
		if (!StringHelper.containsNonWhitespace(value)) {
			return null;
		}
		try {
			return new BigDecimal(value.trim());
		} catch (NumberFormatException e) {
			return null;
		}
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if (source == pointsEl) {
			updateUI();
		} else if (source == removeLink) {
			doCorrect(ureq, null);
		}
		super.formInnerEvent(ureq, source, event);
	}

	@Override
	protected boolean validateFormLogic(UserRequest ureq) {
		boolean allOk = super.validateFormLogic(ureq);
		pointsEl.clearError();
		BigDecimal points = parse(pointsEl.getValue());
		if (points == null) {
			pointsEl.setErrorKey("form.error.wrongFloat");
			allOk &= false;
		} else if (points.compareTo(minPoints) < 0 || (run.getMaxPoints() != null && points.compareTo(run.getMaxPoints()) > 0)) {
			pointsEl.setErrorKey("correction.points.range", points(minPoints), points(run.getMaxPoints()));
			allOk &= false;
		}
		return allOk;
	}

	@Override
	protected void formOK(UserRequest ureq) {
		doCorrect(ureq, parse(pointsEl.getValue()));
	}

	private void doCorrect(UserRequest ureq, BigDecimal points) {
		CommTrainerRun reloaded = runService.getRun(run.getKey());
		// the rights of the assessment tool again, on the server
		if (reloaded == null || !runService.canCorrect(getIdentity(), reloaded, coachRights)) {
			showWarning("stored.evaluation.missing");
			return;
		}
		try {
			CommTrainerRun corrected = runService.setCorrection(reloaded, points, getIdentity());
			if (corrected != null) {
				run = corrected;
				pointsEl.setValue(points == null ? "" : points(points));
				showInfo(points == null ? "correction.removed" : "correction.saved");
			}
		} catch (IllegalArgumentException e) {
			pointsEl.setErrorKey("correction.points.range", points(minPoints), points(reloaded.getMaxPoints()));
			return;
		}
		updateUI();
		fireEvent(ureq, Event.CHANGED_EVENT);
	}

	public CommTrainerRun getRun() {
		return run;
	}
}
