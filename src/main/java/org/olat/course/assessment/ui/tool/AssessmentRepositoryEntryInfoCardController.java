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
package org.olat.course.assessment.ui.tool;


import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.impl.FormLayoutContainer;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.util.StringHelper;
import org.olat.course.nodes.CourseNode;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.ui.RepositoryEntryInfoCardController;

/**
 * 
 * Initial date: Dec 12, 2025<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class AssessmentRepositoryEntryInfoCardController extends RepositoryEntryInfoCardController {

	private final CourseNode courseNode;

	public AssessmentRepositoryEntryInfoCardController(UserRequest ureq, WindowControl wControl,
			RepositoryEntry entry, CourseNode courseNode) {
		super(ureq, wControl, entry);
		this.courseNode = courseNode;
		initForm(ureq);
	}
	
	@Override
	protected void addInfoItems(FormLayoutContainer itemsCont) {
		addCourseAndNodeId(itemsCont);
		addCourseNode(itemsCont);
	}

	private void addCourseAndNodeId(FormLayoutContainer itemsCont) {
		String courseAndNodeid = String.valueOf(entry.getKey()) + " / " + courseNode.getIdent();
		uifactory.addStaticTextElement("course.and.node.id", courseAndNodeid, itemsCont);
	}

	private void addCourseNode(FormLayoutContainer itemsCont) {
		uifactory.addStaticTextElement("course.node", StringHelper.escapeHtml(courseNode.getLongTitle()), itemsCont);
	}

}
