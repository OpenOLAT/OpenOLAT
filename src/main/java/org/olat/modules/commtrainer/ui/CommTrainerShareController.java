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
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.SingleSelection;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormLayoutContainer;
import org.olat.core.gui.components.util.SelectionValues;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;
import org.olat.modules.commtrainer.model.CommTrainerRun;

/**
 * The Learner makes a run available to the coaches: the levels above the
 * access of the run, with the warning that this cannot be taken back. The
 * caller widens the access ({@link org.olat.modules.commtrainer.CommTrainerRunService#widenCoachAccess}),
 * which checks the person and the direction again.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerShareController extends FormBasicController {

	private SingleSelection accessEl;

	private final Long runKey;
	private final CommTrainerCoachAccess current;

	public CommTrainerShareController(UserRequest ureq, WindowControl wControl, CommTrainerRun run) {
		super(ureq, wControl, LAYOUT_VERTICAL);
		this.runKey = run.getKey();
		this.current = run.getCoachAccess() == null ? CommTrainerCoachAccess.PRIVATE : run.getCoachAccess();
		initForm(ureq);
	}

	public Long getRunKey() {
		return runKey;
	}

	/**
	 * @return The chosen access, <code>null</code> without a choice
	 */
	public CommTrainerCoachAccess getAccess() {
		return accessEl.isOneSelected() ? CommTrainerCoachAccess.secureValueOf(accessEl.getSelectedKey()) : null;
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		setFormDescription("share.description");
		SelectionValues accessSV = new SelectionValues();
		for (CommTrainerCoachAccess access : CommTrainerCoachAccess.values()) {
			if (access != current && access.includes(current)) {
				accessSV.add(SelectionValues.entry(access.name(), translate("share.access." + access.name()),
						translate("share.access." + access.name() + ".desc"), null, null, true));
			}
		}
		accessEl = uifactory.addCardSingleSelectHorizontal("share.access", "share.access", formLayout, accessSV);
		accessEl.setElementCssClass("o_sel_commtrainer_share_access");
		if (accessSV.size() > 0) {
			accessEl.select(accessSV.keys()[0], true);
		}
		setFormWarning("share.irreversible");

		FormLayoutContainer buttonsCont = uifactory.addButtonsFormLayout("buttons", null, formLayout);
		uifactory.addFormSubmitButton("share.submit", buttonsCont);
		uifactory.addFormCancelButton("cancel", buttonsCont, ureq, getWindowControl());
	}

	@Override
	protected boolean validateFormLogic(UserRequest ureq) {
		boolean allOk = super.validateFormLogic(ureq);
		accessEl.clearError();
		if (!accessEl.isOneSelected()) {
			accessEl.setErrorKey("form.legende.mandatory");
			allOk &= false;
		}
		return allOk;
	}

	@Override
	protected void formOK(UserRequest ureq) {
		fireEvent(ureq, Event.DONE_EVENT);
	}

	@Override
	protected void formCancelled(UserRequest ureq) {
		fireEvent(ureq, Event.CANCELLED_EVENT);
	}
}
