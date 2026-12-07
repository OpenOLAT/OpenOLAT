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
package org.olat.core.commons.services.export.manager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.olat.test.JunitTestHelper.random;

import java.io.Serializable;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import org.junit.Assert;
import org.junit.Test;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.services.export.ArchiveType;
import org.olat.core.commons.services.export.ExportMetadata;
import org.olat.core.commons.services.export.model.SearchExportMetadataParameters;
import org.olat.core.commons.services.taskexecutor.TaskStatus;
import org.olat.core.commons.services.taskexecutor.manager.PersistentTaskDAO;
import org.olat.core.commons.services.taskexecutor.model.PersistentTask;
import org.olat.core.commons.services.vfs.VFSMetadata;
import org.olat.core.commons.services.vfs.manager.VFSMetadataDAO;
import org.olat.core.id.Identity;
import org.olat.core.util.DateUtils;
import org.olat.repository.RepositoryEntry;
import org.olat.resource.OLATResource;
import org.olat.test.JunitTestHelper;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 
 * Initial date: 21 févr. 2024<br>
 * @author srosse, stephane.rosse@frentix.com, http://www.frentix.com
 *
 */
public class ExportMetadataDAOTest extends OlatTestCase {
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private VFSMetadataDAO vfsMetadataDAO;
	@Autowired
	private ExportMetadataDAO exportMetadataDao;
	@Autowired
	private PersistentTaskDAO persistentTaskDao;
	
	@Test
	public void createMetadata() {
		String title = "Some meta export";
		ExportMetadata metadata = exportMetadataDao.createMetadata(title, null, null, null, null, null, false,
				null, null, null, null, null);
		dbInstance.commit();
		
		Assert.assertNotNull(metadata);
		Assert.assertNotNull(metadata.getKey());
		Assert.assertNotNull(metadata.getCreationDate());
		Assert.assertNotNull(metadata.getLastModified());
		Assert.assertEquals(title, metadata.getTitle());
	}
	
	@Test
	public void getMetadataByKey() {
		String title = "Some meta export";
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndUser("Metadata-owner");
		ExportMetadata metadata = exportMetadataDao.createMetadata(title, "My description", "https://www.frentix.com", "log.txt", ArchiveType.PARTIAL, null, false,
				null, null, null, id, null);
		dbInstance.commitAndCloseSession();
		
		ExportMetadata reloadedMetadata = exportMetadataDao.getMetadataByKey(metadata.getKey());
		
		Assert.assertNotNull(metadata);
		Assert.assertNotNull(metadata.getKey());
		Assert.assertNotNull(metadata.getCreationDate());
		Assert.assertNotNull(metadata.getLastModified());
		Assert.assertEquals(title, metadata.getTitle());
		Assert.assertEquals("My description", metadata.getDescription());
		Assert.assertEquals("log.txt", metadata.getFilename());
		Assert.assertEquals(ArchiveType.PARTIAL, metadata.getArchiveType());
		Assert.assertEquals(id, metadata.getCreator());
		Assert.assertEquals(metadata, reloadedMetadata);
	}
	
	@Test
	public void expiredExports() {
		Date now = new Date();
		String title = "Some expired export";
		
		Date expirationDate = DateUtils.addDays(now, -2);
		ExportMetadata metadata = exportMetadataDao.createMetadata(title, null, null, null, null, expirationDate, false,
				null, null, null, null, null);
		dbInstance.commit();
		
		List<ExportMetadata> expiredMetadata = exportMetadataDao.expiredExports(now);
		assertThat(expiredMetadata)
			.contains(metadata);
	}
	
	@Test
	public void metadataInUse() {
		// Create an export with a VFS metadata
		String rnd = random();
		ExportMetadata metadata = exportMetadataDao.createMetadata("Export rnd", null, null, null, ArchiveType.COMPLETE, null, true,
				null, null, "", null, null);
		VFSMetadata vfsMetadata = vfsMetadataDAO.createMetadata(random(), "relPath", "file.name", new Date(), 1000l, false, "file://" + rnd, "file", null);
		metadata.setMetadata(vfsMetadata);
		metadata = exportMetadataDao.updateMetadata(metadata);
		dbInstance.commit();
		Assert.assertNotNull(metadata.getMetadata());
		
		boolean inUse = exportMetadataDao.metadataInUse(vfsMetadata);
		Assert.assertTrue(inUse);
	}
	
	@Test
	public void searchMetadatasByResSubPath() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndUser("exporter-1");
		String title = "Some meta export";
		String resSubPath = UUID.randomUUID().toString();
		Date expirationDate = DateUtils.addDays(new Date(), 7);
		ExportMetadata metadata = exportMetadataDao.createMetadata(title, null, null, null, ArchiveType.COMPLETE, expirationDate, true, null, null, resSubPath, id, null);
		dbInstance.commit();
		
