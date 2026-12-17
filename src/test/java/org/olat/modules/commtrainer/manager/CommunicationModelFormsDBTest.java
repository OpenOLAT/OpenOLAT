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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.junit.Test;
import org.olat.basesecurity.BaseSecurity;
import org.olat.basesecurity.GroupRoles;
import org.olat.basesecurity.OrganisationRoles;
import org.olat.basesecurity.OrganisationService;
import org.olat.core.commons.persistence.DB;
import org.olat.core.id.Identity;
import org.olat.core.id.Organisation;
import org.olat.core.id.Roles;
import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.communicationmodel.ActiveListeningModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CustomCommunicationModel;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.forms.EvaluationFormManager;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryStatusEnum;
import org.olat.repository.RepositoryManager;
import org.olat.repository.RepositoryService;
import org.olat.test.JunitTestHelper;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The forms of the communication models with the database: creation, the
 * search with the access rule of the form selection, and the criteria of a
 * selected form.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommunicationModelFormsDBTest extends OlatTestCase {

	@Autowired
	private DB dbInstance;
	@Autowired
	private BaseSecurity securityManager;
	@Autowired
	private RepositoryManager repositoryManager;
	@Autowired
	private RepositoryService repositoryService;
	@Autowired
	private OrganisationService organisationService;
	@Autowired
	private EvaluationFormManager evaluationFormManager;
	@Autowired
	private CommunicationModelForms forms;

	private final CommunicationModel model = new ActiveListeningModel();

	@Test
	public void createForm_ofTheModel() {
		Identity author = JunitTestHelper.createAndPersistIdentityAsRndAuthor("ct-forms-1");
		Organisation organisation = organisationService.getDefaultOrganisation();

		RepositoryEntry entry = forms.createForm(model, "de", author, organisation, Locale.GERMAN);
		dbInstance.commitAndCloseSession();

		assertThat(entry).isNotNull();
		RepositoryEntry reloaded = repositoryService.loadByKey(entry.getKey());
		assertThat(reloaded.getExternalRef()).isEqualTo("CommModel.ActiveListening.de.v3");
		assertThat(reloaded.getDisplayname()).isEqualTo("Aktives Zuh\u00F6ren (Rogers), Deutsch");
		assertThat(reloaded.getEntryStatus()).isEqualTo(RepositoryEntryStatusEnum.published);
		assertThat(reloaded.getStatusPublishedDate()).isNotNull();
		assertThat(reloaded.isPublicVisible()).isFalse();
		assertThat(reloaded.getMainLanguage()).isEqualTo("Deutsch");
		assertThat(reloaded.getDescription()).startsWith("<p>Dieses Formular ist das Auswertungsformular")
				.contains(StringHelper.escapeHtml(model.getName(Locale.GERMAN)))
				.contains("Kennzeichen");
		assertThat(reloaded.getCanReference()).isTrue();
		assertThat(reloaded.getCanCopy()).isFalse();
		assertThat(reloaded.getCanDownload()).isFalse();
		assertThat(repositoryService.hasRole(author, reloaded, GroupRoles.owner.name())).isTrue();

		ScenarioRubric.Reading reading = ScenarioRubric.read(evaluationFormManager.loadForm(reloaded));
		assertThat(reading.isUsable()).isTrue();
		assertThat(reading.criteria()).extracting(ScenarioRubric.RubricCriterion::name)
				.containsExactlyElementsOf(model.getCriteria("de").stream().map(Criterion::name).toList());

		// as the creation of a scenario merges the rubric of the form with the criteria of the model
		List<Criterion> criteria = CommunicationModelForms.mergeByName(forms.readRubric(reloaded).criteria(),
				model.getCriteria("de"));
		assertThat(criteria).extracting(Criterion::name, Criterion::description, Criterion::focus)
				.containsExactlyElementsOf(model.getCriteria("de").stream()
						.map(c -> org.assertj.core.groups.Tuple.tuple(c.name(), c.description(), c.focus())).toList());
	}

	/**
	 * The description is in the language of the form, not in the locale of
	 * the Author.
	 */
	@Test
	public void createForm_ofTheModel_descriptionInTheLanguageOfTheForm() {
		Identity author = JunitTestHelper.createAndPersistIdentityAsRndAuthor("ct-forms-5");
		Organisation organisation = organisationService.getDefaultOrganisation();

		RepositoryEntry entry = forms.createForm(model, "en", author, organisation, Locale.GERMAN);
		dbInstance.commitAndCloseSession();

		RepositoryEntry reloaded = repositoryService.loadByKey(entry.getKey());
		assertThat(reloaded.getMainLanguage()).isEqualTo("English");
		assertThat(reloaded.getDescription()).startsWith("<p>This form is the evaluation form")
				.contains(StringHelper.escapeHtml(model.getName(Locale.ENGLISH)))
				.contains("Do not change the reference.");
		assertThat(reloaded.getCanReference()).isTrue();
		assertThat(reloaded.getCanCopy()).isFalse();
		assertThat(reloaded.getCanDownload()).isFalse();
	}

	/**
	 * The form from the criteria of a scenario: the description in the
	 * language of the scenario, in the locale of the Author when the
	 * descriptions do not exist in this language.
	 */
	@Test
	public void createForm_ofTheCriteria() {
		Identity author = JunitTestHelper.createAndPersistIdentityAsRndAuthor("ct-forms-6");
		Organisation organisation = organisationService.getDefaultOrganisation();
		List<Criterion> criteria = model.getCriteria("de");

		RepositoryEntry entry = forms.createForm(author, "Rubrik", criteria, organisation, "de", Locale.ENGLISH);
		RepositoryEntry french = forms.createForm(author, "Rubrique", criteria, organisation, "fr", Locale.ENGLISH);
		RepositoryEntry noLanguage = forms.createForm(author, "Rubric", criteria, organisation, null, Locale.ENGLISH);
		// a defensive check: a title with HTML markup creates no form
		assertThat(forms.createForm(author, "Rubrik <b>", criteria, organisation, "de", Locale.ENGLISH)).isNull();
		dbInstance.commitAndCloseSession();

		RepositoryEntry reloaded = repositoryService.loadByKey(entry.getKey());
		assertThat(reloaded.getEntryStatus()).isEqualTo(RepositoryEntryStatusEnum.published);
		assertThat(reloaded.getExternalRef()).isNull();
		assertThat(reloaded.getMainLanguage()).isEqualTo("Deutsch");
		assertThat(reloaded.getDescription()).startsWith("<p>Dieses Formular ist das Auswertungsformular")
				.contains("Kriterien eines Szenarios").doesNotContain("Kennzeichen");
		assertThat(reloaded.getCanReference()).isTrue();
		assertThat(reloaded.getCanCopy()).isFalse();
		assertThat(reloaded.getCanDownload()).isFalse();
		assertThat(ScenarioRubric.read(evaluationFormManager.loadForm(reloaded)).isUsable()).isTrue();

		RepositoryEntry reloadedFrench = repositoryService.loadByKey(french.getKey());
		assertThat(reloadedFrench.getMainLanguage()).isEqualTo("Fran\u00E7ais");
		assertThat(reloadedFrench.getDescription()).startsWith("<p>This form is the evaluation form")
				.contains("criteria of a scenario");

		RepositoryEntry reloadedNoLanguage = repositoryService.loadByKey(noLanguage.getKey());
		assertThat(reloadedNoLanguage.getMainLanguage()).isNull();
		assertThat(reloadedNoLanguage.getDescription()).startsWith("<p>This form is the evaluation form");
		assertThat(reloadedNoLanguage.getCanReference()).isTrue();
	}

	@Test
	public void mainLanguage() {
		assertThat(CommunicationModelForms.mainLanguage("de")).isEqualTo("Deutsch");
		assertThat(CommunicationModelForms.mainLanguage("it")).isEqualTo("Italiano");
		assertThat(CommunicationModelForms.mainLanguage(null)).isNull();
		assertThat(CommunicationModelForms.mainLanguage("deutsch")).isNull();
		assertThat(CommunicationModelForms.mainLanguage("qq")).isEqualTo("qq");
	}

	@Test
	public void createForm_refusedWithoutCriteria() {
		Identity author = JunitTestHelper.createAndPersistIdentityAsRndAuthor("ct-forms-2");
		Organisation organisation = organisationService.getDefaultOrganisation();
		assertThat(forms.createForm(new CustomCommunicationModel(), "de", author, organisation, Locale.GERMAN)).isNull();
		assertThat(forms.createForm(model, "fr", author, organisation, Locale.GERMAN)).isNull();
		assertThat(forms.createForm(null, "de", author, organisation, Locale.GERMAN)).isNull();
	}

	/**
	 * A new form is published and can be embedded: another Author of the
	 * organisation of the form finds it at once, after the own forms. An
	 * Author of another organisation does not find it. A form in the trash,
	 * a form of another language and an unusable rubric are never found.
	 */
	@Test
	public void findForms_accessRuleOfTheFormSelection() {
		Organisation organisation = organisationService.getDefaultOrganisation();
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndAuthor("ct-forms-3");
		Identity other = JunitTestHelper.createAndPersistIdentityAsRndAuthor("ct-forms-4");
		RepositoryEntry ownerForm = forms.createForm(model, "de", owner, organisation, Locale.GERMAN);
		RepositoryEntry englishForm = forms.createForm(model, "en", owner, organisation, Locale.ENGLISH);
		RepositoryEntry trashForm = forms.createForm(model, "de", owner, organisation, Locale.GERMAN);
		trashForm.setEntryStatus(RepositoryEntryStatusEnum.trash);
		trashForm = repositoryService.update(trashForm);
		// a rubric without a row
		RepositoryEntry unusableForm = forms.createForm(owner, "Unusable", List.of(), organisation, "de", Locale.GERMAN);
		unusableForm.setExternalRef(model.getFormReference("de"));
		unusableForm = repositoryService.update(unusableForm);
		dbInstance.commitAndCloseSession();

		Roles ownerRoles = securityManager.getRoles(owner);
		Roles otherRoles = securityManager.getRoles(other);
		List<RepositoryEntry> found = forms.findForms(model, "de", owner, ownerRoles);
		assertThat(found).contains(ownerForm).doesNotContain(englishForm, trashForm, unusableForm);
		assertThat(found.get(0)).isEqualTo(ownerForm);
		assertThat(forms.findForms(model, "en", owner, ownerRoles)).contains(englishForm).doesNotContain(ownerForm);
		assertThat(forms.findForms(new CustomCommunicationModel(), "de", owner, ownerRoles)).isEmpty();

		// another Author of the organisation finds the new form at once
		found = forms.findForms(model, "de", other, otherRoles);
		assertThat(found).contains(ownerForm).doesNotContain(trashForm, unusableForm, englishForm);

		RepositoryEntry otherForm = forms.createForm(model, "de", other, organisation, Locale.GERMAN);
		dbInstance.commitAndCloseSession();
		found = forms.findForms(model, "de", other, otherRoles);
		assertThat(found).contains(ownerForm, otherForm).hasSizeLessThanOrEqualTo(CommunicationModelForms.MAX_FORMS);
		assertThat(found.get(0)).isEqualTo(otherForm);
		assertThat(found).doesNotContain(trashForm, unusableForm, englishForm);

		// the preselection of the wizard: only an own form
		assertThat(forms.isOwner(other, otherForm)).isTrue();
		assertThat(forms.isOwner(other, ownerForm)).isFalse();
		assertThat(forms.isOwner(null, ownerForm)).isFalse();
	}

	/**
	 * What the status "Published" opens with the default access settings of
	 * a new form: Authors of the organisation of the form can open it,
	 * an Author of another organisation and a user without role cannot.
	 */
	@Test
	public void createForm_publishedAccess() {
		Organisation organisation = organisationService.getDefaultOrganisation();
		Identity owner = JunitTestHelper.createAndPersistIdentityAsRndAuthor("ct-forms-7");
		Identity sameOrgAuthor = JunitTestHelper.createAndPersistIdentityAsRndAuthor("ct-forms-8");
		Identity user = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-forms-9");
		Organisation otherOrganisation = organisationService.createOrganisation("CT forms other",
				"ct-forms-" + UUID.randomUUID(), null, null, null, owner);
		Identity otherOrgAuthor = JunitTestHelper.createAndPersistIdentityAsRndUser("ct-forms-10", otherOrganisation, null);
		organisationService.addMember(otherOrganisation, otherOrgAuthor, OrganisationRoles.author, owner);
		RepositoryEntry form = forms.createForm(model, "de", owner, organisation, Locale.GERMAN);
		dbInstance.commitAndCloseSession();

		Roles otherOrgRoles = securityManager.getRoles(otherOrgAuthor);
		assertThat(otherOrgRoles.isAuthor()).isTrue();
		assertThat(otherOrgRoles.getOrganisationsWithRole(OrganisationRoles.author)).extracting(o -> o.getKey())
				.containsExactly(otherOrganisation.getKey());
		assertThat(forms.findForms(model, "de", otherOrgAuthor, otherOrgRoles)).doesNotContain(form);

		assertThat(repositoryManager.isAllowedToLaunch(owner, securityManager.getRoles(owner), form)).isTrue();
		assertThat(repositoryManager.isAllowedToLaunch(sameOrgAuthor, securityManager.getRoles(sameOrgAuthor), form)).isTrue();
		assertThat(repositoryManager.isAllowedToLaunch(otherOrgAuthor, otherOrgRoles, form)).isFalse();
		assertThat(repositoryManager.isAllowedToLaunch(user, securityManager.getRoles(user), form)).isFalse();
	}
}
