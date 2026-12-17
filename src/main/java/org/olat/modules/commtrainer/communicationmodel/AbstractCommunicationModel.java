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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;

/**
 * The base of a communication model: the key, the settings of the criteria
 * that do not depend on the language, and the i18n texts of this package.
 * The keys of the texts start with the key of the model:
 * <ul>
 * <li><code>&lt;key&gt;.name</code>, <code>&lt;key&gt;.description</code>:
 * the name and the sentence of the user interface</li>
 * <li><code>&lt;key&gt;.instruction</code>: the name in the instructions of
 * the AI</li>
 * <li><code>&lt;key&gt;.&lt;criterion id&gt;.name</code>,
 * <code>.description</code>, <code>.level0</code> to <code>.level3</code>:
 * the texts of a criterion</li>
 * </ul>
 * A language has the criteria only if every text of every criterion exists.
 * The models are stateless and need no Spring context.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public abstract class AbstractCommunicationModel implements CommunicationModel {

	/**
	 * The version of the criteria and of the forms of the models of OpenOlat,
	 * part of the external reference of a form. 2: the form held the whole
	 * feedback (summary, rubric, view of the Simulated person, next task).
	 * 3: the form holds only the rubric; the course element sets the texts
	 * of the evaluation. A form of version 2 is never offered for version 3.
	 */
	public static final int CRITERIA_VERSION = 3;
	/** The levels 0 to 3 of a criterion */
	static final int NUMBER_OF_LEVELS = 4;

	/**
	 * The settings of a criterion that do not depend on the language, see
	 * {@link Criterion}.
	 */
	protected record CriterionSpec(String id, boolean focus, boolean spelling, boolean reaction, List<Integer> minFindings) {

		static CriterionSpec of(String id, boolean focus) {
			return new CriterionSpec(id, focus, false, false, null);
		}

		static CriterionSpec reaction(String id, boolean focus) {
			return new CriterionSpec(id, focus, false, true, null);
		}

		static CriterionSpec spelling(String id, List<Integer> minFindings) {
			return new CriterionSpec(id, false, true, false, minFindings);
		}
	}

	private final String key;
	private final List<CriterionSpec> criteria;

	/**
	 * @param key The key, see {@link CommunicationModel#KEY_PATTERN}
	 * @param criteria The criteria in their order, empty for a model without
	 *        criteria
	 */
	protected AbstractCommunicationModel(String key, List<CriterionSpec> criteria) {
		if (key == null || !KEY_PATTERN.matcher(key).matches()) {
			throw new IllegalArgumentException("Communication Trainer: invalid key of a communication model: " + key);
		}
		this.key = key;
		this.criteria = List.copyOf(criteria);
	}

	@Override
	public String getKey() {
		return key;
	}

	@Override
	public int getCriteriaVersion() {
		return CRITERIA_VERSION;
	}

	@Override
	public boolean isCustom() {
		return false;
	}

	@Override
	public String getName(Locale locale) {
		return CommunicationModelTexts.translate(key + ".name", locale);
	}

	@Override
	public String getDescription(Locale locale) {
		return CommunicationModelTexts.translate(key + ".description", locale);
	}

	@Override
	public String getInstructionName(String language) {
		String name = CommunicationModelTexts.text(key + ".instruction", language);
		return name == null ? "" : name;
	}

	@Override
	public boolean hasCriteria(String language) {
		return !getCriteria(language).isEmpty();
	}

	@Override
	public List<Criterion> getCriteria(String language) {
		if (criteria.isEmpty() || !CommunicationModel.isLanguage(language)) {
			return List.of();
		}
		List<Criterion> list = new ArrayList<>(criteria.size());
		for (CriterionSpec spec : criteria) {
			String prefix = key + "." + spec.id() + ".";
			String name = CommunicationModelTexts.text(prefix + "name", language);
			String description = CommunicationModelTexts.text(prefix + "description", language);
			List<String> levels = new ArrayList<>(NUMBER_OF_LEVELS);
			for (int i = 0; i < NUMBER_OF_LEVELS; i++) {
				String level = CommunicationModelTexts.text(prefix + "level" + i, language);
				if (level != null) {
					levels.add(level);
				}
			}
			if (name == null || description == null || levels.size() < NUMBER_OF_LEVELS) {
				// all or nothing: no criteria of a language with gaps
				return List.of();
			}
			list.add(new Criterion(spec.id(), name, description, spec.focus(), levels, spec.spelling(), spec.reaction(),
					spec.minFindings()));
		}
		return List.copyOf(list);
	}

	@Override
	public String getFormReference(String language) {
		if (criteria.isEmpty() || !CommunicationModel.isLanguage(language)) {
			return null;
		}
		return CommunicationModel.formReference(key, language, getCriteriaVersion());
	}

	@Override
	public String toString() {
		return "CommunicationModel[" + key + "]";
	}
}
