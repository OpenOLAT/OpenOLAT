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
package org.olat.modules.commtrainer.ui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.core.gui.components.form.flexible.elements.IntegerElement;
import org.olat.core.gui.components.form.flexible.elements.SingleSelection;
import org.olat.core.gui.components.form.flexible.elements.TextAreaElement;
import org.olat.core.gui.components.form.flexible.elements.TextElement;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.form.flexible.impl.FormLayoutContainer;
import org.olat.core.gui.components.form.flexible.impl.FormSection;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.components.util.SelectionValues;
import org.olat.core.gui.components.util.SelectionValues.SelectionValue;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.generic.modal.DialogBoxController;
import org.olat.core.gui.control.generic.modal.DialogBoxUIFactory;
import org.olat.core.gui.media.StringMediaResource;
import org.olat.core.util.StringHelper;
import org.olat.modules.ModuleConfiguration;
import org.olat.modules.commtrainer.CommTrainerModule;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.manager.CommTrainerVoiceStyle;
import org.olat.modules.commtrainer.manager.InstructionGeneration;
import org.olat.modules.commtrainer.manager.ScenarioDefaults;
import org.olat.modules.commtrainer.manager.ScenarioFields;
import org.olat.modules.commtrainer.manager.ScenarioFinding;
import org.olat.modules.commtrainer.manager.ScenarioLines;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown;
import org.olat.modules.commtrainer.manager.ScenarioResolver;
import org.olat.modules.commtrainer.manager.ScenarioRubric;
import org.olat.modules.commtrainer.manager.ScenarioValidator;
import org.olat.modules.commtrainer.manager.InstructionGeneration.Result;
import org.olat.modules.commtrainer.manager.ScenarioFields.ListLimit;
import org.olat.modules.commtrainer.manager.ScenarioResolver.ResolvedScenario;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Email;
import org.olat.modules.commtrainer.model.CommTrainerScenario.FacilitatorBriefing;
import org.olat.modules.commtrainer.model.CommTrainerScenario.Frame;
import org.olat.modules.commtrainer.model.CommTrainerScenario.ResponseRule;
import org.olat.modules.commtrainer.model.CommTrainerScenario.SimulatedPerson;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.ChoiceField;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Entry;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Field;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.ListField;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Option;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.RubricField;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Section;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.TextField;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.ValueField;
import org.olat.modules.commtrainer.ui.CommTrainerScenarioView.Visibility;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * The scenario of the course element in the course editor, as an editable
 * form. The sections and fields follow the {@link CommTrainerScenarioView}
 * of the scenario, without the section "Evaluation and feedback": the tab
 * "Evaluation" edits the criteria and the guiding question of the summary
 * ({@link CommTrainerEvaluationSettingsController}), the tab "AI prompts"
 * shows the state of the generated instructions
 * ({@link CommTrainerInstructionsController}).
 * <p>
 * The form shows a stored scenario; the edit controller shows an empty
 * state without one. The model of the scenario is set when the scenario is
 * created (wizard {@link ScenarioCreateStep}): the form shows a
 * model of OpenOlat read-only and the name of the user defined model as a
 * text field. "New scenario" asks first when the form holds content and
 * fires {@link #NEW_SCENARIO_EVENT}. The list fields are text areas with
 * one entry per line ({@link ScenarioLines}). Name and levels of the
 * criteria are read-only: they come from the rubric of the form in the tab
 * "Evaluation" ({@link ScenarioRubric}). Voice and voice mood are shown only
 * when the instance offers the voice mode.
 * <p>
 * Each section of the view is a collapsible {@link FormSection}. A new
 * form shows only the first section expanded; the state is not stored in
 * the GUI preferences. A rebuild of the form keeps the state of each
 * section ({@link SectionStates}). A section with a field that has an
 * error or a finding is expanded, also a section that the Author collapsed,
 * and the first field with an error gets the focus
 * ({@link #showErrors(Collection, Collection)}): after "Save", after a save
 * refused by the hard checks, when the form opens on a stored incomplete
 * scenario, after the creation and after "Regenerate"
 * ({@link #showFindings()}).
 * <p>
 * A field has a help text when the bundle has the key
 * <code>field.&lt;key&gt;.help</code> (in the medium of the scenario, see
 * {@link CommTrainerScenarioView#textKey(String)}); an English text part
 * without its own help has the general help of the text parts.
 * <p>
 * The form stores nothing before "Save": a change of the medium changes the
 * form only. "Save" refuses only a draft that fails the hard checks
 * ({@link ScenarioValidator#checkLimits(CommTrainerScenario, java.util.Collection)}):
 * lengths, list limits and the number format. It stores also an
 * incomplete scenario in the module configuration and generates the
 * instructions in one step
 * ({@link ScenarioResolver#store(ModuleConfiguration, CommTrainerScenario)}),
 * and fires {@link Event#CHANGED_EVENT}; the edit
 * controller then fires <code>NodeEditController.NODECONFIG_CHANGED_EVENT</code>.
 * "Save" starts from the stored scenario for the fields of the tab
 * "Evaluation": the criteria and the guiding question of the summary are
 * taken from the stored scenario, never from the form
 * ({@link CommTrainerEvaluationSettingsController#withStoredEvaluation(CommTrainerScenario, CommTrainerScenario)}).
 * A missing content or a text that fails the input guard does not block the
 * save: the generation fails, the fields show the findings, a message says
 * that the instructions are not generated, the tab "AI prompts" lists the
 * findings, and the course element cannot be published.
 * <p>
 * "Export as Markdown" downloads the stored scenario as a file of
 * {@link ScenarioMarkdown}; with unsaved changes the form asks first, as for
 * every link that leaves the form.
 *
 * Initial date: 2026-11-20<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerScenarioFormController extends FormBasicController {

	/** Characters per line to estimate the height of a text area */
	private static final int CHARS_PER_LINE = 80;
	/** The fields that show a value of the scenario and are never edited here */
	private static final Set<String> READ_ONLY_FIELDS = Set.of(ScenarioFields.MODEL);
	/** The Author wants a new scenario, after the confirmation if the form holds content */
	public static final Event NEW_SCENARIO_EVENT = new Event("commtrainer-new-scenario");
	private static final String VOICE_INSTANCE = "instance";
	private static final String MOOD_NONE = "none";
	/** The help of the English text parts without an own help text */
	static final String INSTRUCTION_TEXT_HELP = "field.instruction.text.help";

	/**
	 * The expanded state of the sections of the form during the life of the
	 * controller: a new controller shows only the first section expanded, a
	 * rebuild of the form keeps the state of each section.
	 */
	static final class SectionStates {

		private final Map<String, Boolean> collapsed = new HashMap<>();

		/**
		 * @param sectionKey The key of the section of the view
		 * @param first true for the first section of the form
		 * @return The remembered state, else collapsed except the first section
		 */
		boolean isCollapsed(String sectionKey, boolean first) {
			Boolean state = collapsed.get(sectionKey);
			return state == null ? !first : state.booleanValue();
		}

		void remember(String sectionKey, boolean isCollapsed) {
			collapsed.put(sectionKey, Boolean.valueOf(isCollapsed));
		}
	}

	private final ModuleConfiguration config;
	private final boolean voiceAvailable;
	/** The scenario that the form shows, before the changes in the elements */
	private CommTrainerScenario draft;
	/** The e-mail fields of the scenario while the chat is selected, to get them back */
	private Email emailStash;
	private CommTrainerScenarioView view;
	/** The editable elements by field key of {@link ScenarioFields}, in the order of the form */
	private final Map<String, FormItem> fieldEls = new LinkedHashMap<>();
	/** The sections of the form by section key of the view, in their order */
	private final Map<String, FormSection> sectionEls = new LinkedHashMap<>();
	private final SectionStates sectionStates = new SectionStates();

	private FormLayoutContainer introCont;
	private FormLink newLink;
	private FormLink exportLink;
	private SingleSelection languageEl;
	private SingleSelection mediumEl;
	private SingleSelection registerEl;
	private SingleSelection voiceEl;
	private SingleSelection voiceMoodEl;
	private IntegerElement maxTurnsEl;
	private SingleSelection interventionLevelEl;

	private DialogBoxController confirmNewCtrl;

	@Autowired
	private CommTrainerModule trainerModule;
	@Autowired
	private CommunicationModels communicationModels;

	/**
	 * @param config The module configuration of the course element, written
	 *        by "Save"
	 * @param scenario The stored scenario of the course element
	 * @param voiceAvailable true if the instance offers the voice mode
	 */
	public CommTrainerScenarioFormController(UserRequest ureq, WindowControl wControl, ModuleConfiguration config,
			CommTrainerScenario scenario, boolean voiceAvailable) {
		super(ureq, wControl, LAYOUT_BAREBONE);
		this.config = config;
		this.voiceAvailable = voiceAvailable;
		this.draft = ScenarioDefaults.complete(scenario, null);
		initForm(ureq);
		showFindings();
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		fieldEls.clear();
		sectionEls.clear();
		languageEl = null;
		mediumEl = null;
		registerEl = null;
		voiceEl = null;
		voiceMoodEl = null;
		maxTurnsEl = null;
		interventionLevelEl = null;
		view = CommTrainerScenarioView.of(draft, communicationModels.getModel(draft.modelKey()),
				trainerModule.getLanguages(), voiceAvailable, getLocale());

		introCont = uifactory.addDefaultFormLayout("intro", null, formLayout);
		introCont.setFormDescription(translate("config.scenario.intro"));
		initTools(introCont);

		boolean first = true;
		for (Section section : formSections(view)) {
			FormSection sectionEl = uifactory.addFormSection("sec_" + section.key(),
					translate(view.textKey("section." + section.key())), formLayout, FormSection.Level.TITLE);
			sectionEl.setCollapsible(true);
			sectionEl.setCollapsed(sectionStates.isCollapsed(section.key(), first));
			sectionEl.setElementCssClass("o_sel_commtrainer_section_" + section.key());
			sectionEls.put(section.key(), sectionEl);
			first = false;

			FormLayoutContainer cont = addSectionLayout("sec_" + section.key() + "_0", sectionEl);
			cont.setFormInfo(translate(view.textKey("section." + section.key() + ".hint")));
			for (Field field : section.fields()) {
				initField(cont, field);
			}
		}

		FormLayoutContainer saveCont = uifactory.addDefaultFormLayout("save", null, formLayout);
		FormLayoutContainer buttonsCont = uifactory.addButtonsFormLayout("buttons", null, saveCont);
		uifactory.addFormSubmitButton("save", buttonsCont);
	}

	/**
	 * @param view The view of the scenario
	 * @return The sections of the tab "Scenario": all sections of the view
	 *         except "Evaluation and feedback", which the tab "Evaluation"
	 *         shows
	 */
	static List<Section> formSections(CommTrainerScenarioView view) {
		return view.getSections().stream()
				.filter(section -> !CommTrainerScenarioView.SECTION_EVALUATION.equals(section.key()))
				.toList();
	}

	/**
	 * "New scenario" and the export as a Markdown file. The export warns
	 * about unsaved changes: it writes the stored scenario.
	 */
	private void initTools(FormItemContainer cont) {
		FormLayoutContainer toolsCont = uifactory.addButtonsFormLayout("tools", null, cont);
		newLink = uifactory.addFormLink("scenario.new", toolsCont, Link.BUTTON);
		newLink.setIconLeftCSS("o_icon o_icon_add");
		newLink.setElementCssClass("o_sel_commtrainer_scenario_new");
		exportLink = uifactory.addFormLink("markdown.export", toolsCont, Link.BUTTON);
		exportLink.setIconLeftCSS("o_icon o_icon_download");
		exportLink.setElementCssClass("o_sel_commtrainer_markdown_export");
		exportLink.setForceOwnDirtyFormWarning(true);
	}

	/**
	 * A layout of the fields in a section: over the full width of the
	 * section, the section itself renders no label column.
	 */
	private FormLayoutContainer addSectionLayout(String name, FormSection sectionEl) {
		FormLayoutContainer cont = uifactory.addDefaultFormLayout(name, null, sectionEl);
		cont.setFormLayout("nolayout");
		return cont;
	}

	private void initField(FormItemContainer cont, Field field) {
		FormItem el = switch (field) {
			case TextField text -> initText(cont, text);
			case ListField list -> initList(cont, list);
			case ChoiceField choice -> initChoice(cont, choice);
			case ValueField value -> initValue(cont, value);
			case RubricField rubric -> throw new IllegalStateException("The rubric is a field of the tab Evaluation: " + rubric.key());
		};
		if (el != null) {
			String helpKey = helpKey(view, field, key -> translateIfExists(key) != null);
			if (helpKey != null) {
				el.setHelpTextKey(helpKey, null);
			}
		}
	}

	/**
	 * @param view The view of the scenario, for the medium
	 * @param field A field of the view
	 * @param hasText Tells if the bundle has a text for an i18n key
	 * @return The key of the help text of the field: the help of the field in
	 *         the medium of the scenario (<code>field.&lt;key&gt;.help</code>),
	 *         else the general help for an English text part, else
	 *         <code>null</code>
	 */
	static String helpKey(CommTrainerScenarioView view, Field field, Predicate<String> hasText) {
		String key = view.textKey("field." + field.key() + ".help");
		if (hasText.test(key)) {
			return key;
		}
		if (field instanceof TextField text && text.instructionText()) {
			return INSTRUCTION_TEXT_HELP;
		}
		return null;
	}

	/**
	 * The mood of the voice is a choice when the instance offers the voice
	 * mode, else it is not shown. Another value is a translated static text,
	 * with the code of the scenario in brackets.
	 */
	private FormItem initValue(FormItemContainer cont, ValueField field) {
		if (ScenarioFields.VOICE_MOOD.equals(field.key())) {
			return voiceAvailable ? initVoiceMood(cont, field) : null;
		}

		String value = translate(field.i18nKey());
		if (StringHelper.containsNonWhitespace(field.code())) {
			value += " (" + field.code() + ")";
		}
		FormItem el = uifactory.addStaticTextElement("f_" + field.key(), view.textKey("field." + field.key()),
				StringHelper.escapeHtml(value), cont);
		el.setEnabled(false);
		setVisibility(el, field.visibility());
		return el;
	}

	/**
	 * "None" first, then the moods in the order of their names.
	 */
	private FormItem initVoiceMood(FormItemContainer cont, ValueField field) {
		SelectionValues moodSV = new SelectionValues();
		moodSV.add(SelectionValues.entry(MOOD_NONE, translate("voice.mood.none")));
		CommTrainerVoiceStyle.MOODS.stream()
			.map(mood -> SelectionValues.entry(mood, translate("voice.mood." + mood)))
			.sorted(Comparator.comparing(SelectionValue::getValue))
			.forEach(moodSV::add);
		voiceMoodEl = uifactory.addDropdownSingleselect("f_" + field.key(), view.textKey("field." + field.key()), cont,
				moodSV.keys(), moodSV.values());
		String mood = draft.simulatedPerson().voiceMood();
		voiceMoodEl.select(CommTrainerVoiceStyle.isMood(mood) ? mood : MOOD_NONE, true);
		setVisibility(voiceMoodEl, field.visibility());
		fieldEls.put(ScenarioFields.VOICE_MOOD, voiceMoodEl);
		return voiceMoodEl;
	}

	private FormItem initText(FormItemContainer cont, TextField field) {
		String name = "f_" + field.key();
		String label = view.textKey("field." + field.key());
		String value = field.value() == null ? "" : field.value();
		if (READ_ONLY_FIELDS.contains(field.key())) {
			TextElement el = uifactory.addTextElement(name, label, -1, value, cont);
			el.setEnabled(false);
			setVisibility(el, field.visibility());
			// a finding of the field is shown here
			fieldEls.put(field.key(), el);
			return el;
		}

		String fieldKey = fieldKey(field.key());
		FormItem el;
		if (ScenarioFields.MAX_LEARNER_TURNS.equals(fieldKey)) {
			maxTurnsEl = uifactory.addIntegerElement(name, label, draft.frame().maxLearnerTurns(), cont);
			maxTurnsEl.setDisplaySize(4);
			el = maxTurnsEl;
		} else if (field.multiLine()) {
			el = addTextArea(name, label, ScenarioFields.maxLength(fieldKey), value, cont);
		} else {
			el = uifactory.addTextElement(name, label, ScenarioFields.maxLength(fieldKey), value, cont);
		}
		el.setMandatory(true);
		setVisibility(el, field.visibility());
		fieldEls.put(fieldKey, el);
		return el;
	}

	/**
	 * One text area for the whole list, one entry per line. The note under
	 * the field explains the rule and says who sees the entries.
	 */
	private FormItem initList(FormItemContainer cont, ListField field) {
		List<String> texts = new ArrayList<>();
		for (Entry entry : field.entries()) {
			texts.add(entry.text());
		}
		ListLimit limit = ScenarioFields.listLimit(field.key());
		int maxLength = limit.maxEntries() * (limit.maxEntryLength() + 1);
		TextAreaElement el = addTextArea("f_" + field.key(), view.textKey("field." + field.key()), maxLength,
				ScenarioLines.join(texts), cont);
		el.setMandatory(limit.minEntries() > 0);
		String visibilityKey = visibilityKey(field.visibility());
		String visibility = visibilityKey == null ? "" : translate(visibilityKey);
		el.setExampleKey("field.list.example", new String[] { visibility });
		fieldEls.put(field.key(), el);
		return el;
	}

	/**
	 * @return The element of the choice, <code>null</code> if the form does
	 *         not show it
	 */
	private FormItem initChoice(FormItemContainer cont, ChoiceField field) {
		return switch (field.key()) {
			case ScenarioFields.LANGUAGE -> initLanguage(cont, field);
			case ScenarioFields.REGISTER -> initRegister(cont, field);
			case ScenarioFields.MEDIUM -> initMedium(cont, field);
			case ScenarioFields.VOICE -> voiceAvailable ? initVoice(cont, field) : null;
			case ScenarioFields.INTERVENTION_LEVEL -> initInterventionLevel(cont, field);
			default -> null;
		};
	}

	/**
	 * The level of the interventions at the start of a conversation, with
	 * the texts of the slider of the run view.
	 */
	private SingleSelection initInterventionLevel(FormItemContainer cont, ChoiceField field) {
		SelectionValues levelSV = new SelectionValues();
		for (Option option : field.options()) {
			levelSV.add(SelectionValues.entry(option.key(), translate(option.i18nKey())));
		}
		interventionLevelEl = uifactory.addRadiosVertical("f_" + field.key(), view.textKey("field." + field.key()), cont,
				levelSV.keys(), levelSV.values());
		interventionLevelEl.setElementCssClass("o_sel_commtrainer_intervention_level");
		for (Option option : field.options()) {
			if (option.selected()) {
				interventionLevelEl.select(option.key(), true);
			}
		}
		setVisibility(interventionLevelEl, field.visibility());
		fieldEls.put(ScenarioFields.INTERVENTION_LEVEL, interventionLevelEl);
		return interventionLevelEl;
	}

	/**
	 * "Sie" or "du", the values of the scenario.
	 */
	private SingleSelection initRegister(FormItemContainer cont, ChoiceField field) {
		String[] keys = { "Sie", "du" };
		String[] values = { translate("register.formal"), translate("register.informal") };
		registerEl = uifactory.addRadiosHorizontal("f_" + field.key(), view.textKey("field." + field.key()), cont, keys, values);
		String register = draft.simulatedPerson().register();
		if (register != null && List.of(keys).contains(register)) {
			registerEl.select(register, true);
		}
		registerEl.setMandatory(true);
		setVisibility(registerEl, field.visibility());
		fieldEls.put(ScenarioFields.REGISTER, registerEl);
		return registerEl;
	}

	/**
	 * The chat (with voice if the instance offers it) or the e-mail
	 * exchange. A change shows the fields of the other medium at once.
	 */
	private SingleSelection initMedium(FormItemContainer cont, ChoiceField field) {
		String[] keys = { CommTrainerMedium.CHAT.code(), CommTrainerMedium.EMAIL.code() };
		String[] values = { translate(voiceAvailable ? "channel.voice" : "channel.text"), translate("channel.email") };
		mediumEl = uifactory.addRadiosVertical("f_" + field.key(), view.textKey("field." + field.key()), cont, keys, values);
		mediumEl.setElementCssClass("o_sel_commtrainer_medium");
		mediumEl.select(draft.medium().code(), true);
		mediumEl.addActionListener(FormEvent.ONCHANGE);
		setVisibility(mediumEl, field.visibility());
		fieldEls.put(ScenarioFields.MEDIUM, mediumEl);
		return mediumEl;
	}

	private SingleSelection initVoice(FormItemContainer cont, ChoiceField field) {
		String[] keys = { CommTrainerVoiceStyle.FEMALE, CommTrainerVoiceStyle.MALE, VOICE_INSTANCE };
		String[] values = { translate("voice.option.female"), translate("voice.option.male"), translate("voice.option.instance") };
		voiceEl = uifactory.addRadiosHorizontal("f_" + field.key(), view.textKey("field." + field.key()), cont, keys, values);
		String voice = draft.simulatedPerson().voice();
		voiceEl.select(CommTrainerVoiceStyle.isVoice(voice) ? voice : VOICE_INSTANCE, true);
		setVisibility(voiceEl, field.visibility());
		fieldEls.put(ScenarioFields.VOICE, voiceEl);
		return voiceEl;
	}

	/**
	 * The languages of the scenarios with their names in the locale of the
	 * user. A change does not change the form of the evaluation.
	 */
	private SingleSelection initLanguage(FormItemContainer cont, ChoiceField field) {
		SelectionValues languageSV = new SelectionValues();
		String selected = null;
		for (Option option : field.options()) {
			languageSV.add(SelectionValues.entry(option.key(), option.text()));
			if (option.selected()) {
				selected = option.key();
			}
		}
		languageEl = uifactory.addDropdownSingleselect("f_" + field.key(), view.textKey("field." + field.key()), cont,
				languageSV.keys(), languageSV.values());
		languageEl.setElementCssClass("o_sel_commtrainer_language");
		// the language code of a stored scenario is data: plain text
		languageEl.setEscapeHtml(true);
		languageEl.setMandatory(true);
		if (selected != null) {
			languageEl.select(selected, true);
		}
		setVisibility(languageEl, field.visibility());
		fieldEls.put(ScenarioFields.LANGUAGE, languageEl);
		return languageEl;
	}

	/**
	 * @return The translation of the key, <code>null</code> for a
	 *         <code>null</code> key or a key without translation
	 */
	private String translateIfExists(String i18nKey) {
		return i18nKey == null ? null : getTranslator().translate(i18nKey, null, 0, true);
	}

	/**
	 * The height of a text area is estimated from the length of the text.
	 */
	private TextAreaElement addTextArea(String name, String label, int maxLength, String value, FormItemContainer cont) {
		return uifactory.addTextAreaElement(name, label, maxLength, textAreaRows(value), -1, false, false, value, cont);
	}

	/**
	 * @param value The text of the text area
	 * @return The rows of the text area for the text, at least 3
	 */
	static int textAreaRows(String value) {
		int rows = 1;
		for (String line : value.split("\n", -1)) {
			rows += Math.max(1, (line.length() + CHARS_PER_LINE - 1) / CHARS_PER_LINE);
		}
		return Math.max(rows, 3);
	}

	private void setVisibility(FormItem el, Visibility visibility) {
		String key = visibilityKey(visibility);
		if (key != null) {
			el.setExampleKey(key, null);
		}
	}

	/**
	 * @return The i18n key of the visibility note in the medium of the
	 *         scenario, <code>null</code> for no note
	 */
	private String visibilityKey(Visibility visibility) {
		return view.visibilityKey(visibility);
	}

	/**
	 * @param viewKey The key of a field of the view
	 * @return The key of {@link ScenarioFields}: the opening line of an
	 *         e-mail scenario is the opening line, the name of the user
	 *         defined model is the model
	 */
	static String fieldKey(String viewKey) {
		if (CommTrainerScenarioView.FIELD_EMAIL_OPENING_LINE.equals(viewKey)) {
			return ScenarioFields.OPENING_LINE;
		}
		// the name of the user defined model: the check reports it at the model
		if (CommTrainerScenarioView.FIELD_MODEL_NAME.equals(viewKey)) {
			return ScenarioFields.MODEL;
		}
		return viewKey;
	}

	@Override
	protected void event(UserRequest ureq, Controller source, Event event) {
		if (source == confirmNewCtrl && DialogBoxUIFactory.isYesEvent(event)) {
			fireEvent(ureq, NEW_SCENARIO_EVENT);
		}
		super.event(ureq, source, event);
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if (source == exportLink) {
			doExport(ureq);
		} else if (source == newLink) {
			doConfirmNew(ureq);
		} else if (source == mediumEl) {
			if (mediumEl.isOneSelected()) {
				doChangeMedium(ureq, CommTrainerMedium.fromCode(mediumEl.getSelectedKey()));
			}
		} else {
			super.formInnerEvent(ureq, source, event);
		}
	}

	@Override
	protected boolean validateFormLogic(UserRequest ureq) {
		boolean allOk = super.validateFormLogic(ureq);
		for (FormItem el : fieldEls.values()) {
			el.clearError();
		}

		if (maxTurnsEl != null && !maxTurnsEl.validateIntValue()) {
			maxTurnsEl.setErrorKey("form.error.nointeger");
			allOk = false;
		}

		// only the hard checks of the fields of this tab block the save, the content is checked by the generation
		List<ScenarioFinding> findings = ScenarioValidator.checkLimits(buildScenario(), allowedLanguages()).stream()
				.filter(finding -> !ScenarioFields.isEvaluationField(finding.field()))
				.toList();
		markFindings(findings, true);
		showErrors(sectionEls.values(), fieldEls.values());
		return allOk && findings.isEmpty();
	}

	/**
	 * Shows the errors of a form: expands each collapsed section with a
	 * field that has an error, also a section that the Author collapsed, thus
	 * no error is hidden. A section without an error keeps its state. The
	 * first visible field with an error gets the focus, the others lose it.
	 *
	 * @param sections The collapsible sections of the form
	 * @param fields The fields in the order of the form
	 * @return The field with the focus, <code>null</code> without an error
	 */
	static FormItem showErrors(Collection<FormSection> sections, Collection<FormItem> fields) {
		for (FormSection sectionEl : sections) {
			if (sectionEl.isCollapsed() && hasError(sectionEl)) {
				sectionEl.setCollapsed(false);
			}
		}
		FormItem first = null;
		for (FormItem el : fields) {
			boolean focus = first == null && el.isVisible() && el.hasError();
			el.setFocus(focus);
			if (focus) {
				first = el;
			}
		}
		return first;
	}

	/**
	 * @return true if the item or an item in the container has an error
	 */
	static boolean hasError(FormItem item) {
		if (item.hasError()) {
			return true;
		}
		if (item instanceof FormItemContainer container) {
			for (FormItem child : container.getFormComponents().values()) {
				if (hasError(child)) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Marks each finding at its field: the first finding of a field is the
	 * one to fix first.
	 *
	 * @param showOthers true to show a finding without a shown field as an
	 *        error message
	 */
	private void markFindings(List<ScenarioFinding> findings, boolean showOthers) {
		Set<String> marked = new HashSet<>();
		Set<String> shown = new HashSet<>();
		for (ScenarioFinding finding : findings) {
			FormItem el = finding.field() == null ? null : fieldEls.get(finding.field());
			if (el != null && el.isVisible()) {
				if (marked.add(finding.field())) {
					el.setErrorKey(finding.messageKey(), finding.argsArray());
				}
			} else if (showOthers && shown.add(finding.messageKey())) {
				showError(finding.messageKey(), finding.argsArray());
			}
		}
	}

	/**
	 * Stores the scenario, also an incomplete one, and generates its
	 * instructions. The findings of a failed generation are marked at their
	 * fields after the rebuild; the tab "AI prompts" lists them all.
	 */
	@Override
	protected void formOK(UserRequest ureq) {
		draft = buildScenario();
		Result result = ScenarioResolver.store(config, draft);
		rebuild(ureq);
		markFindings(result.findings(), false);
		showErrors(sectionEls.values(), fieldEls.values());
		if (result.isGenerated()) {
			showInfo("save.instructions.generated");
		} else {
			showWarning("save.instructions.failed");
		}
		fireEvent(ureq, Event.CHANGED_EVENT);
	}

	/**
	 * @return The scenario to store: the fields of this form, the criteria
	 *         and the guiding question of the summary of the stored scenario
	 */
	private CommTrainerScenario buildScenario() {
		return CommTrainerEvaluationSettingsController.withStoredEvaluation(buildDraft(),
				ScenarioResolver.resolve(config).scenario());
	}

	/**
	 * The languages of new input: the languages of the scenarios, and the
	 * language of the stored scenario, thus a scenario in a language that the
	 * administrator removed later can still be saved.
	 */
	private List<String> allowedLanguages() {
		return allowedLanguages(trainerModule.getLanguages(), ScenarioResolver.resolve(config).scenario());
	}

	/**
	 * @param moduleLanguages The languages of the scenarios
	 * @param stored The stored scenario, can be <code>null</code>
	 * @return The languages and the language of the stored scenario
	 */
	static List<String> allowedLanguages(List<String> moduleLanguages, CommTrainerScenario stored) {
		List<String> languages = new ArrayList<>(moduleLanguages);
		if (stored != null && stored.language() != null && !languages.contains(stored.language())) {
			languages.add(stored.language());
		}
		return languages;
	}

	/**
	 * Downloads the stored scenario as Markdown with the labels of the user.
	 */
	private void doExport(UserRequest ureq) {
		ResolvedScenario resolved = ScenarioResolver.resolve(config);
		if (resolved.origin() == ScenarioResolver.Origin.MISSING) {
			showWarning("config.scenario.missing");
			return;
		} else if (!resolved.isAvailable()) {
			showError("config.scenario.error");
			return;
		}
		CommTrainerScenario scenario = ScenarioDefaults.complete(resolved.scenario(), null);
		CommTrainerMedium medium = scenario.medium();
		String markdown = ScenarioMarkdown.write(scenario, key -> translate(CommTrainerChatView.textKey(medium, key)),
				communicationModels.getEnabledModelKeys(), trainerModule.getLanguages());

		StringMediaResource resource = new StringMediaResource();
		resource.setContentType("text/markdown;charset=utf-8");
		resource.setEncoding("UTF-8");
		resource.setData(markdown);
		resource.setDownloadable(true, ScenarioMarkdown.fileName(scenario.title()));
		ureq.getDispatchResult().setResultingMediaResource(resource);
	}

	/**
	 * "New scenario" replaces the scenario: asks first when the form holds
	 * content.
	 */
	private void doConfirmNew(UserRequest ureq) {
		if (!hasContent(buildDraft())) {
			fireEvent(ureq, NEW_SCENARIO_EVENT);
			return;
		}
		confirmNewCtrl = activateYesNoDialog(ureq, translate("scenario.new"), translate("scenario.new.confirm"),
				confirmNewCtrl);
	}

	/**
	 * The summary on top of the form after the creation of the scenario: the
	 * fields that need a correction, marked at the fields, and the criteria
	 * of the file or the example that the rubric of the form does not have.
	 * The next rebuild of the form removes it, with the marks at the fields.
	 *
	 * @param ignoredCriteria The names of the ignored criteria
	 */
	public void showCreated(List<String> ignoredCriteria) {
		showCreated(ignoredCriteria, null);
	}

	/**
	 * The summary after the creation of the scenario, for a scenario of the
	 * AI help with the note that the AI wrote the texts and the fields whose
	 * text of the AI did not fit their rules.
	 *
	 * @param ignoredCriteria The names of the ignored criteria
	 * @param aiRefusedFields The keys of the fields that the AI help left
	 *        empty, <code>null</code> if the AI did not write the scenario
	 */
	public void showCreated(List<String> ignoredCriteria, List<String> aiRefusedFields) {
		List<ScenarioFinding> findings = showFindings();
		StringBuilder summary = new StringBuilder();
		summary.append(translate(findings.isEmpty() ? "scenario.create.done" : "scenario.create.incomplete"));
		if (findings.stream().anyMatch(finding -> ScenarioFields.isEvaluationField(finding.field()))) {
			summary.append(' ').append(translate("scenario.create.incomplete.evaluation"));
		}
		if (aiRefusedFields != null) {
			summary.append(' ').append(translate("scenario.ai.done"));
			if (!aiRefusedFields.isEmpty()) {
				String labels = String.join(", ", aiRefusedFields.stream()
						.map(field -> translate(view.textKey("field." + (view.isEmail() && ScenarioFields.OPENING_LINE.equals(field)
								? "emailOpeningLine" : field))))
						.map(StringHelper::escapeHtml).toList());
				summary.append(' ').append(translate("scenario.ai.refused", labels));
			}
		}
		if (!ignoredCriteria.isEmpty()) {
			String names = String.join(", ", ignoredCriteria.stream().map(StringHelper::escapeHtml).toList());
			summary.append(' ').append(translate("scenario.create.ignored", names));
		}
		if (findings.isEmpty() && ignoredCriteria.isEmpty() && aiRefusedFields == null) {
			introCont.setFormInfo(summary.toString());
		} else {
			introCont.setFormWarning(summary.toString());
		}
	}

	/**
	 * Marks the findings of the stored scenario at the fields of this tab,
	 * for example when the form opens or after "Regenerate". A section with
	 * a marked field is expanded, the first marked field gets the focus.
	 *
	 * @return The findings of the stored scenario, all tabs
	 */
	public List<ScenarioFinding> showFindings() {
		List<ScenarioFinding> findings = InstructionGeneration.status(config).findings();
		markFindings(findings, false);
		showErrors(sectionEls.values(), fieldEls.values());
		return findings;
	}

	/**
	 * Expands the section of the field and puts the focus on the field.
	 *
	 * @param field A field key of {@link ScenarioFields}
	 */
	public void focusField(String field) {
		FormItem el = fieldEls.get(field);
		if (el == null || !el.isVisible()) {
			return;
		}
		for (FormSection sectionEl : sectionEls.values()) {
			if (contains(sectionEl, el)) {
				sectionEl.setCollapsed(false);
			}
		}
		el.setFocus(true);
	}

	/**
	 * @return true if the item is the element or holds it, also in a nested
	 *         layout
	 */
	static boolean contains(FormItem item, FormItem el) {
		if (item == el) {
			return true;
		}
		if (item instanceof FormItemContainer container) {
			for (FormItem child : container.getFormComponents().values()) {
				if (contains(child, el)) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Shows the fields of the other medium. The e-mail fields come back when
	 * the Author returns to the e-mail exchange before leaving the form.
	 */
	private void doChangeMedium(UserRequest ureq, CommTrainerMedium medium) {
		CommTrainerScenario s = buildDraft();
		if (medium == null || medium == s.medium()) {
			return;
		}
		Email email;
		if (medium == CommTrainerMedium.EMAIL) {
			email = emailStash == null ? new Email("", "", "", "", "") : emailStash;
		} else {
			emailStash = s.email();
			email = null;
		}
		draft = new CommTrainerScenario(s.modelKey(), s.language(), s.title(), s.communicationModel(),
				s.setting(), s.learnerBriefing(), s.conversationGoal(), s.successConditions(), s.simulatedPerson(),
				s.facilitatorBriefing(), s.frame(), s.criteria(), medium, email);
		rebuild(ureq);
		markDirty();
	}

	/**
	 * @return true if the scenario has a text or an entry that a new
	 *         scenario would replace
	 */
	static boolean hasContent(CommTrainerScenario s) {
		SimulatedPerson person = s.simulatedPerson();
		FacilitatorBriefing briefing = s.facilitatorBriefing();
		List<String> texts = new ArrayList<>();
		texts.add(s.title());
		texts.add(s.setting());
		texts.add(s.learnerBriefing());
		texts.add(s.conversationGoal());
		if (person != null) {
			texts.add(person.name());
			texts.add(person.role());
			texts.add(person.situation());
			texts.add(person.persona());
			texts.add(person.openingLine());
		}
		return texts.stream().anyMatch(StringHelper::containsNonWhitespace)
				|| !isEmpty(s.successConditions())
				|| (person != null && (!isEmpty(person.hiddenInterests()) || !isEmpty(person.responseRules())))
				|| (briefing != null && (!isEmpty(briefing.abortCriteria()) || !isEmpty(briefing.observationFocus())));
	}

	private static boolean isEmpty(List<?> list) {
		return list == null || list.isEmpty();
	}

	/**
	 * @return The scenario of the form: the values of the elements over the
	 *         draft. A field without element keeps the value of the draft.
	 */
	private CommTrainerScenario buildDraft() {
		CommTrainerScenario d = draft;
		SimulatedPerson p = d.simulatedPerson();
		FacilitatorBriefing b = d.facilitatorBriefing();

		Email email = null;
		if (d.isEmailMedium()) {
			Email e = d.email() == null ? new Email("", "", "", "", "") : d.email();
			email = new Email(text(ScenarioFields.EMAIL_SUBJECT, e.subject()),
					text(ScenarioFields.PERSON_ADDRESS, e.simulatedPersonAddress()),
					text(ScenarioFields.PERSON_SIGNATURE, e.simulatedPersonSignature()),
					text(ScenarioFields.LEARNER_NAME, e.learnerName()),
					text(ScenarioFields.LEARNER_ADDRESS, e.learnerAddress()));
		}

		String voice = p.voice();
		if (voiceEl != null && voiceEl.isOneSelected()) {
			voice = VOICE_INSTANCE.equals(voiceEl.getSelectedKey()) ? null : voiceEl.getSelectedKey();
		}
		String mood = p.voiceMood();
		if (voiceMoodEl != null && voiceMoodEl.isOneSelected()) {
			mood = MOOD_NONE.equals(voiceMoodEl.getSelectedKey()) ? null : voiceMoodEl.getSelectedKey();
		}
		String register = p.register();
		if (registerEl != null) {
			register = registerEl.isOneSelected() ? registerEl.getSelectedKey() : null;
		}
		SimulatedPerson person = new SimulatedPerson(text(ScenarioFields.PERSON_NAME, p.name()),
				text(ScenarioFields.PERSON_ROLE, p.role()), text(ScenarioFields.PERSON_SITUATION, p.situation()),
				text(ScenarioFields.PERSONA, p.persona()), register, text(ScenarioFields.OPENING_LINE, p.openingLine()),
				lines(ScenarioFields.HIDDEN_INTERESTS, p.hiddenInterests()), responseRules(p),
				text(ScenarioFields.LEARNER_ROLE, p.learnerRole()), text(ScenarioFields.SURFACE_TOPICS, p.surfaceTopics()),
				text(ScenarioFields.DISCLOSURE_BLOCKERS, p.disclosureBlockers()),
				text(ScenarioFields.ANTI_PATTERNS, p.antiPatterns()), text(ScenarioFields.RESTRAINT_RULE, p.restraintRule()),
				text(ScenarioFields.CLOSING_RULE, p.closingRule()), voice, mood);

		FacilitatorBriefing briefing = new FacilitatorBriefing(lines(ScenarioFields.OBSERVATION_FOCUS, b.observationFocus()),
				lines(ScenarioFields.ABORT_CRITERIA, b.abortCriteria()), text(ScenarioFields.STUCK_SIGNAL, b.stuckSignal()),
				text(ScenarioFields.DEVIATION_EXAMPLES, b.deviationExamples()),
				text(ScenarioFields.SUMMARY_QUESTION, b.summaryQuestion()), b.debriefing());

		int turns = d.frame().maxLearnerTurns();
		if (maxTurnsEl != null && maxTurnsEl.validateIntValue()) {
			turns = maxTurnsEl.getIntValue();
		}
		Integer interventionLevel = d.frame().interventionLevel();
		if (interventionLevelEl != null && interventionLevelEl.isOneSelected()) {
			interventionLevel = Integer.valueOf(interventionLevelEl.getSelectedKey());
		}
		Frame frame = new Frame(text(ScenarioFields.TOPIC_LIMITS, d.frame().topicLimits()), turns, interventionLevel);

		String language = d.language();
		if (languageEl != null && languageEl.isOneSelected()) {
			language = languageEl.getSelectedKey();
		}
		return new CommTrainerScenario(d.modelKey(), language, text(ScenarioFields.TITLE, d.title()),
				communicationModel(d, language), text(ScenarioFields.SETTING, d.setting()),
				text(ScenarioFields.LEARNER_BRIEFING, d.learnerBriefing()),
				text(ScenarioFields.CONVERSATION_GOAL, d.conversationGoal()),
				lines(ScenarioFields.SUCCESS_CONDITIONS, d.successConditions()), person, briefing, frame,
				d.criteria(), d.medium(), email);
	}

	/**
	 * @return The name of the user defined model from its field; the name of
	 *         a model of OpenOlat in the language of the scenario; the name of
	 *         the draft for an unknown model
	 */
	private String communicationModel(CommTrainerScenario d, String language) {
		if (view.isCustomModel()) {
			return text(ScenarioFields.MODEL, d.communicationModel());
		}
		CommunicationModel model = communicationModels.getModel(d.modelKey());
		if (model == null) {
			return d.communicationModel();
		}
		String name = model.getInstructionName(language);
		return StringHelper.containsNonWhitespace(name) ? name : null;
	}

	/**
	 * @return The rules of the text area; a line that stays at its position
	 *         keeps its id
	 */
	private List<ResponseRule> responseRules(SimulatedPerson p) {
		if (fieldEls.get(ScenarioFields.RESPONSE_RULES) instanceof TextElement el) {
			return ScenarioLines.parseRules(el.getValue(), p.responseRules());
		}
		return p.responseRules();
	}

	/**
	 * @return The text of the element without the whitespace at the start
	 *         and the end, the fallback without element
	 */
	private String text(String fieldKey, String fallback) {
		if (fieldEls.get(fieldKey) instanceof TextElement el) {
			return el.getValue() == null ? "" : el.getValue().strip();
		}
		return fallback;
	}

	private List<String> lines(String fieldKey, List<String> fallback) {
		if (fieldEls.get(fieldKey) instanceof TextElement el) {
			return ScenarioLines.parse(el.getValue());
		}
		return fallback;
	}

	/**
	 * Removes all elements and builds them again from the draft. The sections
	 * keep their expanded state.
	 */
	private void rebuild(UserRequest ureq) {
		sectionEls.forEach((key, sectionEl) -> sectionStates.remember(key, sectionEl.isCollapsed()));
		flc.removeAll();
		initForm(flc, this, ureq);
	}
}
