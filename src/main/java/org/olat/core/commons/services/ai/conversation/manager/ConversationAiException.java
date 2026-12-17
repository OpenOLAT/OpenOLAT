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
package org.olat.core.commons.services.ai.conversation.manager;

/**
 * A model call of a conversation failed: no provider, a provider error, the
 * deadline of the call is over, or the reply has no usable content. The
 * message never contains Learner text or model text.
 * <p>
 * A busy failure ({@link #isBusy()}) means that the provider was not
 * reached or refused the call for its load: no permit of the limiter within
 * the deadline, or HTTP 429. The caller shows a fixed text and does not
 * count it as a retry of the user.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ConversationAiException extends RuntimeException {

	private static final long serialVersionUID = -4120378946711284853L;

	private final boolean busy;

	public ConversationAiException(String message) {
		this(message, null, false);
	}

	public ConversationAiException(String message, Throwable cause) {
		this(message, cause, false);
	}

	private ConversationAiException(String message, Throwable cause, boolean busy) {
		super(message, cause);
		this.busy = busy;
	}

	/**
	 * @param message The message, without Learner text or model text
	 * @param cause The cause, can be <code>null</code>
	 * @return A busy failure
	 */
	public static ConversationAiException busy(String message, Throwable cause) {
		return new ConversationAiException(message, cause, true);
	}

	/**
	 * @return true if the provider was busy: no permit in time, or HTTP 429
	 */
	public boolean isBusy() {
		return busy;
	}
}
