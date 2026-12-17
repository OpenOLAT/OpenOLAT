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
package org.olat.modules.commtrainer.manager;

import java.util.Optional;

import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerTurnText;

/**
 * Checks and cleans the text of a Learner turn before any model call. The
 * content is not checked: injection text goes to the model as a normal
 * Learner turn.
 * <p>
 * Limits per medium ({@link Limits}); the administrator sets the lengths in
 * <code>CommTrainerModule</code>:
 * <ul>
 * <li>chat: a text of at most {@link Limits#maxTextLength()} characters
 * (default {@link #DEFAULT_MAX_CHAT_LENGTH}), no subject.</li>
 * <li>e-mail: an own text of at most {@link Limits#maxTextLength()}
 * characters (default {@link #DEFAULT_MAX_EMAIL_LENGTH}) with its line
 * breaks, without the verified quote lines of the answered e-mail (a
 * quote line that the Learner typed counts); with the quote lines at most
 * {@link #EMAIL_MAX_TOTAL_LENGTH} characters; a subject of at most
 * {@link #EMAIL_MAX_SUBJECT_LENGTH} characters on one line.</li>
 * </ul>
 * The limits count the text after {@link #cleanText(String)}, thus a line
 * break counts as one character.
 *
 * Initial date: 2026-11-19<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerInputValidator {

	/** The default of the most characters of a chat turn */
	public static final int DEFAULT_MAX_CHAT_LENGTH = 2000;
	/** The default of the most characters of the own text of a Learner e-mail */
	public static final int DEFAULT_MAX_EMAIL_LENGTH = 3000;
	/**
	 * The most characters of the body of a Learner e-mail with its quote
	 * lines: the own text and the quoted earlier e-mail
	 */
	public static final int EMAIL_MAX_TOTAL_LENGTH = 10000;
	/** The most characters of the subject of an e-mail */
	public static final int EMAIL_MAX_SUBJECT_LENGTH = CommTrainerTurnText.MAX_SUBJECT_LENGTH;

	/** The text is blank */
	public static final String ERROR_EMPTY = "error.input.empty";
	/** The chat text is too long, argument {0}: the limit */
	public static final String ERROR_TOO_LONG = "error.input.too.long";
	/** The own text of an e-mail is too long, argument {0}: the limit */
	public static final String ERROR_EMAIL_TOO_LONG = "error.input.email.too.long";
	public static final String ERROR_EMAIL_TOTAL_TOO_LONG = "error.input.email.total.too.long";
	public static final String ERROR_SUBJECT_EMPTY = "error.input.subject.empty";
	public static final String ERROR_SUBJECT_TOO_LONG = "error.input.subject.too.long";

	private CommTrainerInputValidator() {
		//
	}

	/**
	 * The limits of a Learner turn in one medium.
	 *
	 * @param medium The medium
	 * @param maxTextLength The most characters of the chat text, or of the
	 *        own text of an e-mail
	 * @param maxSubjectLength The most characters of the subject, 0 for no
	 *        subject (chat)
	 */
	public record Limits(CommTrainerMedium medium, int maxTextLength, int maxSubjectLength) {

		/**
		 * @return true if a turn of this medium has a subject
		 */
		public boolean isSubject() {
			return maxSubjectLength > 0;
		}

		/**
		 * @return true for an e-mail
		 */
		public boolean isEmail() {
			return medium == CommTrainerMedium.EMAIL;
		}
	}

	/**
	 * @param medium The medium, <code>null</code> counts as chat
	 * @param maxChatLength The most characters of a chat turn
	 * @param maxEmailLength The most characters of the own text of an e-mail
	 * @return The limits of a Learner turn in this medium
	 */
	public static Limits limits(CommTrainerMedium medium, int maxChatLength, int maxEmailLength) {
		if (medium == CommTrainerMedium.EMAIL) {
			return new Limits(CommTrainerMedium.EMAIL, maxEmailLength, EMAIL_MAX_SUBJECT_LENGTH);
		}
		return new Limits(CommTrainerMedium.CHAT, maxChatLength, 0);
	}

	/**
	 * Checks a Learner turn: first the subject, then the text.
	 *
	 * @param limits The limits of the medium of the scenario
	 * @param subject The subject of an e-mail, ignored for the chat
	 * @param text The text of the Learner, the body of an e-mail
	 * @return The i18n key of the first error, or empty if the turn is valid
	 */
	public static Optional<String> validate(Limits limits, String subject, String text) {
		Optional<String> error = validateSubject(limits, subject);
		return error.isPresent() ? error : validateText(limits, text);
	}

	/**
	 * Checks the text of a turn, the body of an e-mail. The text is cleaned
	 * with {@link #cleanText(String)} before it is counted.
	 *
	 * @param limits The limits of the medium of the scenario
	 * @param text The text of the Learner
	 * @return {@link #ERROR_EMPTY}, {@link #ERROR_TOO_LONG} (chat, more than
	 *         {@link Limits#maxTextLength()} characters), {@link #ERROR_EMAIL_TOO_LONG}
	 *         (e-mail, more than {@link Limits#maxTextLength()} characters
	 *         without the verified quote lines; without an answered e-mail
	 *         every quote line counts), {@link #ERROR_EMAIL_TOTAL_TOO_LONG}
	 *         (e-mail, more than {@link #EMAIL_MAX_TOTAL_LENGTH} characters
	 *         with the quote lines), or empty if the text is valid. An e-mail
	 *         of verified quote lines only is empty.
	 */
	public static Optional<String> validateText(Limits limits, String text) {
		return validateText(limits, text, null);
	}

	/**
	 * {@link #validateText(Limits, String)} for the reply to an e-mail: only
	 * the verified quote lines of the answered e-mail are not own text. A
	 * quote line that the Learner typed reaches the models as text of the
	 * Learner, see {@link CommTrainerEmailQuote#forModels(java.util.List, boolean)},
	 * thus it counts towards the limit of the own text.
	 *
	 * @param limits The limits of the medium of the scenario
	 * @param text The text of the Learner
	 * @param answeredText The body of the e-mail that the Learner answers,
	 *        <code>null</code> if there is none: then every quote line counts
	 * @return The i18n key of the error, or empty if the text is valid
	 */
	public static Optional<String> validateText(Limits limits, String text, String answeredText) {
		String cleaned = cleanText(text);
		if (!StringHelper.containsNonWhitespace(cleaned)) {
			return Optional.of(ERROR_EMPTY);
		}
		if (limits.isEmail()) {
			// the verified quote lines of the earlier e-mail are not text of the Learner
			String own = CommTrainerEmailQuote.ownText(cleaned, answeredText);
			if (!StringHelper.containsNonWhitespace(own)) {
				return Optional.of(ERROR_EMPTY);
			}
			if (own.length() > limits.maxTextLength()) {
				return Optional.of(ERROR_EMAIL_TOO_LONG);
			}
			if (cleaned.strip().length() > EMAIL_MAX_TOTAL_LENGTH) {
				return Optional.of(ERROR_EMAIL_TOTAL_TOO_LONG);
			}
		} else if (cleaned.strip().length() > limits.maxTextLength()) {
			return Optional.of(ERROR_TOO_LONG);
		}
		return Optional.empty();
	}

	/**
	 * Checks the subject of an e-mail after {@link #cleanSubject(String)}.
	 *
	 * @param limits The limits of the medium of the scenario
	 * @param subject The subject
	 * @return For the e-mail {@link #ERROR_SUBJECT_EMPTY} or
	 *         {@link #ERROR_SUBJECT_TOO_LONG}. Always empty for the chat, it
	 *         has no subject.
	 */
	public static Optional<String> validateSubject(Limits limits, String subject) {
		if (!limits.isSubject()) {
			return Optional.empty();
		}
		String cleaned = cleanSubject(subject);
		if (cleaned.isEmpty()) {
			return Optional.of(ERROR_SUBJECT_EMPTY);
		}
		if (cleaned.length() > EMAIL_MAX_SUBJECT_LENGTH) {
			return Optional.of(ERROR_SUBJECT_TOO_LONG);
		}
		return Optional.empty();
	}

	/**
	 * Cleans the text of a Learner turn: each line break (CR LF, CR, NEL,
	 * U+2028, U+2029) becomes <code>\n</code>; the control characters except
	 * <code>\n</code> and tab, and the bidirectional control characters are
	 * removed. Paragraphs, empty lines, lists and indentation stay.
	 *
	 * @param text The text, can be <code>null</code>
	 * @return The cleaned text, an empty string for <code>null</code>
	 */
	public static String cleanText(String text) {
		return CommTrainerTurnText.cleanText(text);
	}

	/**
	 * Cleans the body of an e-mail: {@link #cleanText(String)}, then without
	 * whitespace and empty lines at the start and at the end.
	 *
	 * @param text The body, can be <code>null</code>
	 * @return The cleaned body, an empty string for <code>null</code>
	 */
	public static String cleanEmailBody(String text) {
		return CommTrainerTurnText.cleanEmailBody(text);
	}

	/**
	 * Cleans a subject: {@link #cleanText(String)}, then each whitespace run,
	 * line breaks included, becomes one space; no whitespace at the start
	 * and at the end. The subject is thus always one line.
	 *
	 * @param subject The subject, can be <code>null</code>
	 * @return The cleaned subject, an empty string for <code>null</code>
	 */
	public static String cleanSubject(String subject) {
		return CommTrainerTurnText.cleanSubject(subject);
	}
}
