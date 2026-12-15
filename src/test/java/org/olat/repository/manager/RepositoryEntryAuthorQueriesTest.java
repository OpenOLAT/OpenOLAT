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
package org.olat.repository.manager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.olat.test.JunitTestHelper.random;

import java.util.Arrays;
import java.util.List;

import org.junit.Assert;
import org.junit.Test;
import org.olat.basesecurity.BaseSecurity;
import org.olat.basesecurity.Group;
import org.olat.basesecurity.GroupMembershipInheritance;
import org.olat.basesecurity.GroupRoles;
import org.olat.basesecurity.OrganisationRoles;
import org.olat.basesecurity.OrganisationService;
import org.olat.basesecurity.manager.GroupDAO;
import org.olat.core.commons.persistence.DB;
import org.olat.core.id.Identity;
import org.olat.core.id.Organisation;
import org.olat.core.id.OrganisationRef;
import org.olat.core.id.Roles;
import org.olat.modules.taxonomy.Taxonomy;
import org.olat.modules.taxonomy.TaxonomyLevel;
import org.olat.modules.taxonomy.TaxonomyService;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryAllowToLeaveOptions;
import org.olat.repository.RepositoryEntryAuthorView;
import org.olat.repository.RepositoryEntryAuthorViewResults;
import org.olat.repository.RepositoryEntryRuntimeType;
import org.olat.repository.RepositoryEntryStatusEnum;
import org.olat.repository.RepositoryManager;
import org.olat.repository.RepositoryService;
import org.olat.repository.model.SearchAuthorRepositoryEntryViewParams;
import org.olat.repository.model.SearchAuthorRepositoryEntryViewParams.OrderBy;
import org.olat.test.JunitTestHelper;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 
 * Check if the query with the sort argument are "playable" but don't
 * check if the order by goes in the right direction.
 * 
 * Initial date: 04.06.2014<br>
 * @author srosse, stephane.rosse@frentix.com, http://www.frentix.com
 *
 */
public class RepositoryEntryAuthorQueriesTest extends OlatTestCase {
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private BaseSecurity securityManager;
	@Autowired
	private RepositoryManager repositoryManager;
	@Autowired
	private RepositoryService repositoryService;
	@Autowired
	private RepositoryEntryRelationDAO repositoryEntryRelationDao;
	@Autowired
	private RepositoryEntryAuthorQueries repositoryEntryAuthorViewQueries;
	@Autowired
	private TaxonomyService taxomomyService;
	@Autowired
	private OrganisationService organisationService;
	@Autowired
	private GroupDAO groupDao;
	
	@Test
	public void searchViews() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndUser("view-");
		dbInstance.commit();
		Roles roles = securityManager.getRoles(id);
		
