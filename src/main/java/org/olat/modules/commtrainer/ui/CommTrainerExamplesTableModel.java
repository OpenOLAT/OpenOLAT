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

import java.util.List;

import org.olat.core.gui.components.form.flexible.impl.elements.table.DefaultFlexiTableDataModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiColumnDef;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.KeyedFlexiTableDataModel;

/**
 * The examples of scenarios in the administration of the Communication
 * Trainer. The values come from the files: the table renders them as plain
 * text.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerExamplesTableModel extends DefaultFlexiTableDataModel<CommTrainerExamplesTableModel.ExampleRow>
		implements KeyedFlexiTableDataModel<CommTrainerExamplesTableModel.ExampleRow> {

	/**
	 * One example, with the texts of the columns.
	 *
	 * @param fileName The file name in the folder of the examples
	 * @param title The title of the scenario
	 * @param model The name of the communication model, or the key of an unknown model
	 * @param language The name of the language with its code
	 * @param medium The name of the medium
	 * @param status "Usable" or the first finding of the example
	 */
	public record ExampleRow(String fileName, String title, String model, String language, String medium,
			String status) {
		//
	}

	public enum ExampleCols implements FlexiColumnDef {
		fileName("admin.examples.file"),
		title("field.title"),
		model("field.model"),
		language("admin.examples.language"),
		medium("field.channel"),
		status("admin.examples.usable");

		private final String i18nKey;

		private ExampleCols(String i18nKey) {
			this.i18nKey = i18nKey;
		}

		@Override
		public String i18nHeaderKey() {
			return i18nKey;
		}
	}

	public CommTrainerExamplesTableModel(FlexiTableColumnModel columnModel) {
		super(columnModel);
	}

	public void setRows(List<ExampleRow> rows) {
		setObjects(rows);
	}

	@Override
	public Object getObjectKey(ExampleRow row) {
		return row.fileName();
	}

	@Override
	public Object getValueAt(int row, int col) {
		ExampleRow example = getObject(row);
		return switch (ExampleCols.values()[col]) {
			case fileName -> example.fileName();
			case title -> example.title();
			case model -> example.model();
			case language -> example.language();
			case medium -> example.medium();
			case status -> example.status();
		};
	}
}
