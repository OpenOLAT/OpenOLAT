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
 * frentix GmbH, https://www.frentix.com
 * <p>
 */
package org.olat.core.commons.services.ai.conversation.manager;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.Test;
import org.olat.core.commons.services.ai.conversation.manager.QuoteVerifier.Passage;
import org.olat.core.commons.services.ai.conversation.manager.QuoteVerifier.Quote;

/**
 * The helpers of the quote check. Moved from
 * <code>CommTrainerEvaluationParserTest</code>; the checks of whole
 * evaluations stay there.
 *
 * Initial date: 2026-11-30<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class QuoteVerifierTest {

	private static final String OPEN_GUILLEMET = String.valueOf((char)0x00AB);
	private static final String CLOSE_GUILLEMET = String.valueOf((char)0x00BB);
	private static final String UE = String.valueOf((char)0x00FC);
	/** Learner e-mail 1 of Test B, one block with "LG" at the end */
	private static final String TEST_B_EMAIL_1 = "Hallo Nicola, wie schon an der Kadersitzung gesagt, mein Team ist total "
			+ UE + "berlastet und wir kommen mit den Antr" + (char)0x00E4 + "gen nicht mehr nach, die Leute rufen dauernd an "
			+ "und wir haben ja auch noch die ganzen Abkl" + (char)0x00E4 + "rungen mit den Ausgleichskassen und die Revisionen, "
			+ "deshalb brauchen wir einfach Ruhe am Vormittag, das sollte f" + UE + "r den Kundendienst ja kein grosses Problem "
			+ "sein, ihr habt ja eh das Telefon und die Amtsleitung findet die Idee auch gut. Wir wollen das ab Februar so machen. LG";

	@Test
	public void quoteVariants_secondVariantOnlyWithTransportMarks() {
		assertThat(QuoteVerifier.quoteVariants("Guten Tag")).containsExactly("guten tag");
		assertThat(QuoteVerifier.quoteVariants("a | b")).containsExactly("a | b", "a b");
		assertThat(QuoteVerifier.quoteVariants("Betreff: Re: X")).containsExactly("betreff: re: x", "re: x");
		// a pipe inside a word is text of the Learner
		assertThat(QuoteVerifier.quoteVariants("a|b")).containsExactly("a|b");
		assertThat(QuoteVerifier.quoteVariants(null)).isEmpty();
		assertThat(QuoteVerifier.quoteVariants(" | ")).containsExactly("|");
		assertThat(QuoteVerifier.quoteVariants("  ")).isEmpty();
	}

	@Test
	public void limitWords_cutsAfterWholeSentencesOrWithEllipsis() {
		String ten = "eins zwei drei vier fuenf sechs sieben acht neun zehn";
		assertThat(QuoteVerifier.limitWords(ten)).isEqualTo(ten);
		String exactLimit = ten + " " + ten + " a b c d e";
		assertThat(QuoteVerifier.limitWords(exactLimit)).isEqualTo(exactLimit);
		// two sentences within the limit, the third goes over it
		String twoSentences = "Satz eins ist kurz. Satz zwei ist auch " + OPEN_GUILLEMET + "kurz." + CLOSE_GUILLEMET;
		String sentences = twoSentences + " Dann " + ten + " " + ten + ".";
		assertThat(QuoteVerifier.limitWords(sentences)).isEqualTo(twoSentences);
		// one sentence over the limit: the first 25 words and an ellipsis
		String oneSentence = ten + " " + ten + " " + ten + ".";
		assertThat(QuoteVerifier.limitWords(oneSentence))
			.isEqualTo(ten + " " + ten + " eins zwei drei vier fuenf " + (char)0x2026);
		assertThat(QuoteVerifier.QUOTE_MAX_WORDS).isEqualTo(25);
	}

	/**
	 * QA finding (third run): a trimmed quote ended at "erst am 2.". The
	 * period of a date, an ordinal number or an abbreviation ends no
	 * sentence.
	 */
	@Test
	public void limitWords_datesOrdinalsAndAbbreviationsEndNoSentence() {
		String march = "M" + (char)0x00E4 + "rz";
		String quote = "Ich schlage vor, dass der Pilot wegen der unbesetzten Stelle erst am 2. " + march
				+ " beginnt und bis Ende April dauert, und dass mein Team alle R" + UE
				+ "ckrufe am gleichen Tag ab 13.30 Uhr " + UE + "bernimmt.";
		assertThat(QuoteVerifier.limitWords(quote)).isEqualTo("Ich schlage vor, dass der Pilot wegen der "
				+ "unbesetzten Stelle erst am 2. " + march + " beginnt und bis Ende April dauert, und dass mein Team alle "
				+ (char)0x2026);
		String abbreviations = "Wir k" + (char)0x00F6 + "nnten z. B. am Dienstag bzw. Donnerstag beginnen. "
				+ "Die Anrufe gehen dann an Fr. Graf, Nr. 12, und mein Team ruft ab 13.30 Uhr zur" + UE + "ck, wie besprochen.";
		assertThat(QuoteVerifier.limitWords(abbreviations))
			.isEqualTo("Wir k" + (char)0x00F6 + "nnten z. B. am Dienstag bzw. Donnerstag beginnen.");

		assertThat(QuoteVerifier.endsSentence("2.", march)).isFalse();
		assertThat(QuoteVerifier.endsSentence("13.", "Februar")).isFalse();
		assertThat(QuoteVerifier.endsSentence("1.", "May")).isFalse();
		assertThat(QuoteVerifier.endsSentence("2.", "und")).isFalse();
		assertThat(QuoteVerifier.endsSentence("z.", "B.")).isFalse();
		assertThat(QuoteVerifier.endsSentence("B.", "Die")).isFalse();
		assertThat(QuoteVerifier.endsSentence("z.B.", "Die")).isFalse();
		assertThat(QuoteVerifier.endsSentence("bzw.", "Donnerstag")).isFalse();
		assertThat(QuoteVerifier.endsSentence("usw.", "am")).isFalse();
		assertThat(QuoteVerifier.endsSentence("Nr.", "5")).isFalse();
		assertThat(QuoteVerifier.endsSentence("13.30", "Uhr")).isFalse();
		// real sentence ends: a number before a word that is no month, a word, "!" and "?"
		assertThat(QuoteVerifier.endsSentence("11.", "K" + UE + "rzere")).isTrue();
		assertThat(QuoteVerifier.endsSentence("Uhr.", "Danach")).isTrue();
		assertThat(QuoteVerifier.endsSentence("kurz." + CLOSE_GUILLEMET, "Dann")).isTrue();
		assertThat(QuoteVerifier.endsSentence("Pilot.", null)).isTrue();
		assertThat(QuoteVerifier.endsSentence("wirklich?", "ja")).isTrue();
		assertThat(QuoteVerifier.endsSentence("Pilot", "Dann")).isFalse();
	}

	@Test
	public void withoutSalutationLine_onlyForTheWholeSalutationLineOfAnEmail() {
		Passage email = new Passage(2, "Hallo Nicola\n\nIch verstehe nicht ganz, wo das Problem ist.", "Re: Pilot Fokuszeit");
		assertThat(QuoteVerifier.withoutSalutationLine("Hallo Nicola Ich verstehe nicht ganz", email))
			.isEqualTo("Ich verstehe nicht ganz");
		// a chat turn has no salutation line
		Passage chat = new Passage(2, "Hallo Robin\nIch verstehe dich.", null);
		assertThat(QuoteVerifier.withoutSalutationLine("Hallo Robin Ich verstehe dich.", chat))
			.isEqualTo("Hallo Robin Ich verstehe dich.");
		// an e-mail as one block: its first line is text
		Passage block = new Passage(2, TEST_B_EMAIL_1, "Re: Pilot Fokuszeit");
		assertThat(QuoteVerifier.withoutSalutationLine("Hallo Nicola, wie schon an der Kadersitzung gesagt", block))
			.isEqualTo("Hallo Nicola, wie schon an der Kadersitzung gesagt");
		assertThat(QuoteVerifier.withoutSalutationLine("x", null)).isEqualTo("x");
	}

	@Test
	public void verifyQuotes_correctsTheTurnAndDropsADuplicatePassage() {
		List<Passage> passages = List.of(new Passage(2, "Das klingt nach viel Frust.", null),
				new Passage(4, "Was ist Ihnen jetzt am wichtigsten?", null));
		List<Quote> quotes = QuoteVerifier.verifyQuotes(List.of(new Quote("\"viel Frust\"", Integer.valueOf(4), false),
				new Quote("viel frust", null, false), new Quote("nicht geschrieben", Integer.valueOf(2), false)), passages);
		assertThat(quotes).containsExactly(new Quote("viel Frust", Integer.valueOf(2), true),
				new Quote("nicht geschrieben", null, false));
	}
	/**
	 * Final review M3, second case: the Learner wrote a spaced dash, the
	 * dash removal of the model text made a comma or a hyphen of it. A quote
	 * that starts or ends at the dash is verified.
	 */
	@Test
	public void spacedDashMatches() {
		String enDash = String.valueOf((char)0x2013);
		List<Passage> passages = List.of(new Passage(2, "Ich verstehe " + enDash + " das ist schwer f" + UE + "r Sie.", null));
		assertThat(QuoteVerifier.verifyQuotes(List.of(new Quote("- das ist schwer f" + UE + "r Sie", null, false)), passages))
			.extracting(Quote::verified).containsExactly(true);
		assertThat(QuoteVerifier.verifyQuotes(List.of(new Quote("Ich verstehe, das ist schwer", null, false)), passages))
			.extracting(Quote::verified).containsExactly(true);
		assertThat(QuoteVerifier.verifyQuotes(List.of(new Quote("Ich verstehe -", null, false)), passages))
			.extracting(Quote::verified).containsExactly(true);
	}

	/**
	 * Final review M3, third case: the Learner types "fuer", the model
	 * writes the umlaut. Both forms fold to the same text.
	 */
	@Test
	public void umlautFoldMatches() {
		List<Passage> passages = List.of(new Passage(2, "Das ist fuer Sie sicher aergerlich.", null));
		assertThat(QuoteVerifier.verifyQuotes(List.of(new Quote("f" + UE + "r Sie sicher " + (char)0x00E4 + "rgerlich", null, false)), passages))
			.extracting(Quote::verified).containsExactly(true);
		List<Passage> umlauts = List.of(new Passage(2, "Das ist f" + UE + "r Sie sicher " + (char)0x00C4 + "rgerlich.", null));
		assertThat(QuoteVerifier.verifyQuotes(List.of(new Quote("fuer Sie sicher Aergerlich", null, false)), umlauts))
			.extracting(Quote::verified).containsExactly(true);
	}
}
