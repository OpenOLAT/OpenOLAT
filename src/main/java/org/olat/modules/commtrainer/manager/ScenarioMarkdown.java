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
package org.olat.modules.commtrainer.manager;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.olat.core.util.StringHelper;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CustomCommunicationModel;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Criterion;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Email;
import org.olat.modules.commtrainer.model.CommTrainerScenario.FacilitatorBriefing;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Frame;
import org.olat.modules.commtrainer.model.CommTrainerScenario.ResponseRule;
import org.olat.modules.commtrainer.model.CommTrainerScenario.SimulatedPerson;

/**
 * The scenario of the course editor as a Markdown file: the export writes
 * it, the import reads it back into the form. The format is a small subset
 * of Markdown with strict rules, read line by line. No Markdown library is
 * involved, the file is never rendered as HTML.
 *
 * <h2>Format 1</h2>
 * <ul>
 * <li><b>Encoding:</b> UTF-8, line breaks LF. The import accepts CRLF and CR
 * and a byte order mark. Limits of the import: {@link #MAX_BYTES} bytes,
 * {@link #MAX_LINES} lines, strict UTF-8, no NUL character.</li>
 * <li><b>Title:</b> the first line is <code># &lt;title&gt;</code>, the
 * title of the scenario. A level-1 heading is allowed only there.</li>
 * <li><b>Intro:</b> the lines after the title that start with
 * <code>&gt;</code> and the blank lines between them. One of them must be
 * <code>&gt; OpenOlat Communication Trainer scenario, format 1</code>; an
 * unknown version refuses the file. The other intro lines are ignored. A
 * line that starts with <code>&gt;</code> after the intro is an error.</li>
 * <li><b>Sections:</b> <code>## &lt;text&gt;</code> separates the sections
 * as in the editor. The text is ignored. Text after a section heading and
 * before the next field heading is an error.</li>
 * <li><b>Fields:</b> <code>### &lt;label&gt; (&lt;key&gt;)</code>. The key is
 * a key of {@link ScenarioFields}; the label is ignored. A field that only
 * the AI roles see has the token <code>hidden</code>:
 * <code>(&lt;key&gt;, hidden)</code>; the import accepts the token on any
 * field and ignores it. An unknown key, an unknown token and a key twice
 * refuse the file. A missing field is empty after the import.</li>
 * <li><b>Text fields:</b> the lines under the heading, blank lines at the
 * start and the end removed, line breaks kept, the text stripped.</li>
 * <li><b>List fields</b> (<code>successConditions</code>,
 * <code>hiddenInterests</code>, <code>responseRules</code>,
 * <code>observationFocus</code>, <code>abortCriteria</code>): one
 * <code>- &lt;entry&gt;</code> per entry, blank lines allowed. Any other line
 * is an error.</li>
 * <li><b>Choice fields</b> (listed below): one line with the stable
 * value, empty for the default. <code>model</code>: the key of an enabled
 * communication model, for example <code>ActiveListening</code>;
 * <code>language</code>: the code of a language of the scenarios, for
 * example <code>de</code>, empty for the language of the form;
 * <code>register</code>: <code>Sie</code> or <code>du</code>;
 * <code>maxLearnerTurns</code>: a number, empty for the default of the
 * medium; <code>voice</code>: <code>female</code> or <code>male</code>,
 * empty for the voice of the instance; <code>voiceMood</code>: a mood of
 * <code>CommTrainerVoiceStyle</code>, empty for none;
 * <code>interventionLevel</code>: 0 to 3, empty for the default;
 * <code>channel</code>: <code>chat</code> or <code>email</code>, empty for
 * chat. The export lists the values in brackets in the label.</li>
 * <li><b>Medium:</b> the fields <code>learnerName</code>,
 * <code>learnerAddress</code>, <code>simulatedPersonAddress</code>,
 * <code>emailSubject</code> and <code>simulatedPersonSignature</code> are
 * allowed only with <code>channel</code> <code>email</code>, the fields
 * <code>voice</code> and <code>voiceMood</code> only with <code>chat</code>.</li>
 * <li><b>Model:</b> the text field <code>communicationModel</code>, the name
 * of the model of the Author, is allowed only with the model
 * <code>Custom</code>. A model of OpenOlat takes its name in the language
 * of the scenario from the model. An unknown model, a model that is not
 * enabled and a language that is not a language of the scenarios refuse
 * the file, see {@link ImportRules}.</li>
 * <li><b>Criteria:</b> <code>### &lt;name&gt; (criterion)</code>, in the
 * section of the rubric. Flags after the key: <code>focus</code>,
 * <code>reaction</code>, <code>spelling</code> or
 * <code>spelling 7/4/1/0</code> (with the smallest number of findings for
 * the levels 0 to 3). Under the heading the description (as a text field),
 * then the 4 level texts <code>0. &lt;text&gt;</code> to
 * <code>3. &lt;text&gt;</code> in this order. A line after the levels and
 * another number of levels refuse the file.</li>
 * <li><b>Escaping:</b> a line of a text field or a description that starts
 * with <code>#</code>, <code>&gt;</code>, <code>\</code>, <code>-</code>
 * followed by a blank or the end of the line, or a number with a dot
 * followed by a blank or the end of the line, gets a backslash in front.
 * The import removes one backslash at the start of such a line. A list
 * marker or a level marker without a backslash in a text field is an
 * error. List entries, level texts and choice values are not escaped: they
 * follow their marker.</li>
 * </ul>
 * Messages of a refused file name the line and the rule, with a short,
 * HTML-escaped excerpt at most. No text of the file goes into the log.
 *
 * Initial date: 2026-12-09<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public final class ScenarioMarkdown {

	public static final int FORMAT_VERSION = 1;
	/** The largest file of the import */
	public static final int MAX_BYTES = 200 * 1024;
	/** The most lines of a file of the import */
	public static final int MAX_LINES = 2000;
	/**
	 * The most characters of a line of a file of the import. The longest
	 * text of a field ({@link ScenarioFields#MAX_TEXT_LENGTH}) with its
	 * markup fits into one line.
	 */
	public static final int MAX_LINE_LENGTH = 5000;
	/** The marker of the format in the intro, followed by the version */
	static final String FORMAT_MARKER = "OpenOlat Communication Trainer scenario, format";
	/** The i18n key of the hint for the reader in the intro */
	public static final String INTRO_KEY = "markdown.intro";

	static final String CRITERION = "criterion";
	static final String HIDDEN = "hidden";
	static final String FOCUS = "focus";
	static final String SPELLING = "spelling";
	static final String REACTION = "reaction";

	/** The sections of the course editor, the keys of the view of the editor */
	static final String SECTION_MODEL = "model";
	static final String SECTION_SCENARIO = "scenario";
	static final String SECTION_PERSON = "person";
	static final String SECTION_GOAL = "goal";
	static final String SECTION_FACILITATION = "facilitation";
	static final String SECTION_EVALUATION = "evaluation";
	static final String SECTION_RUBRIC = "rubric";
	static final String SECTION_MEDIUM = "medium";
	private static final List<String> SECTIONS = List.of(SECTION_MODEL, SECTION_SCENARIO, SECTION_PERSON,
			SECTION_GOAL, SECTION_FACILITATION, SECTION_EVALUATION, SECTION_RUBRIC, SECTION_MEDIUM);

	/** The most characters of a file name without the extension */
	static final int MAX_FILE_NAME_LENGTH = 60;
	static final String DEFAULT_FILE_NAME = "scenario";
	public static final String FILE_EXTENSION = ".md";

	/** {0} the most kilobytes */
	public static final String MSG_SIZE = "markdown.error.size";
	public static final String MSG_ENCODING = "markdown.error.encoding";
	/** {0} the line */
	public static final String MSG_NUL = "markdown.error.nul";
	/** {0} the most lines */
	public static final String MSG_LINES = "markdown.error.lines";
	/** {0} the line, {1} the most characters of a line */
	public static final String MSG_LINE_LENGTH = "markdown.error.line.length";
	public static final String MSG_TITLE = "markdown.error.title";
	public static final String MSG_VERSION_MISSING = "markdown.error.version.missing";
	/** The messages below: {0} the line, {1} the excerpt */
	public static final String MSG_VERSION_UNKNOWN = "markdown.error.version.unknown";
	public static final String MSG_HEADING = "markdown.error.heading";
	public static final String MSG_FIELD_UNKNOWN = "markdown.error.field.unknown";
	public static final String MSG_FIELD_TWICE = "markdown.error.field.twice";
	public static final String MSG_OUTSIDE = "markdown.error.outside";
	public static final String MSG_QUOTE = "markdown.error.quote";
	public static final String MSG_LIST_IN_TEXT = "markdown.error.list.in.text";
	public static final String MSG_TEXT_IN_LIST = "markdown.error.text.in.list";
	public static final String MSG_CHOICE = "markdown.error.choice";
	public static final String MSG_LEVELS = "markdown.error.levels";
	public static final String MSG_MEDIUM = "markdown.error.medium";
	public static final String MSG_MODEL_UNKNOWN = "markdown.error.model.unknown";
	public static final String MSG_MODEL_DISABLED = "markdown.error.model.disabled";
	public static final String MSG_MODEL_NAME = "markdown.error.model.name";
	public static final String MSG_LANGUAGE = "markdown.error.language";

	private enum Kind { TEXT, LIST, CHOICE }

	/**
	 * @param medium The only medium of the field, <code>null</code> for both
	 * @param customModel true for a field of the user defined model only
	 */
	private record FieldSpec(String key, String section, Kind kind, boolean hidden, CommTrainerMedium medium,
			boolean customModel) {

		FieldSpec(String key, String section, Kind kind, boolean hidden, CommTrainerMedium medium) {
			this(key, section, kind, hidden, medium, false);
		}

		boolean belongsTo(CommTrainerMedium m) {
			return medium == null || medium == m;
		}

		boolean belongsTo(CommTrainerMedium m, String modelKey) {
			return belongsTo(m) && (!customModel || CustomCommunicationModel.KEY.equals(modelKey));
		}
	}

	/** The fields in the order of the course editor */
	private static final List<FieldSpec> FIELDS = List.of(
			new FieldSpec(ScenarioFields.MODEL, SECTION_MODEL, Kind.CHOICE, false, null),
			new FieldSpec(ScenarioFields.MODEL_NAME, SECTION_MODEL, Kind.TEXT, false, null, true),
			new FieldSpec(ScenarioFields.CONVERSATION_GOAL, SECTION_MODEL, Kind.TEXT, false, null),
			new FieldSpec(ScenarioFields.SETTING, SECTION_SCENARIO, Kind.TEXT, false, null),
			new FieldSpec(ScenarioFields.LEARNER_BRIEFING, SECTION_SCENARIO, Kind.TEXT, false, null),
			new FieldSpec(ScenarioFields.LEARNER_NAME, SECTION_SCENARIO, Kind.TEXT, false, CommTrainerMedium.EMAIL),
			new FieldSpec(ScenarioFields.LEARNER_ADDRESS, SECTION_SCENARIO, Kind.TEXT, false, CommTrainerMedium.EMAIL),
			new FieldSpec(ScenarioFields.REGISTER, SECTION_SCENARIO, Kind.CHOICE, false, null),
			new FieldSpec(ScenarioFields.MAX_LEARNER_TURNS, SECTION_SCENARIO, Kind.CHOICE, false, null),
			new FieldSpec(ScenarioFields.PERSON_NAME, SECTION_PERSON, Kind.TEXT, false, null),
			new FieldSpec(ScenarioFields.PERSON_ADDRESS, SECTION_PERSON, Kind.TEXT, false, CommTrainerMedium.EMAIL),
			new FieldSpec(ScenarioFields.PERSON_ROLE, SECTION_PERSON, Kind.TEXT, false, null),
			new FieldSpec(ScenarioFields.LEARNER_ROLE, SECTION_PERSON, Kind.TEXT, true, null),
			new FieldSpec(ScenarioFields.PERSON_SITUATION, SECTION_PERSON, Kind.TEXT, true, null),
			new FieldSpec(ScenarioFields.PERSONA, SECTION_PERSON, Kind.TEXT, true, null),
			new FieldSpec(ScenarioFields.VOICE, SECTION_PERSON, Kind.CHOICE, false, CommTrainerMedium.CHAT),
			new FieldSpec(ScenarioFields.VOICE_MOOD, SECTION_PERSON, Kind.CHOICE, false, CommTrainerMedium.CHAT),
			new FieldSpec(ScenarioFields.EMAIL_SUBJECT, SECTION_PERSON, Kind.TEXT, false, CommTrainerMedium.EMAIL),
			new FieldSpec(ScenarioFields.OPENING_LINE, SECTION_PERSON, Kind.TEXT, false, null),
			new FieldSpec(ScenarioFields.PERSON_SIGNATURE, SECTION_PERSON, Kind.TEXT, false, CommTrainerMedium.EMAIL),
			new FieldSpec(ScenarioFields.SURFACE_TOPICS, SECTION_PERSON, Kind.TEXT, true, null),
			new FieldSpec(ScenarioFields.DISCLOSURE_BLOCKERS, SECTION_PERSON, Kind.TEXT, true, null),
			new FieldSpec(ScenarioFields.HIDDEN_INTERESTS, SECTION_PERSON, Kind.LIST, true, null),
			new FieldSpec(ScenarioFields.RESPONSE_RULES, SECTION_PERSON, Kind.LIST, true, null),
			new FieldSpec(ScenarioFields.ANTI_PATTERNS, SECTION_PERSON, Kind.TEXT, true, null),
			new FieldSpec(ScenarioFields.RESTRAINT_RULE, SECTION_PERSON, Kind.TEXT, true, null),
			new FieldSpec(ScenarioFields.CLOSING_RULE, SECTION_PERSON, Kind.TEXT, true, null),
			new FieldSpec(ScenarioFields.TOPIC_LIMITS, SECTION_PERSON, Kind.TEXT, true, null),
			new FieldSpec(ScenarioFields.SUCCESS_CONDITIONS, SECTION_GOAL, Kind.LIST, true, null),
			new FieldSpec(ScenarioFields.ABORT_CRITERIA, SECTION_GOAL, Kind.LIST, true, null),
			new FieldSpec(ScenarioFields.INTERVENTION_LEVEL, SECTION_FACILITATION, Kind.CHOICE, false, null),
			new FieldSpec(ScenarioFields.OBSERVATION_FOCUS, SECTION_FACILITATION, Kind.LIST, true, null),
			new FieldSpec(ScenarioFields.STUCK_SIGNAL, SECTION_FACILITATION, Kind.TEXT, true, null),
			new FieldSpec(ScenarioFields.DEVIATION_EXAMPLES, SECTION_FACILITATION, Kind.TEXT, true, null),
			new FieldSpec(ScenarioFields.SUMMARY_QUESTION, SECTION_EVALUATION, Kind.TEXT, true, null),
			new FieldSpec(ScenarioFields.MEDIUM, SECTION_MEDIUM, Kind.CHOICE, false, null),
			new FieldSpec(ScenarioFields.LANGUAGE, SECTION_MEDIUM, Kind.CHOICE, false, null));
	private static final Map<String, FieldSpec> SPECS = new HashMap<>();
	static {
		for (FieldSpec spec : FIELDS) {
			SPECS.put(spec.key(), spec);
		}
	}

	private static final List<String> REGISTERS = List.of("Sie", "du");
	private static final List<String> VOICES = List.of(CommTrainerVoiceStyle.FEMALE, CommTrainerVoiceStyle.MALE);
	private static final List<String> MOODS = CommTrainerVoiceStyle.MOODS.stream().sorted().toList();
	private static final List<String> LEVELS = List.of("0", "1", "2", "3");
	private static final List<String> MEDIA = List.of(CommTrainerMedium.CHAT.code(), CommTrainerMedium.EMAIL.code());

	/** The byte order mark that some editors write at the start of a UTF-8 file */
	private static final char BYTE_ORDER_MARK = 0xFEFF;
	private static final Pattern LINE_BREAK = Pattern.compile("\r\n|\r|\n");
	private static final Pattern KEYED_HEADING = Pattern.compile("(.*)\\(([^()]*)\\)");
	private static final Pattern VERSION = Pattern.compile(">[ \\t]*" + Pattern.quote(FORMAT_MARKER) + "[ \\t]+(\\S+)[ \\t]*");
	private static final Pattern LIST_ITEM = Pattern.compile("-(?:[ \\t]+(.*))?");
	private static final Pattern LEVEL_ITEM = Pattern.compile("(\\d+)\\.(?:[ \\t]+(.*))?");
	/** A content line that the import would read as a marker */
	private static final Pattern NEEDS_ESCAPE = Pattern.compile("[#>\\\\]|-(?:[ \\t]|$)|\\d+\\.(?:[ \\t]|$)");
	private static final Pattern SPELLING_TOKEN = Pattern.compile(SPELLING
			+ "(?:[ \\t]+(\\d{1,3})/(\\d{1,3})/(\\d{1,3})/(\\d{1,3}))?");
	private static final Pattern TURNS = Pattern.compile("\\d{1,3}");
	private static final Pattern WHITESPACE = Pattern.compile("\\s+");

	private ScenarioMarkdown() {
		//
	}

	/**
	 * A refused file: the i18n key of the message and its arguments, the
	 * line and an escaped excerpt for the structure rules.
	 */
	public record Problem(String messageKey, List<String> args) {

		public Problem {
			args = args == null ? List.of() : List.copyOf(args);
		}

		static Problem of(String messageKey, Object... args) {
			return new Problem(messageKey, Arrays.stream(args).map(String::valueOf).toList());
		}

		public String[] argsArray() {
			return args.toArray(new String[0]);
		}
	}

	/**
	 * One criterion of the file.
	 *
	 * @param minFindings The numbers of the token <code>spelling</code>,
	 *        <code>null</code> without numbers
	 */
	public record ImportedCriterion(String name, String description, boolean focus, List<String> levels,
			boolean spelling, boolean reaction, List<Integer> minFindings) {
		//
	}

	/**
	 * What the import accepts.
	 *
	 * @param models The known communication models by key
	 * @param enabledModels The keys of the models that a file can name
	 * @param languages The language codes that a file can name
	 */
	public record ImportRules(Map<String, CommunicationModel> models, Set<String> enabledModels,
			List<String> languages) {

		public ImportRules {
			models = models == null ? Map.of() : Map.copyOf(models);
			enabledModels = enabledModels == null ? Set.of() : Set.copyOf(enabledModels);
			languages = languages == null ? List.of() : List.copyOf(languages);
		}

		/**
		 * @param models All communication models
		 * @param enabledModels The models that a file can name
		 * @param languages The language codes that a file can name
		 */
		public static ImportRules of(Collection<CommunicationModel> models, Collection<CommunicationModel> enabledModels,
				Collection<String> languages) {
			Map<String, CommunicationModel> byKey = new HashMap<>();
			models.forEach(m -> byKey.put(m.getKey(), m));
			Set<String> enabled = new HashSet<>();
			enabledModels.forEach(m -> enabled.add(m.getKey()));
			return new ImportRules(byKey, enabled, new ArrayList<>(languages));
		}
	}

	/**
	 * The content of a file without structure errors.
	 *
	 * @param values The text and choice fields of the file, by key
	 * @param lists The list fields of the file, by key
	 * @param model The model of the field <code>model</code>,
	 *        <code>null</code> without a model
	 */
	public record Imported(String title, Map<String, String> values, Map<String, List<String>> lists,
			List<ImportedCriterion> criteria, CommunicationModel model) {

		public Imported {
			values = Map.copyOf(values);
			lists = Map.copyOf(lists);
			criteria = List.copyOf(criteria);
		}

		String value(String key) {
			return values.getOrDefault(key, "");
		}

		List<String> list(String key) {
			return lists.getOrDefault(key, List.of());
		}
	}

	/**
	 * @param imported The content, <code>null</code> for a refused file
	 * @param problem The reason of the refusal, <code>null</code> for a read file
	 */
	public record Reading(Imported imported, Problem problem) {
		//
	}

	/**
	 * @param scenario The scenario of the file over the scenario of the form
	 * @param ignoredCriteria The names of the criteria of the file without a
	 *        criterion of the same name in the rubric of the form
	 */
	public record Applied(CommTrainerScenario scenario, List<String> ignoredCriteria) {

		public Applied {
			ignoredCriteria = List.copyOf(ignoredCriteria);
		}
	}

	/**
	 * @param s The scenario, with the blocks of the person, the Facilitator
	 *        and the frame
	 * @param labels The translation of an i18n key of the course editor, in
	 *        the medium of the scenario
	 * @param modelKeys The keys of the communication models of the choice
	 * @param languages The language codes of the choice
	 * @return The Markdown file, lines with LF
	 */
	public static String write(CommTrainerScenario s, Function<String, String> labels, Collection<String> modelKeys,
			Collection<String> languages) {
		CommTrainerMedium medium = s.medium();
		StringBuilder sb = new StringBuilder(16384);
		line(sb, ("# " + singleLine(s.title())).strip());
		line(sb, "");
		line(sb, "> " + FORMAT_MARKER + " " + FORMAT_VERSION);
		line(sb, "> " + oneLine(labels.apply(INTRO_KEY)));

		for (String section : SECTIONS) {
			line(sb, "");
			if (SECTION_RUBRIC.equals(section)) {
				line(sb, "## " + oneLine(labels.apply("field.rubric")));
				writeCriteria(sb, s.criteria());
				continue;
			}
			line(sb, "## " + oneLine(labels.apply("section." + section)));
			for (FieldSpec spec : FIELDS) {
				if (spec.section().equals(section) && spec.belongsTo(medium, s.modelKey())) {
					writeField(sb, spec, s, labels, modelKeys, languages);
				}
			}
		}
		return sb.toString();
	}

	private static void writeField(StringBuilder sb, FieldSpec spec, CommTrainerScenario s,
			Function<String, String> labels, Collection<String> modelKeys, Collection<String> languages) {
		String labelKey = s.isEmailMedium() && ScenarioFields.OPENING_LINE.equals(spec.key())
				? "field.emailOpeningLine" : "field." + spec.key();
		StringBuilder heading = new StringBuilder("### ").append(oneLine(labels.apply(labelKey)));
		List<String> values = allowedValues(spec.key(), modelKeys, languages);
		if (!values.isEmpty()) {
			heading.append(" [").append(String.join(" | ", values)).append(']');
		}
		heading.append(" (").append(spec.key());
		if (spec.hidden()) {
			heading.append(", ").append(HIDDEN);
		}
		heading.append(')');
		line(sb, "");
		line(sb, heading.toString());
		List<String> lines = new ArrayList<>();
		switch (spec.kind()) {
			case TEXT -> lines.addAll(textLines(textOf(s, spec.key())));
			case LIST -> {
				for (String entry : listOf(s, spec.key())) {
					lines.add(("- " + singleLine(entry)).strip());
				}
			}
			case CHOICE -> {
				String value = singleLine(choiceOf(s, spec.key()));
				if (!value.isEmpty()) {
					lines.add(value);
				}
			}
		}
		block(sb, lines);
	}

	private static void writeCriteria(StringBuilder sb, List<Criterion> criteria) {
		if (criteria == null) {
			return;
		}
		for (Criterion criterion : criteria) {
			if (criterion == null) {
				continue;
			}
			StringBuilder heading = new StringBuilder("### ").append(singleLine(criterion.name())).append(" (").append(CRITERION);
			if (criterion.focus()) {
				heading.append(", ").append(FOCUS);
			}
			if (criterion.spelling()) {
				heading.append(", ").append(SPELLING);
				List<Integer> minimums = criterion.minFindings();
				if (minimums != null && minimums.size() == ScenarioValidator.NUMBER_OF_LEVELS && !minimums.contains(null)) {
					heading.append(' ').append(String.join("/", minimums.stream().map(String::valueOf).toList()));
				}
			}
			if (criterion.reaction()) {
				heading.append(", ").append(REACTION);
			}
			heading.append(')');
			line(sb, "");
			line(sb, heading.toString());
			block(sb, textLines(criterion.description()));
			List<String> levels = new ArrayList<>();
			if (criterion.levels() != null) {
				for (int i = 0; i < criterion.levels().size(); i++) {
					levels.add((i + ". " + singleLine(criterion.levels().get(i))).strip());
				}
			}
			block(sb, levels);
		}
	}

	/**
	 * A text with its line breaks, each line escaped if the import would
	 * read it as a marker.
	 */
	private static List<String> textLines(String text) {
		List<String> lines = new ArrayList<>();
		if (text != null && !text.isEmpty()) {
			for (String line : LINE_BREAK.split(text, -1)) {
				lines.add(escape(line));
			}
		}
		return lines;
	}

	/**
	 * The lines after a blank line, nothing for no lines: one blank line
	 * between the blocks of the file.
	 */
	private static void block(StringBuilder sb, List<String> lines) {
		if (!lines.isEmpty()) {
			line(sb, "");
			lines.forEach(l -> line(sb, l));
		}
	}

	/**
	 * @return The line with a backslash in front if it starts like a marker
	 */
	static String escape(String line) {
		return NEEDS_ESCAPE.matcher(line).lookingAt() ? "\\" + line : line;
	}

	/**
	 * @return The line without the backslash of {@link #escape(String)}
	 */
	static String unescape(String line) {
		return line.startsWith("\\") ? line.substring(1) : line;
	}

	private static void line(StringBuilder sb, String line) {
		sb.append(line).append('\n');
	}

	/**
	 * A value in one line: the line breaks of a value that the format writes
	 * in one line become blanks, the other whitespace stays.
	 */
	private static String singleLine(String text) {
		return text == null ? "" : LINE_BREAK.matcher(text).replaceAll(" ").strip();
	}

	/**
	 * A label in one line with single blanks.
	 */
	private static String oneLine(String text) {
		return text == null ? "" : WHITESPACE.matcher(text).replaceAll(" ").strip();
	}

	private static List<String> allowedValues(String key, Collection<String> modelKeys, Collection<String> languages) {
		return switch (key) {
			case ScenarioFields.MODEL -> List.copyOf(modelKeys);
			case ScenarioFields.LANGUAGE -> List.copyOf(languages);
			case ScenarioFields.REGISTER -> REGISTERS;
			case ScenarioFields.VOICE -> VOICES;
			case ScenarioFields.VOICE_MOOD -> MOODS;
			case ScenarioFields.INTERVENTION_LEVEL -> LEVELS;
			case ScenarioFields.MEDIUM -> MEDIA;
			default -> List.of();
		};
	}

	private static String textOf(CommTrainerScenario s, String key) {
		SimulatedPerson p = s.simulatedPerson();
		FacilitatorBriefing b = s.facilitatorBriefing();
		Email e = s.email();
		return switch (key) {
			case ScenarioFields.MODEL_NAME -> s.communicationModel();
			case ScenarioFields.CONVERSATION_GOAL -> s.conversationGoal();
			case ScenarioFields.SETTING -> s.setting();
			case ScenarioFields.LEARNER_BRIEFING -> s.learnerBriefing();
			case ScenarioFields.LEARNER_NAME -> e == null ? null : e.learnerName();
			case ScenarioFields.LEARNER_ADDRESS -> e == null ? null : e.learnerAddress();
			case ScenarioFields.PERSON_ADDRESS -> e == null ? null : e.simulatedPersonAddress();
			case ScenarioFields.EMAIL_SUBJECT -> e == null ? null : e.subject();
			case ScenarioFields.PERSON_SIGNATURE -> e == null ? null : e.simulatedPersonSignature();
			case ScenarioFields.PERSON_NAME -> p.name();
			case ScenarioFields.PERSON_ROLE -> p.role();
			case ScenarioFields.LEARNER_ROLE -> p.learnerRole();
			case ScenarioFields.PERSON_SITUATION -> p.situation();
			case ScenarioFields.PERSONA -> p.persona();
			case ScenarioFields.OPENING_LINE -> p.openingLine();
			case ScenarioFields.SURFACE_TOPICS -> p.surfaceTopics();
			case ScenarioFields.DISCLOSURE_BLOCKERS -> p.disclosureBlockers();
			case ScenarioFields.ANTI_PATTERNS -> p.antiPatterns();
			case ScenarioFields.RESTRAINT_RULE -> p.restraintRule();
			case ScenarioFields.CLOSING_RULE -> p.closingRule();
			case ScenarioFields.TOPIC_LIMITS -> s.frame().topicLimits();
			case ScenarioFields.STUCK_SIGNAL -> b.stuckSignal();
			case ScenarioFields.DEVIATION_EXAMPLES -> b.deviationExamples();
			case ScenarioFields.SUMMARY_QUESTION -> b.summaryQuestion();
			default -> throw new IllegalArgumentException("No text field: " + key);
		};
	}

	private static List<String> listOf(CommTrainerScenario s, String key) {
		List<String> entries = switch (key) {
			case ScenarioFields.SUCCESS_CONDITIONS -> s.successConditions();
			case ScenarioFields.HIDDEN_INTERESTS -> s.simulatedPerson().hiddenInterests();
			case ScenarioFields.RESPONSE_RULES -> s.simulatedPerson().responseRules() == null ? null
					: s.simulatedPerson().responseRules().stream().map(r -> r == null ? null : r.rule()).toList();
			case ScenarioFields.OBSERVATION_FOCUS -> s.facilitatorBriefing().observationFocus();
			case ScenarioFields.ABORT_CRITERIA -> s.facilitatorBriefing().abortCriteria();
			default -> throw new IllegalArgumentException("No list field: " + key);
		};
		return entries == null ? List.of() : entries;
	}

	private static String choiceOf(CommTrainerScenario s, String key) {
		Frame frame = s.frame();
		return switch (key) {
			case ScenarioFields.MODEL -> s.modelKey();
			case ScenarioFields.REGISTER -> s.simulatedPerson().register();
			case ScenarioFields.MAX_LEARNER_TURNS -> Integer.toString(frame.maxLearnerTurns());
			case ScenarioFields.VOICE -> s.simulatedPerson().voice();
			case ScenarioFields.VOICE_MOOD -> s.simulatedPerson().voiceMood();
			// a missing level stays missing: it is the default of the form
			case ScenarioFields.INTERVENTION_LEVEL -> frame.interventionLevel() == null ? null : frame.interventionLevel().toString();
			case ScenarioFields.MEDIUM -> s.medium().code();
			case ScenarioFields.LANGUAGE -> s.language();
			default -> throw new IllegalArgumentException("No choice field: " + key);
		};
	}

	/**
	 * @param title The title of the scenario, can be <code>null</code>
	 * @return A safe file name with the extension <code>.md</code>: letters
	 *         and digits of the title without accents, underscores, at most
	 *         {@link #MAX_FILE_NAME_LENGTH} characters
	 */
	public static String fileName(String title) {
		String name = StringHelper.transformDisplayNameToFileSystemName(singleLine(title));
		if (name.length() > MAX_FILE_NAME_LENGTH) {
			name = name.substring(0, MAX_FILE_NAME_LENGTH);
		}
		name = name.replaceAll("^_+|_+$", "");
		return (name.isEmpty() ? DEFAULT_FILE_NAME : name) + FILE_EXTENSION;
	}

	/**
	 * Reads a file of the import: the limits first, then the structure.
	 *
	 * @param bytes The content of the file
	 * @param rules The models and the languages that the file can name
	 * @return The content or the reason of the refusal
	 */
	public static Reading read(byte[] bytes, ImportRules rules) {
		if (bytes.length > MAX_BYTES) {
			return refused(Problem.of(MSG_SIZE, Integer.valueOf(MAX_BYTES / 1024)));
		}
		String text = decode(bytes);
		if (text == null) {
			return refused(Problem.of(MSG_ENCODING));
		}
		return read(text, rules);
	}

	/**
	 * @param bytes The content of a file
	 * @return The text in strict UTF-8 without a byte order mark,
	 *         <code>null</code> if the bytes are no UTF-8
	 */
	public static String decode(byte[] bytes) {
		try {
			String text = StandardCharsets.UTF_8.newDecoder()
					.onMalformedInput(CodingErrorAction.REPORT)
					.onUnmappableCharacter(CodingErrorAction.REPORT)
					.decode(ByteBuffer.wrap(bytes)).toString();
			return !text.isEmpty() && text.charAt(0) == BYTE_ORDER_MARK ? text.substring(1) : text;
		} catch (CharacterCodingException e) {
			return null;
		}
	}

	/**
	 * @param problem The reason of a refused file
	 * @return true for a limit of the upload (size, encoding, binary
	 *         content): no text to use; false for a rule of the format
	 */
	public static boolean isHardLimit(Problem problem) {
		return problem != null && (MSG_SIZE.equals(problem.messageKey()) || MSG_ENCODING.equals(problem.messageKey())
				|| MSG_NUL.equals(problem.messageKey()));
	}

	/**
	 * @param text The decoded content of the file
	 * @param rules The models and the languages that the file can name
	 * @return The content or the reason of the refusal
	 */
	public static Reading read(String text, ImportRules rules) {
		String content = !text.isEmpty() && text.charAt(0) == BYTE_ORDER_MARK ? text.substring(1) : text;
		int nul = content.indexOf('\0');
		if (nul >= 0) {
			return refused(Problem.of(MSG_NUL, Integer.valueOf(lineOf(content, nul))));
		}
		String[] lines = LINE_BREAK.split(content, -1);
		int count = lines.length > 0 && lines[lines.length - 1].isEmpty() ? lines.length - 1 : lines.length;
		if (count > MAX_LINES) {
			return refused(Problem.of(MSG_LINES, Integer.valueOf(MAX_LINES)));
		}
		for (int i = 0; i < count; i++) {
			if (lines[i].length() > MAX_LINE_LENGTH) {
				return refused(Problem.of(MSG_LINE_LENGTH, Integer.valueOf(i + 1), Integer.valueOf(MAX_LINE_LENGTH)));
			}
		}
		try {
			return new Reading(new Parser(lines, rules).parse(), null);
		} catch (StructureException e) {
			return refused(e.problem);
		}
	}

	private static Reading refused(Problem problem) {
		return new Reading(null, problem);
	}

	/**
	 * A heading line: the number of leading <code>#</code> and the text after
	 * them, without the spaces and tabs at its start and its end.
	 */
	private record Heading(int level, String text) {
		//
	}

	/**
	 * Plain string code instead of a pattern: linear for every line.
	 *
	 * @return The heading, <code>null</code> if the line does not start with
	 *         <code>#</code> or holds a line separator
	 */
	private static Heading parseHeading(String line) {
		if (!line.startsWith("#") || line.indexOf('\u0085') >= 0 || line.indexOf('\u2028') >= 0
				|| line.indexOf('\u2029') >= 0) {
			return null;
		}
		int level = 0;
		while (level < line.length() && line.charAt(level) == '#') {
			level++;
		}
		int start = level;
		int end = line.length();
		while (start < end && isSpaceOrTab(line.charAt(start))) {
			start++;
		}
		while (end > start && isSpaceOrTab(line.charAt(end - 1))) {
			end--;
		}
		return new Heading(level, line.substring(start, end));
	}

	private static boolean isSpaceOrTab(char c) {
		return c == ' ' || c == '\t';
	}

	private static int lineOf(String text, int index) {
		int line = 1;
		for (int i = 0; i < index; i++) {
			char c = text.charAt(i);
			if (c == '\n' || (c == '\r' && (i + 1 >= text.length() || text.charAt(i + 1) != '\n'))) {
				line++;
			}
		}
		return line;
	}

	/**
	 * The scenario of the form with the content of the file. Every field of
	 * the format comes from the file, a missing field is empty. The language
	 * stays the one of the form if the file has none; without a form and
	 * without a language in the file the scenario has no language, and the
	 * check of the scenario reports it. A model of
	 * OpenOlat gets its name in the language of the scenario, the user
	 * defined model the name of the file. A response rule with the same text
	 * at the same position keeps its id.
	 * <p>
	 * Without a form the criteria of the file become the criteria of the
	 * scenario, with the ids <code>K1</code> to <code>Kn</code>. With a form
	 * its rubric stays: a criterion of the rubric takes the description and
	 * the focus of the first criterion of the file with the same name (after
	 * a trim); the other criteria of the file are ignored.
	 *
	 * @param imported The content of the file
	 * @param base The scenario of the form
	 * @param formSelected true if the course element has a form
	 * @return The scenario and the ignored criteria
	 */
	public static Applied apply(Imported imported, CommTrainerScenario base, boolean formSelected) {
		CommTrainerMedium medium = CommTrainerMedium.EMAIL.code().equals(imported.value(ScenarioFields.MEDIUM))
				? CommTrainerMedium.EMAIL : CommTrainerMedium.CHAT;
		Email email = null;
		if (medium == CommTrainerMedium.EMAIL) {
			email = new Email(imported.value(ScenarioFields.EMAIL_SUBJECT), imported.value(ScenarioFields.PERSON_ADDRESS),
					imported.value(ScenarioFields.PERSON_SIGNATURE), imported.value(ScenarioFields.LEARNER_NAME),
					imported.value(ScenarioFields.LEARNER_ADDRESS));
		}

		SimulatedPerson basePerson = base == null ? null : base.simulatedPerson();
		List<ResponseRule> rules = ScenarioLines.parseRules(ScenarioLines.join(imported.list(ScenarioFields.RESPONSE_RULES)),
				basePerson == null ? null : basePerson.responseRules());
		SimulatedPerson person = new SimulatedPerson(imported.value(ScenarioFields.PERSON_NAME),
				imported.value(ScenarioFields.PERSON_ROLE), imported.value(ScenarioFields.PERSON_SITUATION),
				imported.value(ScenarioFields.PERSONA), emptyToNull(imported.value(ScenarioFields.REGISTER)),
				imported.value(ScenarioFields.OPENING_LINE), imported.list(ScenarioFields.HIDDEN_INTERESTS), rules,
				imported.value(ScenarioFields.LEARNER_ROLE), imported.value(ScenarioFields.SURFACE_TOPICS),
				imported.value(ScenarioFields.DISCLOSURE_BLOCKERS), imported.value(ScenarioFields.ANTI_PATTERNS),
				imported.value(ScenarioFields.RESTRAINT_RULE), imported.value(ScenarioFields.CLOSING_RULE),
				emptyToNull(imported.value(ScenarioFields.VOICE)), emptyToNull(imported.value(ScenarioFields.VOICE_MOOD)));
		FacilitatorBriefing briefing = new FacilitatorBriefing(imported.list(ScenarioFields.OBSERVATION_FOCUS),
				imported.list(ScenarioFields.ABORT_CRITERIA), imported.value(ScenarioFields.STUCK_SIGNAL),
				imported.value(ScenarioFields.DEVIATION_EXAMPLES), imported.value(ScenarioFields.SUMMARY_QUESTION));

		String turns = imported.value(ScenarioFields.MAX_LEARNER_TURNS);
		int maxTurns;
		if (turns.isEmpty()) {
			maxTurns = ScenarioDefaults.defaultMaxLearnerTurns(medium);
		} else {
			maxTurns = Integer.parseInt(turns);
		}
		String level = imported.value(ScenarioFields.INTERVENTION_LEVEL);
		Frame frame = new Frame(imported.value(ScenarioFields.TOPIC_LIMITS), maxTurns,
				level.isEmpty() ? null : Integer.valueOf(level));

		List<String> ignored = new ArrayList<>();
		List<Criterion> criteria;
		if (formSelected) {
			criteria = withSettings(base == null ? null : base.criteria(), imported.criteria(), ignored);
		} else {
			criteria = new ArrayList<>(imported.criteria().size());
			for (ImportedCriterion c : imported.criteria()) {
				criteria.add(new Criterion("K" + (criteria.size() + 1), c.name(), c.description(), c.focus(), c.levels(),
						c.spelling(), c.reaction(), c.minFindings()));
			}
		}

		String language = emptyToNull(imported.value(ScenarioFields.LANGUAGE));
		if (language == null && base != null) {
			language = base.language();
		}
		CommunicationModel model = imported.model();
		String modelKey = model == null ? null : model.getKey();
		String communicationModel = null;
		if (model != null) {
			communicationModel = model.isCustom() ? imported.value(ScenarioFields.MODEL_NAME)
					: model.getInstructionName(language);
			communicationModel = emptyToNull(communicationModel);
		}
		CommTrainerScenario scenario = new CommTrainerScenario(modelKey, language, imported.title(),
				communicationModel, imported.value(ScenarioFields.SETTING),
				imported.value(ScenarioFields.LEARNER_BRIEFING), imported.value(ScenarioFields.CONVERSATION_GOAL),
				imported.list(ScenarioFields.SUCCESS_CONDITIONS), person, briefing, frame, criteria, medium, email);
		return new Applied(scenario, ignored);
	}

	/**
	 * The criteria of the rubric with the description and the focus of the
	 * criteria of the file with the same name.
	 */
	private static List<Criterion> withSettings(List<Criterion> rubric, List<ImportedCriterion> imported, List<String> ignored) {
		List<Criterion> criteria = new ArrayList<>();
		Set<Integer> used = new HashSet<>();
		if (rubric != null) {
			for (Criterion c : rubric) {
				if (c == null) {
					criteria.add(null);
					continue;
				}
				int match = -1;
				for (int i = 0; i < imported.size() && match < 0; i++) {
					if (!used.contains(Integer.valueOf(i)) && imported.get(i).name().strip().equals(c.name() == null ? null : c.name().strip())) {
						match = i;
					}
				}
				if (match < 0) {
					criteria.add(c);
				} else {
					used.add(Integer.valueOf(match));
					ImportedCriterion settings = imported.get(match);
					criteria.add(c.withSettings(settings.description(), settings.focus()));
				}
			}
		}
		for (int i = 0; i < imported.size(); i++) {
			if (!used.contains(Integer.valueOf(i))) {
				ignored.add(imported.get(i).name());
			}
		}
		return criteria;
	}

	private static String emptyToNull(String value) {
		return value == null || value.isEmpty() ? null : value;
	}

	private static final class StructureException extends Exception {

		private static final long serialVersionUID = -3047164381562227291L;
		private final transient Problem problem;

		StructureException(Problem problem) {
			super(problem.messageKey(), null, false, false);
			this.problem = problem;
		}
	}

	/**
	 * The lines of one field or criterion while the parser reads them.
	 */
	private static final class Block {

		private final FieldSpec spec;
		private final int line;
		private final String name;
		private boolean focus;
		private boolean spelling;
		private boolean reaction;
		private List<Integer> minFindings;
		private final List<String> lines = new ArrayList<>();
		private final List<String> levels = new ArrayList<>();
		private int valueLine;

		/**
		 * @param spec The field, <code>null</code> for a criterion
		 * @param name The name of the criterion
		 */
		Block(FieldSpec spec, int line, String name) {
			this.spec = spec;
			this.line = line;
			this.name = name;
		}

		boolean isCriterion() {
			return spec == null;
		}

		String text() {
			int start = 0;
			int end = lines.size();
			while (start < end && lines.get(start).isBlank()) {
				start++;
			}
			while (end > start && lines.get(end - 1).isBlank()) {
				end--;
			}
			return String.join("\n", lines.subList(start, end)).strip();
		}
	}

	/**
	 * One pass over the lines with the patterns of the class. The first
	 * broken rule refuses the file.
	 */
	private static final class Parser {

		private final String[] lines;
		private final ImportRules rules;
		private final Map<String, Block> fields = new LinkedHashMap<>();
		private final List<Block> criteria = new ArrayList<>();
		private Block current;

		Parser(String[] lines, ImportRules rules) {
			this.lines = lines;
			this.rules = rules == null ? new ImportRules(null, null, null) : rules;
		}

		Imported parse() throws StructureException {
			Heading title = parseHeading(lines[0]);
			if (title == null || title.level() != 1) {
				throw error(MSG_TITLE, 1, lines[0]);
			}

			int i = 1;
			boolean version = false;
			for (; i < lines.length; i++) {
				String line = lines[i];
				if (line.startsWith(">")) {
					Matcher m = VERSION.matcher(line);
					if (m.matches()) {
						if (!Integer.toString(FORMAT_VERSION).equals(m.group(1))) {
							throw error(MSG_VERSION_UNKNOWN, i + 1, m.group(1));
						}
						version = true;
					}
				} else if (!line.isBlank()) {
					break;
				}
			}
			if (!version) {
				throw new StructureException(Problem.of(MSG_VERSION_MISSING));
			}

			for (; i < lines.length; i++) {
				String line = lines[i];
				int number = i + 1;
				if (line.startsWith("#")) {
					heading(line, number);
				} else if (line.startsWith(">")) {
					throw error(MSG_QUOTE, number, line);
				} else if (current == null) {
					if (!line.isBlank()) {
						throw error(MSG_OUTSIDE, number, line);
					}
				} else {
					add(line, number);
				}
			}
			finish();
			checkMedium();
			checkModelName();
			return imported(title.text());
		}

		private void heading(String line, int number) throws StructureException {
			finish();
			Heading m = parseHeading(line);
			if (m == null) {
				throw error(MSG_HEADING, number, line);
			}
			int level = m.level();
			if (level == 2) {
				return;
			}
			Matcher keyed = KEYED_HEADING.matcher(m.text());
			if (level != 3 || !keyed.matches()) {
				throw error(MSG_HEADING, number, line);
			}
			List<String> tokens = new ArrayList<>();
			for (String token : keyed.group(2).split(",", -1)) {
				tokens.add(token.strip());
			}
			String key = tokens.get(0);
			if (CRITERION.equals(key)) {
				current = criterion(keyed.group(1).strip(), tokens, line, number);
				criteria.add(current);
				return;
			}

			FieldSpec spec = SPECS.get(key);
			if (spec == null) {
				throw error(MSG_FIELD_UNKNOWN, number, key);
			}
			if (tokens.size() > 2 || (tokens.size() == 2 && !HIDDEN.equals(tokens.get(1)))) {
				throw error(MSG_HEADING, number, line);
			}
			if (fields.containsKey(key)) {
				throw error(MSG_FIELD_TWICE, number, key);
			}
			current = new Block(spec, number, null);
			fields.put(key, current);
		}

		private Block criterion(String name, List<String> tokens, String line, int number) throws StructureException {
			Block block = new Block(null, number, name);
			Set<String> seen = new HashSet<>();
			for (String token : tokens.subList(1, tokens.size())) {
				Matcher spelling = SPELLING_TOKEN.matcher(token);
				String flag = spelling.matches() ? SPELLING : token;
				if (!seen.add(flag)) {
					throw error(MSG_HEADING, number, line);
				}
				if (FOCUS.equals(flag)) {
					block.focus = true;
				} else if (REACTION.equals(flag)) {
					block.reaction = true;
				} else if (SPELLING.equals(flag)) {
					block.spelling = true;
					if (spelling.group(1) != null) {
						block.minFindings = List.of(Integer.valueOf(spelling.group(1)), Integer.valueOf(spelling.group(2)),
								Integer.valueOf(spelling.group(3)), Integer.valueOf(spelling.group(4)));
					}
				} else {
					throw error(MSG_HEADING, number, line);
				}
			}
			return block;
		}

		private void add(String line, int number) throws StructureException {
			if (current.isCriterion()) {
				addToCriterion(line, number);
				return;
			}
			switch (current.spec.kind()) {
				case TEXT -> {
					if (isMarker(line)) {
						throw error(MSG_LIST_IN_TEXT, number, line);
					}
					current.lines.add(unescape(line));
				}
				case LIST -> {
					if (line.isBlank()) {
						return;
					}
					Matcher m = LIST_ITEM.matcher(line);
					if (!m.matches()) {
						throw error(MSG_TEXT_IN_LIST, number, line);
					}
					String entry = m.group(1) == null ? "" : m.group(1).strip();
					if (!entry.isEmpty()) {
						current.lines.add(entry);
					}
				}
				case CHOICE -> {
					if (line.isBlank()) {
						return;
					}
					if (!current.lines.isEmpty() || isMarker(line)) {
						throw error(MSG_CHOICE, number, line);
					}
					current.lines.add(unescape(line).strip());
					current.valueLine = number;
				}
			}
		}

		/**
		 * The description, then the levels from 0 to 3 in this order.
		 */
		private void addToCriterion(String line, int number) throws StructureException {
			Matcher level = LEVEL_ITEM.matcher(line);
			if (level.matches()) {
				if (current.levels.size() >= ScenarioValidator.NUMBER_OF_LEVELS
						|| !Integer.toString(current.levels.size()).equals(level.group(1))) {
					throw error(MSG_LEVELS, number, line);
				}
				current.levels.add(level.group(2) == null ? "" : level.group(2).strip());
			} else if (!current.levels.isEmpty()) {
				if (!line.isBlank()) {
					throw error(MSG_LEVELS, number, line);
				}
			} else if (LIST_ITEM.matcher(line).matches()) {
				throw error(MSG_LIST_IN_TEXT, number, line);
			} else {
				current.lines.add(unescape(line));
			}
		}

		/**
		 * Checks the block that ends: the number of levels of a criterion,
		 * the value of a choice.
		 */
		private void finish() throws StructureException {
			Block block = current;
			current = null;
			if (block == null) {
				return;
			}
			if (block.isCriterion()) {
				if (block.levels.size() != ScenarioValidator.NUMBER_OF_LEVELS) {
					throw error(MSG_LEVELS, block.line, block.name);
				}
			} else if (block.spec.kind() == Kind.CHOICE && !block.lines.isEmpty()) {
				String value = block.lines.get(0);
				if (ScenarioFields.MODEL.equals(block.spec.key())) {
					if (!rules.models().containsKey(value)) {
						throw error(MSG_MODEL_UNKNOWN, block.valueLine, value);
					}
					if (!rules.enabledModels().contains(value)) {
						throw error(MSG_MODEL_DISABLED, block.valueLine, value);
					}
				} else if (ScenarioFields.LANGUAGE.equals(block.spec.key())) {
					if (!rules.languages().contains(value)) {
						throw error(MSG_LANGUAGE, block.valueLine, value);
					}
				} else if (!isAllowed(block.spec.key(), value)) {
					throw error(MSG_CHOICE, block.valueLine, value);
				}
			}
		}

		private boolean isAllowed(String key, String value) {
			return switch (key) {
				case ScenarioFields.REGISTER -> REGISTERS.contains(value);
				case ScenarioFields.MAX_LEARNER_TURNS -> TURNS.matcher(value).matches();
				case ScenarioFields.VOICE -> VOICES.contains(value);
				case ScenarioFields.VOICE_MOOD -> CommTrainerVoiceStyle.isMood(value);
				case ScenarioFields.INTERVENTION_LEVEL -> LEVELS.contains(value);
				case ScenarioFields.MEDIUM -> MEDIA.contains(value);
				default -> false;
			};
		}

		/**
		 * The fields of the other medium refuse the file: the form would
		 * drop them without a word.
		 */
		private void checkMedium() throws StructureException {
			Block mediumBlock = fields.get(ScenarioFields.MEDIUM);
			CommTrainerMedium medium = mediumBlock != null && !mediumBlock.lines.isEmpty()
					&& CommTrainerMedium.EMAIL.code().equals(mediumBlock.lines.get(0))
					? CommTrainerMedium.EMAIL : CommTrainerMedium.CHAT;
			for (Block block : fields.values()) {
				if (!block.spec.belongsTo(medium)) {
					throw error(MSG_MEDIUM, block.line, block.spec.key());
				}
			}
		}

		/**
		 * The name of the model of the Author refuses the file with another
		 * model: the import would drop it without a word.
		 */
		private void checkModelName() throws StructureException {
			Block nameBlock = fields.get(ScenarioFields.MODEL_NAME);
			if (nameBlock != null && !CustomCommunicationModel.KEY.equals(choiceValue(ScenarioFields.MODEL))) {
				throw error(MSG_MODEL_NAME, nameBlock.line, nameBlock.spec.key());
			}
		}

		private String choiceValue(String key) {
			Block block = fields.get(key);
			return block == null || block.lines.isEmpty() ? null : block.lines.get(0);
		}

		private Imported imported(String title) {
			Map<String, String> values = new HashMap<>();
			Map<String, List<String>> lists = new HashMap<>();
			for (Block block : fields.values()) {
				if (block.spec.kind() == Kind.LIST) {
					lists.put(block.spec.key(), List.copyOf(block.lines));
				} else {
					values.put(block.spec.key(), block.text());
				}
			}
			List<ImportedCriterion> imported = new ArrayList<>(criteria.size());
			for (Block c : criteria) {
				imported.add(new ImportedCriterion(c.name, c.text(), c.focus, List.copyOf(c.levels), c.spelling,
						c.reaction, c.minFindings));
			}
			String modelKey = values.get(ScenarioFields.MODEL);
			CommunicationModel model = modelKey == null || modelKey.isEmpty() ? null : rules.models().get(modelKey);
			return new Imported(title.strip(), values, lists, imported, model);
		}

		private static boolean isMarker(String line) {
			return LIST_ITEM.matcher(line).matches() || LEVEL_ITEM.matcher(line).matches();
		}

		private static StructureException error(String messageKey, int line, String text) {
			return new StructureException(Problem.of(messageKey, Integer.valueOf(line),
					InstructionInputGuard.excerpt(text == null ? "" : text)));
		}
	}
}
