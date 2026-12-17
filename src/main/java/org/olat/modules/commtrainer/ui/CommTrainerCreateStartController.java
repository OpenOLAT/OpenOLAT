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

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.SingleSelection;
import org.olat.core.gui.components.form.flexible.impl.Form;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.util.SelectionValues;
import org.olat.core.gui.components.util.SelectionValues.SelectionValue;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.generic.wizard.StepFormBasicController;
import org.olat.core.gui.control.generic.wizard.StepsEvent;
import org.olat.core.gui.control.generic.wizard.StepsRunContext;
import org.olat.modules.commtrainer.manager.ScenarioAiHelp;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.Way;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The step "Start" of the wizard "Create scenario": the ways as cards. The
 * card of the AI help shows only with the AI feature; without calls left
 * for today it is disabled and says why. A new way changes the following
 * steps.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerCreateStartController extends StepFormBasicController {

	private SingleSelection wayEl;

	private final ScenarioCreateContext context;

	@Autowired
	private ScenarioAiHelp scenarioAiHelp;

	public CommTrainerCreateStartController(UserRequest ureq, WindowControl wControl, Form rootForm,
			StepsRunContext runContext) {
		super(ureq, wControl, rootForm, runContext, LAYOUT_VERTICAL, null);
		context = (ScenarioCreateContext)getFromRunContext(ScenarioCreateContext.KEY);
		initForm(ureq);
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		setFormTitle(ScenarioCreateContext.StepId.START.i18nKey());
		setFormDescription("scenario.create.desc");

		boolean callsLeft = context.isAiAvailable() && scenarioAiHelp.hasCallsLeft(getIdentity());
		SelectionValues waySV = new SelectionValues();
		for (Way way : ScenarioCreateContext.offeredWays(context.isAiAvailable())) {
			boolean enabled = way != Way.AI || callsLeft;
			String description = enabled ? translate(way.i18nKey() + ".desc")
					: translate("scenario.ai.error.limit", Integer.toString(scenarioAiHelp.getMaxCallsPerDay()));
			waySV.add(new SelectionValue(way.name(), translate(way.i18nKey()), description,
					"o_icon " + way.iconCss(), null, enabled));
		}
		wayEl = uifactory.addCardSingleSelectHorizontal("way", "scenario.create.way", formLayout, waySV);
		wayEl.setElementCssClass("o_sel_commtrainer_create_way");
		wayEl.setEscapeHtml(true);
		wayEl.setMandatory(true);
		wayEl.addActionListener(FormEvent.ONCHANGE);
		String[] wayKeys = wayEl.getKeys();
		for (int i = 0; i < wayKeys.length; i++) {
			if (Way.AI.name().equals(wayKeys[i]) && !callsLeft) {
				wayEl.setEnabled(i, false);
			}
		}
		Way way = context.getWay();
		if (way != null && waySV.containsKey(way.name()) && (way != Way.AI || callsLeft)) {
			wayEl.select(way.name(), true);
		}
		wayEl.setFocus(true);
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if (source == wayEl) {
			context.setWay(selectedWay());
			fireEvent(ureq, StepsEvent.STEPS_CHANGED);
		}
		super.formInnerEvent(ureq, source, event);
	}

	private Way selectedWay() {
		return wayEl.isOneSelected() ? Way.valueOf(wayEl.getSelectedKey()) : null;
	}

	@Override
	protected boolean validateFormLogic(UserRequest ureq) {
		boolean allOk = super.validateFormLogic(ureq);
		wayEl.clearError();
		if (selectedWay() == null) {
			wayEl.setErrorKey("form.legende.mandatory");
			allOk = false;
		}
		return allOk;
	}

	@Override
	protected void formOK(UserRequest ureq) {
		context.setWay(selectedWay());
		fireEvent(ureq, StepsEvent.STEPS_CHANGED);
		fireEvent(ureq, StepsEvent.ACTIVATE_NEXT);
	}
}