		SearchExportMetadataParameters params = new SearchExportMetadataParameters(null, resSubPath, List.of(ArchiveType.COMPLETE, ArchiveType.PARTIAL));
		List<ExportMetadata> metadataList = exportMetadataDao.searchMetadatas(params);
		assertThat(metadataList)
			.hasSize(1)
			.containsExactly(metadata);
	}
	
	@Test
	public void searchMetadatasAsAdministrator() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndUser("exporter-1");
		String title = "Some meta export";
		String resSubPath = UUID.randomUUID().toString();
		Date expirationDate = DateUtils.addDays(new Date(), 7);
		ExportMetadata metadata = exportMetadataDao.createMetadata(title, null, null, null, ArchiveType.COMPLETE, expirationDate, true, null, null, resSubPath, id, null);
		dbInstance.commit();
		
		SearchExportMetadataParameters params = new SearchExportMetadataParameters(null, null, List.of(ArchiveType.COMPLETE, ArchiveType.PARTIAL));
		params.setHasRepositoryEntryAdministrator(id);
		List<ExportMetadata> metadataList = exportMetadataDao.searchMetadatas(params);
		assertThat(metadataList)
			.hasSize(1)
			.containsExactly(metadata);
	}
	
	@Test
	public void searchMetadatasAsAuthor() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndUser("exporter-1");
		
		RepositoryEntry entry = JunitTestHelper.deployBasicCourse(id);
		OLATResource resource = entry.getOlatResource();
		String resSubPath = UUID.randomUUID().toString();
		Date expirationDate = DateUtils.addDays(new Date(), 7);
		
		ExportMetadata metadataOnlyAdmins = exportMetadataDao.createMetadata("Export only admins", null, null, null, ArchiveType.COMPLETE, expirationDate, true,
				entry, resource, resSubPath, id, null);
		ExportMetadata myMetadataForAll = exportMetadataDao.createMetadata("Export for all", null, null, null, ArchiveType.COMPLETE, expirationDate, false,
				entry, resource, resSubPath, id, null);
		ExportMetadata metadataNoEntry = exportMetadataDao.createMetadata("Export for all", null, null, null, ArchiveType.COMPLETE, expirationDate, false,
				null, null, resSubPath, id, null);
		dbInstance.commit();
		
		Assert.assertNotNull(metadataOnlyAdmins);
		Assert.assertNotNull(myMetadataForAll);
		Assert.assertNotNull(metadataNoEntry);
		
		SearchExportMetadataParameters params = new SearchExportMetadataParameters(null, null, List.of(ArchiveType.COMPLETE, ArchiveType.PARTIAL));
		params.setHasRepositoryEntryAuthor(id);
		List<ExportMetadata> metadataList = exportMetadataDao.searchMetadatas(params);
		assertThat(metadataList)
			.hasSize(1)
			.containsExactly(myMetadataForAll);
	}
	@Test
	public void countUnfinished() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndUser("exporter-rest-1");
		String prefix = "rest-" + random() + ":";
		PersistentTask newTask = persistentTaskDao.createTask("rest-1", new LittleTask());
		PersistentTask doneTask = persistentTaskDao.createTask("rest-2", new LittleTask());
		doneTask.setStatus(TaskStatus.failed);
		exportMetadataDao.createMetadata("Pending", null, null, null, ArchiveType.COURSEPLANNER, null, true,
				null, null, prefix + "tmpl", id, newTask);
		exportMetadataDao.createMetadata("Failed", null, null, null, ArchiveType.COURSEPLANNER, null, true,
				null, null, prefix + "tmpl", id, doneTask);
		exportMetadataDao.createMetadata("Done", null, null, null, ArchiveType.COURSEPLANNER, null, true,
				null, null, prefix + "tmpl", id, null);
		exportMetadataDao.createMetadata("Other prefix", null, null, null, ArchiveType.COURSEPLANNER, null, true,
				null, null, "curriculum", id, persistentTaskDao.createTask("rest-3", new LittleTask()));
		dbInstance.commitAndCloseSession();
		
		Assert.assertEquals(1l, exportMetadataDao.countUnfinished(id, prefix));
	}
	
	@Test
	public void searchByCreatorAndSubIdentPrefix() {
		Identity id = JunitTestHelper.createAndPersistIdentityAsRndUser("exporter-rest-4");
		Identity otherId = JunitTestHelper.createAndPersistIdentityAsRndUser("exporter-rest-5");
		String prefix = "rest-" + random() + ":";
		Date now = new Date();
		ExportMetadata export = exportMetadataDao.createMetadata("Rest", null, null, null, ArchiveType.COURSEPLANNER,
				DateUtils.addDays(now, 2), true, null, null, prefix + "tmpl", id, null);
		ExportMetadata expiredExport = exportMetadataDao.createMetadata("Expired", null, null, null, ArchiveType.COURSEPLANNER,
				DateUtils.addDays(now, -1), true, null, null, prefix + "tmpl", id, null);
		ExportMetadata otherExport = exportMetadataDao.createMetadata("Other", null, null, null, ArchiveType.COURSEPLANNER,
				DateUtils.addDays(now, 2), true, null, null, prefix + "tmpl", otherId, null);
		ExportMetadata uiExport = exportMetadataDao.createMetadata("UI", null, null, null, ArchiveType.COURSEPLANNER,
				DateUtils.addDays(now, 2), false, null, null, "curriculum", id, null);
		dbInstance.commitAndCloseSession();
		
		List<ExportMetadata> exports = exportMetadataDao.searchByCreatorAndSubIdentPrefix(id, prefix, now);
		assertThat(exports)
			.containsExactly(export)
			.doesNotContain(expiredExport, otherExport, uiExport);
		
		List<ExportMetadata> allExports = exportMetadataDao.searchByCreatorAndSubIdentPrefix(id, prefix, null);
		assertThat(allExports)
			.containsExactlyInAnyOrder(export, expiredExport);
	}
	
	public static class LittleTask implements Runnable, Serializable {
		private static final long serialVersionUID = 1L;

		@Override
		public void run() {
			//
		}
	}
}
