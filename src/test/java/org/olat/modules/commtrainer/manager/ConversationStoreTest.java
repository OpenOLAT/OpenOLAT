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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;

import org.junit.Before;
import org.junit.Test;
import org.olat.core.id.Identity;
import org.olat.core.util.UserSession;

/**
 * The store of the conversations in the user session.
 *
 * Initial date: 2026-11-30<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ConversationStoreTest {

	private final Map<String, Object> entries = new HashMap<>();
	private UserSession usess;
	private ConversationStore store;

	@Before
	public void setUp() {
		// a real UserSession needs the coordinator of a running OpenOlat
		usess = mock(UserSession.class);
		when(usess.getEntry(anyString())).thenAnswer(inv -> entries.get(inv.getArgument(0)));
		doAnswer(inv -> entries.put(inv.getArgument(0), inv.getArgument(1))).when(usess).putEntry(anyString(), any());
		when(usess.removeEntry(anyString())).thenAnswer(inv -> entries.remove(inv.getArgument(0)));
		Identity identity = mock(Identity.class);
		when(identity.getKey()).thenReturn(Long.valueOf(7));
		when(usess.getIdentity()).thenReturn(identity);
		store = new UserSessionConversationStore(usess, "commtrainer");
	}

	@Test
	public void saveLoadRemoveByKey() {
		ConversationKey key = new ConversationKey(Long.valueOf(7), Long.valueOf(42), "node-1");
		assertThat(store.load(key)).isEmpty();

		ConversationRuntime conversation = conversation();
		store.save(key, conversation);
		assertThat(store.load(key)).containsSame(conversation);
		assertThat(entries).as("the entry key of the prototype")
			.containsOnlyKeys("commtrainer:42:node-1");

		store.remove(key);
		assertThat(store.load(key)).isEmpty();
		assertThat(entries).isEmpty();
	}

	@Test
	public void keysOfTwoNodesDoNotCollide() {
		ConversationKey first = new ConversationKey(Long.valueOf(7), Long.valueOf(42), "node-1");
		ConversationKey second = new ConversationKey(Long.valueOf(7), Long.valueOf(42), "node-2");
		ConversationKey otherCourse = new ConversationKey(Long.valueOf(7), Long.valueOf(43), "node-1");
		ConversationRuntime one = conversation();
		ConversationRuntime two = conversation();
		ConversationRuntime three = conversation();

		store.save(first, one);
		store.save(second, two);
		store.save(otherCourse, three);

		assertThat(store.load(first)).containsSame(one);
		assertThat(store.load(second)).containsSame(two);
		assertThat(store.load(otherCourse)).containsSame(three);

		store.remove(second);
		assertThat(store.load(first)).containsSame(one);
		assertThat(store.load(second)).isEmpty();
		assertThat(store.load(otherCourse)).containsSame(three);
	}

	@Test
	public void otherEntryWithTheSameKeyIsNoConversation() {
		ConversationKey key = new ConversationKey(Long.valueOf(7), Long.valueOf(42), "node-1");
		entries.put("commtrainer:42:node-1", "not a conversation");
		assertThat(store.load(key)).isEmpty();
	}

	/**
	 * Review section 5: no access to the conversation of another person. A
	 * key of another identity than the one of the user session gets nothing
	 * and stores nothing; so does a user session without identity.
	 */
	@Test
	public void foreignIdentityGetsNoConversation() {
		ConversationKey own = new ConversationKey(Long.valueOf(7), Long.valueOf(42), "node-1");
		ConversationKey foreign = new ConversationKey(Long.valueOf(8), Long.valueOf(42), "node-1");
		ConversationRuntime conversation = conversation();
		store.save(own, conversation);

		assertThat(store.load(foreign)).isEmpty();
		store.save(foreign, conversation());
		store.remove(foreign);
		assertThat(store.load(own)).containsSame(conversation);

		when(usess.getIdentity()).thenReturn(null);
		assertThat(store.load(own)).isEmpty();
	}

	private static ConversationRuntime conversation() {
		return ConversationRuntime.start(CommTrainerTestScenarios.activeListening(), 1);
	}
}
