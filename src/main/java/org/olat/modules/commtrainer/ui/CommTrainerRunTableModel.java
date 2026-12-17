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

import org.olat.core.gui.components.form.flexible.impl.elements.table.DefaultFlexiTableDataModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiColumnDef;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableColumnModel;

/**
 * The runs of a Learner, the newest first. The headers follow the list of
 * the test sessions of the course element "Test"
 * (<code>QTI21AssessmentTestSessionTableModel</code>).
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerRunTableModel extends DefaultFlexiTableDataModel<CommTrainerRunRow> {

	public CommTrainerRunTableModel(FlexiTableColumnModel columnModel) {
		super(columnModel);
	}

	@Override
	public Object getValueAt(int row, int col) {
		CommTrainerRunRow runRow = getObject(row);
		return switch (RunCols.values()[col]) {
			case end -> runRow.getEnd();
			case duration -> runRow.getDuration();
			case turns -> Integer.valueOf(runRow.getLearnerTurns());
			case state -> runRow.getState();
			case score -> runRow;
			case passed -> runRow.getPassed();
			case rubric -> runRow;
			case counts -> Boolean.valueOf(runRow.isCounts());
			case access -> runRow.getCoachAccess();
			case share -> runRow.getShareLink();
			case delete -> runRow.getDeleteLink();
			case open -> Boolean.TRUE;
		};
	}

	public enum RunCols implements FlexiColumnDef {
		end("table.header.terminationTime"),
		duration("table.header.duration"),
		turns("table.header.turns"),
		state("table.header.status"),
		score("table.header.score"),
		passed("table.header.passed"),
		rubric("table.header.rubric"),
		counts("table.header.counts"),
		access("table.header.access"),
		share("table.header.share"),
		delete("table.header.delete"),
		open("table.header.open");

		private final String i18nKey;

		private RunCols(String i18nKey) {
			this.i18nKey = i18nKey;
		}

		@Override
		public String i18nHeaderKey() {
			return i18nKey;
		}
	}
}