		SearchAuthorRepositoryEntryViewParams params
			= new SearchAuthorRepositoryEntryViewParams(id, roles);
		params.setMarked(Boolean.TRUE);
		
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, 10);
		Assert.assertNotNull(results);
		Assert.assertNotNull(results.getViews());
	}
	
	@Test
	public void searchViews_withoutRoles() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndUser("view-");
		dbInstance.commit();
		
		SearchAuthorRepositoryEntryViewParams params
			= new SearchAuthorRepositoryEntryViewParams(id, null);
		params.setMarked(Boolean.TRUE);
		
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, 10);
		Assert.assertNotNull(results);
		Assert.assertNotNull(results.getViews());
	}
	
	@Test
	public void searchViews_deleted() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndLearnResourceManager("view-");
		dbInstance.commit();
		Roles roles = securityManager.getRoles(id);
		
		SearchAuthorRepositoryEntryViewParams params
			= new SearchAuthorRepositoryEntryViewParams(id, roles);
		params.setStatus(new RepositoryEntryStatusEnum[] { RepositoryEntryStatusEnum.deleted });
		
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, 10);
		Assert.assertNotNull(results);
		Assert.assertNotNull(results.getViews());
	}
	
	/**
	 * Search by author
	 */
	@Test
	public void searchViews_preparation_byAuthor() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndAuthor("view-3-");
		RepositoryEntry reOwner = JunitTestHelper.createAndPersistRepositoryEntry(true);
		repositoryManager.setStatus(reOwner, RepositoryEntryStatusEnum.preparation);
		repositoryEntryRelationDao.addRole(id, reOwner, GroupRoles.owner.name());
		RepositoryEntry reNotOwner = JunitTestHelper.createAndPersistRepositoryEntry(true);
		repositoryManager.setStatus(reNotOwner, RepositoryEntryStatusEnum.preparation);
		
		dbInstance.commitAndCloseSession();
		
		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(id, Roles.authorRoles());
		String firstName = id.getUser().getFirstName();
		params.setAuthor(firstName.substring(1, 6));

		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);
		Assert.assertTrue(contains(reOwner, results));
		Assert.assertFalse(contains(reNotOwner, results));
	}
	
	/**
	 * Check the visibility of entries in preparation status.
	 */
	@Test
	public void searchViews_preparation_asAuthor() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndAuthor("view-3-");
		RepositoryEntry reOwner = JunitTestHelper.createAndPersistRepositoryEntry(true);
		repositoryManager.setStatus(reOwner, RepositoryEntryStatusEnum.preparation);
		repositoryEntryRelationDao.addRole(id, reOwner, GroupRoles.owner.name());
		RepositoryEntry reNotOwner = JunitTestHelper.createAndPersistRepositoryEntry(true);
		repositoryManager.setStatus(reNotOwner, RepositoryEntryStatusEnum.preparation);
		
		dbInstance.commitAndCloseSession();
		
		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(id, Roles.authorRoles());

		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);
		Assert.assertTrue(contains(reOwner, results));
		Assert.assertFalse(contains(reNotOwner, results));
	}
	
	/**
	 * Check the visibility of entries in review status with the various
	 * copy / download / reference flags.
	 */
	@Test
	public void searchViews_review_asAuthor() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndAuthor("view-3-");
		RepositoryEntry reOwner = JunitTestHelper.createAndPersistRepositoryEntry(true);
		repositoryManager.setStatus(reOwner, RepositoryEntryStatusEnum.review);
		repositoryEntryRelationDao.addRole(id, reOwner, GroupRoles.owner.name());
		RepositoryEntry reNotOwner = JunitTestHelper.createAndPersistRepositoryEntry(true);
		repositoryManager.setStatus(reNotOwner, RepositoryEntryStatusEnum.review);
		RepositoryEntry reNotOwnerButCopy = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reNotOwnerButCopy = repositoryManager.setStatus(reNotOwnerButCopy, RepositoryEntryStatusEnum.review);
		repositoryManager.setAccess(reNotOwnerButCopy, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				true, false, false, false, null);
		RepositoryEntry reNotOwnerButReference = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reNotOwnerButReference = repositoryManager.setStatus(reNotOwnerButReference, RepositoryEntryStatusEnum.review);
		repositoryManager.setAccess(reNotOwnerButReference, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, true, false, false, null);
		RepositoryEntry reNotOwnerButDownload = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reNotOwnerButDownload = repositoryManager.setStatus(reNotOwnerButReference, RepositoryEntryStatusEnum.review);
		repositoryManager.setAccess(reNotOwnerButDownload, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, false, true, true, null);
		dbInstance.commitAndCloseSession();
		
		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(id, Roles.authorRoles());
		params.setCanCopy(true);
		params.setCanDownload(true);
		params.setCanReference(true);

		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);
		Assert.assertTrue(contains(reOwner, results));
		Assert.assertFalse(contains(reNotOwner, results));
		Assert.assertTrue(contains(reNotOwnerButCopy, results));
		Assert.assertTrue(contains(reNotOwnerButReference, results));
		Assert.assertTrue(contains(reNotOwnerButDownload, results));
	}
	
	/**
	 * Check the visibility of entries in preparation status.
	 */
	@Test
	public void searchViews_idRefs() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndAuthor("view-3-");
		RepositoryEntry reOwner = JunitTestHelper.createAndPersistRepositoryEntry(true);
		repositoryManager.setStatus(reOwner, RepositoryEntryStatusEnum.coachpublished);
		repositoryEntryRelationDao.addRole(id, reOwner, GroupRoles.owner.name());
		RepositoryEntry reNotOwner = JunitTestHelper.createAndPersistRepositoryEntry(true);
		repositoryManager.setStatus(reNotOwner, RepositoryEntryStatusEnum.coachpublished);
		RepositoryEntry reNotOwnerButCopy = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reNotOwnerButCopy = repositoryManager.setStatus(reNotOwnerButCopy, RepositoryEntryStatusEnum.coachpublished);
		repositoryManager.setAccess(reNotOwnerButCopy, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				true, false, false, false, null);
		dbInstance.commitAndCloseSession();
		
		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(id, Roles.authorRoles());
		params.setIdAndRefs(reOwner.getKey().toString());

		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);
		Assert.assertTrue(contains(reOwner, results));
		Assert.assertFalse(contains(reNotOwner, results));
		Assert.assertFalse(contains(reNotOwnerButCopy, results));
	}
	
	/**
	 * Check the visibility of entries with different status as an author
	 * and the entries have the flags copy allowed set.
	 */
	@Test
	public void searchViews_statusAsAuthorCanCopy() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndAuthor("view-4-");
		
		// a set of entries with every possible status
		RepositoryEntry rePreparation = JunitTestHelper.createAndPersistRepositoryEntry(true);
		rePreparation = repositoryManager.setStatus(rePreparation, RepositoryEntryStatusEnum.preparation);
		rePreparation = repositoryManager.setAccess(rePreparation, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				true, false, false, false, null);
		RepositoryEntry reReview = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reReview = repositoryManager.setStatus(reReview, RepositoryEntryStatusEnum.review);
		reReview = repositoryManager.setAccess(reReview, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				true, false, false, false, null);
		RepositoryEntry reCoachPublished = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reCoachPublished = repositoryManager.setStatus(reCoachPublished, RepositoryEntryStatusEnum.coachpublished);
		reCoachPublished = repositoryManager.setAccess(reCoachPublished, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				true, false, false, false, null);
		RepositoryEntry rePublished = JunitTestHelper.createAndPersistRepositoryEntry(true);
		rePublished = repositoryManager.setStatus(rePublished, RepositoryEntryStatusEnum.published);
		rePublished = repositoryManager.setAccess(rePublished, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				true, false, false, false, null);
		RepositoryEntry reClosed = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reClosed = repositoryManager.setStatus(reClosed, RepositoryEntryStatusEnum.closed);
		reClosed = repositoryManager.setAccess(reClosed, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				true, false, false, false, null);
		RepositoryEntry reTrash = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reTrash = repositoryManager.setStatus(reTrash, RepositoryEntryStatusEnum.trash);
		reTrash = repositoryManager.setAccess(reTrash, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				true, false, false, false, null);
		RepositoryEntry reDeleted = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reDeleted = repositoryManager.setStatus(reDeleted, RepositoryEntryStatusEnum.deleted);
		reDeleted = repositoryManager.setAccess(reDeleted,false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				true, false, false, false, null);
		
		dbInstance.commitAndCloseSession();
		
		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(id, Roles.authorRoles());
		params.setCanCopy(true);
		
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);
		Assert.assertFalse(contains(rePreparation, results));
		Assert.assertTrue(contains(reReview, results));
		Assert.assertTrue(contains(reCoachPublished, results));
		Assert.assertTrue(contains(rePublished, results));
		Assert.assertTrue(contains(reClosed, results));
		Assert.assertFalse(contains(reTrash, results));
		Assert.assertFalse(contains(reDeleted, results));
	}
	
	/**
	 * Check the visibility of entries with different status as an author
	 * with no flags copy / download / reference set.
	 */
	@Test
	public void searchViews_statusAsAuthorNoReferenceable() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndAuthor("view-4-");
		
		// a set of entries with every possible status
		RepositoryEntry rePreparation = JunitTestHelper.createAndPersistRepositoryEntry(true);
		rePreparation = repositoryManager.setStatus(rePreparation, RepositoryEntryStatusEnum.preparation);
		RepositoryEntry reReview = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reReview = repositoryManager.setStatus(reReview, RepositoryEntryStatusEnum.review);
		RepositoryEntry reCoachPublished = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reCoachPublished = repositoryManager.setStatus(reCoachPublished, RepositoryEntryStatusEnum.coachpublished);
		RepositoryEntry rePublished = JunitTestHelper.createAndPersistRepositoryEntry(true);
		rePublished = repositoryManager.setStatus(rePublished, RepositoryEntryStatusEnum.published);
		RepositoryEntry reClosed = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reClosed = repositoryManager.setStatus(reClosed, RepositoryEntryStatusEnum.closed);
		RepositoryEntry reTrash = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reTrash = repositoryManager.setStatus(reTrash, RepositoryEntryStatusEnum.trash);
		RepositoryEntry reDeleted = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reDeleted = repositoryManager.setStatus(reDeleted, RepositoryEntryStatusEnum.deleted);
		
		dbInstance.commitAndCloseSession();
		
		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(id, Roles.authorRoles());
		
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);
		Assert.assertFalse(contains(rePreparation, results));
		Assert.assertFalse(contains(reReview, results));
		Assert.assertFalse(contains(reCoachPublished, results));
		Assert.assertFalse(contains(rePublished, results));
		Assert.assertFalse(contains(reClosed, results));
		Assert.assertFalse(contains(reTrash, results));
		Assert.assertFalse(contains(reDeleted, results));
	}
	
	@Test
	public void searchViews_statusAsAuthorCanDownload() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndAuthor("view-4b-");
		
		// a set of entries with every possible status
		RepositoryEntry rePreparation = JunitTestHelper.createAndPersistRepositoryEntry(true);
		rePreparation = repositoryManager.setStatus(rePreparation, RepositoryEntryStatusEnum.preparation);
		rePreparation = repositoryManager.setAccess(rePreparation, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, false, true, false, null);
		RepositoryEntry reReview = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reReview = repositoryManager.setStatus(reReview, RepositoryEntryStatusEnum.review);
		reReview = repositoryManager.setAccess(reReview, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, false, true, false, null);
		RepositoryEntry reCoachPublished = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reCoachPublished = repositoryManager.setStatus(reCoachPublished, RepositoryEntryStatusEnum.coachpublished);
		reCoachPublished = repositoryManager.setAccess(reCoachPublished, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, false, true, false, null);
		RepositoryEntry rePublished = JunitTestHelper.createAndPersistRepositoryEntry(true);
		rePublished = repositoryManager.setStatus(rePublished, RepositoryEntryStatusEnum.published);
		rePublished = repositoryManager.setAccess(rePublished, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, false, true, false, null);
		RepositoryEntry reClosed = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reClosed = repositoryManager.setStatus(reClosed, RepositoryEntryStatusEnum.closed);
		reClosed = repositoryManager.setAccess(reClosed, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, false, true, false, null);
		RepositoryEntry reTrash = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reTrash = repositoryManager.setStatus(reTrash, RepositoryEntryStatusEnum.trash);
		reTrash = repositoryManager.setAccess(reTrash, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, false, true, false, null);
		RepositoryEntry reDeleted = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reDeleted = repositoryManager.setStatus(reDeleted, RepositoryEntryStatusEnum.deleted);
		reDeleted = repositoryManager.setAccess(reDeleted,false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, false, true, false, null);
		
		dbInstance.commitAndCloseSession();
		
		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(id, Roles.authorRoles());
		params.setCanDownload(true);
		
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);
		Assert.assertFalse(contains(rePreparation, results));
		Assert.assertTrue(contains(reReview, results));
		Assert.assertTrue(contains(reCoachPublished, results));
		Assert.assertTrue(contains(rePublished, results));
		Assert.assertTrue(contains(reClosed, results));
		Assert.assertFalse(contains(reTrash, results));
		Assert.assertFalse(contains(reDeleted, results));
	}
	
	/**
	 * Check the visibility of entries with different status as an author
	 * with no flags copy / download / reference set.
	 */
	@Test
	public void searchViews_status_asAuthorDeleted() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndAuthor("view-4-");
		
		// a set of entries with every possible status
		RepositoryEntry rePreparation = JunitTestHelper.createAndPersistRepositoryEntry(true);
		rePreparation = repositoryManager.setStatus(rePreparation, RepositoryEntryStatusEnum.preparation);
		repositoryEntryRelationDao.addRole(id, rePreparation, GroupRoles.owner.name());
		RepositoryEntry reReview = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reReview = repositoryManager.setStatus(reReview, RepositoryEntryStatusEnum.review);
		repositoryEntryRelationDao.addRole(id, reReview, GroupRoles.owner.name());
		RepositoryEntry reCoachPublished = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reCoachPublished = repositoryManager.setStatus(reCoachPublished, RepositoryEntryStatusEnum.coachpublished);
		repositoryEntryRelationDao.addRole(id, reCoachPublished, GroupRoles.owner.name());
		RepositoryEntry rePublished = JunitTestHelper.createAndPersistRepositoryEntry(true);
		rePublished = repositoryManager.setStatus(rePublished, RepositoryEntryStatusEnum.published);
		repositoryEntryRelationDao.addRole(id, rePublished, GroupRoles.owner.name());
		RepositoryEntry reClosed = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reClosed = repositoryManager.setStatus(reClosed, RepositoryEntryStatusEnum.closed);
		repositoryEntryRelationDao.addRole(id, reClosed, GroupRoles.owner.name());
		RepositoryEntry reTrash = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reTrash = repositoryManager.setStatus(reTrash, RepositoryEntryStatusEnum.trash);
		repositoryEntryRelationDao.addRole(id, reTrash, GroupRoles.owner.name());
		RepositoryEntry reDeleted = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reDeleted = repositoryManager.setStatus(reDeleted, RepositoryEntryStatusEnum.deleted);
		repositoryEntryRelationDao.addRole(id, reDeleted, GroupRoles.owner.name());
		
		dbInstance.commitAndCloseSession();
		
		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(id, Roles.authorRoles());
		params.setStatus(new RepositoryEntryStatusEnum[] { RepositoryEntryStatusEnum.trash });
		params.setOwned(true);
		
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);
		Assert.assertFalse(contains(rePreparation, results));
		Assert.assertFalse(contains(reReview, results));
		Assert.assertFalse(contains(reCoachPublished, results));
		Assert.assertFalse(contains(rePublished, results));
		Assert.assertFalse(contains(reClosed, results));
		Assert.assertTrue(contains(reTrash, results));
		Assert.assertFalse(contains(reDeleted, results));
	}
	
	/**
	 * Check the visibility of entries with different status as an author.
	 */
	@Test
	public void searchViews_status_asLearnResourceManager() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndLearnResourceManager("view-4-");
		
		// a set of entries with every possible status
		RepositoryEntry rePreparation = JunitTestHelper.createAndPersistRepositoryEntry(true);
		rePreparation = repositoryManager.setStatus(rePreparation, RepositoryEntryStatusEnum.preparation);
		RepositoryEntry reReview = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reReview = repositoryManager.setStatus(reReview, RepositoryEntryStatusEnum.review);
		RepositoryEntry reCoachPublished = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reCoachPublished = repositoryManager.setStatus(reCoachPublished, RepositoryEntryStatusEnum.coachpublished);
		RepositoryEntry rePublished = JunitTestHelper.createAndPersistRepositoryEntry(true);
		rePublished = repositoryManager.setStatus(rePublished, RepositoryEntryStatusEnum.published);
		RepositoryEntry reClosed = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reClosed = repositoryManager.setStatus(reClosed, RepositoryEntryStatusEnum.closed);
		RepositoryEntry reTrash = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reTrash = repositoryManager.setStatus(reTrash, RepositoryEntryStatusEnum.trash);
		RepositoryEntry reDeleted = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reDeleted = repositoryManager.setStatus(reDeleted, RepositoryEntryStatusEnum.deleted);
		
		dbInstance.commitAndCloseSession();
		
		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(id, Roles.learnResourceManagerRoles());
		
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);
		Assert.assertTrue(contains(rePreparation, results));
		Assert.assertTrue(contains(reReview, results));
		Assert.assertTrue(contains(reCoachPublished, results));
		Assert.assertTrue(contains(rePublished, results));
		Assert.assertTrue(contains(reClosed, results));
		Assert.assertFalse(contains(reTrash, results));
		Assert.assertFalse(contains(reDeleted, results));
	}
	
	/**
	 * Check the visibility of entries with different status as an author.
	 */
	@Test
	public void searchViews_status_asOwner() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndLearnResourceManager("view-4-");
		
		// a set of entries with every possible status
		RepositoryEntry reOwned = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reOwned = repositoryManager.setStatus(reOwned, RepositoryEntryStatusEnum.preparation);
		repositoryEntryRelationDao.addRole(id, reOwned, GroupRoles.owner.name());
		RepositoryEntry reOwned2 = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reOwned2 = repositoryManager.setStatus(reOwned2, RepositoryEntryStatusEnum.preparation);
		repositoryEntryRelationDao.addRole(id, reOwned2, GroupRoles.owner.name());
		dbInstance.commitAndCloseSession();
		
		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(id, Roles.authorRoles());
		params.setOwned(true);
		params.addResourceTypes(reOwned.getOlatResource().getResourceableTypeName());
		params.addResourceTypes(reOwned2.getOlatResource().getResourceableTypeName());
		
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);
		Assert.assertTrue(contains(reOwned, results));
	}
	
	/**
	 * Check the visibility of entries with different status as an administrator.
	 */
	@Test
	public void searchViews_status_asAdministrator() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndAdmin("view-4-");
		
		// a set of entries with every possible status
		RepositoryEntry rePreparation = JunitTestHelper.createAndPersistRepositoryEntry(true);
		rePreparation = repositoryManager.setStatus(rePreparation, RepositoryEntryStatusEnum.preparation);
		RepositoryEntry reReview = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reReview = repositoryManager.setStatus(reReview, RepositoryEntryStatusEnum.review);
		RepositoryEntry reCoachPublished = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reCoachPublished = repositoryManager.setStatus(reCoachPublished, RepositoryEntryStatusEnum.coachpublished);
		RepositoryEntry rePublished = JunitTestHelper.createAndPersistRepositoryEntry(true);
		rePublished = repositoryManager.setStatus(rePublished, RepositoryEntryStatusEnum.published);
		RepositoryEntry reClosed = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reClosed = repositoryManager.setStatus(reClosed, RepositoryEntryStatusEnum.closed);
		RepositoryEntry reTrash = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reTrash = repositoryManager.setStatus(reTrash, RepositoryEntryStatusEnum.trash);
		RepositoryEntry reDeleted = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reDeleted = repositoryManager.setStatus(reDeleted, RepositoryEntryStatusEnum.deleted);
		
		dbInstance.commitAndCloseSession();
		
		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(id, Roles.administratorRoles());
		
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);
		Assert.assertTrue(contains(rePreparation, results));
		Assert.assertTrue(contains(reReview, results));
		Assert.assertTrue(contains(reCoachPublished, results));
		Assert.assertTrue(contains(rePublished, results));
		Assert.assertTrue(contains(reClosed, results));
		Assert.assertFalse(contains(reTrash, results));
		Assert.assertFalse(contains(reDeleted, results));
	}
	
	/**
	 * Check the visibility of entries with different status as an administrator.
	 */
	@Test
	public void searchViews_status_asAdministratorSearchDeleted() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndAdmin("view-4-");
		
		// a set of entries with every possible status
		RepositoryEntry rePreparation = JunitTestHelper.createAndPersistRepositoryEntry(true);
		rePreparation = repositoryManager.setStatus(rePreparation, RepositoryEntryStatusEnum.preparation);
		RepositoryEntry reReview = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reReview = repositoryManager.setStatus(reReview, RepositoryEntryStatusEnum.review);
		RepositoryEntry reCoachPublished = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reCoachPublished = repositoryManager.setStatus(reCoachPublished, RepositoryEntryStatusEnum.coachpublished);
		RepositoryEntry rePublished = JunitTestHelper.createAndPersistRepositoryEntry(true);
		rePublished = repositoryManager.setStatus(rePublished, RepositoryEntryStatusEnum.published);
		RepositoryEntry reClosed = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reClosed = repositoryManager.setStatus(reClosed, RepositoryEntryStatusEnum.closed);
		RepositoryEntry reTrash = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reTrash = repositoryManager.setStatus(reTrash, RepositoryEntryStatusEnum.trash);
		RepositoryEntry reDeleted = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reDeleted = repositoryManager.setStatus(reDeleted, RepositoryEntryStatusEnum.deleted);
		
		dbInstance.commitAndCloseSession();
		
		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(id, Roles.administratorRoles());
		params.setStatus(new RepositoryEntryStatusEnum[] { RepositoryEntryStatusEnum.trash });
		
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);
		Assert.assertFalse(contains(rePreparation, results));
		Assert.assertFalse(contains(reReview, results));
		Assert.assertFalse(contains(reCoachPublished, results));
		Assert.assertFalse(contains(rePublished, results));
		Assert.assertFalse(contains(reClosed, results));
		Assert.assertTrue(contains(reTrash, results));
		Assert.assertFalse(contains(reDeleted, results));
	}
	
	/**
	 * Check the visibility of entries in preparation status.
	 */
	@Test
	public void searchViews_resource() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndAuthor("view-3-");
		RepositoryEntry reOwner = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reOwner = repositoryManager.setStatus(reOwner, RepositoryEntryStatusEnum.closed);
		repositoryEntryRelationDao.addRole(id, reOwner, GroupRoles.owner.name());
		dbInstance.commitAndCloseSession();
		
		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(id, Roles.authorRoles());
		params.setOwned(true);

		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);
		Assert.assertTrue(contains(reOwner, results));
	}
	
	@Test
	public void searchViews_taxonomyLevels() {
		Identity reOwner = JunitTestHelper.createAndPersistIdentityAsRndAuthor(random());
		Taxonomy taxonomy = taxomomyService.createTaxonomy(random(), random(), random(), null);
		TaxonomyLevel level1 = taxomomyService.createTaxonomyLevel(random(), random(), null, null, null, taxonomy);
		TaxonomyLevel level2 = taxomomyService.createTaxonomyLevel(random(), random(), null, null, null, taxonomy);
		TaxonomyLevel levelOther = taxomomyService.createTaxonomyLevel(random(), random(), null, null, null, taxonomy);
		
		RepositoryEntry entry1 = JunitTestHelper.createAndPersistRepositoryEntry(true);
		repositoryEntryRelationDao.addRole(reOwner, entry1, GroupRoles.owner.name());
		repositoryService.addTaxonomyLevel(entry1, level1);
		repositoryService.addTaxonomyLevel(entry1, level2);
		RepositoryEntry entry2 = JunitTestHelper.createAndPersistRepositoryEntry(true);
		repositoryEntryRelationDao.addRole(reOwner, entry2, GroupRoles.owner.name());
		repositoryService.addTaxonomyLevel(entry2, level1);
		RepositoryEntry entryOther = JunitTestHelper.createAndPersistRepositoryEntry(true);
		repositoryEntryRelationDao.addRole(reOwner, entryOther, GroupRoles.owner.name());
		repositoryService.addTaxonomyLevel(entryOther, levelOther);
		RepositoryEntry entryNoLevel = JunitTestHelper.createAndPersistRepositoryEntry(true);
		repositoryEntryRelationDao.addRole(reOwner, entryNoLevel, GroupRoles.owner.name());
		dbInstance.commitAndCloseSession();
		
		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(reOwner, Roles.administratorRoles());
		params.setTaxonomyLevels(Arrays.asList(level1, level2));

		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);
		Assert.assertTrue(contains(entry1, results));
		Assert.assertTrue(contains(entry2, results));
		Assert.assertFalse(contains(entryOther, results));
		Assert.assertFalse(contains(entryNoLevel, results));
	}
	
	@Test
	public void searchViews_orderBy() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndUser("view-");
		dbInstance.commit();
		Roles roles = securityManager.getRoles(id);
		
		SearchAuthorRepositoryEntryViewParams params
			= new SearchAuthorRepositoryEntryViewParams(id, roles);
		params.setMarked(Boolean.TRUE);
		
		for(OrderBy orderBy:OrderBy.values()) {
			params.setOrderBy(orderBy);
			params.setOrderByAsc(true);
			RepositoryEntryAuthorViewResults resultsAsc = repositoryEntryAuthorViewQueries.searchViews(params, 0, 10);
			Assert.assertNotNull(resultsAsc);
			Assert.assertNotNull(resultsAsc.getViews());
			params.setOrderByAsc(false);
			RepositoryEntryAuthorViewResults resultsDesc = repositoryEntryAuthorViewQueries.searchViews(params, 0, 10);
			Assert.assertNotNull(resultsDesc);
			Assert.assertNotNull(resultsDesc.getViews());
		}
	}
	
	private final boolean contains(RepositoryEntry re, RepositoryEntryAuthorViewResults results) {
		if(results == null || results.getViews() == null) return false;
		
		List<RepositoryEntryAuthorView> views = results.getViews();
		for(RepositoryEntryAuthorView view:views) {
			if(re.getKey().equals(view.getKey())) {
				return true;
			}
		}
		return false;
	}
	
	@Test
	public void searchViews_curriculumManagerRoleSpecificOrg() {
		// Arrange
		
		// org 1
		Organisation org_1 = organisationService.createOrganisation("Org 1", "org-1", 
				null, null, null, JunitTestHelper.getDefaultActor());
		Group g_1 = org_1.getGroup();
		RepositoryEntry re_1 = JunitTestHelper.createAndPersistRepositoryEntry(true);
		
		// org 1 : re 1
		re_1.setRuntimeType(RepositoryEntryRuntimeType.curricular);
		repositoryEntryRelationDao.createRelation(g_1, re_1, false);

		// org 2
		Organisation org_2 = organisationService.createOrganisation("Org 2", "org-2",
				null, null, null, JunitTestHelper.getDefaultActor());
		Group g_2 = org_2.getGroup();
		
		// org 2 : re 2
		RepositoryEntry re_2 = JunitTestHelper.createAndPersistRepositoryEntry(true);
		re_2.setRuntimeType(RepositoryEntryRuntimeType.curricular);
		repositoryEntryRelationDao.createRelation(g_2, re_2, false);
		
		// org 2 : re 3
		RepositoryEntry re_3 = JunitTestHelper.createAndPersistRepositoryEntry(true);
		re_3.setRuntimeType(RepositoryEntryRuntimeType.curricular);
		repositoryEntryRelationDao.createRelation(g_2, re_3, false);
		
		// i_1 is curriculum manager of org_1 and user of org_2
		Identity i_1 = JunitTestHelper.createAndPersistIdentityAsRndUser("id-");
		groupDao.addMembershipOneWay(g_1, i_1, OrganisationRoles.curriculummanager.name());
		groupDao.addMembershipOneWay(g_2, i_1, OrganisationRoles.user.name());
		
		// i_2 is curriculum manager of org_2
		Identity i_2 = JunitTestHelper.createAndPersistIdentityAsRndUser("id-");
		groupDao.addMembershipOneWay(g_2, i_2, OrganisationRoles.curriculummanager.name());

		dbInstance.commitAndCloseSession();

		// Curriculum specific parameters
		Organisation org_3 = organisationService.createOrganisation("Org 3", "org-3",
				null, null, null, JunitTestHelper.getDefaultActor());
		dbInstance.commitAndCloseSession();
		
		// User and curriculum manager of organisation 1
		Roles roles_1 = securityManager.getRoles(i_1);
		SearchAuthorRepositoryEntryViewParams params_1 = new SearchAuthorRepositoryEntryViewParams(i_1, roles_1);
		params_1.setAdditionalManagerRoles(List.of(OrganisationRoles.curriculummanager));
		params_1.setAdditionalOrganisationsAccess(List.of(org_3));
		RepositoryEntryAuthorViewResults results_1 = repositoryEntryAuthorViewQueries.searchViews(params_1, 0, 10);

		// Assert
		Assert.assertTrue(contains(re_1, results_1));
		Assert.assertFalse(contains(re_2, results_1));
		Assert.assertFalse(contains(re_3, results_1));
		
		// Curriculum manager of organisation 2
		Roles roles_2 = securityManager.getRoles(i_2);
		SearchAuthorRepositoryEntryViewParams params_2 = new SearchAuthorRepositoryEntryViewParams(i_2, roles_2);
		params_2.setAdditionalManagerRoles(List.of(OrganisationRoles.curriculummanager));
		params_2.setAdditionalOrganisationsAccess(List.of(org_3));
		RepositoryEntryAuthorViewResults results_2 = repositoryEntryAuthorViewQueries.searchViews(params_2, 0, 10);
		
		Assert.assertFalse(contains(re_1, results_2));
		Assert.assertTrue(contains(re_2, results_2));
		Assert.assertTrue(contains(re_3, results_2));
	}
	
	@Test
	public void searchViews_additionalOrganisationsAccess() {
		// Org. 1
		Organisation org1 = organisationService.createOrganisation("Org author 10", "org-author-10", 
				null, null, null, JunitTestHelper.getDefaultActor());
		// Org. 1.1
		Organisation org11 = organisationService.createOrganisation("Org author 10.1", "org-101",
				null, org1, null, JunitTestHelper.getDefaultActor());
		// Org. 2
		Organisation org2 = organisationService.createOrganisation("Org author 20", "org-author-20", 
				null, null, null, JunitTestHelper.getDefaultActor());

		RepositoryEntry re = JunitTestHelper.createAndPersistRepositoryEntry(true);
		repositoryEntryRelationDao.createRelation(org11.getGroup(), re, false);
		
		RepositoryEntry notRe = JunitTestHelper.createAndPersistRepositoryEntry(true);
		repositoryEntryRelationDao.createRelation(org2.getGroup(), notRe, false);

		Identity identity = JunitTestHelper.createAndPersistIdentityAsRndUser("id-author-");
		dbInstance.commitAndCloseSession();

		// User and curriculum manager of organisation
		Roles roles = securityManager.getRoles(identity);
		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(identity, roles);
		params.setAdditionalOrganisationsAccess(List.of(org1, org11));
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, 10);

		// Assert
		Assert.assertTrue(contains(re, results));
		Assert.assertFalse(contains(notRe, results));
	}
	
	@Test
	public void searchViews_sharedOrganisations() {
		Organisation org1 = organisationService.createOrganisation("Org shared 1", "org-shared-1",
				null, null, null, JunitTestHelper.getDefaultActor());
		Organisation org2 = organisationService.createOrganisation("Org shared 2", "org-shared-2",
				null, null, null, JunitTestHelper.getDefaultActor());
		Identity identity = JunitTestHelper.createAndPersistIdentityAsRndUser("id-shared-");
		
		RepositoryEntry reShared = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reShared = repositoryManager.setAccess(reShared, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, true, false, false, List.of(org1));
		RepositoryEntry reNotReferenceable = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reNotReferenceable = repositoryManager.setAccess(reNotReferenceable, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				true, false, false, false, List.of(org1));
		RepositoryEntry reOtherOrganisation = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reOtherOrganisation = repositoryManager.setAccess(reOtherOrganisation, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, true, false, false, List.of(org2));
		RepositoryEntry reOwned = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reOwned = repositoryManager.setAccess(reOwned, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, true, false, false, List.of(org1));
		repositoryEntryRelationDao.addRole(identity, reOwned, GroupRoles.owner.name());
		RepositoryEntry rePreparation = JunitTestHelper.createAndPersistRepositoryEntry(true);
		rePreparation = repositoryManager.setStatus(rePreparation, RepositoryEntryStatusEnum.preparation);
		rePreparation = repositoryManager.setAccess(rePreparation, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, true, false, false, List.of(org1));
		dbInstance.commitAndCloseSession();
		
		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(identity, securityManager.getRoles(identity));
		params.setShared(true);
		params.setCanReference(true);
		params.setSharedOrganisations(List.of(org1));
		params.setStatus(new RepositoryEntryStatusEnum[] { RepositoryEntryStatusEnum.published });
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);
		
		assertThat(contains(reShared, results)).isTrue();
		assertThat(contains(reNotReferenceable, results)).isFalse();
		assertThat(contains(reOtherOrganisation, results)).isFalse();
		assertThat(contains(reOwned, results)).isFalse();
		assertThat(contains(rePreparation, results)).isFalse();
	}

	/**
	 * Neither the owned nor the shared filter is set, as in the generic search
	 * tab of a repository entry selection dialog (e.g. the "Add form" dialog
	 * of the booking order forms). Entries shared through an organisation must
	 * be found as well, see OO-9724.
	 */
	@Test
	public void searchViews_sharedOrganisations_genericSearch() {
		Organisation org1 = organisationService.createOrganisation("Org shared search 1", "org-shared-search-1",
				null, null, null, JunitTestHelper.getDefaultActor());
		Organisation org2 = organisationService.createOrganisation("Org shared search 2", "org-shared-search-2",
				null, null, null, JunitTestHelper.getDefaultActor());
		Identity identity = JunitTestHelper.createAndPersistIdentityAsRndUser("id-shared-search-");

		RepositoryEntry reShared = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reShared = repositoryManager.setAccess(reShared, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, true, false, false, List.of(org1));
		RepositoryEntry reNotReferenceable = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reNotReferenceable = repositoryManager.setAccess(reNotReferenceable, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				true, false, false, false, List.of(org1));
		RepositoryEntry reOtherOrganisation = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reOtherOrganisation = repositoryManager.setAccess(reOtherOrganisation, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, true, false, false, List.of(org2));
		dbInstance.commitAndCloseSession();

		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(identity, securityManager.getRoles(identity));
		params.setCanReference(true);
		params.setSharedOrganisations(List.of(org1));
		params.setStatus(new RepositoryEntryStatusEnum[] { RepositoryEntryStatusEnum.published });
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);

		assertThat(contains(reShared, results)).isTrue();
		assertThat(contains(reNotReferenceable, results)).isFalse();
		assertThat(contains(reOtherOrganisation, results)).isFalse();
	}

	/**
	 * Neither shared, canCopy nor canReference is set. The shared organisations
	 * key is not used in the query in that case, and must not be bound as a
	 * named parameter either, else Hibernate throws an IllegalArgumentException.
	 */
	@Test
	public void searchViews_sharedOrganisations_withoutSharedFlags() {
		Organisation org1 = organisationService.createOrganisation("Org shared flags 1", "org-shared-flags-1",
				null, null, null, JunitTestHelper.getDefaultActor());
		Identity identity = JunitTestHelper.createAndPersistIdentityAsRndUser("id-shared-flags-");

		RepositoryEntry reOwned = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reOwned = repositoryManager.setAccess(reOwned, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, true, false, false, List.of(org1));
		repositoryEntryRelationDao.addRole(identity, reOwned, GroupRoles.owner.name());
		dbInstance.commitAndCloseSession();

		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(identity, securityManager.getRoles(identity));
		params.setSharedOrganisations(List.of(org1));
		params.setStatus(new RepositoryEntryStatusEnum[] { RepositoryEntryStatusEnum.published });
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);

		assertThat(contains(reOwned, results)).isTrue();
	}

	/**
	 * Owned tab (isOwned=true, isShared=false), with canReference also set on
	 * the params (as reused e.g. by AuthorListController). The shared
	 * organisations clause is not part of the owned-only branch, so the named
	 * parameter must not be bound either, else Hibernate throws an
	 * IllegalArgumentException.
	 */
	@Test
	public void searchViews_sharedOrganisations_ownedOnlyWithCanReference() {
		Organisation org1 = organisationService.createOrganisation("Org shared flags 2", "org-shared-flags-2",
				null, null, null, JunitTestHelper.getDefaultActor());
		Identity identity = JunitTestHelper.createAndPersistIdentityAsRndUser("id-shared-flags-owned-");

		RepositoryEntry reOwned = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reOwned = repositoryManager.setAccess(reOwned, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, true, false, false, List.of(org1));
		repositoryEntryRelationDao.addRole(identity, reOwned, GroupRoles.owner.name());
		dbInstance.commitAndCloseSession();

		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(identity, securityManager.getRoles(identity));
		params.setOwned(true);
		params.setShared(false);
		params.setCanReference(true);
		params.setSharedOrganisations(List.of(org1));
		params.setStatus(new RepositoryEntryStatusEnum[] { RepositoryEntryStatusEnum.published });
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);

		assertThat(contains(reOwned, results)).isTrue();
	}

	/**
	 * The generic search (neither owned nor shared) must respect an explicit
	 * status filter for entries shared through an organisation, exactly as the
	 * "Shared with me" tab does.
	 */
	@Test
	public void searchViews_sharedOrganisations_genericSearch_statusRespected() {
		Organisation org1 = organisationService.createOrganisation("Org shared status 1", "org-shared-status-1",
				null, null, null, JunitTestHelper.getDefaultActor());
		Identity identity = JunitTestHelper.createAndPersistIdentityAsRndUser("id-shared-status-");

		RepositoryEntry rePublished = JunitTestHelper.createAndPersistRepositoryEntry(true);
		rePublished = repositoryManager.setAccess(rePublished, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, true, false, false, List.of(org1));
		RepositoryEntry reReview = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reReview = repositoryManager.setStatus(reReview, RepositoryEntryStatusEnum.review);
		reReview = repositoryManager.setAccess(reReview, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, true, false, false, List.of(org1));
		dbInstance.commitAndCloseSession();

		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(identity, securityManager.getRoles(identity));
		params.setCanReference(true);
		params.setSharedOrganisations(List.of(org1));
		params.setStatus(new RepositoryEntryStatusEnum[] { RepositoryEntryStatusEnum.published });
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);

		assertThat(contains(rePublished, results)).isTrue();
		assertThat(contains(reReview, results)).isFalse();
	}

	/**
	 * Without an explicit status filter, the generic search must default to
	 * published entries only for the organisation-shared clause, exactly as
	 * the "Shared with me" tab (which always filters explicitly by
	 * RepositoryEntryStatusEnum.published).
	 */
	@Test
	public void searchViews_sharedOrganisations_genericSearch_defaultStatusIsPublishedOnly() {
		Organisation org1 = organisationService.createOrganisation("Org shared status 2", "org-shared-status-2",
				null, null, null, JunitTestHelper.getDefaultActor());
		Identity identity = JunitTestHelper.createAndPersistIdentityAsRndUser("id-shared-status-default-");

		RepositoryEntry rePublished = JunitTestHelper.createAndPersistRepositoryEntry(true);
		rePublished = repositoryManager.setAccess(rePublished, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, true, false, false, List.of(org1));
		RepositoryEntry reReview = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reReview = repositoryManager.setStatus(reReview, RepositoryEntryStatusEnum.review);
		reReview = repositoryManager.setAccess(reReview, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, true, false, false, List.of(org1));
		dbInstance.commitAndCloseSession();

		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(identity, securityManager.getRoles(identity));
		params.setCanReference(true);
		params.setSharedOrganisations(List.of(org1));
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);

		assertThat(contains(rePublished, results)).isTrue();
		assertThat(contains(reReview, results)).isFalse();
	}

	/**
	 * An entry shared through an organisation is only visible while published,
	 * even if an explicit status filter asks for another status. An entry
	 * that is in the result list for another reason (here: owned) is not
	 * restricted to published by this rule and follows the explicit filter.
	 */
	@Test
	public void searchViews_sharedOrganisations_genericSearch_statusFilterDoesNotOverridePublishedOnly() {
		Organisation org1 = organisationService.createOrganisation("Org shared status 3", "org-shared-status-3",
				null, null, null, JunitTestHelper.getDefaultActor());
		Identity identity = JunitTestHelper.createAndPersistIdentityAsRndUser("id-shared-status-override-");

		RepositoryEntry reOwnedReview = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reOwnedReview = repositoryManager.setStatus(reOwnedReview, RepositoryEntryStatusEnum.review);
		repositoryEntryRelationDao.addRole(identity, reOwnedReview, GroupRoles.owner.name());
		RepositoryEntry reSharedReview = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reSharedReview = repositoryManager.setStatus(reSharedReview, RepositoryEntryStatusEnum.review);
		reSharedReview = repositoryManager.setAccess(reSharedReview, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, true, false, false, List.of(org1));
		dbInstance.commitAndCloseSession();

		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(identity, securityManager.getRoles(identity));
		params.setCanReference(true);
		params.setSharedOrganisations(List.of(org1));
		params.setStatus(new RepositoryEntryStatusEnum[] { RepositoryEntryStatusEnum.review });
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);

		assertThat(contains(reOwnedReview, results)).isTrue();
		assertThat(contains(reSharedReview, results)).isFalse();
	}

	/**
	 * An org-shared entry (always published) must not appear when the status
	 * filter excludes published, even though it excludes preparation too.
	 */
	@Test
	public void searchViews_sharedOrganisations_genericSearch_statusFilterExcludesPublished() {
		Organisation org1 = organisationService.createOrganisation("Org shared status 4", "org-shared-status-4",
				null, null, null, JunitTestHelper.getDefaultActor());
		Identity identity = JunitTestHelper.createAndPersistIdentityAsRndUser("id-shared-status-excl-");

		RepositoryEntry reSharedPublished = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reSharedPublished = repositoryManager.setAccess(reSharedPublished, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, true, false, false, List.of(org1));
		dbInstance.commitAndCloseSession();

		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(identity, securityManager.getRoles(identity));
		params.setCanReference(true);
		params.setSharedOrganisations(List.of(org1));
		params.setStatus(new RepositoryEntryStatusEnum[] { RepositoryEntryStatusEnum.preparation });
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);

		assertThat(contains(reSharedPublished, results)).isFalse();
	}

	/**
	 * Verifies that the generic repository search can return organisation-shared
	 * entries in review status when the status restriction explicitly allows the
	 * review-to-published range.
	 *
	 * The test creates an organisation, a user, and two repository entries shared
	 * with that organisation: one in review status and one in published status.
	 * It then searches with can-reference enabled, the organisation as shared
	 * organisation, the review-to-published restriction enabled, and an explicit
	 * status filter limited to review. The expected result is that the reviewed
	 * shared entry is found, while the published shared entry is excluded by the
	 * explicit review-only status filter.
	 */
	@Test
	public void searchViews_sharedOrganisations_genericSearch_statusFilterReviewFoundWhenRestrictedToReviewToPublished() {
		Organisation org1 = organisationService.createOrganisation("Org shared status 5", "org-shared-status-5",
				null, null, null, JunitTestHelper.getDefaultActor());
		Identity identity = JunitTestHelper.createAndPersistIdentityAsRndUser("id-shared-status-review-");

		RepositoryEntry reSharedReview = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reSharedReview = repositoryManager.setStatus(reSharedReview, RepositoryEntryStatusEnum.review);
		reSharedReview = repositoryManager.setAccess(reSharedReview, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, true, false, false, List.of(org1));
		RepositoryEntry reSharedPublished = JunitTestHelper.createAndPersistRepositoryEntry(true);
		reSharedPublished = repositoryManager.setAccess(reSharedPublished, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, true, false, false, List.of(org1));
		dbInstance.commitAndCloseSession();

		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(identity, securityManager.getRoles(identity));
		params.setCanReference(true);
		params.setSharedOrganisations(List.of(org1));
		params.setRestrictStatusToReviewToPublished(true);
		params.setStatus(new RepositoryEntryStatusEnum[] { RepositoryEntryStatusEnum.review });
		RepositoryEntryAuthorViewResults results = repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);

		assertThat(contains(reSharedReview, results)).isTrue();
		assertThat(contains(reSharedPublished, results)).isFalse();
	}

	/**
	 * Verifies repository entry search visibility for a matrix of organization roles,
	 * inherited memberships, resource ownership, can-reference-state, and lifecycle.
	 *
	 * The test builds a three-level organization hierarchy and assigns authors,
	 * learning resource managers, and administrators at different levels. It then
	 * creates learning resources in preparation and published states, with both
	 * referenceable and non-referenceable configurations, and asserts which entries
	 * each identity can see, own, or access through additional visibility rules.
	 */
	@Test
	public void searchViews_testSettingMatrix() {
		Identity doer = JunitTestHelper.getDefaultActor();

		// 3-level org hierarchy: org1 -> org11 -> org111
		Organisation org1 = organisationService.createOrganisation("TestSetting Org1", "ts-org1",
				null, null, null, doer);
		Organisation org11 = organisationService.createOrganisation("TestSetting Org1.1", "ts-org11",
				null, org1, null, doer);
		Organisation org111 = organisationService.createOrganisation("TestSetting Org1.1.1", "ts-org111",
				null, org11, null, doer);

		// 11 identities, roles as in the "User" sheet (direct/root grants cascade down the org tree)
		Identity author1 = JunitTestHelper.createAndPersistIdentityAsRndUser("ts-author1-");
		Identity author2 = JunitTestHelper.createAndPersistIdentityAsRndUser("ts-author2-");
		Identity author3 = JunitTestHelper.createAndPersistIdentityAsRndUser("ts-author3-");
		Identity lrm1 = JunitTestHelper.createAndPersistIdentityAsRndUser("ts-lrm1-");
		Identity lrm2 = JunitTestHelper.createAndPersistIdentityAsRndUser("ts-lrm2-");
		Identity lrm3 = JunitTestHelper.createAndPersistIdentityAsRndUser("ts-lrm3-");
		Identity lrm4 = JunitTestHelper.createAndPersistIdentityAsRndUser("ts-lrm4-");
		Identity admin1 = JunitTestHelper.createAndPersistIdentityAsRndUser("ts-admin1-");
		Identity admin2 = JunitTestHelper.createAndPersistIdentityAsRndUser("ts-admin2-");
		Identity admin3 = JunitTestHelper.createAndPersistIdentityAsRndUser("ts-admin3-");
		Identity admin4 = JunitTestHelper.createAndPersistIdentityAsRndUser("ts-admin4-");

		organisationService.addMember(org1, author1, OrganisationRoles.author, GroupMembershipInheritance.root, doer);
		organisationService.addMember(org11, author2, OrganisationRoles.author, GroupMembershipInheritance.root, doer);
		organisationService.addMember(org111, author3, OrganisationRoles.author, GroupMembershipInheritance.root, doer);

		organisationService.addMember(org1, lrm1, OrganisationRoles.learnresourcemanager, GroupMembershipInheritance.root, doer);
		organisationService.addMember(org1, lrm2, OrganisationRoles.learnresourcemanager, GroupMembershipInheritance.root, doer);
		organisationService.addMember(org11, lrm2, OrganisationRoles.author, GroupMembershipInheritance.root, doer);
		organisationService.addMember(org11, lrm3, OrganisationRoles.learnresourcemanager, GroupMembershipInheritance.root, doer);
		organisationService.addMember(org111, lrm4, OrganisationRoles.learnresourcemanager, GroupMembershipInheritance.root, doer);

		organisationService.addMember(org1, admin1, OrganisationRoles.administrator, GroupMembershipInheritance.root, doer);
		organisationService.addMember(org11, admin2, OrganisationRoles.administrator, GroupMembershipInheritance.root, doer);
		organisationService.addMember(org111, admin3, OrganisationRoles.administrator, GroupMembershipInheritance.root, doer);
		organisationService.addMember(org1, admin4, OrganisationRoles.author, GroupMembershipInheritance.root, doer);
		organisationService.addMember(org111, admin4, OrganisationRoles.administrator, GroupMembershipInheritance.root, doer);

		// 6 learning resources: LR1-3 -> org1 (owner author1), LR4-6 -> org11 (owner author2); within
		// each triplet: not-referenceable+preparation, referenceable+preparation, referenceable+published
		RepositoryEntry lr1 = createTestSettingLr(author1, org1, false, RepositoryEntryStatusEnum.preparation);
		RepositoryEntry lr2 = createTestSettingLr(author1, org1, true, RepositoryEntryStatusEnum.preparation);
		RepositoryEntry lr3 = createTestSettingLr(author1, org1, true, RepositoryEntryStatusEnum.published);
		RepositoryEntry lr4 = createTestSettingLr(author2, org11, false, RepositoryEntryStatusEnum.preparation);
		RepositoryEntry lr5 = createTestSettingLr(author2, org11, true, RepositoryEntryStatusEnum.preparation);
		RepositoryEntry lr6 = createTestSettingLr(author2, org11, true, RepositoryEntryStatusEnum.published);

		// 3 courses: the course that would host the resource picker
		// in the real IQConfigurationController/RepositoryEntrySelectionController flow - each
		// administratively tagged to one org level and owned by the matching author
		RepositoryEntry co1 = createTestSettingLr(author1, org1, false, RepositoryEntryStatusEnum.preparation);
		RepositoryEntry co2 = createTestSettingLr(author2, org11, false, RepositoryEntryStatusEnum.preparation);
		RepositoryEntry co3 = createTestSettingLr(author3, org111, false, RepositoryEntryStatusEnum.preparation);

		dbInstance.commitAndCloseSession();

		List<RepositoryEntry> allSix = List.of(lr1, lr2, lr3, lr4, lr5, lr6);

		// Expected per the "Testcase" sheet
		assertTestSettingVisibility(author1, allSix, List.of(lr1, lr2, lr3, lr6), List.of(lr1, lr2, lr3), List.of(lr6));
		assertTestSettingVisibility(author2, allSix, List.of(lr4, lr5, lr6), List.of(lr4, lr5, lr6), List.of());
		assertTestSettingVisibility(author3, allSix, List.of(), List.of(), List.of());
		assertTestSettingVisibility(lrm1, allSix, List.of(lr1, lr2, lr3, lr4, lr5, lr6), List.of(), List.of());
		assertTestSettingVisibility(lrm2, allSix, List.of(lr1, lr2, lr3, lr4, lr5, lr6), List.of(), List.of(lr6));
		assertTestSettingVisibility(lrm3, allSix, List.of(lr4, lr5, lr6), List.of(), List.of());
		assertTestSettingVisibility(lrm4, allSix, List.of(), List.of(), List.of());
		assertTestSettingVisibility(admin1, allSix, List.of(lr1, lr2, lr3, lr4, lr5, lr6), List.of(), List.of());
		assertTestSettingVisibility(admin2, allSix, List.of(lr4, lr5, lr6), List.of(), List.of());
		assertTestSettingVisibility(admin3, allSix, List.of(), List.of(), List.of());
		assertTestSettingVisibility(admin4, allSix, List.of(lr3, lr6), List.of(), List.of(lr3, lr6));

		// Course independence
		RepositoryEntryAuthorViewResults lrm1FromCo1Bugged = searchTestSettingTabFromCourse(lrm1, false, false, co1);
		assertThat(contains(lr1, lrm1FromCo1Bugged)).as("lrm1 All from CO1 (org1) - lr1").isTrue();
		assertThat(contains(lr4, lrm1FromCo1Bugged)).as("lrm1 All from CO1 (org1) - lr4 (would be wrongly hidden by the old course-org filter)").isFalse();

		RepositoryEntryAuthorViewResults lrm1FromCo2Bugged = searchTestSettingTabFromCourse(lrm1, false, false, co2);
		assertThat(contains(lr4, lrm1FromCo2Bugged)).as("lrm1 All from CO2 (org11) - lr4").isTrue();
		assertThat(contains(lr1, lrm1FromCo2Bugged)).as("lrm1 All from CO2 (org11) - lr1 (would be wrongly hidden by the old course-org filter)").isFalse();

		RepositoryEntryAuthorViewResults lrm1FromCo3Bugged = searchTestSettingTabFromCourse(lrm1, false, false, co3);
		for (RepositoryEntry lr : allSix) {
			assertThat(contains(lr, lrm1FromCo3Bugged))
					.as("lrm1 All from CO3 (org111) - " + lr.getDisplayname() + " (would be wrongly hidden, CO3's org tags none of the LRs)")
					.isFalse();
		}
	}

	private RepositoryEntry createTestSettingLr(Identity owner, Organisation administrativeAccessOrg,
			boolean canReference, RepositoryEntryStatusEnum status) {
		RepositoryEntry re = JunitTestHelper.createAndPersistRepositoryEntry(true);
		re = repositoryManager.setStatus(re, status);
		re = repositoryManager.setAccess(re, false, RepositoryEntryAllowToLeaveOptions.atAnyTime,
				false, canReference, false, false, List.of(administrativeAccessOrg));
		repositoryEntryRelationDao.addRole(owner, re, GroupRoles.owner.name());
		return re;
	}

	private void assertTestSettingVisibility(Identity identity, List<RepositoryEntry> allSix,
			List<RepositoryEntry> expectedAll, List<RepositoryEntry> expectedMy, List<RepositoryEntry> expectedShared) {
		RepositoryEntryAuthorViewResults all = searchTestSettingTab(identity, false, false);
		RepositoryEntryAuthorViewResults my = searchTestSettingTab(identity, true, false);
		RepositoryEntryAuthorViewResults shared = searchTestSettingTab(identity, false, true);

		for(RepositoryEntry lr:allSix) {
			assertThat(contains(lr, all))
					.as(identity.getKey() + " All " + lr.getDisplayname()).isEqualTo(expectedAll.contains(lr));
			assertThat(contains(lr, my))
					.as(identity.getKey() + " My " + lr.getDisplayname()).isEqualTo(expectedMy.contains(lr));
			assertThat(contains(lr, shared))
					.as(identity.getKey() + " Shared " + lr.getDisplayname()).isEqualTo(expectedShared.contains(lr));
		}
	}

	private RepositoryEntryAuthorViewResults searchTestSettingTab(Identity identity, boolean owned, boolean shared) {
		Roles roles = securityManager.getRoles(identity);
		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(identity, roles);
		params.setOwned(owned);
		params.setShared(shared);
		params.setCanReference(true);
		params.setExcludeDecommissionedStatus(true);
		params.setRestrictStatusToReviewToPublished(true);
		params.setSharedOrganisations(roles.getOrganisationsWithRole(OrganisationRoles.author));
		return repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);
	}

	private RepositoryEntryAuthorViewResults searchTestSettingTabFromCourse(Identity identity, boolean owned,
			boolean shared, RepositoryEntry hostingCourse) {
		Roles roles = securityManager.getRoles(identity);
		SearchAuthorRepositoryEntryViewParams params = new SearchAuthorRepositoryEntryViewParams(identity, roles);
		params.setOwned(owned);
		params.setShared(shared);
		params.setCanReference(true);
		params.setExcludeDecommissionedStatus(true);
		params.setRestrictStatusToReviewToPublished(true);
		params.setSharedOrganisations(roles.getOrganisationsWithRole(OrganisationRoles.author));
		List<Organisation> hostingCourseOrgs = repositoryService.getOrganisations(hostingCourse);
		params.setEntryOrganisations(hostingCourseOrgs.stream().map(OrganisationRef.class::cast).toList());
		return repositoryEntryAuthorViewQueries.searchViews(params, 0, -1);
	}
}
