/**
 * <a href="https://www.openolat.org">
 * OpenOLAT - Online Learning and Training</a><br>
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
package org.olat.core.configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

import java.util.List;

import org.junit.Test;
import org.olat.core.configuration.gui.PropertyValueCellRenderer;
import org.olat.core.configuration.model.ConfigurationPropertiesContentRow;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableComponent;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableDataModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableElementImpl;
import org.olat.core.gui.render.StringOutput;

/**
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class SecretPropertyKeysTest {
	
	private static final List<String> FORMER_PROTECTED_KEYS = List.of(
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
			"admin.login.oauth.clientsecret");
			
	@Test
	public void isSecret() {
		assertThat(FORMER_PROTECTED_KEYS).allMatch(SecretPropertyKeys::isSecret);
		assertThat(SecretPropertyKeys.isSecret("athena.pdf.key")).isTrue();
	}
	
	@Test
	public void isNotSecret() {
		assertThat(List.of(
				"password.min.length",
				"password.max.age",
				"ai.mc.generator.max.output.tokens",
				"mcp.token.validity.days",
				"method.token.enabled",
				"ldap.changePasswordUrl",
				"oauth.generic.tokenEndPoint",
				"recruiting.notifications.secretary",
				"help.course.softkey",
				"library.repository.entry.key"))
			.noneMatch(SecretPropertyKeys::isSecret);
	}
	
	@Test
	public void isSecretBlank() {
		assertThat(SecretPropertyKeys.isSecret(null)).isFalse();
		assertThat(SecretPropertyKeys.isSecret("")).isFalse();
		assertThat(SecretPropertyKeys.isSecret("  ")).isFalse();
	}
	
	@Test
	public void renderSecret() {
		assertThat(render("smtp.pwd", "geheim")).isEqualTo("g************");
	}
	
	@Test
	public void renderBooleanInClearText() {
		assertThat(render("restapi.user.generate.apikey", "false")).isEqualTo("false");
		assertThat(render("smtp.pwd", "true")).isEqualTo("true");
	}
	
	private String render(String key, String value) {
		FlexiTableDataModel<?> model = mock(FlexiTableDataModel.class);
		doReturn(new ConfigurationPropertiesContentRow(new OLATProperty(key, value), null)).when(model).getObject(0);
		FlexiTableElementImpl element = mock(FlexiTableElementImpl.class);
		doReturn(model).when(element).getTableDataModel();
		FlexiTableComponent component = mock(FlexiTableComponent.class);
		doReturn(element).when(component).getFormItem();
		
		StringOutput target = new StringOutput();
		new PropertyValueCellRenderer().render(null, target, value, 0, component, null, null);
		return target.toString();
	}
	
}
