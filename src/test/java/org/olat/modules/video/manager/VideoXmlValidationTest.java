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
package org.olat.modules.video.manager;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Date;
import java.util.UUID;

import org.junit.Assert;
import org.junit.Test;
import org.olat.core.logging.AssertException;
import org.olat.modules.video.VideoComments;
import org.olat.modules.video.VideoMarkers;
import org.olat.modules.video.VideoQuestions;
import org.olat.modules.video.VideoSegments;
import org.olat.modules.video.model.VideoCommentImpl;
import org.olat.modules.video.model.VideoCommentsImpl;
import org.olat.modules.video.model.VideoMarkerImpl;
import org.olat.modules.video.model.VideoMarkersImpl;
import org.olat.modules.video.model.VideoQuestionImpl;
import org.olat.modules.video.model.VideoQuestionsImpl;
import org.olat.modules.video.model.VideoSegmentCategoryImpl;
import org.olat.modules.video.model.VideoSegmentImpl;
import org.olat.modules.video.model.VideoSegmentsImpl;

/**
 * The XML files of a video can come from an imported video: the ids, the
 * colours and the paths of the questions are checked when the files are
 * loaded.
 *
 * Initial date: 25 Nov 2026<br>
 * @author gnaegi, https://www.frentix.com
 */
public class VideoXmlValidationTest {

	private static final String HOSTILE_ID = "x'};alert(1);//";

	@Test
	public void markerIds() throws IOException {
		String validId = UUID.randomUUID().toString();
		VideoMarkersImpl markers = new VideoMarkersImpl();
		markers.getMarkers().add(marker(validId, "o_color_lightblue"));
		markers.getMarkers().add(marker(HOSTILE_ID, "o_color_lightblue"));
		markers.getMarkers().add(marker("marker\" onmouseover=\"x", "o_color_lightblue"));
		markers.getMarkers().add(marker(null, "o_color_lightblue"));

		VideoMarkers loaded = VideoManagerImpl.validateMarkers(reload(markers, VideoMarkers.class));
		Assert.assertEquals(1, loaded.getMarkers().size());
		Assert.assertEquals(validId, loaded.getMarkers().get(0).getId());
		Assert.assertEquals("o_color_lightblue", loaded.getMarkers().get(0).getStyle());
	}

	/**
	 * Verifies that marker text loaded through video marker validation is filtered
	 * to remove unsafe HTML attributes from imported or serialized marker content.
	 *
	 * @throws IOException if marker serialization or deserialization fails
	 */
	@Test
	public void markerTextFiltered() throws IOException {
		String hostileText = "[M4] <img src=x onerror=alert('M4-marker-text')>";
		VideoMarkersImpl markers = new VideoMarkersImpl();
		markers.getMarkers().add(marker(UUID.randomUUID().toString(), "o_color_lightblue", hostileText));

		VideoMarkers loaded = VideoManagerImpl.validateMarkers(reload(markers, VideoMarkers.class));
		String filteredText = loaded.getMarkers().getFirst().getText();
		Assert.assertFalse(filteredText, filteredText.contains("onerror"));
	}

