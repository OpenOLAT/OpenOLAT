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

import java.util.Arrays;
import java.util.Locale;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * The medium of a Communication Trainer scenario, the field <code>medium</code> of the
 * scenario file.
 * <ul>
 * <li><code>chat</code>: short turns as chat messages, optionally with
 * voice. The default when the field is missing.</li>
 * <li><code>email</code>: an exchange of e-mails. Each message has a
 * subject; the Learner writes few and long messages. Never with voice.</li>
 * </ul>
 *
 * Initial date: 2026-11-20<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public enum CommTrainerMedium {

	CHAT("chat"),
	EMAIL("email");

	private final String code;

	private CommTrainerMedium(String code) {
		this.code = code;
	}

	/**
	 * @return The value in the scenario file, "chat" or "email"
	 */
	@JsonValue
	public String code() {
		return code;
	}

	/**
	 * @return true if the voice mode (speech in and out) can run with this
	 *         medium. Only the chat.
	 */
	public boolean voiceAllowed() {
		return this == CHAT;
	}

	/**
	 * Reads the value of the scenario file. Upper and lower case count as
	 * the same.
	 *
	 * @param code The value, "chat" or "email"
	 * @return The medium, <code>null</code> for <code>null</code> (the scenario
	 *         then has the default {@link #CHAT})
	 * @throws IllegalArgumentException for any other value: the loader rejects
	 *         the file
	 */
	@JsonCreator
	public static CommTrainerMedium fromCode(String code) {
		if (code == null) {
			return null;
		}
		String normalized = code.trim().toLowerCase(Locale.ROOT);
		for (CommTrainerMedium medium : values()) {
			if (medium.code.equals(normalized)) {
				return medium;
			}
		}
		throw new IllegalArgumentException("medium must be one of " + Arrays.stream(values()).map(CommTrainerMedium::code).toList()
				+ ", is " + code);
	}
}
