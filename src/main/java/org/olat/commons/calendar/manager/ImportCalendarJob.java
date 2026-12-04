/**
* OLAT - Online Learning and Training<br>
* http://www.olat.org
* <p>
* Licensed under the Apache License, Version 2.0 (the "License"); <br>
* you may not use this file except in compliance with the License.<br>
* You may obtain a copy of the License at
* <p>
* http://www.apache.org/licenses/LICENSE-2.0
* <p>
* Unless required by applicable law or agreed to in writing,<br>
* software distributed under the License is distributed on an "AS IS" BASIS, <br>
* WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. <br>
* See the License for the specific language governing permissions and <br>
* limitations under the License.
* <p>
* Copyright (c) since 2004 at Multimedia- & E-Learning Services (MELS),<br>
* University of Zurich, Switzerland.
* <hr>
* <a href="http://www.openolat.org">
* OpenOLAT - Online Learning and Training</a><br>
* This file has been modified by the OpenOLAT community. Changes are licensed
* under the Apache 2.0 license as the original file.  
* <p>
*/
package org.olat.commons.calendar.manager;

import java.io.InputStream;
import java.util.List;

import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.logging.log4j.Logger;
import org.olat.commons.calendar.CalendarManager;
import org.olat.commons.calendar.model.ImportedToCalendar;
import org.olat.commons.calendar.model.Kalendar;
import org.olat.core.commons.persistence.DB;
import org.olat.core.commons.services.scheduler.JobWithDB;
import org.olat.core.logging.Tracing;
import org.olat.core.util.crypto.RandomUtils;
import org.olat.core.util.httpclient.CancellingInputStream;
import org.olat.core.util.httpclient.HttpClientService;
import org.quartz.JobExecutionContext;
import org.quartz.Scheduler;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 
 * <h3>Description:</h3>
 * <p>
 * <p>
 * Initial Date:  21 feb. 2011 <br>
 * @author srosse, stephane.rosse@frentix.com, http://www.frentix.com
 */
public class ImportCalendarJob extends JobWithDB {
	
	private static final Logger log = Tracing.createLoggerFor(ImportCalendarJob.class);
	
	@Autowired
	private DB dbInstance;
	@Autowired
	private Scheduler scheduler;
	@Autowired
	private CalendarManager calendarManager;
	@Autowired
	private HttpClientService httpClientService;
	@Autowired
	private ImportToCalendarManager importToCalendarManager;
	
	@Override
	public void executeWithDB(JobExecutionContext context) {
		try {
			jitter();
			if(!scheduler.isShutdown()) {
				updateCalendarIn();
			}
		} catch (Exception e) {
			log.error("", e);
		}
	}
	
	private boolean updateCalendarIn() {
		List<ImportedToCalendar> importedToCalendars = importToCalendarManager.getImportedToCalendars();
		log.info(Tracing.M_AUDIT, "Begin to update {} calendars.", importedToCalendars.size() );
		
		//make a full check only every 10 runs
		boolean check = importToCalendarManager.check();

		for(ImportedToCalendar importedToCalendar:importedToCalendars) {
			String type = importedToCalendar.getToType();
			String id = importedToCalendar.getToCalendarId();
			String importUrl = importedToCalendar.getUrl();
			if(check || importToCalendarManager.check(importedToCalendar)) {
				HttpGet get = new HttpGet(importUrl);
				try (CloseableHttpClient client = httpClientService.createHttpClient(CalendarManager.PROTECTION_PROFILE);
						ClassicHttpResponse response = client.executeOpen(null, get, null);
						InputStream in = CancellingInputStream.content(response, get)) {
					Kalendar cal = calendarManager.getCalendar(type, id);
					if (calendarManager.synchronizeCalendarFrom(in, importUrl, cal)) {
						log.info(Tracing.M_AUDIT, "Updated successfully calendar: {} / {}", type, id);
					} else {
						log.info(Tracing.M_AUDIT, "Failed to update calendar: {} / {}", type, id);
					}
				} catch (Exception ex) {
					log.warn("Cannot synchronize calendar ({}) from url: {}", importedToCalendar.getKey() , importUrl, ex);
				}
			} else {
				log.info(Tracing.M_AUDIT, "Delete imported calendar because of missing resource: {} / {} with URL: {}", type, id, importUrl);
				importToCalendarManager.deleteImportedCalendars(type, id);
			}
			
			dbInstance.commit();
	
			try {
				if(scheduler.isShutdown()) {
					return false;
				}
				Thread.sleep(1000);// sleep to don't overload the system
			} catch (Exception e) {
				log.error("", e);
			}
		}
		return false;
	}
	
	private void jitter()  {
		try {
			double numOfWaitingLoops =  RandomUtils.secureRandom().nextDouble() * 180.0d;
			long wait = Math.round(numOfWaitingLoops);
			for(int i=0; i<wait; i++) {
				if(scheduler.isShutdown()) {
					return;
				}
				Thread.sleep(1000);
			}
		} catch (Exception e) {
			log.error("", e);
		}
	}
}
