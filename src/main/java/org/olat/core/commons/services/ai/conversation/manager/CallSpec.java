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
package org.olat.core.commons.services.ai.conversation.manager;

import java.time.Duration;

/**
 * One model call of a conversation, built by the caller: the provider, the
 * model, the output token cap and the deadline. The deadline counts from the
 * request for a permit of the limiter, thus the wait in the queue is part of
 * it.
 *
 * @param name The name of the call for the log lines, without model text
 * @param spiId The id of the provider instance, also the key of the limiter
 * @param model The name of the model
 * @param maxOutputTokens The most output tokens of the call
 * @param deadline The most time of the call, the wait for a permit included
 * @param aiFeature The type of the AI feature in the AI usage log
 * @param heavy true for a long call that the user does not wait for turn by
 *        turn (an evaluation): it holds at most half of the permits of its
 *        provider, thus the short calls always find free permits
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public record CallSpec(String name, String spiId, String model, int maxOutputTokens, Duration deadline,
		String aiFeature, boolean heavy) {

	/**
	 * A call of the caller with its own token cap and deadline, both capped
	 * by the values that the administrator set for the AI feature.
	 *
	 * @param feature The AI feature of the caller, read at each call
	 * @param name The name of the call for the log lines
	 * @param maxOutputTokens The token cap of this call
	 * @param deadline The deadline of this call
	 * @param heavy See {@link #heavy()}
	 * @return The call
	 * @throws ConversationAiException If the feature is switched off or not
	 *         configured
	 */
	public static CallSpec capped(ConversationModelConfig feature, String name, int maxOutputTokens, Duration deadline,
			boolean heavy) {
		if (!feature.isEnabled()) {
			throw new ConversationAiException("AI feature " + feature.getFeatureType() + " is disabled or not configured");
		}
		int tokens = Math.min(maxOutputTokens, feature.getMaxOutputTokens());
		Duration featureTimeout = Duration.ofSeconds(feature.getTimeoutSeconds());
		Duration cappedDeadline = deadline.compareTo(featureTimeout) > 0 ? featureTimeout : deadline;
		return new CallSpec(name, feature.getSpiId(), feature.getModel(), tokens, cappedDeadline, feature.getFeatureType(), heavy);
	}
}
