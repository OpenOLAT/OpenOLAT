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
package org.olat.modules.commtrainer.communicationmodel;

import java.util.List;

import org.springframework.stereotype.Service;

/**
 * The five-sentence argumentation, variant standpoint formula: eight criteria,
 * with the four criteria of an e-mail (subject, salutation and tone, structure,
 * spelling). The objection is a reaction criterion, the spelling criterion
 * counts its findings.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Service
public class FiveSentenceArgumentationModel extends AbstractCommunicationModel {

	public static final String KEY = "FiveSentenceArgumentation";

	public FiveSentenceArgumentationModel() {
		super(KEY, List.of(
				CriterionSpec.of("K1", false),
				CriterionSpec.of("K2", false),
				CriterionSpec.of("K3", true),
				CriterionSpec.reaction("K4", true),
				CriterionSpec.of("K5", false),
				CriterionSpec.of("K6", false),
				CriterionSpec.of("K7", false),
				CriterionSpec.spelling("K8", List.of(7, 4, 1, 0))));
	}
}
