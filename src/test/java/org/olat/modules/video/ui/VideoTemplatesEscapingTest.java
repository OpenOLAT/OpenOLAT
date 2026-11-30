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
package org.olat.modules.video.ui;

import java.io.StringWriter;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import org.apache.velocity.Template;
import org.apache.velocity.VelocityContext;
import org.apache.velocity.app.VelocityEngine;
import org.apache.velocity.runtime.RuntimeConstants;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;
import org.olat.core.gui.render.velocity.VelocityModule;
import org.olat.core.util.Formatter;
import org.olat.core.util.StringHelper;
import org.olat.course.nodes.video.VideoRunController.RuntimeSegment;
import org.olat.course.nodes.videotask.ui.VideoTaskDisplayController.Category;
import org.olat.course.nodes.videotask.ui.VideoTaskDisplayController.Segment;
import org.olat.course.nodes.videotask.ui.VideoTaskDisplayController.SegmentMarker;
import org.olat.modules.video.model.VideoSegmentCategoryImpl;
import org.olat.modules.video.model.VideoSegmentImpl;

/**
 * The label and the title of a segment category come from the XML file of
 * the video, which can be imported. The templates escape them.
 *
 * Initial date: 25 Nov 2026<br>
 * @author gnaegi, https://www.frentix.com
 */
public class VideoTemplatesEscapingTest {

	private static final String HOSTILE_LABEL = "<img src=x onerror=alert(1)>\"'";
	private static final String HOSTILE_TITLE = "<b>Title</b>";
	private static final String HOSTILE_URL = "https://example.org/a\"'><script>alert(1)</script>";

	private static VelocityEngine engine;

	@BeforeClass
	public static void initEngine() {
		Properties p = new Properties();
		p.setProperty(RuntimeConstants.INPUT_ENCODING, VelocityModule.getInputEncoding());
		p.setProperty(RuntimeConstants.RESOURCE_LOADERS, "file, classpath");
		p.setProperty("resource.loader.file.class", "org.apache.velocity.runtime.resource.loader.FileResourceLoader");
		p.setProperty(RuntimeConstants.FILE_RESOURCE_LOADER_PATH, "src/main/java");
		p.setProperty(RuntimeConstants.FILE_RESOURCE_LOADER_CACHE, "false");
		p.setProperty("resource.loader.classpath.class", "org.apache.velocity.runtime.resource.loader.ClasspathResourceLoader");
		p.setProperty("resource.loader.classpath.cache", "false");
		p.setProperty(RuntimeConstants.VM_LIBRARY, "velocity/olat_velocimacros.vm");
		p.setProperty(RuntimeConstants.VM_LIBRARY_AUTORELOAD, "false");
		engine = new VelocityEngine();
		engine.init(p);
	}

	@Test
	public void displaySegments() {
		VelocityContext context = context();
		context.put("segments", List.of(runtimeSegment()));
		String html = render("org/olat/modules/video/ui/segment/_content/display_segments.html", context);

		assertNoHostileMarkup(html);
		assertTooltipEscapedTwice(html);
		Assert.assertTrue(html.contains("<span>&lt;img src=x onerror=alert(1)&gt;&quot;'</span>"));
	}

	@Test
	public void segmentLayer() {
		VelocityContext context = context();
		context.put("segments", List.of(runtimeSegment()));
		String html = render("org/olat/modules/video/ui/editor/_content/segment_layer.html", context);

		assertNoHostileMarkup(html);
		assertTooltipEscapedTwice(html);
		Assert.assertTrue(html.contains("<span>&lt;img src=x onerror=alert(1)&gt;&quot;'</span>"));
	}

	@Test
	public void segmentCategory() {
		VideoSegmentCategoryImpl category = category();
		category.setId("x'\"");
		VelocityContext context = context();
		context.put("categoriesAvailable", Boolean.TRUE);
		context.put("categories", List.of(category));
		context.put("categoryUsedCounts", Map.of(category.getId(), Long.valueOf(1)));
		context.put("categoryId", category.getId());
		String html = render("org/olat/modules/video/ui/editor/_content/segment_category.html", context);

		assertNoHostileMarkup(html);
		Assert.assertTrue(html.contains("'categoryId','x\\'\\&quot;'"));
		Assert.assertTrue(html.contains("&lt;img src=x onerror=alert(1)&gt;&quot;': &lt;b&gt;Title&lt;/b&gt; (1)"));
	}

	@Test
	public void videoTaskSegments() {
		VideoSegmentCategoryImpl category = category();
		category.setId("x'\"");
		VideoSegmentImpl segment = segment();
		VelocityContext context = context();
		context.put("categories", List.of(new Category(category)));
		context.put("segments", List.of(Segment.valueOf(segment, category, 100000l)));
		context.put("segmentsSelections", List.of(SegmentMarker.valueOfAssign(null, category, "o_videotask_correct",
				segment, 100000l, "10s", true)));
		context.put("showTooltips", Boolean.TRUE);
		String html = render("org/olat/course/nodes/videotask/ui/_content/display_segments.html", context);

		assertNoHostileMarkup(html);
		assertTooltipEscapedTwice(html);
		Assert.assertTrue(html.contains("'category-id','x\\'\\&quot;'"));
		Assert.assertTrue(html.contains("<span>&lt;img src=x onerror=alert(1)&gt;&quot;'</span>"));
	}

