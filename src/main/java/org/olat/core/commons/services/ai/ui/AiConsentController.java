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
package org.olat.core.commons.services.ai.ui;

import org.olat.core.commons.services.ai.AiFeature;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.Component;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.components.link.LinkFactory;
import org.olat.core.gui.components.velocity.VelocityContainer;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.controller.BasicController;

/**
 * Modal consent dialog shown at the start of a quiz that corrects free-text
 * answers with AI, as long as the person has made no choice yet. It tells the
 * person what happens, names the system default of the institution and offers
 * three answers. The Communication Trainer shows the same dialog before a
 * conversation, with its own texts ({@link #AiConsentController(UserRequest, WindowControl, AiFeature, boolean)}).
 * <p>
 * The controller stores nothing. It fires {@link #ALLOW_ONCE_EVENT},
 * {@link #ALLOW_ALWAYS_EVENT} or {@link #DENY_EVENT} and leaves the decision to
 * the calling controller.
 *
 * Initial date: Sep 13, 2026<br>
 * @author Florian Gnägi, https://www.frentix.com
 *
 */
public class AiConsentController extends BasicController {

	/** The AI correction runs for this run only, nothing is stored. */
	public static final Event ALLOW_ONCE_EVENT = new Event("ai-consent-allow-once");
	/** The AI correction runs and the choice is stored as ON. */
	public static final Event ALLOW_ALWAYS_EVENT = new Event("ai-consent-allow-always");
	/** The AI correction does not run for this run, nothing is stored. */
	public static final Event DENY_EVENT = new Event("ai-consent-deny");

	private final Link allowOnceLink;
	private final Link allowAlwaysLink;
	private final Link denyLink;
	private final AiFeature feature;

	/**
	 * The dialog of the AI correction of a quiz.
	 *
	 * @param ureq the user request
	 * @param wControl the window control
	 * @param userDefaultOn the system default of the administrator. It selects
	 *        the sentence about the institution and the primary button, it does
	 *        not decide whether the dialog appears.
	 */
	public AiConsentController(UserRequest ureq, WindowControl wControl, boolean userDefaultOn) {
		this(ureq, wControl, AiFeature.EssayGrading, userDefaultOn);
	}

	/**
	 * @param ureq the user request
	 * @param wControl the window control
	 * @param feature the feature that asks: its title and texts, see
	 *        {@link #consentKey(AiFeature, String)}
	 * @param userDefaultOn the system default of the administrator. It selects
	 *        the sentence about the institution and the primary button, it does
	 *        not decide whether the dialog appears.
	 */
	public AiConsentController(UserRequest ureq, WindowControl wControl, AiFeature feature,
			boolean userDefaultOn) {
		super(ureq, wControl);
		this.feature = feature;

		VelocityContainer mainVC = createVelocityContainer("ai_consent");
		mainVC.contextPut("textKey", consentKey(feature, "text"));
		mainVC.contextPut("defaultKey", consentKey(feature, userDefaultOn ? "default.on" : "default.off"));

		allowOnceLink = LinkFactory.createButton("ai.consent.allow.once", mainVC, this);
		allowOnceLink.setElementCssClass("o_sel_ai_consent_allow_once");
		allowAlwaysLink = LinkFactory.createButton("ai.consent.allow.always", mainVC, this);
		denyLink = LinkFactory.createButton("ai.consent.deny", mainVC, this);
		if (userDefaultOn) {
			allowOnceLink.setPrimary(true);
		} else {
			denyLink.setPrimary(true);
		}

		putInitialPanel(mainVC);
	}

	/**
	 * @return the title of the modal window, translated with the bundle of this
	 *         package
	 */
	public String getModalTitle() {
		return translate(consentKey(feature, "title"));
	}

	/**
	 * @param feature the feature that asks
	 * @param suffix title, text, default.on or default.off
	 * @return the key of the text: ai.consent.&lt;suffix&gt; for the quiz (essay
	 *         grading), ai.consent.&lt;feature type&gt;.&lt;suffix&gt; for every
	 *         other feature
	 */
	static String consentKey(AiFeature feature, String suffix) {
		return feature == AiFeature.EssayGrading ? "ai.consent." + suffix
				: "ai.consent." + feature.getType() + "." + suffix;
	}

	@Override
	protected void event(UserRequest ureq, Component source, Event event) {
		if (source == allowOnceLink) {
			fireEvent(ureq, ALLOW_ONCE_EVENT);
		} else if (source == allowAlwaysLink) {
			fireEvent(ureq, ALLOW_ALWAYS_EVENT);
		} else if (source == denyLink) {
			fireEvent(ureq, DENY_EVENT);
		}
	}

}
