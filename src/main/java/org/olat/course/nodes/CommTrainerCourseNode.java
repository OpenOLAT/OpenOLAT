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
package org.olat.course.nodes;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Date;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.ZipOutputStream;

import org.apache.logging.log4j.Logger;
import org.olat.core.CoreSpringFactory;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.stack.BreadcrumbPanel;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.generic.tabbable.TabbableController;
import org.olat.core.id.Identity;
import org.olat.core.id.Organisation;
import org.olat.core.logging.Tracing;
import org.olat.core.util.Formatter;
import org.olat.core.util.StringHelper;
import org.olat.core.util.i18n.I18nManager;
import org.olat.course.archiver.ScoreAccountingHelper;
import org.olat.course.ICourse;
import org.olat.course.editor.CourseEditorEnv;
import org.olat.course.editor.NodeEditController;
import org.olat.course.editor.PublishEvents;
import org.olat.course.editor.StatusDescription;
import org.olat.course.nodes.commtrainer.CommTrainerCourseAssessmentService;
import org.olat.course.nodes.commtrainer.ui.CommTrainerCoachRunController;
import org.olat.course.nodes.commtrainer.ui.CommTrainerEditController;
import org.olat.course.run.navigation.NodeRunConstructionResult;
import org.olat.course.run.userview.CourseNodeSecurityCallback;
import org.olat.course.run.userview.UserCourseEnvironment;
import org.olat.course.run.userview.VisibilityFilter;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.assessment.Role;
import org.olat.modules.commtrainer.CommTrainerCoachRights;
import org.olat.modules.commtrainer.CommTrainerConfig;
import org.olat.modules.commtrainer.CommTrainerRunContext;
import org.olat.modules.commtrainer.CommTrainerRunService;
import org.olat.modules.commtrainer.manager.InstructionGeneration;
import org.olat.modules.commtrainer.manager.ScenarioFields;
import org.olat.modules.commtrainer.manager.ScenarioFinding;
import org.olat.modules.commtrainer.manager.ScenarioResolver;
import org.olat.modules.commtrainer.manager.ScenarioResolver.ResolvedScenario;
import org.olat.modules.commtrainer.manager.ScenarioRubric;
import org.olat.modules.commtrainer.manager.ScenarioRubric.Reading;
import org.olat.modules.commtrainer.manager.ScenarioValidator;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.ui.CommTrainerRunArchive;
import org.olat.modules.commtrainer.ui.CommTrainerRunController;
import org.olat.modules.forms.EvaluationFormManager;
import org.olat.modules.forms.handler.EvaluationFormResource;
import org.olat.modules.forms.model.xml.Form;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryImportExport;
import org.olat.repository.RepositoryEntryImportExportLinkEnum;
import org.olat.repository.RepositoryEntryStatusEnum;
import org.olat.repository.RepositoryManager;
import org.olat.repository.handlers.RepositoryHandler;
import org.olat.repository.handlers.RepositoryHandlerFactory;
import org.olat.user.UserManager;
import org.olat.user.propertyhandlers.UserPropertyHandler;

