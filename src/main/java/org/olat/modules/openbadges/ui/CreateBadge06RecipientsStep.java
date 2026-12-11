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
package org.olat.modules.openbadges.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.olat.basesecurity.BaseSecurityModule;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FlexiTableElement;
import org.olat.core.gui.components.form.flexible.elements.StaticTextElement;
import org.olat.core.gui.components.form.flexible.impl.Form;
import org.olat.core.gui.components.form.flexible.impl.elements.table.DefaultFlexiColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableDataModelFactory;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.generic.wizard.BasicStep;
import org.olat.core.gui.control.generic.wizard.Step;
import org.olat.core.gui.control.generic.wizard.StepFormBasicController;
import org.olat.core.gui.control.generic.wizard.StepFormController;
import org.olat.core.gui.control.generic.wizard.StepsEvent;
import org.olat.core.gui.control.generic.wizard.StepsRunContext;
import org.olat.core.id.Identity;
import org.olat.core.id.IdentityEnvironment;
import org.olat.core.id.Roles;
import org.olat.course.CourseFactory;
import org.olat.course.ICourse;
import org.olat.course.assessment.AssessmentToolManager;
import org.olat.course.assessment.model.SearchAssessedIdentityParams;
import org.olat.course.learningpath.manager.LearningPathNodeAccessProvider;
import org.olat.course.nodeaccess.NodeAccessType;
import org.olat.course.run.userview.UserCourseEnvironment;
import org.olat.course.run.userview.UserCourseEnvironmentImpl;
import org.olat.modules.assessment.AssessmentEntry;
import org.olat.modules.assessment.manager.AssessmentEntryDAO;
import org.olat.modules.assessment.ui.AssessmentToolSecurityCallback;
import org.olat.modules.openbadges.OpenBadgesManager;
import org.olat.modules.openbadges.criteria.BadgeCriteria;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntrySecurity;
import org.olat.repository.RepositoryEntryStatusEnum;
import org.olat.user.UserManager;
import org.olat.user.propertyhandlers.UserPropertyHandler;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Initial date: 2023-06-15<br>
 *
 * @author cpfranger, christoph.pfranger@frentix.com, <a href="https://www.frentix.com">https://www.frentix.com</a>
 */
public class CreateBadge06RecipientsStep extends BasicStep {

	public CreateBadge06RecipientsStep(UserRequest ureq, CreateBadgeClassWizardContext createBadgeClassContext) {
		super(ureq);
		setI18nTitleAndDescr("form.recipients", null);
		setNextStep(Step.NOSTEP);
	}

	@Override
	public StepFormController getStepController(UserRequest ureq, WindowControl wControl, StepsRunContext runContext, Form form) {
		return new CreateBadgeRecipientsForm(ureq, wControl, form, runContext);
	}

	private class CreateBadgeRecipientsForm extends StepFormBasicController {
		private CreateBadgeClassWizardContext createContext;

		@Autowired
		private UserManager userManager;
		@Autowired
		private BaseSecurityModule baseSecurityModule;
		@Autowired
		private AssessmentToolManager assessmentToolManager;
		@Autowired
		private OpenBadgesManager openBadgesManager;
		@Autowired
		private AssessmentEntryDAO assessmentEntryDAO;

		private List<UserPropertyHandler> userPropertyHandlers;
		private BadgeEarnersTableModel tableModel;
		private FlexiTableElement tableEl;

		public CreateBadgeRecipientsForm(UserRequest ureq, WindowControl wControl, Form rootForm, StepsRunContext runContext) {
			super(ureq, wControl, rootForm, runContext, LAYOUT_VERTICAL, null);

			if (runContext.get(CreateBadgeClassWizardContext.KEY) instanceof CreateBadgeClassWizardContext createBadgeClassWizardContext) {
				createContext = createBadgeClassWizardContext;
			}

			initForm(ureq);
		}

		@Override
		protected void formNext(UserRequest ureq) {
			fireEvent(ureq, StepsEvent.ACTIVATE_NEXT);
		}

		@Override
		protected void formOK(UserRequest ureq) {
			//
		}

