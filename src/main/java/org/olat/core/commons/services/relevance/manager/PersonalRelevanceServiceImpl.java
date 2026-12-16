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

import java.util.Date;

import jakarta.persistence.Query;

import org.olat.core.commons.persistence.QueryBuilder;
import org.olat.core.commons.services.relevance.PersonalRelevanceService;
import org.olat.core.util.DateUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 *
 * Initial date: 16 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
@Service
public class PersonalRelevanceServiceImpl implements PersonalRelevanceService {
	
	private static final long DAY_IN_SECONDS = 24 * 60 * 60;
	
	@Value("${course.activity.halflife.days:14}")
	private long activityHalflife;
	@Value("${course.newness.weight:40}")
	private long newnessWeight;
	@Value("${course.newness.halflife.days:7}")
	private long newnessHalflife;
	
	private double activityIncrement(Date now) {
		double nowInSeconds = now.getTime() / 1000d;
		double activityEpoch = ACTIVITY_EPOCH.toEpochMilli() / 1000d;
		double h = activityHalflife * DAY_IN_SECONDS;
		return Math.pow(2.0d, (nowInSeconds - activityEpoch) / h);
	}
	
	@Override
	public double calculateActivity(int visit, Date now) {
		double activity = visit * activityIncrement(now);
		if(activity < 0.0d) {
			activity = 0.0d;
		}
		return activity;
	}
	
	@Override
	public double getEffectiveActivity(double activity, Date now) {
		if(activity <= 0.0d) {
			return 0.0d;
		}
		return activity / activityIncrement(now);
	}
	
	@Override
	public double calculateRelevance(double activity, int visit, Date memberSince, Date now) {
		double relevance = getEffectiveActivity(activity, now);
		if(visit <= 2 && memberSince != null) {
			double ageInSeconds = Math.max(0.0d, (now.getTime() - memberSince.getTime()) / 1000d);
			double hn = (double)newnessHalflife * DAY_IN_SECONDS;
			relevance += newnessWeight * Math.pow(2.0d, -ageInSeconds / hn);
		}
		return relevance;
	}
	
	@Override
	public long getNewnessWeight() {
		return newnessWeight;
	}
	
	@Override
	public double getNewnessScale(Date now) {
		return newnessWeight * activityIncrement(now);
	}
	
	@Override
	public long getNewnessHalflifeInSeconds() {
		return newnessHalflife * DAY_IN_SECONDS;
	}
	
	@Override
	public void appendRelevance(QueryBuilder sb, String activity, String visit, String memberSince) {
		sb.append("(coalesce(").append(activity).append(", 0)")
		  .append(" + coalesce(:relScale * (case when coalesce(").append(visit).append(", 0) <= 2 then 1.0 else 0.0 end)")
		  .append(" * power(2.0, -((:relNow - ").append(memberSince).append(") by second) / :relHnSeconds), 0))");
	}
	
	@Override
	public void setRelevanceParameters(Query query, Date now) {
		query.setParameter("relScale", Double.valueOf(getNewnessScale(now)));
		query.setParameter("relHnSeconds", Double.valueOf(getNewnessHalflifeInSeconds()));
		query.setParameter("relNow", DateUtils.toLocalDateTime(now));
	}
	
}
