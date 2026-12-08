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
package org.olat.basesecurity.manager;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

import org.assertj.core.api.Assertions;
import org.junit.Assert;
import org.junit.Test;
import org.olat.basesecurity.OrganisationRoles;
import org.olat.basesecurity.OrganisationService;
import org.olat.basesecurity.RightProvider;
import org.olat.core.commons.persistence.DB;
import org.olat.core.id.Identity;
import org.olat.core.id.Organisation;
import org.olat.modules.coach.security.PendingCourseBookingsRightProvider;
import org.olat.test.JunitTestHelper;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;

/**
 *
 * Initial date: 9 oct 2020<br>
 * @author aboeckle, alexander.boeckle@frentix.com
 *
 */
public class OrganisationRoleRightDAOTest extends OlatTestCase {
	
    @Autowired
    private DB dbInstance;
    @Autowired
    private OrganisationService organisationService;
    @Autowired
    private OrganisationRoleRightDAO organisationRoleRightDao;
    @Autowired
    private PendingCourseBookingsRightProvider pendingCourseBookingsRightProvider;
    
    @Test
    public void assertPendingCourseBookingsRightProviderExists() {
    	Assert.assertNotNull(pendingCourseBookingsRightProvider);
    }

    @Test
    public void loadNotDefinedRights() {
    	Organisation root = organisationService.createOrganisation("Org-role-rights 1", "Org-role-rights 1", null, null, null, JunitTestHelper.getDefaultActor());
    	dbInstance.commitAndCloseSession();
    	
        List<RightProvider> rights = organisationService.getGrantedOrganisationRights(root, OrganisationRoles.linemanager);
        Assert.assertNotNull(rights);
        Assert.assertTrue(rights.isEmpty());
    }

    @Test
    public void setRightsForRole() {
    	Organisation root = organisationService.createOrganisation("Org-role-rights 2", "Org-role-rights 2", null, null, null, JunitTestHelper.getDefaultActor());
    	dbInstance.commitAndCloseSession();
    	
        List<RightProvider> allRights = organisationService.getAllOrganisationRights(OrganisationRoles.linemanager);
        Collection<String> selectedRights = allRights.stream().map(RightProvider::getRight).collect(Collectors.toSet());
        organisationService.setGrantedOrganisationRights(root, OrganisationRoles.linemanager, selectedRights);
        dbInstance.commitAndCloseSession();

        List<RightProvider> rightsFromOrgRole = organisationService.getGrantedOrganisationRights(root, OrganisationRoles.linemanager);
        Assert.assertNotNull(rightsFromOrgRole);
        Assert.assertEquals(allRights.size(), rightsFromOrgRole.size());
    }

    @Test
    public void getRightsForChildOrganisation() {
    	Organisation root = organisationService.createOrganisation("Org-role-rights 3", "Org-role-rights 3", null, null, null, JunitTestHelper.getDefaultActor());
    	Organisation child = organisationService.createOrganisation("Org-role-rights 3.1", "Org-role-rights 3.1", null, root, null, JunitTestHelper.getDefaultActor());
    	dbInstance.commitAndCloseSession();
    	
        List<RightProvider> allRights = organisationService.getAllOrganisationRights(OrganisationRoles.linemanager);
        Collection<String> selectedRights = allRights.stream().map(RightProvider::getRight).collect(Collectors.toList());
        organisationService.setGrantedOrganisationRights(root, OrganisationRoles.linemanager, selectedRights);
        dbInstance.commitAndCloseSession();

        List<RightProvider> rightsFromChild = organisationService.getGrantedOrganisationRights(child, OrganisationRoles.linemanager);
        Assert.assertNotNull(rightsFromChild);
        Assert.assertEquals(allRights.size(), rightsFromChild.size());
    }
    
    @Test
    public void getRightsForChildOrganisations() {
    	Organisation root = organisationService.createOrganisation("Org-role-rights 3b", "Org-b-role-rights 3b", null, null, null, JunitTestHelper.getDefaultActor());
    	Organisation child = organisationService.createOrganisation("Org-role-rights 3b.1", "Org--brole-rights 3b.1", null, root, null, JunitTestHelper.getDefaultActor());
    	dbInstance.commitAndCloseSession();
    	
        List<RightProvider> allRights = organisationService.getAllOrganisationRights(OrganisationRoles.linemanager);
        Collection<String> selectedRights = allRights.stream().map(RightProvider::getRight).collect(Collectors.toList());
        organisationService.setGrantedOrganisationRights(root, OrganisationRoles.linemanager, selectedRights);
        dbInstance.commitAndCloseSession();

        List<RightProvider> rightsFromChild = organisationService.getGrantedOrganisationsRights(List.of(child), OrganisationRoles.linemanager);
        Assert.assertNotNull(rightsFromChild);
        Assert.assertEquals(allRights.size(), rightsFromChild.size());
    }
    
