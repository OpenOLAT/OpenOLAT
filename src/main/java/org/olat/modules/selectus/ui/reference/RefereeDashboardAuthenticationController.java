/**
 * <a href="https://www.openolat.org">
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
package org.olat.modules.selectus.ui.reference;

import java.util.List;
import java.util.Locale;

import org.olat.basesecurity.Authentication;
import org.olat.basesecurity.BaseSecurity;
import org.olat.basesecurity.OrganisationRoles;
import org.olat.basesecurity.OrganisationService;
import org.olat.core.CoreSpringFactory;
import org.olat.core.commons.persistence.DB;
import org.olat.core.dispatcher.DispatcherModule;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.Component;
import org.olat.core.gui.components.panel.SimpleStackedPanel;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.generic.closablewrapper.CloseableModalController;
import org.olat.core.gui.control.generic.dtabs.Activateable2;
import org.olat.core.id.Identity;
import org.olat.core.id.Roles;
import org.olat.core.id.User;
import org.olat.core.id.context.ContextEntry;
import org.olat.core.id.context.StateEntry;
import org.olat.core.util.Util;
import org.olat.core.util.filter.FilterFactory;
import org.olat.login.auth.AuthenticationController;
import org.olat.login.webauthn.ui.OneTimeCodeConfirmationController;
import org.olat.modules.selectus.FeedbackService;
import org.olat.modules.selectus.RecruitingModule;
import org.olat.modules.selectus.RecruitingService;
import org.olat.modules.selectus.SalutationGenerator;
import org.olat.modules.selectus.dispatcher.RefereeDashboardDispatcher;
import org.olat.modules.selectus.model.Application;
import org.olat.modules.selectus.model.Person;
import org.olat.modules.selectus.model.PositionStatus;
import org.olat.modules.selectus.ui.PrivacyDisclaimerController;
import org.olat.registration.DisclaimerFormController;
import org.olat.registration.RegistrationManager;
import org.olat.user.UserManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;



/**
 * Invisible login controller which catch certain paths (Positions and RefereeDashboard)
 * and the application saved by the RefereeDashboard dispatcher. To access the referee
 * dashboard, confirmation with a one time code is necessary.
 * 
 * 
 * Initial date: 15 déc. 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 *
 */
public class RefereeDashboardAuthenticationController extends AuthenticationController implements Activateable2 {

	private Application app;
	private Identity authenticatedIdentity;
	
	private CloseableModalController cmc;
	private DisclaimerFormController disclaimerCtrl;
	private PrivacyDisclaimerController privacyDisclaimerCtr;
	private OneTimeCodeConfirmationController oneTimeCodeCtrl;
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private UserManager userManager;
	@Autowired
	private BaseSecurity securityManager;
	@Autowired
	private FeedbackService feedbackService;
	@Autowired
	private RecruitingModule recruitingModule;
	@Autowired
	private RecruitingService recruitingService;
	@Autowired @Qualifier("salutationGenerator")
	private SalutationGenerator salutationGenerator;
	@Autowired
	private RegistrationManager registrationManager;
	@Autowired
	private OrganisationService organisationService;
	
	public RefereeDashboardAuthenticationController(UserRequest ureq, WindowControl winControl) {
		super(ureq, winControl, Util
				.createPackageTranslator(OneTimeCodeConfirmationController.class, ureq.getLocale()));
		
		putInitialPanel(new SimpleStackedPanel("otpPanel"));
	}

	@Override
	public void activate(UserRequest ureq, List<ContextEntry> entries, StateEntry state) {
		if(entries == null || entries.isEmpty()) return;

		ContextEntry entry = entries.get(0);
		String type = entry.getOLATResourceable().getResourceableTypeName();
		if("Positions".equalsIgnoreCase(type) || "RefereeDashboard".equalsIgnoreCase(type)) {
			app = (Application)ureq.getUserSession().getEntry(RefereeDashboardDispatcher.REFEREE_DASHBOARD_APP);
			if(app != null && entry.getOLATResourceable().getResourceableId().equals(app.getKey())) {
				doConfirmSendOneTimeCode(ureq, app);
			}
		}
	}

