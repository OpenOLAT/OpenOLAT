/**
* OLAT - Online Learning and Training<br>
* http://www.olat.org
* <p>
* Licensed under the Apache License, Version 2.0 (the "License"); <br>
* you may not use this file except in compliance with the License.<br>
* You may obtain a copy of the License at
* <p>
* http://www.apache.org/licenses/LICENSE-2.0
* <p>
* Unless required by applicable law or agreed to in writing,<br>
* software distributed under the License is distributed on an "AS IS" BASIS, <br>
* WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. <br>
* See the License for the specific language governing permissions and <br>
* limitations under the License.
* <p>
* Copyright (c) since 2004 at Multimedia- & E-Learning Services (MELS),<br>
* University of Zurich, Switzerland.
* <hr>
* <a href="http://www.openolat.org">
* OpenOLAT - Online Learning and Training</a><br>
* This file has been modified by the OpenOLAT community. Changes are licensed
* under the Apache 2.0 license as the original file.  
* <p>
*/
package org.olat.core.util.vfs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * 
 * <P>
 * Initial Date:  16.06.2009 <br>
 * @author patrickb
 */
public class VFSManagerTest {

	@Rule
	public TemporaryFolder tmpFolder = new TemporaryFolder();
	
	/**
	 * Test method for {@link org.olat.core.util.vfs.VFSManager#sanitizePath(java.lang.String)}.
	 */
	@Test 
	public void testSanitizePath() {
		/*
		 * Make sure we always have a path that starts with a "/".
		 */
		String path1 = null;// -> "/"
		String path1_expected = "/";
		assertTrue(VFSManager.sanitizePath(path1).equals(path1_expected));
		
		String path2 = "";// -> "/"
		String path2_expected = "/";
		assertTrue(VFSManager.sanitizePath(path2).equals(path2_expected));
		
		String path3 = "/";// -> "/"
		String path3_expected = "/";
		assertTrue(VFSManager.sanitizePath(path3).equals(path3_expected));
		
		String path4 = ".";// -> "/."
		String path4_expected = "/.";
		assertTrue(VFSManager.sanitizePath(path4).equals(path4_expected));
		
		String path5 = "./";// -> "/."
		String path5_expected = "/.";
		assertTrue(VFSManager.sanitizePath(path5).equals(path5_expected));
		
		String path6 = "cutTrailingSlash/";// -> "/cutTrailingSlash"
		String path6_expected = "/cutTrailingSlash";
		assertTrue(VFSManager.sanitizePath(path6).equals(path6_expected));
	}

	@Test
	public void normalizeRelativePath() {
		assertThat(VFSManager.normalizeRelativePath("/baseline.docx")).isEqualTo("/baseline.docx");
		assertThat(VFSManager.normalizeRelativePath("baseline.docx")).isEqualTo("/baseline.docx");
		assertThat(VFSManager.normalizeRelativePath("/docs/./report.pdf")).isEqualTo("/docs/report.pdf");
		assertThat(VFSManager.normalizeRelativePath("/docs/../report.pdf")).isEqualTo("/report.pdf");
		assertThat(VFSManager.normalizeRelativePath("//docs//report.pdf/")).isEqualTo("/docs/report.pdf");
		assertThat(VFSManager.normalizeRelativePath("/docs/..")).isEqualTo("/");
	}
	
	@Test
	public void normalizeRelativePathOutside() {
		assertThat(VFSManager.normalizeRelativePath("..")).isNull();
		assertThat(VFSManager.normalizeRelativePath("/../marker.txt")).isNull();
		assertThat(VFSManager.normalizeRelativePath("../../../../etc/passwd")).isNull();
		assertThat(VFSManager.normalizeRelativePath("/docs/../../marker.txt")).isNull();
		assertThat(VFSManager.normalizeRelativePath("/../../../../../../../../tmp/marker.txt")).isNull();
		assertThat(VFSManager.normalizeRelativePath("..\\..\\marker.txt")).isNull();
		assertThat(VFSManager.normalizeRelativePath("/docs\\report.pdf")).isNull();
	}
	
	@Test
	public void normalizeRelativePathEmpty() {
		assertThat(VFSManager.normalizeRelativePath(null)).isEqualTo("/");
		assertThat(VFSManager.normalizeRelativePath("")).isEqualTo("/");
		assertThat(VFSManager.normalizeRelativePath("/")).isEqualTo("/");
	}
	
	@Test
	public void normalizeRelativePathAbsoluteAndEncoded() {
		assertThat(VFSManager.normalizeRelativePath("/etc/passwd")).isEqualTo("/etc/passwd");
		assertThat(VFSManager.normalizeRelativePath("%2e%2e/marker.txt")).isEqualTo("/%2e%2e/marker.txt");
		assertThat(VFSManager.normalizeRelativePath("%2e%2e%2fmarker.txt")).isEqualTo("/%2e%2e%2fmarker.txt");
	}
	
	@Test
	public void resolveInside() throws IOException {
		File root = tmpFolder.newFolder("root");
		File docs = new File(root, "docs");
		assertThat(docs.mkdirs()).isTrue();
		assertThat(new File(docs, "report.txt").createNewFile()).isTrue();
		assertThat(new File(root, "other.txt").createNewFile()).isTrue();
		assertThat(tmpFolder.newFile("outside.txt")).exists();
		
		VFSContainer container = new LocalFolderImpl(docs);
		assertThat(container.resolve("../../outside.txt")).isNull();
		assertThat(container.resolve("../other.txt")).isNull();
		assertThat(container.resolve("./sub/../report.txt")).isNotNull();
		assertThat(new LocalFolderImpl(root).resolve("/docs/../other.txt")).isNotNull();
		assertThat(new LocalFolderImpl(root).resolve("/docs/../../outside.txt")).isNull();
		assertThat(VFSManager.resolveInside(container, "../../outside.txt")).isNull();
		assertThat(VFSManager.resolveInside(container, "../other.txt")).isNull();
		assertThat(VFSManager.resolveInside(container, "report.txt")).isNotNull();
		assertThat(VFSManager.resolveInside(container, "/report.txt")).isNotNull();
		assertThat(VFSManager.resolveInside(container, "./sub/../report.txt")).isNotNull();
		assertThat(VFSManager.resolveInside(container, "missing.txt")).isNull();
	}
	
	@Test
	public void resolveMergeSourceOutside() throws IOException {
		File root = tmpFolder.newFolder("courseroot");
		File courseFolder = new File(root, "coursefolder");
		assertThat(courseFolder.mkdirs()).isTrue();
		assertThat(new File(courseFolder, "baseline.docx").createNewFile()).isTrue();
		assertThat(tmpFolder.newFile("marker.txt")).exists();
		
		MergeSource mergeSource = new MergeSource(null, "merged");
		mergeSource.addContainersChildren(new LocalFolderImpl(courseFolder), true);
		assertThat(mergeSource.resolve("/baseline.docx")).isNotNull();
		assertThat(mergeSource.resolve("/../../marker.txt")).isNull();
	}
	
	
}
