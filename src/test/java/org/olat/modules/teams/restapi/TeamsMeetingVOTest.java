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
package org.olat.modules.teams.restapi;

import org.junit.Assert;
import org.junit.Test;
import org.olat.modules.teams.model.TeamsMeetingImpl;

import com.microsoft.graph.models.OnlineMeetingPresenters;

/**
 * Unit tests of the rules applied by TeamsMeetingVO.transfer to keep
 * the meeting settings consistent with the user interface.
 *
 * Initial date: 15 déc. 2026<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 *
 */
public class TeamsMeetingVOTest {

	/**
	 * With recording, participants cannot open the meeting.
	 */
	@Test
	public void transferRecordWithParticipantsCanOpen() {
		TeamsMeetingImpl meeting = new TeamsMeetingImpl();

		TeamsMeetingVO meetingVo = new TeamsMeetingVO();
		meetingVo.setAllowedPresenters(OnlineMeetingPresenters.Everyone.name());
		meetingVo.setRecord(Boolean.TRUE);
		meetingVo.setParticipantsCanOpen(Boolean.TRUE);
		TeamsMeetingVO.transfer(meetingVo, meeting);

		Assert.assertTrue(meeting.isRecord());
		Assert.assertFalse(meeting.isParticipantsCanOpen());
		Assert.assertEquals(OnlineMeetingPresenters.Everyone, meeting.getAllowedPresentersEnum());
	}

	/**
	 * Participants cannot open the meeting if only the roles
	 * with presenter rights can present.
	 */
	@Test
	public void transferRoleIsPresenterWithParticipantsCanOpen() {
		TeamsMeetingImpl meeting = new TeamsMeetingImpl();

		TeamsMeetingVO meetingVo = new TeamsMeetingVO();
		meetingVo.setAllowedPresenters(OnlineMeetingPresenters.RoleIsPresenter.name());
		meetingVo.setRecord(Boolean.FALSE);
		meetingVo.setParticipantsCanOpen(Boolean.TRUE);
		TeamsMeetingVO.transfer(meetingVo, meeting);

		Assert.assertFalse(meeting.isRecord());
		Assert.assertFalse(meeting.isParticipantsCanOpen());
		Assert.assertEquals(OnlineMeetingPresenters.RoleIsPresenter, meeting.getAllowedPresentersEnum());
	}

	/**
	 * Without recording and with an allowed presenters setting,
	 * participants can open the meeting.
	 */
	@Test
	public void transferEveryoneWithParticipantsCanOpen() {
		TeamsMeetingImpl meeting = new TeamsMeetingImpl();

		TeamsMeetingVO meetingVo = new TeamsMeetingVO();
		meetingVo.setAllowedPresenters(OnlineMeetingPresenters.Everyone.name());
		meetingVo.setRecord(Boolean.FALSE);
		meetingVo.setParticipantsCanOpen(Boolean.TRUE);
		TeamsMeetingVO.transfer(meetingVo, meeting);

		Assert.assertFalse(meeting.isRecord());
		Assert.assertTrue(meeting.isParticipantsCanOpen());
		Assert.assertEquals(OnlineMeetingPresenters.Everyone, meeting.getAllowedPresentersEnum());
	}
}
