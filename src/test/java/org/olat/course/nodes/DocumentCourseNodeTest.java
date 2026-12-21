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
package org.olat.course.nodes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.Test;
import org.olat.course.export.CourseEnvironmentMapper;
import org.olat.course.nodes.CourseNode.Processing;

/**
 *
 * Initial date: 21 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class DocumentCourseNodeTest {
	
	@Test
	public void postImportRemovesPathOutsideCourseFolder() {
		DocumentCourseNode courseNode = postImport("../../../../tmp/marker.txt");
		
		assertThat(courseNode.getModuleConfiguration().has(DocumentCourseNode.CONFIG_DOC_COURSE_REL_PATH)).isFalse();
	}
	
	@Test
	public void postImportRemovesPathEscapingSubfolder() {
		DocumentCourseNode courseNode = postImport("/docs/../../marker.txt");
		
		assertThat(courseNode.getModuleConfiguration().has(DocumentCourseNode.CONFIG_DOC_COURSE_REL_PATH)).isFalse();
	}
	
	@Test
	public void postImportKeepsPathInsideCourseFolder() {
		DocumentCourseNode courseNode = postImport("/docs/file.pdf");
		
		assertThat(courseNode.getModuleConfiguration().getStringValue(DocumentCourseNode.CONFIG_DOC_COURSE_REL_PATH))
				.isEqualTo("/docs/file.pdf");
	}
	
	private DocumentCourseNode postImport(String path) {
		DocumentCourseNode courseNode = new DocumentCourseNode();
		courseNode.getModuleConfiguration().setStringValue(DocumentCourseNode.CONFIG_DOC_COURSE_REL_PATH, path);
		courseNode.postImport(null, null, mock(CourseEnvironmentMapper.class), Processing.runstructure);
		return courseNode;
	}
	
}
