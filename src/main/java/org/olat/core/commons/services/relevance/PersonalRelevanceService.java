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
package org.olat.core.commons.services.relevance;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Date;

import jakarta.persistence.Query;

import org.olat.core.commons.persistence.QueryBuilder;

/**
 * Relevance of an object (course, project...) for one user, calculated from
 * the visits of the user (activity) and the date of the membership (newness).
 *
 * Initial date: 16 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public interface PersonalRelevanceService {
	
	static final Instant ACTIVITY_EPOCH = LocalDateTime.of(2026, 1, 1, 0, 0, 0).toInstant(ZoneOffset.UTC);
	
	long getNewnessWeight();
	
	long getNewnessHalflifeInSeconds();
	
	/**
	 * The newness weight scaled to the same base as the stored activity
	 * (relative to ACTIVITY_EPOCH): N * 2 ^ ((now - EPOCH) / H)
	 *
	 * @param now The current date
	 * @return The scaled newness weight
	 */
	double getNewnessScale(Date now);
	
	double calculateActivity(int visit, Date now);
	
	/**
	 * Convert the stored activity (relative to ACTIVITY_EPOCH) to the
	 * effective activity at the specified date: activity / 2 ^ ((now - EPOCH) / H)
	 *
	 * @param activity The stored activity
	 * @param now The current date
	 * @return The effective activity, a visit today is worth 1.0
	 */
	double getEffectiveActivity(double activity, Date now);
	
	/**
	 * Calculate the relevance of an object for a user. It's the effective activity
	 * plus a newness bonus which fades with the time since the membership and
	 * disappears after the user visited the object more than 2 times:<br>
	 * relevance = activity_eff + N * v(visit) * 2 ^ (-(now - memberSince) / Hn)
	 * <br>
	 * The value is on the effective base (not relative to ACTIVITY_EPOCH),
	 * the order is the same as the order of the relevance sort in the database.
	 *
	 * @param activity The stored activity (relative to ACTIVITY_EPOCH)
	 * @param visit The number of visits of the user
	 * @param memberSince The earliest membership date of the user (can be null, no newness bonus)
	 * @param now The current date
	 * @return The relevance
	 */
	double calculateRelevance(double activity, int visit, Date memberSince, Date now);
	
	/**
	 * Append the HQL expression of the relevance, on the stored base (relative
	 * to ACTIVITY_EPOCH). The parameters must be bound with {@link #setRelevanceParameters(Query, Date)}.
	 *
	 * @param sb The query
	 * @param activity The HQL expression of the stored activity
	 * @param visit The HQL expression of the number of visits
	 * @param memberSince The HQL expression of the earliest membership date
	 */
	void appendRelevance(QueryBuilder sb, String activity, String visit, String memberSince);
	
	void setRelevanceParameters(Query query, Date now);
	
}
