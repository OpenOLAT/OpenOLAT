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
package org.olat.core.commons.services.webdav;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

import jakarta.ws.rs.core.UriBuilder;

import org.apache.logging.log4j.Logger;
import org.junit.Assert;
import org.junit.Test;
import org.olat.basesecurity.GroupRoles;
import org.olat.core.commons.modules.bc.FolderConfig;
import org.olat.core.commons.persistence.DB;
import org.olat.core.helpers.Settings;
import org.olat.core.id.Identity;
import org.olat.core.logging.Tracing;
import org.olat.core.util.FileUtils;
import org.olat.core.util.httpclient.ConnectionUtilities;
import org.olat.core.util.vfs.VFSContainer;
import org.olat.core.util.vfs.VFSItem;
import org.olat.core.util.vfs.VFSLeaf;
import org.olat.core.util.vfs.VFSLockApplicationType;
import org.olat.core.util.vfs.VFSLockManager;
import org.olat.core.util.vfs.VFSManager;
import org.olat.core.util.vfs.lock.LockInfo;
import org.olat.core.util.vfs.lock.LockResult;
import org.olat.course.CourseFactory;
import org.olat.course.ICourse;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryStatusEnum;
import org.olat.repository.RepositoryService;
import org.olat.repository.manager.RepositoryEntryRelationDAO;
import org.olat.restapi.CoursePublishTest;
import org.olat.test.JunitTestHelper;
import org.olat.test.JunitTestHelper.IdentityWithLogin;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 
 * Test the commands against the WedDAV implementation of OpenOLAT
 * 
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 *
 */
public class WebDAVCommandsTest extends WebDAVTestCase {
	
	private static final Logger log = Tracing.createLoggerFor(WebDAVCommandsTest.class);
	
	/**
	 * The test server listens on localhost, the content domain is simulated
	 * with 127.0.0.1 which reaches the same server with an other host name.
	 */
	private static final String CONTENT_DOMAIN = "127.0.0.1";
	private static final String CONTENT_DOMAIN_FILENAME = "test_content_domain.txt";
	
	private Optional<String> originalContentDomain;
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private WebDAVModule webDAVModule;
	@Autowired
	private VFSLockManager lockManager;
	@Autowired
	private RepositoryService repositoryService;
	@Autowired
	private RepositoryEntryRelationDAO repositoryEntryRelationDao;
	
	/**
	 * Check the DAV, Ms-Author and Allow header
	 * @throws IOException
	 * @throws URISyntaxException
	 * @throws InterruptedException 
	 */
	@Test
	public void testOptions()
	throws IOException, URISyntaxException, InterruptedException {
		//create a user
		IdentityWithLogin user = createAndPersistRndUser("webdav-1-");
		
		//list root content of its webdav folder
		WebDAVConnection conn = new WebDAVConnection(user);
		
		URI baseUri = conn.getBaseURI().build();
		HttpRequest optionsRoot = conn.createOptions(baseUri);
		HttpResponse<InputStream> optionsResponse = conn.execute(optionsRoot);
		Assert.assertEquals(200, optionsResponse.statusCode());
		//check DAV header
		Optional<String> davHeader = optionsResponse.headers().firstValue("DAV");
		String davHeaderValue = davHeader.get();
		Assert.assertTrue(davHeaderValue.contains("1"));
		Assert.assertTrue(davHeaderValue.contains("2"));
		//check ms author
		Optional<String> msHeader = optionsResponse.headers().firstValue("MS-Author-Via");
		Assert.assertEquals("DAV", msHeader.get());
		//check methods
		Optional<String> allowHeader = optionsResponse.headers().firstValue("Allow");
		String allowValue = allowHeader.get();
		
		String[] allowedMethods = new String[] {
				"OPTIONS", "GET", "HEAD", "POST", "DELETE",
				"TRACE", "PROPPATCH", "COPY", "MOVE", "LOCK", "UNLOCK"
		};
		for(String allowedMethod:allowedMethods) {
			Assert.assertTrue(allowValue.contains(allowedMethod));
		}

		conn.close();
	}
	
	@Test
	public void testHead()
	throws IOException, URISyntaxException, InterruptedException {
		//create a user
		IdentityWithLogin user = createAndPersistRndUser("webdav-2-");

		WebDAVConnection conn = new WebDAVConnection(user);
		
		//create a file
		String publicPath = FolderConfig.getUserHome(user.getIdentity()) + "/public";
		VFSContainer vfsPublic = VFSManager.olatRootContainer(publicPath, null);
		createFile(vfsPublic, "test_head.txt");
		
		//head file
		URI publicUri = conn.getBaseURI().path("webdav").path("home").path("public").path("test_head.txt").build();
		HttpResponse<InputStream> response = conn.head(publicUri);
		Assert.assertEquals(200, response.statusCode());
		Optional<String> lengthHeader = response.headers().firstValue("Content-Length");
		Assert.assertTrue(lengthHeader.isPresent());
		Assert.assertEquals("10", lengthHeader.get());
		Optional<String> typeHeader = response.headers().firstValue("Content-Type");
		Assert.assertTrue(typeHeader.isPresent());
		Assert.assertEquals("text/plain", typeHeader.get());
		ConnectionUtilities.consume(response);
		
		conn.close();
	}
	
	@Test
	public void testPropFind()
	throws IOException, URISyntaxException, InterruptedException {
		//create a user
		IdentityWithLogin user = createAndPersistRndUser("webdav-2-");

		WebDAVConnection conn = new WebDAVConnection(user);
		
		//list root content of its webdav folder
		URI uri = conn.getBaseURI().build();
		String xml = conn.propfind(uri, 1);
		Assert.assertTrue(xml.indexOf("<D:multistatus") > 0);//Windows need the D namespace
		Assert.assertTrue(xml.indexOf("<D:href>/</D:href>") > 0);//check the root
		Assert.assertTrue(xml.indexOf("<D:href>/webdav/</D:href>") > 0);//check the webdav folder

		//check public folder
		URI publicUri = conn.getBaseURI().path("webdav").path("home").path("public").build();
		String publicXml = conn.propfind(publicUri, 1);
		Assert.assertTrue(publicXml.indexOf("<D:multistatus") > 0);//Windows need the D namespace
		Assert.assertTrue(publicXml.indexOf("<D:href>/webdav/home/public/</D:href>") > 0);//check the root

		conn.close();
	}
	
	@Test
	public void testMkcol_public()
	throws IOException, URISyntaxException, InterruptedException {
		//create a user
		IdentityWithLogin user = createAndPersistRndAuthor("webdav-2a-");

		//create a file
		String publicPath = FolderConfig.getUserHome(user.getIdentity()) + "/public";
		VFSContainer vfsPublic = VFSManager.olatRootContainer(publicPath, null);
		Assert.assertTrue(vfsPublic.exists());

		
		WebDAVConnection conn = new WebDAVConnection(user);

		//author check course folder
		URI publicUri = conn.getBaseURI().path("webdav").path("home").path("public").build();
		String publicXml = conn.propfind(publicUri, 2);
		Assert.assertTrue(publicXml.indexOf("<D:href>/webdav/home/public/</D:href>") > 0);

		//make a folder
		URI newUri = UriBuilder.fromUri(publicUri).path("newFolder").build();
		int returnMkcol = conn.mkcol(newUri);
		Assert.assertEquals(201, returnMkcol);
		
		//check if folder exists
		VFSItem newItem = vfsPublic.resolve("newFolder");
		Assert.assertNotNull(newItem);
		Assert.assertTrue(newItem instanceof VFSContainer);
		Assert.assertTrue(newItem.exists());
	
		conn.close();
	}
	
