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
package org.olat.course.nodes.commtrainer;

import java.util.Locale;

import org.olat.core.CoreSpringFactory;
import org.olat.core.gui.translator.Translator;
import org.olat.core.util.Util;
import org.olat.course.nodes.AbstractCourseNodeConfiguration;
import org.olat.course.nodes.CourseNode;
import org.olat.course.nodes.CourseNodeConfiguration;
import org.olat.course.nodes.CourseNodeGroup;
import org.olat.modules.commtrainer.manager.CommTrainerTurnCalls;
import org.olat.course.nodes.CommTrainerCourseNode;

/**
 * Registers the course element "Communication Trainer". The course element is available
 * in the course editor only if the AI feature "Communication Trainer" is switched on and
 * configured.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerCourseNodeConfiguration extends AbstractCourseNodeConfiguration {

	private final String alias;

	public CommTrainerCourseNodeConfiguration() {
		this(CommTrainerCourseNode.TYPE);
	}

	public CommTrainerCourseNodeConfiguration(String alias) {
		this.alias = alias;
	}

	@Override
	public String getAlias() {
		return alias;
	}

	@Override
	public String getGroup() {
		return CourseNodeGroup.assessment.name();
	}

	@Override
	public String getIconCSSClass() {
		return "o_icon_chats";
	}

	@Override
	public CourseNode getInstance() {
		return new CommTrainerCourseNode();
	}

	@Override
	public String getLinkText(Locale locale) {
		Translator translator = Util.createPackageTranslator(CourseNodeConfiguration.class, locale);
		return translator.translate("title_commtrainer");
	}

	@Override
	public boolean isEnabled() {
		return CoreSpringFactory.getImpl(CommTrainerTurnCalls.class).isEnabled();
	}
}
