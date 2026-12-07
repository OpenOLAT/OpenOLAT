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

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.function.Function;

import org.olat.core.util.StringHelper;
import org.olat.modules.coach.reports.ReportParameterDefinition;
import org.olat.modules.coach.reports.ReportParameterName;
import org.olat.modules.coach.reports.ReportParameters;
import org.olat.modules.coach.reports.ReportTimeRange;

/**
 * Maps the parameters sent through REST to the typed parameters of a report.
 * The errors name only the parameter, never the submitted value. A missing
 * and a not allowed key give the same error.
 *
 * Initial date: 4 Dec 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 */
public class ReportParametersMapper {

	public static final String PARAM_TIME_RANGE = "timeRange";
	public static final String PARAM_FROM = "from";
	public static final String PARAM_TO = "to";
	public static final String PARAM_TIME_PERIOD_KEY = "timePeriodKey";
	public static final String PARAM_CHANGED_SINCE = "changedSince";
	public static final String PARAM_LANGUAGE = "language";

	private final List<ReportParameterDefinition> definitions;
	private final Collection<Long> timePeriodKeys;
	private final Collection<String> enabledLanguages;
	private final ZoneId zoneId;

	/**
	 * @param definitions The parameter definitions of the template
	 * @param timePeriodKeys The keys of the time periods the caller may choose
	 * @param enabledLanguages The keys of the enabled languages
	 * @param zoneId The time zone of the dates without offset
	 */
	public ReportParametersMapper(List<ReportParameterDefinition> definitions, Collection<Long> timePeriodKeys,
			Collection<String> enabledLanguages, ZoneId zoneId) {
		this.definitions = definitions;
		this.timePeriodKeys = timePeriodKeys;
		this.enabledLanguages = enabledLanguages;
		this.zoneId = zoneId;
	}

	/**
	 * @param vo The parameters sent by the client, can be null
	 * @param now The current date
	 * @return The result with the parameters or the name of the first invalid parameter
	 */
	public MappingResult map(ReportParametersVO vo, Date now) {
		ReportParameters params = ReportParameters.defaults(definitions);
		if(vo == null) {
			return validate(params, null, now);
		}
		if(vo.getUnknownParameter() != null) {
			return MappingResult.invalid(safeParameterName(vo.getUnknownParameter()));
		}

		if(StringHelper.containsNonWhitespace(vo.getTimeRange())) {
			ReportTimeRange timeRange = parseEnum(vo.getTimeRange());
			if(timeRange == null) {
				return MappingResult.invalid(PARAM_TIME_RANGE);
			}
			params.setTimeRange(timeRange);
		}

		// The dates and the time period belong to one time range only
		boolean custom = params.getTimeRange() == ReportTimeRange.custom;
		if(StringHelper.containsNonWhitespace(vo.getFrom())) {
			Date from = custom ? parseDate(vo.getFrom()) : null;
			if(from == null) {
				return MappingResult.invalid(PARAM_FROM);
			}
			params.setFrom(from);
		}
		if(StringHelper.containsNonWhitespace(vo.getTo())) {
			Date to = custom ? parseDate(vo.getTo()) : null;
			if(to == null) {
				return MappingResult.invalid(PARAM_TO);
			}
			params.setTo(to);
		}
		if(vo.getTimePeriodKey() != null) {
			if(params.getTimeRange() != ReportTimeRange.timePeriod || !timePeriodKeys.contains(vo.getTimePeriodKey())) {
				return MappingResult.invalid(PARAM_TIME_PERIOD_KEY);
			}
			params.setTimePeriodKey(vo.getTimePeriodKey());
		}

		if(StringHelper.containsNonWhitespace(vo.getChangedSince())) {
			Date changedSince = parseDateTime(vo.getChangedSince());
			if(changedSince == null) {
				return MappingResult.invalid(PARAM_CHANGED_SINCE);
			}
			params.setChangedSince(changedSince);
		}

		String language = null;
		if(StringHelper.containsNonWhitespace(vo.getLanguage())) {
			language = vo.getLanguage();
			if(!enabledLanguages.contains(language)) {
				return MappingResult.invalid(PARAM_LANGUAGE);
			}
		}
		return validate(params, language, now);
	}

	private MappingResult validate(ReportParameters params, String language, Date now) {
		List<ReportParameterName> invalid = params.validate(definitions, now);
		if(!invalid.isEmpty()) {
			ReportParameterName name = invalid.get(0);
			if(name == ReportParameterName.timeRange && params.getTimeRange() == ReportTimeRange.timePeriod) {
				return MappingResult.invalid(PARAM_TIME_PERIOD_KEY);
			}
			return MappingResult.invalid(name.name());
		}
		return new MappingResult(params, language, null);
	}

	private static ReportTimeRange parseEnum(String value) {
		for(ReportTimeRange range:ReportTimeRange.values()) {
			if(range.name().equals(value)) {
				return range;
			}
		}
		return null;
	}

	private Date parseDate(String value) {
		return parse(value, val -> LocalDate.parse(val).atStartOfDay(zoneId).toInstant());
	}

	/**
	 * Accepts a date time with offset, a date time without offset (time zone
	 * of the server) or a date.
	 */
	private Date parseDateTime(String value) {
		Date date = parse(value, val -> OffsetDateTime.parse(val).toInstant());
		if(date == null) {
			date = parse(value, val -> LocalDateTime.parse(val).atZone(zoneId).toInstant());
		}
		if(date == null) {
			date = parseDate(value);
		}
		return date;
	}

	private static Date parse(String value, Function<String, Instant> parser) {
		try {
			return Date.from(parser.apply(value.strip()));
		} catch (DateTimeParseException | ArithmeticException | IllegalArgumentException e) {
			return null;
		}
	}

	/**
	 * The name is sent back to the caller: only a plain name, nothing else.
	 */
	private static String safeParameterName(String name) {
		return name != null && name.matches("[A-Za-z0-9_.-]{1,64}") ? name : "unknown";
	}

	public record MappingResult(ReportParameters params, String language, String invalidParameter) {

		static MappingResult invalid(String parameter) {
			return new MappingResult(null, null, parameter);
		}

		public boolean isValid() {
			return invalidParameter == null;
		}
	}
}