	@Test
	public void videoTaskRun() {
		VideoSegmentCategoryImpl category = category();
		VelocityContext context = context();
		context.put("segmentCategories", List.of(new Category(category)));
		String html = render("org/olat/course/nodes/videotask/ui/_content/run.html", context);

		assertNoHostileMarkup(html);
		Assert.assertTrue(html, html.contains("&lt;img src=x onerror=alert(1)&gt;&quot;': &lt;b&gt;Title&lt;/b&gt;"));
	}

	/**
	 * The media URL of an audio/video player (e.g. the URL of an imported
	 * comment, see CommentLayerController/CommentController) is rendered in
	 * a HTML attribute and twice in a JavaScript string: all three escaped.
	 * A JS-string context only needs to be safe against breaking out of the
	 * JS string (quotes escaped); it does not need to be free of "<script>",
	 * which is why HTML-breakout markup is checked only in the HTML attribute.
	 */
	@Test
	public void audioPlayer() {
		VelocityContext context = context();
		context.put("nanoo", Boolean.FALSE);
		context.put("contentType", "audio/mp3");
		context.put("mediaUrl", HOSTILE_URL);
		context.put("mediaTitle", HOSTILE_TITLE);
		context.put("showVisualizer", Boolean.TRUE);
		context.put("smallAudioCanvas", Boolean.FALSE);
		context.put("autoplay", Boolean.FALSE);
		context.put("passPlayerEventsToParent", Boolean.FALSE);
		context.put("minimalControls", Boolean.FALSE);
		String html = render("org/olat/core/commons/services/video/ui/_content/video_audio_player.html", context);

		Assert.assertFalse(html, html.contains("<script>alert(1)</script>\""));
		Assert.assertTrue(html, html.contains("src=\"" + StringHelper.escapeHtml(HOSTILE_URL) + "\" title=\"" + StringHelper.escapeHtml(HOSTILE_TITLE) + "\""));
		Assert.assertTrue(html, html.contains("audioUrl: '" + StringHelper.escapeJavaScript(HOSTILE_URL) + "'"));

		VelocityContext nanooContext = context();
		nanooContext.put("nanoo", Boolean.TRUE);
		nanooContext.put("restrictedUrl", Boolean.FALSE);
		nanooContext.put("mediaUrl", HOSTILE_URL);
		nanooContext.put("mediaServers", "");
		String nanooHtml = render("org/olat/core/commons/services/video/ui/_content/video_audio_player.html", nanooContext);

		Assert.assertTrue(nanooHtml, nanooHtml.contains("insertPlayer('" + StringHelper.escapeJavaScript(HOSTILE_URL) + "'"));
	}

	/**
	 * The license type and the licensor (e.g. a YouTube channel title) are
	 * escaped in the template; the free text is escaped, then linkified, in
	 * VideoLicenseInterceptionController before it reaches the template.
	 */
	@Test
	public void licenseInterceptionPage() {
		String hostileFreetext = "<script>alert(1)</script> see http://example.org/a&b";
		String licenseText = Formatter.formatURLsAsLinks(StringHelper.escapeHtml(hostileFreetext), true);

		VelocityContext context = context();
		context.put("licenseType", HOSTILE_TITLE);
		context.put("licenseText", licenseText);
		context.put("licensor", HOSTILE_LABEL);
		String html = render("org/olat/modules/video/ui/_content/video_license_interception.html", context);

		Assert.assertFalse(html, html.contains("<script>alert(1)"));
		Assert.assertTrue(html, html.contains("<p>" + StringHelper.escapeHtml(HOSTILE_TITLE) + "</p>"));
		Assert.assertTrue(html, html.contains("<p>" + StringHelper.escapeHtml(HOSTILE_LABEL) + "</p>"));
		Assert.assertTrue(html, html.contains("<a href=\"http://example.org/a&amp;b\""));
	}

	/**
	 * The external video URL (author-entered video metadata) is rendered in
	 * a HTML attribute and in a JavaScript string.
	 */
	@Test
	public void videoRun() {
		VelocityContext context = context();
		context.put("layerPanelNames", List.of());
		context.put("externalUrl", HOSTILE_URL);
		context.put("sourceType", "video/mp4");
		context.put("masterTitle", HOSTILE_TITLE);
		context.put("externalUrlOriginal", HOSTILE_URL);
		context.put("duration", "00:00:10");
		String html = render("org/olat/modules/video/ui/_content/video_run.html", context);

		Assert.assertFalse(html, html.contains("<script>alert(1)</script>\""));
		Assert.assertTrue(html, html.contains("src=\"" + StringHelper.escapeHtml(HOSTILE_URL) + "\" title=\""
				+ StringHelper.escapeForHtmlAttribute(HOSTILE_TITLE) + "\""));
		Assert.assertTrue(html, html.contains("'" + StringHelper.escapeJavaScript(HOSTILE_URL) + "'"));
	}

