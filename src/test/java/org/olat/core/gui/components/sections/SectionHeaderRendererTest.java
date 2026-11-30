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
package org.olat.core.gui.components.sections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.StringWriter;

import org.apache.velocity.VelocityContext;
import org.apache.velocity.app.VelocityEngine;
import org.junit.Test;
import org.olat.core.gui.components.sections.SectionHeaderRenderer.Level;
import org.olat.core.gui.render.Renderer;
import org.olat.core.gui.render.StringOutput;
import org.olat.core.gui.render.velocity.VelocityRenderDecorator;
import org.olat.core.gui.translator.Translator;

/**
 *
 * Initial date: 21 Nov 2026<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class SectionHeaderRendererTest {

	@Test
	public void shouldRenderDefaultLevelAsBefore() {
		String html = render(Level.TITLE, true, false);

		assertThat(html)
				.startsWith("<h4 class=\"o_section_title o_section_toggle o_link_plain collapsed\" id=\"sec_toggle\"")
				.endsWith("</span></h4>")
				.contains("aria-controls=\"sec\"")
				.contains("aria-expanded=\"false\"")
				.contains("<span id=\"sec_togglerLabel\" class=\"sr-only\">details.expand</span>");
		// the explicit default level renders the same markup
		assertThat(render(Level.TITLE, SectionHeaderRenderer.DEFAULT_HEADING_LEVEL, true, false)).isEqualTo(html);
	}

	@Test
	public void shouldRenderHeadingLevel() {
		String html = render(Level.TITLE, 3, true, true);

		assertThat(html)
				.startsWith("<h3 class=\"o_section_title h4 o_section_toggle o_link_plain\" id=\"sec_toggle\"")
				.endsWith("</span></h3>")
				.contains("aria-expanded=\"true\"")
				.contains("o_icon_close_togglebox")
				.contains("<span id=\"sec_togglerLabel\" class=\"sr-only\">details.collapse</span>");

		assertThat(render(Level.TITLE, 2, false, false))
				.isEqualTo("<h2 class=\"o_section_title h4\"><span class=\"o_section_title_text\">Title &amp; more</span></h2>");
		assertThat(render(Level.TITLE, 6, false, false)).startsWith("<h6 class=\"o_section_title h4\">");
	}

	@Test
	public void shouldFallBackToDefaultLevel() {
		String html = render(Level.TITLE, false, false);

		assertThat(render(Level.TITLE, 1, false, false)).isEqualTo(html);
		assertThat(render(Level.TITLE, 7, false, false)).isEqualTo(html);
		assertThat(render(Level.TITLE, 0, false, false)).isEqualTo(html);
		assertThat(render(Level.TITLE, -1, false, false)).isEqualTo(html);
	}

	@Test
	public void shouldIgnoreHeadingLevelForSubTitle() {
		String html = render(Level.SUB_TITLE, true, false);

		assertThat(html).startsWith("<div class=\"o_section_sub_title o_section_toggle");
		assertThat(render(Level.SUB_TITLE, 3, true, false)).isEqualTo(html);
	}

	/**
	 * Velocity selects the overload with the heading level for a number and
	 * the one with the sub-title flag for a boolean.
	 */
	@Test
	public void velocityShouldResolveOverloads() {
		Renderer renderer = mock(Renderer.class, RETURNS_DEEP_STUBS);
		Translator translator = translator();
		when(renderer.getTranslator()).thenReturn(translator);
		VelocityRenderDecorator decorator = new VelocityRenderDecorator(renderer, null, new StringOutput());

		VelocityEngine engine = new VelocityEngine();
		engine.init();
		VelocityContext context = new VelocityContext();
		context.put("r", decorator);
		StringWriter writer = new StringWriter();
		engine.evaluate(context, writer, "sectionHeader",
				"$r.sectionHeader(\"a\", \"Title\", 3, true, false)|$r.sectionHeader(\"b\", \"Title\", false, true, false)|$r.sectionHeader(\"c\", \"Title\", true, false, false)");

		String[] html = writer.toString().split("\\|");
		assertThat(html[0]).startsWith("<h3 class=\"o_section_title h4 o_section_toggle").endsWith("</h3>");
		assertThat(html[1]).startsWith("<h4 class=\"o_section_title o_section_toggle").endsWith("</h4>");
		assertThat(html[2]).startsWith("<div class=\"o_section_sub_title\">").endsWith("</div>");
	}

	private String render(Level level, boolean collapsible, boolean expanded) {
		StringOutput sb = new StringOutput();
		SectionHeaderRenderer.render(sb, "sec", "Title & more", level, collapsible, expanded, translator());
		return sb.toString();
	}

	private String render(Level level, int headingLevel, boolean collapsible, boolean expanded) {
		StringOutput sb = new StringOutput();
		SectionHeaderRenderer.render(sb, "sec", "Title & more", level, headingLevel, collapsible, expanded, translator());
		return sb.toString();
	}

	private Translator translator() {
		Translator translator = mock(Translator.class);
		when(translator.translate(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
		return translator;
	}
}