	@Test
	public void markerStyles() {
		// hexadecimal and RGB colours of old markers
		Assert.assertEquals("#ff0000", VideoManagerImpl.validMarkerStyle("#ff0000"));
		Assert.assertEquals("#F00", VideoManagerImpl.validMarkerStyle("#F00"));
		Assert.assertEquals("rgb(255,0,0)", VideoManagerImpl.validMarkerStyle("rgb(255,0,0)"));
		Assert.assertEquals("rgb(0, 128, 255)", VideoManagerImpl.validMarkerStyle("rgb(0, 128, 255)"));
		Assert.assertEquals("rgba(255,0,0,0)", VideoManagerImpl.validMarkerStyle("rgba(255,0,0,0)"));
		Assert.assertEquals("rgba(255,0,0,1)", VideoManagerImpl.validMarkerStyle("rgba(255,0,0,1)"));
		Assert.assertEquals("rgba(0, 128, 255, 0.5)", VideoManagerImpl.validMarkerStyle("rgba(0, 128, 255, 0.5)"));
		Assert.assertEquals("rgba(0,128,255,.5)", VideoManagerImpl.validMarkerStyle("rgba(0,128,255,.5)"));
		// CSS classes, the old colours are replaced
		Assert.assertEquals("o_color_lightblue", VideoManagerImpl.validMarkerStyle("o_color_lightblue"));
		Assert.assertEquals("o_color_lightblue", VideoManagerImpl.validMarkerStyle("o_color_blue"));
		Assert.assertNull(VideoManagerImpl.validMarkerStyle(null));

		Assert.assertNull(VideoManagerImpl.validMarkerStyle("#ff00"));
		Assert.assertNull(VideoManagerImpl.validMarkerStyle("#ff0000ff"));
		Assert.assertNull(VideoManagerImpl.validMarkerStyle("#gg0000"));
		Assert.assertNull(VideoManagerImpl.validMarkerStyle("rgb(256,0,0)"));
		Assert.assertNull(VideoManagerImpl.validMarkerStyle("rgb(-1,0,0)"));
		Assert.assertNull(VideoManagerImpl.validMarkerStyle("rgb(1,2)"));
		Assert.assertNull(VideoManagerImpl.validMarkerStyle("rgba(256,0,0,0.5)"));
		Assert.assertNull(VideoManagerImpl.validMarkerStyle("rgba(1,2,3)"));
		Assert.assertNull(VideoManagerImpl.validMarkerStyle("rgba(1,2,3,1.5)"));
		Assert.assertNull(VideoManagerImpl.validMarkerStyle("rgba(1,2,3,2)"));
		Assert.assertNull(VideoManagerImpl.validMarkerStyle("rgba(1,2,3,-0.5)"));
		Assert.assertNull(VideoManagerImpl.validMarkerStyle("rgba(1,2,3,x)"));
		Assert.assertNull(VideoManagerImpl.validMarkerStyle("rgba(1,2,3,0.5)';alert(1);//"));
		Assert.assertNull(VideoManagerImpl.validMarkerStyle("rgb(1,2,3)';alert(1);//"));
		Assert.assertNull(VideoManagerImpl.validMarkerStyle("#fff' x='"));
		Assert.assertNull(VideoManagerImpl.validMarkerStyle("o_color_blue onmouseover=x"));
	}

	/**
	 * The id of a question is kept as is: the user interface escapes it.
	 */
	@Test
	public void questionIds() throws IOException {
		VideoQuestionsImpl questions = new VideoQuestionsImpl();
		String scId = "sc" + UUID.randomUUID().toString().replace("-", "");
		questions.getQuestions().add(question(scId));
		// a question of the question bank has the name of the type in its id
		String poolId = "Lückentext (A), l'été & co" + UUID.randomUUID().toString().replace("-", "");
		questions.getQuestions().add(question(poolId));
		questions.getQuestions().add(question(HOSTILE_ID));
		questions.getQuestions().add(question("q1,q2"));
		questions.getQuestions().add(question("q&quot;"));
		questions.getQuestions().add(null);

		VideoQuestions loaded = VideoManagerImpl.replaceMissingStyles(reload(questions, VideoQuestions.class));
		Assert.assertEquals(5, loaded.getQuestions().size());
		Assert.assertEquals(scId, loaded.getQuestions().get(0).getId());
		Assert.assertEquals(poolId, loaded.getQuestions().get(1).getId());
		Assert.assertEquals(HOSTILE_ID, loaded.getQuestions().get(2).getId());
		Assert.assertEquals("q1,q2", loaded.getQuestions().get(3).getId());
		Assert.assertEquals("q&quot;", loaded.getQuestions().get(4).getId());
		Assert.assertEquals("o_color_lightblue", loaded.getQuestions().get(1).getStyle());
	}

	/**
	 * The question id becomes o_qti_assessmentitem_session.q_externalrefidentifier
	 * (varchar(64)): a longer, blank or null id is dropped.
	 */
	@Test
	public void questionIdLength() throws IOException {
		VideoQuestionsImpl questions = new VideoQuestionsImpl();
		String maxLengthId = "x".repeat(VideoManagerImpl.MAX_QUESTION_ID_LENGTH);
		String tooLongId = "x".repeat(VideoManagerImpl.MAX_QUESTION_ID_LENGTH + 1);
		questions.getQuestions().add(question(maxLengthId));
		questions.getQuestions().add(question(tooLongId));
		questions.getQuestions().add(question(""));
		questions.getQuestions().add(question(" "));
		questions.getQuestions().add(question(null));

		VideoQuestions loaded = VideoManagerImpl.replaceMissingStyles(reload(questions, VideoQuestions.class));
		Assert.assertEquals(1, loaded.getQuestions().size());
		Assert.assertEquals(maxLengthId, loaded.getQuestions().get(0).getId());
	}