	@Test
	public void testMove_public()
	throws IOException, URISyntaxException, InterruptedException {
		//create a user
		IdentityWithLogin user = createAndPersistRndAuthor("webdav-2b-");

		//create a file
		String publicPath = FolderConfig.getUserHome(user.getIdentity()) + "/public";
		VFSContainer vfsPublic = VFSManager.olatRootContainer(publicPath, null);
		createFile(vfsPublic, "test.txt");
		VFSContainer subPublic = vfsPublic.createChildContainer("moveto");

		WebDAVConnection conn = new WebDAVConnection(user);

		//author check course folder
		URI publicUri = conn.getBaseURI().path("webdav").path("home").path("public").build();
		URI fileUri = UriBuilder.fromUri(publicUri).path("test.txt").build();
		String destination = UriBuilder.fromUri(publicUri).path("moveto").path("test.txt").build().toString();
		int returnMove = conn.move(fileUri, destination);
		Assert.assertEquals(201, returnMove);

		//check move
		VFSItem movedItem = subPublic.resolve("test.txt");
		Assert.assertNotNull(movedItem);
		Assert.assertTrue(movedItem instanceof VFSLeaf);
		Assert.assertTrue(movedItem.exists());

		VFSItem sourceItem = vfsPublic.resolve("test.txt");
		Assert.assertNull(sourceItem);
	
		conn.close();
	}
	
	@Test
	public void testCopy_public()
	throws IOException, URISyntaxException, InterruptedException {
		//create a user
		IdentityWithLogin user = createAndPersistRndAuthor("webdav-2b-");

		//create a file
		String publicPath = FolderConfig.getUserHome(user.getIdentity()) + "/public";
		VFSContainer vfsPublic = VFSManager.olatRootContainer(publicPath, null);
		createFile(vfsPublic, "test.txt");
		VFSContainer subPublic = vfsPublic.createChildContainer("copyto");

		WebDAVConnection conn = new WebDAVConnection(user);

		//author check course folder
		URI publicUri = conn.getBaseURI().path("webdav").path("home").path("public").build();
		URI fileUri = UriBuilder.fromUri(publicUri).path("test.txt").build();
		String destination = UriBuilder.fromUri(publicUri).path("copyto").path("copy.txt").build().toString();
		int returnMove = conn.copy(fileUri, destination);
		Assert.assertEquals(201, returnMove);

		//check move
		VFSItem movedItem = subPublic.resolve("copy.txt");
		Assert.assertNotNull(movedItem);
		Assert.assertTrue(movedItem instanceof VFSLeaf);
		Assert.assertTrue(movedItem.exists());

		VFSItem sourceItem = vfsPublic.resolve("test.txt");
		Assert.assertNotNull(sourceItem);
		Assert.assertTrue(sourceItem instanceof VFSLeaf);
		Assert.assertTrue(sourceItem.exists());
	
		conn.close();
	}
	
	@Test
	public void testPut_course()
	throws IOException, URISyntaxException, InterruptedException {
		//create a user
		IdentityWithLogin author = createAndPersistRndAuthor("webdav-3-");
		deployTestCourse(author.getIdentity(), null);

		WebDAVConnection conn = new WebDAVConnection(author);

		//author check course folder
		URI courseUri = conn.getBaseURI().path("webdav").path("coursefolders").build();
		String publicXml = conn.propfind(courseUri, 2);
		Assert.assertTrue(publicXml.indexOf("<D:href>/webdav/coursefolders/_other/Kurs/_courseelementdata/</D:href>") > 0);

		//PUT in the folder
		URI putUri = UriBuilder.fromUri(courseUri).path("_other").path("Kurs").path("test.txt").build();
		byte[] data = getTextAsBinary();
		HttpRequest put = conn.createPut(putUri, BodyPublishers.ofByteArray(data));
		HttpResponse<InputStream> putResponse = conn.execute(put);
		Assert.assertEquals(201, putResponse.statusCode());
		ConnectionUtilities.consume(putResponse);
		
		//GET
		HttpRequest get = conn.createGet(putUri);
		HttpResponse<InputStream> getResponse = conn.execute(get);
		Assert.assertEquals(200, getResponse.statusCode());
		String text = ConnectionUtilities.toString(getResponse);
		Assert.assertEquals("Small text", text);
	
		conn.close();
	}
	
	/**
	 * PROPPATCH is essential for Windows, the content of the response
	 * is not important but it must not return an error.
	 * 
	 * @throws IOException
	 * @throws URISyntaxException
	 * @throws InterruptedException 
	 */
	@Test
	public void testPut_PropPatch_home()
	throws IOException, URISyntaxException, InterruptedException {
		//create a user
		IdentityWithLogin author = createAndPersistRndAuthor("webdav-3-");
		deployTestCourse(author.getIdentity(), null);

		WebDAVConnection conn = new WebDAVConnection(author);

		//author check course folder
		URI privateUri = conn.getBaseURI().path("webdav").path("home").path("private").build();
		conn.propfind(privateUri, 2);

		//PUT in the folder
		URI putUri = UriBuilder.fromUri(privateUri).path("test.txt").build();
		byte[] data = getTextAsBinary();
		HttpRequest put = conn.createPut(putUri, BodyPublishers.ofByteArray(data));
		HttpResponse<InputStream> putResponse = conn.execute(put);
		Assert.assertEquals(201, putResponse.statusCode());
		ConnectionUtilities.consume(putResponse);
		
		//PROPPATCH
		URI patchUri = UriBuilder.fromUri(privateUri).path("test.txt").build();
		
		
		StringBuilder sb = new StringBuilder();
		sb.append("<?xml version=\"1.0\" encoding=\"utf-8\" ?>")
		  .append("<D:propertyupdate xmlns:D=\"DAV:\"")
		  .append("  xmlns:Z=\"http://www.w3.com/standards/z39.50/\">")
		  .append("  <D:set>")
		  .append("      <D:prop>")
		  .append("           <Z:authors>")
		  .append("                <Z:Author>Jim Whitehead</Z:Author>")
		  .append("                <Z:Author>Roy Fielding</Z:Author>")
		  .append("           </Z:authors>")
		  .append("      </D:prop>")
		  .append("  </D:set>")
		  .append("  <D:remove>")
		  .append("      <D:prop><Z:Copyright-Owner/></D:prop>")
		  .append("   </D:remove>")
		  .append(" </D:propertyupdate>");
		
		HttpRequest patch = conn.createPropPatch(patchUri, BodyPublishers.ofString(sb.toString(), StandardCharsets.UTF_8));
		HttpResponse<InputStream> patchResponse = conn.execute(patch);
		Assert.assertEquals(207, patchResponse.statusCode());
		ConnectionUtilities.consume(patchResponse);
	
		conn.close();
	}
	
