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
 * What the coaches of a course see of a run of the Communication Trainer.
 * The course element sets it at the end of the run from its setting; a
 * later change of the setting never changes a stored run. The Learner can
 * only widen it.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public enum CommTrainerCoachAccess {

	/** The coaches see only the number of the private runs, nothing of their content; the score of the best run counts */
	PRIVATE,
	/** The coaches see the evaluation with the quotes of the Learner */
	EVALUATION,
	/** The coaches see the evaluation and the whole conversation with its audio */
	CONVERSATION;

	/**
	 * @param value The name of the access, can be <code>null</code>
	 * @return The access of the name, {@link #PRIVATE} for an unknown name
	 */
	public static CommTrainerCoachAccess secureValueOf(String value) {
		if (value != null) {
			for (CommTrainerCoachAccess access : values()) {
				if (access.name().equals(value)) {
					return access;
				}
			}
		}
		return PRIVATE;
	}

	/**
	 * @return true if this access shows at least what the other one shows
	 */
	public boolean includes(CommTrainerCoachAccess other) {
		return other == null || ordinal() >= other.ordinal();
	}
}
