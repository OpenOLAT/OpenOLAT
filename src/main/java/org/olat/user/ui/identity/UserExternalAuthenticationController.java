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
package org.olat.user.ui.identity;

import org.olat.basesecurity.BaseSecurity;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.Component;
import org.olat.core.gui.components.velocity.VelocityContainer;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.controller.BasicController;
import org.olat.restapi.RestModule;
import org.olat.restapi.ui.RestApiKeyListController;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 
 * Initial date: 25 sept. 2023<br>
 * @author srosse, stephane.rosse@frentix.com, http://www.frentix.com
 *
 */
public class UserExternalAuthenticationController extends BasicController {

	private final RestApiKeyListController restApiKeyListCtrl;
	private final UserExternalAuthenticationsListController authenticationListCtrl;
	
	@Autowired
	private RestModule restModule;
	@Autowired
	private BaseSecurity securityManager;
	
	public UserExternalAuthenticationController(UserRequest ureq, WindowControl wControl) {
		super(ureq, wControl);
		
		boolean withApiKey = restModule.isEnabled() && restModule.isUserAllowedGenerateApiKey();
		boolean isUser = ureq.getUserSession() != null && ureq.getUserSession().getRoles() != null
				&& !ureq.getUserSession().getRoles().isGuestOnly()
				&& !ureq.getUserSession().getRoles().isInviteeOnly();
		
		VelocityContainer mainVC = createVelocityContainer("external_authentication");
		
		authenticationListCtrl = new UserExternalAuthenticationsListController(ureq, wControl);
		listenTo(authenticationListCtrl);
		mainVC.put("authenticationsList", authenticationListCtrl.getInitialComponent());
		
		restApiKeyListCtrl = new RestApiKeyListController(ureq, getWindowControl());
		listenTo(restApiKeyListCtrl);
		mainVC.put("restApiKeys", restApiKeyListCtrl.getInitialComponent());
		// A person who may only use the REST API gets its keys from the user management (defence in depth)
		boolean restOnly = securityManager.isRestOnlyIdentity(getIdentity());
		restApiKeyListCtrl.getInitialComponent().setVisible(isUser && withApiKey && !restOnly);
	
		putInitialPanel(mainVC);
	}
	
	public boolean hasAuthentications() {
		return authenticationListCtrl.hasAuthentications();
	}
	
	public void reloadModel() {
		restApiKeyListCtrl.loadModel();
	}

	@Override
	protected void event(UserRequest ureq, Component source, Event event) {
		//
	}
}
