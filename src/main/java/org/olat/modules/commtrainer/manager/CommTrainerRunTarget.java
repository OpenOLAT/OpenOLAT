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
package org.olat.modules.commtrainer.manager;

import java.util.Objects;

import org.olat.core.id.Identity;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;
import org.olat.repository.RepositoryEntry;

/**
 * Where the run of a conversation is stored: the Learner, the course and
 * the course element. Only a conversation of a participant of the course
 * has one; the preview of a coach or an owner, a guest and a read-only
 * course store nothing.
 * <p>
 * The access of the coaches is read once, at the start of the
 * conversation, from the setting of the course element: the notice at the
 * top of the conversation shows it, and the run is stored with it, also if
 * the course element is published with another setting before the end.
 *
 * @param learner The Learner
 * @param courseEntry The course
 * @param subIdent The ident of the course element
 * @param coachAccess The access of the coaches at the start of the conversation
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public record CommTrainerRunTarget(Identity learner, RepositoryEntry courseEntry, String subIdent,
		CommTrainerCoachAccess coachAccess) {

	public CommTrainerRunTarget {
		Objects.requireNonNull(learner, "learner");
		Objects.requireNonNull(courseEntry, "courseEntry");
		Objects.requireNonNull(subIdent, "subIdent");
		Objects.requireNonNull(coachAccess, "coachAccess");
	}
}
