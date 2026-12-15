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
package org.olat.modules.teams.restapi;

import java.util.Date;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlRootElement;

import org.olat.core.util.StringHelper;
import org.olat.modules.teams.TeamsMeeting;
import org.olat.modules.teams.TeamsRecordingsPublishedRoles;

import com.microsoft.graph.models.OnlineMeetingPresenters;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.AccessMode;


/**
 * 
 * Initial date: 14 janv. 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 *
 */
@XmlAccessorType(XmlAccessType.FIELD)
@XmlRootElement(name = "teamsServerVO")
public class TeamsMeetingVO {
	
	private Long key;
	private String subject;
	private String description;
	private String mainPresenter;
	
	private Date startDate;
	private Long leadTime;
	private Date endDate;
	private Long followupTime;
	private Boolean permanent;
	
	private Boolean guest;
	private String readableIdentifier;
	@Schema(description = "Who can present in the meeting (case insensitive)", allowableValues = {
			"Everyone", "Organization", "RoleIsPresenter" })
	private String allowedPresenters;
	@Schema(description = "Participants can open the meeting without a coach. Only with presenters Everyone or Organization, and never with recording; otherwise set to false.")
	private Boolean participantsCanOpen;
	
	@Schema(description = "Enable the recording of the meeting")
	private Boolean record;
	@Schema(description = "Start the recording automatically (only if record is enabled)")
	private Boolean recordAutoStart;
	@Schema(description = "Comma separated list of the roles which see the recordings (only if record is enabled)",
			example = "coach,participant")
	private String recordingsPublishing;
	
	@Schema(accessMode = AccessMode.READ_ONLY, description = "The URL to join the meeting in Microsoft Teams, available after the meeting was opened")
	private String onlineMeetingJoinUrl;
	
	public TeamsMeetingVO() {
		//
	}

	public static final TeamsMeetingVO valueOf(TeamsMeeting meeting) {
		TeamsMeetingVO vo = new TeamsMeetingVO();
		vo.setKey(meeting.getKey());
		vo.setSubject(meeting.getSubject());
		vo.setDescription(meeting.getDescription());
		vo.setMainPresenter(meeting.getMainPresenter());
		
		vo.setStartDate(meeting.getStartDate());
		vo.setLeadTime(meeting.getLeadTime());
		vo.setEndDate(meeting.getEndDate());
		vo.setFollowupTime(meeting.getFollowupTime());
		vo.setPermanent(meeting.isPermanent());
		
		vo.setGuest(meeting.isGuest());
		vo.setReadableIdentifier(meeting.getReadableIdentifier());
		vo.setAllowedPresenters(meeting.getAllowedPresenters());
		vo.setParticipantsCanOpen(meeting.isParticipantsCanOpen());
		
		vo.setRecord(meeting.isRecord());
		vo.setRecordAutoStart(meeting.isRecordAutoStart());
		vo.setRecordingsPublishing(TeamsRecordingsPublishedRoles.toString(meeting.getRecordingsPublishingEnum()));
		
		vo.setOnlineMeetingJoinUrl(meeting.getOnlineMeetingJoinUrl());
		return vo;
	}
	
	public static final void transfer(TeamsMeetingVO meetingVo, TeamsMeeting meeting) {
		if(StringHelper.containsNonWhitespace(meetingVo.getSubject())) {
			meeting.setSubject(meetingVo.getSubject());
		}
		if(meetingVo.getDescription() != null) {
			meeting.setDescription(meetingVo.getDescription());
		}
		if(meetingVo.getMainPresenter() != null) {
			meeting.setMainPresenter(meetingVo.getMainPresenter());
		}
		
		if(meetingVo.getStartDate() != null) {
			meeting.setStartDate(meetingVo.getStartDate());
		}
		if(meetingVo.getLeadTime() != null) {
			meeting.setLeadTime(meetingVo.getLeadTime());
		}
		if(meetingVo.getEndDate() != null) {
			meeting.setEndDate(meetingVo.getEndDate());
		}
		if(meetingVo.getFollowupTime() != null) {
			meeting.setFollowupTime(meetingVo.getFollowupTime());
		}
		if(meetingVo.getPermanent() != null) {
			meeting.setPermanent(meetingVo.getPermanent().booleanValue());
		}
		
		if(meetingVo.getReadableIdentifier() != null) {
			meeting.setReadableIdentifier(meetingVo.getReadableIdentifier());
		}
		if(meetingVo.getGuest() != null) {
			meeting.setGuest(meetingVo.getGuest().booleanValue());
		}
		
		if(StringHelper.containsNonWhitespace(meetingVo.getAllowedPresenters())) {
			String presented = meetingVo.getAllowedPresenters();
			for(OnlineMeetingPresenters allowed:OnlineMeetingPresenters.values()) {
				if(allowed != OnlineMeetingPresenters.Organizer
						&& allowed.name().equalsIgnoreCase(presented)) {
					meeting.setAllowedPresenters(allowed.name());
				}
			}
		}
		
		if(meetingVo.getRecord() != null) {
			meeting.setRecord(meetingVo.getRecord().booleanValue());
		}

		if(meeting.isRecord()) {
			meeting.setParticipantsCanOpen(false);
			if(meetingVo.getRecordAutoStart() != null) {
				meeting.setRecordAutoStart(meetingVo.getRecordAutoStart().booleanValue());
			}
			if(meetingVo.getRecordingsPublishing() != null) {
				meeting.setRecordingsPublishingEnum(TeamsRecordingsPublishedRoles.toArray(meetingVo.getRecordingsPublishing()));
			}
		} else {
			// Same as the user interface, no recording, no recording settings
			meeting.setRecordAutoStart(false);
			meeting.setRecordingsPublishingEnum(null);
			
			if(meetingVo.getParticipantsCanOpen() != null && meetingVo.getParticipantsCanOpen().booleanValue()
					&& meeting.getAllowedPresentersEnum() != OnlineMeetingPresenters.RoleIsPresenter)  {
				meeting.setParticipantsCanOpen(meetingVo.getParticipantsCanOpen().booleanValue());
			} else {
				meeting.setParticipantsCanOpen(false);
			}
		}
	}
	