	/**
	 * In the this test, an author and its assistant try to concurrently
	 * lock a file.
	 * 
	 * @throws IOException
	 * @throws URISyntaxException
	 * @throws InterruptedException 
	 */
	@Test
	public void testLock()
	throws IOException, URISyntaxException, InterruptedException {
		//create a user
		IdentityWithLogin author = createAndPersistRndAuthor("webdav-4-");
		IdentityWithLogin assistant = createAndPersistRndAuthor("webdav-5-");
		deployTestCourse(author.getIdentity(), assistant.getIdentity());

		WebDAVConnection authorConn = new WebDAVConnection(author);
		
		WebDAVConnection assistantConn = new WebDAVConnection(assistant);
		
		//author check course folder
		URI courseUri = authorConn.getBaseURI().path("webdav").path("coursefolders").build();
		String publicXml = authorConn.propfind(courseUri, 2);
		Assert.assertTrue(publicXml.indexOf("<D:href>/webdav/coursefolders/_other/Kurs/_courseelementdata/</D:href>") > 0);

		//coauthor check course folder
		String assistantPublicXml = assistantConn.propfind(courseUri, 2);
		Assert.assertTrue(assistantPublicXml.indexOf("<D:href>/webdav/coursefolders/_other/Kurs/_courseelementdata/</D:href>") > 0);

		//PUT a file to lock
		URI putUri = UriBuilder.fromUri(courseUri).path("_other").path("Kurs").path("test.txt").build();
		byte[] data = getTextAsBinary();
		HttpRequest put = authorConn.createPut(putUri, BodyPublishers.ofByteArray(data));
		HttpResponse<InputStream> putResponse = authorConn.execute(put);
		Assert.assertEquals(201, putResponse.statusCode());
		ConnectionUtilities.consume(putResponse);

		//author lock the file in the course folder
		String authorLockToken = UUID.randomUUID().toString().replace("-", "").toLowerCase();
		String authorResponseLockToken = authorConn.lock(putUri, authorLockToken);
		Assert.assertNotNull(authorResponseLockToken);
		
		//coauthor try to lock the same file
		String coauthorLockToken = UUID.randomUUID().toString().replace("-", "").toLowerCase();
		int coauthorLock = assistantConn.lockTry(putUri, coauthorLockToken);
		Assert.assertEquals(423, coauthorLock);// it's lock
		
		//author unlock the file
		int unlockCode = authorConn.unlock(putUri, authorResponseLockToken);
		Assert.assertEquals(204, unlockCode);
		
		//coauthor try a second time to lock the file
		String coauthorLockToken_2 = UUID.randomUUID().toString().replace("-", "").toLowerCase();
		int coauthorLock_2 = assistantConn.lockTry(putUri, coauthorLockToken_2);
		Assert.assertEquals(200, coauthorLock_2);// it's lock
		
		authorConn.close();
		assistantConn.close();
	}
	
	/**
	 * 
	 * @throws IOException
	 * @throws URISyntaxException
	 * @throws InterruptedException 
	 */
	@Test
	public void testLock_propfind_lockedInOpenOLAT()
	throws IOException, URISyntaxException, InterruptedException {
		//create a user
		IdentityWithLogin author = createAndPersistRndAuthor("webdav-4-");
		Identity assistant = createAndPersistRndAuthor("webdav-5-").getIdentity();
		RepositoryEntry re = deployTestCourse(author.getIdentity(), assistant);
		ICourse course = CourseFactory.loadCourse(re.getOlatResource());
		Assert.assertNotNull(course);
		
		//the assistant lock the file as in OpenOLAT GUI
		VFSContainer folderContainer = course.getCourseFolderContainer();
		createFile(folderContainer, "tolock.txt");
		VFSItem itemToLock = folderContainer.resolve("tolock.txt");
		Assert.assertNotNull(itemToLock);
		LockResult locked = lockManager.lock(itemToLock, assistant, VFSLockApplicationType.vfs, null);
		Assert.assertTrue(locked.isAcquired());
		
		//author make a propfind in the locked resource
		WebDAVConnection conn = new WebDAVConnection(author);
		URI toLockUri = conn.getBaseURI().path("webdav").path("coursefolders").path("_other").path("Kurs").path("tolock.txt").build();
		String propfindXml = conn.propfind(toLockUri, 2);

		Assert.assertTrue(propfindXml.indexOf("<D:lockscope><D:exclusive/></D:lockscope>") > 0);//not really a test
		Assert.assertTrue(propfindXml.indexOf("/Identity/" + assistant.getKey() + "</D:owner>") > 0);
		Assert.assertTrue(propfindXml.indexOf("<D:locktoken><D:href>opaquelocktoken:") > 0);
		
		LockInfo lock = lockManager.getLock(itemToLock);
		Assert.assertNotNull(lock);
		Assert.assertNotNull(lock.getScope());
		Assert.assertNotNull(lock.getType());
		Assert.assertNotNull(lock.getOwner());
		Assert.assertTrue(lock.getOwner().length() > 0);
		Assert.assertTrue(lock.isVfsLock());
		Assert.assertFalse(lock.isWebDAVLock());
		Assert.assertEquals(assistant.getKey(), lock.getLockedBy());
		Assert.assertEquals(1, lock.getTokensSize());

		conn.close();
	}
	
	/**
	 * 
	 * @throws IOException
	 * @throws URISyntaxException
	 * @throws InterruptedException 
	 */
	@Test
	public void testLock_guilike_lockedWithWebdAV()
	throws IOException, URISyntaxException, InterruptedException {
		//create a user
		IdentityWithLogin user = createAndPersistRndAuthor("webdav-2c-");

		//create a file
		String publicPath = FolderConfig.getUserHome(user.getIdentity()) + "/public";
		VFSContainer vfsPublic = VFSManager.olatRootContainer(publicPath, null);
		VFSItem item = createFile(vfsPublic, "test.txt");
		
		//lock the item with WebDAV
		WebDAVConnection conn = new WebDAVConnection(user);

		//author check file 
		URI textUri = conn.getBaseURI().path("webdav").path("home").path("public").path("test.txt").build();
		String textPropfind = conn.propfind(textUri, 0);
		log.info(textPropfind);
		
		//author lock the file
		String lockToken = conn.lock(textUri, UUID.randomUUID().toString());
		Assert.assertNotNull(lockToken);

		//check vfs lock
		boolean lockedForMe = lockManager.isLockedForMe(item, user.getIdentity(), VFSLockApplicationType.vfs, null);
		Assert.assertTrue(lockedForMe);
		LockInfo lock = lockManager.getLock(item);
		Assert.assertNotNull(lock);
		Assert.assertNotNull(lock.getScope());
		Assert.assertNotNull(lock.getType());
		Assert.assertNotNull(lock.getOwner());
		Assert.assertTrue(lock.getOwner().length() > 0);
		Assert.assertFalse(lock.isVfsLock());
		Assert.assertTrue(lock.isWebDAVLock());
		Assert.assertEquals(user.getKey(), lock.getLockedBy());
		Assert.assertEquals(1, lock.getTokensSize());
		
		//try to unlock which should not be possible
		boolean unlocked = lockManager.unlock(item, VFSLockApplicationType.vfs);
		Assert.assertFalse(unlocked);
		//check that nothing changed
		LockInfo lockAfterUnlock = lockManager.getLock(item);
		Assert.assertNotNull(lockAfterUnlock);
		Assert.assertNotNull(lockAfterUnlock.getScope());
		Assert.assertNotNull(lockAfterUnlock.getType());
		Assert.assertNotNull(lockAfterUnlock.getOwner());
		Assert.assertTrue(lockAfterUnlock.getOwner().length() > 0);
		Assert.assertFalse(lockAfterUnlock.isVfsLock());
		Assert.assertTrue(lockAfterUnlock.isWebDAVLock());
		Assert.assertEquals(user.getKey(), lockAfterUnlock.getLockedBy());
		Assert.assertEquals(1, lock.getTokensSize());
		
		conn.close();
	}
	
