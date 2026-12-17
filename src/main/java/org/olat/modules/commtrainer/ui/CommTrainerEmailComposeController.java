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
package org.olat.modules.commtrainer.ui;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.core.gui.components.form.flexible.elements.TextAreaElement;
import org.olat.core.gui.components.form.flexible.elements.TextElement;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.form.flexible.impl.elements.FormSubmit;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.id.Identity;
import org.olat.modules.commtrainer.CommTrainerModule;
import org.olat.modules.commtrainer.manager.CommTrainerEmailQuote;
import org.olat.modules.commtrainer.manager.CommTrainerInputValidator;
import org.olat.modules.commtrainer.manager.CommTrainerInputValidator.Limits;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.ui.CommTrainerRunController.InputErrors;
import org.olat.user.PortraitSize;
import org.olat.user.UserPortraitComponent;
import org.olat.user.UserPortraitFactory;
import org.olat.user.UserPortraitService;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The dialog to write the next e-mail of the Learner, as a mail program: the
 * header with sender, recipient and subject, then the body. The body is
 * prefilled with empty lines for the Learner and the quote of the e-mail
 * that the Learner answers ({@link CommTrainerEmailQuote#quote(String, String)}).
 * <p>
 * On send the dialog removes a quote that the Learner left untouched at the
 * end ({@link CommTrainerEmailQuote#compact(String, String)}), validates subject
 * and body as the run view did before and fires {@link Event#DONE_EVENT}.
 * The parent reads {@link #getSubject()} and {@link #getBody()}. Cancel fires
 * {@link Event#CANCELLED_EVENT} and keeps nothing.
 *
 * Initial date: 2026-11-21<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerEmailComposeController extends FormBasicController {

	private TextElement subjectEl;
	private TextAreaElement bodyEl;
	private FormLink cancelLink;

	private final String from;
	private final String to;
	private final String initialSubject;
	private final String initialBody;
	private final String attribution;
	private final String answeredText;

	private String subject;
	private String body;

	@Autowired
	private UserPortraitService userPortraitService;
	@Autowired
	private CommTrainerModule trainerModule;

	/**
	 * @param from The sender line, plain text: the Learner
	 * @param to The recipient line, plain text: the Simulated person
	 * @param initialSubject The prefilled subject, the reply subject
	 * @param initialBody The prefilled body with the quote, can be empty
	 * @param attribution The attribution line of the quote, <code>null</code>
	 *        without a quote
	 * @param answeredText The body of the e-mail that the Learner answers,
	 *        <code>null</code> for a new e-mail: a quote line that is no line
	 *        of it counts towards the limit of the own text
	 */
	public CommTrainerEmailComposeController(UserRequest ureq, WindowControl wControl, String from, String to,
			String initialSubject, String initialBody, String attribution, String answeredText) {
		super(ureq, wControl, "comm_trainer_email_compose");
		this.from = from;
		this.to = to;
		this.initialSubject = initialSubject;
		this.initialBody = initialBody;
		this.attribution = attribution;
		this.answeredText = answeredText;
		initForm(ureq);
	}

	/**
	 * @return The subject as the Learner sent it
	 */
	public String getSubject() {
		return subject;
	}

	/**
	 * @return The body without a trailing untouched quote
	 */
	public String getBody() {
		return body;
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		flc.contextPut("from", from);
		flc.contextPut("to", to);

		Identity identity = getIdentity();
		UserPortraitComponent portrait = UserPortraitFactory.createUserPortrait("composePortrait",
				flc.getFormItemComponent(), getLocale());
		portrait.setSize(PortraitSize.small);
		portrait.setPortraitUser(userPortraitService.createPortraitUser(getLocale(), identity));

		// the validator checks the subject and names its limit in the error
		subjectEl = uifactory.addTextElement("subject", "email.subject", -1, initialSubject, formLayout);
		bodyEl = uifactory.addTextAreaElement("body", "input.email", -1, CommTrainerRunController.EMAIL_INPUT_ROWS, 60,
				false, false, initialBody == null ? "" : initialBody, formLayout);
		// the empty lines above the quote are the room for the text of the Learner:
		// the element keeps them, the autofocus of the dialog goes to the body
		bodyEl.preventValueTrim(true);
		bodyEl.setValue(textareaValue(initialBody));
		bodyEl.setFocus(true);

		FormSubmit sendButton = uifactory.addFormSubmitButton("send", "email.send", formLayout);
		sendButton.setElementCssClass("o_comm_trainer_mail_send");
		cancelLink = uifactory.addFormLink("cancel", formLayout, Link.BUTTON);
	}

	@Override
	protected boolean validateFormLogic(UserRequest ureq) {
		boolean allOk = super.validateFormLogic(ureq);

		subjectEl.clearError();
		bodyEl.clearError();
		Limits limits = trainerModule.getLimits(CommTrainerMedium.EMAIL);
		InputErrors errors = CommTrainerRunController.validateInput(limits, subjectEl.getValue(),
				compactedBody(), answeredText);
		if (errors.subjectError() != null) {
			subjectEl.setErrorKey(errors.subjectError());
			allOk = false;
		}
		if (errors.textError() != null) {
			bodyEl.setErrorKey(errors.textError(), Integer.toString(limits.maxTextLength()));
			allOk = false;
		}
		if (!allOk) {
			// the dialog renders the body again: the text of the Learner as it is
			bodyEl.setValue(textareaValue(bodyEl.getValue()));
		}
		return allOk;
	}

	/**
	 * The text area renders its value right after the start tag
	 * <code>&lt;textarea&gt;</code>, and the HTML parser of the browser drops
	 * one line break that follows this tag. A value that starts with a line
	 * break thus gets one line break more: the browser shows all leading empty
	 * lines. The line break is in the value only, the Learner never sees it,
	 * and the body is stripped on send.
	 *
	 * @param text The text of the body, can be <code>null</code>
	 * @return The value for the text area, an empty string for
	 *         <code>null</code>
	 */
	static String textareaValue(String text) {
		if (text == null) {
			return "";
		}
		return text.startsWith("\n") || text.startsWith("\r") ? "\n" + text : text;
	}

	private String compactedBody() {
		return CommTrainerEmailQuote.compact(CommTrainerInputValidator.cleanText(bodyEl.getValue()), attribution);
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if (source == cancelLink) {
			fireEvent(ureq, Event.CANCELLED_EVENT);
		} else {
			super.formInnerEvent(ureq, source, event);
		}
	}

	@Override
	protected void formOK(UserRequest ureq) {
		subject = subjectEl.getValue();
		body = compactedBody();
		fireEvent(ureq, Event.DONE_EVENT);
	}

	@Override
	protected void formCancelled(UserRequest ureq) {
		fireEvent(ureq, Event.CANCELLED_EVENT);
	}
}