	public Long getKey() {
		return key;
	}

	public void setKey(Long key) {
		this.key = key;
	}

	public String getSubject() {
		return subject;
	}

	public void setSubject(String subject) {
		this.subject = subject;
	}

	public String getDescription() {
		return description;
	}

	public void setDescription(String description) {
		this.description = description;
	}
	
	public Date getStartDate() {
		return startDate;
	}

	public void setStartDate(Date startDate) {
		this.startDate = startDate;
	}

	public Date getEndDate() {
		return endDate;
	}

	public void setEndDate(Date endDate) {
		this.endDate = endDate;
	}

	public Long getLeadTime() {
		return leadTime;
	}

	public void setLeadTime(Long leadTime) {
		this.leadTime = leadTime;
	}

	public Long getFollowupTime() {
		return followupTime;
	}

	public void setFollowupTime(Long followupTime) {
		this.followupTime = followupTime;
	}

	public Boolean getPermanent() {
		return permanent;
	}

	public void setPermanent(Boolean permanent) {
		this.permanent = permanent;
	}

	public String getMainPresenter() {
		return mainPresenter;
	}

	public void setMainPresenter(String mainPresenter) {
		this.mainPresenter = mainPresenter;
	}

	public String getReadableIdentifier() {
		return readableIdentifier;
	}

	public void setReadableIdentifier(String readableIdentifier) {
		this.readableIdentifier = readableIdentifier;
	}

	public Boolean getGuest() {
		return guest;
	}

	public void setGuest(Boolean guest) {
		this.guest = guest;
	}

	public String getAllowedPresenters() {
		return allowedPresenters;
	}

	public void setAllowedPresenters(String allowedPresenters) {
		this.allowedPresenters = allowedPresenters;
	}

	public Boolean getParticipantsCanOpen() {
		return participantsCanOpen;
	}

	public void setParticipantsCanOpen(Boolean participantsCanOpen) {
		this.participantsCanOpen = participantsCanOpen;
	}

	public Boolean getRecord() {
		return record;
	}

	public void setRecord(Boolean record) {
		this.record = record;
	}

	public Boolean getRecordAutoStart() {
		return recordAutoStart;
	}

	public void setRecordAutoStart(Boolean recordAutoStart) {
		this.recordAutoStart = recordAutoStart;
	}

	public String getRecordingsPublishing() {
		return recordingsPublishing;
	}

	public void setRecordingsPublishing(String recordingsPublishing) {
		this.recordingsPublishing = recordingsPublishing;
	}

	public String getOnlineMeetingJoinUrl() {
		return onlineMeetingJoinUrl;
	}

	public void setOnlineMeetingJoinUrl(String onlineMeetingJoinUrl) {
		this.onlineMeetingJoinUrl = onlineMeetingJoinUrl;
	}

	@Override
	public String toString() {
		return "TeamsMeetingVO[key=" + key + ":subject=" + subject + "]";
	}
	
	@Override
	public int hashCode() {
		return key == null ? 32948 : key.hashCode();
	}

	@Override
	public boolean equals(Object obj) {
		if(this == obj) {
			return true;
		}
		if(obj instanceof TeamsMeetingVO meeting) {
			return key != null && key.equals(meeting.key);
		}
		return false;
	}
}
