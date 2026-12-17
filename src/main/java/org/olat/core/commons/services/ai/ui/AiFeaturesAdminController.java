/**
 * <a href="https://www.openolat.org">
 * OpenOlat - Online Learning and Training</a><br>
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
package org.olat.core.commons.services.ai.ui;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.olat.core.commons.services.ai.AiEmbeddingSPI;
import org.olat.core.commons.services.ai.AiFeature;
import org.olat.core.commons.services.ai.AiModule;
import org.olat.core.commons.services.ai.AiSPI;
import org.olat.core.commons.services.ai.AiSpeechService;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.core.gui.components.form.flexible.elements.FormToggle;
import org.olat.core.gui.components.form.flexible.elements.IntegerElement;
import org.olat.core.gui.components.form.flexible.elements.SingleSelection;
import org.olat.core.gui.components.form.flexible.elements.StaticTextElement;
import org.olat.core.gui.components.form.flexible.elements.TextElement;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.form.flexible.impl.FormLayoutContainer;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.components.util.SelectionValues;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.render.DomWrapperElement;
import org.olat.core.util.StringHelper;
import org.olat.modules.taxonomy.matching.TaxonomyMatchingModule;
import org.olat.modules.taxonomy.matching.TaxonomyMatchingService;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Admin form to configure which AI provider and model to use for each AI
 * feature. Currently supports: Taxonomy Matching, Image Description Generator,
 * MC Question Generator, Essay Question Generator, Essay Grading, Communication Trainer, Speech to text
 * and Text to speech. Each feature has an enable toggle, a provider dropdown, and a model selector. The
 * two speech features list only the generic providers; text to speech adds the default voice, a
 * dropdown if the provider lists its voices ({@link AiSpeechService#getVoices(String)}), a free-text
 * field otherwise. The model list of a speech provider holds all its models, also the language models:
 * the providers do not mark the modality. The first entry of a model or voice dropdown is "Specify
 * model" or "Specify voice": with it a text field takes a value that the list does not hold, and a
 * stored value that the provider does not list selects it. Most features have a "Run test" button
 * that tests the provider and model shown in the form, saved or not ({@link AiFeaturesTestController},
 * for the Communication Trainer and the two speech features {@link AiLiveTestController}).
 *
 * All form items are created once in {@link #initForm}, in their final visual
 * order. The model selector is the only item whose content depends on the
 * selected provider: a provider that publishes a model list shows a dropdown,
 * a provider that does not shows a free-text field. Both elements are created
 * up front; on a provider change the dropdown is repopulated in place
 * ({@link SingleSelection#setKeysAndValues}) and the active element is toggled
 * via visibility. No form item is ever removed and re-added, so the rendered
 * order is fixed by the init order alone.
 *
 * Initial date: 25.02.2026<br>
 *
 * @author gnaegi@frentix.com, https://www.frentix.com
 *
 */
public class AiFeaturesAdminController extends FormBasicController {

	// No model can produce valid structured JSON output (required keys, nested
	// arrays) in fewer tokens than this, for any of the four AI features.
	private static final int MIN_MAX_OUTPUT_TOKENS = 1024;
	/** The key of the first entry of a model list, no provider names a model like that */
	private static final String CUSTOM_KEY = "oo-specify-custom";
	private static final Custom CUSTOM_MODEL = new Custom("ai.feature.model.custom", "ai.feature.model.custom.name");
	private static final Custom CUSTOM_VOICE = new Custom("ai.feature.voice.custom", "ai.feature.voice.custom.name");

	/** The entry of the list and the label of the free-text element under it */
	private record Custom(String entryKey, String nameKey) {
		//
	}

	// A timeout below this can never let a real AI call complete and would
	// just cause constant spurious timeouts.
	private static final int MIN_TIMEOUT_SECONDS = 10;

	// Below this, the input text is too small to hold a meaningful prompt
	// (page content, question source text) for any of the two features.
	private static final int MIN_MAX_INPUT_CHARS = 1000;

	// Below this, a student answer is too short to exercise the grading
	// pre-filter in any meaningful way.
	private static final int MIN_MAX_INPUT_WORDS = 50;

	// Taxonomy Matching elements
	private FormToggle taxMatchEnabledEl;
	private SingleSelection taxMatchSpiEl;
	private SingleSelection taxMatchModelDropdownEl;
	private TextElement taxMatchModelTextEl;
	private FormItem taxMatchModelEl;

	// Image Description Generator elements
	private FormToggle imgDescEnabledEl;
	private FormToggle imgDescUserDefaultEl;
	private SingleSelection imgDescSpiEl;
	private SingleSelection imgDescModelDropdownEl;
	private TextElement imgDescModelTextEl;
	private FormItem imgDescModelEl;
	private IntegerElement imgDescMaxOutputTokensEl;
	private IntegerElement imgDescTimeoutSecondsEl;
	private FormLink imgDescTestLink;

	// MC Question Generator elements
	private FormToggle mcEnabledEl;
	private SingleSelection mcGeneratorSpiEl;
	private SingleSelection mcModelDropdownEl;
	private TextElement mcModelTextEl;
	private FormItem mcGeneratorModelEl;
	private IntegerElement mcMaxInputCharsEl;
	private IntegerElement mcMaxOutputTokensEl;
	private IntegerElement mcTimeoutSecondsEl;
	private FormLink mcTestLink;

	// Essay Question Generator elements
	private FormToggle essayGenEnabledEl;
	private SingleSelection essayGenSpiEl;
	private SingleSelection essayGenModelDropdownEl;
	private TextElement essayGenModelTextEl;
	private FormItem essayGenModelEl;
	private IntegerElement essayGenMaxInputCharsEl;
	private IntegerElement essayGenMaxOutputTokensEl;
	private IntegerElement essayGenTimeoutSecondsEl;
	private FormLink essayGenTestLink;

	// Essay Grading elements
	private FormToggle essayGradingEnabledEl;
	private FormToggle essayGradingUserDefaultEl;
	private SingleSelection essayGradingSpiEl;
	private SingleSelection essayGradingModelDropdownEl;
	private TextElement essayGradingModelTextEl;
	private FormItem essayGradingModelEl;
	private IntegerElement essayGradingMaxInputWordsEl;
	private IntegerElement essayGradingMaxOutputTokensEl;
	private IntegerElement essayGradingTimeoutSecondsEl;
	private FormLink essayGradingTestLink;

	// Communication Trainer elements
	private FormToggle commTrainerEnabledEl;
	private FormToggle commTrainerUserDefaultEl;
	private SingleSelection commTrainerSpiEl;
	private SingleSelection commTrainerModelDropdownEl;
	private TextElement commTrainerModelTextEl;
	private FormItem commTrainerModelEl;
	private StaticTextElement commTrainerModelHintEl;
	private IntegerElement commTrainerMaxOutputTokensEl;
	/** The lists with the entry "Specify model" and their free-text element */
	private final Map<SingleSelection, TextElement> customTextEls = new HashMap<>();
	private final Map<TextElement, String> textLabelKeys = new HashMap<>();
	// the help of a free-text element says that the provider lists nothing: not shown under a list
	private final Map<TextElement, String> textHelpKeys = new HashMap<>();
	private IntegerElement commTrainerTimeoutSecondsEl;
	private FormLink commTrainerTestLink;

	// Speech to text and text to speech elements (AiSpeechService)
	private FormToggle speechToTextEnabledEl;
	private SingleSelection speechToTextSpiEl;
	private SingleSelection speechToTextModelDropdownEl;
	private TextElement speechToTextModelTextEl;
	private FormItem speechToTextModelEl;
	private FormLink speechToTextTestLink;
	private FormToggle textToSpeechEnabledEl;
	private SingleSelection textToSpeechSpiEl;
	private SingleSelection textToSpeechModelDropdownEl;
	private TextElement textToSpeechModelTextEl;
	private FormItem textToSpeechModelEl;
	private SingleSelection textToSpeechVoiceDropdownEl;
	private TextElement textToSpeechVoiceTextEl;
	private FormItem textToSpeechVoiceEl;
	private FormLink textToSpeechTestLink;

	// Test controller
	private AiFeaturesTestController testCtrl;
	
	private final boolean readOnly;

	@Autowired
	private AiModule aiModule;
	@Autowired
	private AiSpeechService aiSpeechService;
	@Autowired
	private TaxonomyMatchingModule taxonomyMatchingModule;
	@Autowired
	private TaxonomyMatchingService taxonomyMatchingService;

