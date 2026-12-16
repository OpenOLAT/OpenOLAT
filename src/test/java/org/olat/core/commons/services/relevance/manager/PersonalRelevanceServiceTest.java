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
package org.olat.core.commons.services.relevance.manager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.offset;

import java.util.Date;

import org.junit.Test;
import org.olat.core.commons.persistence.QueryBuilder;
import org.olat.core.commons.services.relevance.PersonalRelevanceService;
import org.olat.test.OlatTestCase;
import org.springframework.beans.factory.annotation.Autowired;

/**
 *
 * Initial date: 16 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class PersonalRelevanceServiceTest extends OlatTestCase {
	
	@Autowired
	private PersonalRelevanceService sut;
	
	@Test
	public void shouldHalveEffectiveActivityAfterHalflife() {
		Date now = new Date();
		
		assertThat(sut.getEffectiveActivity(storedActivity(now), now)).isEqualTo(1.0d, offset(0.0001d));
		assertThat(sut.getEffectiveActivity(storedActivity(daysAgo(now, 14)), now)).isEqualTo(0.5d, offset(0.0001d));
		assertThat(sut.getEffectiveActivity(0.0d, now)).isZero();
	}
	
	@Test
	public void shouldRankDailyAboveYesterdayAboveOld() {
		Date now = new Date();
		
		double onceYesterday = sut.getEffectiveActivity(storedActivity(daysAgo(now, 1)), now);
		
		Date[] dailyVisits = new Date[7];
		for(int i=0; i<dailyVisits.length; i++) {
			dailyVisits[i] = daysAgo(now, i);
		}
		double daily = sut.getEffectiveActivity(storedActivity(dailyVisits), now);
		
		Date[] oldVisits = new Date[20];
		for(int i=0; i<oldVisits.length; i++) {
			oldVisits[i] = daysAgo(now, 120);
		}
		double old = sut.getEffectiveActivity(storedActivity(oldVisits), now);
		
		assertThat(daily).isGreaterThan(onceYesterday);
		assertThat(onceYesterday).isGreaterThan(old);
		assertThat(old).isLessThan(0.1d);
	}
	
	@Test
	public void shouldRankNewAboveDailyUsedForTheFirstDays() {
		Date now = new Date();
		double dailyUsed = dailyUsedRelevance(now);
		assertThat(dailyUsed).isEqualTo(20.7d, offset(0.5d));
		
		double newToday = sut.calculateRelevance(0.0d, 0, now, now);
		assertThat(newToday).isEqualTo(40.0d, offset(0.0001d)).isGreaterThan(dailyUsed);
		
		assertThat(sut.calculateRelevance(0.0d, 0, daysAgo(now, 3), now)).isGreaterThan(dailyUsed);
		
		double newSince2Weeks = sut.calculateRelevance(0.0d, 0, daysAgo(now, 14), now);
		assertThat(newSince2Weeks).isEqualTo(10.0d, offset(0.0001d)).isLessThan(dailyUsed);
		
		assertThat(sut.calculateRelevance(0.0d, 0, daysAgo(now, 42), now)).isLessThan(1.0d);
	}
	
	@Test
	public void shouldDropNewnessBonusAfterThreeVisits() {
		Date now = new Date();
		Date yesterday = daysAgo(now, 1);
		
		double activity2 = storedActivity(now, now);
		assertThat(sut.calculateRelevance(activity2, 2, yesterday, now))
				.isGreaterThan(sut.getEffectiveActivity(activity2, now) + 30.0d);
				
		double activity3 = storedActivity(now, now, now);
		double relevance3 = sut.calculateRelevance(activity3, 3, yesterday, now);
		assertThat(relevance3).isEqualTo(3.0d, offset(0.0001d));
		assertThat(relevance3).isEqualTo(sut.getEffectiveActivity(activity3, now), offset(0.0001d));
		assertThat(relevance3).isLessThan(dailyUsedRelevance(now));
	}
	
	@Test
	public void shouldNotAddNewnessBonusWithoutMembership() {
		Date now = new Date();
		
		assertThat(sut.calculateRelevance(0.0d, 0, null, now)).isZero();
		assertThat(sut.calculateRelevance(storedActivity(now), 1, null, now)).isEqualTo(1.0d, offset(0.0001d));
	}
	
	@Test
	public void shouldAppendRelevanceWithParameters() {
		QueryBuilder sb = new QueryBuilder();
		sut.appendRelevance(sb, "a.activity", "a.visit", "a.since");
		
		assertThat(sb.toString())
				.contains("coalesce(a.activity, 0)", "coalesce(a.visit, 0) <= 2", "(:relNow - a.since) by second")
				.contains(":relScale", ":relHnSeconds");
	}
	
	private double dailyUsedRelevance(Date now) {
		Date[] visits = new Date[90];
		for(int i=0; i<visits.length; i++) {
			visits[i] = daysAgo(now, i);
		}
		return sut.calculateRelevance(storedActivity(visits), visits.length, daysAgo(now, 100), now);
	}
	
	private static Date daysAgo(Date now, int days) {
		return new Date(now.getTime() - days * 24l * 60l * 60l * 1000l);
	}
	
	private double storedActivity(Date... visits) {
		double activity = 0.0d;
		for(Date visit:visits) {
			activity += sut.calculateActivity(1, visit);
		}
		return activity;
	}
	
}