	/**
	 * Unit test of the check itself, incl. control characters, which are not
	 * reliable to round-trip through the XML (de)serialisation used above.
	 */
	@Test
	public void questionIdValidity() {
		Assert.assertTrue(VideoManagerImpl.isValidQuestionId("x".repeat(VideoManagerImpl.MAX_QUESTION_ID_LENGTH)));
		Assert.assertTrue(VideoManagerImpl.isValidQuestionId("q1 q2"));

		Assert.assertFalse(VideoManagerImpl.isValidQuestionId(null));
		Assert.assertFalse(VideoManagerImpl.isValidQuestionId(""));
		Assert.assertFalse(VideoManagerImpl.isValidQuestionId(" "));
		Assert.assertFalse(VideoManagerImpl.isValidQuestionId("x".repeat(VideoManagerImpl.MAX_QUESTION_ID_LENGTH + 1)));
		Assert.assertFalse(VideoManagerImpl.isValidQuestionId("q1\u0000q2"));
		Assert.assertFalse(VideoManagerImpl.isValidQuestionId("q1\tq2"));
		Assert.assertFalse(VideoManagerImpl.isValidQuestionId("q1\nq2"));
	}

	/**
	 * The directory and the file of a question must be in the directory of
	 * the questions.
	 */
	@Test
	public void questionPaths() throws IOException {
		VideoQuestionsImpl questions = new VideoQuestionsImpl();
		questions.getQuestions().add(question("q1", "sc1234", "sc1234.xml"));
		questions.getQuestions().add(question("q2", "Lückentext (A) 1234", "item.xml"));
		questions.getQuestions().add(question("q3", null, null));
		questions.getQuestions().add(question("q4", "../../../../etc", "passwd"));
		questions.getQuestions().add(question("q5", "sc1234", "../../../config.xml"));
		questions.getQuestions().add(question("q6", "/etc", "item.xml"));
		questions.getQuestions().add(question("q7", "sc1234/../..", "item.xml"));
		questions.getQuestions().add(question("q8", "..\\..\\x", "item.xml"));
		questions.getQuestions().add(question("q9", "\\x", "item.xml"));
		questions.getQuestions().add(question("q10", "", "item.xml"));
		questions.getQuestions().add(question("q11", ".", "item.xml"));

		VideoQuestions loaded = VideoManagerImpl.replaceMissingStyles(reload(questions, VideoQuestions.class));
		Assert.assertEquals(3, loaded.getQuestions().size());
		Assert.assertEquals("q1", loaded.getQuestions().get(0).getId());
		Assert.assertEquals("q2", loaded.getQuestions().get(1).getId());
		Assert.assertEquals("q3", loaded.getQuestions().get(2).getId());
	}

	@Test
	public void relativeSubPath() {
		Assert.assertTrue(VideoManagerImpl.isRelativeSubPath("sc1234"));
		Assert.assertTrue(VideoManagerImpl.isRelativeSubPath("sc1234/item.xml"));
		Assert.assertTrue(VideoManagerImpl.isRelativeSubPath("Lückentext (A), l'été & co 1234"));

		Assert.assertFalse(VideoManagerImpl.isRelativeSubPath(null));
		Assert.assertFalse(VideoManagerImpl.isRelativeSubPath(" "));
		Assert.assertFalse(VideoManagerImpl.isRelativeSubPath(".."));
		Assert.assertFalse(VideoManagerImpl.isRelativeSubPath("../x"));
		Assert.assertFalse(VideoManagerImpl.isRelativeSubPath("a/../../x"));
		Assert.assertFalse(VideoManagerImpl.isRelativeSubPath("a/.. /x"));
		Assert.assertFalse(VideoManagerImpl.isRelativeSubPath("..\\x"));
		Assert.assertFalse(VideoManagerImpl.isRelativeSubPath("/etc/passwd"));
		Assert.assertFalse(VideoManagerImpl.isRelativeSubPath("\\\\server\\share"));
		Assert.assertFalse(VideoManagerImpl.isRelativeSubPath("."));
		Assert.assertFalse(VideoManagerImpl.isRelativeSubPath("x\0"));
	}