	public AiFeaturesAdminController(UserRequest ureq, WindowControl wControl, boolean readOnly) {
		super(ureq, wControl);
		this.readOnly = readOnly;
		initForm(ureq);
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		setFormTitle("ai.features.title");
		setFormDescription("ai.features.desc");

		// ---- Taxonomy Matching section ----
		uifactory.addSpacerElement("taxMatchSpacer", formLayout, false);
		StaticTextElement taxonomyTitleEl = uifactory.addStaticTextElement("taxMatchTitle", null,
				"<h4>" + translate(AiFeature.TaxonomyMatching.getI18nKey()) + "</h4>", formLayout);
		taxonomyTitleEl.setDomWrapperElement(DomWrapperElement.div);
		
		boolean taxMatchEnabled = taxonomyMatchingModule != null && taxonomyMatchingModule.isEnabled();
		taxMatchEnabledEl = uifactory.addToggleButton("taxMatch.enabled", "ai.feature.enabled",
				translate("on"), translate("off"), formLayout);
		taxMatchEnabledEl.addActionListener(FormEvent.ONCHANGE);
		taxMatchEnabledEl.toggle(taxMatchEnabled);
		taxMatchEnabledEl.setEnabled(!readOnly);

		String taxMatchSpiId = taxonomyMatchingModule != null ? taxonomyMatchingModule.getSpiId() : null;
		taxMatchSpiEl = buildEmbeddingSpiDropdown("taxMatch.spi", taxMatchSpiId, formLayout);
		taxMatchSpiEl.setEnabled(!readOnly);
		taxMatchModelDropdownEl = addModelDropdown("taxMatch.model", "ai.feature.taxonomy-matching.model", formLayout);
		taxMatchModelDropdownEl.setEnabled(!readOnly);
		taxMatchModelTextEl = addModelTextElement("taxMatch.model.text", "ai.feature.taxonomy-matching.model", formLayout);
		taxMatchModelTextEl.setEnabled(!readOnly);
		
		// ---- Image Description Generator section ----
		uifactory.addSpacerElement("imgDescSpacer", formLayout, false);
		StaticTextElement imgDescTitleEl = uifactory.addStaticTextElement("imgDescTitle", null,
				"<h4>" + translate(AiFeature.ImageDescriptionGenerator.getI18nKey()) + "</h4>", formLayout);
		imgDescTitleEl.setDomWrapperElement(DomWrapperElement.div);
		
		boolean imgDescEnabled = aiModule.isImageDescriptionGeneratorEnabled();
		imgDescEnabledEl = uifactory.addToggleButton("imgDesc.enabled", "ai.feature.enabled",
				translate("on"), translate("off"), formLayout);
		imgDescEnabledEl.addActionListener(FormEvent.ONCHANGE);
		imgDescEnabledEl.toggle(imgDescEnabled);
		imgDescEnabledEl.setEnabled(!readOnly);

		imgDescUserDefaultEl = addUserDefaultToggle("imgDesc.user.default",
				AiFeature.ImageDescriptionGenerator, formLayout);

		imgDescSpiEl = buildSpiDropdown("imgDesc.spi", aiModule.getImgDescSpiId(), formLayout,
				aiModule.getEnabledProviders());
		imgDescSpiEl.setEnabled(!readOnly);
		imgDescModelDropdownEl = addModelDropdown("imgDesc.model", "ai.feature.image-description-generator.model", formLayout); 
		imgDescModelDropdownEl.setEnabled(!readOnly);
		imgDescModelTextEl = addModelTextElement("imgDesc.model.text", "ai.feature.image-description-generator.model", formLayout);
		imgDescModelTextEl.setEnabled(!readOnly);
		imgDescMaxOutputTokensEl = addMaxOutputTokensElement("imgDesc.max.output.tokens",
				"ai.feature.image-description-generator.max-output-tokens", aiModule.getImgDescMaxOutputTokens(), formLayout);
		imgDescMaxOutputTokensEl.setEnabled(!readOnly);
		imgDescTimeoutSecondsEl = addTimeoutElement("imgDesc.timeout.seconds",
				"ai.feature.image-description-generator.timeout-seconds", aiModule.getImgDescTimeoutSeconds(), formLayout);
		imgDescTimeoutSecondsEl.setEnabled(!readOnly);
		imgDescTestLink = addTestLink("imgDesc.test", formLayout);

		// ---- MC Question Generator section ----
		uifactory.addSpacerElement("mcSpacer", formLayout, false);
		StaticTextElement mcQuestionTitleEl = uifactory.addStaticTextElement("mcTitle", null,
				"<h4>" + translate(AiFeature.MCQuestionGenerator.getI18nKey()) + "</h4>", formLayout);
		mcQuestionTitleEl.setDomWrapperElement(DomWrapperElement.div);
		
		boolean mcEnabled = aiModule.isMCQuestionGeneratorEnabled();
		mcEnabledEl = uifactory.addToggleButton("mc.enabled", "ai.feature.enabled",
				translate("on"), translate("off"), formLayout);
		mcEnabledEl.setEnabled(!readOnly);
		mcEnabledEl.addActionListener(FormEvent.ONCHANGE);
		mcEnabledEl.toggle(mcEnabled);

		mcGeneratorSpiEl = buildSpiDropdown("mc.spi", aiModule.getMCGeneratorSpiId(), formLayout,
				aiModule.getEnabledProviders());
		mcGeneratorSpiEl.setEnabled(!readOnly);
		mcModelDropdownEl = addModelDropdown("mc.model", "ai.feature.model", formLayout);
		mcModelDropdownEl.setEnabled(!readOnly);
		mcModelTextEl = addModelTextElement("mc.model.text", "ai.feature.model", formLayout);
		mcModelTextEl.setEnabled(!readOnly);
		mcMaxInputCharsEl = addIntegerConfigElement("mc.max.input.chars",
				"ai.feature.mc-question-generator.max-input-chars", aiModule.getMCGeneratorMaxInputChars(), formLayout);
		mcMaxInputCharsEl.setEnabled(!readOnly);
		mcMaxOutputTokensEl = addMaxOutputTokensElement("mc.max.output.tokens",
				"ai.feature.mc-question-generator.max-output-tokens", aiModule.getMCGeneratorMaxOutputTokens(), formLayout);
		mcMaxOutputTokensEl.setEnabled(!readOnly);
		mcTimeoutSecondsEl = addTimeoutElement("mc.timeout.seconds",
				"ai.feature.mc-question-generator.timeout-seconds", aiModule.getMCGeneratorTimeoutSeconds(), formLayout);
		mcTimeoutSecondsEl.setEnabled(!readOnly);
		mcTestLink = addTestLink("mc.test", formLayout);

		// ---- Essay Question Generator section ----
		uifactory.addSpacerElement("essayGenSpacer", formLayout, false);
		StaticTextElement essayGenTitleEl = uifactory.addStaticTextElement("essayGenTitle", null,
				"<h4>" + translate(AiFeature.EssayGeneration.getI18nKey()) + "</h4>", formLayout);
		essayGenTitleEl.setDomWrapperElement(DomWrapperElement.div);
		
		boolean essayGenEnabled = aiModule.isEssayGenerationEnabled();
		essayGenEnabledEl = uifactory.addToggleButton("essayGen.enabled", "ai.feature.enabled",
				translate("on"), translate("off"), formLayout);
		essayGenEnabledEl.setEnabled(!readOnly);
		essayGenEnabledEl.addActionListener(FormEvent.ONCHANGE);
		essayGenEnabledEl.toggle(essayGenEnabled);

		essayGenSpiEl = buildSpiDropdown("essayGen.spi", aiModule.getEssayGenerationSpiId(), formLayout,
				aiModule.getEnabledProviders());
		essayGenSpiEl.setEnabled(!readOnly);
		essayGenModelDropdownEl = addModelDropdown("essayGen.model", "ai.feature.model", formLayout);
		essayGenModelDropdownEl.setEnabled(!readOnly);
		essayGenModelTextEl = addModelTextElement("essayGen.model.text", "ai.feature.model", formLayout);
		essayGenModelTextEl.setEnabled(!readOnly);
		essayGenMaxInputCharsEl = addIntegerConfigElement("essayGen.max.input.chars",
				"ai.feature.essay-generation.max-input-chars", aiModule.getEssayGenerationMaxInputChars(), formLayout);
		essayGenMaxInputCharsEl.setEnabled(!readOnly);
		essayGenMaxOutputTokensEl = addMaxOutputTokensElement("essayGen.max.output.tokens",
				"ai.feature.essay-generation.max-output-tokens", aiModule.getEssayGenerationMaxOutputTokens(), formLayout);
		essayGenMaxOutputTokensEl.setEnabled(!readOnly);
		essayGenTimeoutSecondsEl = addTimeoutElement("essayGen.timeout.seconds",
				"ai.feature.essay-generation.timeout-seconds", aiModule.getEssayGenerationTimeoutSeconds(), formLayout);
		essayGenTimeoutSecondsEl.setEnabled(!readOnly);
		essayGenTestLink = addTestLink("essayGen.test", formLayout);

		// ---- Essay Grading section ----
		uifactory.addSpacerElement("essayGradingSpacer", formLayout, false);
		StaticTextElement essayGradingTitle = uifactory.addStaticTextElement("essayGradingTitle", null,
				"<h4>" + translate(AiFeature.EssayGrading.getI18nKey()) + "</h4>", formLayout);
		essayGradingTitle.setDomWrapperElement(DomWrapperElement.div);
		
		boolean essayGradingEnabled = aiModule.isEssayGradingEnabled();
		essayGradingEnabledEl = uifactory.addToggleButton("essayGrading.enabled", "ai.feature.enabled",
				translate("on"), translate("off"), formLayout);
		essayGradingEnabledEl.setEnabled(!readOnly);
		essayGradingEnabledEl.addActionListener(FormEvent.ONCHANGE);
		essayGradingEnabledEl.toggle(essayGradingEnabled);

		essayGradingUserDefaultEl = addUserDefaultToggle("essayGrading.user.default",
				AiFeature.EssayGrading, formLayout);

		essayGradingSpiEl = buildSpiDropdown("essayGrading.spi", aiModule.getEssayGradingSpiId(), formLayout,
				aiModule.getEnabledProviders());
		essayGradingSpiEl.setEnabled(!readOnly);
		essayGradingModelDropdownEl = addModelDropdown("essayGrading.model", "ai.feature.model", formLayout);
		essayGradingModelDropdownEl.setEnabled(!readOnly);
		essayGradingModelTextEl = addModelTextElement("essayGrading.model.text", "ai.feature.model", formLayout);
		essayGradingModelTextEl.setEnabled(!readOnly);

		essayGradingMaxInputWordsEl = addIntegerConfigElement("essayGrading.max.input.words",
				"ai.feature.essay-grading.max-input-words", aiModule.getEssayGradingMaxInputWords(), formLayout);
		essayGradingMaxInputWordsEl.setEnabled(!readOnly);
		essayGradingMaxOutputTokensEl = addMaxOutputTokensElement("essayGrading.max.output.tokens",
				"ai.feature.essay-grading.max-output-tokens", aiModule.getEssayGradingMaxOutputTokens(), formLayout);
		essayGradingMaxOutputTokensEl.setEnabled(!readOnly);
		essayGradingTimeoutSecondsEl = addTimeoutElement("essayGrading.timeout.seconds",
				"ai.feature.essay-grading.timeout-seconds", aiModule.getEssayGradingTimeoutSeconds(), formLayout);
		essayGradingTimeoutSecondsEl.setEnabled(!readOnly);
		essayGradingTestLink = addTestLink("essayGrading.test", formLayout);

		// ---- Communication Trainer section ----
		uifactory.addSpacerElement("commTrainerSpacer", formLayout, false);
		StaticTextElement commTrainerTitleEl = uifactory.addStaticTextElement("commTrainerTitle", null,
				"<h4>" + translate(AiFeature.CommTrainer.getI18nKey()) + "</h4>", formLayout);
		commTrainerTitleEl.setDomWrapperElement(DomWrapperElement.div);

		boolean commTrainerEnabled = aiModule.isCommTrainerEnabled();
		commTrainerEnabledEl = uifactory.addToggleButton("commTrainer.enabled", "ai.feature.enabled",
				translate("on"), translate("off"), formLayout);
		commTrainerEnabledEl.setEnabled(!readOnly);
		commTrainerEnabledEl.addActionListener(FormEvent.ONCHANGE);
		commTrainerEnabledEl.toggle(commTrainerEnabled);

		commTrainerUserDefaultEl = addUserDefaultToggle("commTrainer.user.default",
				AiFeature.CommTrainer, formLayout);

		commTrainerSpiEl = buildSpiDropdown("commTrainer.spi", aiModule.getCommTrainerSpiId(), formLayout,
				aiModule.getEnabledProviders());
		commTrainerSpiEl.setEnabled(!readOnly);
		commTrainerModelDropdownEl = addModelDropdown("commTrainer.model", "ai.feature.model", formLayout);
		commTrainerModelDropdownEl.setEnabled(!readOnly);
		commTrainerModelTextEl = addModelTextElement("commTrainer.model.text", "ai.feature.model", formLayout);
		commTrainerModelTextEl.setEnabled(!readOnly);
		commTrainerModelHintEl = uifactory.addStaticTextElement("commTrainer.model.hint", null,
				translate("ai.feature.comm-trainer.model.hint"), formLayout);
		commTrainerMaxOutputTokensEl = addMaxOutputTokensElement("commTrainer.max.output.tokens",
				"ai.feature.comm-trainer.max-output-tokens", aiModule.getCommTrainerMaxOutputTokens(), formLayout);
		commTrainerMaxOutputTokensEl.setEnabled(!readOnly);
		commTrainerTimeoutSecondsEl = addTimeoutElement("commTrainer.timeout.seconds",
				"ai.feature.comm-trainer.timeout-seconds", aiModule.getCommTrainerTimeoutSeconds(), formLayout);
		commTrainerTimeoutSecondsEl.setEnabled(!readOnly);
		commTrainerTestLink = addTestLink("commTrainer.test", formLayout);

		// ---- Speech to text section ----
		uifactory.addSpacerElement("speechToTextSpacer", formLayout, false);
		StaticTextElement speechToTextTitleEl = uifactory.addStaticTextElement("speechToTextTitle", null,
				"<h4>" + translate(AiFeature.SpeechToText.getI18nKey()) + "</h4>", formLayout);
		speechToTextTitleEl.setDomWrapperElement(DomWrapperElement.div);
		speechToTextEnabledEl = addFeatureToggle("speechToText.enabled", aiModule.isSpeechToTextEnabled(), formLayout);
		speechToTextSpiEl = addSpeechSpiDropdown("speechToText.spi", aiModule.getSpeechToTextSpiId(), formLayout);
		speechToTextModelDropdownEl = addSpeechDropdown("speechToText.model", "ai.feature.speech.model", formLayout);
		speechToTextModelTextEl = addSpeechTextElement("speechToText.model.text", "ai.feature.speech.model", formLayout);
		speechToTextTestLink = addTestLink("speechToText.test", formLayout);

		// ---- Text to speech section ----
		uifactory.addSpacerElement("textToSpeechSpacer", formLayout, false);
		StaticTextElement textToSpeechTitleEl = uifactory.addStaticTextElement("textToSpeechTitle", null,
				"<h4>" + translate(AiFeature.TextToSpeech.getI18nKey()) + "</h4>", formLayout);
		textToSpeechTitleEl.setDomWrapperElement(DomWrapperElement.div);
		textToSpeechEnabledEl = addFeatureToggle("textToSpeech.enabled", aiModule.isTextToSpeechEnabled(), formLayout);
		textToSpeechSpiEl = addSpeechSpiDropdown("textToSpeech.spi", aiModule.getTextToSpeechSpiId(), formLayout);
		textToSpeechModelDropdownEl = addSpeechDropdown("textToSpeech.model", "ai.feature.speech.model", formLayout);
		textToSpeechModelTextEl = addSpeechTextElement("textToSpeech.model.text", "ai.feature.speech.model", formLayout);
		textToSpeechVoiceDropdownEl = addSpeechDropdown("textToSpeech.voice", "ai.feature.text-to-speech.voice", formLayout);
		textToSpeechVoiceTextEl = addSpeechTextElement("textToSpeech.voice.text", "ai.feature.text-to-speech.voice", formLayout);
		textToSpeechTestLink = addTestLink("textToSpeech.test", formLayout);

		// Save button
		FormLayoutContainer buttonsCont = uifactory.addButtonsFormLayout("buttons", null, formLayout);
		if(!readOnly) {
			uifactory.addFormSubmitButton("save", buttonsCont);
		}

		// Populate the model selectors and set the initial visibility. The order
		// of these calls no longer affects the layout, only the item content and
		// visibility, because nothing is removed or re-added.
		updateTaxMatchModel(getSelectedKey(taxMatchSpiEl));
		updateImgDescModel(getSelectedKey(imgDescSpiEl));
		updateMcModel(getSelectedKey(mcGeneratorSpiEl));
		updateEssayGenModel(getSelectedKey(essayGenSpiEl));
		updateEssayGradingModel(getSelectedKey(essayGradingSpiEl));
		updateCommTrainerModel(getSelectedKey(commTrainerSpiEl));
		updateSpeechToTextModel(getSelectedKey(speechToTextSpiEl));
		updateTextToSpeechModel(getSelectedKey(textToSpeechSpiEl));
	}

