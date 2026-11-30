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
package org.olat.user;

import java.util.List;
import java.util.Locale;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.elements.FlexiTableElement;
import org.olat.core.gui.components.form.flexible.impl.elements.table.DefaultFlexiColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiColumnDef;
import org.olat.core.gui.components.velocity.VelocityContainer;
import org.olat.core.gui.translator.Translator;
import org.olat.core.util.StringHelper;

/**
 * 
 * Initial date: 7 Dec 2022<br>
 * @author uhensler, urs.hensler@frentix.com, http://www.frentix.com
 *
 */
public class UserPortraitFactory {
	
	public static UserPortraitComponent createUserPortrait(String name, VelocityContainer vc, Locale locale) {
		UserPortraitComponent usersPortraitsComponent = new UserPortraitComponent(name, locale);
		if (vc != null) {
			vc.put(usersPortraitsComponent.getComponentName(), usersPortraitsComponent);
		}
		return usersPortraitsComponent;
	}
	
	public static UserPortraitComponent createUserPortrait(VelocityContainer vc, Translator translator, Object rowKey, PortraitUser portraitUser) {
		String name = "o_portrait_" + rowKey;
		UserPortraitComponent userPortraitComponent = vc.getComponent(name) instanceof UserPortraitComponent existing
				? existing
				: createUserPortrait(name, vc, translator.getLocale());
		userPortraitComponent.setSize(PortraitSize.small);
		userPortraitComponent.setPortraitUser(portraitUser);
		return userPortraitComponent;
	}
	
	public static UserPortraitComponent createUserPortrait(String name, FlexiTableElement table, Locale locale) {
		UserPortraitComponent usersPortraitsComponent = new UserPortraitComponent(name, locale);
		if (table != null) {
			table.getComponent().put(usersPortraitsComponent.getComponentName(), usersPortraitsComponent);
		}
		return usersPortraitsComponent;
	}
	
	public static UserPortraitComponent createUserPortrait(FlexiTableElement table, Translator translator, Object rowKey, PortraitUser portraitUser) {
		String name = "o_portrait_" + rowKey;
		UserPortraitComponent userPortraitComponent = table.getComponent().getComponent(name) instanceof UserPortraitComponent existing
				? existing
				: createUserPortrait(name, table, translator.getLocale());
		userPortraitComponent.setSize(PortraitSize.small);
		userPortraitComponent.setPortraitUser(portraitUser);
		return userPortraitComponent;
	}
	
	public static UsersPortraitsComponent createUsersPortraits(UserRequest ureq, String name, VelocityContainer vc) {
		UsersPortraitsComponent usersPortraitsComponent = new UsersPortraitsComponent(ureq, name);
		if (vc != null) {
			vc.put(usersPortraitsComponent.getComponentName(), usersPortraitsComponent);
		}
		return usersPortraitsComponent;
	}
	
	public static UsersPortraitsComponent createUsersPortraits(UserRequest ureq, VelocityContainer vc, Translator translator, Object rowKey,
			List<PortraitUser> portraitUsers, String ariaI18nKey, int maxUsersVisible) {
		String name = "o_portraits_" + rowKey;
		UsersPortraitsComponent usersPortraitsComponent = vc.getComponent(name) instanceof UsersPortraitsComponent existing
				? existing
				: createUsersPortraits(ureq, name, vc);
		if (StringHelper.containsNonWhitespace(ariaI18nKey)) {
			usersPortraitsComponent.setAriaLabel(translator.translate(ariaI18nKey));
		}
		usersPortraitsComponent.setSize(PortraitSize.small);
		usersPortraitsComponent.setMaxUsersVisible(maxUsersVisible);
		usersPortraitsComponent.setUsers(portraitUsers);
		return usersPortraitsComponent;
	}
	
	public static DefaultFlexiColumnModel createPortraitColumn(Translator translator, FlexiColumnDef def) {
		DefaultFlexiColumnModel portraitCol = new DefaultFlexiColumnModel(def);
		portraitCol.setIconHeader("o_icon o_icon_profile");
		portraitCol.setHeaderLabel(translator.translate("user.portrait"));
		portraitCol.setHeaderTooltip(translator.translate("user.portrait"));
		portraitCol.setExportable(false);
		return portraitCol;
	}
	
	public static DefaultFlexiColumnModel createPortraitsColumn(FlexiColumnDef def) {
		DefaultFlexiColumnModel portraitsCol = new DefaultFlexiColumnModel(def);
		portraitsCol.setExportable(false);
		return portraitsCol;
	}
	
}
