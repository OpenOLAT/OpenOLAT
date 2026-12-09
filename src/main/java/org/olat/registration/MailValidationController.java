/**
* OLAT - Online Learning and Training<br>
* https://www.olat.org
* <p>
* Licensed under the Apache License, Version 2.0 (the "License"); <br>
* you may not use this file except in compliance with the License.<br>
* You may obtain a copy of the License at
* <p>
* https://www.apache.org/licenses/LICENSE-2.0
* <p>
* Unless required by applicable law or agreed to in writing,<br>
* software distributed under the License is distributed on an "AS IS" BASIS, <br>
* WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. <br>
* See the License for the specific language governing permissions and <br>
* limitations under the License.
* <p>
* Copyright (c) since 2004 at Multimedia- & E-Learning Services (MELS),<br>
* University of Zurich, Switzerland.
* <hr>
* <a href="https://www.openolat.org">
* OpenOLAT - Online Learning and Training</a><br>
* This file has been modified by the OpenOLAT community. Changes are licensed
* under the Apache 2.0 license as the original file.
*/

package org.olat.registration;

import java.text.DateFormat;
import java.util.Date;
import java.util.List;

import org.olat.basesecurity.OrganisationEmailDomain;
import org.olat.basesecurity.OrganisationEmailDomainSearchParams;
import org.olat.basesecurity.OrganisationModule;
import org.olat.basesecurity.OrganisationService;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.core.gui.components.form.flexible.elements.StaticTextElement;
import org.olat.core.gui.components.form.flexible.elements.TextElement;
import org.olat.core.gui.components.form.flexible.impl.Form;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.form.flexible.impl.FormLayoutContainer;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.generic.wizard.StepsRunContext;
import org.olat.core.helpers.Settings;
import org.olat.core.id.Identity;
import org.olat.core.util.StringHelper;
import org.olat.core.util.mail.MailBundle;
import org.olat.core.util.mail.MailHelper;
import org.olat.core.util.mail.MailManager;
import org.olat.core.util.mail.MailerResult;
import org.olat.user.UserManager;
import org.olat.user.UserModule;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Initial date: Nov 05, 2024
 *
 * @author skapoor, sumit.kapoor@frentix.com, <a href="https://www.frentix.com">https://www.frentix.com</a>
 */
public class MailValidationController extends FormBasicController {

	public enum Flow {
		PW_CHANGE(RegistrationManager.PW_CHANGE),
		REGISTRATION(RegistrationManager.REGISTRATION),
		EMAIL_CHANGE(RegistrationManager.EMAIL_CHANGE);
		
		private final String action;
		
		private Flow(String action) {
			this.action = action;
		}
		
		public String action() {
			return action;
		}
	}
	
	private static final String SEPARATOR = "____________________________________________________________________\n";
	private final Flow process;
	private final boolean isUserManager;
	private final StepsRunContext runContext;
	private boolean userInformed = false;

	private FormLink validateMailLink;
	private FormLink resendOtpLink;
	private FormLink changeMailLink;
	private TextElement mailEl;
	private final TextElement externalMailEl;
	private TextElement otpEl;
	private StaticTextElement codeNotReceivedStaticText;

	private String invitationEmail;
	private TemporaryKey temporaryKey;
	private final boolean emailReadOnly;

	private FormLayoutContainer validationCont;
	private FormLayoutContainer codeNotReceivedCont;
	
	@Autowired
	private RegistrationManager registrationManager;
	@Autowired
	private UserManager userManager;
	@Autowired
	private RegistrationModule registrationModule;
	@Autowired
	private UserModule userModule;
	@Autowired
	private MailManager mailManager;
	@Autowired
	private OrganisationModule organisationModule;
	@Autowired
	private OrganisationService organisationService;

	public MailValidationController(UserRequest ureq, WindowControl wControl, Form mainForm, String invitationEmail, boolean emailReadOnly,
			Flow process, boolean isUserManager, StepsRunContext runContext) {
		this(ureq, wControl, mainForm, invitationEmail, emailReadOnly, process, isUserManager, runContext, null);
	}

