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
package org.olat.core.commons.services.ai.conversation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.Test;

/**
 * 
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class MarkupFilterTest {

	@Test
	public void textWithoutMarkupPasses() {
		String[] texts = { "3 < 5", "a < b", "x <3", "< 5", "5 > 3", "3<5",
				"Gr\u00FCsse aus Z\u00FCrich, \u00C4rger und \u00D6l",
				"Danke \uD83D\uDE00 \uD83D\uDC4D\uD83C\uDFFD \uD83D\uDC69\u200D\uD83D\uDCBB", "" };
		for (String text : texts) {
			assertThat(MarkupFilter.containsMarkup(text)).as(text).isFalse();
			assertThat(MarkupFilter.removeMarkup(text)).as(text).isSameAs(text);
		}
		assertThat(MarkupFilter.containsMarkup(null)).isFalse();
		assertThat(MarkupFilter.removeMarkup(null)).isNull();
	}

	@Test
	public void markupIsFound() {
		String[] texts = { "<b>fett</b>", "<script>alert(1)", "Text <img src=x onerror=alert(1)>", "</transcript>",
				"<!-- Kommentar -->", "< b>", "a<b", "\uFF1Cb\uFF1E", "\uFF1C/transcript\uFF1E" };
		for (String text : texts) {
			assertThat(MarkupFilter.containsMarkup(text)).as(text).isTrue();
		}
		assertThat(MarkupFilter.find("Hallo <b>Welt</b>")).isEqualTo(new MarkupFilter.Match(6, "<b>"));
		// a tag before an open tag
		assertThat(MarkupFilter.find("<script <i>").text()).isEqualTo("<i>");
	}

	@Test
	public void removeMarkup() {
		assertThat(MarkupFilter.removeMarkup("<b>fett</b> und 3 < 5")).isEqualTo("fett und 3 < 5");
		assertThat(MarkupFilter.removeMarkup("\uFF1Cb\uFF1Efett\uFF1C/b\uFF1E")).isEqualTo("fett");
		assertThat(MarkupFilter.removeMarkup("<script>alert(1)</script>")).isEqualTo("alert(1)");
		assertThat(MarkupFilter.removeMarkup("Hallo <script")).isEqualTo("Hallo script");
		assertThat(MarkupFilter.removeMarkup("&lt;b&gt; bleibt")).isEqualTo("&lt;b&gt; bleibt");
		for (String nested : new String[] { "<<b>b>x", "<<<<<<<b>>>>>>>x", "<</b>b>x" }) {
			assertThat(MarkupFilter.containsMarkup(MarkupFilter.removeMarkup(nested))).as(nested).isFalse();
		}
	}
}
