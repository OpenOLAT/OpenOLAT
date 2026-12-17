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
package org.olat.modules.commtrainer.model;

/**
 * The state of a stored run of the Communication Trainer: how the
 * conversation ended.
 * <ul>
 * <li>{@link #EVALUATED}: the Facilitator evaluated the conversation, the run
 * has the evaluation and the points. It counts as an attempt.</li>
 * <li>{@link #TOO_SHORT}: the conversation ended with too few Learner turns
 * for an evaluation. It counts as an attempt, without points.</li>
 * <li>{@link #DISCARDED}: the Learner started a new conversation before
 * the end. It counts as an attempt, without points.</li>
 * <li>{@link #FAILED}: a technical failure, for example an evaluation that
 * failed after the last retry. It does not count as an attempt.</li>
 * </ul>
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public enum CommTrainerRunState {

	EVALUATED(true),
	TOO_SHORT(true),
	DISCARDED(true),
	FAILED(false);

	private final boolean attempt;

	private CommTrainerRunState(boolean attempt) {
		this.attempt = attempt;
	}

	/**
	 * @return true if a run with this state counts as an attempt
	 */
	public boolean isAttempt() {
		return attempt;
	}
}
