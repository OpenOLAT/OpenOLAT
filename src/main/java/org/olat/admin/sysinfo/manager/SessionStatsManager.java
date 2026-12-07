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
package org.olat.admin.sysinfo.manager;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.LongAdder;

import org.olat.admin.sysinfo.model.SessionCounts;
import org.olat.admin.sysinfo.model.SessionStatsSample;
import org.olat.admin.sysinfo.model.SessionsStats;
import org.olat.core.id.Roles;
import org.olat.core.util.SessionInfo;
import org.olat.core.util.UserSession;
import org.olat.core.util.session.UserSessionManager;
import org.olat.restapi.system.Sampler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 
 * <h3>Description:</h3>
 * 
 * Initial Date:  21 juin 2010 <br>
 * @author srosse, stephane.rosse@frentix.com, www.frentix.com
 *
 */
@Service
public class SessionStatsManager implements Sampler {
	
	@Autowired
	private	UserSessionManager sessionManager;
	
	private SessionStatsSample currentSample;
	private final AtomicInteger concurrentCounter = new AtomicInteger(0);
	private final AtomicInteger concurrentStreamCounter = new AtomicInteger(0);
	private List<SessionStatsSample> sessionStatsSamples = new ArrayList<>();
	private final LongAdder authenticatedClicksTotal = new LongAdder();
	private final LongAdder authenticatedPollsTotal = new LongAdder();
	private final LongAdder requestsTotal = new LongAdder();
	private final LongAdder restRequestsTotal = new LongAdder();

	public List<SessionStatsSample> getSessionViews() {
		return sessionStatsSamples;
	}
	
	public synchronized void incrementAuthenticatedClick() {
		if(currentSample == null) {
			currentSample = new SessionStatsSample(sessionManager.getNumberOfAuthenticatedUserSessions());
		}
		currentSample.incrementAuthenticatedClick();
		authenticatedClicksTotal.increment();
	}
	
	public synchronized void incrementAuthenticatedPollerClick() {
		if(currentSample == null) {
			currentSample = new SessionStatsSample(sessionManager.getNumberOfAuthenticatedUserSessions());
		}
		currentSample.incrementAuthenticatedPollerCalls();
		authenticatedPollsTotal.increment();
	}
	
	public synchronized void incrementRequest() {
		if(currentSample == null) {
			currentSample = new SessionStatsSample(sessionManager.getNumberOfAuthenticatedUserSessions());
		}
		currentSample.incrementRequest();
		requestsTotal.increment();
	}
	
	public void incrementRestRequest() {
		restRequestsTotal.increment();
	}
	
	public long getAuthenticatedClicksTotal() {
		return authenticatedClicksTotal.sum();
	}
	
	public long getAuthenticatedPollsTotal() {
		return authenticatedPollsTotal.sum();
	}
	
	public long getRequestsTotal() {
		return requestsTotal.sum();
	}
	
	public long getRestRequestsTotal() {
		return restRequestsTotal.sum();
	}
	
	public SessionCounts getSessionCounts() {
		int webdavcount = 0;
		int secureWebdavCount = 0;
		int authenticatedcount = 0;
		int secureAuthenticatedCount = 0;
		int loggedInUsersCount = 0;
		int restCount = 0;
		int secureRestCount = 0;
		int contentCount = 0;
		int secureContentCount = 0;
		for (UserSession usess:sessionManager.getAuthenticatedUserSessions()) {
			if(usess == null) {
				continue;
			}
			
			SessionInfo sessInfo = usess.getSessionInfo();
			if(sessInfo == null) {
				//
			} else if (sessInfo.isWebDAV()) {
				webdavcount++;
				if (sessInfo.isSecure()) {
					secureWebdavCount++;
				}
			} else if (sessInfo.isREST()) {
				restCount++;
				if (sessInfo.isSecure()) {
					secureRestCount++;
				}
			} else if (sessInfo.isContentDelivery()) {
				contentCount++;
				if (sessInfo.isSecure()) {
					secureContentCount++;
				}
			} else {
				authenticatedcount++;
				if (sessInfo.isSecure()) {
					secureAuthenticatedCount++;
				}
				
				if(usess.isAuthenticated()) {
					Roles roles = usess.getRoles();
					if(roles != null && !roles.isGuestOnly()) {
						loggedInUsersCount++;
					}
				}
			}
		}
		return new SessionCounts(authenticatedcount, secureAuthenticatedCount, loggedInUsersCount,
				webdavcount, secureWebdavCount, restCount, secureRestCount, contentCount, secureContentCount);
	}
	