	@Test(expected = AssertException.class)
	public void questionDirectoryOutside() {
		VideoQuestionImpl question = question("q1", "../../x", "item.xml");
		new VideoManagerImpl().getQuestionDirectory(null, question);
	}

	@Test
	public void questionContainerOutside() {
		VideoQuestionImpl question = question("q1", "../../x", "item.xml");
		Assert.assertNull(new VideoManagerImpl().getQuestionContainer(null, question));
	}

	/**
	 * VideoAssessmentItemController, EditQuestionController and
	 * QuestionsHeaderController (delete/export) all read the question item
	 * through this single method instead of building the path by hand.
	 */
	@Test(expected = AssertException.class)
	public void questionFileOutsideRootPath() {
		VideoQuestionImpl question = question("q1", "../../x", "item.xml");
		new VideoManagerImpl().getQuestionFile(null, question);
	}

	@Test(expected = AssertException.class)
	public void questionFileOutsideFilename() {
		VideoQuestionImpl question = question("q1", "sc1234", "../../config.xml");
		new VideoManagerImpl().getQuestionFile(null, question);
	}

	@Test
	public void segmentIds() throws IOException {
		String categoryId = UUID.randomUUID().toString();
		VideoSegmentsImpl segments = new VideoSegmentsImpl();
		segments.getCategories().add(category(categoryId));
		segments.getCategories().add(category(HOSTILE_ID));
		String segmentId = UUID.randomUUID().toString();
		segments.getSegments().add(segment(segmentId, categoryId));
		segments.getSegments().add(segment(HOSTILE_ID, categoryId));
		segments.getSegments().add(segment(UUID.randomUUID().toString(), HOSTILE_ID));

		VideoSegments loaded = VideoManagerImpl.replaceMissingColorsAndStandardize(reload(segments, VideoSegments.class));
		Assert.assertEquals(1, loaded.getCategories().size());
		Assert.assertEquals(categoryId, loaded.getCategories().get(0).getId());
		Assert.assertEquals(1, loaded.getSegments().size());
		Assert.assertEquals(segmentId, loaded.getSegments().get(0).getId());
	}

	@Test
	public void commentIds() throws IOException {
		String commentId = UUID.randomUUID().toString();
		VideoCommentsImpl comments = new VideoCommentsImpl();
		comments.getComments().add(comment(commentId));
		comments.getComments().add(comment(HOSTILE_ID));

		VideoComments loaded = VideoManagerImpl.standardizeColors(reload(comments, VideoComments.class));
		Assert.assertEquals(1, loaded.getComments().size());
		Assert.assertEquals(commentId, loaded.getComments().get(0).getId());
	}

	/**
	 * A comment URL from an imported comments.xml is kept only if it is a
	 * http or https URL without a quote, angle bracket or whitespace: such a
	 * URL goes unescaped into a shared JS/HTML template (video_audio_player.html).
	 */
	@Test
	public void commentUrls() throws IOException {
		VideoCommentsImpl comments = new VideoCommentsImpl();
		comments.getComments().add(comment(UUID.randomUUID().toString(), "https://example.org/audio.mp3"));
		comments.getComments().add(comment(UUID.randomUUID().toString(), "http://example.org/audio.mp3"));
		comments.getComments().add(comment(UUID.randomUUID().toString(), null));
		comments.getComments().add(comment(UUID.randomUUID().toString(), "https://example.org/a\"b"));
		comments.getComments().add(comment(UUID.randomUUID().toString(), "https://example.org/a'b"));
		comments.getComments().add(comment(UUID.randomUUID().toString(), "https://example.org/a<b"));
		comments.getComments().add(comment(UUID.randomUUID().toString(), "https://example.org/a>b"));
		comments.getComments().add(comment(UUID.randomUUID().toString(), "https://example.org/a b"));
		comments.getComments().add(comment(UUID.randomUUID().toString(), "javascript:alert(1)"));

		VideoComments loaded = VideoManagerImpl.standardizeColors(reload(comments, VideoComments.class));
		Assert.assertEquals(9, loaded.getComments().size());
		Assert.assertEquals("https://example.org/audio.mp3", loaded.getComments().get(0).getUrl());
		Assert.assertEquals("http://example.org/audio.mp3", loaded.getComments().get(1).getUrl());
		for (int i = 2; i < 9; i++) {
			Assert.assertNull("comment " + i, loaded.getComments().get(i).getUrl());
		}
	}

