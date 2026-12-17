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

/**
 * The AI feature that a caller of the engine uses for its model calls: the
 * switch, the provider, the model and the limits that the administrator set.
 * The Communication Trainer reads them from its feature in the
 * <code>AiModule</code>. {@link CallSpec#capped(ConversationModelConfig, String, int, java.time.Duration, boolean)}
 * builds a call of the caller with these values.
 *
 * Initial date: 2026-11-30<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public interface ConversationModelConfig {

	/**
	 * @return true if the feature is switched on and the provider and the
	 *         model are configured
	 */
	boolean isEnabled();

	/**
	 * @return The id of the provider instance
	 */
	String getSpiId();

	/**
	 * @return The name of the model
	 */
	String getModel();

	/**
	 * @return The most output tokens of one call
	 */
	int getMaxOutputTokens();

	/**
	 * @return The deadline of one call in seconds
	 */
	int getTimeoutSeconds();

	/**
	 * @return The type of the AI feature in the AI usage log
	 */
	String getFeatureType();
}
