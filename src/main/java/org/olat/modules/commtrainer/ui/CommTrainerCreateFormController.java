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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.core.gui.components.form.flexible.elements.SingleSelection;
import org.olat.core.gui.components.form.flexible.impl.Form;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.components.util.SelectionValues;
import org.olat.core.gui.components.util.SelectionValues.SelectionValue;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.generic.closablewrapper.FooterModalController;
import org.olat.core.gui.control.generic.wizard.StepFormBasicController;
import org.olat.core.gui.control.generic.wizard.StepsEvent;
import org.olat.core.gui.control.generic.wizard.StepsRunContext;
import org.olat.core.id.Roles;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.manager.CommunicationModelForms;
import org.olat.modules.commtrainer.manager.ScenarioRubric;
import org.olat.modules.commtrainer.manager.ScenarioCreation.Source;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.StepId;
import org.olat.modules.commtrainer.ui.ScenarioCreateContext.Way;
import org.olat.modules.forms.handler.EvaluationFormResource;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryStatusEnum;
import org.olat.repository.controllers.ReferencableEntriesSearchController;
import org.olat.repository.handlers.RepositoryHandler;
import org.olat.repository.handlers.RepositoryHandlerFactory;
import org.olat.repository.ui.RepositoryEntrySelectionController;
import org.olat.user.UserManager;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The step "Evaluation form" of the wizard "Create scenario". For a model
 * of OpenOlat the forms of the model in the language that the Author may
 * reference ({@link CommunicationModelForms#findForms}), the creation of
 * the form of the model, and the form selection of the tab "Evaluation";
 * for the user defined model the form selection, the creation of a form
 * from the criteria of the file or the example, and "Select later". The
 * form of the course element is always a choice, but it is preselected
 * only for the user defined model or when it is the form of the chosen
 * model and language ({@link ScenarioCreateContext#preselectedFormChoice});
 * a form that cannot be replaced (stored evaluations) stays the form.
 * <p>
 * The step stores the choice in the context; the review creates a new form
 * on "Finish".
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerCreateFormController extends StepFormBasicController {

	private SingleSelection formEl;
	private FormLink searchLink;

	private FooterModalController footerCmc;
	private RepositoryEntrySelectionController selectionCtrl;

	private final Roles roles;
	private final ScenarioCreateContext context;
	private final CommTrainerFormSelection evaluationCtrl;
	/** The forms of the step by the key of their choice */
	private final Map<String, RepositoryEntry> formChoices = new LinkedHashMap<>();

	@Autowired
	private UserManager userManager;
	@Autowired
	private CommunicationModelForms communicationModelForms;
	@Autowired
	private RepositoryHandlerFactory repositoryHandlerFactory;

	public CommTrainerCreateFormController(UserRequest ureq, WindowControl wControl, Form rootForm,
			StepsRunContext runContext) {
		super(ureq, wControl, rootForm, runContext, LAYOUT_VERTICAL, null);
		roles = ureq.getUserSession().getRoles();
		context = (ScenarioCreateContext)getFromRunContext(ScenarioCreateContext.KEY);
		evaluationCtrl = context.getEvaluationCtrl();
		initForm(ureq);
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		setFormTitle(StepId.FORM.i18nKey());
		updateFormStep();
	}

	/**
	 * The choices of the step, built again after a search. A form that
	 * cannot be replaced stays the form; else the found forms, the form of
	 * the course element, the form of the last search, the creation of a
	 * form and "Select later".
	 */
	private void updateFormStep() {
		if (formEl != null) {
			flc.remove(formEl);
			formEl = null;
		}
		if (searchLink != null) {
			flc.remove(searchLink);
			searchLink = null;
		}
		setFormDescription(null);
		setFormInfo(null);
		formChoices.clear();

		Source source = context.source();
		if (source == null) {
			return;
		}

		RepositoryEntry current = currentForm();

		CommunicationModel model = source.model();
		List<RepositoryEntry> found = model.isCustom() ? List.of()
				: communicationModelForms.findForms(model, source.language(), getIdentity(), roles);
		List<RepositoryEntry> forms = new ArrayList<>(found);
		addIfMissing(forms, current);
		addIfMissing(forms, context.getSearchedForm());

		SelectionValues formSV = new SelectionValues();
		for (RepositoryEntry form : forms) {
			String key = ScenarioCreateContext.FORM_PREFIX + form.getKey();
			formChoices.put(key, form);
			String title = form.equals(current) ? translate("scenario.create.form.current", form.getDisplayname())
					: form.getDisplayname();
			formSV.add(new SelectionValue(key, title, formDescription(form)));
		}
		boolean canCreate = canCreateForm();
		boolean createModelForm = canCreate && !model.isCustom() && model.hasCriteria(source.language());
		if (createModelForm) {
			formSV.add(new SelectionValue(ScenarioCreateContext.FORM_CREATE, translate("scenario.create.form.create"),
					translate("scenario.create.form.create.desc")));
		}
		CommTrainerScenario own = source.scenario();
		Way way = context.getWay();
		if (canCreate && model.isCustom() && (way == Way.IMPORT || way == Way.EXAMPLE)
				&& own != null && own.criteria() != null && !own.criteria().isEmpty()) {
			String key = way == Way.IMPORT ? "scenario.create.form.create.file" : "scenario.create.form.create.example";
			formSV.add(new SelectionValue(ScenarioCreateContext.FORM_CREATE_CRITERIA, translate(key), null));
		}
		if (current == null && (model.isCustom() || (found.isEmpty() && !createModelForm))) {
			formSV.add(new SelectionValue(ScenarioCreateContext.FORM_LATER, translate("scenario.create.form.later"),
					translate("scenario.create.form.later.desc")));
		}
		if (!model.isCustom() && found.isEmpty()) {
			setFormInfo(createModelForm ? "scenario.create.form.none" : "scenario.create.form.none.search");
		}

		if (!formSV.isEmpty()) {
			// cards next to each other that wrap, as the examples
			formEl = uifactory.addCardSingleSelectHorizontal("form", "scenario.create.form.choice", flc, formSV);
			formEl.setElementCssClass("o_sel_commtrainer_create_form");
			// titles, references and names of forms are content: plain text
			formEl.setEscapeHtml(true);
			formEl.setMandatory(true);
			formEl.setFocus(true);
			RepositoryEntry searched = context.getSearchedForm();
			String selected = preselection(formSV, searched, current, found, createModelForm, model, source.language());
			if (selected != null) {
				formEl.select(selected, true);
			}
		}
		searchLink = uifactory.addFormLink("scenario.create.form.search", flc, Link.BUTTON);
		searchLink.setIconLeftCSS("o_icon o_icon-fw o_icon_search");
		searchLink.setElementCssClass("o_sel_commtrainer_create_form_search");
	}

	/**
	 * @return The choice of an earlier visit of the step if it is still a
	 *         choice, else the preselection of the model and the language
	 */
	private String preselection(SelectionValues formSV, RepositoryEntry searched, RepositoryEntry current,
			List<RepositoryEntry> found, boolean createModelForm, CommunicationModel model, String language) {
		String earlier = context.getFormChoice();
		if (earlier != null && formSV.containsKey(earlier) && searched == null) {
			return earlier;
		}
		return ScenarioCreateContext.preselectedFormChoice(
				searched == null ? null : ScenarioCreateContext.FORM_PREFIX + searched.getKey(),
				current == null ? null : ScenarioCreateContext.FORM_PREFIX + current.getKey(),
				current != null && ScenarioCreateContext.isFormOfModel(current, model, language),
				// the found forms come with the own forms first
				found.isEmpty() || !communicationModelForms.isOwner(getIdentity(), found.get(0))
						? null : ScenarioCreateContext.FORM_PREFIX + found.get(0).getKey(),
				createModelForm, model.isCustom(), formSV.keys()[0]);
	}

	private static void addIfMissing(List<RepositoryEntry> forms, RepositoryEntry form) {
		if (form != null && !forms.contains(form)) {
			forms.add(form);
		}
	}

	/**
	 * @return The form of the course element if it exists and its rubric is
	 *         usable, else <code>null</code>
	 */
	private RepositoryEntry currentForm() {
		RepositoryEntry current = evaluationCtrl.getFormEntry();
		if (current == null || current.getEntryStatus() == RepositoryEntryStatusEnum.deleted
				|| current.getEntryStatus() == RepositoryEntryStatusEnum.trash) {
			return null;
		}
		return communicationModelForms.readRubric(current).isUsable() ? current : null;
	}

	private boolean canCreateForm() {
		RepositoryHandler handler = repositoryHandlerFactory.getRepositoryHandler(EvaluationFormResource.TYPE_NAME);
		return handler != null && handler.supportCreate(getIdentity(), roles);
	}

	/**
	 * @return The reference and the authors of the form as the learning
	 *         resource names them, else the display name of its initial
	 *         author. Plain text, the element escapes it.
	 */
	private String formDescription(RepositoryEntry form) {
		String author = form.getAuthors();
		if (!StringHelper.containsNonWhitespace(author) && StringHelper.containsNonWhitespace(form.getInitialAuthor())) {
			author = userManager.getUserDisplayName(form.getInitialAuthor());
		}
		String reference = form.getExternalRef();
		if (StringHelper.containsNonWhitespace(reference) && StringHelper.containsNonWhitespace(author)) {
			return translate("scenario.create.form.info", reference, author);
		} else if (StringHelper.containsNonWhitespace(reference)) {
			return reference;
		}
		return StringHelper.containsNonWhitespace(author) ? author : null;
	}

	@Override
	protected void event(UserRequest ureq, Controller source, Event event) {
		if (source == selectionCtrl) {
			RepositoryEntry selected = event == ReferencableEntriesSearchController.EVENT_REPOSITORY_ENTRY_SELECTED
					? selectionCtrl.getSelectedEntry() : null;
			footerCmc.deactivate();
			cleanUp();
			if (selected != null) {
				doSelectSearchedForm(selected);
			}
		} else if (source == footerCmc) {
			cleanUp();
		}
		super.event(ureq, source, event);
	}

	private void cleanUp() {
		removeAsListenerAndDispose(selectionCtrl);
		removeAsListenerAndDispose(footerCmc);
		selectionCtrl = null;
		footerCmc = null;
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if (source == searchLink) {
			doOpenSearch(ureq);
		}
		super.formInnerEvent(ureq, source, event);
	}

	private void doOpenSearch(UserRequest ureq) {
		if (guardModalController(selectionCtrl)) {
			return;
		}
		selectionCtrl = evaluationCtrl.createFormSelection(ureq, getWindowControl());
		listenTo(selectionCtrl);
		footerCmc = new FooterModalController(getWindowControl(), translate("close"), selectionCtrl.getBodyComponent(),
				selectionCtrl.getFooterComponent(), evaluationCtrl.getFormSelectionTitle());
		listenTo(footerCmc);
		footerCmc.activate();
	}

	/**
	 * A form of the search becomes a choice when its rubric is usable; else
	 * the step lists what to change in the form, as the tab "Evaluation".
	 */
	private void doSelectSearchedForm(RepositoryEntry form) {
		ScenarioRubric.Reading reading = communicationModelForms.readRubric(form);
		if (reading.isUsable()) {
			context.setSearchedForm(form);
			updateFormStep();
		} else {
			updateFormStep();
			flc.setFormWarning(CommTrainerFormSelection.unusableWarning(getTranslator(), reading));
		}
	}

	@Override
	protected boolean validateFormLogic(UserRequest ureq) {
		boolean allOk = super.validateFormLogic(ureq);
		if (formEl != null) {
			formEl.clearError();
		}
		if (context.source() == null) {
			return false;
		}
		if (formEl == null || !formEl.isOneSelected()) {
			if (formEl != null) {
				formEl.setErrorKey("form.legende.mandatory");
			} else {
				showWarning("scenario.create.form.none.search");
			}
			allOk = false;
		}
		return allOk;
	}

	@Override
	protected void formOK(UserRequest ureq) {
		String choice = formEl.getSelectedKey();
		context.setFormChoice(choice, formChoices.get(choice));
		fireEvent(ureq, StepsEvent.ACTIVATE_NEXT);
	}
}