	@Test
	public void testLock_public_samePathLock()
	throws IOException, URISyntaxException, InterruptedException {
		//create a user
		IdentityWithLogin user1 = createAndPersistRndUser("webdav-2d");
		IdentityWithLogin user2 = createAndPersistRndUser("webdav-2e");

		//create a file
		String publicPath1 = FolderConfig.getUserHome(user1.getIdentity()) + "/public";
		VFSContainer vfsPublic1 = VFSManager.olatRootContainer(publicPath1, null);
		VFSItem item1 = createFile(vfsPublic1, "test.txt");
		Assert.assertNotNull(item1);
		
		String publicPath2 = FolderConfig.getUserHome(user2.getIdentity()) + "/public";
		VFSContainer vfsPublic2 = VFSManager.olatRootContainer(publicPath2, null);
		VFSItem item2 = createFile(vfsPublic2, "test.txt");
		Assert.assertNotNull(item2);
		
		//lock the item with WebDAV
		WebDAVConnection conn1 = new WebDAVConnection(user1);

		//user 1 lock the file
		URI textUri = conn1.getBaseURI().path("webdav").path("home").path("public").path("test.txt").build();
		String textPropfind1 = conn1.propfind(textUri, 0);
		Assert.assertNotNull(textPropfind1);
		
		// lock the path /webdav/home/public/test.txt
		String lockToken1 = conn1.lock(textUri, UUID.randomUUID().toString());
		Assert.assertNotNull(lockToken1);

		//user 2 lock its own file
		WebDAVConnection conn2 = new WebDAVConnection(user2);
		String textPropfind2 = conn2.propfind(textUri, 0);
		Assert.assertNotNull(textPropfind2);
		
		// lock the path /webdav/home/public/test.txt
		String lockToken2 = conn2.lock(textUri, UUID.randomUUID().toString());
		Assert.assertNotNull(lockToken2);
		
		//closes
		conn1.close();
		conn2.close();
	}
	
	@Test
	public void testDelete()
	throws IOException, URISyntaxException, InterruptedException {
		//create a user
		IdentityWithLogin user = createAndPersistRndUser("webdav-6");
		
		//create a file
		String publicPath = FolderConfig.getUserHome(user.getIdentity()) + "/public";
		VFSContainer vfsPublic = VFSManager.olatRootContainer(publicPath, null);
		createFile(vfsPublic, "testDelete.txt");
		
		//check
		VFSItem item = vfsPublic.resolve("testDelete.txt");
		Assert.assertTrue(item instanceof VFSLeaf);
		Assert.assertTrue(item.exists());
		Assert.assertTrue(((VFSLeaf)item).getSize() > 0);

		//delete the file
		WebDAVConnection conn = new WebDAVConnection(user);
	
		//check public folder
		URI checkUri = conn.getBaseURI().path("webdav").path("home").path("public").path("testDelete.txt").build();
		String publicXml = conn.propfind(checkUri, 1);
		Assert.assertTrue(publicXml.indexOf("<D:multistatus") > 0);//Windows need the D namespace
		Assert.assertTrue(publicXml.indexOf("<D:href>/webdav/home/public/testDelete.txt</D:href>") > 0);//check the root

		//delete the file
		HttpRequest delete = conn.createDelete(checkUri);
		HttpResponse<InputStream> deleteResponse = conn.execute(delete);
		Assert.assertEquals(204, deleteResponse.statusCode());
		ConnectionUtilities.consume(deleteResponse);
		
		//check if really deleted
		VFSItem reloadTestLeaf = vfsPublic.resolve("testDelete.txt");
		Assert.assertNull(reloadTestLeaf);

		conn.close();
	}
	
	@Test
	public void testDeleteUnlock()
	throws IOException, URISyntaxException, InterruptedException {
		//create a user
		IdentityWithLogin user = createAndPersistRndUser("webdav-12");
		
		//create a file
		String publicPath = FolderConfig.getUserHome(user.getIdentity()) + "/public";
		VFSContainer vfsPublic = VFSManager.olatRootContainer(publicPath, null);
		createFile(vfsPublic, "testDeleteUnlock.txt");
		
		//check
		VFSItem item = vfsPublic.resolve("testDeleteUnlock.txt");
		Assert.assertTrue(item instanceof VFSLeaf);
		Assert.assertTrue(((VFSLeaf)item).getSize() > 0);

		WebDAVConnection conn = new WebDAVConnection(user);

		//lock the file
		URI textUri = conn.getBaseURI().path("webdav").path("home").path("public").path("testDeleteUnlock.txt").build();
		String lockToken = conn.lock(textUri, UUID.randomUUID().toString());
		Assert.assertNotNull(lockToken);

		//delete the file
		HttpRequest delete = conn.createDelete(textUri, lockToken);
		HttpResponse<InputStream> deleteResponse = conn.execute(delete);

		Assert.assertEquals(204, deleteResponse.statusCode());
		ConnectionUtilities.consume(deleteResponse);
		
		//check if really deleted
		VFSItem reloadTestLeaf = vfsPublic.resolve("testDelete.txt");
		Assert.assertNull(reloadTestLeaf);
		
		boolean locked = lockManager.isLocked(item, VFSLockApplicationType.webdav, null);
		Assert.assertFalse(locked);

		conn.close();
	}
	