	private FormToggle addFeatureToggle(String elName, boolean on, FormItemContainer container) {
		FormToggle toggle = uifactory.addToggleButton(elName, "ai.feature.enabled", translate("on"), translate("off"), container);
		toggle.setEnabled(!readOnly);
		toggle.addActionListener(FormEvent.ONCHANGE);
		toggle.toggle(on);
		return toggle;
	}

	/**
	 * The provider of a speech feature: only the enabled generic instances.
	 */
	private SingleSelection addSpeechSpiDropdown(String elName, String currentSpiId, FormItemContainer container) {
		List<AiSPI> providers = aiModule.getEnabledSpeechProviders();
		SingleSelection spiEl = buildSpiDropdown(elName, currentSpiId, container, providers);
		spiEl.setHelpTextKey("ai.feature.speech.spi.help", null);
		spiEl.setEnabled(!readOnly && !providers.isEmpty());
		return spiEl;
	}

	/**
	 * The model or the voice of a speech feature when the provider lists
	 * them. The model list holds all models of the provider, the help says so.
	 */
	private SingleSelection addSpeechDropdown(String elName, String labelKey, FormItemContainer container) {
		SingleSelection dropdown = addModelDropdown(elName, labelKey, container);
		dropdown.setHelpTextKey(labelKey + ".list.help", null);
		dropdown.setEnabled(!readOnly);
		return dropdown;
	}

