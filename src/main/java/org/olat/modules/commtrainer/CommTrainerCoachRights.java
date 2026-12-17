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
package org.olat.modules.commtrainer;

import org.olat.basesecurity.IdentityRef;
import org.olat.repository.RepositoryEntryRef;

/**
 * The assessment rights of one viewer, as the host checks them: in a course
 * the rights of the assessment tool of the course. The run service asks it
 * before a person other than the Learner sees a run, see
 * {@link CommTrainerRunService#canView}.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@FunctionalInterface
public interface CommTrainerCoachRights {

	/**
	 * @param viewer The person who wants to see the runs
	 * @param learner The Learner of the runs
	 * @param entry The repository entry of the runs
	 * @param subIdent The sub ident of the runs
	 * @return true if the viewer has assessment rights for the Learner
	 */
	public boolean isAssessedBy(IdentityRef viewer, IdentityRef learner, RepositoryEntryRef entry, String subIdent);

}
