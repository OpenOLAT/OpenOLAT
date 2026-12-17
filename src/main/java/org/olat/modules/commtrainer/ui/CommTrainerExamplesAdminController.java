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

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.emptystate.EmptyStateConfig;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FlexiTableElement;
import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.core.gui.components.form.flexible.impl.Form;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.form.flexible.impl.FormLayoutContainer;
import org.olat.core.gui.components.form.flexible.impl.elements.table.DefaultFlexiColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableDataModelFactory;
import org.olat.core.gui.components.form.flexible.impl.elements.table.SelectionEvent;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.generic.closablewrapper.CloseableModalController;
import org.olat.core.gui.control.generic.modal.DialogBoxController;
import org.olat.core.gui.control.generic.modal.DialogBoxUIFactory;
import org.olat.core.gui.media.StringMediaResource;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.manager.ScenarioExamples;
import org.olat.modules.commtrainer.manager.ScenarioFinding;
import org.olat.modules.commtrainer.manager.ScenarioExamples.ExampleDescriptor;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.ui.CommTrainerExamplesTableModel.ExampleCols;
import org.olat.modules.commtrainer.ui.CommTrainerExamplesTableModel.ExampleRow;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The examples of scenarios in the administration of the Communication
 * Trainer ({@link ScenarioExamples}): the list with the state of each
 * example, the upload of a Markdown file, the download and the deletion of
 * an example, and the restore of the examples of the release. Each action
 * applies at once and leaves a line in the audit log, without the content
 * of a file. The part shares the form of {@link CommTrainerAdminController}.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerExamplesAdminController extends FormBasicController {

	private static final String CMD_DOWNLOAD = "download";
	private static final String CMD_DELETE = "delete";

	private FormLink uploadLink;
	private FormLink restoreLink;
	private FlexiTableElement tableEl;
	private CommTrainerExamplesTableModel tableModel;

	private CloseableModalController cmc;
	private CommTrainerExampleUploadController uploadCtrl;
	private DialogBoxController confirmDeleteCtrl;
	private DialogBoxController confirmRestoreCtrl;

	@Autowired
	private ScenarioExamples scenarioExamples;
	@Autowired
	private CommunicationModels communicationModels;

	public CommTrainerExamplesAdminController(UserRequest ureq, WindowControl wControl, Form rootForm) {
		super(ureq, wControl, LAYOUT_BAREBONE, null, rootForm);
		initForm(ureq);
		loadModel();
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		FormLayoutContainer headCont = uifactory.addDefaultFormLayout("examples_head", null, formLayout);
		headCont.setFormTitle(translate("admin.examples.title"));
		headCont.setFormDescription(translate("admin.examples.description"));
		FormLayoutContainer toolsCont = uifactory.addButtonsFormLayout("examples_tools", null, headCont);
		uploadLink = uifactory.addFormLink("admin.examples.upload", toolsCont, Link.BUTTON);
		uploadLink.setIconLeftCSS("o_icon o_icon_upload");
		uploadLink.setElementCssClass("o_sel_commtrainer_admin_example_upload");
		restoreLink = uifactory.addFormLink("admin.examples.restore", toolsCont, Link.BUTTON);
		restoreLink.setIconLeftCSS("o_icon o_icon_reset");
		restoreLink.setElementCssClass("o_sel_commtrainer_admin_example_restore");

		FlexiTableColumnModel columnsModel = FlexiTableDataModelFactory.createFlexiTableColumnModel();
		for (ExampleCols col : ExampleCols.values()) {
			columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(col));
		}
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel("admin.examples.download",
				translate("admin.examples.download"), CMD_DOWNLOAD));
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel("admin.examples.delete",
				translate("admin.examples.delete"), CMD_DELETE));
		tableModel = new CommTrainerExamplesTableModel(columnsModel);
		tableEl = uifactory.addTableElement(getWindowControl(), "examples", tableModel, 100, false, getTranslator(), formLayout);
		tableEl.setElementCssClass("o_sel_commtrainer_admin_examples");
		tableEl.setCustomizeColumns(false);
		tableEl.setNumOfRowsEnabled(false);
		tableEl.setEmptyStateConfig(EmptyStateConfig.builder()
				.withIconCss("o_icon_file")
				.withMessageI18nKey("admin.examples.empty")
				.build());
	}

	/**
	 * Reads the examples again: the languages and the models of the instance
	 * decide which examples are usable.
	 */
	public void loadModel() {
		List<ExampleRow> rows = new ArrayList<>();
		for (ExampleDescriptor example : scenarioExamples.list()) {
			rows.add(toRow(example));
		}
		tableModel.setRows(rows);
		tableEl.reset(true, true, true);
	}

	private ExampleRow toRow(ExampleDescriptor example) {
		CommunicationModel model = communicationModels.getModel(example.modelKey());
		String modelName = model == null ? example.modelKey() : model.getName(getLocale());
		String language = CommTrainerScenarioView.languageName(example.language(), getLocale());
		String medium = null;
		if (example.medium() == CommTrainerMedium.EMAIL) {
			medium = translate("channel.email");
		} else if (example.medium() == CommTrainerMedium.CHAT) {
			medium = translate("admin.examples.medium.chat");
		}
		String status;
		if (example.usable()) {
			status = translate("admin.examples.usable.yes");
		} else if (example.finding() != null) {
			status = findingText(example.finding());
		} else {
			status = translate("admin.examples.usable.no");
		}
		return new ExampleRow(example.fileName(), example.title(), modelName, language, medium, status);
	}

	/**
	 * @return The finding as plain text, the table escapes it
	 */
	private String findingText(ScenarioFinding finding) {
		String message = translate(finding.messageKey(), finding.argsArray());
		String label = finding.field() == null ? null
				: getTranslator().translate("field." + finding.field(), null, 0, true);
		return label == null ? message : label + ": " + message;
	}

	@Override
	protected void event(UserRequest ureq, Controller source, Event event) {
		if (source == uploadCtrl) {
			if (event == Event.DONE_EVENT) {
				doUploaded(uploadCtrl.getAddedFileName());
			}
			cmc.deactivate();
			cleanUp();
		} else if (source == confirmDeleteCtrl) {
			if (DialogBoxUIFactory.isYesEvent(event) && confirmDeleteCtrl.getUserObject() instanceof ExampleRow row) {
				doDelete(row);
			}
		} else if (source == confirmRestoreCtrl) {
			if (DialogBoxUIFactory.isYesEvent(event)) {
				doRestore();
			}
		} else if (source == cmc) {
			cleanUp();
		}
		super.event(ureq, source, event);
	}

	private void cleanUp() {
		removeAsListenerAndDispose(uploadCtrl);
		removeAsListenerAndDispose(cmc);
		uploadCtrl = null;
		cmc = null;
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if (source == uploadLink) {
			doOpenUpload(ureq);
		} else if (source == restoreLink) {
			doConfirmRestore(ureq);
		} else if (source == tableEl && event instanceof SelectionEvent se) {
			ExampleRow row = tableModel.getObject(se.getIndex());
			if (row != null && CMD_DOWNLOAD.equals(se.getCommand())) {
				doDownload(ureq, row);
			} else if (row != null && CMD_DELETE.equals(se.getCommand())) {
				doConfirmDelete(ureq, row);
			}
		}
		super.formInnerEvent(ureq, source, event);
	}

	@Override
	protected void formOK(UserRequest ureq) {
		// the "Save" of the administration does not change the examples
	}

	private void doOpenUpload(UserRequest ureq) {
		if (guardModalController(uploadCtrl)) {
			return;
		}
		uploadCtrl = new CommTrainerExampleUploadController(ureq, getWindowControl());
		listenTo(uploadCtrl);
		cmc = new CloseableModalController(getWindowControl(), translate("close"), uploadCtrl.getInitialComponent(),
				true, translate("admin.examples.upload"));
		listenTo(cmc);
		cmc.activate();
	}

	private void doUploaded(String fileName) {
		// the name passed the rule of the file names: no line break, no markup
		logAudit("Communication Trainer example added or replaced: " + fileName);
		loadModel();
		showInfo("admin.examples.uploaded", StringHelper.escapeHtml(fileName));
	}

	private void doDownload(UserRequest ureq, ExampleRow row) {
		Optional<byte[]> content = scenarioExamples.read(row.fileName());
		if (content.isEmpty()) {
			showWarning("admin.examples.not.found");
			loadModel();
			return;
		}
		StringMediaResource resource = new StringMediaResource();
		resource.setContentType("text/markdown;charset=utf-8");
		resource.setEncoding("UTF-8");
		resource.setData(new String(content.get(), StandardCharsets.UTF_8));
		resource.setDownloadable(true, row.fileName());
		ureq.getDispatchResult().setResultingMediaResource(resource);
	}

	private void doConfirmDelete(UserRequest ureq, ExampleRow row) {
		String text = translate("admin.examples.delete.confirm", StringHelper.escapeHtml(row.title()),
				StringHelper.escapeHtml(row.fileName()));
		confirmDeleteCtrl = activateYesNoDialog(ureq, translate("admin.examples.delete"), text, confirmDeleteCtrl);
		confirmDeleteCtrl.setUserObject(row);
	}

	private void doDelete(ExampleRow row) {
		if (scenarioExamples.delete(row.fileName())) {
			logAudit("Communication Trainer example deleted: " + row.fileName());
			showInfo("admin.examples.deleted");
		} else {
			showWarning("admin.examples.not.found");
		}
		loadModel();
	}

	private void doConfirmRestore(UserRequest ureq) {
		String text = translate("admin.examples.restore.confirm",
				Integer.toString(ScenarioExamples.RELEASE_EXAMPLES.size()));
		confirmRestoreCtrl = activateYesNoDialog(ureq, translate("admin.examples.restore"), text, confirmRestoreCtrl);
	}

	private void doRestore() {
		int written = scenarioExamples.restoreReleaseExamples();
		logAudit("Communication Trainer examples of the release restored: " + written + " of "
				+ ScenarioExamples.RELEASE_EXAMPLES.size());
		loadModel();
		if (written == ScenarioExamples.RELEASE_EXAMPLES.size()) {
			showInfo("admin.examples.restored", Integer.toString(written));
		} else {
			showError("examples.error.unreadable");
		}
	}
}
