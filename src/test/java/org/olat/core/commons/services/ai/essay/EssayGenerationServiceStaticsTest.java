/**
 * <a href="https://www.openolat.org">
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
package org.olat.core.commons.services.ai.essay;

import java.util.List;
import java.util.Locale;

import org.olat.core.commons.services.ai.model.MCQuestionData;

import org.junit.Assert;
import org.junit.Test;

/**
 * Tests the cap that keeps the number of generated questions at the
 * number the author requested (OO-10071).
 *
 * Initial date: 1 Dec 2026<br>
 * @author gnaegi, gnaegi@frentix.com, https://www.frentix.com
 */
public class EssayGenerationServiceStaticsTest {

	@Test
	public void firstN_surplusIsCut() {
		Assert.assertEquals(List.of("a"), EssayGenerationService.firstN(List.of("a", "b"), 1));
		Assert.assertEquals(List.of("a", "b"), EssayGenerationService.firstN(List.of("a", "b", "c"), 2));
	}

	@Test
	public void firstN_shorterOrEqualListUnchanged() {
		Assert.assertEquals(List.of("a"), EssayGenerationService.firstN(List.of("a"), 3));
		Assert.assertEquals(List.of("a", "b"), EssayGenerationService.firstN(List.of("a", "b"), 2));
		Assert.assertEquals(List.of(), EssayGenerationService.firstN(List.of(), 2));
	}

	@Test
	public void firstN_nullOrZeroGivesEmptyList() {
		Assert.assertEquals(List.of(), EssayGenerationService.firstN(null, 2));
		Assert.assertEquals(List.of(), EssayGenerationService.firstN(List.of("a"), 0));
	}

	@Test
	public void isNothingGenerated_skippedEssayAndEmptyMcFails() {
		// 0 essays requested, MC leg failed or returned nothing (OO-10071)
		Assert.assertTrue(EssayGenerationService.isNothingGenerated(false, List.of(), List.of()));
		Assert.assertTrue(EssayGenerationService.isNothingGenerated(false, null, null));
	}

	@Test
	public void isNothingGenerated_bothLegsSkippedIsNoFailure() {
		Assert.assertFalse(EssayGenerationService.isNothingGenerated(true, List.of(), List.of()));
	}

	@Test
	public void isNothingGenerated_anyQuestionIsNoFailure() {
		Assert.assertFalse(EssayGenerationService.isNothingGenerated(false, List.of(),
				List.of(new MCQuestionData())));
	}

	@Test
	public void resolveContentLanguage_textLanguageWins() {
		// German text, English UI: the whole quiz is German (OO-10071)
		Assert.assertEquals(Locale.GERMAN,
				EssayGenerationService.resolveContentLanguage(Locale.GERMANY, Locale.ENGLISH));
	}

	@Test
	public void resolveContentLanguage_sameLanguageKeepsRequestedVariant() {
		Locale deCH = Locale.forLanguageTag("de-CH");
		Assert.assertEquals(deCH, EssayGenerationService.resolveContentLanguage(Locale.GERMANY, deCH));
	}

	@Test
	public void resolveContentLanguage_nothingDetectedKeepsRequested() {
		Assert.assertEquals(Locale.ENGLISH, EssayGenerationService.resolveContentLanguage(null, Locale.ENGLISH));
		Assert.assertNull(EssayGenerationService.resolveContentLanguage(null, null));
	}
}
