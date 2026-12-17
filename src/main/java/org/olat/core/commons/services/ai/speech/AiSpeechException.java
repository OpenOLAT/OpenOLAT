/**
 * <a href="https://www.openolat.org">
 * OpenOlat - Online Learning and Training</a><br>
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
package org.olat.core.commons.services.ai.speech;

/**
 * A failed or refused speech call. The message names the call and the reason
 * with fixed words, the class of a network exception or the HTTP status. It
 * never holds a body of the provider, a text, a URL or a key, and the
 * exception has no cause: a cause could carry such data.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class AiSpeechException extends RuntimeException {

	private static final long serialVersionUID = 2614861902734502217L;

	private final int status;

	/**
	 * @param message Fixed words, the class of an exception or a status
	 */
	public AiSpeechException(String message) {
		this(message, 0);
	}

	/**
	 * @param message Fixed words and the HTTP status
	 * @param status The HTTP status of the provider, 0 for none
	 */
	public AiSpeechException(String message, int status) {
		super(message);
		this.status = status;
	}

	/**
	 * @return The HTTP status of the provider, 0 if the call got no response
	 *         or was refused before it was sent
	 */
	public int getStatus() {
		return status;
	}
}
