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

import org.apache.logging.log4j.Logger;

/**
 * Log lines about a model text. The model text can hold words of the
 * Learner, hidden data of the scenario and the canary: no level gets the
 * text, only the reason, the length and the exception class (security check
 * of 1 Dec 2026, M-9).
 *
 * Initial date: 2026-11-30<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class ModelTextLog {

	private ModelTextLog() {
		//
	}

	/**
	 * @param text The model text
	 * @return The length of the text for a log message, never the text,
	 *         never <code>null</code>
	 */
	public static String toLogText(String text) {
		return text == null ? "(null)" : "(" + text.length() + " characters)";
	}

	/**
	 * Logs a failure with a model text at the level <code>warn</code>: the
	 * reason, the length of the text and the exception class. Neither the
	 * model text nor the exception message (a JSON parser quotes the source)
	 * reaches the log.
	 *
	 * @param logger The logger of the caller
	 * @param reason The reason, without model text
	 * @param modelText The model text
	 * @param e The exception or <code>null</code>
	 */
	public static void logParseFailure(Logger logger, String reason, String modelText, Exception e) {
		int length = modelText == null ? 0 : modelText.length();
		if (e == null) {
			logger.warn("{} ({} characters)", reason, length);
		} else {
			logger.warn("{} ({} characters, {})", reason, length, e.getClass().getSimpleName());
		}
	}
}