/**
 * The course element "Communication Trainer": a Learner talks with an AI Simulated
 * person, an AI Facilitator watches the conversation and gives an evaluation
 * at the end. The course element stores its scenario as JSON in its module
 * configuration ({@link CommTrainerConfig#CONFIG_KEY_SCENARIO}); the Author edits it in the
 * course editor, see {@link ScenarioResolver}. A new course element has no
 * scenario: the course editor reports the missing scenario, and the run view
 * starts no conversation.
 * <p>
 * A conversation of a participant that ends evaluated, too short or
 * discarded counts as an attempt and sets the status done. With the score
 * on (tab "Grading") the course element gives the score of the best run
 * and, with a cut value, passed. A maximum number of attempts is optional.
 * See
 * {@link org.olat.course.nodes.commtrainer.CommTrainerAssessmentConfig} and
 * {@link CommTrainerCourseAssessmentService}.
 * <p>
 * The rubric of the evaluation is a form (learning resource), referenced by
 * its soft key ({@link CommTrainerConfig#CONFIG_KEY_FORM_SOFTKEY}) as in the course element
 * "Form". The form holds only the rubrics: their rows are copied into the
 * stored scenario as the criteria, see {@link ScenarioRubric}; a conversation
 * never reads the form. The texts of the debriefing are fixed blocks of the
 * scenario.
 * <p>
 * Each finished conversation of a participant is stored as a run
 * ({@link CommTrainerRunService}): the evaluation, the copy of the played
 * scenario, the turns and the audio. The deletion of the course element
 * deletes its runs, the reset of the data of a Learner deletes the runs of
 * the Learner. The export and the copy of the course contain no run. The
 * course archive, the archive of a reset and the archive of a deleted
 * course element contain the transcripts and the evaluations that the
 * coaches see, see {@link #archiveNodeData}.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerCourseNode extends AbstractAccessableCourseNode {

	private static final long serialVersionUID = 4283019174528731056L;
	/** The type of the course element, see {@link CommTrainerConfig#TYPE} */
	public static final String TYPE = CommTrainerConfig.TYPE;

	private static final Logger log = Tracing.createLoggerFor(CommTrainerCourseNode.class);

	public CommTrainerCourseNode() {
		super(TYPE);
	}

	/**
	 * @return The form of the evaluation, <code>null</code> without one or if
	 *         its soft key is unknown
	 */
	@Override
	public RepositoryEntry getReferencedRepositoryEntry() {
		String softkey = ScenarioRubric.getFormSoftkey(getModuleConfiguration());
		if (softkey == null) {
			return null;
		}
		return CoreSpringFactory.getImpl(RepositoryManager.class).lookupRepositoryEntryBySoftkey(softkey, false);
	}

	/**
	 * A course element with a form references it: the publishing adds the
	 * reference that keeps the form from being deleted.
	 */
	@Override
	public boolean needsReferenceToARepositoryEntry() {
		return ScenarioRubric.getFormSoftkey(getModuleConfiguration()) != null;
	}

	@Override
	public StatusDescription isConfigValid() {
		if (oneClickStatusCache != null) { return oneClickStatusCache[0]; }

		List<StatusDescription> errors = configErrors();
		return errors.isEmpty() ? StatusDescription.NOERROR : errors.get(0);
	}

	/**
	 * The errors that block the publishing, in the order of their check: the
	 * course element needs a stored scenario that passes the check of the
	 * editor, a form with a fitting rubric and a current snapshot, and then
	 * generated instructions for exactly this scenario. The instructions are
	 * checked only when nothing before failed: each earlier fix generates
	 * them again.
	 *
	 * @return The errors, empty if the course element can be published
	 */
	List<StatusDescription> configErrors() {
		List<StatusDescription> errors = new ArrayList<>(2);
		ModuleConfiguration config = getModuleConfiguration();
		ResolvedScenario resolved = ScenarioResolver.resolve(config);
		if (resolved.origin() == ScenarioResolver.Origin.MISSING) {
			errors.add(configError("config.scenario.missing.short", "config.scenario.missing"));
			return errors;
		}
		List<ScenarioFinding> findings = resolved.isAvailable() ? ScenarioValidator.check(resolved.scenario()) : null;
		if (findings != null && !findings.isEmpty() && onlyEvaluationFields(findings)) {
			errors.add(configError("config.scenario.invalid.short", "config.scenario.invalid.evaluation",
					CommTrainerEditController.PANE_TAB_EVALUATION));
		} else if (findings == null || !findings.isEmpty()) {
			errors.add(configError("config.scenario.invalid.short", "config.scenario.invalid"));
		}
		StatusDescription rubricError = rubricError(config);
		if (rubricError != null) {
			errors.add(rubricError);
		}
		if (errors.isEmpty()) {
			StatusDescription instructionsError = instructionsError(config);
			if (instructionsError != null) {
				errors.add(instructionsError);
			}
		}
		return errors;
	}

	/**
	 * The instructions must be generated for the stored scenario with the
	 * templates of this release. Compares the stored values and runs the
	 * checks of a missing generation: no compile, no file. The error opens
	 * the tab "AI prompts" with "Regenerate", or the tab "Evaluation" when
	 * only fields of the section "Evaluation and feedback" fail.
	 *
	 * @return The error, <code>null</code> if the instructions are current
	 */
	private StatusDescription instructionsError(ModuleConfiguration config) {
		if (InstructionGeneration.isCurrent(config)) {
			return null;
		}
		if (InstructionGeneration.getRecord(config) == null) {
			List<ScenarioFinding> findings = InstructionGeneration.status(config).findings();
			if (!findings.isEmpty() && onlyEvaluationFields(findings)) {
				return configError("config.instructions.missing.short", "config.instructions.missing.evaluation",
						CommTrainerEditController.PANE_TAB_EVALUATION);
			}
			return configError("config.instructions.missing.short", "config.instructions.missing",
					CommTrainerEditController.PANE_TAB_PROMPTS);
		}
		return configError("config.instructions.outdated.short", "config.instructions.outdated",
				CommTrainerEditController.PANE_TAB_PROMPTS);
	}

	/**
	 * @return true if every finding belongs to the section "Evaluation and
	 *         feedback" of the tab "Evaluation"
	 */
	private static boolean onlyEvaluationFields(List<ScenarioFinding> findings) {
		return findings.stream().allMatch(finding -> ScenarioFields.isEvaluationField(finding.field()));
	}

	/**
	 * The stored scenario needs a form that exists and whose rubric fits, and
	 * the criteria of the scenario must be a snapshot of this rubric. Reads
	 * the form file: only the course editor checks the status.
	 *
	 * @return The error, <code>null</code> if the form and the snapshot are fine
	 */
	private StatusDescription rubricError(ModuleConfiguration config) {
		String softkey = ScenarioRubric.getFormSoftkey(config);
		if (softkey == null) {
			return rubricConfigError("config.form.missing.short", "config.form.missing");
		}
		RepositoryEntry formEntry = getReferencedRepositoryEntry();
		if (formEntry == null || formEntry.getEntryStatus() == RepositoryEntryStatusEnum.deleted
				|| formEntry.getEntryStatus() == RepositoryEntryStatusEnum.trash) {
			return rubricConfigError("config.form.deleted.short", "config.form.deleted");
		}
		Reading reading = ScenarioRubric.read(loadForm(formEntry));
		if (!reading.isUsable()) {
			return rubricConfigError("config.form.unusable.short", "config.form.unusable");
		}
		if (!ScenarioRubric.isSnapshotCurrent(config, softkey, reading)) {
			return rubricConfigError("config.form.changed.short", "config.form.changed");
		}
		return null;
	}

	/**
	 * Test seam.
	 *
	 * @return The form of the entry, <code>null</code> if it cannot be read
	 */
	Form loadForm(RepositoryEntry formEntry) {
		try {
			return CoreSpringFactory.getImpl(EvaluationFormManager.class).loadForm(formEntry);
		} catch (RuntimeException e) {
			log.warn("Communication Trainer: the form of the evaluation cannot be read [entry={}]", formEntry.getKey(), e);
			return null;
		}
	}

	private StatusDescription configError(String shortKey, String longKey) {
		return configError(shortKey, longKey, CommTrainerEditController.PANE_TAB_CONFIG);
	}

	private StatusDescription rubricConfigError(String shortKey, String longKey) {
		return configError(shortKey, longKey, CommTrainerEditController.PANE_TAB_EVALUATION);
	}

	private StatusDescription configError(String shortKey, String longKey, String paneKey) {
		StatusDescription sd = new StatusDescription(StatusDescription.ERROR, shortKey, longKey, null,
				CommTrainerRunController.class.getPackageName());
		sd.setDescriptionForUnit(getIdent());
		sd.setActivateableViewIdentifier(paneKey);
		return sd;
	}

	@Override
	public StatusDescription[] isConfigValid(CourseEditorEnv cev) {
		return configErrors().toArray(new StatusDescription[0]);
	}

	@Override
	public TabbableController createEditController(UserRequest ureq, WindowControl wControl, BreadcrumbPanel stackPanel,
			ICourse course, UserCourseEnvironment userCourseEnv) {
		CourseNode courseNode = course.getEditorTreeModel().getCourseNode(userCourseEnv.getCourseEditorEnv().getCurrentCourseNodeId());
		RepositoryEntry courseEntry = course.getCourseEnvironment().getCourseGroupManager().getCourseEntry();
		CommTrainerEditController commTrainerEditController = new CommTrainerEditController(ureq, wControl,
				courseNode.getModuleConfiguration(), courseEntry, courseNode.getIdent());
		NodeEditController nodeEditController = new NodeEditController(ureq, wControl, stackPanel, course, courseNode,
				userCourseEnv, commTrainerEditController);
		nodeEditController.addControllerListener(commTrainerEditController);
		return nodeEditController;
	}

	/**
	 * The form travels with the course export, as in the course element "Form".
	 */
	@Override
	public void exportNode(File exportDirectory, ICourse course, RepositoryEntryImportExportLinkEnum withReferences) {
		RepositoryEntry formEntry = getReferencedRepositoryEntry();
		if (formEntry == null) {
			return;
		}
		if (withReferences == RepositoryEntryImportExportLinkEnum.WITH_REFERENCE
				|| withReferences == RepositoryEntryImportExportLinkEnum.WITH_SOFT_KEY) {
			File fExportDirectory = new File(exportDirectory, getIdent());
			fExportDirectory.mkdirs();
			RepositoryEntryImportExport reie = new RepositoryEntryImportExport(formEntry, fExportDirectory);
			reie.exportDoExport(withReferences);
		}
	}

	/**
	 * Imports the exported form as a new learning resource. The snapshot of
	 * the scenario follows the copy of the form. Without the form the
	 * scenario keeps its criteria and the course editor asks for a form.
	 * The record of the instructions is not trusted, see
	 * {@link #storeImportedScenario(ModuleConfiguration)}.
	 */
	@Override
	public void importNode(File importDirectory, ICourse course, Identity owner, Organisation organisation, Locale locale,
			RepositoryEntryImportExportLinkEnum withReferences) {
		RepositoryEntryImportExport rie = new RepositoryEntryImportExport(importDirectory, getIdent());
		if (withReferences == RepositoryEntryImportExportLinkEnum.WITH_REFERENCE && rie.anyExportedPropertiesAvailable()) {
			RepositoryHandler handler = RepositoryHandlerFactory.getInstance().getRepositoryHandler(EvaluationFormResource.TYPE_NAME);
			RepositoryEntry formEntry = handler.importResource(owner, rie.getInitialAuthor(), rie.getDisplayName(),
					rie.getDescription(), RepositoryEntryImportExportLinkEnum.NONE, organisation, locale,
					rie.importGetExportedFile(), null);
			ScenarioRubric.replaceFormReference(getModuleConfiguration(), formEntry.getSoftkey());
		} else if (withReferences != RepositoryEntryImportExportLinkEnum.WITH_SOFT_KEY) {
			ScenarioRubric.removeFormReference(getModuleConfiguration());
		}
		storeImportedScenario(getModuleConfiguration());
	}

	/**
	 * The publishing trusts the record of the instructions if its hash is
	 * the stored hash of the scenario. An imported course can bring any
	 * record and any hash: the imported scenario is stored again with
	 * {@link ScenarioResolver#store(ModuleConfiguration, CommTrainerScenario)},
	 * which computes the hash and generates the instructions with the checks
	 * of the editor and the input guard. A scenario that fails a check has no
	 * record; a scenario that cannot be read loses its record.
	 *
	 * @param config The module configuration of the imported course element
	 */
	static void storeImportedScenario(ModuleConfiguration config) {
		ResolvedScenario resolved = ScenarioResolver.resolve(config);
		if (resolved.isAvailable()) {
			ScenarioResolver.store(config, resolved.scenario());
		} else {
			config.remove(CommTrainerConfig.CONFIG_KEY_INSTRUCTIONS);
		}
	}

	/**
	 * The score of every participant from the best run with the published
	 * configuration, as the course element "Task" calculates the score again
	 * on publish (<code>GTACourseNode.updateOnPublish</code>): a change of
	 * sum or average, of the scaling factor or of the cut value applies to
	 * the runs played before.
	 */
	@Override
	public void updateOnPublish(Locale locale, ICourse course, Identity publisher, PublishEvents publishEvents) {
		super.updateOnPublish(locale, course, publisher, publishEvents);
		CoreSpringFactory.getImpl(CommTrainerCourseAssessmentService.class).recalculateScores(course, this, publisher);
	}

	/**
	 * Deletes the runs of the course element, with their turns and audio.
	 */
	@Override
	public void cleanupOnDelete(ICourse course) {
		super.cleanupOnDelete(course);

		RepositoryEntry courseEntry = course.getCourseEnvironment().getCourseGroupManager().getCourseEntry();
		CoreSpringFactory.getImpl(CommTrainerRunService.class).deleteRuns(courseEntry, getIdent());
	}

	/**
	 * The course archive and the archive of a deleted course element (and of
	 * a course before its permanent deletion): the overview table of the
	 * runs and per run the transcript and the evaluation, see
	 * {@link CommTrainerRunArchive}. The archive shows what the coaches
	 * see: a private run is a row of the table without files, a run with
	 * "Evaluation only" has no transcript. The Learners are the ones of the
	 * archive options, as in the course element "Task". Without options (the
	 * archive of a deletion) the person who gets the archive is not known:
	 * the archive shows what the coaches see.
	 */
	@Override
	public boolean archiveNodeData(Locale locale, ICourse course, ArchiveOptions options, ZipOutputStream exportStream,
			String path, String charset) {
		String dirName;
		if (StringHelper.containsNonWhitespace(path)) {
			dirName = path;
		} else {
			dirName = TYPE + "_" + StringHelper.transformDisplayNameToFileSystemName(getShortName())
					+ "_" + Formatter.formatDatetimeFilesystemSave(new Date());
		}
		List<Identity> learners = ScoreAccountingHelper.loadUsers(course.getCourseEnvironment(), options);
		Identity doer = options == null ? null : options.getDoer();
		RepositoryEntry courseEntry = course.getCourseEnvironment().getCourseGroupManager().getCourseEntry();
		runArchive(courseEntry, doer, learners, locale).archive(learners, true, dirName, exportStream);
		return true;
	}

	/**
	 * The runs of the Learner before the reset deletes them, for the person
	 * who resets: what the coaches see, all of it for the Learner who resets
	 * the own data. In the language of the Learner, as the course element
	 * "Form".
	 */
	@Override
	public void archiveForResetUserData(UserCourseEnvironment assessedUserCourseEnv, ZipOutputStream archiveStream,
			String path, Identity doer, Role by) {
		Identity assessedIdentity = assessedUserCourseEnv.getIdentityEnvironment().getIdentity();
		Locale locale = CoreSpringFactory.getImpl(I18nManager.class)
				.getLocaleOrDefault(assessedIdentity.getUser().getPreferences().getLanguage());
		RepositoryEntry courseEntry = assessedUserCourseEnv.getCourseEnvironment().getCourseGroupManager().getCourseEntry();
		List<Identity> learners = List.of(assessedIdentity);
		runArchive(courseEntry, doer, learners, locale).archive(learners, false, path, archiveStream);
		super.archiveForResetUserData(assessedUserCourseEnv, archiveStream, path, doer, by);
	}

	/**
	 * @param doer The person who gets the archive, <code>null</code> if not known
	 * @param learners The Learners that the person archives: the scope of the
	 *        archive is the assessment right of the person in the archive
	 */
	private CommTrainerRunArchive runArchive(RepositoryEntry courseEntry, Identity doer, List<Identity> learners,
			Locale locale) {
		Set<Long> learnerKeys = learners.stream().map(Identity::getKey).collect(Collectors.toSet());
		CommTrainerCoachRights rights = (viewer, learner, entry, subIdent) -> learner != null
				&& learnerKeys.contains(learner.getKey());
		List<UserPropertyHandler> userPropertyHandlers = CoreSpringFactory.getImpl(UserManager.class)
				.getUserPropertyHandlersFor(ScoreAccountingHelper.class.getCanonicalName(), true);
		String title = StringHelper.containsNonWhitespace(getLongTitle()) ? getLongTitle() : getShortTitle();
		return new CommTrainerRunArchive(courseEntry, getIdent(), title, getModuleConfiguration(),
				doer == null ? CommTrainerRunArchive.UNKNOWN_VIEWER : doer, rights, userPropertyHandlers, locale);
	}

	/**
	 * Deletes all runs of the Learner in this course element.
	 */
	@Override
	public void resetUserData(UserCourseEnvironment assessedUserCourseEnv, Identity identity, Role by) {
		Identity assessedIdentity = assessedUserCourseEnv.getIdentityEnvironment().getIdentity();
		RepositoryEntry courseEntry = assessedUserCourseEnv.getCourseEnvironment().getCourseGroupManager().getCourseEntry();
		CoreSpringFactory.getImpl(CommTrainerRunService.class).deleteRuns(assessedIdentity, courseEntry, getIdent());
		super.resetUserData(assessedUserCourseEnv, identity, by);
	}

	/**
	 * A coach, an owner or an administrator of the course who is not a
	 * participant gets the coach view, as in the course element "Form". A
	 * participant gets the view of a Learner.
	 *
	 * @return true for the coach view
	 */
	static boolean isCoachView(boolean participant, boolean coach, boolean admin) {
		return !participant && (coach || admin);
	}

	@Override
	public NodeRunConstructionResult createNodeRunConstructionResult(UserRequest ureq, WindowControl wControl,
			UserCourseEnvironment userCourseEnv, CourseNodeSecurityCallback nodeSecCallback, String nodecmd,
			VisibilityFilter visibilityFilter) {
		Controller runCtrl;
		if (isCoachView(userCourseEnv.isParticipant(), userCourseEnv.isCoach(), userCourseEnv.isAdmin())) {
			runCtrl = new CommTrainerCoachRunController(ureq, wControl, userCourseEnv, this);
		} else {
			// a participant, and a guest who gets the message of the run view
			CommTrainerRunContext runContext = CoreSpringFactory.getImpl(CommTrainerCourseAssessmentService.class)
					.createRunContext(userCourseEnv, this, false);
			runCtrl = new CommTrainerRunController(ureq, wControl, runContext);
		}
		Controller ctrl = TitledWrapperHelper.getWrapper(ureq, wControl, runCtrl, userCourseEnv, this, "o_icon_chats");
		return new NodeRunConstructionResult(ctrl);
	}
}
