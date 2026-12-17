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
package org.olat.modules.commtrainer.ui;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.Test;
import org.olat.modules.commtrainer.manager.CommTrainerEmailQuote;
import org.olat.modules.commtrainer.manager.CommTrainerInputValidator;
import org.olat.modules.commtrainer.model.CommTrainerMedium;

/**
 * The body of the reply dialog starts with two empty lines above the quote.
 * The text area renders its value right after the start tag, and the HTML
 * parser drops one line break there: the value for the text area has one
 * line break more. Leading empty lines are no text of the Learner.
 *
 * Initial date: 2026-11-21<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerEmailComposeControllerTest {

	private static final String ATTRIBUTION = "Am 21.11.2026 um 10:50 schrieb Nicola Graf:";
	private static final String PREFILL = CommTrainerEmailQuote.quote(ATTRIBUTION, "Guten Tag\n\nWeshalb?");

	/**
	 * @return The text that the browser shows for the value of the text area:
	 *         without one line break right after the start tag
	 */
	private static String shownByBrowser(String value) {
		return value.startsWith("\n") ? value.substring(1) : value;
	}

	@Test
	public void textareaValue_prefillShowsTwoEmptyLines() {
		assertThat(PREFILL).startsWith("\n\n" + ATTRIBUTION);
		String value = CommTrainerEmailComposeController.textareaValue(PREFILL);
		assertThat(value).isEqualTo("\n" + PREFILL);
		assertThat(shownByBrowser(value)).isEqualTo(PREFILL).startsWith("\n\nAm ");
	}

	@Test
	public void textareaValue_textWithoutLeadingLineBreakUnchanged() {
		assertThat(CommTrainerEmailComposeController.textareaValue(null)).isEmpty();
		assertThat(CommTrainerEmailComposeController.textareaValue("")).isEmpty();
		String text = "Guten Tag Nicola Graf\n\n" + ATTRIBUTION + "\n> Weshalb?";
		assertThat(CommTrainerEmailComposeController.textareaValue(text)).isEqualTo(text);
		assertThat(CommTrainerEmailComposeController.textareaValue("\r\nText")).isEqualTo("\n\r\nText");
	}

	/**
	 * A redraw after an error shows the text as the browser sent it: the value
	 * gets the line break again that the parser drops.
	 */
	@Test
	public void textareaValue_redrawKeepsLeadingEmptyLines() {
		String posted = PREFILL;
		assertThat(shownByBrowser(CommTrainerEmailComposeController.textareaValue(posted))).isEqualTo(posted);
	}

	/**
	 * An untouched dialog has no text of the Learner: the empty lines, the
	 * attribution line and the quote count as nothing, also with the extra
	 * line break of the value.
	 */
	@Test
	public void untouchedDialog_emptyBody() {
		for (String body : new String[] { PREFILL, CommTrainerEmailComposeController.textareaValue(PREFILL) }) {
			String compacted = CommTrainerEmailQuote.compact(CommTrainerInputValidator.cleanText(body), ATTRIBUTION);
			assertThat(compacted).isEmpty();
			assertThat(CommTrainerRunController.validateInput(CommTrainerInputValidator.limits(CommTrainerMedium.EMAIL, 2000, 3000), "Re: Pilot", compacted).textError())
				.isEqualTo(CommTrainerInputValidator.ERROR_EMPTY);
		}
	}

	@Test
	public void textAboveQuote_isTheBody() {
		String body = "Guten Tag Nicola Graf" + PREFILL;
		assertThat(CommTrainerEmailQuote.compact(CommTrainerInputValidator.cleanText(body), ATTRIBUTION))
			.isEqualTo("Guten Tag Nicola Graf");
		assertThat(CommTrainerEmailQuote.ownText(body)).isEqualTo("Guten Tag Nicola Graf\n\n" + ATTRIBUTION);
	}
}
