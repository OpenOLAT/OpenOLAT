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

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.logging.log4j.Logger;
import org.olat.core.CoreSpringFactory;
import org.olat.core.logging.Tracing;
import org.olat.core.util.StringHelper;
import org.olat.core.util.Util;
import org.olat.core.util.i18n.I18nManager;
import org.olat.core.util.i18n.I18nModule;

/**
 * The texts of the communication models, in the i18n files of this package.
 * <p>
 * {@link #text(String, String)} reads a text of the instructions or the
 * criteria in one language, without fallback: the I18nManager with the
 * overlay of the instance, with neither the default nor the fallback
 * language. A missing text is <code>null</code>.
 * {@link #translate(String, Locale)} reads a text of the user interface with
 * the fallback of the user interface.
 * <p>
 * Without Spring (unit tests, code that runs before the start of the
 * I18nManager) both read the i18n files of the classpath, without overlay.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
final class CommunicationModelTexts {

	private static final Logger log = Tracing.createLoggerFor(CommunicationModelTexts.class);

	static final String BUNDLE = CommunicationModelTexts.class.getPackage().getName();
	/** The language of a user interface text without Spring when the locale has none */
	private static final String MASTER_LANGUAGE = "de";
	/** The i18n files of the classpath by language, for the code without Spring */
	private static final Map<String, Properties> CLASSPATH_FILES = new ConcurrentHashMap<>();

	private CommunicationModelTexts() {
		//
	}

	/**
	 * @param key The i18n key
	 * @param language A language code
	 * @return The text in this language, stripped, <code>null</code> if the
	 *         language has no text for the key
	 */
	static String text(String key, String language) {
		if (!CommunicationModel.isLanguage(language)) {
			return null;
		}
		String value;
		I18nManager i18nManager = I18nManager.getInstance();
		if (i18nManager == null) {
			value = classpathFile(language).getProperty(key);
		} else {
			I18nModule i18nModule = CoreSpringFactory.getImpl(I18nModule.class);
			Locale locale = i18nModule.getAllLocales().get(language);
			value = locale == null ? null
					: i18nManager.getLocalizedString(BUNDLE, key, null, locale, i18nModule.isOverlayEnabled(), false,
							false, true, 0);
		}
		return StringHelper.containsNonWhitespace(value) ? value.strip() : null;
	}

	/**
	 * @param key The i18n key
	 * @param locale The locale of the user interface
	 * @return The text with the fallback of the user interface
	 */
	static String translate(String key, Locale locale) {
		if (I18nManager.getInstance() != null) {
			return Util.createPackageTranslator(CommunicationModelTexts.class, locale).translate(key);
		}
		String value = text(key, locale == null ? MASTER_LANGUAGE : locale.getLanguage());
		if (value == null) {
			value = text(key, MASTER_LANGUAGE);
		}
		return value == null ? key : value;
	}

	private static Properties classpathFile(String language) {
		return CLASSPATH_FILES.computeIfAbsent(language, lang -> {
			Properties properties = new Properties();
			try (InputStream in = CommunicationModelTexts.class.getResourceAsStream("_i18n/LocalStrings_" + lang + ".properties")) {
				if (in != null) {
					properties.load(in);
				}
			} catch (IOException e) {
				log.warn("Communication Trainer: the texts of the communication models cannot be read: {}", lang, e);
			}
			return properties;
		});
	}
}