	@Test
	public void coursePermissions_participant()
	throws IOException, URISyntaxException, InterruptedException {
		webDAVModule.setEnableLearnersBookmarksCourse(true);
		webDAVModule.setEnableLearnersParticipatingCourses(true);
		
		IdentityWithLogin author = createAndPersistRndAuthor("auth-webdav");
		IdentityWithLogin participant = createAndPersistRndUser("participant-webdav");
		URL courseWithForumsUrl = WebDAVCommandsTest.class.getResource("webdav_course.zip");
		RepositoryEntry course = deployTestCourse(author.getIdentity(), null, "WebDAV course", courseWithForumsUrl);
		repositoryEntryRelationDao.addRole(participant.getIdentity(), course, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		WebDAVConnection conn = new WebDAVConnection(participant);

		URI courseUri = conn.getBaseURI().path("webdav").path("coursefolders").build();
		String publicXml = conn.propfind(courseUri, 2);
		//cannot access course storage
		Assert.assertFalse(publicXml.contains("<D:href>/webdav/coursefolders/_other/WebDAV%20course/Course%20storage/</D:href>"));
		//can access course elements
		Assert.assertTrue(publicXml.contains("<D:href>/webdav/coursefolders/_other/WebDAV%20course/_courseelementdata/</D:href>"));

		URI courseElementUri = conn.getBaseURI().path("webdav").path("coursefolders")
				.path("_other").path("WebDAV%20course").path("_courseelementdata").build();
		String publicElementXml = conn.propfind(courseElementUri, 2);
		Assert.assertTrue(publicElementXml.contains("<D:href>/webdav/coursefolders/_other/WebDAV%20course/_courseelementdata/Folder%20for%20all/</D:href>"));
		Assert.assertFalse(publicElementXml.contains("<D:href>/webdav/coursefolders/_other/WebDAV%20course/_courseelementdata/Student%20read-only/Readonly%20students/</D:href>"));
		Assert.assertFalse(publicElementXml.contains("<D:href>/webdav/coursefolders/_other/WebDAV%20course/_courseelementdata/Not%20for%20students/Not%20for%20students/</D:href>"));

		conn.close();
		
		webDAVModule.setEnableLearnersBookmarksCourse(false);
		webDAVModule.setEnableLearnersParticipatingCourses(false);
		waitMessageAreConsumed();
	}
	
	@Test
	public void coursePermissions_owner()
	throws IOException, URISyntaxException, InterruptedException {
		webDAVModule.setEnableLearnersBookmarksCourse(true);
		webDAVModule.setEnableLearnersParticipatingCourses(true);
		
		IdentityWithLogin author = createAndPersistRndAuthor("auth-webdav");
		URL courseWithForumsUrl = WebDAVCommandsTest.class.getResource("webdav_course.zip");
		deployTestCourse(author.getIdentity(), null, "WebDAV course", courseWithForumsUrl);
		dbInstance.commitAndCloseSession();
		
		WebDAVConnection conn = new WebDAVConnection(author);

		URI courseUri = conn.getBaseURI().path("webdav").path("coursefolders").build();
		String publicXml = conn.propfind(courseUri, 2);
		//cane access course storage
		Assert.assertTrue(publicXml.contains("<D:href>/webdav/coursefolders/_other/WebDAV%20course/Course%20storage/</D:href>"));
		//can access course elements
		Assert.assertTrue(publicXml.contains("<D:href>/webdav/coursefolders/_other/WebDAV%20course/_courseelementdata/</D:href>"));

		URI courseElementUri = conn.getBaseURI().path("webdav").path("coursefolders")
				.path("_other").path("WebDAV%20course").path("_courseelementdata").build();
		String publicElementXml = conn.propfind(courseElementUri, 2);
		//can access all 3 course nodes
		Assert.assertTrue(publicElementXml.contains("<D:href>/webdav/coursefolders/_other/WebDAV%20course/_courseelementdata/Folder%20for%20all/</D:href>"));
		Assert.assertTrue(publicElementXml.contains("<D:href>/webdav/coursefolders/_other/WebDAV%20course/_courseelementdata/Student%20read-only/Readonly%20students/</D:href>"));
		Assert.assertTrue(publicElementXml.contains("<D:href>/webdav/coursefolders/_other/WebDAV%20course/_courseelementdata/Not%20for%20students/Not%20for%20students/</D:href>"));

		conn.close();
		
		webDAVModule.setEnableLearnersBookmarksCourse(false);
		webDAVModule.setEnableLearnersParticipatingCourses(false);
		waitMessageAreConsumed();
	}
	
	/**
	 * Check that different methods doesn't create directory
	 * 
	 * @throws IOException
	 * @throws URISyntaxException
	 * @throws InterruptedException 
	 */
	@Test
	public void coursePermission_participantDirectory()
	throws IOException, URISyntaxException, InterruptedException {
		webDAVModule.setEnableLearnersBookmarksCourse(true);
		webDAVModule.setEnableLearnersParticipatingCourses(true);
		
		//create a user
		Identity auth = createAndPersistRndAuthor("webdav-4-").getIdentity();
		IdentityWithLogin participant = createAndPersistRndUser("webdav-5");
		RepositoryEntry courseEntry = deployMkdirsCourse(auth);
		repositoryEntryRelationDao.addRole(participant.getIdentity(), courseEntry, GroupRoles.participant.name());
		dbInstance.commitAndCloseSession();
		
		//put a reference file there
		ICourse course = CourseFactory.loadCourse(courseEntry.getOlatResource());
		VFSContainer elements = (VFSContainer)course.getCourseFolderContainer().resolve("_courseelementdata");
		Assert.assertNotNull(elements);
		VFSContainer directory = (VFSContainer)elements.resolve("Directory");
		VFSContainer level_1_Container = directory.createChildContainer("DT_01");
		
		VFSLeaf readonlyLeaf = level_1_Container.createChildLeaf("readonly.txt");
		InputStream in = WebDAVCommandsTest.class.getResourceAsStream("text.txt");
		OutputStream out = readonlyLeaf.getOutputStream(false);
		FileUtils.copy(in, out);
		
		//check
		VFSItem readonlyLeafBis = level_1_Container.resolve("readonly.txt");
		Assert.assertNotNull(readonlyLeafBis);
		
		
		//participant try to put a file
		WebDAVConnection conn = new WebDAVConnection(participant);
		URI courseUri = conn.getBaseURI().path("webdav").path("coursefolders").path("_other").path("Mkdirs").build();
		
		
		//MKCOL in the folder at the second level
		URI level2Uri = UriBuilder.fromUri(courseUri).path("_courseelementdata")
				.path("Directory").path("DT_01").path("DT_11").build();
		int mkcol2Code = conn.mkcol(level2Uri);
		Assert.assertEquals(409, mkcol2Code);		
		//check	
		VFSItem level2Mkcol = level_1_Container.resolve("DT_11");
		Assert.assertNull(level2Mkcol);
		
		
		//MKCOL in the folder at the first level
		URI level1Uri = UriBuilder.fromUri(courseUri).path("_courseelementdata")
						.path("Directory").path("DT_02").build();
		int mkcol1Code = conn.mkcol(level1Uri);
		Assert.assertEquals(409, mkcol1Code);
		VFSItem level1Mkcol = directory.resolve("DT_02");
		Assert.assertNull(level1Mkcol);
		
		
		//PROPFIND in second level
		int propfind2Code = conn.propfindTry(level2Uri, 1);
		Assert.assertEquals(404, propfind2Code);	
		//check	
		VFSItem level2Propfind = level_1_Container.resolve("DT_11");
		Assert.assertNull(level2Propfind);

		
		//PROPFIND in first level
		int propfind1Code = conn.propfindTry(level2Uri, 1);
		Assert.assertEquals(404, propfind1Code);	
		//check	
		VFSItem level1Propfind = level_1_Container.resolve("DT_02");
		Assert.assertNull(level1Propfind);
		
		
		//LOCK in the second level
		int lock2Code = conn.lockTry(level2Uri, UUID.randomUUID().toString());
		Assert.assertEquals(403, lock2Code);	
		//check	
		VFSItem level2Lock = level_1_Container.resolve("DT_11");
		Assert.assertNull(level2Lock);

		
		//LOCK in the first level
		int lock1Code = conn.lockTry(level2Uri, UUID.randomUUID().toString());
		Assert.assertEquals(403, lock1Code);	
		//check	
		VFSItem level1Lock = level_1_Container.resolve("DT_02");
		Assert.assertNull(level1Lock);
		
		
		//MKCOL in the folder deeper
		VFSContainer level_2_Container = level_1_Container.createChildContainer("DT2_01");
		VFSContainer level_3_Container = level_2_Container.createChildContainer("DT3_01");
		VFSContainer level_4_Container = level_3_Container.createChildContainer("DT4_01");
		Assert.assertNotNull(level_4_Container);

		URI level4Uri = UriBuilder.fromUri(courseUri).path("_courseelementdata")
				.path("Directory").path("DT_01").path("DT2_01").path("DT3_01").path("DT4_01").build();
		int propfind4Code = conn.propfindTry(level4Uri, 1);
		Assert.assertEquals(207, propfind4Code);
		
		URI level5Uri = UriBuilder.fromUri(level4Uri).path("DT5_01").build();
		
		int mkcol5Code = conn.mkcol(level5Uri);
		Assert.assertEquals(409, mkcol5Code);		
		//check	
		VFSItem level5Mkcol = level_1_Container.resolve("DT2_01").resolve("DT3_01").resolve("DT4_01").resolve("DT5_01");
		Assert.assertNull(level5Mkcol);
	
		conn.close();
		
		webDAVModule.setEnableLearnersBookmarksCourse(false);
		webDAVModule.setEnableLearnersParticipatingCourses(false);
		waitMessageAreConsumed();
	}
	
	@Test
	public void customizingFolder()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin admin = createAndPersistRndAdmin("admin-webdav");
		dbInstance.commitAndCloseSession();
		
		WebDAVConnection conn = new WebDAVConnection(admin);

		//Has access?
		URI customizingUri = conn.getBaseURI().path("webdav").path("customizing").build();
		String customizingXml = conn.propfind(customizingUri, 2);
		Assert.assertTrue(customizingXml.contains("<D:href>/webdav/customizing/</D:href>"));

		//PUT in the folder
		String randomFilename = "infos" + UUID.randomUUID() + ".txt";
		URI textUri = conn.getBaseURI().path("webdav").path("customizing").path(randomFilename).build();
		byte[] data = getTextAsBinary();
		HttpRequest put = conn.createPut(textUri, BodyPublishers.ofByteArray(data));
		HttpResponse<InputStream> putResponse = conn.execute(put);
		Assert.assertEquals(201, putResponse.statusCode());
		ConnectionUtilities.consume(putResponse);
		
		//GET
		HttpRequest get = conn.createGet(textUri);
		HttpResponse<InputStream> getResponse = conn.execute(get);
		Assert.assertEquals(200, getResponse.statusCode());
		String text = ConnectionUtilities.toString(getResponse);
		Assert.assertEquals("Small text", text);

		conn.close();
	}
	