	@Override
	public void changeLocale(Locale newLocale) {
		//
	}

	@Override
	protected void event(UserRequest ureq, Component source, Event event) {
		//
	}
	
	@Override
	protected void event(UserRequest ureq, Controller source, Event event) {
		if(source == oneTimeCodeCtrl) {
			cmc.deactivate();
			if(event == Event.DONE_EVENT) {
				cleanUp();
				doLogin(ureq, app);
			} else {
				cleanUp();
			}
		} else if (source == disclaimerCtrl) {
			cmc.deactivate();
			if (event == Event.DONE_EVENT) {
				// disclaimer accepted 
				doAcceptDisclaimer(ureq);
			}
		} else if(source == privacyDisclaimerCtr) {
			cmc.deactivate();
			if (event == Event.DONE_EVENT) {
				// disclaimer accepted 
				doAcceptPrivacyDisclaimer(ureq);
			}
		}
		super.event(ureq, source, event);
	}
	
	private void cleanUp() {
		removeAsListenerAndDispose(privacyDisclaimerCtr);
		removeAsListenerAndDispose(oneTimeCodeCtrl);
		removeAsListenerAndDispose(disclaimerCtrl);
		privacyDisclaimerCtr = null;
		oneTimeCodeCtrl = null;
		disclaimerCtrl = null;
	}
	
	private void doConfirmSendOneTimeCode(UserRequest ureq, Application application) {
		oneTimeCodeCtrl = new OneTimeCodeConfirmationController(ureq, getWindowControl(), application.getPerson().getMail());
		listenTo(oneTimeCodeCtrl);
		
		String title = translate("lf.validation");
		cmc = new CloseableModalController(getWindowControl(), translate("close"), oneTimeCodeCtrl.getInitialComponent(), title);
		listenTo(cmc);
		cmc.activate();	
	}
	
	private void doLogin(UserRequest ureq, Application application) {
		BaseSecurity securityManager = CoreSpringFactory.getImpl(BaseSecurity.class);
		Authentication authentication = securityManager
			.findAuthenticationByAuthusername(application.getPerson().getMail(), "OLAT", BaseSecurity.DEFAULT_ISSUER);
		if(authentication != null && application.getIdentity() == null) {
			application = activateApplication(application, authentication);
		} else if(authentication == null && application.getIdentity() == null) {
			List<Identity> identities = userManager.findIdentitiesByEmail(List.of(application.getPerson().getMail()));
			if(identities.size() == 1) {
				activateApplication(application,  identities.get(0));
			} else if(identities.isEmpty()) {
				application = createIdentity(application);
			} else {
				DispatcherModule.redirectToDefaultDispatcher(ureq.getHttpResp());
				getLogger().error("Cannot link user to applicant, multiple emails adress: {}", application.getPerson().getMail());
				return;
			}
		}
		
		if(application.getIdentity() != null) {
			authenticatedIdentity = securityManager.loadIdentityByKey(application.getIdentity().getKey());
			doSendOneTimeCodeValidated(ureq);
		}
	}

	private void doSendOneTimeCodeValidated(UserRequest ureq) {
		// Check if disclaimer has been accepted
		if (needsToConfirmDisclaimer(authenticatedIdentity)) {
			doOpenDisclaimer(ureq, authenticatedIdentity);
		} else if(needsToConfirmPrivacyDisclaimer(authenticatedIdentity)) {
			doOpenPrivacyDisclaimer(ureq, authenticatedIdentity);
		} else {
			// disclaimer acceptance not required		
			authenticated(ureq, authenticatedIdentity, "OTP");	
		}
	}
	
	private void doAcceptDisclaimer(UserRequest ureq) {
		registrationManager.setHasConfirmedDislaimer(authenticatedIdentity);
		if(needsToConfirmPrivacyDisclaimer(authenticatedIdentity)) {
			doOpenPrivacyDisclaimer(ureq, authenticatedIdentity);
		} else {
			authenticated(ureq, authenticatedIdentity, "OTP");
		}
	}
	
