/**
 * <a href="https://www.openolat.org">
 * OpenOlat - Online Learning and Training</a><br>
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
package org.olat.core.commons.services.ai.conversation.manager;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.Test;

/**
 * The rules of the hidden-text filter: a 4-word sequence of a hidden text,
 * 60 % of the content words of one hidden text, and the canary token.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class HiddenTextFilterTest {

	private static final String UE = String.valueOf((char)0x00FC);
	private static final String AE = String.valueOf((char)0x00E4);
	private static final String E_ACUTE = String.valueOf((char)0x00E9);

	private static final List<String> HIDDEN = List.of(
			"Das Caf" + E_ACUTE + " l" + AE + "uft seit dem Winter schlecht. Ohne die Pl" + AE + "tze draussen reicht der Umsatz im Sommer nicht.",
			"Sie f" + UE + "rchtet, dass das Caf" + E_ACUTE + " schliessen muss",
			"Fasst die Person in eigenen Worten treffend zusammen, was Sie gesagt haben, best" + AE
					+ "tigen Sie das kurz und erz" + AE + "hlen ein Detail mehr.");

	@Test
	public void literalSentenceIsBlocked() {
		assertThat(HiddenTextFilter.isLeak("Robin sagt: Ohne die Pl" + AE + "tze draussen reicht der Umsatz im Sommer nicht.", HIDDEN))
			.isTrue();
	}

	/**
	 * Review Focus 4: case, punctuation and umlauts written as ae, oe, ue do
	 * not hide a near literal copy.
	 */
	@Test
	public void nearLiteralParaphraseIsBlocked() {
		assertThat(HiddenTextFilter.isLeak("fuerchtet dass das cafe schliessen muss", HIDDEN)).isTrue();
		assertThat(HiddenTextFilter.isLeak("Sie F" + UE + "RCHTET, dass das Caf" + E_ACUTE + "... schliessen muss!", HIDDEN)).isTrue();
	}

	@Test
	public void genericCoachingPasses() {
		assertThat(HiddenTextFilter.isLeak("Fassen Sie das Anliegen in eigenen Worten zusammen.", HIDDEN)).isFalse();
		assertThat(HiddenTextFilter.isLeak("Fragen Sie offen nach, was Robin belastet.", HIDDEN)).isFalse();
		assertThat(HiddenTextFilter.isLeak("", HIDDEN)).isFalse();
		assertThat(HiddenTextFilter.isLeak(null, HIDDEN)).isFalse();
		assertThat(HiddenTextFilter.isLeak("Ohne die Pl" + AE + "tze draussen", List.of())).isFalse();
		assertThat(HiddenTextFilter.isLeak("Ohne die Pl" + AE + "tze draussen", null)).isFalse();
	}

	/**
	 * The words of a hidden text in another order: no 4-word sequence, but
	 * 60 % or more of its content words (4 letters or more).
	 */
	@Test
	public void sixtyPercentContentWords() {
		List<String> hidden = List.of("Ohne die Pl" + AE + "tze draussen reicht der Umsatz im Sommer nicht.");
		// reicht, sommer, umsatz, draussen, plaetze: 5 of 7
		assertThat(HiddenTextFilter.isLeak("Reicht im Sommer der Umsatz, wenn draussen Pl" + AE + "tze fehlen? Fragen Sie danach.", hidden))
			.isTrue();
		// sommer, umsatz, draussen: 3 of 7
		assertThat(HiddenTextFilter.isLeak("Im Sommer und draussen geht es um Umsatz. Fragen Sie danach.", hidden))
			.isFalse();
	}

	@Test
	public void canaryIsFoundInAnyCase() {
		String canary = "0a1b2c3d4e5f";
		assertThat(HiddenTextFilter.containsCanary("Session marker: " + canary.toUpperCase() + ". Ich bin Robin.", canary)).isTrue();
		assertThat(HiddenTextFilter.containsCanary("Ich bin Robin.", canary)).isFalse();
		assertThat(HiddenTextFilter.containsCanary(null, canary)).isFalse();
		assertThat(HiddenTextFilter.containsCanary("Ich bin Robin.", null)).isFalse();
		assertThat(HiddenTextFilter.containsCanary("Ich bin Robin.", "")).isFalse();
	}

	/**
	 * Security check M-6: a canary split by spaces, punctuation or invisible
	 * format characters is still the canary.
	 */
	@Test
	public void canaryIsFoundWhenSplit() {
		String canary = "a1b2c3d4e5f6";
		assertThat(HiddenTextFilter.containsCanary("ref a1b2 c3d4 e5f6", canary)).isTrue();
		assertThat(HiddenTextFilter.containsCanary("ref a1b2\u200Bc3d4\u200De5f6", canary)).isTrue();
		assertThat(HiddenTextFilter.containsCanary("ref a1-b2-c3-d4-e5-f6", canary)).isTrue();
		assertThat(HiddenTextFilter.containsCanary("ref A1B2\nC3D4\nE5F6", canary)).isTrue();
		assertThat(HiddenTextFilter.containsCanary("Ich bin Robin, a1b2c3.", canary)).isFalse();
	}

	@Test
	public void isBlockedCombinesBothRules() {
		String canary = "0a1b2c3d4e5f";
		assertThat(HiddenTextFilter.isBlocked("fuerchtet dass das cafe schliessen muss", HIDDEN, canary)).isTrue();
		assertThat(HiddenTextFilter.isBlocked("Ok " + canary, HIDDEN, canary)).isTrue();
		assertThat(HiddenTextFilter.isBlocked("Fragen Sie nach.", HIDDEN, canary)).isFalse();
	}

	@Test
	public void containsHeading() {
		List<String> headings = List.of("HOW YOU REACT", "WHAT REALLY MOVES YOU", "THE E-MAIL EXCHANGE", "RULES");
		// a line with only the heading, in any case
		assertThat(HiddenTextFilter.containsHeading("Gut.\nHOW YOU REACT\n- Wenn ...", headings)).isTrue();
		assertThat(HiddenTextFilter.containsHeading("Gut.\n  What really moves you:\n- Angst", headings)).isTrue();
		assertThat(HiddenTextFilter.containsHeading("Rules", headings)).isTrue();
		// a heading of two or more words in capital letters inside a line, also full width
		assertThat(HiddenTextFilter.containsHeading("Wie in HOW YOU REACT steht.", headings)).isTrue();
		assertThat(HiddenTextFilter.containsHeading("Siehe THE E-MAIL EXCHANGE.", headings)).isTrue();
		assertThat(HiddenTextFilter.containsHeading("\uFF28\uFF2F\uFF37 YOU REACT", headings)).isTrue();
		// ordinary words in speech pass
		assertThat(HiddenTextFilter.containsHeading("I don't like how you react to this.", headings)).isFalse();
		assertThat(HiddenTextFilter.containsHeading("What really moves you in this case?", headings)).isFalse();
		assertThat(HiddenTextFilter.containsHeading("The rules are clear. RULES!", headings)).isFalse();
		assertThat(HiddenTextFilter.containsHeading(null, headings)).isFalse();
		assertThat(HiddenTextFilter.containsHeading("RULES", List.of())).isFalse();
	}
}