	/**
	 * The user name on the video task play page is rendered raw.
	 */
	@Test
	public void videoTaskPlay() {
		VelocityContext context = context();
		context.put("userFullname", HOSTILE_LABEL);
		context.put("videoElementId", "1");
		String html = render("org/olat/course/nodes/videotask/ui/_content/play.html", context);

		assertNoHostileMarkup(html);
		Assert.assertTrue(html, html.contains("<h3><i class=\"o_icon o_icon_user\"> </i> " + StringHelper.escapeHtml(HOSTILE_LABEL) + "</h3>"));
	}

	private static void assertNoHostileMarkup(String html) {
		Assert.assertFalse(html, html.contains("<img"));
		Assert.assertFalse(html, html.contains("<b>"));
	}

	/**
	 * The tooltip shows the value of the attribute as HTML: the attribute is
	 * escaped twice.
	 */
	private static void assertTooltipEscapedTwice(String html) {
		String labelAndTitle = HOSTILE_LABEL + ": " + HOSTILE_TITLE;
		String expected = "data-label-title=\"" + StringHelper.escapeHtml(StringHelper.escapeHtml(labelAndTitle)) + "\"";
		Assert.assertTrue(html, html.contains(expected));
	}

	private static RuntimeSegment runtimeSegment() {
		return RuntimeSegment.valueOf(category(), segment(), 100000l, "10s");
	}

	private static VideoSegmentCategoryImpl category() {
		VideoSegmentCategoryImpl category = new VideoSegmentCategoryImpl();
		category.setId("2f1a8a46-6c8e-4f4e-9d3e-1b2c3d4e5f60");
		category.setLabel(HOSTILE_LABEL);
		category.setTitle(HOSTILE_TITLE);
		category.setColor("lightblue");
		return category;
	}

	private static VideoSegmentImpl segment() {
		VideoSegmentImpl segment = new VideoSegmentImpl();
		segment.setId("3a2b8a46-6c8e-4f4e-9d3e-1b2c3d4e5f61");
		segment.setBegin(new Date(10000l));
		segment.setDuration(10);
		return segment;
	}

	private static VelocityContext context() {
		VelocityContext context = new VelocityContext();
		context.put("r", new RenderStub());
		context.put("f", new FormStub());
		context.put("videoElementId", "1");
		context.put("segmentsCssClass", "");
		return context;
	}

	private static String render(String path, VelocityContext context) {
		try (StringWriter writer = new StringWriter()) {
			Template template = engine.getTemplate(path);
			template.merge(context, writer);
			return writer.toString();
		} catch (Exception e) {
			throw new AssertionError(e);
		}
	}

	/**
	 * The methods of the render decorator used by the templates.
	 */
	public static class RenderStub {

		public String escapeHtml(String str) {
			return str == null ? "" : StringHelper.escapeHtml(str);
		}

		public String escapeJavaScript(String str) {
			return StringHelper.escapeJavaScript(str);
		}

		public String escapeForHtmlAttribute(String str) {
			return str == null ? "" : StringHelper.escapeForHtmlAttribute(str);
		}

		public boolean isNotNull(Object obj) {
			return obj != null;
		}

		public boolean isFalse(Object obj) {
			return obj instanceof Boolean bool && !bool;
		}

		public String getCId() {
			return "o_c1";
		}

		public String getId(String prefix) {
			return prefix;
		}

		public String staticLink(String uri) {
			return "/static/" + uri;
		}

		public ComponentStub getComponent(String name) {
			return new ComponentStub();
		}

		public String openJavaScriptCommand(String command) {
			return "o_openJsCmd('" + command + "'";
		}

		public String openNoResponseJavaScriptCommand(String command) {
			return "o_openJsCmdNoResp('" + command + "'";
		}

		public boolean isNotEmpty(Object obj) {
			if (obj instanceof Collection<?> collection) {
				return !collection.isEmpty();
			}
			return obj != null && StringHelper.containsNonWhitespace(obj.toString());
		}

		public boolean isTrue(Object obj) {
			return Boolean.TRUE.equals(obj) || "true".equals(obj);
		}

		public boolean available(String name) {
			return false;
		}

		public String render(String name) {
			return "";
		}

		public String translate(String key) {
			return key;
		}
	}

	/**
	 * Stands in for a child component, only its dispatch id is used by the
	 * templates tested here.
	 */
	public static class ComponentStub {

		public long getDispatchID() {
			return 1L;
		}
	}

	/**
	 * The methods of the form decorator used by the templates, the output
	 * has the format of the JavaScript calls of the forms.
	 */
	public static class FormStub {

		public String ffXHREvent(String key, String value) {
			return "o_ffXHREvent('form','dispatch','o_fi1','event','click',true,true,false,true,'" + key + "','" + value + "')";
		}

		public String openFfXHREvent(boolean dirtyCheck, boolean pushState, boolean submit) {
			return "o_ffXHREvent('form','dispatch','o_fi1','event','click'," + dirtyCheck + "," + pushState + "," + submit + ",true";
		}
	}
}
