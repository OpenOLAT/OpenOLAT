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
package org.olat.repository.ui;

import java.util.List;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.Component;
import org.olat.core.gui.components.emptystate.EmptyStateConfig;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.id.Identity;
import org.olat.core.id.Organisation;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryRuntimeType;

public interface RepositoryEntryReferenceProvider {
	
	public List<String> getResourceTypes();
	
	public List<Organisation> getDefaultOrganisations();
	
	public String getIconCssClass(RepositoryEntry repositoryEntry);
	
	public EmptyStateConfig getEmptyStateConfig();
	
	public String getSelectionTitle();
	
	public ReferenceContentProvider getReferenceContentProvider();
	
	public boolean isReplaceable(RepositoryEntry repositoryEntry);
	
	public boolean isEditable(RepositoryEntry repositoryEntry, Identity identity);
	
	public boolean canCreate();
	
	public boolean canImport();
	
	public boolean hasReferencesHistory();
	
	public Controller getReferencesHistoryController(UserRequest ureq, WindowControl wControl);
	
	/**
	 * Confirmation afterwards that the repository entry can be replaced.
	 * 
	 * @return confirmation true/false and eventual an error message if false
	 */
	public Confirm confirmCanReplace(UserRequest ureq);
	
	public String getWarningMessage();
	
	public default boolean useNewSelectionDialog() {
		return false;
	}

	public default TableConfiguration getTableConfiguration() {
		return TableConfiguration.DEFAULT;
	}

	public default boolean isSharedWithMeTabEnabled() {
		return true;
	}

	public default String getMyTabLabel() {
		return null;
	}
	
	public default EmptyScreenData getEmptyScreenDataForNoEntriesYet() {
		return null;
	}

	public default EmptyScreenData getEmptyScreenDataForNoEntriesInView() {
		return null;
	}

	public default String getEnterSearchTermMessage() {
		return null;
	}

	public default List<RepositoryEntryRuntimeType> getSharedWithMeRuntimeTypes() {
		return null;
	}

	public static interface ReferenceContentProvider {
		
		public Component getContent(RepositoryEntry repositoryEntry);
		
		public void refresh(Component cmp, RepositoryEntry repositoryEntry);
		
	}
	
	public boolean hasSettings();

	public boolean isSettingsEditable(RepositoryEntry repositoryEntry, Identity identity);
	
	public SettingsContentProvider getSettingsContentProvider();
	
	public static interface SettingsContentProvider {
		
		public Component getSettingsContent(RepositoryEntry repositoryEntry);
		
		public void refreshSettings(Component cmp, RepositoryEntry repositoryEntry);
		
		public Controller getEditSettingsController(UserRequest ureq, WindowControl wControl, RepositoryEntry repositoryEntry);
		
	}
	
	public record Confirm(boolean canReplace, String errorMessage) {
		
	}
}