	public MailValidationController(UserRequest ureq, WindowControl wControl, Form mainForm, String invitationEmail, boolean emailReadOnly,
			Flow process, boolean isUserManager, StepsRunContext runContext,
			TextElement externalMailEl) {
		super(ureq, wControl, LAYOUT_VERTICAL, null, mainForm);
		this.process = process;
		this.isUserManager = isUserManager;
		this.invitationEmail = invitationEmail;
		this.runContext = runContext;
		this.externalMailEl = externalMailEl;
		this.emailReadOnly = emailReadOnly;
		initForm(ureq);
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		if (process == Flow.REGISTRATION && externalMailEl == null) {
			setFormTitle("reg.title");
			setFormInfo("reg.desc");
			formLayout.setElementCssClass("o_sel_registration_email_form");
		} else {
			formLayout.setElementCssClass("o_sel_email_form");
		}

		FormLayoutContainer mailCont = FormLayoutContainer.createDefaultFormLayout("mail_cont", getTranslator());
		mailCont.setElementCssClass("o_sel_registration_validate_form");
		formLayout.add(mailCont);

		if (externalMailEl != null) {
			formLayout.setFormLayout("default");
			mailEl = externalMailEl;
		} else {
			mailEl = uifactory.addTextElement("mail", "email.address", 255, invitationEmail, mailCont);
			mailEl.setElementCssClass("o_sel_registration_email");
			mailEl.setEnabled(!StringHelper.containsNonWhitespace(invitationEmail));
			mailEl.setMandatory(true);
		}

		validateMailLink = uifactory.addFormLink("submit.validate", mailCont, Link.BUTTON);
		validateMailLink.setPrimary(true);
		validateMailLink.setVisible(!isUserManager);
	}

	private void initValidation() {
		if (validationCont == null) {
			validationCont = FormLayoutContainer.createHorizontalFormLayout("validation_cont", getTranslator());
			validationCont.setFormTitle(translate("validation.title"));
			validationCont.setFormInfo(translate("validation.desc"));
			flc.add(validationCont);
			otpEl = uifactory.addTextElement("validation.code", "reg.otp.label", 8, "", validationCont);
			otpEl.setElementCssClass("o_sel_registration_otp");
			otpEl.setAutocomplete("one-time-code");
			otpEl.setOneTimePassword(true);
			validationCont.setVisible(false);
		}

		if (codeNotReceivedCont == null) {
			codeNotReceivedStaticText = uifactory.addStaticTextElement("reg.otp.not.received", null, flc);
			codeNotReceivedStaticText.showLabel(true);
			codeNotReceivedStaticText.setElementCssClass("o_sel_registration_code_not_received");
			codeNotReceivedCont = FormLayoutContainer.createHorizontalFormLayout("code_not_received_cont", getTranslator());
			flc.add(codeNotReceivedCont);
			codeNotReceivedCont.setElementCssClass("o_sel_registration_code_not_received");
			resendOtpLink = uifactory.addFormLink("reg.otp.resend", codeNotReceivedCont, Link.LINK);
			StaticTextElement orStaticText = uifactory.addStaticTextElement("reg.otp.or", translate("reg.otp.or"), codeNotReceivedCont);
			orStaticText.showLabel(false);
			orStaticText.setVisible(!emailReadOnly);
			changeMailLink = uifactory.addFormLink("reg.change.mail", codeNotReceivedCont, Link.LINK);
			changeMailLink.setVisible(!emailReadOnly);

			codeNotReceivedStaticText.setVisible(false);
			codeNotReceivedCont.setVisible(false);
		}
	}

	private void toggleFormVisibility() {
		validationCont.setVisible(!validationCont.isVisible());
		codeNotReceivedCont.setVisible(!codeNotReceivedCont.isVisible());
		codeNotReceivedStaticText.setVisible(!codeNotReceivedStaticText.isVisible());
		validateMailLink.setVisible(!validationCont.isVisible());
		mailEl.setEnabled(!validationCont.isVisible());
	}

	public String getEmailAddress() {
		return mailEl.getValue().toLowerCase().trim();
	}

	public boolean isOtpSuccessful() {
		return otpEl.isSuccess();
	}

