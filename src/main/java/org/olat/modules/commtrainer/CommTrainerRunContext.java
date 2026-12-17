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

import java.util.Objects;
import java.util.function.Supplier;

import org.olat.core.gui.control.creator.ControllerCreator;
import org.olat.modules.ModuleConfiguration;
import org.olat.repository.RepositoryEntry;

/**
 * What the run view of the Communication Trainer needs to know of its host,
 * in a course the course element and the course environment of the person.
 * The host creates the context when it opens the view; the views of the
 * module read nothing else of the host.
 *
 * @param entry The repository entry of the host, the course
 * @param subIdent The ident of the trainer in the host, the ident of the course element
 * @param shortTitle The short title of the trainer
 * @param longTitle The long title of the trainer
 * @param config The configuration of the trainer, see {@link CommTrainerConfig}
 * @param participant true for a participant of the host
 * @param guest true for a guest
 * @param readOnly true if the host is read-only
 * @param coachPreview true for the segment "Preview" of the coach view: a
 *        finished conversation counts no attempt
 * @param hostPreview true for the preview of the host, the preview of the course
 * @param coachOrAdmin true for a coach or an administrator of the host: the
 *        view explains a missing configuration
 * @param attempts The attempts of the person in the host, <code>null</code>
 *        if the host counts none; the supplier can return <code>null</code>
 * @param assessmentSummary Creates the summary of the assessment of the
 *        person on the start view, <code>null</code> without one; the
 *        creator returns <code>null</code> if the host has nothing to show
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public record CommTrainerRunContext(RepositoryEntry entry, String subIdent, String shortTitle, String longTitle,
		ModuleConfiguration config, boolean participant, boolean guest, boolean readOnly, boolean coachPreview,
		boolean hostPreview, boolean coachOrAdmin, Supplier<Integer> attempts, ControllerCreator assessmentSummary) {

	public CommTrainerRunContext {
		Objects.requireNonNull(entry, "entry");
		Objects.requireNonNull(subIdent, "subIdent");
		Objects.requireNonNull(config, "config");
	}

	/**
	 * @return The attempts of the person, <code>null</code> if the host counts none
	 */
	public Integer getAttempts() {
		return attempts == null ? null : attempts.get();
	}
}
