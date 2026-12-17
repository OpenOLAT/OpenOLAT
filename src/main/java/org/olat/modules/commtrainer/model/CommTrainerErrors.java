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
package org.olat.modules.commtrainer.model;

import java.util.Set;

/**
 * The i18n keys of the errors that the turn runner sets on a session, in the
 * bundle of the run view. In the model package, thus the view needs no
 * import of the runner. The view shows only these keys
 * ({@link #isTurnError(String)}, {@link #isEvaluationError(String)}), never
 * another text: an exception message or a provider text never reaches the
 * page.
 *
 * Initial date: 2026-11-30<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class CommTrainerErrors {

	/** The model calls of a Learner turn failed */
	public static final String TURN_FAILED = "error.turn.failed";
	/** The evaluation failed */
	public static final String EVALUATION = "evaluation.error";
	/** The AI provider is busy: no free call in time, or it refused the call for its load */
	public static final String BUSY = "error.ai.busy";
	/** The administrator switched the feature off, or its provider or model is missing */
	public static final String DISABLED = "error.ai.disabled";
	/** The hidden-text filter blocked the reply of the Simulated person */
	public static final String REPLY_HIDDEN = "error.reply.hidden";
	/** The hidden-text filter blocked the evaluation */
	public static final String EVALUATION_HIDDEN = "error.evaluation.hidden";

	private static final Set<String> TURN_ERRORS = Set.of(TURN_FAILED, BUSY, DISABLED, REPLY_HIDDEN);
	private static final Set<String> EVALUATION_ERRORS = Set.of(EVALUATION, BUSY, DISABLED, EVALUATION_HIDDEN);

	private CommTrainerErrors() {
		//
	}

	/**
	 * @param key A stored error key, can be <code>null</code>
	 * @return true if the key is an error of a Learner turn
	 */
	public static boolean isTurnError(String key) {
		return key != null && TURN_ERRORS.contains(key);
	}

	/**
	 * @param key A stored error key, can be <code>null</code>
	 * @return true if the key is an error of the evaluation
	 */
	public static boolean isEvaluationError(String key) {
		return key != null && EVALUATION_ERRORS.contains(key);
	}
}