	private void doAcceptPrivacyDisclaimer(UserRequest ureq) {
		registrationManager.setHasConfirmedPrivacyDislaimer(authenticatedIdentity);
		authenticated(ureq, authenticatedIdentity, "OTP");
	}
	
	/**
	 * Confirm one time for staff, every time for others but the applicant.
	 * 
	 * @param ureq The user request
	 * @param authenticatedIdentity The authenticated identity
	 * @return true if the user needs to accept the disclaimer
	 */
	private boolean needsToConfirmDisclaimer(Identity identity) {
		boolean disclaimer = registrationManager.needsToConfirmDisclaimer(identity);
		if(disclaimer && isOnlyApplicant(identity)) {
			return false;
		}
		return disclaimer;
	}
	
	private boolean needsToConfirmPrivacyDisclaimer(Identity identity) {
		boolean disclaimer = registrationManager.needsToConfirmPrivacyDisclaimer(identity);
		if(disclaimer && isOnlyApplicant(identity)) {
			return false;
		}
		return disclaimer;
	}
	
	private boolean isOnlyApplicant(Identity identity) {
		boolean applicant = recruitingModule.isReferenceApplicantManagement() &&
				recruitingService.hasApplicationByIdentity(identity);
		return applicant && !hasFeedbacks(identity) && !hasPositions(identity);
	}
	
	
	private boolean hasFeedbacks(Identity identity) {
		return recruitingModule.isMembersFeedbackEnabled()
				&& feedbackService.hasApplicationFeedbacks(identity);
	}
	
	private boolean hasPositions(Identity identity) {
		Roles roles = securityManager.getRoles(identity);
		return recruitingService.hasPositions(identity, roles, PositionStatus.values());
	}
	
	
	private Application activateApplication(Application app, Authentication authentication) {
		app.setIdentity(authentication.getIdentity());
		app = recruitingService.saveApplication(app);
		return app;
	}
	
	private Application activateApplication(Application app, Identity identity) {
		app.setIdentity(identity);
		app = recruitingService.saveApplication(app);
		return app;
	}
	
	private Application createIdentity(Application app) {
		// Create a new user
		Person person = app.getPerson();
		User newUser = userManager.createUser(person.getFirstName(), person.getLastName(), person.getMail());
		Identity identity = securityManager.createAndPersistIdentityAndUserWithOrganisation(null, person.getMail(), null, newUser, null, null, null, null, null, null, null, null);
		app.setIdentity(identity);
		organisationService.addMember(identity, OrganisationRoles.invitee, identity);
		app = recruitingService.saveApplication(app);
		dbInstance.commit();
		return app;
	}
	
	private void doOpenDisclaimer(UserRequest ureq, Identity identity) {
		removeAsListenerAndDispose(disclaimerCtrl);
		disclaimerCtrl = new DisclaimerFormController(ureq, getWindowControl(), identity, false);
		listenTo(disclaimerCtrl);
		
		removeAsListenerAndDispose(cmc);
		cmc = new CloseableModalController(getWindowControl(), translate("close"), disclaimerCtrl.getInitialComponent());
		listenTo(cmc);
		
		cmc.activate();	
	}
	
	private void doOpenPrivacyDisclaimer(UserRequest ureq, Identity identity) {
		removeAsListenerAndDispose(privacyDisclaimerCtr);
		privacyDisclaimerCtr = new PrivacyDisclaimerController(ureq, getWindowControl(), identity);
		listenTo(privacyDisclaimerCtr);
		
		removeAsListenerAndDispose(cmc);
		String title = privacyDisclaimerCtr.disableLegend();
		title = FilterFactory.getHtmlTagAndDescapingFilter().filter(title);
		cmc = new CloseableModalController(getWindowControl(), translate("close"), privacyDisclaimerCtr.getInitialComponent(), title);
		listenTo(cmc);
		cmc.activate();	
	}
}