	/**
	 * The model or the voice of a speech feature as free text, when the
	 * provider lists none.
	 */
	private TextElement addSpeechTextElement(String elName, String labelKey, FormItemContainer container) {
		TextElement textEl = uifactory.addTextElement(elName, labelKey, 128, "", container);
		textLabelKeys.put(textEl, labelKey);
		textHelpKeys.put(textEl, labelKey + ".help");
		textEl.setHelpTextKey(labelKey + ".help", null);
		textEl.setMandatory(true);
		textEl.setEnabled(!readOnly);
		return textEl;
	}

	private SingleSelection addModelDropdown(String elName, String labelKey, FormItemContainer container) {
		SingleSelection dropdown = uifactory.addDropdownSingleselect(elName, labelKey, container,
				new String[] { "-" }, new String[] { "-" }, null);
		dropdown.setMandatory(true);
		// the entry "Specify model" shows or hides the free-text element
		dropdown.addActionListener(FormEvent.ONCHANGE);
		return dropdown;
	}

	private TextElement addModelTextElement(String elName, String labelKey, FormItemContainer container) {
		TextElement textEl = uifactory.addTextElement(elName, labelKey, 256, "", container);
		textLabelKeys.put(textEl, labelKey);
		return textEl;
	}

	private IntegerElement addMaxOutputTokensElement(String elName, String labelKey, int currentValue,
			FormItemContainer container) {
		return addIntegerConfigElement(elName, labelKey, currentValue, container);
	}

	private IntegerElement addTimeoutElement(String elName, String labelKey, int currentValue,
			FormItemContainer container) {
		return addIntegerConfigElement(elName, labelKey, currentValue, container);
	}

	private IntegerElement addIntegerConfigElement(String elName, String labelKey, int currentValue,
			FormItemContainer container) {
		IntegerElement configEl = uifactory.addIntegerElement(elName, labelKey, currentValue, container);
		configEl.setHelpTextKey(labelKey + ".help", null);
		configEl.setMandatory(true);
		return configEl;
	}

	/**
	 * The system default of a user-controlled feature. A person can override it
	 * in the user settings under "AI settings".
	 */
	private FormToggle addUserDefaultToggle(String elName, AiFeature feature, FormItemContainer container) {
		FormToggle userDefaultEl = uifactory.addToggleButton(elName, "ai.feature.user.default",
				translate("on"), translate("off"), container);
		userDefaultEl.setHelpTextKey("ai.feature.user.default.help", null);
		userDefaultEl.toggle(aiModule.isUserDefaultOn(feature));
		userDefaultEl.setEnabled(!readOnly);
		return userDefaultEl;
	}

	private FormLink addTestLink(String elName, FormItemContainer container) {
		FormLink testLink = uifactory.addFormLink(elName, elName, "ai.feature.test", null, container, Link.BUTTON_SMALL);
		testLink.setGhost(true);
		testLink.setIconLeftCSS("o_icon o_icon_ai");
		return testLink;
	}

