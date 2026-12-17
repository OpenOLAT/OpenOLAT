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
package org.olat.modules.commtrainer.ui;

import java.util.Date;

import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;
import org.olat.modules.commtrainer.model.CommTrainerRun;
import org.olat.modules.commtrainer.model.CommTrainerRunState;

/**
 * One run in the list of the runs of a Learner. The texts are built when the
 * list is loaded, the renderers escape them.
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerRunRow {

	private final CommTrainerRun run;
	private final String duration;
	private final String scoreText;
	private final Boolean passed;
	private final String rubricText;
	private final String rubricTitle;
	private final boolean counts;
	private final boolean corrected;
	private FormLink shareLink;
	private FormLink deleteLink;

	public CommTrainerRunRow(CommTrainerRun run, String duration, String scoreText, Boolean passed,
			String rubricText, String rubricTitle, boolean counts) {
		this.run = run;
		this.duration = duration;
		this.scoreText = scoreText;
		this.passed = passed;
		this.rubricText = rubricText;
		this.rubricTitle = rubricTitle;
		this.counts = counts;
		this.corrected = run.getCorrectedPoints() != null;
	}

	public CommTrainerRun getRun() {
		return run;
	}

	public Long getKey() {
		return run.getKey();
	}

	public Date getEnd() {
		return run.getEnd();
	}

	public String getDuration() {
		return duration;
	}

	public int getLearnerTurns() {
		return run.getLearnerTurns();
	}

	public CommTrainerRunState getState() {
		return run.getState();
	}

	public CommTrainerCoachAccess getCoachAccess() {
		return run.getCoachAccess();
	}

	/**
	 * @return "x of y", <code>null</code> without the score on or without a score
	 */
	public String getScoreText() {
		return scoreText;
	}

	public Boolean getPassed() {
		return passed;
	}

	/**
	 * @return The values of the criteria, for example "3 · 2 · 3"
	 */
	public String getRubricText() {
		return rubricText;
	}

	/**
	 * @return The names of the criteria with their values, the tooltip of {@link #getRubricText()}
	 */
	public String getRubricTitle() {
		return rubricTitle;
	}

	/**
	 * @return true for the run that counts for the score
	 */
	public boolean isCounts() {
		return counts;
	}

	public boolean isCorrected() {
		return corrected;
	}

	public FormLink getShareLink() {
		return shareLink;
	}

	public void setShareLink(FormLink shareLink) {
		this.shareLink = shareLink;
	}

	public FormLink getDeleteLink() {
		return deleteLink;
	}

	public void setDeleteLink(FormLink deleteLink) {
		this.deleteLink = deleteLink;
	}
}
