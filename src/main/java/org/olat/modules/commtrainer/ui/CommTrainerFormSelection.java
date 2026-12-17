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

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.translator.Translator;
import org.olat.core.id.Organisation;
import org.olat.modules.commtrainer.manager.ScenarioFinding;
import org.olat.modules.commtrainer.manager.ScenarioRubric.Reading;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.ui.RepositoryEntrySelectionController;

/**
 * The form with the rubric of the evaluation as the host chooses it, in a
 * course the tab "Evaluation" of the course element. The wizard of a new
 * scenario ({@link ScenarioCreateContext}) offers the same choice in its
 * step "Form".
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public interface CommTrainerFormSelection {

	/**
	 * @return The chosen form, <code>null</code> without one
	 */
	public RepositoryEntry getFormEntry();

	/**
	 * @return The search of the forms that the host offers
	 */
	public RepositoryEntrySelectionController createFormSelection(UserRequest ureq, WindowControl wControl);

	/**
	 * @return The title of the search of the forms
	 */
	public String getFormSelectionTitle();

	/**
	 * @return The organisation of a new form
	 */
	public Organisation formOrganisation();

	/**
	 * @return What to change in the form: the introduction and the findings
	 *         of the rubric as a list, HTML
	 */
	public static String unusableWarning(Translator translator, Reading reading) {
		StringBuilder sb = new StringBuilder();
		sb.append(translator.translate("evaluation.form.unusable")).append("<ul>");
		for (ScenarioFinding finding : reading.findings()) {
			sb.append("<li>").append(translator.translate(finding.messageKey(), finding.argsArray())).append("</li>");
		}
		sb.append("</ul>");
		return sb.toString();
	}
}