	@Test
	public void customizingFolder_permission()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin user = createAndPersistRndUser("user-webdav");
		dbInstance.commitAndCloseSession();
		
		WebDAVConnection conn = new WebDAVConnection(user);

		URI customizingUri = conn.getBaseURI().path("webdav").path("customizing").build();
		HttpRequest propfind = conn.createPropfind(customizingUri, 2);
		HttpResponse<InputStream> response = conn.execute(propfind);
		Assert.assertEquals(404, response.statusCode());
		ConnectionUtilities.consume(response);

		conn.close();
	}
	
	/**
	 * Default are the following User-Agent forbidden: empty, -
	 * 
	 * @throws IOException
	 * @throws URISyntaxException
	 * @throws InterruptedException 
	 */
	@Test
	public void forbiddenUserAgent()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin user = createAndPersistRndUser("webdav-2-");
		
		//create a file
		String publicPath = FolderConfig.getUserHome(user.getIdentity()) + "/public";
		VFSContainer vfsPublic = VFSManager.olatRootContainer(publicPath, null);
		createFile(vfsPublic, "test_head.txt");
		
		WebDAVConnection conn = new WebDAVConnection(user);
		URI publicUri = conn.getBaseURI().path("webdav").path("home").path("public").path("test_head.txt").build();

		//head file with standard Apache User Agent -> Ok
		HttpResponse<InputStream> response = conn.head(publicUri);
		Assert.assertEquals(200, response.statusCode());
		ConnectionUtilities.consume(response);
		conn.close();
		
		// check with  "-" as User-Agent -> Forbidden
		WebDAVConnection hyphenConn = new WebDAVConnection(user);
		HttpResponse<InputStream> hyphenResponse = hyphenConn.head(publicUri, "-");
		Assert.assertEquals(403, hyphenResponse.statusCode());
		ConnectionUtilities.consume(hyphenResponse);
		hyphenConn.close();
		
		// check with  "" as User-Agent -> Forbidden
		WebDAVConnection emptyConn = new WebDAVConnection(user);
		HttpResponse<InputStream> emptyResponse = emptyConn.head(publicUri, "");
		Assert.assertEquals(403, emptyResponse.statusCode());
		ConnectionUtilities.consume(emptyResponse);
		emptyConn.close();
	}

	/**
	 * WebDAV on the main domain still works if a content domain is configured (OO-10228).
	 */
	@Test
	public void contentDomain_mainDomainPropfind()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin user = createAndPersistRndUser("webdav-cdom-");
		enableContentDomain();
		
		try(WebDAVConnection conn = new WebDAVConnection(user)) {
			URI publicUri = conn.getBaseURI().path("webdav").path("home").path("public").build();
			Assert.assertEquals(207, conn.propfindTry(publicUri, 1));
		}
		
		disableContentDomain();
	}
	
	/**
	 * WebDAV is not available on the content domain (OO-10228).
	 */
	@Test
	public void contentDomain_propfindRoot()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin user = createAndPersistRndUser("webdav-cdom-");
		enableContentDomain();
		
		try(WebDAVConnection conn = createContentDomainConnection(user)) {
			URI rootUri = conn.getBaseURI().build();
			HttpResponse<InputStream> response = conn.execute(conn.createPropfind(rootUri, 1));
			assertForbidden(response);
		}
		
		disableContentDomain();
	}
	
	@Test
	public void contentDomain_propfindPublic()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin user = createAndPersistRndUser("webdav-cdom-");
		enableContentDomain();
		
		try(WebDAVConnection conn = createContentDomainConnection(user)) {
			URI publicUri = conn.getBaseURI().path("webdav").path("home").path("public").build();
			HttpResponse<InputStream> response = conn.execute(conn.createPropfind(publicUri, 1));
			assertForbidden(response);
		}
		
		disableContentDomain();
	}
	
	@Test
	public void contentDomain_mkcol()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin user = createAndPersistRndUser("webdav-cdom-");
		VFSContainer vfsPublic = getPublicFolder(user);
		enableContentDomain();
		
		try(WebDAVConnection conn = createContentDomainConnection(user)) {
			URI newDirUri = conn.getBaseURI().path("webdav").path("home").path("public").path("cdom").build();
			Assert.assertEquals(403, conn.mkcol(newDirUri));
		}
		
		Assert.assertNull(vfsPublic.resolve("cdom"));
		
		disableContentDomain();
	}
	
	@Test
	public void contentDomain_head()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin user = createAndPersistRndUser("webdav-cdom-");
		createFile(getPublicFolder(user), CONTENT_DOMAIN_FILENAME);
		enableContentDomain();
		
		try(WebDAVConnection conn = createContentDomainConnection(user)) {
			HttpResponse<InputStream> response = conn.head(getContentDomainFileUri(conn));
			assertForbidden(response);
		}
		
		disableContentDomain();
	}
	
	@Test
	public void contentDomain_get()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin user = createAndPersistRndUser("webdav-cdom-");
		createFile(getPublicFolder(user), CONTENT_DOMAIN_FILENAME);
		enableContentDomain();
		
		try(WebDAVConnection conn = createContentDomainConnection(user)) {
			HttpResponse<InputStream> response = conn.execute(conn.createGet(getContentDomainFileUri(conn)));
			assertForbidden(response);
		}
		
		disableContentDomain();
	}
	
	@Test
	public void contentDomain_put()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin user = createAndPersistRndUser("webdav-cdom-");
		VFSContainer vfsPublic = getPublicFolder(user);
		createFile(vfsPublic, CONTENT_DOMAIN_FILENAME);
		enableContentDomain();
		
		try(WebDAVConnection conn = createContentDomainConnection(user)) {
			HttpResponse<InputStream> response = conn.execute(conn.createPut(getContentDomainFileUri(conn),
					BodyPublishers.ofString("Overwritten by the content domain", StandardCharsets.UTF_8)));
			assertForbidden(response);
		}
		
		assertUnchanged(vfsPublic);
		
		disableContentDomain();
	}
	
	@Test
	public void contentDomain_delete()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin user = createAndPersistRndUser("webdav-cdom-");
		VFSContainer vfsPublic = getPublicFolder(user);
		createFile(vfsPublic, CONTENT_DOMAIN_FILENAME);
		enableContentDomain();
		
		try(WebDAVConnection conn = createContentDomainConnection(user)) {
			HttpResponse<InputStream> response = conn.execute(conn.createDelete(getContentDomainFileUri(conn)));
			assertForbidden(response);
		}
		
		assertUnchanged(vfsPublic);
		
		disableContentDomain();
	}
	
	@Test
	public void contentDomain_optionsRoot()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin user = createAndPersistRndUser("webdav-cdom-");
		enableContentDomain();
		
		try(WebDAVConnection conn = createContentDomainConnection(user)) {
			URI rootUri = conn.getBaseURI().build();
			HttpResponse<InputStream> response = conn.execute(conn.createOptions(rootUri));
			Assert.assertFalse(response.headers().firstValue("DAV").isPresent());
			assertForbidden(response);
		}
		
		disableContentDomain();
	}
	
	@Test
	public void contentDomain_optionsWebdav()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin user = createAndPersistRndUser("webdav-cdom-");
		enableContentDomain();
		
		try(WebDAVConnection conn = createContentDomainConnection(user)) {
			URI webdavUri = conn.getBaseURI().path("webdav").build();
			HttpResponse<InputStream> response = conn.execute(conn.createOptions(webdavUri));
			Assert.assertFalse(response.headers().firstValue("DAV").isPresent());
			assertForbidden(response);
		}
		
		disableContentDomain();
	}
	
	private void enableContentDomain() {
		if(originalContentDomain == null) {
			originalContentDomain = Optional.ofNullable(Settings.getContentDomainName());
		}
		Settings.setContentDomainName(CONTENT_DOMAIN);
		Assert.assertTrue(Settings.isContentDomainNameEnabled());
	}
	
	private void disableContentDomain() {
		if(originalContentDomain != null) {
			Settings.setContentDomainName(originalContentDomain.orElse(null));
			originalContentDomain = null;
		}
	}
	
	private WebDAVConnection createContentDomainConnection(IdentityWithLogin user) {
		return new WebDAVConnection(WebDAVTestCase.PROTOCOL, CONTENT_DOMAIN, WebDAVTestCase.PORT,
				user.getLogin(), user.getPassword());
	}
	
	private VFSContainer getPublicFolder(IdentityWithLogin user) {
		String publicPath = FolderConfig.getUserHome(user.getIdentity()) + "/public";
		return VFSManager.olatRootContainer(publicPath, null);
	}
	
	private URI getContentDomainFileUri(WebDAVConnection conn) throws URISyntaxException {
		return conn.getBaseURI().path("webdav").path("home").path("public").path(CONTENT_DOMAIN_FILENAME).build();
	}
	
	private void assertUnchanged(VFSContainer vfsPublic) {
		VFSItem file = vfsPublic.resolve(CONTENT_DOMAIN_FILENAME);
		Assert.assertTrue(file instanceof VFSLeaf);
		Assert.assertEquals(10l, ((VFSLeaf)file).getSize());
	}
	
	/**
	 * Forbidden without a challenge for authentication.
	 */
	private void assertForbidden(HttpResponse<InputStream> response) {
		Assert.assertEquals(403, response.statusCode());
		Assert.assertFalse(response.headers().firstValue("WWW-Authenticate").isPresent());
		ConnectionUtilities.consume(response);
	}

	private VFSItem createFile(VFSContainer container, String filename) throws IOException {
		VFSLeaf testLeaf = container.createChildLeaf(filename);
		try(InputStream in = WebDAVCommandsTest.class.getResourceAsStream("text.txt");
				OutputStream out = testLeaf.getOutputStream(false)) {
			FileUtils.copy(in, out);
			out.flush();
		} catch(IOException e) {
			log.error("", e);
		}
		return container.resolve(filename);
	}
	
	private RepositoryEntry deployMkdirsCourse(Identity author) 
	throws URISyntaxException {
		URL courseWithForumsUrl = WebDAVCommandsTest.class.getResource("mkdirs.zip");
		return deployTestCourse(author, null, "Mkdirs", courseWithForumsUrl);
	}

	/**
	 * Two users upload partially to the same relative path (which resolves to
	 * their own personal folders). The second user must not get any byte of
	 * the first user (OO-10137).
	 * @throws InterruptedException 
	 */
	@Test
	public void testPartialPut_noContentOfOtherUser()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin userA = createAndPersistRndUser("webdav-pput-a-");
		IdentityWithLogin userB = createAndPersistRndUser("webdav-pput-b-");
		String filename = "secret-" + UUID.randomUUID() + ".txt";
		int numOfTempFiles = countPartialPutTempFiles();
		
		try(WebDAVConnection connA = new WebDAVConnection(userA);
				WebDAVConnection connB = new WebDAVConnection(userB)) {
			URI uriA = privateFileUri(connA, filename);
			URI uriB = privateFileUri(connB, filename);
			
			String secret = "This is the secret content of user A: 123456";
			Assert.assertEquals(201, partialPut(connA, uriA, "bytes 0-43/44", secret));
			Assert.assertEquals(secret, getContent(connA, uriA));
			Assert.assertNull(getContent(connB, uriB));
			
			Assert.assertEquals(201, partialPut(connB, uriB, "bytes 0-0/44", "X"));
			Assert.assertEquals("X", getContent(connB, uriB));
			// file of user A is unchanged
			Assert.assertEquals(secret, getContent(connA, uriA));
		}
		Assert.assertEquals(numOfTempFiles, countPartialPutTempFiles());
	}
	
	/**
	 * Reverse order of {@link #testPartialPut_noContentOfOtherUser()}.
	 * @throws InterruptedException 
	 */
	@Test
	public void testPartialPut_noContentOfOtherUserReverse()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin userA = createAndPersistRndUser("webdav-pput-a-");
		IdentityWithLogin userB = createAndPersistRndUser("webdav-pput-b-");
		String filename = "secret-" + UUID.randomUUID() + ".txt";
		
		try(WebDAVConnection connA = new WebDAVConnection(userA);
				WebDAVConnection connB = new WebDAVConnection(userB)) {
			URI uriA = privateFileUri(connA, filename);
			URI uriB = privateFileUri(connB, filename);
			
			String contentB = "Content of user B";
			Assert.assertEquals(201, partialPut(connB, uriB, "bytes 0-16/17", contentB));
			Assert.assertEquals(201, partialPut(connA, uriA, "bytes 0-0/17", "Y"));
			Assert.assertEquals("Y", getContent(connA, uriA));
			Assert.assertEquals(contentB, getContent(connB, uriB));
		}
	}
	
	/**
	 * Upload a file in two chunks: the existing content of the user is kept
	 * and the second range is appended.
	 * @throws InterruptedException 
	 */
	@Test
	public void testPartialPut_resume()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin user = createAndPersistRndUser("webdav-pput-");
		String filename = "resume-" + UUID.randomUUID() + ".txt";
		int numOfTempFiles = countPartialPutTempFiles();
		
		try(WebDAVConnection conn = new WebDAVConnection(user)) {
			URI uri = privateFileUri(conn, filename);
			
			Assert.assertEquals(201, partialPut(conn, uri, "bytes 0-5/11", "Hello "));
			Assert.assertEquals("Hello ", getContent(conn, uri));
			Assert.assertEquals(204, partialPut(conn, uri, "bytes 6-10/11", "World"));
			Assert.assertEquals("Hello World", getContent(conn, uri));
			// overwrite a range in the middle
			Assert.assertEquals(204, partialPut(conn, uri, "bytes 0-4/11", "HELLO"));
			Assert.assertEquals("HELLO World", getContent(conn, uri));
			// declare a shorter resource: truncate
			Assert.assertEquals(204, partialPut(conn, uri, "bytes 0-1/2", "Hi"));
			Assert.assertEquals("Hi", getContent(conn, uri));
		}
		Assert.assertEquals(numOfTempFiles, countPartialPutTempFiles());
		
		String publicPath = FolderConfig.getUserHome(user.getIdentity()) + "/private";
		VFSContainer vfsPublic = VFSManager.olatRootContainer(publicPath, null);
		VFSItem item = vfsPublic.resolve(filename);
		Assert.assertTrue(item instanceof VFSLeaf);
		Assert.assertEquals(2L, ((VFSLeaf)item).getSize());
	}
	
	/**
	 * A PUT without Content-Range is not changed.
	 * @throws InterruptedException 
	 */
	@Test
	public void testPut_withoutContentRange()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin user = createAndPersistRndUser("webdav-pput-");
		String filename = "full-" + UUID.randomUUID() + ".txt";
		
		try(WebDAVConnection conn = new WebDAVConnection(user)) {
			URI uri = privateFileUri(conn, filename);
			
			Assert.assertEquals(201, partialPut(conn, uri, null, "First version"));
			Assert.assertEquals("First version", getContent(conn, uri));
			Assert.assertEquals(204, partialPut(conn, uri, null, "Second"));
			Assert.assertEquals("Second", getContent(conn, uri));
		}
		
		String publicPath = FolderConfig.getUserHome(user.getIdentity()) + "/private";
		VFSContainer vfsPublic = VFSManager.olatRootContainer(publicPath, null);
		VFSItem item = vfsPublic.resolve(filename);
		Assert.assertTrue(item instanceof VFSLeaf);
		Assert.assertEquals(6L, ((VFSLeaf)item).getSize());
	}
	
	/**
	 * A malformed Content-Range returns 400 and doesn't change the file.
	 * @throws InterruptedException 
	 */
	@Test
	public void testPartialPut_malformedContentRange()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin user = createAndPersistRndUser("webdav-pput-");
		String filename = "malformed-" + UUID.randomUUID() + ".txt";
		int numOfTempFiles = countPartialPutTempFiles();
		
		try(WebDAVConnection conn = new WebDAVConnection(user)) {
			URI uri = privateFileUri(conn, filename);
			
			Assert.assertEquals(201, partialPut(conn, uri, null, "original"));
			
			Assert.assertEquals(400, partialPut(conn, uri, "bytes 5-1/10", "Hello"));
			Assert.assertEquals(400, partialPut(conn, uri, "items 0-1/2", "He"));
			Assert.assertEquals(400, partialPut(conn, uri, "bytes 0-1", "He"));
			Assert.assertEquals(400, partialPut(conn, uri, "bytes a-b/c", "He"));
			Assert.assertEquals("original", getContent(conn, uri));
		}
		Assert.assertEquals(numOfTempFiles, countPartialPutTempFiles());
	}
	
	/**
	 * The body doesn't match the length of the range: 400, no file created.
	 * @throws InterruptedException 
	 */
	@Test
	public void testPartialPut_wrongNumberOfBytes()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin user = createAndPersistRndUser("webdav-pput-");
		String filename = "wrong-" + UUID.randomUUID() + ".txt";
		int numOfTempFiles = countPartialPutTempFiles();
		
		try(WebDAVConnection conn = new WebDAVConnection(user)) {
			URI uri = privateFileUri(conn, filename);
			
			// too few bytes
			Settings.getContentDomainName();
			Settings.getServerDomainName();
			Assert.assertEquals(400, partialPut(conn, uri, "bytes 0-9/10", "abc"));
			Assert.assertNull(getContent(conn, uri));
			// too many bytes
			Assert.assertEquals(400, partialPut(conn, uri, "bytes 0-1/10", "abcdef"));
			Assert.assertNull(getContent(conn, uri));
		}
		Assert.assertEquals(numOfTempFiles, countPartialPutTempFiles());
	}
	
	/**
	 * A request of 1 byte which declares a huge total length must not
	 * create a huge file.
	 * @throws InterruptedException 
	 */
	@Test
	public void testPartialPut_hugeDeclaredLength()
	throws IOException, URISyntaxException, InterruptedException {
		IdentityWithLogin user = createAndPersistRndUser("webdav-pput-");
		String filename = "huge-" + UUID.randomUUID() + ".txt";
		int numOfTempFiles = countPartialPutTempFiles();
		
		try(WebDAVConnection conn = new WebDAVConnection(user)) {
			URI uri = privateFileUri(conn, filename);
			
			// 1 byte at the offset 1 TB: would leave a gap
			Assert.assertEquals(400, partialPut(conn, uri, "bytes 1099511627775-1099511627775/1099511627776", "X"));
			Assert.assertNull(getContent(conn, uri));
			
			// 1 byte at the start of a declared 1 TB file: only 1 byte is stored
			Assert.assertEquals(201, partialPut(conn, uri, "bytes 0-0/1099511627776", "X"));
			Assert.assertEquals("X", getContent(conn, uri));
			
			// gap after existing content
			Assert.assertEquals(400, partialPut(conn, uri, "bytes 2-2/1099511627776", "Y"));
			Assert.assertEquals("X", getContent(conn, uri));
		}
		Assert.assertEquals(numOfTempFiles, countPartialPutTempFiles());
	}
	
	private URI privateFileUri(WebDAVConnection conn, String filename)
	throws IOException, URISyntaxException, InterruptedException {
		URI privateUri = conn.getBaseURI().path("webdav").path("home").path("private").build();
		
		HttpRequest propfind = conn.createPropfind(privateUri, PORT);
		HttpResponse<InputStream> propfindResponse = conn.execute(propfind);
		ConnectionUtilities.consume(propfindResponse);
		
		return UriBuilder.fromUri(privateUri).path(filename).build();
	}
	
	private int partialPut(WebDAVConnection conn, URI uri, String contentRange, String content)
	throws IOException, URISyntaxException, InterruptedException {
		HttpRequest put;
		if(contentRange != null) {
			put = conn.createPut(uri, BodyPublishers.ofByteArray(content.getBytes(StandardCharsets.UTF_8)), contentRange);
		} else {
			put = conn.createPut(uri, BodyPublishers.ofByteArray(content.getBytes(StandardCharsets.UTF_8)));
		}
		HttpResponse<InputStream> response = conn.execute(put);
		ConnectionUtilities.consume(response);
		return response.statusCode();
	}
	
	/**
	 * @return The content of the file or null if the file doesn't exist
	 * @throws InterruptedException 
	 */
	private String getContent(WebDAVConnection conn, URI uri)
	throws IOException, URISyntaxException, InterruptedException {
		HttpRequest get = conn.createGet(uri);
		HttpResponse<InputStream> response = conn.execute(get);
		int status = response.statusCode();
		if(status == 404) {
			ConnectionUtilities.consume(response);
			return null;
		}
		Assert.assertEquals(200, status);
		return ConnectionUtilities.toString(response);
	}
	
	private int countPartialPutTempFiles() {
		File tempDir = new File(System.getProperty("java.io.tmpdir"));
		String[] files = tempDir.list((_, name) -> name.startsWith("put-part-"));
		return files == null ? 0 : files.length;
	}
	
	private RepositoryEntry deployTestCourse(Identity author, Identity coAuthor)
	throws URISyntaxException {
		URL courseWithForumsUrl = CoursePublishTest.class.getResource("myCourseWS.zip");
		return deployTestCourse(author, coAuthor, "Kurs", courseWithForumsUrl);
	}
	
	private RepositoryEntry deployTestCourse(Identity author, Identity coAuthor, String displayName, URL courseWithForumsUrl)
	throws URISyntaxException {
		Assert.assertNotNull(courseWithForumsUrl);
		RepositoryEntry re = JunitTestHelper.deployCourse(author, displayName, RepositoryEntryStatusEnum.published, courseWithForumsUrl);
		if(coAuthor != null) {
			repositoryService.addRole(coAuthor, re, GroupRoles.owner.name());
		}
		dbInstance.commitAndCloseSession();
		return re;
	}
	
	private IdentityWithLogin createAndPersistRndUser(String prefixLogin) {
		return JunitTestHelper.createAndPersistWebDAVAuthentications(
				JunitTestHelper.createAndPersistRndUser(prefixLogin));
	}
	
	private IdentityWithLogin createAndPersistRndAuthor(String prefixLogin) {
		return JunitTestHelper.createAndPersistWebDAVAuthentications(
				JunitTestHelper.createAndPersistRndAuthor(prefixLogin));
	}
	
	private IdentityWithLogin createAndPersistRndAdmin(String prefixLogin) {
		return JunitTestHelper.createAndPersistWebDAVAuthentications(
				JunitTestHelper.createAndPersistRndAdmin(prefixLogin));
	}
	
	private byte[] getTextAsBinary() {
		try(InputStream in = WebDAVCommandsTest.class.getResourceAsStream("text.txt")) {
            return FileUtils.loadAsBytes(in);
		} catch (Exception e) {
			log.error("Stream to string", e);
			return null;
		}
	}
}
