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
 * frentix GmbH, https://www.frentix.com
 * <p>
 */
package org.olat.modules.commtrainer.ui;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FileElement;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormLayoutContainer;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.manager.ScenarioExamples;
import org.olat.modules.commtrainer.manager.ScenarioFinding;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Uploads a Markdown file as an example of scenarios, in a modal dialog.
 * {@link ScenarioExamples#add(String, byte[])} checks the file name and the
 * content; the dialog lists its findings and stays open. A stored example
 * fires {@link Event#DONE_EVENT}.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerExampleUploadController extends FormBasicController {

	private FileElement fileEl;

	private String addedFileName;

	@Autowired
	private ScenarioExamples scenarioExamples;

	public CommTrainerExampleUploadController(UserRequest ureq, WindowControl wControl) {
		super(ureq, wControl);
		initForm(ureq);
	}

	/**
	 * @return The file name of the stored example, <code>null</code> before
	 */
	public String getAddedFileName() {
		return addedFileName;
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		fileEl = uifactory.addFileElement(getWindowControl(), getIdentity(), "admin.examples.upload.file", formLayout);
		String maxKB = Integer.toString(ScenarioMarkdown.MAX_BYTES / 1024);
		fileEl.setMaxUploadSizeKB(ScenarioMarkdown.MAX_BYTES / 1024, ScenarioMarkdown.MSG_SIZE, new String[] { maxKB });
		fileEl.setExampleKey("admin.examples.upload.example", new String[] { maxKB });
		fileEl.setElementCssClass("o_sel_commtrainer_admin_example_file");
		fileEl.setMandatory(true, "form.legende.mandatory");

		FormLayoutContainer buttonsCont = uifactory.addButtonsFormLayout("buttons", null, formLayout);
		uifactory.addFormSubmitButton("admin.examples.upload", buttonsCont);
		uifactory.addFormCancelButton("cancel", buttonsCont, ureq, getWindowControl());
	}

	@Override
	protected boolean validateFormLogic(UserRequest ureq) {
		boolean allOk = super.validateFormLogic(ureq);
		fileEl.clearError();
		if (fileEl.getUploadFile() == null) {
			fileEl.setErrorKey("form.legende.mandatory");
			allOk = false;
		}
		return allOk;
	}

	@Override
	protected void formOK(UserRequest ureq) {
		String fileName = fileEl.getUploadFileName();
		List<ScenarioFinding> findings = add(fileName, fileEl.getUploadFile());
		fileEl.reset();
		if (findings.isEmpty()) {
			addedFileName = fileName;
			fireEvent(ureq, Event.DONE_EVENT);
		} else {
			fileEl.setErrorKey("admin.examples.upload.refused", findingsList(findings));
		}
	}

	private List<ScenarioFinding> add(String fileName, File file) {
		if (file == null || file.length() > ScenarioMarkdown.MAX_BYTES) {
			return List.of(ScenarioFinding.of(null, ScenarioMarkdown.MSG_SIZE, Integer.valueOf(ScenarioMarkdown.MAX_BYTES / 1024)));
		}
		try {
			return scenarioExamples.add(fileName, Files.readAllBytes(file.toPath()));
		} catch (IOException e) {
			// no detail of the file in the log
			logWarn("Communication Trainer: the uploaded example cannot be read", null);
			return List.of(ScenarioFinding.of(null, ScenarioExamples.MSG_UNREADABLE));
		}
	}

	/**
	 * @return The findings as a HTML list, each with the label of its field.
	 *         The arguments come from the file: they are escaped.
	 */
	private String findingsList(List<ScenarioFinding> findings) {
		StringBuilder sb = new StringBuilder("<ul>");
		for (ScenarioFinding finding : findings) {
			String[] args = Arrays.stream(finding.argsArray()).map(StringHelper::escapeHtml).toArray(String[]::new);
			sb.append("<li>");
			String label = finding.field() == null ? null
					: getTranslator().translate("field." + finding.field(), null, 0, true);
			if (label != null) {
				sb.append(StringHelper.escapeHtml(label)).append(": ");
			}
			sb.append(translate(finding.messageKey(), args)).append("</li>");
		}
		return sb.append("</ul>").toString();
	}
}
