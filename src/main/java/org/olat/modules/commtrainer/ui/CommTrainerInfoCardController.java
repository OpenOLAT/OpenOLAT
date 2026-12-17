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

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.elements.StaticTextElement;
import org.olat.core.gui.components.form.flexible.impl.FormLayoutContainer;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.translator.Translator;
import org.olat.core.util.StringHelper;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.ui.RepositoryEntryInfoCardController;

/**
 * The context card of the print view of a conversation: the info card of the
 * course (<code>RepositoryEntryInfoCardController</code>) with the rows of
 * the assessment info card (<code>AssessmentRepositoryEntryInfoCardController</code>,
 * course and course element ID, course element) and the rows of the trainer,
 * the scenario and the date of the conversation. The assessment info card
 * has no slot for more rows and fills its rows in its constructor, thus this
 * card extends the info card of the course and fills its rows after its own
 * fields are set.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerInfoCardController extends RepositoryEntryInfoCardController {

	private final String subIdent;
	private final String elementTitle;
	private final List<Row> trainerRows;

	/**
	 * @param entry The course
	 * @param subIdent The ident of the course element
	 * @param elementTitle The long title of the course element
	 * @param scenarioTitle The title of the scenario of the conversation
	 * @param date The start of the conversation, formatted, can be empty
	 */
	public CommTrainerInfoCardController(UserRequest ureq, WindowControl wControl, RepositoryEntry entry,
			String subIdent, String elementTitle, String scenarioTitle, String date) {
		super(ureq, wControl, entry);
		this.subIdent = subIdent;
		this.elementTitle = elementTitle;
		trainerRows = trainerRows(getTranslator(), scenarioTitle, date);
		initForm(ureq);
	}

	@Override
	protected void addInfoItems(FormLayoutContainer itemsCont) {
		uifactory.addStaticTextElement("course.and.node.id", "print.course.and.node.id",
				entry.getKey() + " / " + StringHelper.escapeHtml(subIdent), itemsCont);
		uifactory.addStaticTextElement("course.node", "print.course.node",
				StringHelper.escapeHtml(elementTitle), itemsCont);
		int count = 0;
		for (Row row : trainerRows) {
			StaticTextElement rowEl = uifactory.addStaticTextElement("trainer_" + count++, null, row.value(), itemsCont);
			rowEl.setLabel("noTransOnlyParam", new String[] { row.label() });
		}
	}

	/**
	 * The rows of the trainer. The info card renders the values as HTML: they
	 * are escaped here, as <code>AssessedIdentityLargeInfosController</code>
	 * escapes its group names. A row without a value is left out.
	 *
	 * @return The rows of the scenario and of the date of the conversation
	 */
	static List<Row> trainerRows(Translator translator, String scenarioTitle, String date) {
		List<Row> rows = new ArrayList<>(2);
		if (StringHelper.containsNonWhitespace(scenarioTitle)) {
			rows.add(new Row(translator.translate("print.scenario"), StringHelper.escapeHtml(scenarioTitle)));
		}
		if (StringHelper.containsNonWhitespace(date)) {
			rows.add(new Row(translator.translate("print.date"), StringHelper.escapeHtml(date)));
		}
		return List.copyOf(rows);
	}

	/**
	 * One row of the card: the translated label and the escaped value.
	 */
	record Row(String label, String value) {
		//
	}
}
