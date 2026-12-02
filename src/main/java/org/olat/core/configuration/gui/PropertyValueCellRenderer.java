/**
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
package org.olat.core.configuration.gui;


import java.util.Arrays;

import org.apache.commons.lang3.StringUtils;
import org.olat.core.configuration.model.ConfigurationPropertiesContentRow;
import org.olat.core.configuration.model.OlatPropertiesTableContentRow;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiCellRenderer;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableComponent;
import org.olat.core.gui.render.Renderer;
import org.olat.core.gui.render.StringOutput;
import org.olat.core.gui.render.URLBuilder;
import org.olat.core.gui.translator.Translator;
import org.olat.core.util.StringHelper;

/**
 * 
 * Initial date: 27.08.2020<br>
 * @author aboeckle, alexander.boeckle@frentix.com, http://www.frentix.com
 *
 */
public class PropertyValueCellRenderer implements FlexiCellRenderer{
	
	private static final String[] protectedKeys = {
		"ai.anthropic.api.key",
		"ai.generic.preset.api.key",
		"ai.openai.api.key",
		"azure.adfs.client.secret",
		"bulksms.token.secret",
		"db.pass",
		"http.proxy.pwd",
		"instanceIdentifyer",
		"ldap.ldapSystemPW",
		"ldap.trustStorePwd",
		"mediasite.enterprise.secret",				
		"minimalhome.ext.password",
		"oauth.datenlotsen.client.secret",		
		"oauth.generic.clientSecret",
		"oauth.keycloak.client.secret",
		"oauth.panther.appSecret",
		"switch.eduid.client.secret",
		"onlyoffice.jwt.secret",
		"opencast.api.password",
		"opencast.lti.secret",				
		"paypal.security.password",
		"paypal.checkout.v2.client.secret",				
		"performx.server.password",
		"qti21.digital.signature.certificate.password",
		"secret_key",
		"smtp.pwd",
		"switch.eduid.client.secret",		
		"vc.adobe.adminpassword",
		"vc.bigbluebutton.shared.secret",			
		"vc.bigbluebutton.secret",			
		"vc.gotomeetings.training.consumerSecret",
		"vc.openmeetings.adminpassword",
		"vc.teams.api.key",
		"vc.teams.api.secret",		
		"vc.teams.recording.token.key",
		"vc.vitero.adminpassword",
		"websms.password",
		"youtube.api.key",
		"admin.login.oauth.clientsecret"
	};
	
	
	@Override
	public void render(Renderer renderer, StringOutput target, Object cellValue, int row, FlexiTableComponent source,
		URLBuilder ubu, Translator translator) {
		Object content = source.getFormItem().getTableDataModel().getObject(row);
		
		String key = null;
		if (content instanceof OlatPropertiesTableContentRow contentRow) {
			key = contentRow.getPropertyKey();
		} else if (content instanceof ConfigurationPropertiesContentRow contentRow) {
			key = contentRow.getKey();
		}
		
		if (key != null && cellValue instanceof String value && StringHelper.containsNonWhitespace(value)) {
			if (Arrays.stream(protectedKeys).anyMatch(key::contains)) {
				renderSecret(target, value);
			} else if (renderer == null) {
				target.append(value);
			} else {
				renderRegulat(target, value);
			}
		}
	}
	
	private void renderSecret(StringOutput target, String secret) {
		// give the smallest possible hint. For security extremists this might already be too much..
		target.append(StringUtils.left(secret, 1)).append("************");		
	}
	private void renderRegulat(StringOutput target, String secret) {
		target.append("<div class=\"o_admin_property_table_column\">").append(secret).append("</div>");
	}
}