    @Test
    public void getRightsFromRootForManager() {
    	Organisation root = organisationService.createOrganisation("Org-role-rights 6", "Org-role-rights 6", null, null, null, JunitTestHelper.getDefaultActor());
    	Organisation child = organisationService.createOrganisation("Org-role-rights 6.1", "Org-role-rights 6.1", null, root, null, JunitTestHelper.getDefaultActor());
    	dbInstance.commitAndCloseSession();

    	List<String> selectedRights = List.of(PendingCourseBookingsRightProvider.RELATION_RIGHT);
    	organisationService.setGrantedOrganisationRights(root, OrganisationRoles.educationmanager, selectedRights);

    	Identity educationManager = JunitTestHelper.createAndPersistIdentityAsRndUser("education-manager-1", child, JunitTestHelper.PWD);
    	organisationService.addMember(child, educationManager, OrganisationRoles.educationmanager, educationManager);
    	dbInstance.commitAndCloseSession();

    	List<String> rightsFromChild = organisationRoleRightDao.getRights(educationManager, List.of(child), List.of(OrganisationRoles.educationmanager));
    	Assertions.assertThat(rightsFromChild)
    		.isNotNull()
    		.containsExactly(PendingCourseBookingsRightProvider.RELATION_RIGHT);
        
        List<String> notRightsFromChild = organisationRoleRightDao.getRights(educationManager, List.of(child), List.of(OrganisationRoles.linemanager));
        Assertions.assertThat(notRightsFromChild)
    		.isNotNull()
    		.isEmpty();
    }
    
    @Test
    public void getRightsFromChildForManager() {
    	Organisation root = organisationService.createOrganisation("Org-role-rights 7", "Org-role-rights 7", null, null, null, JunitTestHelper.getDefaultActor());
    	Organisation child = organisationService.createOrganisation("Org-role-rights 7.1", "Org-role-rights 7.1", null, root, null, JunitTestHelper.getDefaultActor());
    	dbInstance.commitAndCloseSession();

    	List<String> selectedRights = List.of(PendingCourseBookingsRightProvider.RELATION_RIGHT);
    	organisationService.setGrantedOrganisationRights(root, OrganisationRoles.linemanager, selectedRights);

    	Identity lineManager = JunitTestHelper.createAndPersistIdentityAsRndUser("line-manager-1", child, JunitTestHelper.PWD);
    	organisationService.addMember(child, lineManager, OrganisationRoles.linemanager, lineManager);
    	dbInstance.commitAndCloseSession();

    	List<String> rightsFromChild = organisationRoleRightDao.getRights(lineManager, List.of(child), List.of(OrganisationRoles.linemanager));
    	Assertions.assertThat(rightsFromChild)
    		.isNotNull()
    		.containsExactly(PendingCourseBookingsRightProvider.RELATION_RIGHT);
        
        List<String> notRightsFromChild = organisationRoleRightDao.getRights(lineManager, List.of(child), List.of(OrganisationRoles.educationmanager));
        Assertions.assertThat(notRightsFromChild)
    		.isNotNull()
    		.isEmpty();
    }
    

    @Test
    public void moveOrganisation() {
    	Organisation root = organisationService.createOrganisation("Org-role-rights 4.1", "Org-role-rights 4.1", null, null, null, JunitTestHelper.getDefaultActor());
    	Organisation rootAlt = organisationService.createOrganisation("Org-role-rights 4.2", "Org-role-rights 4.2", null, null, null, JunitTestHelper.getDefaultActor());
    	dbInstance.commitAndCloseSession();
    	
        List<RightProvider> allRights = organisationService.getAllOrganisationRights(OrganisationRoles.linemanager);
        Collection<String> selectedRights = allRights.stream().map(RightProvider::getRight).collect(Collectors.toList());

        organisationService.setGrantedOrganisationRights(root, OrganisationRoles.linemanager, selectedRights);

        organisationService.moveOrganisation(root, rootAlt, JunitTestHelper.getDefaultActor());

        List<RightProvider> rightsFromOrgRole = organisationService.getGrantedOrganisationRights(rootAlt, OrganisationRoles.linemanager);

        Assert.assertNotNull(rightsFromOrgRole);
        Assert.assertEquals(0, rightsFromOrgRole.size());
    }

    @Test
    public void deleteOrganisation() {
    	Organisation root = organisationService.createOrganisation("Org-role-rights 5", "Org-role-rights 5", null, null, null, JunitTestHelper.getDefaultActor());
        List<RightProvider> allRights = organisationService.getAllOrganisationRights(OrganisationRoles.linemanager);
        Collection<String> selectedRights = allRights.stream().map(RightProvider::getRight).collect(Collectors.toList());

        organisationService.setGrantedOrganisationRights(root, OrganisationRoles.linemanager, selectedRights);
        dbInstance.commitAndCloseSession();

        organisationService.deleteOrganisation(root, null, JunitTestHelper.getDefaultActor());

        List<RightProvider> rightsFromOrgRole = organisationService.getGrantedOrganisationRights(root, OrganisationRoles.linemanager);

        Assert.assertNotNull(rightsFromOrgRole);
        Assert.assertEquals(0, rightsFromOrgRole.size());
    }

}