	/**
	 * Unit test of the check itself, incl. malformed URIs, which are not
	 * reliable to round-trip through the XML (de)serialisation used above.
	 */
	@Test
	public void commentUrlValidity() {
		Assert.assertEquals("https://example.org/a", VideoManagerImpl.validCommentUrl("https://example.org/a"));
		Assert.assertEquals("http://example.org/a", VideoManagerImpl.validCommentUrl("http://example.org/a"));

		Assert.assertNull(VideoManagerImpl.validCommentUrl(null));
		Assert.assertNull(VideoManagerImpl.validCommentUrl("ftp://example.org/a"));
		Assert.assertNull(VideoManagerImpl.validCommentUrl("javascript:alert(1)"));
		Assert.assertNull(VideoManagerImpl.validCommentUrl("not a url"));
		Assert.assertNull(VideoManagerImpl.validCommentUrl("https://example.org/a\"b"));
		Assert.assertNull(VideoManagerImpl.validCommentUrl("https://example.org/a'b"));
		Assert.assertNull(VideoManagerImpl.validCommentUrl("https://example.org/a<b"));
		Assert.assertNull(VideoManagerImpl.validCommentUrl("https://example.org/a>b"));
		Assert.assertNull(VideoManagerImpl.validCommentUrl("https://example.org/a b"));
		Assert.assertNull(VideoManagerImpl.validCommentUrl("https://example.org/a\tb"));
	}

	@Test
	public void emptyFiles() {
		Assert.assertTrue(VideoManagerImpl.validateMarkers(null).getMarkers().isEmpty());
		Assert.assertTrue(VideoManagerImpl.replaceMissingStyles(null).getQuestions().isEmpty());
		Assert.assertTrue(VideoManagerImpl.replaceMissingColorsAndStandardize(null).getSegments().isEmpty());
		Assert.assertTrue(VideoManagerImpl.standardizeColors(null).getComments().isEmpty());
	}

	private static <U> U reload(Object obj, Class<U> cl) throws IOException {
		try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			VideoXStream.toXml(out, obj);
			try (ByteArrayInputStream in = new ByteArrayInputStream(out.toByteArray())) {
				return VideoXStream.fromXml(in, cl);
			}
		}
	}

	private static VideoMarkerImpl marker(String id, String style) {
		return marker(id, style, "Marker");
	}

	private static VideoMarkerImpl marker(String id, String style, String text) {
		VideoMarkerImpl marker = new VideoMarkerImpl();
		marker.setId(id);
		marker.setStyle(style);
		marker.setBegin(new Date());
		marker.setDuration(10);
		marker.setText(text);
		return marker;
	}

	private static VideoQuestionImpl question(String id) {
		return question(id, "sc1234", "sc1234.xml");
	}

	private static VideoQuestionImpl question(String id, String rootPath, String filename) {
		VideoQuestionImpl question = new VideoQuestionImpl();
		question.setId(id);
		question.setBegin(new Date());
		question.setStyle("o_color_lightblue");
		question.setQuestionRootPath(rootPath);
		question.setQuestionFilename(filename);
		return question;
	}

	private static VideoSegmentCategoryImpl category(String id) {
		VideoSegmentCategoryImpl category = new VideoSegmentCategoryImpl();
		category.setId(id);
		category.setLabel("A");
		category.setTitle("Category");
		category.setColor("lightblue");
		return category;
	}

	private static VideoSegmentImpl segment(String id, String categoryId) {
		VideoSegmentImpl segment = new VideoSegmentImpl();
		segment.setId(id);
		segment.setCategoryId(categoryId);
		segment.setBegin(new Date());
		segment.setDuration(10);
		return segment;
	}

	private static VideoCommentImpl comment(String id) {
		return comment(id, null);
	}

	private static VideoCommentImpl comment(String id, String url) {
		VideoCommentImpl comment = new VideoCommentImpl();
		comment.setId(id);
		comment.setStart(new Date());
		comment.setColor("lightblue");
		comment.setText("Comment");
		comment.setUrl(url);
		return comment;
	}
}