		@Override
		protected void formFinish(UserRequest ureq) {
			if (!createContext.getBadgeCriteria().isAwardAutomatically()) {
				List<Identity> earners = new ArrayList<>();
				Set<Integer> selectedIndices = tableEl.getMultiSelectedIndex();
				for (int i = 0; i < tableModel.getRowCount(); i++) {
					if (selectedIndices.contains(i)) {
						earners.add(tableModel.getObject(i).getIdentity());
					}
				}
				createContext.setEarners(earners);
			}
			fireEvent(ureq, StepsEvent.INFORM_FINISHED);
		}

		@Override
		protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
			setFormTitle("form.recipients.preview");
			setFormInfoHelp("manual_user/learningresources/OpenBadges/Create_and_Edit_Badges/#badge_tool");
			setFormContextHelp("manual_user/learningresources/OpenBadges/Create_and_Edit_Badges/#badge_tool");

			formLayout.setElementCssClass("o_sel_badge_recipients");

			StaticTextElement description = uifactory.addStaticTextElement("form.recipients.preview.description", null,
					translate("form.recipients.preview.description"), formLayout);

			boolean isAdministrator = baseSecurityModule.isUserAllowedAdminProps(ureq.getUserSession().getRoles());
			userPropertyHandlers = userManager.getUserPropertyHandlersFor(BadgeEarnersTableModel.usageIdentifier, isAdministrator);

			FlexiTableColumnModel columnsModel = FlexiTableDataModelFactory.createFlexiTableColumnModel();
			int colIndex = BadgeEarnersTableModel.USER_PROPS_OFFSET;
			for (int i = 0; i < userPropertyHandlers.size(); i++) {
				UserPropertyHandler userPropertyHandler = userPropertyHandlers.get(i);
				boolean visible = userManager.isMandatoryUserProperty(BadgeEarnersTableModel.usageIdentifier, userPropertyHandler);
				columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(
						visible, userPropertyHandler.i18nColumnDescriptorLabelKey(), colIndex,
						null, true, "userProp-" + colIndex
				));
				colIndex++;
			}

			BadgeCriteria badgeCriteria = createContext.getBadgeCriteria();

			List<BadgeEarnerRow> rows = initBadgeEarnerRows();

			tableModel = new BadgeEarnersTableModel(columnsModel, getLocale());
			tableModel.setObjects(rows);
			tableEl = uifactory.addTableElement(getWindowControl(), "table", tableModel, 10,
					false, getTranslator(), formLayout);
			tableEl.reset();
			tableEl.reloadData();

