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
package org.olat.modules.video.ui.editor;

import java.util.UUID;

import org.junit.Assert;
import org.junit.Test;
import org.olat.core.gui.render.StringOutput;
import org.olat.modules.video.ui.VideoDisplayController;
import org.olat.modules.video.ui.VideoHelper;

/**
 * The id of a question can contain any character. The HTML ids, the CSS
 * selectors and the markers of the video player use the DOM id, the
 * JavaScript calls escape the id.
 *
 * Initial date: 25 Nov 2026<br>
 * @author gnaegi, https://www.frentix.com
 */
public class VideoDomIdTest {

	private static final String POOL_QUESTION_ID = "Lückentext (A), l'été & co\"<x>0123456789abcdef";

	@Test
	public void safeIdsAreKept() {
		String uuid = UUID.randomUUID().toString();
		Assert.assertEquals(uuid, VideoHelper.toDomId(uuid));
		Assert.assertEquals("sc0123456789abcdef", VideoHelper.toDomId("sc0123456789abcdef"));
		Assert.assertEquals("c_-1234_5678", VideoHelper.toDomId("c_-1234_5678"));
		Assert.assertEquals("selection-12", VideoHelper.toDomId("selection-12"));
		Assert.assertEquals("", VideoHelper.toDomId(null));
	}

	@Test
	public void otherIdsAreHashed() {
		String domId = VideoHelper.toDomId(POOL_QUESTION_ID);
		Assert.assertTrue(domId, domId.matches("h_[0-9a-f]{32}"));
		Assert.assertEquals(domId, VideoHelper.toDomId(POOL_QUESTION_ID));
		Assert.assertNotEquals(domId, VideoHelper.toDomId(POOL_QUESTION_ID + "1"));
		Assert.assertTrue(VideoHelper.toDomId("q1,q2").matches("h_[0-9a-f]{32}"));
		Assert.assertTrue(VideoHelper.toDomId("x'};alert(1);//").matches("h_[0-9a-f]{32}"));
		Assert.assertTrue(VideoHelper.toDomId("").matches("h_[0-9a-f]{32}"));
	}

	/**
	 * The video player sends the ids of the markers separated by a comma.
	 */
	@Test
	public void markerUsesDomId() {
		VideoDisplayController.Marker marker = new VideoDisplayController.Marker(POOL_QUESTION_ID, "o_video_marker_lightblue",
				10l, "start", true, null);
		Assert.assertEquals(VideoHelper.toDomId(POOL_QUESTION_ID), marker.getId());
		Assert.assertFalse(marker.getId().contains(","));
	}

	@Test
	public void escapeJavaScriptInAttribute() {
		String escaped = TimelineRenderer.escapeJavaScriptInAttribute(POOL_QUESTION_ID);
		Assert.assertEquals("L\\u00FCckentext (A), l\\'\\u00E9t\\u00E9 &amp; co\\&quot;&lt;x&gt;0123456789abcdef", escaped);
		Assert.assertFalse(escaped.contains("\""));
		Assert.assertFalse(escaped.contains("<"));
		Assert.assertEquals("", TimelineRenderer.escapeJavaScriptInAttribute(null));
	}

	/**
	 * Verifies that timeline event text is rendered safely according to event type.
	 *
	 * Annotation events are allowed to preserve permitted markup while filtering unsafe
	 * attributes, and plain-text timeline events escape hostile HTML so tags are shown
	 * as text rather than interpreted as markup.
	 */
	@Test
	public void timelineEscapesPlainTextButFiltersAnnotations() {
		String hostile = "<b>bold</b><img src=x onerror=alert(1)>";

		StringOutput annotation = new StringOutput();
		TimelineRenderer.appendEventText(annotation, TimelineEventType.ANNOTATION, hostile);
		Assert.assertTrue(annotation.toString(), annotation.toString().contains("<b>bold</b>"));
		Assert.assertFalse(annotation.toString(), annotation.toString().contains("onerror"));

		for (TimelineEventType type : new TimelineEventType[] { TimelineEventType.CHAPTER, TimelineEventType.SEGMENT,
				TimelineEventType.CORRECT, TimelineEventType.INCORRECT }) {
			StringOutput plainText = new StringOutput();
			TimelineRenderer.appendEventText(plainText, type, hostile);
			String rendered = plainText.toString();
			Assert.assertFalse(type.name() + ": " + rendered, rendered.contains("<b>"));
			Assert.assertFalse(type.name() + ": " + rendered, rendered.contains("<img"));
			Assert.assertTrue(type.name() + ": " + rendered, rendered.contains("&lt;b&gt;bold&lt;/b&gt;"));
		}
	}
}
