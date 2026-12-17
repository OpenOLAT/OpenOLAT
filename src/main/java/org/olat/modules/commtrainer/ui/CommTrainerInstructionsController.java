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
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.core.gui.components.form.flexible.elements.TextAreaElement;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.form.flexible.impl.FormLayoutContainer;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.util.Formatter;
import org.olat.core.gui.translator.Translator;
import org.olat.core.util.StringHelper;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.manager.CommTrainerInstructionCompiler;
import org.olat.modules.commtrainer.manager.InstructionGeneration;
import org.olat.modules.commtrainer.manager.ScenarioFields;
import org.olat.modules.commtrainer.manager.ScenarioFinding;
import org.olat.modules.commtrainer.manager.ScenarioResolver;
import org.olat.modules.commtrainer.manager.InstructionGeneration.Instruction;
import org.olat.modules.commtrainer.manager.InstructionGeneration.Status;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;

/**
 * The tab "AI prompts" of the course editor: the state of the instructions
 * of the AI roles for the stored scenario ({@link InstructionGeneration}),
 * the findings of a failed generation, "Regenerate", and the instructions
 * when they are current, each in its own collapsed block. The texts are
 * compiled for the display, they are not stored.
 * <p>
 * A finding of a field links to the field: the link fires a
 * {@link ShowFieldEvent}, the edit controller opens the tab of the field
 * and puts the focus on it. "Regenerate" generates the instructions of the
 * stored scenario again and fires {@link Event#CHANGED_EVENT}. Without a
 * stored scenario the tab says so and has no button. The edit controller
 * calls {@link #update()} after each store of the scenario.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerInstructionsController extends FormBasicController {

	private static final String CMD_FINDING = "finding";

	/**
	 * A finding of the generation.
	 *
	 * @param label The label of the field, <code>null</code> for a finding of
	 *        the whole scenario or of a field without a label
	 * @param message The translated message
	 * @param linkName The name of the link to the field, <code>null</code>
	 *        without a link
	 */
	public record FindingRow(String label, String message, String linkName) {
		//
	}

	/**
	 * The Author wants to see a field of a finding.
	 */
	public static class ShowFieldEvent extends Event {

		private static final long serialVersionUID = -6044816254651233790L;
		private final String field;

		public ShowFieldEvent(String field) {
			super("commtrainer-show-field");
			this.field = field;
		}

		/**
		 * @return The field key of {@link ScenarioFields}
		 */
		public String getField() {
			return field;
		}
	}

	private final ModuleConfiguration config;
	private FormLayoutContainer instructionsCont;
	private FormLink regenerateLink;

	/**
	 * @param config The module configuration of the course element
	 */
	public CommTrainerInstructionsController(UserRequest ureq, WindowControl wControl, ModuleConfiguration config) {
		super(ureq, wControl, LAYOUT_BAREBONE);
		this.config = config;
		initForm(ureq);
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		String page = velocity_root + "/comm_trainer_instructions.html";
		instructionsCont = uifactory.addCustomFormLayout("instructions", null, page, formLayout);
		update();
	}

	/**
	 * Shows the current state of the instructions of the stored scenario.
	 */
	public void update() {
		instructionsCont.removeAll();
		regenerateLink = null;
		List<FindingRow> rows = new ArrayList<>();
		List<String> keys = new ArrayList<>();
		Map<String, String> titleKeys = new HashMap<>();
		instructionsCont.contextPut("findings", rows);
		instructionsCont.contextPut("instructionKeys", keys);
		instructionsCont.contextPut("instructionTitleKeys", titleKeys);

		boolean stored = ScenarioResolver.hasStoredScenario(config);
		instructionsCont.contextPut("noScenario", Boolean.valueOf(!stored));
		if (!stored) {
			instructionsCont.contextRemove("stateText");
			instructionsCont.contextRemove("stateCss");
			return;
		}

		CommTrainerScenario scenario = ScenarioResolver.resolve(config).scenario();
		CommTrainerMedium medium = scenario == null ? CommTrainerMedium.CHAT : scenario.medium();
		regenerateLink = uifactory.addFormLink("instructions.regenerate", instructionsCont, Link.BUTTON);
		regenerateLink.setIconLeftCSS("o_icon o_icon-fw o_icon_refresh");
		regenerateLink.setElementCssClass("o_sel_commtrainer_instructions_regenerate");

		Status status = InstructionGeneration.status(config);
		updateState(status);
		for (ScenarioFinding finding : status.findings()) {
			rows.add(findingRow(finding, scenario, medium, rows.size()));
		}

		if (status.state() == InstructionGeneration.State.GENERATED) {
			for (Instruction instruction : InstructionGeneration.compileStored(config)) {
				TextAreaElement el = uifactory.addTextAreaElement("instr_" + instruction.role(), null, -1, -1, -1,
						false, true, true, instruction.text(), instructionsCont);
				el.setEnabled(false);
				keys.add(instruction.role());
				titleKeys.put(instruction.role(), CommTrainerChatView.textKey(medium, "instructions." + instruction.role()));
			}
		}
	}

	private void updateState(Status status) {
		String stateText;
		String stateCss;
		switch (status.state()) {
			case GENERATED -> {
				stateText = translate("instructions.state.generated",
						Formatter.getInstance(getLocale()).formatDateAndTime(new Date(status.record().generated())),
						StringHelper.escapeHtml(status.record().templateVersion()));
				stateCss = "o_success";
			}
			case OUTDATED_SCENARIO -> {
				stateText = translate("instructions.state.outdated.scenario");
				stateCss = "o_warning";
			}
			case OUTDATED_TEMPLATE -> {
				stateText = translate("instructions.state.outdated.template",
						StringHelper.escapeHtml(status.record().templateVersion()),
						CommTrainerInstructionCompiler.TEMPLATE_VERSION);
				stateCss = "o_warning";
			}
			case FAILED -> {
				stateText = translate("instructions.state.failed");
				stateCss = "o_error";
			}
			default -> {
				stateText = translate("instructions.state.missing");
				stateCss = "o_warning";
			}
		}
		instructionsCont.contextPut("stateText", stateText);
		instructionsCont.contextPut("stateCss", stateCss);
	}

	/**
	 * @return The finding with the label of its field and a link to the
	 *         field, if the field has a label
	 */
	private FindingRow findingRow(ScenarioFinding finding, CommTrainerScenario scenario, CommTrainerMedium medium,
			int index) {
		String message = translate(finding.messageKey(), finding.argsArray());
		String label = fieldLabel(finding.field(), scenario, medium);
		if (label == null) {
			return new FindingRow(null, message, null);
		}
		String linkName = "finding_" + index;
		FormLink link = uifactory.addFormLink(linkName, CMD_FINDING, label, null, instructionsCont,
				Link.LINK | Link.NONTRANSLATED);
		link.setUserObject(finding.field());
		link.setElementCssClass("o_sel_commtrainer_instructions_finding");
		return new FindingRow(label, message, linkName);
	}

	/**
	 * @param field A field key of {@link ScenarioFields}, can be <code>null</code>
	 * @return The label of the field as the form shows it, HTML;
	 *         <code>null</code> without a field or a label
	 */
	private String fieldLabel(String field, CommTrainerScenario scenario, CommTrainerMedium medium) {
		return fieldLabel(getTranslator(), field, scenario, medium);
	}

	/**
	 * @param translator The translator of this package
	 * @param field A field key of {@link ScenarioFields}, can be <code>null</code>
	 * @return The label of the field as the form shows it, HTML;
	 *         <code>null</code> without a field or a label
	 */
	static String fieldLabel(Translator translator, String field, CommTrainerScenario scenario, CommTrainerMedium medium) {
		if (field == null) {
			return null;
		}
		int index = ScenarioFields.criterionIndex(field);
		if (index >= 0) {
			List<Criterion> criteria = scenario == null ? null : scenario.criteria();
			if (criteria == null || index >= criteria.size() || criteria.get(index) == null) {
				return null;
			}
			return translator.translate("field.criterion.description",
					new String[] { StringHelper.escapeHtml(criteria.get(index).name()) });
		}
		String viewKey = field;
		if (medium == CommTrainerMedium.EMAIL && ScenarioFields.OPENING_LINE.equals(field)) {
			viewKey = CommTrainerScenarioView.FIELD_EMAIL_OPENING_LINE;
		}
		String labelKey = CommTrainerChatView.textKey(medium, "field." + viewKey);
		return translator.translate(labelKey, null, 0, true);
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if (source == regenerateLink) {
			doRegenerate(ureq);
		} else if (source instanceof FormLink link && CMD_FINDING.equals(link.getCmd())
				&& link.getUserObject() instanceof String field) {
			fireEvent(ureq, new ShowFieldEvent(field));
		} else {
			super.formInnerEvent(ureq, source, event);
		}
	}

	@Override
	protected void formOK(UserRequest ureq) {
		//
	}

	/**
	 * Generates the instructions of the stored scenario again.
	 */
	private void doRegenerate(UserRequest ureq) {
		if (!ScenarioResolver.hasStoredScenario(config)) {
			update();
			return;
		}
		InstructionGeneration.generate(config);
		update();
		fireEvent(ureq, Event.CHANGED_EVENT);
	}
}