			if (rows.isEmpty()) {
				tableEl.setVisible(false);
				description.setValue(translate("form.recipients.preview.description.no.recipients"));
			} else if (!badgeCriteria.isAwardAutomatically()) {
				description.setValue(translate("form.recipients.preview.description.manual"));
				tableEl.setMultiSelect(true);
				tableEl.setSelectAllEnable(true);
			}
		}

		private List<BadgeEarnerRow> initBadgeEarnerRows() {
			if (createContext.isCourseBadge()) {
				return initCourseBadgeEarnerRows();
			} else if (createContext.isGlobalBadge()){
				return initGlobalBadgeEarnerRows();
			} else {
				createContext.setEarners(new ArrayList<>());
				return new ArrayList<>();
			}
		}

		private List<BadgeEarnerRow> initCourseBadgeEarnerRows() {
			BadgeCriteria badgeCriteria = createContext.getBadgeCriteria();
			RepositoryEntry courseEntry = createContext.getBadgeClass().getEntry();
			Set<Long> badgeAssertionIdentityKeys = openBadgesManager.getBadgeAssertionIdentityKeys(createContext.getBadgeClass().getRootId());

			RepositoryEntrySecurity reSecurity = createContext.getReSecurity();
			AssessmentToolSecurityCallback secCallback = new AssessmentToolSecurityCallback(
					reSecurity.isEntryAdmin(), reSecurity.isOnlyPrincipal(), reSecurity.isEntryAdmin(),
					reSecurity.isCourseCoach(), reSecurity.isGroupCoach(), reSecurity.isCurriculumCoach(),
					null, null);

			List<BadgeEarnerRow> rows = new ArrayList<>();
			List<Identity> earners = new ArrayList<>();

			if (courseEntry != null && courseEntry.getEntryStatus() != RepositoryEntryStatusEnum.published) {
				//
			} else if (!badgeCriteria.isAwardAutomatically()) {
				// manual
				ICourse course = CourseFactory.loadCourse(createContext.getCourseResourcableId());
				course.getCourseConfig().getNodeAccessType();
				String rootIdent = course.getRunStructure().getRootNode().getIdent();
				SearchAssessedIdentityParams params = new SearchAssessedIdentityParams(
						courseEntry, rootIdent, null, secCallback);

				List<Identity> assessedIdentities = assessmentToolManager.getAssessedIdentities(getIdentity(), params);
				for (Identity assessedIdentity : assessedIdentities) {
					if (badgeAssertionIdentityKeys.contains(assessedIdentity.getKey())) {
						continue;
					}
					BadgeEarnerRow row = new BadgeEarnerRow(assessedIdentity, userPropertyHandlers, getLocale());
					rows.add(row);
				}
			} else {
				// automatic
				ICourse course = CourseFactory.loadCourse(createContext.getCourseResourcableId());
				NodeAccessType nodeAccessType  = course.getCourseConfig().getNodeAccessType();
				boolean learningPath = LearningPathNodeAccessProvider.TYPE.equals(nodeAccessType.getType());
				openBadgesManager.getParticipantsWithAssessmentEntries(courseEntry, getIdentity(), secCallback,
						(participant, assessmentEntries) -> {
							if (badgeAssertionIdentityKeys.contains(participant.getKey())) {
								return;
							}
							IdentityEnvironment ienv = new IdentityEnvironment(participant, Roles.userRoles());
							UserCourseEnvironment uce = new UserCourseEnvironmentImpl(ienv, course.getCourseEnvironment());
							if (badgeCriteria.allConditionsMet(courseEntry, uce, participant, learningPath, 
									true, assessmentEntries)) {
								BadgeEarnerRow row = new BadgeEarnerRow(participant, userPropertyHandlers, getLocale());
								rows.add(row);
								earners.add(participant);
							}
						});
			}

			createContext.setEarners(earners);
			return rows;
		}

		private List<BadgeEarnerRow> initGlobalBadgeEarnerRows() {
			List<BadgeEarnerRow> rows = new ArrayList<>();
			List<Identity> earners = new ArrayList<>();

			BadgeCriteria badgeCriteria = createContext.getBadgeCriteria();

			if (badgeCriteria.isAwardAutomatically()) {
				Map<Identity, OpenBadgesManager.ParticipantAndAssessmentEntries> participantsAndAssessmentEntries = new HashMap<>();

				Set<Long> courseRepositoryEntryKeys = badgeCriteria.getGlobalCourseRepositoryEntryKeys();
				if (!courseRepositoryEntryKeys.isEmpty()) {
					List<AssessmentEntry> rootAssessmentEntries =
							assessmentEntryDAO.loadRootAssessmentEntriesForRepositoryEntryKeys(courseRepositoryEntryKeys);
					List<OpenBadgesManager.ParticipantAndAssessmentEntries> newEntries = openBadgesManager.associateParticipantsWithAssessmentEntries(rootAssessmentEntries);
					for (OpenBadgesManager.ParticipantAndAssessmentEntries newEntry : newEntries) {
						participantsAndAssessmentEntries.put(newEntry.participant(), newEntry);
					}
				}

				Set<String> badgeClassRootIds = badgeCriteria.getGlobalBadgeClassRootIds();
				List<Identity> recipients = openBadgesManager.getBadgeAssertionIdentities(badgeClassRootIds);
				if (recipients != null && !recipients.isEmpty()) {
					for (Identity recipient : recipients) {
						if (!participantsAndAssessmentEntries.containsKey(recipient)) {
							participantsAndAssessmentEntries.put(recipient, new OpenBadgesManager.ParticipantAndAssessmentEntries(recipient, new ArrayList<>()));
						}
					}
				}

				for (OpenBadgesManager.ParticipantAndAssessmentEntries participantAndAssessmentEntries : participantsAndAssessmentEntries.values()) {
					Identity assessedIdentity = participantAndAssessmentEntries.participant();
					List<AssessmentEntry> rootAssessmentEntries = participantAndAssessmentEntries.assessmentEntries();
					if (badgeCriteria.allConditionsMet(null, null, assessedIdentity, false, 
							false, rootAssessmentEntries)) {
						BadgeEarnerRow row = new BadgeEarnerRow(assessedIdentity, userPropertyHandlers, getLocale());
						rows.add(row);
						earners.add(assessedIdentity);
					}
				}
			}

			createContext.setEarners(earners);
			return rows;
		}
	}
}
