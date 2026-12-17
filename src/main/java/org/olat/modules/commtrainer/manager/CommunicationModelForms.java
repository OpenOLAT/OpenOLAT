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

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.apache.logging.log4j.Logger;
import org.olat.basesecurity.GroupRoles;
import org.olat.basesecurity.OrganisationRoles;
import org.olat.core.commons.services.ai.conversation.MarkupFilter;
import org.olat.core.gui.translator.Translator;
import org.olat.core.id.Identity;
import org.olat.core.id.Organisation;
import org.olat.core.id.Roles;
import org.olat.core.logging.Tracing;
import org.olat.core.util.StringHelper;
import org.olat.core.util.Util;
import org.olat.core.util.i18n.I18nManager;
import org.olat.core.util.i18n.I18nModule;
import org.olat.core.util.xml.XStreamHelper;
import org.olat.modules.forms.handler.EvaluationFormHandler;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.manager.ScenarioRubric.Reading;
import org.olat.modules.commtrainer.manager.ScenarioRubric.RubricCriterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.ui.CommTrainerRunController;
import org.olat.modules.forms.EvaluationFormManager;
import org.olat.modules.forms.handler.EvaluationFormResource;
import org.olat.modules.forms.model.xml.Form;
import org.olat.modules.forms.model.xml.FormXStream;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryAuditLog;
import org.olat.repository.RepositoryEntryAuthorView;
import org.olat.repository.RepositoryEntryStatusEnum;
import org.olat.repository.RepositoryManager;
import org.olat.repository.RepositoryService;
import org.olat.repository.handlers.RepositoryHandler;
import org.olat.repository.handlers.RepositoryHandlerFactory;
import org.olat.repository.model.SearchAuthorRepositoryEntryViewParams;
import org.olat.repository.model.SearchAuthorRepositoryEntryViewParams.OrderBy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * The forms of the evaluation of the communication models: a form learning
 * resource with one rubric whose external reference is the form reference
 * of a model in a language, see {@link CommunicationModel#getFormReference(String)}.
 * <p>
 * {@link #findForms(CommunicationModel, String, Identity, Roles)} finds the
 * forms that a person may reference in a course, with the rule of the form
 * selection in the tab "Evaluation" (<code>RepositoryEntrySelectionController</code>).
 * {@link #createForm(CommunicationModel, String, Identity, Organisation, Locale)}
 * creates the form of a model from its criteria.
 * {@link #createForm(Identity, String, List, Organisation, String, Locale)}
 * creates a form from any criteria, for example the criteria of a scenario.
 * A new form is published and has the language of the scenario as main
 * language, a description for the Authors and the option "Authors can:
 * embed".
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Service
public class CommunicationModelForms {

	private static final Logger log = Tracing.createLoggerFor(CommunicationModelForms.class);

	/** The most forms of {@link #findForms(CommunicationModel, String, Identity, Roles)} */
	public static final int MAX_FORMS = 20;
	/** The most entries that the search reads before the forms are checked */
	static final int MAX_CANDIDATES = 100;
	/** The most characters of the title of a learning resource */
	static final int MAX_TITLE_LENGTH = 100;
	/** The most characters of the main language, the limit of the metadata form */
	static final int MAX_MAIN_LANGUAGE_LENGTH = 16;
	private static final Pattern WHITESPACE = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);
	/** The i18n bundle of the descriptions of the new forms */
	private static final String UI_BUNDLE = Util.getPackageName(CommTrainerRunController.class);
	static final String DESCRIPTION_MODEL_KEY = "evaluation.form.description.model";
	static final String DESCRIPTION_CRITERIA_KEY = "evaluation.form.description.criteria";

	@Autowired
	private I18nModule i18nModule;
	@Autowired
	private EvaluationFormHandler evaluationFormHandler;
	@Autowired
	private RepositoryManager repositoryManager;
	@Autowired
	private RepositoryService repositoryService;
	@Autowired
	private EvaluationFormManager evaluationFormManager;
	@Autowired
	private RepositoryHandlerFactory repositoryHandlerFactory;

	/**
	 * The forms of a model in a language that the person may reference in a
	 * course: the external reference equals the form reference, the entry is
	 * neither deleted nor in the trash, and its rubric is usable. The access
	 * rule is the one of the form selection of the tab "Evaluation". The own
	 * forms (owner) come first, then the newest.
	 *
	 * @param model The communication model
	 * @param language The language of the scenario
	 * @param identity The person, an Author
	 * @param roles The roles of the person
	 * @return At most {@link #MAX_FORMS} forms, empty for a model without
	 *         form reference
	 */
	public List<RepositoryEntry> findForms(CommunicationModel model, String language, Identity identity, Roles roles) {
		String reference = model == null ? null : model.getFormReference(language);
		if (reference == null || identity == null || roles == null) {
			return List.of();
		}

		List<Long> keys = repositoryService.searchAuthorView(searchParams(reference, identity, roles), 0, MAX_CANDIDATES)
				.getViews().stream()
				.filter(view -> isCandidate(view, reference))
				.map(RepositoryEntryAuthorView::getKey)
				.toList();
		if (keys.isEmpty()) {
			return List.of();
		}
		Set<Long> owned = repositoryService.filterMembershipsByRoles(identity, keys, List.of(GroupRoles.owner.name())).keySet();
		List<RepositoryEntry> entries = new ArrayList<>(repositoryService.loadByKeys(keys));
		entries.sort(ownedFirstThenNewest(owned));

		List<RepositoryEntry> forms = new ArrayList<>();
		for (RepositoryEntry entry : entries) {
			if (forms.size() >= MAX_FORMS) {
				break;
			}
			if (isCandidate(entry.getExternalRef(), entry.getEntryStatus(), reference)
					&& ScenarioRubric.read(loadForm(entry)).isUsable()) {
				forms.add(entry);
			}
		}
		return forms;
	}

	/**
	 * The parameters of the form selection of the tab "Evaluation"
	 * (<code>RepositoryEntrySelectionController</code>): the forms that the
	 * person may reference, without the decommissioned status, shared forms
	 * from review to published, shared through the organisations in which
	 * the person is an Author. The reference in quotes searches the exact
	 * text without wildcards, the case is ignored.
	 */
	static SearchAuthorRepositoryEntryViewParams searchParams(String reference, Identity identity, Roles roles) {
		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(identity, roles);
		params.setResourceTypes(List.of(EvaluationFormResource.TYPE_NAME));
		params.setCanReference(true);
		params.setExcludeDecommissionedStatus(true);
		params.setRestrictStatusToReviewToPublished(true);
		params.setSharedOrganisations(roles.getOrganisationsWithRole(OrganisationRoles.author));
		params.setReference("\"" + reference + "\"");
		params.setOrderBy(OrderBy.creationDate);
		params.setOrderByAsc(false);
		return params;
	}

	private static boolean isCandidate(RepositoryEntryAuthorView view, String reference) {
		return isCandidate(view.getExternalRef(), view.getEntryStatus(), reference);
	}

	/**
	 * @return true if the external reference equals the reference (the search
	 *         ignores the case) and the entry is neither deleted nor in the
	 *         trash
	 */
	static boolean isCandidate(String externalRef, RepositoryEntryStatusEnum status, String reference) {
		return reference.equals(externalRef) && status != null && status != RepositoryEntryStatusEnum.deleted
				&& status != RepositoryEntryStatusEnum.trash;
	}

	/**
	 * @param owned The keys of the entries of which the person is an owner
	 * @return The own entries first, then the newest, then the highest key
	 */
	static Comparator<RepositoryEntry> ownedFirstThenNewest(Set<Long> owned) {
		return Comparator.comparing((RepositoryEntry entry) -> !owned.contains(entry.getKey()))
				.thenComparing(RepositoryEntry::getCreationDate, Comparator.nullsLast(Comparator.reverseOrder()))
				.thenComparing(RepositoryEntry::getKey, Comparator.nullsLast(Comparator.reverseOrder()));
	}

	/**
	 * Creates the form of a model in a language from the criteria of the
	 * model: the learning resource with the default settings of a new
	 * resource, owned by the Author, with the form reference as external
	 * reference, the title "&lt;model name&gt;, &lt;language&gt;", the
	 * description of a form of the model and the settings of
	 * {@link #createForm(Identity, String, List, Organisation, String, Locale)}.
	 *
	 * @param model The communication model
	 * @param language The language of the criteria
	 * @param author The owner of the new form
	 * @param organisation The organisation of the new form
	 * @param locale The locale of the Author, for the title
	 * @return The new form, <code>null</code> if the model has no criteria in
	 *         the language or the criteria fail the checks of
	 *         {@link #checkCriteria(List)}
	 */
	/**
	 * @param identity The person
	 * @param form The form
	 * @return true if the person is an owner of the form
	 */
	public boolean isOwner(Identity identity, RepositoryEntry form) {
		return identity != null && form != null && repositoryService.hasRole(identity, form, GroupRoles.owner.name());
	}

	public RepositoryEntry createForm(CommunicationModel model, String language, Identity author,
			Organisation organisation, Locale locale) {
		String reference = model == null ? null : model.getFormReference(language);
		List<Criterion> criteria = model == null ? List.of() : model.getCriteria(language);
		if (reference == null || criteria.isEmpty()) {
			return null;
		}
		List<ScenarioFinding> findings = checkCriteria(criteria);
		if (!findings.isEmpty()) {
			log.warn("Communication Trainer: the criteria of the model {} in {} fail the checks: {}", model.getKey(),
					language, findings.stream().map(InstructionInputGuard::ruleName).toList());
			return null;
		}
		Locale textLocale = textLocale(language, locale);
		String description = description(DESCRIPTION_MODEL_KEY, textLocale,
				StringHelper.escapeHtml(model.getName(textLocale)));
		return createForm(author, formTitle(model, language, locale), criteria, organisation, language, description,
				reference, locale);
	}

	/**
	 * The checks of the criteria of a new form: the input guard of the
	 * instructions and the requirements of a usable rubric.
	 *
	 * @param criteria The criteria
	 * @return The findings, empty if the criteria pass
	 */
	public static List<ScenarioFinding> checkCriteria(List<Criterion> criteria) {
		List<ScenarioFinding> findings = new ArrayList<>(InstructionInputGuard.checkCriteria(criteria));
		findings.addAll(ScenarioRubric.read(RubricFormBuilder.build(criteria)).findings());
		return findings;
	}

	/**
	 * @return "&lt;model name&gt;, &lt;language&gt;", at most
	 *         {@link #MAX_TITLE_LENGTH} characters
	 */
	static String formTitle(CommunicationModel model, String language, Locale locale) {
		String languageName = Locale.forLanguageTag(language).getDisplayLanguage(locale);
		if (!StringHelper.containsNonWhitespace(languageName)) {
			languageName = language;
		}
		return title(model.getName(locale) + ", " + languageName);
	}

	/**
	 * @return The text in one line, at most {@link #MAX_TITLE_LENGTH} characters
	 */
	static String title(String text) {
		String title = text == null ? "" : WHITESPACE.matcher(text).replaceAll(" ").strip();
		return title.length() > MAX_TITLE_LENGTH ? title.substring(0, MAX_TITLE_LENGTH).strip() : title;
	}

	/**
	 * Creates a form with a rubric of the criteria, as the form editor would
	 * store it: the handler creates the learning resource with the Author as
	 * owner and the default settings of a new resource, then the form file
	 * is written as the form editor writes it. The form gets the language
	 * of the scenario as main language, the description of a form with the
	 * criteria of a scenario, the option "Authors can: embed" and the status
	 * "Published". The caller checks the criteria.
	 *
	 * @param author The owner of the new form
	 * @param title The title of the learning resource and of the form, cut
	 *        to {@link #MAX_TITLE_LENGTH} characters
	 * @param criteria The criteria of the rubric
	 * @param organisation The organisation of the new form
	 * @param language The language of the scenario, can be <code>null</code>
	 * @param locale The locale of the Author
	 * @return The new form
	 */
	public RepositoryEntry createForm(Identity author, String title, List<Criterion> criteria, Organisation organisation,
			String language, Locale locale) {
		String description = description(DESCRIPTION_CRITERIA_KEY, textLocale(language, locale));
		return createForm(author, title, criteria, organisation, language, description, null, locale);
	}

	/**
	 * @param externalRef The external reference, <code>null</code> for none
	 * @return The new form with main language, description, external
	 *         reference and the option "Authors can: embed", published
	 */
	private RepositoryEntry createForm(Identity author, String title, List<Criterion> criteria, Organisation organisation,
			String language, String description, String externalRef, Locale locale) {
		String formTitle = title(title);
		if (MarkupFilter.containsMarkup(formTitle)) {
			// the scenario title passed the markup rule: a defensive check, refused as failed criteria
			log.warn("Communication Trainer: the title of a new form has HTML markup, no form created");
			return null;
		}
		RepositoryHandler handler = repositoryHandlerFactory.getRepositoryHandler(EvaluationFormResource.TYPE_NAME);
		RepositoryEntry entry = handler.createResource(author, formTitle, description, null, organisation, locale);
		File formFile = evaluationFormHandler.getFormFile(entry);
		XStreamHelper.writeObject(FormXStream.getXStream(), formFile,
				RubricFormBuilder.build(criteria));
		entry.setMainLanguage(mainLanguage(language));
		entry.setCanReference(true);
		if (externalRef != null) {
			entry.setExternalRef(externalRef);
		}
		entry = repositoryService.update(entry);
		return publish(entry, author);
	}

	/**
	 * Changes the status to "Published" as the status change of the
	 * repository does it: the status change event and the audit log.
	 */
	private RepositoryEntry publish(RepositoryEntry entry, Identity author) {
		String before = repositoryService.toAuditXml(entry);
		RepositoryEntry published = repositoryManager.setStatus(entry, RepositoryEntryStatusEnum.published);
		String after = repositoryService.toAuditXml(published);
		repositoryService.auditLog(RepositoryEntryAuditLog.Action.statusChange, before, after, published, author);
		return published;
	}

	/**
	 * The main language as an Author writes it in the metadata (free text):
	 * the name of the language in the language itself, for example
	 * "Deutsch" or "English".
	 *
	 * @param language The language code of the scenario
	 * @return The name of the language, the code if Java has no name or the
	 *         name is longer than {@link #MAX_MAIN_LANGUAGE_LENGTH},
	 *         <code>null</code> without a valid language code
	 */
	static String mainLanguage(String language) {
		if (!CommunicationModel.isLanguage(language)) {
			return null;
		}
		Locale languageLocale = Locale.forLanguageTag(language);
		String name = languageLocale.getDisplayLanguage(languageLocale);
		if (!StringHelper.containsNonWhitespace(name) || name.equalsIgnoreCase(language)
				|| name.length() > MAX_MAIN_LANGUAGE_LENGTH) {
			return language;
		}
		return name.substring(0, 1).toUpperCase(languageLocale) + name.substring(1);
	}

	/**
	 * @param language The language of the form
	 * @param locale The locale of the Author
	 * @return The locale of the language of the form if the descriptions
	 *         exist in this language, else the locale of the Author
	 */
	public Locale textLocale(String language, Locale locale) {
		Locale formLocale = CommunicationModel.isLanguage(language) ? i18nModule.getAllLocales().get(language) : null;
		if (formLocale != null && I18nManager.getInstance().getLocalizedString(UI_BUNDLE, DESCRIPTION_CRITERIA_KEY,
				null, formLocale, i18nModule.isOverlayEnabled(), false, false, false, 0) != null) {
			return formLocale;
		}
		return locale;
	}

	private static String description(String key, Locale locale, String... args) {
		Translator translator = Util.createPackageTranslator(CommTrainerRunController.class, locale);
		return translator.translate(key, args);
	}

	/**
	 * The rubric with the settings of the criteria of the same name (blanks
	 * and case ignored), see {@link ScenarioRubric#merge(List, List)}. A
	 * criterion of the rubric without a criterion of the same name gets an
	 * empty description and no focus.
	 *
	 * @param rubric The criteria of the rubric
	 * @param settings The criteria with the settings, the first of a name wins
	 * @return The criteria in the order of the rubric
	 */
	public static List<Criterion> mergeByName(List<RubricCriterion> rubric, List<Criterion> settings) {
		Map<String, Criterion> byName = new HashMap<>();
		for (Criterion criterion : settings) {
			if (criterion != null && criterion.name() != null) {
				byName.putIfAbsent(nameKey(criterion.name()), criterion);
			}
		}
		List<Criterion> byRubricId = new ArrayList<>(rubric.size());
		for (RubricCriterion criterion : rubric) {
			Criterion setting = criterion.name() == null ? null : byName.get(nameKey(criterion.name()));
			if (setting != null) {
				byRubricId.add(setting.withId(criterion.id()));
			}
		}
		return ScenarioRubric.merge(rubric, byRubricId);
	}

	/**
	 * @param rubric The criteria of the rubric
	 * @param settings The criteria with the settings
	 * @return The names of the criteria of the settings without a criterion
	 *         of the same name in the rubric (blanks and case ignored), in
	 *         their order: {@link #mergeByName(List, List)} ignores them
	 */
	public static List<String> unmatchedNames(List<RubricCriterion> rubric, List<Criterion> settings) {
		Set<String> names = new HashSet<>();
		for (RubricCriterion criterion : rubric) {
			if (criterion.name() != null) {
				names.add(nameKey(criterion.name()));
			}
		}
		List<String> unmatched = new ArrayList<>();
		for (Criterion criterion : settings) {
			if (criterion != null && criterion.name() != null && !names.contains(nameKey(criterion.name()))) {
				unmatched.add(criterion.name());
			}
		}
		return unmatched;
	}

	/**
	 * @param formEntry The form, can be <code>null</code>
	 * @return The rubric of the form, with the findings of
	 *         {@link ScenarioRubric#read(Form)}
	 */
	public Reading readRubric(RepositoryEntry formEntry) {
		return ScenarioRubric.read(loadForm(formEntry));
	}

	private static String nameKey(String name) {
		return WHITESPACE.matcher(name).replaceAll(" ").strip().toLowerCase(Locale.ROOT);
	}

	/**
	 * @return The form, <code>null</code> if it cannot be read
	 */
	private Form loadForm(RepositoryEntry entry) {
		if (entry == null) {
			return null;
		}
		try {
			return evaluationFormManager.loadForm(entry);
		} catch (RuntimeException e) {
			log.warn("Communication Trainer: the form cannot be read: {}", entry.getKey(), e);
			return null;
		}
	}
}
