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
package org.olat.modules.commtrainer.model;

/**
 * The phase of a Communication Trainer session.
 * <ul>
 * <li>CONVERSATION: the Learner can send a message.</li>
 * <li>WAITING: the Simulated person and the Facilitator answer the last
 * Learner turn.</li>
 * <li>TURN_FAILED: the model calls of the last Learner turn failed. The
 * Learner can retry the turn or end the conversation.</li>
 * <li>EVALUATING: the conversation has ended and the Facilitator writes the
 * evaluation.</li>
 * <li>DONE: the conversation has ended. The evaluation is there, failed, or
 * the conversation was too short for an evaluation.</li>
 * </ul>
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public enum CommTrainerPhase {

	CONVERSATION,
	WAITING,
	TURN_FAILED,
	EVALUATING,
	DONE

}
