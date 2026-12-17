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

import java.util.Objects;
import java.util.Optional;

import org.olat.core.id.Identity;
import org.olat.core.util.UserSession;

/**
 * Keeps the conversations in the user session: they end with the session,
 * nothing reaches the database. The user session belongs to one person, thus
 * the entry key holds the resource and the place only:
 * <code>&lt;prefix&gt;:&lt;resourceKey&gt;:&lt;subIdent&gt;</code>. The
 * Communication Trainer uses the prefix <code>commtrainer</code>,
 * the key of the prototype. A key of another identity than the identity of
 * the user session gets no conversation and changes nothing, as a database
 * store must do.
 *
 * Initial date: 2026-11-30<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class UserSessionConversationStore implements ConversationStore {

	private final UserSession usess;
	private final String prefix;

	/**
	 * @param usess The user session of the Learner, not <code>null</code>
	 * @param prefix The first part of the entry key, the caller
	 */
	public UserSessionConversationStore(UserSession usess, String prefix) {
		this.usess = Objects.requireNonNull(usess, "usess");
		this.prefix = Objects.requireNonNull(prefix, "prefix");
	}

	@Override
	public Optional<ConversationRuntime> load(ConversationKey key) {
		if (!isOwnKey(key)) {
			return Optional.empty();
		}
		return usess.getEntry(entryKey(key)) instanceof ConversationRuntime conversation
				? Optional.of(conversation)
				: Optional.empty();
	}

	@Override
	public void save(ConversationKey key, ConversationRuntime conversation) {
		if (!isOwnKey(key)) {
			return;
		}
		usess.putEntry(entryKey(key), Objects.requireNonNull(conversation, "conversation"));
	}

	@Override
	public void remove(ConversationKey key) {
		if (isOwnKey(key)) {
			usess.removeEntry(entryKey(key));
		}
	}

	/**
	 * @return true if the key names the identity of the user session
	 */
	private boolean isOwnKey(ConversationKey key) {
		Identity identity = usess.getIdentity();
		return key != null && identity != null && Objects.equals(identity.getKey(), key.identityKey());
	}

	/**
	 * @param key The key of a conversation
	 * @return The key of its entry in the user session
	 */
	public String entryKey(ConversationKey key) {
		return prefix + ":" + key.resourceKey() + ":" + key.subIdent();
	}
}