	public TemporaryKey getTemporaryKey() {
		return temporaryKey;
	}

	private void processEmail(UserRequest ureq) {
		// Email requested for tempkey
		String email = getEmailAddress();
		// get remote address
		String ip = ureq.getHttpReq().getRemoteAddr();
		String serverPath = Settings.getServerContextPathURI();
		String today = DateFormat.getDateInstance(DateFormat.LONG, ureq.getLocale()).format(new Date());
		String[] whereFromAttrs = new String[]{ serverPath, today };

		if(StringHelper.containsNonWhitespace(invitationEmail)) {
			loadOrCreateTemporaryKey(ureq, invitationEmail, ip, whereFromAttrs);
		} else if (isEmailEligibleForRegistration(email)) {
			loadOrCreateTemporaryKey(ureq, email, ip, whereFromAttrs);
		} else {
			// if users with this email address exists, they are informed.
			informExistingUser(email, whereFromAttrs);
		}
	}

	private boolean isEmailEligibleForRegistration(String email) {
		Identity id = getIdentity();
		return id == null
			? userManager.isEmailAllowed(email)
			: userManager.isEmailAllowed(email, id.getUser());
	}

	private void loadOrCreateTemporaryKey(UserRequest ureq, String email, String ip, String[] whereFromAttrs) {
		if (userModule.isEmailUnique()) {
			temporaryKey = registrationManager.loadTemporaryKeyByEmail(email);
		}
		if (temporaryKey == null) {
			String action = process.action();
			temporaryKey = registrationManager.loadOrCreateTemporaryKeyByEmail(
					email, ip, action, registrationModule.getValidUntilMinutesGui());
			sendRegistrationEmail(email, whereFromAttrs);
		} else {
			// if temporaryKey already exists, then update otp
			resendNewOtp(ureq);
		}
	}

	private void sendRegistrationEmail(String email, String[] whereFromAttrs) {
		String[] bodyAttrs = new String[]{
				temporaryKey.getRegistrationKey(), //0
		};
		String body = buildEmailBody(bodyAttrs, whereFromAttrs);

		// nothing to do if it was successful. showInfo is not supported with wizards
		if (!sendMessage(email, translate("reg.subject"), body)) {
			showError("email.notsent");
		}
	}

	private String buildEmailBody(String[] bodyAttrs, String[] whereFromAttrs) {
		String body = translate("reg.body", bodyAttrs);
		boolean htmlBody = StringHelper.isHtml(body);
		if (!htmlBody) {
			body += SEPARATOR + translate("reg.wherefrom", whereFromAttrs);
		}
		return body;
	}

	private void informExistingUser(String email, String[] whereFromAttrs) {
		List<Identity> identities = userManager.findIdentitiesByEmail(List.of(email));
		for (Identity identity : identities) {
			String subject = translate("login.subject");
			String username = resolveUsername(identity);
			String body = translate("login.body", username) + SEPARATOR + translate("reg.wherefrom", whereFromAttrs);

			// nothing to do if it was successful. showInfo is not supported with wizards
			if (!sendMessage(email, subject, body)) {
				showError("email.notsent");
			}
		}
		userInformed = true;
	}

	private String resolveUsername(Identity identity) {
		return StringHelper.containsNonWhitespace(identity.getUser().getNickName())
				? identity.getUser().getNickName()
				: identity.getName();
	}

	private boolean sendMessage(String email, String subject, String body) {
		boolean isMailSent = false;

		try {
			MailBundle bundle = new MailBundle();
			bundle.setTo(email);
			bundle.setContent(subject, body);
			boolean htmlBody = StringHelper.isHtml(body);
			MailerResult result = mailManager.sendExternMessage(bundle, null, htmlBody);
			if (result.isSuccessful()) {
				isMailSent = true;
			}
		} catch (Exception e) {
			// nothing to do, emailSent flag is false, errors will be reported to user
		}

		return isMailSent;
	}

	private boolean isOtpValid() {
		TemporaryKey otpToken = registrationManager.loadTemporaryKeyByEmail(getEmailAddress());
		return otpToken != null && otpToken.getRegistrationKey().equals(otpEl.getValue())
				&& process.action().equals(otpToken.getRegAction());
	}

