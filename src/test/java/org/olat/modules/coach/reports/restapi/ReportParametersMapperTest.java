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
package org.olat.modules.coach.reports.restapi;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Date;
import java.util.List;
import java.util.Set;

import org.junit.Assert;
import org.junit.Test;
import org.olat.modules.coach.reports.ReportParameterDefinition;
import org.olat.modules.coach.reports.ReportScope;
import org.olat.modules.coach.reports.ReportTimeRange;
import org.olat.modules.coach.reports.restapi.ReportParametersMapper.MappingResult;

/**
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
public class ReportParametersMapperTest {

	private static final ZoneId ZONE = ZoneId.of("Europe/Zurich");
	private static final List<ReportParameterDefinition> BOOKINGS = List.of(
			ReportParameterDefinition.timeRange(ReportTimeRange.all),
			ReportParameterDefinition.changedSince());
	private static final List<ReportParameterDefinition> ABSENCES = List.of(
			ReportParameterDefinition.timeRange(ReportTimeRange.last4Weeks));

	private final Date now = Date.from(LocalDateTime.of(2026, 12, 4, 14, 30).atZone(ZONE).toInstant());
	private final ReportParametersMapper bookingsMapper = new ReportParametersMapper(BOOKINGS, Set.of(12l), Set.of("de", "en"), ZONE);

	@Test
	public void defaults() {
		MappingResult result = bookingsMapper.map(null, now);
		Assert.assertTrue(result.isValid());
		Assert.assertEquals(ReportTimeRange.all, result.params().getTimeRange());
		Assert.assertNull(result.language());
		Assert.assertEquals(ReportScope.USER, result.params().getScope());
	}

	@Test
	public void customRange() {
		ReportParametersVO vo = new ReportParametersVO();
		vo.setTimeRange("custom");
		vo.setFrom("2026-01-01");
		vo.setTo("2026-03-31");
		vo.setLanguage("en");

		MappingResult result = bookingsMapper.map(vo, now);
		Assert.assertTrue(result.isValid());
		Assert.assertEquals(ReportTimeRange.custom, result.params().getTimeRange());
		Assert.assertEquals(Date.from(ZonedDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZONE).toInstant()), result.params().getFrom());
		Assert.assertEquals("en", result.language());
	}

	@Test
	public void customRangeFromAfterTo() {
		ReportParametersVO vo = new ReportParametersVO();
		vo.setTimeRange("custom");
		vo.setFrom("2026-03-31");
		vo.setTo("2026-01-01");
		assertInvalid(vo, "timeRange");
	}

	@Test
	public void datesWithoutCustomRange() {
		ReportParametersVO vo = new ReportParametersVO();
		vo.setTimeRange("last4Weeks");
		vo.setFrom("2026-01-01");
		assertInvalid(vo, "from");
	}

	@Test
	public void invalidDate() {
		ReportParametersVO vo = new ReportParametersVO();
		vo.setTimeRange("custom");
		vo.setFrom("01.01.2026");
		vo.setTo("2026-03-31");
		assertInvalid(vo, "from");
	}

	@Test
	public void unknownTimeRange() {
		ReportParametersVO vo = new ReportParametersVO();
		vo.setTimeRange("lastCentury");
		assertInvalid(vo, "timeRange");
	}

	@Test
	public void timePeriod() {
		ReportParametersVO vo = new ReportParametersVO();
		vo.setTimeRange("timePeriod");
		vo.setTimePeriodKey(12l);
		MappingResult result = bookingsMapper.map(vo, now);
		Assert.assertTrue(result.isValid());
		Assert.assertEquals(Long.valueOf(12l), result.params().getTimePeriodKey());
	}

	@Test
	public void timePeriodNotAllowedSameAsMissing() {
		ReportParametersVO notAllowed = new ReportParametersVO();
		notAllowed.setTimeRange("timePeriod");
		notAllowed.setTimePeriodKey(13l);
		MappingResult notAllowedResult = bookingsMapper.map(notAllowed, now);

		ReportParametersVO missing = new ReportParametersVO();
		missing.setTimeRange("timePeriod");
		MappingResult missingResult = bookingsMapper.map(missing, now);

		Assert.assertEquals("timePeriodKey", notAllowedResult.invalidParameter());
		Assert.assertEquals(notAllowedResult.invalidParameter(), missingResult.invalidParameter());
	}

	@Test
	public void changedSinceWithOffset() {
		ReportParametersVO vo = new ReportParametersVO();
		vo.setChangedSince("2026-11-30T22:00:00+01:00");
		MappingResult result = bookingsMapper.map(vo, now);
		Assert.assertTrue(result.isValid());
		Assert.assertEquals(Date.from(ZonedDateTime.of(2026, 11, 30, 22, 0, 0, 0, ZONE).toInstant()),
				result.params().getChangedSince());
	}

	@Test
	public void changedSinceDateOnly() {
		ReportParametersVO vo = new ReportParametersVO();
		vo.setChangedSince("2026-11-30");
		Assert.assertTrue(bookingsMapper.map(vo, now).isValid());
	}

	@Test
	public void changedSinceInFuture() {
		ReportParametersVO vo = new ReportParametersVO();
		vo.setChangedSince("2026-12-24T10:00:00+01:00");
		assertInvalid(vo, "changedSince");
	}

	@Test
	public void changedSinceNotSupported() {
		ReportParametersMapper absencesMapper = new ReportParametersMapper(ABSENCES, Set.of(), Set.of("de"), ZONE);
		ReportParametersVO vo = new ReportParametersVO();
		vo.setChangedSince("2026-11-30");
		MappingResult result = absencesMapper.map(vo, now);
		Assert.assertEquals("changedSince", result.invalidParameter());
	}

	@Test
	public void languageNotEnabled() {
		ReportParametersVO vo = new ReportParametersVO();
		vo.setLanguage("xx");
		assertInvalid(vo, "language");
	}

	@Test
	public void unknownParameter() {
		ReportParametersVO vo = new ReportParametersVO();
		vo.setTimeRange("all");
		vo.setUnknownParameter("scope", "INSTANCE");
		assertInvalid(vo, "scope");

		ReportParametersVO strange = new ReportParametersVO();
		strange.setUnknownParameter("<script>", "x");
		assertInvalid(strange, "unknown");
	}

	private void assertInvalid(ReportParametersVO vo, String parameter) {
		MappingResult result = bookingsMapper.map(vo, now);
		Assert.assertFalse(result.isValid());
		Assert.assertNull(result.params());
		Assert.assertEquals(parameter, result.invalidParameter());
	}
}
