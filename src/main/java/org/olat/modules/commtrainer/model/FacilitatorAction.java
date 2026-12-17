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
package org.olat.modules.commtrainer.model;

/**
 * What the Learner sees after the FacilitatorPolicy has applied the slider
 * level to a FacilitatorVerdict. A <code>null</code> type is stored as NONE,
 * a <code>null</code> text as an empty string.
 * <p>
 * SHOW_HINT with an empty text is the frame hint: the view shows a fixed text
 * instead of a model text. SHOW_HINT with <code>generic</code> is the generic
 * hint: the hidden-text filter blocked the model text, the view shows the
 * fixed generic hint.
 *
 * @param type The action
 * @param text The hint or the end text, an empty string for NONE, for the
 *        frame hint and for the generic hint
 * @param generic true for the generic hint
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public record FacilitatorAction(Type type, String text, boolean generic) {

	private static final FacilitatorAction NONE = new FacilitatorAction(Type.NONE, "");
	private static final FacilitatorAction GENERIC_HINT = new FacilitatorAction(Type.SHOW_HINT, "", true);
	private static final FacilitatorAction NOT_COUNTED = new FacilitatorAction(Type.NOT_COUNTED, "");

	public FacilitatorAction {
		type = type == null ? Type.NONE : type;
		text = text == null || generic ? "" : text;
	}

	/**
	 * An action that is not the generic hint.
	 */
	public FacilitatorAction(Type type, String text) {
		this(type, text, false);
	}

	public static FacilitatorAction none() {
		return NONE;
	}

	/**
	 * @return The generic hint: SHOW_HINT without a model text
	 */
	public static FacilitatorAction genericHint() {
		return GENERIC_HINT;
	}

	/**
	 * @return The action for a spoken Learner turn that was not understood
	 */
	public static FacilitatorAction notCounted() {
		return NOT_COUNTED;
	}

	/**
	 * NOT_COUNTED: the spoken Learner turn was not understood. The turn and
	 * the reply that asks back stay in the chat, but they do not count and
	 * no model sees them again.
	 */
	public enum Type {
		NONE,
		SHOW_HINT,
		END_ABORT,
		END_GOAL,
		NOT_COUNTED
	}
}
