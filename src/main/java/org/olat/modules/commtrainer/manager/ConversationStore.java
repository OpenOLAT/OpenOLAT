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

import java.util.Optional;

/**
 * Where the running conversations live. The implementation is
 * {@link UserSessionConversationStore}: the conversation lives until the
 * end of the user session, nothing is written to the database. The store
 * keeps the running conversation, its {@link ConversationRuntime}. A
 * finished conversation is stored as a run by the
 * <code>CommTrainerRunService</code>, not by this store.
 *
 * Initial date: 2026-11-30<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public interface ConversationStore {

	/**
	 * @param key The key
	 * @return The conversation with this key, empty if there is none
	 */
	Optional<ConversationRuntime> load(ConversationKey key);

	/**
	 * Stores the conversation, it replaces a conversation with the same key.
	 *
	 * @param key The key
	 * @param conversation The conversation, not <code>null</code>
	 */
	void save(ConversationKey key, ConversationRuntime conversation);

	/**
	 * @param key The key of the conversation to remove
	 */
	void remove(ConversationKey key);
}
