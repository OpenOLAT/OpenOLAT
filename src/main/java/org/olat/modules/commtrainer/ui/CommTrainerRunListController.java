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
import java.util.List;
import java.util.Locale;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.EscapeMode;
import org.olat.core.gui.components.emptystate.EmptyStateConfig;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FlexiTableElement;
import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.core.gui.components.form.flexible.impl.Form;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.form.flexible.impl.elements.table.DateTimeFlexiCellRenderer;
import org.olat.core.gui.components.form.flexible.impl.elements.table.DefaultFlexiColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiCellRenderer;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableComponent;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableDataModelFactory;
import org.olat.core.gui.components.form.flexible.impl.elements.table.SelectionEvent;
import org.olat.core.gui.components.form.flexible.impl.elements.table.StaticFlexiCellRenderer;
import org.olat.core.gui.components.form.flexible.impl.elements.table.TextFlexiCellRenderer;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.generic.closablewrapper.CloseableModalController;
import org.olat.core.gui.control.generic.modal.DialogBoxController;
import org.olat.core.gui.control.generic.modal.DialogBoxUIFactory;
import org.olat.core.gui.render.Renderer;
import org.olat.core.gui.render.StringOutput;
import org.olat.core.gui.render.URLBuilder;
import org.olat.core.gui.translator.Translator;
import org.olat.core.id.Identity;
import org.olat.core.util.Formatter;
import org.olat.core.util.StringHelper;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.assessment.ui.component.PassedCellRenderer;
import org.olat.modules.commtrainer.CommTrainerCoachRights;
import org.olat.modules.commtrainer.CommTrainerConfig;
import org.olat.modules.commtrainer.CommTrainerRunContext;
import org.olat.modules.commtrainer.CommTrainerRunService;
import org.olat.modules.commtrainer.CommTrainerRunService.CoachRuns;
import org.olat.modules.commtrainer.manager.CommTrainerPoints;
import org.olat.modules.commtrainer.manager.CommTrainerScoring;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerRun;
import org.olat.modules.commtrainer.model.CommTrainerRunState;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.ui.CommTrainerRunTableModel.RunCols;
import org.olat.repository.RepositoryEntry;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The runs of one Learner in the course element, the newest first, as the
 * course element "Test" lists the test sessions. Two views:
 * <ul>
 * <li>The Learner: all own runs, on the start view of the course element.
 * A run can be made available to the coaches (only upward, see
 * {@link CommTrainerRunService#widenCoachAccess}) and deleted while no
 * coach has access to it ({@link CommTrainerRunService#canDelete}).</li>
 * <li>A coach, an owner or an administrator in the assessment tool: the
 * runs that the Learner made available, and one line with the number of the
 * private runs, without their data. No actions; the detail of a run has the
 * correction of the points.</li>
 * </ul>
 * Every list and every detail is checked on the server
 * ({@link CommTrainerRunService#getCoachRuns}, {@link CommTrainerRunService#canView}).
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerRunListController extends FormBasicController {

	private static final String CMD_OPEN = "open";
	private static final String CMD_SHARE = "share";
	private static final String CMD_DELETE = "delete";

	private FlexiTableElement tableEl;
	private CommTrainerRunTableModel tableModel;

	private CloseableModalController cmc;
	private CommTrainerStoredRunController detailCtrl;
	private CommTrainerShareController shareCtrl;
	private DialogBoxController deleteDialog;

	private final Identity learner;
	private final RepositoryEntry courseEntry;
	/** The host of the list: the course element in the course */
	private final CommTrainerRunContext runContext;
	private final boolean coachView;
	private final boolean readOnly;
	private final CommTrainerCoachRights coachRights;
	private int counter = 0;
	private int numOfRuns = 0;

	@Autowired
	private CommTrainerRunService runService;

	/**
	 * The own runs of the Learner, in the form of the run view.
	 *
	 * @param rootForm The form of the run view
	 * @param runContext The host, with {@link CommTrainerRunContext#readOnly()}
	 *        for a read-only course: no actions
	 */
	public CommTrainerRunListController(UserRequest ureq, WindowControl wControl, Form rootForm, Identity learner,
			CommTrainerRunContext runContext) {
		super(ureq, wControl, LAYOUT_CUSTOM, "comm_trainer_run_list", rootForm);
		this.learner = learner;
		this.courseEntry = runContext.entry();
		this.runContext = runContext;
		this.coachView = false;
		this.readOnly = runContext.readOnly();
		this.coachRights = null;
		initForm(ureq);
		loadModel();
	}

	/**
	 * The runs of a Learner for a coach, in the assessment tool.
	 *
	 * @param runContext The host, in the context of the coach
	 * @param coachRights The rights of the coach, in a course the rights of
	 *        the assessment tool of the coach in this course
	 */
	public CommTrainerRunListController(UserRequest ureq, WindowControl wControl, Identity learner,
			CommTrainerRunContext runContext, CommTrainerCoachRights coachRights) {
		super(ureq, wControl, "comm_trainer_run_list");
		this.learner = learner;
		this.courseEntry = runContext.entry();
		this.runContext = runContext;
		this.coachView = true;
		this.readOnly = runContext.readOnly();
		this.coachRights = coachRights;
		initForm(ureq);
		loadModel();
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		ModuleConfiguration config = runContext.config();
		boolean scoring = CommTrainerScoring.isScoring(config);

		FlexiTableColumnModel columnsModel = FlexiTableDataModelFactory.createFlexiTableColumnModel();
		DefaultFlexiColumnModel endCol = new DefaultFlexiColumnModel(RunCols.end, CMD_OPEN,
				new DateTimeFlexiCellRenderer(getLocale()));
		endCol.setAlwaysVisible(true);
		columnsModel.addFlexiColumnModel(endCol);
		DefaultFlexiColumnModel durationCol = new DefaultFlexiColumnModel(RunCols.duration,
				new TextFlexiCellRenderer(EscapeMode.html));
		columnsModel.addFlexiColumnModel(durationCol);
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(RunCols.turns));
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(RunCols.state, new StateCellRenderer()));
		if (scoring) {
			columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(RunCols.score, new ScoreCellRenderer()));
			if (CommTrainerScoring.getCutValue(config) != null) {
				columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(RunCols.passed, new RunPassedCellRenderer(getLocale())));
			}
		}
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(RunCols.rubric, new RubricCellRenderer()));
		if (scoring) {
			columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(RunCols.counts, new CountsCellRenderer()));
		}
		columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(RunCols.access, new AccessCellRenderer()));
		if (!coachView && !readOnly) {
			columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(RunCols.share));
			columnsModel.addFlexiColumnModel(new DefaultFlexiColumnModel(RunCols.delete));
		}
		DefaultFlexiColumnModel openCol = new DefaultFlexiColumnModel(RunCols.open, CMD_OPEN,
				new StaticFlexiCellRenderer(translate("run.open"), CMD_OPEN));
		openCol.setAlwaysVisible(true);
		columnsModel.addFlexiColumnModel(openCol);

		tableModel = new CommTrainerRunTableModel(columnsModel);
		tableEl = uifactory.addTableElement(getWindowControl(), "runs", tableModel, 20, false, getTranslator(), formLayout);
		tableEl.setCustomizeColumns(false);
		tableEl.setNumOfRowsEnabled(false);
		tableEl.setElementCssClass("o_sel_commtrainer_runs");
		tableEl.setEmptyStateConfig(EmptyStateConfig.builder()
				.withMessageI18nKey("runs.empty")
				.build());
		flc.contextPut("coachView", Boolean.valueOf(coachView));
	}

	/**
	 * @return The number of the runs in the list
	 */
	public int getNumOfRuns() {
		return numOfRuns;
	}

	public void reload() {
		loadModel();
	}

	private void loadModel() {
		ModuleConfiguration config = runContext.config();
		boolean scoring = CommTrainerScoring.isScoring(config);
		List<CommTrainerRun> runs;
		int privateRuns = 0;
		if (coachView) {
			CoachRuns coachRuns = runService.getCoachRuns(getIdentity(), learner, courseEntry, runContext.subIdent(), coachRights);
			runs = coachRuns.runs();
			privateRuns = coachRuns.privateRuns();
		} else {
			runs = learner.getKey().equals(getIdentity().getKey())
					? runService.getRuns(learner, courseEntry, runContext.subIdent()) : List.of();
		}
		CommTrainerRun best = scoring ? runService.getBestRun(learner, courseEntry, runContext.subIdent(), runContext.config()) : null;
		Object max = config.get(CommTrainerConfig.CONFIG_KEY_SCORE_MAX);
		String maxText = max instanceof Float maxScore ? CommTrainerScoring.formatScore(maxScore) : "-";

		List<CommTrainerRunRow> rows = new ArrayList<>(runs.size());
		for (CommTrainerRun run : runs) {
			rows.add(forgeRow(run, best, scoring, config, maxText));
		}
		numOfRuns = rows.size();
		tableModel.setObjects(rows);
		tableEl.reset(true, true, true);
		flc.contextPut("privateRuns", coachView && privateRuns > 0
				? translate(privateRuns == 1 ? "runs.private.one" : "runs.private.many", Integer.toString(privateRuns))
				: null);
	}

	private CommTrainerRunRow forgeRow(CommTrainerRun run, CommTrainerRun best, boolean scoring,
			ModuleConfiguration config, String maxText) {
		String duration = run.getStart() == null || run.getEnd() == null ? null
				: Formatter.formatDurationCompact(Math.max(0, run.getEnd().getTime() - run.getStart().getTime()));
		String scoreText = null;
		Boolean passed = null;
		if (scoring) {
			Float score = runService.getScore(run, config);
			if (score != null) {
				scoreText = translate("table.score.of", CommTrainerScoring.formatScore(score), maxText);
				passed = CommTrainerScoring.passed(config, score);
			}
		}
		String rubricText = null;
		String rubricTitle = null;
		if (run.getState() == CommTrainerRunState.EVALUATED) {
			CommTrainerScenario scenario = runService.getScenario(run);
			CommTrainerEvaluation evaluation = runService.getEvaluation(run);
			if (scenario != null && scenario.criteria() != null && evaluation != null) {
				List<Double> criterionValues = CommTrainerPoints.values(scenario.criteria(), evaluation);
				List<String> values = new ArrayList<>();
				List<String> titles = new ArrayList<>();
				for (int i = 0; i < scenario.criteria().size(); i++) {
					Criterion criterion = scenario.criteria().get(i);
					Double value = criterionValues.get(i);
					String valueText = value == null ? "-" : CommTrainerScoring.formatScore(Float.valueOf(value.floatValue()));
					values.add(valueText);
					titles.add(criterion.name() + ": " + valueText);
				}
				rubricText = String.join(" · ", values);
				rubricTitle = String.join("; ", titles);
			}
		}
		boolean counts = best != null && best.getKey().equals(run.getKey());
		CommTrainerRunRow row = new CommTrainerRunRow(run, duration, scoreText, passed, rubricText, rubricTitle, counts);
		if (!coachView && !readOnly) {
			if (run.getCoachAccess() != CommTrainerCoachAccess.CONVERSATION) {
				FormLink shareLink = uifactory.addFormLink("share_" + (++counter), CMD_SHARE, "run.share", null, flc, Link.LINK);
				shareLink.setIconLeftCSS("o_icon o_icon-fw o_icon_share");
				shareLink.setElementCssClass("o_sel_commtrainer_run_share");
				shareLink.setUserObject(row);
				row.setShareLink(shareLink);
			}
			if (runService.canDelete(run, getIdentity(), runContext.subIdent(), runContext.config())) {
				FormLink deleteLink = uifactory.addFormLink("delete_" + (++counter), CMD_DELETE, "run.delete", null, flc, Link.LINK);
				deleteLink.setIconLeftCSS("o_icon o_icon-fw o_icon_delete_item");
				deleteLink.setElementCssClass("o_sel_commtrainer_run_delete");
				deleteLink.setUserObject(row);
				row.setDeleteLink(deleteLink);
			}
		}
		return row;
	}

	@Override
	protected void event(UserRequest ureq, Controller source, Event event) {
		if (source == shareCtrl) {
			if (event == Event.DONE_EVENT) {
				doShare(ureq, shareCtrl.getRunKey(), shareCtrl.getAccess());
			}
			cmc.deactivate();
			cleanUp();
		} else if (source == deleteDialog) {
			if (DialogBoxUIFactory.isYesEvent(event) && deleteDialog.getUserObject() instanceof Long runKey) {
				doDelete(ureq, runKey);
			}
			cleanUp();
		} else if (source == detailCtrl) {
			if (event == Event.CHANGED_EVENT) {
				loadModel();
				fireEvent(ureq, Event.CHANGED_EVENT);
			}
		} else if (source == cmc) {
			cleanUp();
		}
		super.event(ureq, source, event);
	}

	private void cleanUp() {
		removeAsListenerAndDispose(deleteDialog);
		removeAsListenerAndDispose(detailCtrl);
		removeAsListenerAndDispose(shareCtrl);
		removeAsListenerAndDispose(cmc);
		deleteDialog = null;
		detailCtrl = null;
		shareCtrl = null;
		cmc = null;
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if (source == tableEl && event instanceof SelectionEvent se && CMD_OPEN.equals(se.getCommand())) {
			CommTrainerRunRow row = tableModel.getObject(se.getIndex());
			if (row != null) {
				doOpen(ureq, row.getKey());
			}
		} else if (source instanceof FormLink link && link.getUserObject() instanceof CommTrainerRunRow row) {
			if (CMD_SHARE.equals(link.getCmd())) {
				doConfirmShare(ureq, row.getKey());
			} else if (CMD_DELETE.equals(link.getCmd())) {
				doConfirmDelete(ureq, row);
			}
		}
		super.formInnerEvent(ureq, source, event);
	}

	@Override
	protected void formOK(UserRequest ureq) {
		//
	}

	/**
	 * Opens the detail of a run: the run is loaded again and checked, never
	 * taken from the list only.
	 */
	private void doOpen(UserRequest ureq, Long runKey) {
		if (guardModalController(cmc)) {
			return;
		}
		CommTrainerRun run = runService.getRun(runKey);
		if (run == null || !isOfThisList(run)
				|| !runService.canView(getIdentity(), run, CommTrainerCoachAccess.EVALUATION, coachRights)) {
			showWarning("stored.evaluation.missing");
			loadModel();
			return;
		}
		detailCtrl = new CommTrainerStoredRunController(ureq, getWindowControl(), run, runContext, coachRights,
				coachView && !readOnly);
		listenTo(detailCtrl);
		String date = Formatter.getInstance(getLocale()).formatDateAndTime(run.getEnd());
		cmc = new CloseableModalController(getWindowControl(), translate("close"), detailCtrl.getInitialComponent(),
				true, translate("stored.evaluation.title", date));
		listenTo(cmc);
		cmc.activate();
	}

	private boolean isOfThisList(CommTrainerRun run) {
		return run.getIdentity().getKey().equals(learner.getKey())
				&& run.getEntry().getKey().equals(courseEntry.getKey())
				&& runContext.subIdent().equals(run.getSubIdent());
	}

	private void doConfirmShare(UserRequest ureq, Long runKey) {
		if (guardModalController(cmc)) {
			return;
		}
		CommTrainerRun run = runService.getRun(runKey);
		if (run == null || coachView || !run.getIdentity().getKey().equals(getIdentity().getKey()) || !isOfThisList(run)
				|| run.getCoachAccess() == CommTrainerCoachAccess.CONVERSATION) {
			loadModel();
			return;
		}
		shareCtrl = new CommTrainerShareController(ureq, getWindowControl(), run);
		listenTo(shareCtrl);
		cmc = new CloseableModalController(getWindowControl(), translate("close"), shareCtrl.getInitialComponent(),
				true, translate("share.title"));
		listenTo(cmc);
		cmc.activate();
	}

	private void doShare(UserRequest ureq, Long runKey, CommTrainerCoachAccess access) {
		CommTrainerRun run = runService.getRun(runKey);
		if (run != null && access != null && isOfThisList(run)
				&& runService.widenCoachAccess(run, access, getIdentity()) != null) {
			showInfo("share.done");
		}
		loadModel();
		fireEvent(ureq, Event.CHANGED_EVENT);
	}

	private void doConfirmDelete(UserRequest ureq, CommTrainerRunRow row) {
		String date = Formatter.getInstance(getLocale()).formatDateAndTime(row.getEnd());
		deleteDialog = activateYesNoDialog(ureq, translate("run.delete.title"),
				translate("run.delete.confirm", StringHelper.escapeHtml(date)), deleteDialog);
		deleteDialog.setUserObject(row.getKey());
	}

	private void doDelete(UserRequest ureq, Long runKey) {
		CommTrainerRun run = runService.getRun(runKey);
		if (run != null && isOfThisList(run) && runService.deleteOwnRun(run, getIdentity(), runContext.subIdent(), runContext.config())) {
			showInfo("run.delete.done");
		} else {
			showWarning("run.delete.refused");
		}
		loadModel();
		fireEvent(ureq, Event.CHANGED_EVENT);
	}

	/**
	 * Passed or failed as the assessment tool shows it; an empty cell for a
	 * run without points, not "Undefined": the run has no result.
	 */
	static class RunPassedCellRenderer implements FlexiCellRenderer {

		private final PassedCellRenderer delegate;

		RunPassedCellRenderer(Locale locale) {
			delegate = new PassedCellRenderer(locale);
		}

		@Override
		public void render(Renderer renderer, StringOutput target, Object cellValue, int row,
				FlexiTableComponent source, URLBuilder ubu, Translator translator) {
			if (cellValue instanceof Boolean) {
				delegate.render(renderer, target, cellValue, row, source, ubu, translator);
			}
		}
	}

	/**
	 * The state of a run as a label.
	 */
	private static class StateCellRenderer implements FlexiCellRenderer {

		@Override
		public void render(Renderer renderer, StringOutput target, Object cellValue, int row,
				FlexiTableComponent source, URLBuilder ubu, Translator translator) {
			if (cellValue instanceof CommTrainerRunState state) {
				target.append("<span class=\"o_labeled_light o_commtrainer_run_state_").append(state.name().toLowerCase())
					.append("\">").append(StringHelper.escapeHtml(translator.translate("run.state." + state.name()))).append("</span>");
			}
		}
	}

	/**
	 * "x of y", marked when a coach corrected the points of the AI.
	 */
	private static class ScoreCellRenderer implements FlexiCellRenderer {

		@Override
		public void render(Renderer renderer, StringOutput target, Object cellValue, int row,
				FlexiTableComponent source, URLBuilder ubu, Translator translator) {
			if (cellValue instanceof CommTrainerRunRow runRow && runRow.getScoreText() != null) {
				target.append(StringHelper.escapeHtml(runRow.getScoreText()));
				if (runRow.isCorrected()) {
					target.append(" <span class=\"o_small o_muted\">(")
						.append(StringHelper.escapeHtml(translator.translate("table.score.corrected"))).append(")</span>");
				}
			}
		}
	}

	/**
	 * The values of the criteria, the names in the tooltip and for the
	 * screen reader.
	 */
	private static class RubricCellRenderer implements FlexiCellRenderer {

		@Override
		public void render(Renderer renderer, StringOutput target, Object cellValue, int row,
				FlexiTableComponent source, URLBuilder ubu, Translator translator) {
			if (cellValue instanceof CommTrainerRunRow runRow && runRow.getRubricText() != null) {
				String title = StringHelper.escapeHtml(runRow.getRubricTitle());
				target.append("<span class=\"o_nowrap\" title=\"").append(title).append("\" aria-hidden=\"true\">")
					.append(StringHelper.escapeHtml(runRow.getRubricText())).append("</span>")
					.append("<span class=\"sr-only\">").append(title).append("</span>");
			}
		}
	}

	/**
	 * The run that counts for the score.
	 */
	private static class CountsCellRenderer implements FlexiCellRenderer {

		@Override
		public void render(Renderer renderer, StringOutput target, Object cellValue, int row,
				FlexiTableComponent source, URLBuilder ubu, Translator translator) {
			if (Boolean.TRUE.equals(cellValue)) {
				target.append("<span class=\"o_labeled_light o_commtrainer_run_counts\"><i class=\"o_icon o_icon-fw o_icon_check\" aria-hidden=\"true\"> </i> ")
					.append(StringHelper.escapeHtml(translator.translate("table.counts"))).append("</span>");
			}
		}
	}

	/**
	 * What the coaches see of the run.
	 */
	private static class AccessCellRenderer implements FlexiCellRenderer {

		@Override
		public void render(Renderer renderer, StringOutput target, Object cellValue, int row,
				FlexiTableComponent source, URLBuilder ubu, Translator translator) {
			if (cellValue instanceof CommTrainerCoachAccess access) {
				String icon = switch (access) {
					case PRIVATE -> "o_icon_locked";
					case EVALUATION -> "o_icon_eye";
					case CONVERSATION -> "o_icon_comments";
				};
				target.append("<span class=\"o_nowrap\"><i class=\"o_icon o_icon-fw ").append(icon).append("\" aria-hidden=\"true\"> </i> ")
					.append(StringHelper.escapeHtml(translator.translate("run.access." + access.name()))).append("</span>");
			}
		}
	}
}
