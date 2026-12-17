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

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.apache.logging.log4j.Logger;
import org.olat.basesecurity.IdentityRef;
import org.olat.basesecurity.model.IdentityRefImpl;
import org.olat.core.CoreSpringFactory;
import org.olat.core.gui.translator.Translator;
import org.olat.core.id.Identity;
import org.olat.core.id.User;
import org.olat.core.logging.Tracing;
import org.olat.core.util.Formatter;
import org.olat.core.util.StringHelper;
import org.olat.core.util.Util;
import org.olat.core.util.ZipUtil;
import org.olat.core.util.io.ShieldOutputStream;
import org.olat.core.util.openxml.OpenXMLWorkbook;
import org.olat.core.util.openxml.OpenXMLWorksheet;
import org.olat.core.util.openxml.OpenXMLWorksheet.Row;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.CommTrainerCoachRights;
import org.olat.modules.commtrainer.CommTrainerRunService;
import org.olat.modules.commtrainer.manager.CommTrainerScoring;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;
import org.olat.modules.commtrainer.model.CommTrainerEvaluation;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerRun;
import org.olat.modules.commtrainer.model.CommTrainerRunState;
import org.olat.modules.commtrainer.model.CommTrainerRunTurn;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerSpeaker;
import org.olat.modules.commtrainer.model.CommTrainerTurn;
import org.olat.modules.commtrainer.ui.CommTrainerChatView.CriterionRow;
import org.olat.modules.commtrainer.ui.CommTrainerChatView.FindingRow;
import org.olat.modules.commtrainer.ui.CommTrainerChatView.QuoteRow;
import org.olat.repository.RepositoryEntryRef;
import org.olat.user.UserManager;
import org.olat.user.propertyhandlers.UserPropertyHandler;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The archive of the runs of one trainer (repository entry and sub ident)
 * for a list of Learners: per run a transcript and an evaluation as HTML
 * files, and one overview table of all runs. No audio. The host writes it
 * into its archive, in a course the course archive, the archive of a reset
 * and the archive of a deleted course element.
 * <p>
 * The archive applies the access of the coaches: the person who gets the
 * archive sees what {@link CommTrainerRunService#canView} allows. A private
 * run has a row in the overview table with the data of the attempt and no
 * file; a run with the access "Evaluation only" has the evaluation and no
 * transcript. The Learner of a run gets all of it. The rights of the
 * person are the ones of the host: the host decides which Learners the
 * person may archive.
 * <p>
 * Layout under the path:
 * <pre>
 * conversations.xlsx
 * &lt;last name&gt;_&lt;first name&gt;_&lt;nick name&gt;/run_01_transcript.html
 * &lt;last name&gt;_&lt;first name&gt;_&lt;nick name&gt;/run_01_evaluation.html
 * </pre>
 * Without folders per Learner (the archive of one Learner) the files of the
 * runs are next to the table. The number of a run counts the runs of the
 * Learner from the oldest, 1 for the first.
 * <p>
 * Every text of a person or of the AI is escaped. A file name holds only
 * the number of the run and the name of the Learner made safe for the file
 * system.
 *
 * Initial date: 2026-12-16<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerRunArchive {

	private static final Logger log = Tracing.createLoggerFor(CommTrainerRunArchive.class);

	/** The file name of the overview table */
	public static final String OVERVIEW_FILE_NAME = "conversations.xlsx";
	/** The end of the file name of a transcript */
	public static final String TRANSCRIPT_SUFFIX = "_transcript.html";
	/** The end of the file name of an evaluation */
	public static final String EVALUATION_SUFFIX = "_evaluation.html";

	/**
	 * The person who gets the archive if the host does not know it: in a
	 * course the archive of a deleted course element and of a course before
	 * its permanent deletion. The person is none of the Learners and sees
	 * what the coaches see. The key matches no identity.
	 */
	public static final IdentityRef UNKNOWN_VIEWER = new IdentityRefImpl(Long.valueOf(-1l));

	private static final String STYLE = """
			body { font-family: sans-serif; line-height: 1.4; margin: 2em; max-width: 50em; }
			dl.o_meta { display: grid; grid-template-columns: max-content auto; gap: 0.2em 1em; }
			dl.o_meta dt { font-weight: bold; }
			dl.o_meta dd { margin: 0; }
			ol.o_turns { list-style: none; padding: 0; }
			ol.o_turns li { border-left: 4px solid #ccc; margin: 0 0 1em; padding: 0.2em 0 0.2em 0.8em; }
			ol.o_turns li.o_learner { border-color: #2a6ebb; }
			ol.o_turns li.o_facilitator { border-color: #888; font-style: italic; }
			.o_turn_head { color: #555; font-size: 0.9em; }
			.o_text { white-space: pre-wrap; }
			blockquote { border-left: 3px solid #ccc; margin: 0.5em 0; padding-left: 0.8em; }
			.o_note { color: #555; font-size: 0.9em; }
			""";

	private final RepositoryEntryRef entry;
	private final String subIdent;
	private final String elementTitle;
	private final ModuleConfiguration config;
	private final IdentityRef viewer;
	private final CommTrainerCoachRights rights;
	private final List<UserPropertyHandler> userPropertyHandlers;
	private final Locale locale;
	private final Translator translator;
	private final Translator userPropertyTranslator;
	private final Formatter formatter;

	@Autowired
	private UserManager userManager;
	@Autowired
	private CommTrainerRunService runService;

	/**
	 * @param entry The repository entry of the runs
	 * @param subIdent The sub ident of the runs
	 * @param elementTitle The title of the trainer, in a course the title of the course element
	 * @param config The configuration of the trainer, it sets the score
	 * @param viewer The person who gets the archive, {@link #UNKNOWN_VIEWER} if
	 *        the host does not know it
	 * @param rights The rights of the person for the Learners of the archive,
	 *        as the host checks them
	 * @param userPropertyHandlers The user properties of the overview table
	 * @param locale The language of the archive
	 */
	public CommTrainerRunArchive(RepositoryEntryRef entry, String subIdent, String elementTitle,
			ModuleConfiguration config, IdentityRef viewer, CommTrainerCoachRights rights,
			List<UserPropertyHandler> userPropertyHandlers, Locale locale) {
		CoreSpringFactory.autowireObject(this);
		this.entry = entry;
		this.subIdent = subIdent;
		this.elementTitle = elementTitle == null ? "" : elementTitle;
		this.config = config;
		this.viewer = viewer == null ? UNKNOWN_VIEWER : viewer;
		this.rights = rights;
		this.userPropertyHandlers = userPropertyHandlers == null ? List.of() : userPropertyHandlers;
		this.locale = locale;
		translator = Util.createPackageTranslator(CommTrainerRunController.class, locale);
		userPropertyTranslator = userManager.getPropertyHandlerTranslator(translator);
		formatter = Formatter.getInstance(locale);
	}

	/**
	 * Writes the overview table and the files of the runs into the zip.
	 *
	 * @param learners The Learners of the archive
	 * @param learnerFolders true for one folder per Learner, false to write
	 *        the files of the runs next to the overview table (one Learner)
	 * @param path The path in the zip, without the slash at the end, or an
	 *        empty string
	 * @param zout The zip
	 * @return true if at least one run is in the archive
	 */
	public boolean archive(List<Identity> learners, boolean learnerFolders, String path, ZipOutputStream zout) {
		List<RunEntry> entries = new ArrayList<>();
		if (learners != null) {
			for (Identity learner : learners) {
				entries.addAll(archiveLearner(learner, learnerFolders, path, zout));
			}
		}
		writeOverview(entries, ZipUtil.concat(path, OVERVIEW_FILE_NAME), zout);
		return !entries.isEmpty();
	}

	private List<RunEntry> archiveLearner(Identity learner, boolean learnerFolder, String path, ZipOutputStream zout) {
		List<CommTrainerRun> runs = new ArrayList<>(runService.getRuns(learner, entry, subIdent));
		if (runs.isEmpty()) {
			return List.of();
		}
		// the latest first: the number counts from the oldest run
		Collections.reverse(runs);
		String folder = learnerFolder ? ZipUtil.concat(path, learnerFolderName(learner)) : path;
		String learnerName = userManager.getUserDisplayName(learner);

		List<RunEntry> entries = new ArrayList<>(runs.size());
		for (int i = 0; i < runs.size(); i++) {
			CommTrainerRun run = runs.get(i);
			int number = i + 1;
			String prefix = ZipUtil.concat(folder, String.format("run_%02d", Integer.valueOf(number)));
			boolean evaluationPart = runService.canView(viewer, run, CommTrainerCoachAccess.EVALUATION, rights);
			boolean conversationPart = runService.canView(viewer, run, CommTrainerCoachAccess.CONVERSATION, rights);
			try {
				archiveRun(run, learnerName, prefix, evaluationPart, conversationPart, zout);
			} catch (Exception e) {
				log.error("Communication Trainer: the run {} cannot be archived", run.getKey(), e);
			}
			entries.add(new RunEntry(learner, number, run, evaluationPart, conversationPart));
		}
		return entries;
	}

	/**
	 * @return The folder of a Learner, named as the course element "Task"
	 *         names it: last name, first name and nick name, safe for the
	 *         file system
	 */
	public static String learnerFolderName(Identity learner) {
		User user = learner.getUser();
		String nickName = StringHelper.containsNonWhitespace(user.getNickName()) ? user.getNickName() : learner.getName();
		String name = user.getLastName() + "_" + user.getFirstName() + "_" + nickName;
		String folderName = StringHelper.transformDisplayNameToFileSystemName(name);
		return StringHelper.containsNonWhitespace(folderName) ? folderName : "learner_" + learner.getKey();
	}

	private void archiveRun(CommTrainerRun run, String learnerName, String prefix, boolean evaluationPart,
			boolean conversationPart, ZipOutputStream zout) {
		if (!evaluationPart && !conversationPart) {
			return;
		}
		CommTrainerScenario scenario = runService.getScenario(run);
		List<CommTrainerRunTurn> turns = conversationPart ? runService.getTurns(run) : List.of();
		CommTrainerEvaluation evaluation = run.getState() == CommTrainerRunState.EVALUATED
				? runService.getEvaluation(run) : null;
		CommTrainerChatView view = scenario == null ? null : CommTrainerChatView.of(scenario,
				CommTrainerStoredRunController.snapshot(run, scenario, evaluation, turns), translator, learnerName,
				CommTrainerRunController.scenarioTranslator(scenario, translator));
		if (conversationPart) {
			ZipUtil.addTextFileToZip(prefix + TRANSCRIPT_SUFFIX, transcript(run, scenario, view, turns, learnerName), zout);
		}
		if (evaluationPart) {
			ZipUtil.addTextFileToZip(prefix + EVALUATION_SUFFIX, evaluation(run, scenario, view, evaluation, learnerName), zout);
		}
	}

	private String transcript(CommTrainerRun run, CommTrainerScenario scenario, CommTrainerChatView view,
			List<CommTrainerRunTurn> turns, String learnerName) {
		String personName = view == null ? "" : view.getSimulatedPersonName();
		String title = view == null ? translator.translate("transcript.title", esc(personName))
				: translator.translate(view.textKey("transcript.title"), esc(personName));
		Translator scenarioTranslator = scenario == null ? translator
				: CommTrainerRunController.scenarioTranslator(scenario, translator);
		boolean email = run.getMedium() == CommTrainerMedium.EMAIL;

		StringBuilder sb = new StringBuilder(4096);
		startDocument(sb, title);
		meta(sb, run, view, learnerName);
		sb.append("<ol class=\"o_turns\">\n");
		for (CommTrainerRunTurn turn : turns) {
			appendTurn(sb, turn, learnerName, personName, email, scenarioTranslator);
		}
		sb.append("</ol>\n");
		if (view != null && StringHelper.containsNonWhitespace(view.getEndText())) {
			sb.append("<p><strong>").append(translator.translate(view.textKey("transcript.end"))).append("</strong> ")
				.append(esc(view.getEndText())).append("</p>\n");
		}
		endDocument(sb);
		return sb.toString();
	}

	/**
	 * One turn with its role, its time, the mark of a spoken turn and of a
	 * turn that does not count. A Facilitator hint with a blank text has the
	 * fixed text of the run view.
	 */
	private void appendTurn(StringBuilder sb, CommTrainerRunTurn turn, String learnerName, String personName,
			boolean email, Translator scenarioTranslator) {
		CommTrainerSpeaker speaker = turn.getSpeaker();
		if (speaker == null) {
			return;
		}
		String text = turn.getText();
		if (!StringHelper.containsNonWhitespace(text)) {
			if (speaker == CommTrainerSpeaker.FACILITATOR && CommTrainerTurn.CATEGORY_HINT.equals(turn.getCategory())) {
				text = scenarioTranslator.translate("hint.frame", personName);
			} else if (speaker == CommTrainerSpeaker.FACILITATOR
					&& CommTrainerTurn.CATEGORY_HINT_GENERIC.equals(turn.getCategory())) {
				text = scenarioTranslator.translate("hint.generic", personName);
			} else {
				return;
			}
		}

		String css;
		String role;
		switch (speaker) {
			case LEARNER -> {
				css = "o_learner";
				role = learnerName;
			}
			case SIMULATED_PERSON -> {
				css = "o_person";
				role = personName;
			}
			default -> {
				css = "o_facilitator";
				role = translator.translate("role.facilitator");
			}
		}

		sb.append("<li class=\"").append(css).append("\"><div class=\"o_turn_head\"><strong>").append(esc(role)).append("</strong>");
		if (turn.getTime() != null) {
			// with the seconds: the turns of a conversation follow within minutes
			sb.append(" &middot; ").append(esc(formatter.formatDate(turn.getTime()))).append(' ')
				.append(esc(formatter.formatTime(turn.getTime())));
		}
		if (turn.getAudioFile() != null) {
			sb.append(" &middot; ").append(translator.translate("archive.spoken"));
		}
		sb.append("</div>\n");
		if (turn.isUncounted()) {
			sb.append("<div class=\"o_note\">").append(translator.translate("turn.uncounted")).append("</div>\n");
		}
		if (email && StringHelper.containsNonWhitespace(turn.getSubject())) {
			sb.append("<div><strong>").append(translator.translate("email.subject")).append(":</strong> ")
				.append(esc(turn.getSubject())).append("</div>\n");
		}
		sb.append("<div class=\"o_text\">").append(esc(text.trim())).append("</div></li>\n");
	}

	private String evaluation(CommTrainerRun run, CommTrainerScenario scenario, CommTrainerChatView view,
			CommTrainerEvaluation evaluation, String learnerName) {
		String model = view == null ? "" : view.getCommunicationModel();
		String title = translator.translate("evaluation.title", esc(model));

		StringBuilder sb = new StringBuilder(4096);
		startDocument(sb, title);
		meta(sb, run, view, learnerName);
		appendScore(sb, run, scenario);

		String reason = view == null ? translator.translate("stored.evaluation.missing")
				: CommTrainerStoredRunController.reason(run, evaluation, view, translator);
		if (StringHelper.containsNonWhitespace(reason)) {
			sb.append("<p class=\"o_note\">").append(esc(reason)).append("</p>\n");
		} else if (view != null) {
			appendEvaluation(sb, view);
		}
		endDocument(sb);
		return sb.toString();
	}

	/**
	 * The score of the run as the stored run view shows it, the points of
	 * the AI and the correction of a coach.
	 */
	private void appendScore(StringBuilder sb, CommTrainerRun run, CommTrainerScenario scenario) {
		List<CommTrainerScenario.Criterion> criteria = scenario == null || scenario.criteria() == null
				? List.of() : scenario.criteria();
		CommTrainerScoreView score = CommTrainerScoreView.ofRun(config, run, criteria, translator);
		if (score != null) {
			sb.append("<p><strong>").append(esc(score.getScoreText())).append("</strong>");
			if (score.getPassedText() != null) {
				sb.append(" &middot; ").append(esc(score.getPassedText()));
			}
			sb.append("</p>\n");
		}
		if (run.getPoints() != null) {
			String max = run.getMaxPoints() == null ? "-" : CommTrainerScoring.formatScore(Float.valueOf(run.getMaxPoints().floatValue()));
			sb.append("<p>").append(translator.translate("correction.ai")).append(": ")
				.append(esc(translator.translate("table.score.of",
						CommTrainerScoring.formatScore(Float.valueOf(run.getPoints().floatValue())), max)))
				.append("</p>\n");
		}
		if (run.getCorrectedPoints() != null) {
			String by = run.getCorrectedBy() == null ? "-" : userManager.getUserDisplayName(run.getCorrectedBy());
			String date = run.getCorrectedDate() == null ? "-" : formatter.formatDateAndTime(run.getCorrectedDate());
			String points = CommTrainerScoring.formatScore(Float.valueOf(run.getCorrectedPoints().floatValue()));
			sb.append("<p>").append(translator.translate("correction.current")).append(": ")
				.append(esc(translator.translate("correction.current.value", points, by, date)))
				.append("</p>\n");
		}
		if (score != null) {
			sb.append("<p class=\"o_note\">").append(esc(score.getCorrectedText() != null
					? score.getCorrectedText() : score.getAiNotice())).append("</p>\n");
		}
	}

	private void appendEvaluation(StringBuilder sb, CommTrainerChatView view) {
		if (StringHelper.containsNonWhitespace(view.getSummary())) {
			sb.append("<p>").append(esc(view.getSummary())).append("</p>\n");
		}
		for (CriterionRow criterion : view.getCriteria()) {
			sb.append("<h2>").append(esc(criterion.getName())).append("</h2>\n")
				.append("<p><strong>").append(esc(criterion.getLevelLine())).append("</strong></p>\n");
			appendParagraph(sb, criterion.getLevelNote(), "o_note");
			appendParagraph(sb, criterion.getAssessment(), "o_text");
			for (QuoteRow quote : criterion.getQuotes()) {
				sb.append("<blockquote><div class=\"o_text\">").append(esc(quote.getText())).append("</div>");
				if (!quote.isVerified()) {
					sb.append("<div class=\"o_note\">").append(translator.translate(view.textKey("evaluation.quote.unverified"))).append("</div>");
				} else if (StringHelper.containsNonWhitespace(quote.getLabel())) {
					sb.append("<div class=\"o_note\">").append(esc(quote.getLabel())).append("</div>");
				}
				sb.append("</blockquote>\n");
			}
			if (!criterion.getFindings().isEmpty()) {
				sb.append("<p>").append(translator.translate("evaluation.findings")).append("</p>\n<ul>\n");
				for (FindingRow finding : criterion.getFindings()) {
					sb.append("<li>").append(translator.translate("evaluation.finding", esc(finding.getWrong()),
							esc(finding.getCorrect()))).append("</li>\n");
				}
				sb.append("</ul>\n");
			}
			appendLabeled(sb, translator.translate("evaluation.suggestion"), criterion.getSuggestion());
			appendLabeled(sb, translator.translate("evaluation.better"), criterion.getBetterWording());
		}
		if (StringHelper.containsNonWhitespace(view.getSimulatedPersonView())
				|| StringHelper.containsNonWhitespace(view.getNextTask())) {
			sb.append("<h2>").append(translator.translate("evaluation.conclusion")).append("</h2>\n");
			if (StringHelper.containsNonWhitespace(view.getSimulatedPersonView())) {
				sb.append("<h3>").append(translator.translate("evaluation.simulated.view", esc(view.getSimulatedPersonName())))
					.append("</h3>\n");
				appendParagraph(sb, view.getSimulatedPersonView(), "o_text");
			}
			if (StringHelper.containsNonWhitespace(view.getNextTask())) {
				sb.append("<h3>").append(translator.translate(view.textKey("evaluation.next.task"))).append("</h3>\n");
				appendParagraph(sb, view.getNextTask(), "o_text");
			}
		}
	}

	private static void appendParagraph(StringBuilder sb, String text, String css) {
		if (StringHelper.containsNonWhitespace(text)) {
			sb.append("<p class=\"").append(css).append("\">").append(esc(text)).append("</p>\n");
		}
	}

	private static void appendLabeled(StringBuilder sb, String label, String text) {
		if (StringHelper.containsNonWhitespace(text)) {
			sb.append("<p><strong>").append(label).append(":</strong></p>\n<p class=\"o_text\">").append(esc(text)).append("</p>\n");
		}
	}

	/**
	 * The context of a file: course element, Learner, scenario, start, end, state.
	 */
	private void meta(StringBuilder sb, CommTrainerRun run, CommTrainerChatView view, String learnerName) {
		sb.append("<dl class=\"o_meta\">\n");
		metaRow(sb, translator.translate("print.course.node"), elementTitle);
		metaRow(sb, translator.translate("archive.participant"), learnerName);
		metaRow(sb, translator.translate("print.scenario"), view == null ? run.getScenarioTitle() : view.getTitle());
		metaRow(sb, translator.translate("archive.start"), run.getStart() == null ? null : formatter.formatDateAndTime(run.getStart()));
		metaRow(sb, translator.translate("archive.end"), run.getEnd() == null ? null : formatter.formatDateAndTime(run.getEnd()));
		metaRow(sb, translator.translate("table.header.status"), stateText(run));
		sb.append("</dl>\n");
	}

	private static void metaRow(StringBuilder sb, String label, String value) {
		if (StringHelper.containsNonWhitespace(value)) {
			sb.append("<dt>").append(label).append("</dt><dd>").append(esc(value)).append("</dd>\n");
		}
	}

	private void startDocument(StringBuilder sb, String title) {
		sb.append("<!DOCTYPE html>\n<html lang=\"").append(esc(locale.getLanguage())).append("\">\n<head>\n")
			.append("<meta charset=\"utf-8\">\n<title>").append(title).append("</title>\n")
			.append("<style>\n").append(STYLE).append("</style>\n</head>\n<body>\n<h1>").append(title).append("</h1>\n");
	}

	private static void endDocument(StringBuilder sb) {
		sb.append("</body>\n</html>\n");
	}

	private String stateText(CommTrainerRun run) {
		return run.getState() == null ? "" : translator.translate("run.state." + run.getState().name());
	}

	/**
	 * @return The text escaped for HTML, an empty string for <code>null</code>
	 */
	private static String esc(String text) {
		return text == null ? "" : StringHelper.escapeHtml(text);
	}

	private void writeOverview(List<RunEntry> entries, String name, ZipOutputStream zout) {
		try (OutputStream out = new ShieldOutputStream(zout)) {
			zout.putNextEntry(new ZipEntry(name));
			try (OpenXMLWorkbook workbook = new OpenXMLWorkbook(out, 1, List.of(translator.translate("table.header.runs")))) {
				OpenXMLWorksheet sheet = workbook.nextWorksheet();
				sheet.setHeaderRows(1);
				writeHeaders(sheet);
				for (RunEntry runEntry : entries) {
					writeRow(sheet, workbook, runEntry);
				}
			}
			zout.closeEntry();
		} catch (IOException e) {
			log.error("Communication Trainer: the overview of the runs cannot be archived", e);
		}
	}

	private void writeHeaders(OpenXMLWorksheet sheet) {
		Row header = sheet.newRow();
		int col = 0;
		for (UserPropertyHandler handler : userPropertyHandlers) {
			header.addCell(col++, userPropertyTranslator.translate(handler.i18nColumnDescriptorLabelKey()));
		}
		header.addCell(col++, translator.translate("archive.number"));
		header.addCell(col++, translator.translate("archive.start"));
		header.addCell(col++, translator.translate("archive.end"));
		header.addCell(col++, translator.translate("table.header.turns"));
		header.addCell(col++, translator.translate("table.header.status"));
		header.addCell(col++, translator.translate("table.header.score"));
		header.addCell(col++, translator.translate("table.header.passed"));
		header.addCell(col++, translator.translate("table.header.access"));
		header.addCell(col++, translator.translate("archive.corrected.by"));
		header.addCell(col, translator.translate("archive.content"));
	}

	/**
	 * One row per run. The score, passed and the correction rest on the
	 * evaluation: a run without the evaluation part has them empty.
	 */
	private void writeRow(OpenXMLWorksheet sheet, OpenXMLWorkbook workbook, RunEntry runEntry) {
		CommTrainerRun run = runEntry.run();
		Row row = sheet.newRow();
		int col = 0;
		User user = runEntry.learner().getUser();
		for (UserPropertyHandler handler : userPropertyHandlers) {
			row.addCell(col++, handler.getUserProperty(user, locale));
		}
		row.addCell(col++, Integer.valueOf(runEntry.number()), null);
		if (run.getStart() != null) {
			row.addCell(col, run.getStart(), workbook.getStyles().getDateTimeStyle());
		}
		col++;
		if (run.getEnd() != null) {
			row.addCell(col, run.getEnd(), workbook.getStyles().getDateTimeStyle());
		}
		col++;
		row.addCell(col++, Integer.valueOf(run.getLearnerTurns()), null);
		row.addCell(col++, stateText(run));
		if (runEntry.evaluationPart()) {
			Float score = CommTrainerScoring.isScoring(config) ? runService.getScore(run, config) : null;
			if (score != null) {
				row.addCell(col, score, null);
				Boolean passed = CommTrainerScoring.passed(config, score);
				if (passed != null) {
					row.addCell(col + 1, translator.translate(passed.booleanValue()
							? "evaluation.score.passed" : "evaluation.score.failed"));
				}
			}
		}
		col += 2;
		CommTrainerCoachAccess access = run.getCoachAccess() == null ? CommTrainerCoachAccess.PRIVATE : run.getCoachAccess();
		row.addCell(col++, translator.translate("coach.access." + access.name()));
		if (runEntry.evaluationPart() && run.getCorrectedPoints() != null && run.getCorrectedBy() != null) {
			row.addCell(col, userManager.getUserDisplayName(run.getCorrectedBy()));
		}
		col++;
		String content;
		if (runEntry.conversationPart()) {
			content = "archive.content.full";
		} else if (runEntry.evaluationPart()) {
			content = "archive.content.evaluation";
		} else {
			content = "archive.content.none";
		}
		row.addCell(col, translator.translate(content));
	}

	/**
	 * A run in the archive.
	 *
	 * @param number The number of the run of the Learner, 1 for the oldest
	 * @param evaluationPart true if the evaluation is in the archive
	 * @param conversationPart true if the transcript is in the archive
	 */
	private record RunEntry(Identity learner, int number, CommTrainerRun run, boolean evaluationPart,
			boolean conversationPart) {
		//
	}
}