	private void resendNewOtp(UserRequest ureq) {
		if(!userInformed) {
			temporaryKey = registrationManager.updateTemporaryRegistrationKey(getEmailAddress());
			String serverPath = Settings.getServerContextPathURI();
			String today = DateFormat.getDateInstance(DateFormat.LONG, ureq.getLocale()).format(new Date());
			String[] whereFromAttrs = new String[]{ serverPath, today };
	
			if (temporaryKey != null) {
				sendRegistrationEmail(getEmailAddress(), whereFromAttrs);
			}
		}
		otpEl.reset();
	}
	
	@Override
	public boolean validateFormLogic(UserRequest ureq) {
		boolean allOk = super.validateFormLogic(ureq);

		allOk &= validateMail();

		if (validationCont != null && otpEl != null) {
			if (otpEl.isEmpty("reg.otp.may.not.be.empty")) {
				allOk = false;
			} else if (!isOtpValid()) {
				otpEl.setErrorKey("reg.otp.invalid");
				allOk = false;
			}
		} else if ((validationCont == null || !validationCont.isVisible()) && process == Flow.REGISTRATION) {
			mailEl.setErrorKey("email.address.not.validated");
			allOk = false;
		} else if (!isUserManager) {
			allOk = false;
		}

		return allOk;
	}

	private boolean validateMail() {
		boolean allOk = true;

		mailEl.clearError();
		if (mailEl.isEmpty("email.address.maynotbeempty")) {
			allOk = false;
		} else if (!MailHelper.isValidEmailAddress(getEmailAddress())) {
			mailEl.setErrorKey("email.address.notregular");
			allOk = false;
		} else if (!isUserManager){
			String val = getEmailAddress();

			boolean valid = registrationManager.validateEmailUsername(val);
			if(!valid) {
				mailEl.setErrorKey("form.mail.whitelist.error");
			}
			allOk &= valid;
		}

		return allOk;
	}

	public boolean isDomainAllowed() {
		String mailDomain = MailHelper.getMailDomain(getEmailAddress());
		if (organisationModule.isEnabled() && organisationModule.isEmailDomainEnabled()) {
			OrganisationEmailDomainSearchParams searchParams = new OrganisationEmailDomainSearchParams();
			searchParams.setEnabled(true);
			List<OrganisationEmailDomain> emailDomains = organisationService.getEmailDomains(searchParams);

			List<OrganisationEmailDomain> matchedDomains;
			matchedDomains = organisationService.getMatchingEmailDomains(emailDomains, mailDomain);

			if (matchedDomains.isEmpty()) {
				return false;
			} else {
				runContext.put(RegWizardConstants.MAILDOMAINS, matchedDomains);
				return true;
			}
		} else if (!registrationModule.getDomainList().isEmpty() && registrationModule.isDomainRestrictionEnabled()) {
			return registrationManager.validateEmailUsername(getEmailAddress());
		} else {
			return true;
		}
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if (source == validateMailLink && validateMail() && !isUserManager) {
			initValidation();
			processEmail(ureq);
			toggleFormVisibility();
			if (runContext != null) {
				runContext.put(RegWizardConstants.TEMPORARYKEY, getTemporaryKey());
			}
		} else if (source == otpEl) {
			otpEl.clearSuccess();
			otpEl.clearError();
			if (isOtpValid()) {
				otpEl.setSuccessKey("reg.otp.valid");
			} else {
				otpEl.setErrorKey("reg.otp.invalid");
			}
			fireEvent(ureq, Event.CHANGED_EVENT);
		} else if (source == resendOtpLink) {
			resendNewOtp(ureq);
		} else if (source == changeMailLink) {
			toggleFormVisibility();
			otpEl.reset();
		}

		super.formInnerEvent(ureq, source, event);
	}

	@Override
	protected void formOK(UserRequest ureq) {
		fireEvent(ureq, Event.DONE_EVENT);
	}

	@Override
	protected void formCancelled(UserRequest ureq) {
		fireEvent(ureq, Event.CANCELLED_EVENT);
	}
}
