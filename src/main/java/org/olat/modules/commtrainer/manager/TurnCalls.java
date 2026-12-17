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
 * frentix GmbH, https://www.frentix.com
 * <p>
 */
package org.olat.modules.commtrainer.manager;

import java.util.List;
import java.util.Optional;

import org.olat.core.commons.services.ai.conversation.manager.ConversationAiClient.Permit;
import org.olat.core.commons.services.ai.conversation.manager.ConversationAiException;
import org.olat.core.commons.services.ai.model.AiUsageContext;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerTurn;
import org.olat.modules.commtrainer.model.FacilitatorVerdict;

/**
 * The model calls of one turn: the reply of the Simulated person, the verdict
 * of the Facilitator monitor and the evaluation. The
 * {@link CommTrainerTurnRunner} decides when a call runs and applies
 * its result to the conversation. Implemented by
 * {@link CommTrainerTurnCalls}; tests replace it.
 * <p>
 * The turns are the turns at the start of the Learner turn, without the
 * turns that do not count: the runner reads them once and passes the same
 * list to the reply and to the monitor. The
 * runner takes the two permits of the reply and the monitor of the limiter
 * of the engine together ({@link #acquireTurnPermits(ConversationRuntime)})
 * and gives one to each call. In the chat the reply and the monitor run at
 * the same time. In the e-mail the monitor runs after the reply and gets the
 * turns with the reply as the last turn; its deadline counts from the
 * request of the permits, thus it holds the time of the reply.
 *
 * Initial date: 2026-11-30<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public interface TurnCalls {

	/**
	 * @return true if the administrator has switched the feature on and the
	 *         provider and the model are configured. Checked before every
	 *         turn and every evaluation.
	 */
	boolean isAvailable();

	/**
	 * Takes the two permits of a turn together, at most the deadline of the
	 * reply. Gives up when the conversation is discarded meanwhile.
	 *
	 * @param conversation The conversation
	 * @return Two permits, the first for the reply, the second for the monitor
	 * @throws ConversationAiException Busy if no two permits were free in
	 *         time; not busy if the conversation was discarded
	 */
	List<Permit> acquireTurnPermits(ConversationRuntime conversation);

	/**
	 * @param conversation The conversation
	 * @param turns The turns in conversation order, the last one is a
	 *        LEARNER turn
	 * @param lastReply true if this is the reply to the last Learner turn
	 * @param ctx The usage context of the AI usage log
	 * @param permit The permit of the call. The engine releases it at the
	 *        end of the call, the runner at the latest at the end of the turn
	 * @return The cleaned reply of the Simulated person, never blank
	 * @throws ConversationAiException On a provider failure, after the
	 *         deadline, for a reply that stopped at the token cap or that is
	 *         blank after cleaning; busy on HTTP 429
	 */
	String reply(ConversationRuntime conversation, List<CommTrainerTurn> turns, boolean lastReply,
			AiUsageContext ctx, Permit permit);

	/**
	 * @param conversation The conversation
	 * @param turns The turns in conversation order. In an e-mail scenario
	 *        the last turn is the reply of the Simulated person to the last
	 *        Learner turn.
	 * @param ctx The usage context of the AI usage log
	 * @param permit The permit of the call. The engine releases it at the
	 *        end of the call, the runner at the latest at the end of the turn
	 * @return The verdict of the monitor on the last Learner turn, the
	 *         fallback verdict on any failure. Never throws.
	 */
	FacilitatorVerdict monitor(ConversationRuntime conversation, List<CommTrainerTurn> turns,
			AiUsageContext ctx, Permit permit);

	/**
	 * The evaluation takes its own permit.
	 *
	 * @param conversation The ended conversation
	 * @param ctx The usage context of the AI usage log
	 * @return The evaluation, empty on any failure. Never <code>null</code>.
	 * @throws ConversationAiException Only a busy failure: no permit in time
	 *         or HTTP 429
	 */
	Optional<CommTrainerEvaluation> evaluate(ConversationRuntime conversation, AiUsageContext ctx);
}
