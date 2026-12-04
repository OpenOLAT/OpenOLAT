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
package org.olat.modules.selectus.manager;

import java.util.Date;
import java.util.List;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.services.scheduler.JobWithDB;
import org.olat.core.logging.Tracing;
import org.quartz.DisallowConcurrentExecution;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;

import org.olat.modules.selectus.FeedbackService;
import org.olat.modules.selectus.RecruitingService;
import org.olat.modules.selectus.model.ApplicationFeedback;
import org.olat.modules.selectus.model.Position;
import org.olat.modules.selectus.model.Reference;
import org.olat.modules.selectus.model.ReferenceStatus;
import org.olat.modules.selectus.model.ReferenceType;
import org.olat.modules.selectus.model.references.ReferenceSearchParameters;
import org.olat.modules.selectus.ui.RecruitingHelper;
import org.olat.core.commons.persistence.DB;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Set the status of references and feedbacks to late if needed.
 * 
 * Initial date: 12 mai 2020<br>
 * @author srosse, stephane.rosse@frentix.com, http://www.frentix.com
 *
 */
@DisallowConcurrentExecution
public class CloseReferencesStatusJob extends JobWithDB {
	
	private static final Logger log = Tracing.createLoggerFor(CloseReferencesStatusJob.class);

	@Autowired
	private DB dbInstance;
	@Autowired
	private FeedbackService feedbackService;
	@Autowired
	private RecruitingService recruitingService;
	
	public CloseReferencesStatusJob() {
		//make Spring happy
	}

	@Override
	public void executeWithDB(JobExecutionContext execContext) throws JobExecutionException {
		closeReferenceStatus();
		closeFeedbackStatus();
	}
	
	private void closeReferenceStatus() {
		try {
			Date now = new Date();
			
			List<Reference> references = recruitingService.getReferences(new ReferenceSearchParameters(ReferenceStatus.sentAwaiting));
			for(Reference reference:references) {
				Position position = reference.getApplication().getPosition();
				Date deadline = reference.getSubmissionDeadline();
				if(deadline == null) {
					if(reference.getReferenceType() == ReferenceType.expert) {
						deadline = position.getExpertRecommandationDeadline();
					} else if(reference.getReferenceType() == ReferenceType.recommendation) {
						deadline = position.getRefereeRecommandationDeadline();
					}
				}
				
				if(deadline != null) {
					deadline = RecruitingHelper.endOfDay(deadline);
					if(now.after(deadline)) {
						reference.setReferenceStatus(ReferenceStatus.late);
						reference = recruitingService.updateReference(reference);
						log.info(Tracing.M_AUDIT, "Set the status of the reference: {} to late.", reference);
					}
				}
			}
		} catch (Exception e) {
			log.error("Job change status of reference has encounter an error: ", e);
			dbInstance.closeSession();
		} finally {
			dbInstance.commitAndCloseSession();
		}
	}
	
	private void closeFeedbackStatus() {
		try {
			Date startOfDay = RecruitingHelper.startOfDay(new Date());
			List<ApplicationFeedback> feedbacks = feedbackService.searchApplicationsFeedbacks(ReferenceStatus.sentAwaiting, startOfDay);
			for(ApplicationFeedback feedback:feedbacks) {
				feedback.setReferenceStatus(ReferenceStatus.late);
				feedback = feedbackService.updateApplicationFeedback(feedback);
				log.info(Tracing.M_AUDIT, "Set the status of the reference: {} to late.", feedback);
			}
		} catch (Exception e) {
			log.error("Job change status of reference has encounter an error: ", e);
			dbInstance.closeSession();
		} finally {
			dbInstance.commitAndCloseSession();
		}
	}
}
