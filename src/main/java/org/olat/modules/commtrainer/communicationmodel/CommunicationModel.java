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
import java.util.Locale;
import java.util.regex.Pattern;

import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;

/**
 * A communication model of the Communication Trainer, for example active
 * listening. A model knows its evaluation criteria per language: the system
 * creates the form of the evaluation (a form learning resource with one
 * rubric) of the model from them. The form of a model in a language has the
 * external reference {@link #getFormReference(String)}, for example
 * <code>CommModel.ActiveListening.de.v3</code>.
 * <p>
 * The user defined model ({@link #isCustom()}) has no criteria and no form
 * reference: the Author sets the name of the model and the form.
 * <p>
 * The texts of a model are i18n texts of this package. The criteria and the
 * name for the instructions of the AI have no fallback to another language:
 * a language without texts has no criteria.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public interface CommunicationModel {

	/** A key: upper camel case, 2 to 40 characters */
	Pattern KEY_PATTERN = Pattern.compile("[A-Z][A-Za-z0-9]{1,39}");
	/** A language code of a scenario and of the criteria */
	Pattern LANGUAGE_PATTERN = Pattern.compile("[a-z]{2}");
	/** The first part of the external reference of the form of a model */
	String FORM_REFERENCE_PREFIX = "CommModel.";

	/**
	 * @return The stable key, for example <code>ActiveListening</code>, see
	 *         {@link #KEY_PATTERN}. The <code>modelKey</code> of a scenario.
	 */
	String getKey();

	/**
	 * @return The version of the criteria, part of the form reference. A new
	 *         version of the criteria gets new forms.
	 */
	int getCriteriaVersion();

	/**
	 * @return true for the user defined model without criteria
	 */
	boolean isCustom();

	/**
	 * @param locale The locale of the user interface
	 * @return The short name for the user interface
	 */
	String getName(Locale locale);

	/**
	 * @param locale The locale of the user interface
	 * @return One sentence about the model for the user interface
	 */
	String getDescription(Locale locale);

	/**
	 * @param language The language of the scenario
	 * @return The name of the model in the instructions of the AI (the field
	 *         <code>communicationModel</code> of a scenario), empty if the
	 *         language has no text or the model is user defined
	 */
	String getInstructionName(String language);

	/**
	 * @param language The language of the scenario
	 * @return true if the model has its criteria in this language
	 */
	boolean hasCriteria(String language);

	/**
	 * @param language The language of the scenario
	 * @return The criteria in this language, each with 4 levels, empty if
	 *         the language has no complete texts
	 */
	List<Criterion> getCriteria(String language);

	/**
	 * @param language The language of the scenario
	 * @return The external reference of the forms of the model in this
	 *         language, <code>CommModel.&lt;key&gt;.&lt;language&gt;.v&lt;version&gt;</code>,
	 *         <code>null</code> for the user defined model and an invalid
	 *         language code
	 */
	String getFormReference(String language);

	/**
	 * @return true for a language code of two lower case letters
	 */
	static boolean isLanguage(String language) {
		return language != null && LANGUAGE_PATTERN.matcher(language).matches();
	}

	/**
	 * @return The external reference of the form of a model, see
	 *         {@link #getFormReference(String)}
	 */
	static String formReference(String key, String language, int criteriaVersion) {
		return FORM_REFERENCE_PREFIX + key + "." + language + ".v" + criteriaVersion;
	}
}
