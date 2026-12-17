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
package org.olat.course.nodes.commtrainer.ui;

import java.util.Map;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.impl.elements.table.DefaultFlexiColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiCellRenderer;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableComponent;
import org.olat.core.gui.components.stack.TooledStackedPanel;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.render.Renderer;
import org.olat.core.gui.render.StringOutput;
import org.olat.core.gui.render.URLBuilder;
import org.olat.core.gui.translator.Translator;
import org.olat.core.util.Util;
import org.olat.course.assessment.ui.tool.IdentityListCourseNodeController;
import org.olat.course.assessment.ui.tool.IdentityListCourseNodeTableModel.IdentityCourseElementCols;
import org.olat.course.nodes.CourseNode;
import org.olat.course.run.userview.UserCourseEnvironment;
import org.olat.modules.assessment.ui.AssessedIdentityElementRow;
import org.olat.modules.assessment.ui.AssessmentToolContainer;
import org.olat.modules.assessment.ui.AssessmentToolSecurityCallback;
import org.olat.modules.commtrainer.CommTrainerRunService;
import org.olat.modules.commtrainer.ui.CommTrainerRunController;
import org.olat.modules.commtrainer.ui.CommTrainerRunListController;
import org.olat.repository.RepositoryEntry;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The participants of the course element "Communication Trainer" in the
 * assessment tool and in the coach view: the standard list with score,
 * passed, attempts and status, and the number of the runs that the
 * coaches may see (access evaluation or conversation). The rows are the
 * participants that the coach may assess; the number counts no private
 * run. A click on a participant opens the assessment of the participant
 * with the list of the runs ({@link CommTrainerRunListController}).
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerIdentityListController extends IdentityListCourseNodeController {

	/** Set by {@link #reload(UserRequest)}, which the constructor of the list calls: no initializer */
	private Map<Long, Long> runCounts;

	@Autowired
	private CommTrainerRunService runService;

	public CommTrainerIdentityListController(UserRequest ureq, WindowControl wControl, TooledStackedPanel stackPanel,
			RepositoryEntry courseEntry, CourseNode courseNode, UserCourseEnvironment coachCourseEnv,
			AssessmentToolContainer toolContainer, AssessmentToolSecurityCallback assessmentCallback, boolean showTitle) {
		super(ureq, wControl, stackPanel, courseEntry, courseNode, coachCourseEnv, toolContainer, assessmentCallback, showTitle);
	}

	@Override
	protected void initStatusColumns(FlexiTableColumnModel columnsModel) {
		super.initStatusColumns(columnsModel);
		Translator trainerTranslator = Util.createPackageTranslator(CommTrainerRunController.class, getLocale());
		// the value of the cell is the row: the number comes from the map of the runs, not from the model
		DefaultFlexiColumnModel runsCol = new DefaultFlexiColumnModel("table.header.runs",
				IdentityCourseElementCols.attempts.ordinal(), new RunsCellRenderer());
		runsCol.setHeaderLabel(trainerTranslator.translate("table.header.runs"));
		runsCol.setSortable(false);
		columnsModel.addFlexiColumnModel(runsCol);
	}

	/**
	 * @return true, also without a score and without a maximum of attempts:
	 *         the details of a participant list the conversations that the
	 *         coach may see, and a participant can release a private
	 *         conversation for the coach on a course element without score
	 */
	@Override
	protected boolean isSelectable() {
		return true;
	}

	@Override
	public void reload(UserRequest ureq) {
		runCounts = runService.countCoachRuns(courseEntry, courseNode.getIdent());
		super.reload(ureq);
	}

	private class RunsCellRenderer implements FlexiCellRenderer {

		@Override
		public void render(Renderer renderer, StringOutput target, Object cellValue, int row,
				FlexiTableComponent source, URLBuilder ubu, Translator translator) {
			Object rowObject = source.getFormItem().getTableDataModel().getObject(row);
			if (rowObject instanceof AssessedIdentityElementRow identityRow && runCounts != null) {
				Long count = runCounts.get(identityRow.getIdentityKey());
				target.append(count == null ? 0L : count.longValue());
			}
		}
	}
}
