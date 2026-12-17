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
package org.olat.modules.commtrainer.model;

import java.util.Date;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Temporal;
import jakarta.persistence.TemporalType;

import org.olat.core.id.Persistable;

/**
 * 
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Entity(name = "commtrainerrunturn")
@Table(name = "o_ctr_run_turn")
public class CommTrainerRunTurnImpl implements CommTrainerRunTurn, Persistable {

	private static final long serialVersionUID = -2271845030459923617L;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id", nullable = false, unique = true, insertable = true, updatable = false)
	private Long key;

	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "creationdate", nullable = false, insertable = true, updatable = false)
	private Date creationDate;

	@ManyToOne(targetEntity = CommTrainerRunImpl.class, fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "fk_run", nullable = false, insertable = true, updatable = false)
	private CommTrainerRun run;

	@Column(name = "c_position", nullable = false, insertable = true, updatable = false)
	private int position;
	@Column(name = "c_number", nullable = false, insertable = true, updatable = false)
	private int number;
	@Enumerated(EnumType.STRING)
	@Column(name = "c_speaker", nullable = false, insertable = true, updatable = false)
	private CommTrainerSpeaker speaker;
	@Column(name = "c_category", nullable = true, insertable = true, updatable = false)
	private String category;
	@Column(name = "c_uncounted", nullable = false, insertable = true, updatable = false)
	private boolean uncounted;
	@Column(name = "c_subject", nullable = true, insertable = true, updatable = false)
	private String subject;
	@Column(name = "c_text", nullable = true, insertable = true, updatable = false)
	private String text;
	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "c_time", nullable = true, insertable = true, updatable = false)
	private Date time;
	@Column(name = "c_audio_file", nullable = true, insertable = true, updatable = false)
	private String audioFile;

	@Override
	public Long getKey() {
		return key;
	}

	public void setKey(Long key) {
		this.key = key;
	}

	@Override
	public Date getCreationDate() {
		return creationDate;
	}

	public void setCreationDate(Date creationDate) {
		this.creationDate = creationDate;
	}

	@Override
	public CommTrainerRun getRun() {
		return run;
	}

	public void setRun(CommTrainerRun run) {
		this.run = run;
	}

	@Override
	public int getPosition() {
		return position;
	}

	public void setPosition(int position) {
		this.position = position;
	}

	@Override
	public int getNumber() {
		return number;
	}

	public void setNumber(int number) {
		this.number = number;
	}

	@Override
	public CommTrainerSpeaker getSpeaker() {
		return speaker;
	}

	public void setSpeaker(CommTrainerSpeaker speaker) {
		this.speaker = speaker;
	}

	@Override
	public String getCategory() {
		return category;
	}

	public void setCategory(String category) {
		this.category = category;
	}

	@Override
	public boolean isUncounted() {
		return uncounted;
	}

	public void setUncounted(boolean uncounted) {
		this.uncounted = uncounted;
	}

	@Override
	public String getSubject() {
		return subject;
	}

	public void setSubject(String subject) {
		this.subject = subject;
	}

	@Override
	public String getText() {
		return text;
	}

	public void setText(String text) {
		this.text = text;
	}

	@Override
	public Date getTime() {
		return time;
	}

	public void setTime(Date time) {
		this.time = time;
	}

	@Override
	public String getAudioFile() {
		return audioFile;
	}

	public void setAudioFile(String audioFile) {
		this.audioFile = audioFile;
	}

	@Override
	public CommTrainerTurn toTurn() {
		return new CommTrainerTurn(number, speaker, text == null ? "" : text, category, subject,
				time == null ? null : time.toInstant());
	}

	@Override
	public int hashCode() {
		return key == null ? 82371 : key.hashCode();
	}

	@Override
	public boolean equals(Object obj) {
		if (obj == this) {
			return true;
		}
		if (obj instanceof CommTrainerRunTurnImpl turn) {
			return key != null && key.equals(turn.getKey());
		}
		return false;
	}

	@Override
	public boolean equalsByPersistableKey(Persistable persistable) {
		return equals(persistable);
	}
}
