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
package org.olat.course.nodes.commtrainer.ui;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import org.olat.basesecurity.OrganisationService;
import org.olat.core.commons.fullWebApp.LayoutMain3ColsPreviewController;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.Component;
import org.olat.core.gui.components.emptystate.EmptyStateConfig;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.form.flexible.impl.FormLayoutContainer;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.components.panel.IconPanelLabelTextContent;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.id.Organisation;
import org.olat.core.id.Roles;
import org.olat.core.util.StringHelper;
import org.olat.core.util.Util;
import org.olat.course.editor.CourseNodeReferenceProvider;
import org.olat.course.nodes.form.FormManager;
import org.olat.course.nodes.form.ui.FormConfigController;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.ceditor.DataStorage;
import org.olat.modules.commtrainer.manager.CommunicationModelForms;
import org.olat.modules.commtrainer.manager.InstructionGeneration;
import org.olat.modules.commtrainer.manager.RubricFormBuilder;
import org.olat.modules.commtrainer.manager.ScenarioResolver;
import org.olat.modules.commtrainer.manager.ScenarioResolver.Origin;
import org.olat.modules.commtrainer.manager.ScenarioResolver.ResolvedScenario;
import org.olat.modules.commtrainer.manager.ScenarioRubric;
import org.olat.modules.commtrainer.manager.ScenarioRubric.Reading;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.ui.CommTrainerEvaluationSettingsController;
import org.olat.modules.commtrainer.ui.CommTrainerFormSelection;
import org.olat.modules.commtrainer.ui.CommTrainerRunController;
import org.olat.modules.forms.EvaluationFormManager;
import org.olat.modules.forms.handler.EvaluationFormResource;
import org.olat.modules.forms.model.xml.Form;
import org.olat.modules.forms.ui.EvaluationFormExecutionController;
import org.olat.repository.RepositoryCoachCandidates;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryStatusEnum;
import org.olat.repository.RepositoryManager;
import org.olat.repository.RepositoryService;
import org.olat.repository.handlers.RepositoryHandler;
import org.olat.repository.handlers.RepositoryHandlerFactory;
import org.olat.repository.ui.EmptyScreenData;
import org.olat.repository.ui.RepositoryEntryReferenceController;
import org.olat.repository.ui.RepositoryEntryReferenceProvider.ReferenceContentProvider;
import org.olat.repository.ui.RepositoryEntrySelectionController;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The tab "Evaluation" of the course editor: the form with the rubric of the
 * evaluation. The Author selects, creates, imports, replaces, edits and
 * previews the form with the {@link RepositoryEntryReferenceController}, as
 * in the course element "Form" ({@link FormConfigController}); the
 * controller enforces the access rights of the Author.
 * <p>
 * A selected form is stored at once. If its rubric fits, its criteria are
 * copied into the stored scenario ({@link ScenarioRubric}); else the tab
 * lists what to change in the form. "Update from form" copies a changed
 * rubric again. Without a form, the Author creates one from the criteria of
 * the scenario with one click ({@link RubricFormBuilder}). The settings of
 * the criteria are edited below this form, in the section "Evaluation and
 * feedback" ({@link CommTrainerEvaluationSettingsController}), which the
 * edit controller adds for a usable form ({@link #isFormUsable()}).
 * <p>
 * The form can be replaced at any time: a stored run keeps the copy of the
 * criteria that it was scored with, the form keeps no result of the trainer.
 * <p>
 * A form selected before the course element has a scenario is only
 * referenced: the dialog "Create scenario" of the tab "Scenario" offers it
 * and takes the snapshot of its rubric. The dialog uses the form selection
 * of this tab ({@link #createFormSelection(UserRequest, WindowControl)}) and
 * sets the form of the new scenario through the same path as a selection in
 * this tab ({@link #selectForm(UserRequest, RepositoryEntry)}).
 * <p>
 * Each change of the configuration in this tab fires
 * {@link Event#CHANGED_EVENT}.
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerEvaluationConfigController extends FormBasicController implements ReferenceContentProvider,
		CommTrainerFormSelection {

	private FormLink updateLink;
	private FormLink createFromCriteriaLink;
	private final IconPanelLabelTextContent iconPanelContent;
	private final RepositoryEntryReferenceController referenceCtrl;
	private final RubricFormReferenceProvider referenceProvider;
	private LayoutMain3ColsPreviewController previewCtrl;

	private final ModuleConfiguration config;
	private final RepositoryEntry courseEntry;
	private final Roles roles;
	private RepositoryEntry formEntry;
	/** The rubric of the selected form, <code>null</code> without form */
	private Reading reading;
	@Autowired
	private FormManager formManager;
	@Autowired
	private RepositoryService repositoryService;
	@Autowired
	private RepositoryManager repositoryManager;
	@Autowired
	private OrganisationService organisationService;
	@Autowired
	private EvaluationFormManager evaluationFormManager;
	@Autowired
	private RepositoryHandlerFactory repositoryHandlerFactory;
	@Autowired
	private CommunicationModelForms communicationModelForms;

	/**
	 * @param config The module configuration of the course element in the
	 *        course editor
	 * @param courseEntry The course, for the organisations of a new form and
	 *        the preview
	 */
	public CommTrainerEvaluationConfigController(UserRequest ureq, WindowControl wControl, ModuleConfiguration config,
			RepositoryEntry courseEntry) {
		super(ureq, wControl, "comm_trainer_evaluation_config",
				Util.createPackageTranslator(CommTrainerRunController.class, ureq.getLocale(),
						Util.createPackageTranslator(FormConfigController.class, ureq.getLocale())));
		this.config = config;
		this.courseEntry = courseEntry;
		this.roles = ureq.getUserSession().getRoles();
		String softkey = ScenarioRubric.getFormSoftkey(config);
		if (softkey != null) {
			formEntry = repositoryManager.lookupRepositoryEntryBySoftkey(softkey, false);
		}

		iconPanelContent = new IconPanelLabelTextContent("content");
		EmptyStateConfig emptyStateConfig = EmptyStateConfig.builder()
				.withMessageTranslated(translate("no.form.resource.selected"))
				.withHintTranslated(translate("evaluation.form.none.hint"))
				.withIconCss("o_icon o_FileResource-FORM_icon")
				.withPrimaryButton("o_icon_search o_sel_form_choose_repofile", "select", null)
				.withSecondaryButton("o_icon_add", "create", null, "create")
				.withSecondaryButton("o_icon_import", "import", null, "import")
				.build();
		List<Organisation> defaultOrganisations = repositoryService.getOrganisations(courseEntry);
		referenceProvider = new RubricFormReferenceProvider(repositoryService,
				List.of(EvaluationFormResource.TYPE_NAME), defaultOrganisations, emptyStateConfig,
				translate("edit.choose.evaluation.form"), this);
		referenceCtrl = new RepositoryEntryReferenceController(ureq, wControl, formEntry, referenceProvider);
		listenTo(referenceCtrl);

		initForm(ureq);
		readRubric();
		updateUI();
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		setFormTitle("evaluation.form.title");
		setFormDescription("evaluation.form.intro");

		FormLayoutContainer buttonsCont = uifactory.addButtonsFormLayout("buttons", null, formLayout);
		updateLink = uifactory.addFormLink("evaluation.form.update", buttonsCont, Link.BUTTON);
		updateLink.setIconLeftCSS("o_icon o_icon-fw o_icon_refresh");
		updateLink.setElementCssClass("o_sel_commtrainer_rubric_update");
		createFromCriteriaLink = uifactory.addFormLink("evaluation.form.create.criteria", buttonsCont, Link.BUTTON);
		createFromCriteriaLink.setIconLeftCSS("o_icon o_icon-fw o_icon_add");
		createFromCriteriaLink.setElementCssClass("o_sel_commtrainer_rubric_create");

		flc.put("reference", referenceCtrl.getInitialComponent());
	}

	/**
	 * Reads the rubric of the selected form: the course editor shows the
	 * current state of the form, the conversation never reads it.
	 */
	private void readRubric() {
		reading = formEntry == null ? null : ScenarioRubric.read(loadForm(formEntry));
	}

	/**
	 * Shows the findings of the rubric or the state of the snapshot.
	 */
	private void updateUI() {
		String warning = null;
		if (formEntry == null) {
			if (ScenarioRubric.getFormSoftkey(config) != null) {
				warning = translate("evaluation.form.deleted");
			}
		} else if (formEntry.getEntryStatus() == RepositoryEntryStatusEnum.deleted
				|| formEntry.getEntryStatus() == RepositoryEntryStatusEnum.trash) {
			warning = translate("evaluation.form.deleted");
		} else if (!reading.isUsable()) {
			warning = CommTrainerFormSelection.unusableWarning(getTranslator(), reading);
		} else if (!ScenarioRubric.isSnapshotCurrent(config, formEntry.getSoftkey(), reading)) {
			warning = translate("evaluation.form.changed");
		}
		flc.setFormWarning(warning);

		updateLink.setVisible(formEntry != null);
		updateLink.setEnabled(reading != null && reading.isUsable());
		createFromCriteriaLink.setVisible(formEntry == null && canCreateFromCriteria());

		List<IconPanelLabelTextContent.LabelText> labelTexts = new ArrayList<>(2);
		if (reading != null && reading.isUsable()) {
			labelTexts.add(new IconPanelLabelTextContent.LabelText(translate("evaluation.form.criteria"),
					String.valueOf(reading.criteria().size())));
		}
		iconPanelContent.setLabelTexts(labelTexts);
	}

	private boolean canCreateFromCriteria() {
		CommTrainerScenario scenario = ScenarioResolver.resolve(config).scenario();
		RepositoryHandler handler = repositoryHandlerFactory.getRepositoryHandler(EvaluationFormResource.TYPE_NAME);
		return scenario != null && scenario.criteria() != null && !scenario.criteria().isEmpty()
				&& handler.supportCreate(getIdentity(), roles);
	}

	/**
	 * @return The form, <code>null</code> if it cannot be read
	 */
	private Form loadForm(RepositoryEntry entry) {
		try {
			return evaluationFormManager.loadForm(entry);
		} catch (RuntimeException e) {
			logWarn("Communication Trainer: the form of the evaluation cannot be read: " + entry.getKey(), e);
			return null;
		}
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if (source == updateLink) {
			doUpdateFromForm(ureq);
		} else if (source == createFromCriteriaLink) {
			doCreateFromCriteria(ureq);
		}
		super.formInnerEvent(ureq, source, event);
	}

	@Override
	protected void event(UserRequest ureq, Controller source, Event event) {
		if (source == referenceCtrl) {
			if (event == RepositoryEntryReferenceController.SELECTION_EVENT) {
				doSelectForm(ureq, referenceCtrl.getRepositoryEntry());
			} else if (event == RepositoryEntryReferenceController.PREVIEW_EVENT) {
				doPreviewForm(ureq);
			}
		} else if (source == previewCtrl) {
			cleanUp();
		}
		super.event(ureq, source, event);
	}

	private void cleanUp() {
		removeAsListenerAndDispose(previewCtrl);
		previewCtrl = null;
	}

	@Override
	protected void formOK(UserRequest ureq) {
		//
	}

	/**
	 * Stores the selected form and, if its rubric fits, the snapshot of its
	 * criteria.
	 */
	private void doSelectForm(UserRequest ureq, RepositoryEntry newFormEntry) {
		if (applyForm(ureq, newFormEntry)) {
			fireEvent(ureq, Event.CHANGED_EVENT);
		}
	}

	/**
	 * Selects the form of a new scenario, the path of a selection in this
	 * tab: the reference and the snapshot of the
	 * rubric. Fires no event: the caller fires the change of the course
	 * element.
	 *
	 * @param newFormEntry The form
	 * @return true if the form is selected, false if the course element
	 *         keeps its form
	 */
	boolean selectForm(UserRequest ureq, RepositoryEntry newFormEntry) {
		if (newFormEntry == null) {
			return false;
		}
		referenceCtrl.setRepositoryEntry(ureq, newFormEntry);
		return applyForm(ureq, newFormEntry);
	}

	private boolean applyForm(UserRequest ureq, RepositoryEntry newFormEntry) {
		if (newFormEntry == null) {
			return false;
		}
		formEntry = newFormEntry;
		ScenarioRubric.setFormReference(config, newFormEntry.getSoftkey());
		readRubric();
		if (reading.isUsable()) {
			storeSnapshot();
		}
		updateUI();
		return true;
	}

	/**
	 * @return The selected form, <code>null</code> without one
	 */
	@Override
	public RepositoryEntry getFormEntry() {
		return formEntry;
	}

	/**
	 * @return true if the selected form exists and its rubric fits: the
	 *         section "Evaluation and feedback" is shown below
	 */
	boolean isFormUsable() {
		return formEntry != null && formEntry.getEntryStatus() != RepositoryEntryStatusEnum.deleted
				&& formEntry.getEntryStatus() != RepositoryEntryStatusEnum.trash
				&& reading != null && reading.isUsable();
	}

	/**
	 * @return A new form selection of this tab, in the dialog of
	 *         {@link RepositoryEntryReferenceController}: the same table, the
	 *         same texts and the same access rules
	 */
	@Override
	public RepositoryEntrySelectionController createFormSelection(UserRequest ureq, WindowControl wControl) {
		List<String> resourceTypes = referenceProvider.getResourceTypes();
		String tableId = "re-selection-v1-" + resourceTypes.get(0);
		return new RepositoryEntrySelectionController(ureq, wControl, tableId, resourceTypes,
				referenceProvider.getDefaultOrganisations(), referenceProvider);
	}

	/**
	 * @return The title of the dialog of the form selection
	 */
	@Override
	public String getFormSelectionTitle() {
		return referenceProvider.getSelectionTitle();
	}

	private void doUpdateFromForm(UserRequest ureq) {
		if (formEntry == null) {
			return;
		}
		readRubric();
		boolean stored = reading.isUsable() && storeSnapshot();
		updateUI();
		if (stored) {
			showInfo("evaluation.form.updated");
			fireEvent(ureq, Event.CHANGED_EVENT);
		}
	}

	/**
	 * The snapshot changes the scenario: the store generates the
	 * instructions again. The tab "AI prompts" shows a failed generation. A
	 * course element without scenario keeps only the reference to the form:
	 * the dialog "Create scenario" takes the snapshot.
	 *
	 * @return true if the snapshot is stored
	 */
	private boolean storeSnapshot() {
		ResolvedScenario resolved = ScenarioResolver.resolve(config);
		CommTrainerScenario scenario = resolved.scenario();
		if (resolved.origin() == Origin.MISSING) {
			return false;
		} else if (!resolved.isAvailable()) {
			showError("config.scenario.error");
			return false;
		}
		ScenarioRubric.storeSnapshot(config, scenario, formEntry.getSoftkey(), reading);
		return true;
	}

	/**
	 * Creates a form with a rubric of the criteria of the scenario
	 * ({@link CommunicationModelForms#createForm(org.olat.core.id.Identity, String, List, Organisation, String, java.util.Locale)}),
	 * then selects it. A scenario that fails the checks of the editor or the
	 * input guard gets no form: the form shows the names and the level texts
	 * of the criteria as they are.
	 */
	private void doCreateFromCriteria(UserRequest ureq) {
		CommTrainerScenario scenario = ScenarioResolver.resolve(config).scenario();
		if (scenario == null || scenario.criteria() == null || scenario.criteria().isEmpty() || formEntry != null) {
			return;
		}
		if (!InstructionGeneration.check(scenario).isEmpty()) {
			showError("evaluation.form.create.error");
			return;
		}
		String title = StringHelper.containsNonWhitespace(scenario.title())
				? translate("evaluation.form.name", scenario.title())
				: translate("evaluation.form.name.default");
		RepositoryEntry newFormEntry = communicationModelForms.createForm(getIdentity(), title, scenario.criteria(),
				formOrganisation(), scenario.language(), getLocale());
		referenceCtrl.setRepositoryEntry(ureq, newFormEntry);
		doSelectForm(ureq, newFormEntry);
	}

	/**
	 * @return The first organisation of the course, else the default
	 *         organisation
	 */
	@Override
	public Organisation formOrganisation() {
		List<Organisation> organisations = repositoryService.getOrganisations(courseEntry);
		return organisations.isEmpty() ? organisationService.getDefaultOrganisation() : organisations.get(0);
	}

	private void doPreviewForm(UserRequest ureq) {
		if (formEntry == null) {
			return;
		}
		File formFile = formManager.getFormFile(formEntry);
		DataStorage storage = formManager.loadStorage(formEntry);
		Controller controller = new EvaluationFormExecutionController(ureq, getWindowControl(), formFile, storage,
				new RepositoryCoachCandidates(courseEntry), EvaluationFormExecutionController.defaultEmptyState().build());
		previewCtrl = new LayoutMain3ColsPreviewController(ureq, getWindowControl(), null,
				controller.getInitialComponent(), null);
		previewCtrl.addDisposableChildController(controller);
		previewCtrl.activate();
		listenTo(previewCtrl);
	}

	@Override
	public Component getContent(RepositoryEntry repositoryEntry) {
		return iconPanelContent;
	}

	@Override
	public void refresh(Component cmp, RepositoryEntry repositoryEntry) {
		// updateUI() sets the content on each change
	}

	/**
	 * The reference provider of the form course element: a new form only
	 * without a form, a replacement only without stored evaluations, the
	 * selection dialog with the texts of forms.
	 */
	private class RubricFormReferenceProvider extends CourseNodeReferenceProvider {

		public RubricFormReferenceProvider(RepositoryService repositoryService, List<String> resourceTypes,
				List<Organisation> defaultOrganisations, EmptyStateConfig emptyStateConfig, String selectionTitle,
				ReferenceContentProvider referenceContentProvider) {
			super(repositoryService, resourceTypes, defaultOrganisations, emptyStateConfig, selectionTitle,
					referenceContentProvider);
		}

		@Override
		public boolean canCreate() {
			return formEntry == null;
		}

		@Override
		public boolean useNewSelectionDialog() {
			return true;
		}

		@Override
		public String getMyTabLabel() {
			return translate("my.forms");
		}

		@Override
		public EmptyScreenData getEmptyScreenDataForNoEntriesYet() {
			return new EmptyScreenData("o_FileResource-FORM_icon", translate("select.no.form.yet"),
					translate("select.no.form.yet.hint"));
		}

		@Override
		public EmptyScreenData getEmptyScreenDataForNoEntriesInView() {
			return new EmptyScreenData("o_FileResource-FORM_icon", translate("select.no.forms.in.view"),
					translate("select.no.forms.in.view.hint"));
		}

		@Override
		public String getEnterSearchTermMessage() {
			return translate("select.enter.search.term");
		}
	}
}