	/**
	 * @return the number of requests currently handled
	 */
	public int getConcurrentCounter() {
		return concurrentCounter.intValue();
	}
	
	public void incrementConcurrentCounter() {
		concurrentCounter.incrementAndGet();
	}
	
	public void decrementConcurrentCounter() {
		concurrentCounter.decrementAndGet();
	}

	public int getConcurrentStreamCounter() {
		return concurrentStreamCounter.intValue();
	}

	public void incrementConcurrentStreamCounter() {
		concurrentStreamCounter.incrementAndGet();
	}
	
	public void decrementConcurrentStreamCounter() {
		concurrentStreamCounter.decrementAndGet();
	}

	public synchronized long getNumOfSessions() {
		if(currentSample != null) {
			return currentSample.getNumOfSessions();
		}
		return 0l;
	}
	
	public long getActiveSessions(int numOfSeconds) {
		long diff = numOfSeconds * 1000l;
		
		Collection<UserSession> authUserSessions = sessionManager.getAuthenticatedUserSessions();
		long now = System.currentTimeMillis();
		long counter = 0;
		for (UserSession usess : authUserSessions) {
			long lastklick = (usess == null || usess.getSessionInfo() == null) ? -1 : usess.getSessionInfo().getLastClickTime();
			if ((now - lastklick) <= diff) {
				counter++;
			}
		}
		return counter;
	}
	
	public SessionsStats getSessionsStatsLast(int numOfSeconds) {
		if(currentSample == null) {
			return new SessionsStats();
		}

		double polls;
		double clicks;
		double requests;

		long lastTime;
		long fromTimestamp;
		
		synchronized(this) {
			if(sessionStatsSamples.isEmpty()) {
				return new SessionsStats();
			}
		
			polls = currentSample.getAuthenticatedPollerCalls();
			clicks = currentSample.getAuthenticatedClick();
			requests = currentSample.getRequests();
			fromTimestamp = lastTime = System.currentTimeMillis();
			
			double toTimestamp = fromTimestamp - (numOfSeconds * 1000.0d);
			for(int i=sessionStatsSamples.size(); i-->0 && lastTime > toTimestamp; ) {
				SessionStatsSample lastSample = sessionStatsSamples.get(i);
				polls += lastSample.getAuthenticatedPollerCalls();
				clicks += lastSample.getAuthenticatedClick();
				requests += lastSample.getRequests();
				lastTime = lastSample.getTimestamp();
			}	
		}
		
		double duration = (fromTimestamp - lastTime) / 1000.0d;
		double pollPerSlot = (polls / duration) * numOfSeconds;
		double clickPerSlot = (clicks / duration) * numOfSeconds;
		double requestPerSlot = (requests / duration) * numOfSeconds;
		
		SessionsStats stats = new SessionsStats();
		stats.setAuthenticatedClickCalls(Math.round(clickPerSlot));
		stats.setAuthenticatedPollerCalls(Math.round(pollPerSlot));
		stats.setRequests(Math.round(requestPerSlot));
		return stats;
	}
	
	public synchronized SessionStatsSample getLastSample() {
		return sessionStatsSamples.isEmpty() ? null : sessionStatsSamples.get(sessionStatsSamples.size() - 1);
	}

	@Override
	public synchronized void takeSample() {
		if(currentSample != null) {
			sessionStatsSamples.add(currentSample);
		}
		currentSample = new SessionStatsSample(sessionManager.getNumberOfAuthenticatedUserSessions());
		while(sessionStatsSamples.size() >= 1000) {
			sessionStatsSamples.remove(0);
		}
	}
	

	

}