	private SingleSelection buildSpiDropdown(String elName, String currentSpiId, FormItemContainer container,
			List<AiSPI> spis) {
		String[] keys;
		String[] values;
		if (spis.isEmpty()) {
			keys = new String[] { "-" };
			values = new String[] { translate("ai.feature.spi.none") };
		} else {
			SelectionValues sv = new SelectionValues();
			for (AiSPI spi : spis) {
				sv.add(SelectionValues.entry(spi.getId(), spi.getName()));
			}
			sv.sort(SelectionValues.VALUE_ASC);
			keys = sv.keys();
			values = sv.values();
		}

		SingleSelection spiEl = uifactory.addDropdownSingleselect(elName, "ai.feature.spi",
				container, keys, values, null);
		spiEl.setEnabled(!spis.isEmpty());
		spiEl.addActionListener(FormEvent.ONCHANGE);

		if (StringHelper.containsNonWhitespace(currentSpiId)) {
			for (String key : keys) {
				if (key.equals(currentSpiId)) {
					spiEl.select(key, true);
					break;
				}
			}
		}
		// Default to the first provider when nothing is configured yet, so the
		// dependent model dropdown can be populated on initial form load.
		if (!spis.isEmpty() && !spiEl.isOneSelected()) {
			spiEl.select(keys[0], true);
		}
		return spiEl;
	}

	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if (source == mcGeneratorSpiEl) {
			updateMcModel(getSelectedKey(mcGeneratorSpiEl));
		} else if (source == imgDescSpiEl) {
			updateImgDescModel(getSelectedKey(imgDescSpiEl));
		} else if (source == essayGenSpiEl) {
			updateEssayGenModel(getSelectedKey(essayGenSpiEl));
		} else if (source == essayGradingSpiEl) {
			updateEssayGradingModel(getSelectedKey(essayGradingSpiEl));
		} else if (source == commTrainerSpiEl) {
			updateCommTrainerModel(getSelectedKey(commTrainerSpiEl));
		} else if (source == taxMatchSpiEl) {
			updateTaxMatchModel(getSelectedKey(taxMatchSpiEl));
		} else if (source == speechToTextSpiEl) {
			updateSpeechToTextModel(getSelectedKey(speechToTextSpiEl));
		} else if (source == textToSpeechSpiEl) {
			updateTextToSpeechModel(getSelectedKey(textToSpeechSpiEl));
		} else if (source instanceof SingleSelection dropdownEl && customTextEls.containsKey(dropdownEl)) {
			updateAllVisibility();
		} else if (source == mcEnabledEl) {
			updateMcVisibility();
		} else if (source == imgDescEnabledEl) {
			updateImgDescVisibility();
		} else if (source == essayGenEnabledEl) {
			updateEssayGenVisibility();
		} else if (source == essayGradingEnabledEl) {
			updateEssayGradingVisibility();
		} else if (source == commTrainerEnabledEl) {
			updateCommTrainerVisibility();
		} else if (source == speechToTextEnabledEl) {
			updateSpeechToTextVisibility();
		} else if (source == textToSpeechEnabledEl) {
			updateTextToSpeechVisibility();
		} else if (source == taxMatchEnabledEl) {
			updateTaxMatchVisibility();
		} else if (source == mcTestLink) {
			doTestMcGenerator(ureq);
		} else if (source == imgDescTestLink) {
			doTestImgDescGenerator(ureq);
		} else if (source == essayGenTestLink) {
			doTestEssayGeneration(ureq);
		} else if (source == essayGradingTestLink) {
			doTestEssayGrading(ureq);
		} else if (source == commTrainerTestLink) {
			doTestCommTrainer(ureq);
		} else if (source == speechToTextTestLink) {
			doTestSpeechToText(ureq);
		} else if (source == textToSpeechTestLink) {
			doTestTextToSpeech(ureq);
		}
	}

	@Override
	protected void event(UserRequest ureq, Controller source, Event event) {
		if (source == testCtrl) {
			// test controller handles its own modal cleanup
		}
		super.event(ureq, source, event);
	}

	// ------ Model update: repopulate content, then set visibility ------
	//
	// Each method points the active model element (xxxModelEl) at the dropdown
	// when the provider publishes a model list, or at the free-text element
	// otherwise. No item is removed or re-added.

	private void updateTaxMatchModel(String spiId) {
		String currentModel = taxonomyMatchingModule != null ? taxonomyMatchingModule.getModel() : null;
		String storedSpiId = taxonomyMatchingModule != null ? taxonomyMatchingModule.getSpiId() : null;
		taxMatchModelEl = applyModel(spiId, storedSpiId, getEmbeddingModelsForSpi(spiId), currentModel,
				taxMatchModelDropdownEl, taxMatchModelTextEl, CUSTOM_MODEL);
		updateTaxMatchVisibility();
	}

	private void updateImgDescModel(String spiId) {
		imgDescModelEl = applyModel(spiId, aiModule.getImgDescSpiId(), getModelsForSpi(spiId), aiModule.getImgDescModel(),
				imgDescModelDropdownEl, imgDescModelTextEl, CUSTOM_MODEL);
		updateImgDescVisibility();
	}

	private void updateMcModel(String spiId) {
		mcGeneratorModelEl = applyModel(spiId, aiModule.getMCGeneratorSpiId(), getModelsForSpi(spiId), aiModule.getMCGeneratorModel(),
				mcModelDropdownEl, mcModelTextEl, CUSTOM_MODEL);
		updateMcVisibility();
	}

	private void updateEssayGenModel(String spiId) {
		essayGenModelEl = applyModel(spiId, aiModule.getEssayGenerationSpiId(), getModelsForSpi(spiId), aiModule.getEssayGenerationModel(),
				essayGenModelDropdownEl, essayGenModelTextEl, CUSTOM_MODEL);
		updateEssayGenVisibility();
	}

	private void updateEssayGradingModel(String spiId) {
		essayGradingModelEl = applyModel(spiId, aiModule.getEssayGradingSpiId(), getModelsForSpi(spiId), aiModule.getEssayGradingModel(),
				essayGradingModelDropdownEl, essayGradingModelTextEl, CUSTOM_MODEL);
		updateEssayGradingVisibility();
	}

	private void updateCommTrainerModel(String spiId) {
		commTrainerModelEl = applyModel(spiId, aiModule.getCommTrainerSpiId(), getModelsForSpi(spiId), aiModule.getCommTrainerModel(),
				commTrainerModelDropdownEl, commTrainerModelTextEl, CUSTOM_MODEL);
		updateCommTrainerVisibility();
	}

	private void updateSpeechToTextModel(String spiId) {
		speechToTextModelEl = applyModel(spiId, aiModule.getSpeechToTextSpiId(), getModelsForSpi(spiId),
				aiModule.getSpeechToTextModel(), speechToTextModelDropdownEl, speechToTextModelTextEl, CUSTOM_MODEL);
		updateSpeechToTextVisibility();
	}

	private void updateTextToSpeechModel(String spiId) {
		String storedSpiId = aiModule.getTextToSpeechSpiId();
		textToSpeechModelEl = applyModel(spiId, storedSpiId, getModelsForSpi(spiId),
				aiModule.getTextToSpeechModel(), textToSpeechModelDropdownEl, textToSpeechModelTextEl, CUSTOM_MODEL);
		textToSpeechVoiceEl = applyModel(spiId, storedSpiId, getVoicesForSpi(spiId),
				aiModule.getTextToSpeechVoice(), textToSpeechVoiceDropdownEl, textToSpeechVoiceTextEl, CUSTOM_VOICE);
		updateTextToSpeechVisibility();
	}

	/**
	 * A stored model or voice that its provider does not list (a model of an
	 * own installation, or a model the provider has removed from its list)
	 * must not get lost: the list then selects the entry "Specify model" and
	 * the free-text element holds the value. A value of another provider is
	 * not taken over.
	 *
	 * @return The value for the free-text element, or null if the list holds
	 *         the stored value or there is none for this provider
	 */
	static String customValue(List<String> listed, String spiId, String storedSpiId, String storedValue) {
		if (!StringHelper.containsNonWhitespace(storedValue) || !Objects.equals(spiId, storedSpiId)
				|| listed.contains(storedValue)) {
			return null;
		}
		return storedValue;
	}

	/**
	 * Set the model selectors to the desired state for the given provider and
	 * return the element that is now active. When the provider publishes a model
	 * list the dropdown is repopulated: its first entry is "Specify model", with
	 * it the free-text element under the dropdown takes a name that the list
	 * does not hold. Without a list the free-text element alone holds the
	 * configured model. Visibility is handled by the caller's
	 * updateXxxVisibility().
	 */
	private FormItem applyModel(String spiId, String storedSpiId, List<String> models, String currentModel,
			SingleSelection dropdownEl, TextElement textEl, Custom custom) {
		if (!models.isEmpty()) {
			SelectionValues sv = new SelectionValues();
			for (String model : models) {
				if (!CUSTOM_KEY.equals(model)) {
					sv.add(SelectionValues.entry(model, model));
				}
			}
			sv.sort(SelectionValues.VALUE_ASC);
			SelectionValues all = new SelectionValues();
			all.add(SelectionValues.entry(CUSTOM_KEY, translate(custom.entryKey())));
			all.addAll(sv);
			dropdownEl.setKeysAndValues(all.keys(), all.values(), null);

			String customValue = customValue(models, spiId, storedSpiId, currentModel);
			if (customValue != null) {
				dropdownEl.select(CUSTOM_KEY, true);
			} else if (StringHelper.containsNonWhitespace(currentModel) && sv.containsKey(currentModel)) {
				dropdownEl.select(currentModel, true);
			} else {
				dropdownEl.select(sv.keys()[0], true);
			}
			customTextEls.put(dropdownEl, textEl);
			textEl.setLabel(custom.nameKey(), null);
			textEl.setHelpText(null);
			textEl.setValue(customValue == null ? "" : customValue);
			textEl.setMandatory(true);
			textEl.setEnabled(!readOnly);
			return dropdownEl;
		}

		customTextEls.remove(dropdownEl);
		boolean hasSpi = StringHelper.containsNonWhitespace(spiId) && !"-".equals(spiId);
		textEl.setLabel(textLabelKeys.get(textEl), null);
		if (textHelpKeys.containsKey(textEl)) {
			textEl.setHelpTextKey(textHelpKeys.get(textEl), null);
		}
		textEl.setValue(hasSpi ? currentModel : "");
		textEl.setMandatory(hasSpi);
		textEl.setEnabled(hasSpi);
		return textEl;
	}

	/** @return true if the entry "Specify model" of the list is selected */
	private boolean isCustomSelected(SingleSelection dropdownEl) {
		return customTextEls.containsKey(dropdownEl) && dropdownEl.isOneSelected()
				&& CUSTOM_KEY.equals(dropdownEl.getSelectedKey());
	}

	private void updateAllVisibility() {
		updateTaxMatchVisibility();
		updateImgDescVisibility();
		updateMcVisibility();
		updateEssayGenVisibility();
		updateEssayGradingVisibility();
		updateCommTrainerVisibility();
		updateSpeechToTextVisibility();
		updateTextToSpeechVisibility();
	}

	// ------ Visibility: gate the section on its enable toggle ------

	private void updateTaxMatchVisibility() {
		boolean on = taxMatchEnabledEl.isOn();
		taxMatchSpiEl.setVisible(on);
		setModelVisibility(on, taxMatchModelEl, taxMatchModelDropdownEl, taxMatchModelTextEl);
	}

	private void updateImgDescVisibility() {
		boolean on = imgDescEnabledEl.isOn();
		updateUserDefaultState(imgDescUserDefaultEl, AiFeature.ImageDescriptionGenerator, on);
		imgDescSpiEl.setVisible(on);
		setModelVisibility(on, imgDescModelEl, imgDescModelDropdownEl, imgDescModelTextEl);
		imgDescMaxOutputTokensEl.setVisible(on);
		imgDescTimeoutSecondsEl.setVisible(on);
		imgDescTestLink.setVisible(on && hasSpiSelected(imgDescSpiEl) && hasModelValue(imgDescModelEl));
	}

	private void updateMcVisibility() {
		boolean on = mcEnabledEl.isOn();
		mcGeneratorSpiEl.setVisible(on);
		setModelVisibility(on, mcGeneratorModelEl, mcModelDropdownEl, mcModelTextEl);
		mcMaxInputCharsEl.setVisible(on);
		mcMaxOutputTokensEl.setVisible(on);
		mcTimeoutSecondsEl.setVisible(on);
		mcTestLink.setVisible(on && hasSpiSelected(mcGeneratorSpiEl) && hasModelValue(mcGeneratorModelEl));
	}

	private void updateEssayGenVisibility() {
		boolean on = essayGenEnabledEl.isOn();
		essayGenSpiEl.setVisible(on);
		setModelVisibility(on, essayGenModelEl, essayGenModelDropdownEl, essayGenModelTextEl);
		essayGenMaxInputCharsEl.setVisible(on);
		essayGenMaxOutputTokensEl.setVisible(on);
		essayGenTimeoutSecondsEl.setVisible(on);
		essayGenTestLink.setVisible(on && hasSpiSelected(essayGenSpiEl) && hasModelValue(essayGenModelEl));
	}

	private void updateEssayGradingVisibility() {
		boolean on = essayGradingEnabledEl.isOn();
		updateUserDefaultState(essayGradingUserDefaultEl, AiFeature.EssayGrading, on);
		essayGradingSpiEl.setVisible(on);
		setModelVisibility(on, essayGradingModelEl, essayGradingModelDropdownEl, essayGradingModelTextEl);
		essayGradingMaxInputWordsEl.setVisible(on);
		essayGradingMaxOutputTokensEl.setVisible(on);
		essayGradingTimeoutSecondsEl.setVisible(on);
		essayGradingTestLink.setVisible(on && hasSpiSelected(essayGradingSpiEl) && hasModelValue(essayGradingModelEl));
	}

	private void updateCommTrainerVisibility() {
		boolean on = commTrainerEnabledEl.isOn();
		updateUserDefaultState(commTrainerUserDefaultEl, AiFeature.CommTrainer, on);
		commTrainerSpiEl.setVisible(on);
		setModelVisibility(on, commTrainerModelEl, commTrainerModelDropdownEl, commTrainerModelTextEl);
		commTrainerModelHintEl.setVisible(on);
		commTrainerMaxOutputTokensEl.setVisible(on);
		commTrainerTimeoutSecondsEl.setVisible(on);
		commTrainerTestLink.setVisible(on && hasSpiSelected(commTrainerSpiEl) && hasModelValue(commTrainerModelEl));
	}

	private void updateSpeechToTextVisibility() {
		boolean on = speechToTextEnabledEl.isOn();
		speechToTextSpiEl.setVisible(on);
		setModelVisibility(on, speechToTextModelEl, speechToTextModelDropdownEl, speechToTextModelTextEl);
		speechToTextTestLink.setVisible(on && hasSpiSelected(speechToTextSpiEl) && hasModelValue(speechToTextModelEl));
	}

	private void updateTextToSpeechVisibility() {
		boolean on = textToSpeechEnabledEl.isOn();
		textToSpeechSpiEl.setVisible(on);
		setModelVisibility(on, textToSpeechModelEl, textToSpeechModelDropdownEl, textToSpeechModelTextEl);
		setModelVisibility(on, textToSpeechVoiceEl, textToSpeechVoiceDropdownEl, textToSpeechVoiceTextEl);
		textToSpeechTestLink.setVisible(on && hasSpiSelected(textToSpeechSpiEl) && hasModelValue(textToSpeechModelEl)
				&& hasModelValue(textToSpeechVoiceEl));
	}

	/**
	 * A disabled feature has no system default: the toggle is disabled and shown
	 * as off. Enabling the feature again restores the stored value. The stored
	 * value itself is never touched here, formOK saves the toggle only while the
	 * feature is enabled.
	 */
	private void updateUserDefaultState(FormToggle userDefaultEl, AiFeature feature, boolean on) {
		boolean wasDisabled = !userDefaultEl.isEnabled();
		userDefaultEl.setEnabled(!readOnly && on);
		if (!on) {
			userDefaultEl.toggle(false);
		} else if (wasDisabled) {
			userDefaultEl.toggle(aiModule.isUserDefaultOn(feature));
		}
	}

	/** Show only the active model element, and only while the section is enabled. */
	private void setModelVisibility(boolean on, FormItem activeModelEl,
			SingleSelection dropdownEl, TextElement textEl) {
		dropdownEl.setVisible(on && activeModelEl == dropdownEl);
		textEl.setVisible(on && (activeModelEl == textEl || (activeModelEl == dropdownEl && isCustomSelected(dropdownEl))));
	}

	private List<String> getModelsForSpi(String spiId) {
		if (!StringHelper.containsNonWhitespace(spiId) || "-".equals(spiId)) {
			return List.of();
		}
		for (AiSPI spi : aiModule.getAiProviders()) {
			if (spi.getId().equals(spiId)) {
				return spi.getAvailableModels();
			}
		}
		return List.of();
	}

	private List<String> getVoicesForSpi(String spiId) {
		if (!StringHelper.containsNonWhitespace(spiId) || "-".equals(spiId)) {
			return List.of();
		}
		return aiSpeechService.getVoices(spiId);
	}

	// ------ Test methods ------

	private void doTestMcGenerator(UserRequest ureq) {
		String spiId = getSelectedSpiId(mcGeneratorSpiEl);
		String model = extractModelValue(mcGeneratorModelEl);
		if (!StringHelper.containsNonWhitespace(spiId) || !StringHelper.containsNonWhitespace(model)) {
			showError("ai.feature.test.not.configured");
			return;
		}
		ensureTestCtrl(ureq);
		testCtrl.testMcGenerator(spiId, model);
	}

	private void doTestImgDescGenerator(UserRequest ureq) {
		String spiId = getSelectedSpiId(imgDescSpiEl);
		String model = extractModelValue(imgDescModelEl);
		if (!StringHelper.containsNonWhitespace(spiId) || !StringHelper.containsNonWhitespace(model)) {
			showError("ai.feature.test.not.configured");
			return;
		}
		ensureTestCtrl(ureq);
		testCtrl.testImgDescGenerator(spiId, model);
	}

	private void doTestEssayGeneration(UserRequest ureq) {
		String spiId = getSelectedSpiId(essayGenSpiEl);
		String model = extractModelValue(essayGenModelEl);
		if (!StringHelper.containsNonWhitespace(spiId) || !StringHelper.containsNonWhitespace(model)) {
			showError("ai.feature.test.not.configured");
			return;
		}
		ensureTestCtrl(ureq);
		testCtrl.testEssayGeneration(ureq, spiId, model);
	}

	private void doTestEssayGrading(UserRequest ureq) {
		String spiId = getSelectedSpiId(essayGradingSpiEl);
		String model = extractModelValue(essayGradingModelEl);
		if (!StringHelper.containsNonWhitespace(spiId) || !StringHelper.containsNonWhitespace(model)) {
			showError("ai.feature.test.not.configured");
			return;
		}
		ensureTestCtrl(ureq);
		testCtrl.testEssayGrading(ureq, spiId, model);
	}

	private void doTestCommTrainer(UserRequest ureq) {
		String spiId = getSelectedSpiId(commTrainerSpiEl);
		String model = extractModelValue(commTrainerModelEl);
		if (!StringHelper.containsNonWhitespace(spiId) || !StringHelper.containsNonWhitespace(model)) {
			showError("ai.feature.test.not.configured");
			return;
		}
		ensureTestCtrl(ureq);
		testCtrl.testCommTrainer(ureq, spiId, model,
				intValue(commTrainerMaxOutputTokensEl, aiModule.getCommTrainerMaxOutputTokens()),
				intValue(commTrainerTimeoutSecondsEl, aiModule.getCommTrainerTimeoutSeconds()));
	}

	private void doTestSpeechToText(UserRequest ureq) {
		String spiId = getSelectedSpiId(speechToTextSpiEl);
		String model = extractModelValue(speechToTextModelEl);
		if (!StringHelper.containsNonWhitespace(spiId) || !StringHelper.containsNonWhitespace(model)) {
			showError("ai.feature.test.not.configured");
			return;
		}
		ensureTestCtrl(ureq);
		testCtrl.testSpeechToText(ureq, spiId, model);
	}

	private void doTestTextToSpeech(UserRequest ureq) {
		String spiId = getSelectedSpiId(textToSpeechSpiEl);
		String model = extractModelValue(textToSpeechModelEl);
		String voice = extractModelValue(textToSpeechVoiceEl);
		if (!StringHelper.containsNonWhitespace(spiId) || !StringHelper.containsNonWhitespace(model)
				|| !StringHelper.containsNonWhitespace(voice)) {
			showError("ai.feature.test.not.configured");
			return;
		}
		ensureTestCtrl(ureq);
		testCtrl.testTextToSpeech(ureq, spiId, model, voice);
	}

	/**
	 * @return The positive number of the field, the fallback for an empty
	 *         or an invalid value
	 */
	private static int intValue(IntegerElement el, int fallback) {
		String value = el.getValue();
		if (StringHelper.containsNonWhitespace(value)) {
			try {
				int number = Integer.parseInt(value.trim());
				if (number > 0) {
					return number;
				}
			} catch (NumberFormatException e) {
				// the fallback
			}
		}
		return fallback;
	}

	private void ensureTestCtrl(UserRequest ureq) {
		if (testCtrl == null) {
			testCtrl = new AiFeaturesTestController(ureq, getWindowControl());
			listenTo(testCtrl);
		}
	}

	// ------ Validation and Save ------

	@Override
	protected boolean validateFormLogic(UserRequest ureq) {
		boolean allOk = super.validateFormLogic(ureq);

		if (mcEnabledEl.isOn() && hasSpiSelected(mcGeneratorSpiEl) && mcGeneratorModelEl != null) {
			allOk &= validateModelElement(mcGeneratorModelEl);
		}
		if (imgDescEnabledEl.isOn() && hasSpiSelected(imgDescSpiEl) && imgDescModelEl != null) {
			allOk &= validateModelElement(imgDescModelEl);
		}
		if (essayGenEnabledEl.isOn() && hasSpiSelected(essayGenSpiEl) && essayGenModelEl != null) {
			allOk &= validateModelElement(essayGenModelEl);
		}
		if (essayGradingEnabledEl.isOn() && hasSpiSelected(essayGradingSpiEl) && essayGradingModelEl != null) {
			allOk &= validateModelElement(essayGradingModelEl);
		}
		if (commTrainerEnabledEl.isOn() && hasSpiSelected(commTrainerSpiEl) && commTrainerModelEl != null) {
			allOk &= validateModelElement(commTrainerModelEl);
		}
		if (speechToTextEnabledEl.isOn() && hasSpiSelected(speechToTextSpiEl) && speechToTextModelEl != null) {
			allOk &= validateModelElement(speechToTextModelEl);
		}
		if (textToSpeechEnabledEl.isOn() && hasSpiSelected(textToSpeechSpiEl) && textToSpeechModelEl != null
				&& textToSpeechVoiceEl != null) {
			allOk &= validateModelElement(textToSpeechModelEl);
			allOk &= validateModelElement(textToSpeechVoiceEl);
		}
		if (taxMatchEnabledEl.isOn() && hasSpiSelected(taxMatchSpiEl) && taxMatchModelEl != null) {
			allOk &= validateModelElement(taxMatchModelEl);
		}

		if (mcEnabledEl.isOn()) {
			allOk &= validateMaxInputChars(mcMaxInputCharsEl);
		}
		if (essayGenEnabledEl.isOn()) {
			allOk &= validateMaxInputChars(essayGenMaxInputCharsEl);
		}
		if (essayGradingEnabledEl.isOn()) {
			allOk &= validateMaxInputWords(essayGradingMaxInputWordsEl);
		}

		if (mcEnabledEl.isOn()) {
			allOk &= validateMaxOutputTokens(mcMaxOutputTokensEl);
		}
		if (imgDescEnabledEl.isOn()) {
			allOk &= validateMaxOutputTokens(imgDescMaxOutputTokensEl);
		}
		if (essayGenEnabledEl.isOn()) {
			allOk &= validateMaxOutputTokens(essayGenMaxOutputTokensEl);
		}
		if (essayGradingEnabledEl.isOn()) {
			allOk &= validateMaxOutputTokens(essayGradingMaxOutputTokensEl);
		}
		if (commTrainerEnabledEl.isOn()) {
			allOk &= validateMaxOutputTokens(commTrainerMaxOutputTokensEl);
		}

		if (mcEnabledEl.isOn()) {
			allOk &= validateTimeoutSeconds(mcTimeoutSecondsEl);
		}
		if (imgDescEnabledEl.isOn()) {
			allOk &= validateTimeoutSeconds(imgDescTimeoutSecondsEl);
		}
		if (essayGenEnabledEl.isOn()) {
			allOk &= validateTimeoutSeconds(essayGenTimeoutSecondsEl);
		}
		if (essayGradingEnabledEl.isOn()) {
			allOk &= validateTimeoutSeconds(essayGradingTimeoutSecondsEl);
		}
		if (commTrainerEnabledEl.isOn()) {
			allOk &= validateTimeoutSeconds(commTrainerTimeoutSecondsEl);
		}

		return allOk;
	}

	private boolean validateMaxInputChars(IntegerElement el) {
		el.clearError();
		if (!StringHelper.containsNonWhitespace(el.getValue())) {
			el.setErrorKey("ai.feature.max-input-chars.error.range");
			return false;
		}
		if (el.getIntValue() < 1) {
			el.setErrorKey("ai.feature.max-input-chars.error.range");
			return false;
		}
		if (el.getIntValue() < MIN_MAX_INPUT_CHARS) {
			el.setErrorKey("ai.feature.max-input-chars.error.min", String.valueOf(MIN_MAX_INPUT_CHARS));
			return false;
		}
		return true;
	}

	private boolean validateMaxInputWords(IntegerElement el) {
		el.clearError();
		if (!StringHelper.containsNonWhitespace(el.getValue())) {
			el.setErrorKey("ai.feature.max-input-words.error.range");
			return false;
		}
		if (el.getIntValue() < 1) {
			el.setErrorKey("ai.feature.max-input-words.error.range");
			return false;
		}
		if (el.getIntValue() < MIN_MAX_INPUT_WORDS) {
			el.setErrorKey("ai.feature.max-input-words.error.min", String.valueOf(MIN_MAX_INPUT_WORDS));
			return false;
		}
		return true;
	}

	private boolean validateMaxOutputTokens(IntegerElement el) {
		el.clearError();
		if (!StringHelper.containsNonWhitespace(el.getValue())) {
			el.setErrorKey("ai.feature.max-output-tokens.error.range");
			return false;
		}
		if (el.getIntValue() < 1) {
			el.setErrorKey("ai.feature.max-output-tokens.error.range");
			return false;
		}
		if (el.getIntValue() < MIN_MAX_OUTPUT_TOKENS) {
			el.setErrorKey("ai.feature.max-output-tokens.error.min", String.valueOf(MIN_MAX_OUTPUT_TOKENS));
			return false;
		}
		return true;
	}

	private boolean validateTimeoutSeconds(IntegerElement el) {
		el.clearError();
		if (!StringHelper.containsNonWhitespace(el.getValue())) {
			el.setErrorKey("ai.feature.timeout-seconds.error.range");
			return false;
		}
		if (el.getIntValue() < 1) {
			el.setErrorKey("ai.feature.timeout-seconds.error.range");
			return false;
		}
		if (el.getIntValue() < MIN_TIMEOUT_SECONDS) {
			el.setErrorKey("ai.feature.timeout-seconds.error.min", String.valueOf(MIN_TIMEOUT_SECONDS));
			return false;
		}
		return true;
	}

	private boolean validateModelElement(FormItem modelEl) {
		modelEl.clearError();
		if (modelEl instanceof TextElement textEl) {
			if (!StringHelper.containsNonWhitespace(textEl.getValue())) {
				textEl.setErrorKey("form.legende.mandatory");
				return false;
			}
		} else if (modelEl instanceof SingleSelection singleSel) {
			if (!singleSel.isOneSelected() || "-".equals(singleSel.getSelectedKey())) {
				singleSel.setErrorKey("form.legende.mandatory");
				return false;
			}
			if (isCustomSelected(singleSel)) {
				TextElement textEl = customTextEls.get(singleSel);
				textEl.clearError();
				if (!StringHelper.containsNonWhitespace(textEl.getValue())) {
					textEl.setErrorKey("form.legende.mandatory");
					return false;
				}
			}
		}
		return true;
	}

	@Override
	protected void formOK(UserRequest ureq) {
		if (mcEnabledEl.isOn()) {
			String mcSpiId = getSelectedSpiId(mcGeneratorSpiEl);
			String mcModel = extractModelValue(mcGeneratorModelEl);
			aiModule.setMCQuestionGeneratorEnabled(true);
			aiModule.setMCQuestionGeneratorConfig(mcSpiId, mcModel);
			aiModule.setMCGeneratorMaxInputChars(mcMaxInputCharsEl.getIntValue());
			aiModule.setMCGeneratorMaxOutputTokens(mcMaxOutputTokensEl.getIntValue());
			aiModule.setMCGeneratorTimeoutSeconds(mcTimeoutSecondsEl.getIntValue());
			logAudit("MC question generator configured: provider=" + mcSpiId + ", model=" + mcModel);
		} else {
			aiModule.setMCQuestionGeneratorEnabled(false);
			logAudit("MC question generator disabled");
		}

		if (imgDescEnabledEl.isOn()) {
			String imgDescSpiId = getSelectedSpiId(imgDescSpiEl);
			String imgDescModel = extractModelValue(imgDescModelEl);
			aiModule.setImageDescriptionGeneratorEnabled(true);
			aiModule.setImageDescriptionGeneratorConfig(imgDescSpiId, imgDescModel);
			aiModule.setImgDescMaxOutputTokens(imgDescMaxOutputTokensEl.getIntValue());
			aiModule.setImgDescTimeoutSeconds(imgDescTimeoutSecondsEl.getIntValue());
			logAudit("Image description generator configured: provider=" + imgDescSpiId + ", model=" + imgDescModel);
			saveUserDefault(AiFeature.ImageDescriptionGenerator, imgDescUserDefaultEl,
					"Image description generator user default");
		} else {
			aiModule.setImageDescriptionGeneratorEnabled(false);
			logAudit("Image description generator disabled");
		}

		if (essayGenEnabledEl.isOn()) {
			String essayGenSpiId = getSelectedSpiId(essayGenSpiEl);
			String essayGenModel = extractModelValue(essayGenModelEl);
			aiModule.setEssayGenerationEnabled(true);
			aiModule.setEssayGenerationConfig(essayGenSpiId, essayGenModel);
			aiModule.setEssayGenerationMaxInputChars(essayGenMaxInputCharsEl.getIntValue());
			aiModule.setEssayGenerationMaxOutputTokens(essayGenMaxOutputTokensEl.getIntValue());
			aiModule.setEssayGenerationTimeoutSeconds(essayGenTimeoutSecondsEl.getIntValue());
			logAudit("Essay question generator configured: provider=" + essayGenSpiId + ", model=" + essayGenModel);
		} else {
			aiModule.setEssayGenerationEnabled(false);
			logAudit("Essay question generator disabled");
		}

		if (essayGradingEnabledEl.isOn()) {
			String essayGradingSpiId = getSelectedSpiId(essayGradingSpiEl);
			String essayGradingModel = extractModelValue(essayGradingModelEl);
			aiModule.setEssayGradingEnabled(true);
			aiModule.setEssayGradingConfig(essayGradingSpiId, essayGradingModel);
			aiModule.setEssayGradingMaxInputWords(essayGradingMaxInputWordsEl.getIntValue());
			aiModule.setEssayGradingMaxOutputTokens(essayGradingMaxOutputTokensEl.getIntValue());
			aiModule.setEssayGradingTimeoutSeconds(essayGradingTimeoutSecondsEl.getIntValue());
			logAudit("Essay grading configured: provider=" + essayGradingSpiId + ", model=" + essayGradingModel);
			saveUserDefault(AiFeature.EssayGrading, essayGradingUserDefaultEl, "Essay grading user default");
		} else {
			aiModule.setEssayGradingEnabled(false);
			logAudit("Essay grading disabled");
		}

		if (commTrainerEnabledEl.isOn()) {
			String commTrainerSpiId = getSelectedSpiId(commTrainerSpiEl);
			String commTrainerModel = extractModelValue(commTrainerModelEl);
			aiModule.setCommTrainerEnabled(true);
			aiModule.setCommTrainerConfig(commTrainerSpiId, commTrainerModel);
			aiModule.setCommTrainerMaxOutputTokens(commTrainerMaxOutputTokensEl.getIntValue());
			aiModule.setCommTrainerTimeoutSeconds(commTrainerTimeoutSecondsEl.getIntValue());
			logAudit("Communication Trainer configured: provider=" + commTrainerSpiId + ", model=" + commTrainerModel);
			saveUserDefault(AiFeature.CommTrainer, commTrainerUserDefaultEl, "Communication Trainer user default");
		} else {
			aiModule.setCommTrainerEnabled(false);
			logAudit("Communication Trainer disabled");
		}

		if (speechToTextEnabledEl.isOn()) {
			String sttSpiId = getSelectedSpiId(speechToTextSpiEl);
			String sttModel = extractModelValue(speechToTextModelEl);
			aiModule.setSpeechToTextEnabled(true);
			aiModule.setSpeechToTextConfig(sttSpiId, sttModel);
			logAudit("Speech to text configured: provider=" + sttSpiId + ", model=" + sttModel);
		} else {
			aiModule.setSpeechToTextEnabled(false);
			logAudit("Speech to text disabled");
		}

		if (textToSpeechEnabledEl.isOn()) {
			String ttsSpiId = getSelectedSpiId(textToSpeechSpiEl);
			String ttsModel = extractModelValue(textToSpeechModelEl);
			String ttsVoice = extractModelValue(textToSpeechVoiceEl);
			aiModule.setTextToSpeechEnabled(true);
			aiModule.setTextToSpeechConfig(ttsSpiId, ttsModel, ttsVoice);
			logAudit("Text to speech configured: provider=" + ttsSpiId + ", model=" + ttsModel + ", voice=" + ttsVoice);
		} else {
			aiModule.setTextToSpeechEnabled(false);
			logAudit("Text to speech disabled");
		}

		if (taxonomyMatchingModule != null) {
			if (taxMatchEnabledEl.isOn()) {
				String taxSpiId = getSelectedSpiId(taxMatchSpiEl);
				String taxModel = extractModelValue(taxMatchModelEl);
				boolean modelChanged = !Objects.equals(taxSpiId, taxonomyMatchingModule.getSpiId())
						|| !Objects.equals(taxModel, taxonomyMatchingModule.getModel());
				taxonomyMatchingModule.setEnabled(true);
				taxonomyMatchingModule.setSpiId(taxSpiId);
				taxonomyMatchingModule.setModel(taxModel);
				logAudit("Taxonomy matching configured: provider=" + taxSpiId + ", model=" + taxModel);
				if (modelChanged && taxonomyMatchingService != null) {
					taxonomyMatchingService.scheduleFullReindex();
				}
			} else {
				taxonomyMatchingModule.setEnabled(false);
				logAudit("Taxonomy matching disabled");
			}
		}

		fireEvent(ureq, Event.DONE_EVENT);
	}

	// ------ Helpers ------

	/** Writes the system default only when it changed, and audits that change. */
	private void saveUserDefault(AiFeature feature, FormToggle userDefaultEl, String auditLabel) {
		boolean on = userDefaultEl.isOn();
		if (on != aiModule.isUserDefaultOn(feature)) {
			aiModule.setUserDefaultOn(feature, on);
			logAudit(auditLabel + " set to " + (on ? "on" : "off"));
		}
	}

	private String getSelectedKey(SingleSelection el) {
		return el.isOneSelected() ? el.getSelectedKey() : null;
	}

	private boolean hasSpiSelected(SingleSelection el) {
		return el.isEnabled() && el.isOneSelected() && !"-".equals(el.getSelectedKey());
	}

	private String getSelectedSpiId(SingleSelection el) {
		if (hasSpiSelected(el)) {
			return el.getSelectedKey();
		}
		return null;
	}

	private String extractModelValue(FormItem modelEl) {
		if (modelEl instanceof TextElement textEl && textEl.isEnabled()) {
			String val = textEl.getValue();
			if (StringHelper.containsNonWhitespace(val)) {
				return val.trim();
			}
		} else if (modelEl instanceof SingleSelection singleSel && singleSel.isEnabled()
				&& singleSel.isOneSelected()) {
			String key = singleSel.getSelectedKey();
			if (isCustomSelected(singleSel)) {
				String val = customTextEls.get(singleSel).getValue();
				return StringHelper.containsNonWhitespace(val) ? val.trim() : null;
			}
			if (!"-".equals(key)) {
				return key;
			}
		}
		return null;
	}

	private boolean hasModelValue(FormItem modelEl) {
		return StringHelper.containsNonWhitespace(extractModelValue(modelEl));
	}

	private SingleSelection buildEmbeddingSpiDropdown(String elName, String currentSpiId, FormItemContainer container) {
		List<AiSPI> spis = aiModule.getEnabledProviders().stream()
				.filter(spi -> spi instanceof AiEmbeddingSPI es && es.isEmbeddingEnabled())
				.toList();
		String[] keys;
		String[] values;
		if (spis.isEmpty()) {
			keys = new String[] { "-" };
			values = new String[] { translate("ai.feature.spi.none") };
		} else {
			keys = new String[spis.size()];
			values = new String[spis.size()];
			for (int i = 0; i < spis.size(); i++) {
				keys[i] = spis.get(i).getId();
				values[i] = spis.get(i).getName();
			}
		}
		SingleSelection spiEl = uifactory.addDropdownSingleselect(elName, "ai.feature.spi",
				container, keys, values, null);
		spiEl.setEnabled(!spis.isEmpty());
		spiEl.addActionListener(FormEvent.ONCHANGE);
		if (StringHelper.containsNonWhitespace(currentSpiId)) {
			for (String key : keys) {
				if (key.equals(currentSpiId)) {
					spiEl.select(key, true);
					break;
				}
			}
		}
		if (!spis.isEmpty() && !spiEl.isOneSelected()) {
			spiEl.select(keys[0], true);
		}
		return spiEl;
	}

	private List<String> getEmbeddingModelsForSpi(String spiId) {
		if (!StringHelper.containsNonWhitespace(spiId) || "-".equals(spiId)) {
			return List.of();
		}
		for (AiSPI spi : aiModule.getAiProviders()) {
			if (spi.getId().equals(spiId) && spi instanceof AiEmbeddingSPI embSpi) {
				return embSpi.getAvailableEmbeddingModels();
			}
		}
		return List.of();
	}
}
