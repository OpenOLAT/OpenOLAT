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

import java.math.BigDecimal;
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

import org.olat.basesecurity.IdentityImpl;
import org.olat.core.id.Identity;
import org.olat.core.id.Persistable;
import org.olat.repository.RepositoryEntry;

/**
 * 
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Entity(name = "commtrainerrun")
@Table(name = "o_ctr_run")
public class CommTrainerRunImpl implements CommTrainerRun, Persistable {

	private static final long serialVersionUID = 3214675098723516421L;

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id", nullable = false, unique = true, insertable = true, updatable = false)
	private Long key;

	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "creationdate", nullable = false, insertable = true, updatable = false)
	private Date creationDate;
	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "lastmodified", nullable = false, insertable = true, updatable = true)
	private Date lastModified;

	@ManyToOne(targetEntity = IdentityImpl.class, fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "fk_identity", nullable = false, insertable = true, updatable = false)
	private Identity identity;
	@ManyToOne(targetEntity = RepositoryEntry.class, fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "fk_entry", nullable = false, insertable = true, updatable = false)
	private RepositoryEntry entry;
	@Column(name = "c_subident", nullable = false, insertable = true, updatable = false)
	private String subIdent;

	@Column(name = "c_conversation_id", nullable = false, insertable = true, updatable = false)
	private String conversationId;
	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "c_start", nullable = false, insertable = true, updatable = false)
	private Date start;
	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "c_end", nullable = false, insertable = true, updatable = false)
	private Date end;
	@Enumerated(EnumType.STRING)
	@Column(name = "c_end_reason", nullable = true, insertable = true, updatable = false)
	private CommTrainerEndReason endReason;
	@Enumerated(EnumType.STRING)
	@Column(name = "c_state", nullable = false, insertable = true, updatable = false)
	private CommTrainerRunState state;
	@Enumerated(EnumType.STRING)
	@Column(name = "c_medium", nullable = false, insertable = true, updatable = false)
	private CommTrainerMedium medium;
	@Column(name = "c_attempt", nullable = false, insertable = true, updatable = false)
	private boolean attempt;
	@Column(name = "c_learner_turns", nullable = false, insertable = true, updatable = false)
	private int learnerTurns;

	@Enumerated(EnumType.STRING)
	@Column(name = "c_coach_access", nullable = false, insertable = true, updatable = true)
	private CommTrainerCoachAccess coachAccess;
	@ManyToOne(targetEntity = IdentityImpl.class, fetch = FetchType.LAZY, optional = true)
	@JoinColumn(name = "fk_access_widened_by", nullable = true, insertable = true, updatable = true)
	private Identity accessWidenedBy;
	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "c_access_widened_date", nullable = true, insertable = true, updatable = true)
	private Date accessWidenedDate;

	@Column(name = "c_points", nullable = true, insertable = true, updatable = false)
	private BigDecimal points;
	@Column(name = "c_max_points", nullable = true, insertable = true, updatable = false)
	private BigDecimal maxPoints;
	@Column(name = "c_corrected_points", nullable = true, insertable = true, updatable = true)
	private BigDecimal correctedPoints;
	@ManyToOne(targetEntity = IdentityImpl.class, fetch = FetchType.LAZY, optional = true)
	@JoinColumn(name = "fk_corrected_by", nullable = true, insertable = true, updatable = true)
	private Identity correctedBy;
	@Temporal(TemporalType.TIMESTAMP)
	@Column(name = "c_corrected_date", nullable = true, insertable = true, updatable = true)
	private Date correctedDate;

	@Column(name = "c_scenario_title", nullable = true, insertable = true, updatable = false)
	private String scenarioTitle;
	@Column(name = "c_scenario_hash", nullable = true, insertable = true, updatable = false)
	private String scenarioHash;
	@Column(name = "c_template_version", nullable = true, insertable = true, updatable = false)
	private String templateVersion;
	@Column(name = "c_evaluation", nullable = true, insertable = true, updatable = false)
	private String evaluation;
	@Column(name = "c_scenario", nullable = false, insertable = true, updatable = false)
	private String scenario;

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
	public Date getLastModified() {
		return lastModified;
	}

	@Override
	public void setLastModified(Date lastModified) {
		this.lastModified = lastModified;
	}

	@Override
	public Identity getIdentity() {
		return identity;
	}

	public void setIdentity(Identity identity) {
		this.identity = identity;
	}

	@Override
	public RepositoryEntry getEntry() {
		return entry;
	}

	public void setEntry(RepositoryEntry entry) {
		this.entry = entry;
	}

	@Override
	public String getSubIdent() {
		return subIdent;
	}

	public void setSubIdent(String subIdent) {
		this.subIdent = subIdent;
	}

	@Override
	public String getConversationId() {
		return conversationId;
	}

	public void setConversationId(String conversationId) {
		this.conversationId = conversationId;
	}

	@Override
	public Date getStart() {
		return start;
	}

	public void setStart(Date start) {
		this.start = start;
	}

	@Override
	public Date getEnd() {
		return end;
	}

	public void setEnd(Date end) {
		this.end = end;
	}

	@Override
	public CommTrainerEndReason getEndReason() {
		return endReason;
	}

	public void setEndReason(CommTrainerEndReason endReason) {
		this.endReason = endReason;
	}

	@Override
	public CommTrainerRunState getState() {
		return state;
	}

	public void setState(CommTrainerRunState state) {
		this.state = state;
	}

	@Override
	public CommTrainerMedium getMedium() {
		return medium;
	}

	public void setMedium(CommTrainerMedium medium) {
		this.medium = medium;
	}

	@Override
	public boolean isAttempt() {
		return attempt;
	}

	public void setAttempt(boolean attempt) {
		this.attempt = attempt;
	}

	@Override
	public int getLearnerTurns() {
		return learnerTurns;
	}

	public void setLearnerTurns(int learnerTurns) {
		this.learnerTurns = learnerTurns;
	}

	@Override
	public CommTrainerCoachAccess getCoachAccess() {
		return coachAccess;
	}

	@Override
	public void setCoachAccess(CommTrainerCoachAccess coachAccess) {
		this.coachAccess = coachAccess;
	}

	@Override
	public Identity getAccessWidenedBy() {
		return accessWidenedBy;
	}

	@Override
	public void setAccessWidenedBy(Identity accessWidenedBy) {
		this.accessWidenedBy = accessWidenedBy;
	}

	@Override
	public Date getAccessWidenedDate() {
		return accessWidenedDate;
	}

	@Override
	public void setAccessWidenedDate(Date accessWidenedDate) {
		this.accessWidenedDate = accessWidenedDate;
	}

	@Override
	public BigDecimal getPoints() {
		return points;
	}

	public void setPoints(BigDecimal points) {
		this.points = points;
	}

	@Override
	public BigDecimal getMaxPoints() {
		return maxPoints;
	}

	public void setMaxPoints(BigDecimal maxPoints) {
		this.maxPoints = maxPoints;
	}

	@Override
	public BigDecimal getCorrectedPoints() {
		return correctedPoints;
	}

	@Override
	public void setCorrectedPoints(BigDecimal correctedPoints) {
		this.correctedPoints = correctedPoints;
	}

	@Override
	public Identity getCorrectedBy() {
		return correctedBy;
	}

	@Override
	public void setCorrectedBy(Identity correctedBy) {
		this.correctedBy = correctedBy;
	}

	@Override
	public Date getCorrectedDate() {
		return correctedDate;
	}

	@Override
	public void setCorrectedDate(Date correctedDate) {
		this.correctedDate = correctedDate;
	}

	@Override
	public String getScenarioTitle() {
		return scenarioTitle;
	}

	public void setScenarioTitle(String scenarioTitle) {
		this.scenarioTitle = scenarioTitle;
	}

	@Override
	public String getScenarioHash() {
		return scenarioHash;
	}

	public void setScenarioHash(String scenarioHash) {
		this.scenarioHash = scenarioHash;
	}

	@Override
	public String getTemplateVersion() {
		return templateVersion;
	}

	public void setTemplateVersion(String templateVersion) {
		this.templateVersion = templateVersion;
	}

	@Override
	public String getEvaluation() {
		return evaluation;
	}

	public void setEvaluation(String evaluation) {
		this.evaluation = evaluation;
	}

	@Override
	public String getScenario() {
		return scenario;
	}

	public void setScenario(String scenario) {
		this.scenario = scenario;
	}

	@Override
	public int hashCode() {
		return key == null ? 72469 : key.hashCode();
	}

	@Override
	public boolean equals(Object obj) {
		if (obj == this) {
			return true;
		}
		if (obj instanceof CommTrainerRunImpl run) {
			return key != null && key.equals(run.getKey());
		}
		return false;
	}

	@Override
	public boolean equalsByPersistableKey(Persistable persistable) {
		return equals(persistable);
	}
}
