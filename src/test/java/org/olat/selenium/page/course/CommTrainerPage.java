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
package org.olat.selenium.page.course;

import java.util.List;
import java.util.Locale;

import org.junit.Assert;
import org.olat.modules.commtrainer.model.CommTrainerCoachAccess;
import org.olat.selenium.page.core.AdministrationPage;
import org.olat.selenium.page.graphene.OOGraphene;
import org.openqa.selenium.By;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.support.ui.Select;

/**
 * Page object of the course element "Communication Trainer": the AI
 * feature in the administration, the tabs of the course element in the
 * course editor (Scenario with the wizard "Create scenario", Evaluation,
 * Grading, AI prompts), the view of a participant (start page,
 * conversation, end page, list of the stored conversations, dialog of a
 * stored conversation) and the view of a coach (Overview, Participants,
 * Preview).
 * <p>
 * The AI feature is off by default and the course editor offers the
 * element only when the feature is on and has a provider and a model. The
 * test configuration adds a generic OpenAI-compatible provider with a base
 * URL where no server listens and a fixed model list. With this provider a
 * conversation never gets a reply: the methods of the conversation and of
 * the end page need a provider that answers. The forms of the AI
 * administration have no <code>o_sel_</code> classes, the selectors use the
 * stable form item names and the order of the forms instead.
 * <p>
 * Some elements of the conversation and of the tab "Grading" have no
 * <code>o_sel_</code> class yet: their selectors use the structure of the
 * template, see the comments of the methods.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerPage {

	/** The base URL of the dummy provider: nothing listens on the discard port */
	public static final String DUMMY_PROVIDER_BASE_URL = "http://127.0.0.1:9/v1/";

	/** The longest wait for a reply or an evaluation of the AI, in seconds */
	private static final int AI_TIMEOUT_SECONDS = 120;

	private static final String GENERIC_PROVIDER_FORM = "(//fieldset[.//textarea][.//input[@type='password']])[last()]";
	private static final String TRAINER_SPI_SELECT = "commTrainer.spi_SELBOX";
	private static final String TRAINER_MODEL_SELECT = "commTrainer.model_SELBOX";
	// the title of the feature section is "Communication Trainer" in all languages
	private static final String TRAINER_TOGGLE = "//div[contains(@class,'form-group')][.//h4[normalize-space(text())='Communication Trainer']]"
			+ "/following-sibling::div[contains(@class,'form-group')][1]//button[@role='switch']";

	private static final String WIZARD = "div.modal-dialog.o_sel_commtrainer_create_wizard";

	// the tab "Grading": the form with the switch "Score granted"
	private static final String GRADING_FORM = "//form[.//button[contains(@class,'o_sel_commtrainer_score')]]";
	private static final String GRADING_SCORE_FIELDSET = GRADING_FORM + "//fieldset[.//button[contains(@class,'o_sel_commtrainer_score')]]";
	private static final String GRADING_ATTEMPTS_FIELDSET = GRADING_FORM + "//fieldset[.//button[contains(@class,'btn-primary')]]";

	// the conversation of the run view
	private static final String RUN = "//div[contains(concat(' ',normalize-space(@class),' '),' o_comm_trainer ')][not(contains(@class,'o_comm_trainer_stored_run'))]";
	private static final String FOOTER = RUN + "//div[contains(@class,'o_comm_trainer_footer')]";
	private static final String MESSAGES = RUN + "//div[contains(@class,'o_comm_trainer_transcript')]//div[contains(@class,'o_comm_trainer_messages')]";
	private static final String END_EVALUATION = RUN + "//div[contains(@class,'o_comm_trainer_evaluation')]";

	// the list of the stored conversations
	private static final String RUNS_ROWS = "//div[contains(@class,'o_table_flexi')][contains(@class,'o_sel_commtrainer_runs')]//table/tbody/tr";

	// the dialog of a stored conversation
	private static final String STORED_RUN_DIALOG = "//dialog[.//div[contains(@class,'o_comm_trainer_stored_run')]]";
	private static final String STORED_RUN = STORED_RUN_DIALOG + "//div[contains(@class,'o_comm_trainer_stored_run')]";

	private final WebDriver browser;

	public CommTrainerPage(WebDriver browser) {
		this.browser = browser;
	}

	// ---- Administration ----

	/**
	 * Opens the AI module in the administration ("External tools" &gt; "AI
	 * module"). The segment "AI providers" is open.
	 *
	 * @param administration The administration
	 * @return Itself
	 */
	public CommTrainerPage openAiAdministration(AdministrationPage administration) {
		administration.selectExternalTools();
		By aiBy = By.cssSelector(".o_sel_ai span.o_tree_level_label_leaf>a");
		OOGraphene.waitElement(aiBy, browser).click();
		OOGraphene.waitBusyAndScrollTop(browser);
		By providersSelectedBy = By.xpath("//div[contains(@class,'o_segments')]/a[contains(@onclick,'segment.providers')][contains(@class,'btn-primary')]");
		OOGraphene.waitElement(providersSelectedBy, browser);
		return this;
	}

	/**
	 * Adds a generic OpenAI-compatible provider with the dummy base URL, no
	 * key and one model. The new provider is enabled.
	 *
	 * @param providerName The name of the provider, unique
	 * @param model The model of the fixed model list
	 * @return Itself
	 */
	public CommTrainerPage addDummyProvider(String providerName, String model) {
		// the generic provider is the last entry of the menu "Add AI provider"
		By addMenuBy = By.cssSelector("div.o_button_group_right button.dropdown-toggle");
		OOGraphene.waitElement(addMenuBy, browser).click();
		By addGenericBy = By.xpath("//div[contains(@class,'o_button_group_right')]//ul[contains(@class,'dropdown-menu')]/li[last()]/a");
		OOGraphene.waitElement(addGenericBy, browser).click();
		OOGraphene.waitBusy(browser);

		// the form of the new provider is the last generic form, its name field is empty
		By newNameBy = By.xpath(GENERIC_PROVIDER_FORM + "//input[@type='text'][not(@value) or @value='']");
		OOGraphene.waitElement(newNameBy, browser);
		By nameBy = By.xpath("(" + GENERIC_PROVIDER_FORM + "//input[@type='text'])[1]");
		browser.findElement(nameBy).sendKeys(providerName);
		By baseUrlBy = By.xpath("(" + GENERIC_PROVIDER_FORM + "//input[@type='text'])[2]");
		browser.findElement(baseUrlBy).sendKeys(DUMMY_PROVIDER_BASE_URL);
		By modelsBy = By.xpath(GENERIC_PROVIDER_FORM + "//textarea");
		browser.findElement(modelsBy).sendKeys(model);

		By saveBy = By.xpath(GENERIC_PROVIDER_FORM + "//button[contains(@class,'btn-primary')]");
		OOGraphene.click(saveBy, browser);
		OOGraphene.waitBusy(browser);
		// the form shows no confirmation: enableFeature() selects the provider
		// by its name and fails if it was not saved
		return this;
	}

	/**
	 * Switches the AI feature "Communication Trainer" on with the provider
	 * and the model, and saves the form "AI features".
	 *
	 * @param providerName The name of the provider as the dropdown shows it
	 * @param model The model
	 * @return Itself
	 */
	public CommTrainerPage enableFeature(String providerName, String model) {
		openFeatures();

		By toggleOffBy = By.xpath(TRAINER_TOGGLE + "[@aria-checked='false']");
		if (!browser.findElements(toggleOffBy).isEmpty()) {
			OOGraphene.click(toggleOffBy, browser);
			OOGraphene.waitBusy(browser);
			OOGraphene.waitElement(By.xpath(TRAINER_TOGGLE + "[@aria-checked='true']"), browser);
		}

		By spiBy = By.name(TRAINER_SPI_SELECT);
		WebElement spiEl = OOGraphene.waitElement(spiBy, browser);
		new Select(spiEl).selectByVisibleText(providerName);
		OOGraphene.waitBusy(browser);

		By modelOptionBy = By.cssSelector("select[name='" + TRAINER_MODEL_SELECT + "']>option[value='" + model + "']");
		OOGraphene.waitElement(modelOptionBy, browser);
		WebElement modelEl = browser.findElement(By.name(TRAINER_MODEL_SELECT));
		new Select(modelEl).selectByValue(model);

		By saveBy = By.xpath("//fieldset[.//select[@name='" + TRAINER_SPI_SELECT + "']]//button[contains(@class,'btn-primary')]");
		OOGraphene.click(saveBy, browser);
		OOGraphene.waitBusy(browser);
		return assertFeatureEnabled(providerName, model);
	}

	/**
	 * Opens the segment "AI providers" and then "AI features" again: the
	 * segment builds a new form from the saved configuration, thus the check
	 * proves that the form saved it.
	 *
	 * @param providerName The name of the provider
	 * @param model The model
	 * @return Itself
	 */
	public CommTrainerPage assertFeatureEnabled(String providerName, String model) {
		openProviders();
		openFeatures();
		OOGraphene.waitElement(By.xpath(TRAINER_TOGGLE + "[@aria-checked='true']"), browser);
		By providerBy = By.xpath("//select[@name='" + TRAINER_SPI_SELECT + "']/option[@selected][text()='" + providerName + "']");
		OOGraphene.waitElement(providerBy, browser);
		By modelBy = By.cssSelector("select[name='" + TRAINER_MODEL_SELECT + "']>option[value='" + model + "'][selected]");
		OOGraphene.waitElement(modelBy, browser);
		return this;
	}

	private void openProviders() {
		OOGraphene.scrollTop(browser);
		By providersSegmentBy = By.xpath("//div[contains(@class,'o_segments')]/a[contains(@onclick,'segment.providers')]");
		OOGraphene.waitElement(providersSegmentBy, browser).click();
		OOGraphene.waitBusy(browser);
		By providersSelectedBy = By.xpath("//div[contains(@class,'o_segments')]/a[contains(@onclick,'segment.providers')][contains(@class,'btn-primary')]");
		OOGraphene.waitElement(providersSelectedBy, browser);
		OOGraphene.waitElementAbsence(By.xpath(TRAINER_TOGGLE), 5, browser);
	}

	private void openFeatures() {
		OOGraphene.scrollTop(browser);
		By featuresSegmentBy = By.xpath("//div[contains(@class,'o_segments')]/a[contains(@onclick,'segment.features')]");
		OOGraphene.waitElement(featuresSegmentBy, browser).click();
		OOGraphene.waitBusy(browser);
		By featuresSelectedBy = By.xpath("//div[contains(@class,'o_segments')]/a[contains(@onclick,'segment.features')][contains(@class,'btn-primary')]");
		OOGraphene.waitElement(featuresSelectedBy, browser);
		OOGraphene.waitElement(By.xpath(TRAINER_TOGGLE), browser);
	}

	// ---- Course editor: tab "Scenario" ----

	/**
	 * Opens the tab "Scenario" of the course element in the course editor:
	 * the empty state with "Create scenario", or the form of the stored
	 * scenario with "New scenario".
	 *
	 * @return Itself
	 */
	public CommTrainerPage selectConfiguration() {
		By configurationBy = By.cssSelector("ul.o_node_config li.o_sel_commtrainer_configuration>a");
		OOGraphene.waitElement(configurationBy, browser).click();
		OOGraphene.waitBusy(browser);
		By scenarioTabBy = By.cssSelector("i.o_sel_commtrainer_scenario_create, a.o_sel_commtrainer_scenario_new");
		OOGraphene.waitElement(scenarioTabBy, browser);
		return this;
	}

	/**
	 * Creates the scenario of the course element from an example of the
	 * release with the wizard "Create scenario", started from the empty state
	 * of the tab "Scenario": step "Start" with the way "Example", step
	 * "Example", step "Form" with the form of the communication model (an
	 * existing one if the wizard preselects it, else a new one) and the step
	 * "Review" with "Finish". The wizard stores the scenario; the tab shows
	 * its form.
	 *
	 * @param exampleFileName The file name of the example, for example
	 *        <code>example-five-sentence-argumentation-de.md</code>
	 * @return Itself
	 */
	public CommTrainerPage createScenarioFromExample(String exampleFileName) {
		By createBy = By.xpath("//div[contains(@class,'o_empty_state')]//a[.//i[contains(@class,'o_sel_commtrainer_scenario_create')]]");
		OOGraphene.waitElement(createBy, browser).click();
		OOGraphene.waitModalDialog(browser);
		OOGraphene.waitElement(By.cssSelector(WIZARD), browser);

		// step "Start": the way, the choice reloads the steps of the wizard
		By exampleWayBy = By.cssSelector(WIZARD + " div.o_radio_cards.o_sel_commtrainer_create_way input[name='way'][value='EXAMPLE']");
		OOGraphene.waitElement(exampleWayBy, browser);
		OOGraphene.click(exampleWayBy, browser);
		OOGraphene.waitBusy(browser);
		OOGraphene.nextStep(browser);

		// step "Example"
		By exampleBy = By.cssSelector(WIZARD + " div.o_radio_cards.o_sel_commtrainer_create_example input[name='example'][value='" + exampleFileName + "']");
		OOGraphene.waitElement(exampleBy, browser);
		OOGraphene.click(exampleBy, browser);
		OOGraphene.nextStep(browser);

		// step "Form": the form of the communication model, found or created
		By formBy = By.cssSelector(WIZARD + " div.o_radio_cards.o_sel_commtrainer_create_form input[name='form']");
		OOGraphene.waitElement(formBy, browser);
		By formCheckedBy = By.cssSelector(WIZARD + " div.o_radio_cards.o_sel_commtrainer_create_form input[name='form'][checked]");
		if (browser.findElements(formCheckedBy).isEmpty()) {
			By createFormBy = By.cssSelector(WIZARD + " div.o_radio_cards.o_sel_commtrainer_create_form input[name='form'][value='create']");
			OOGraphene.click(createFormBy, browser);
		}
		OOGraphene.nextStep(browser);

		// step "Review"
		By reviewBy = By.cssSelector(WIZARD + " fieldset.o_sel_commtrainer_create_review");
		OOGraphene.waitElement(reviewBy, browser);
		OOGraphene.finishStep(browser, false);

		By newScenarioBy = By.cssSelector("a.o_sel_commtrainer_scenario_new");
		OOGraphene.waitElement(newScenarioBy, browser);
		return this;
	}

	/**
	 * Clicks "Save" of the form of the scenario. The save generates the
	 * instructions without the AI: the method waits for the blue message
	 * "instructions generated" and closes it.
	 *
	 * @return Itself
	 */
	public CommTrainerPage saveScenario() {
		By saveBy = By.xpath("//form[.//a[contains(@class,'o_sel_commtrainer_scenario_new')]]//button[contains(@class,'btn-primary')]");
		OOGraphene.click(saveBy, browser);
		OOGraphene.waitBusy(browser);
		By generatedBy = By.cssSelector("div.o_alert_info div.o_sel_info_message");
		OOGraphene.waitElement(generatedBy, browser);
		OOGraphene.closeBlueMessageWindow(browser);
		return this;
	}

	// ---- Course editor: tab "Evaluation" ----

	/**
	 * Opens the tab "Evaluation" of the course element.
	 *
	 * @return Itself
	 */
	public CommTrainerPage selectEvaluation() {
		By evaluationBy = By.cssSelector("ul.o_node_config li.o_sel_commtrainer_evaluation>a");
		OOGraphene.waitElement(evaluationBy, browser).click();
		OOGraphene.waitBusy(browser);
		By configBy = By.cssSelector("fieldset.o_sel_commtrainer_evaluation_config");
		OOGraphene.waitElement(configBy, browser);
		return this;
	}

	/**
	 * Opens the tab "Evaluation" of the course element and creates the form
	 * of the evaluation from the criteria of the scenario. The button is
	 * there only without a form and with criteria in the scenario.
	 *
	 * @return Itself
	 */
	public CommTrainerPage createRubricFormFromCriteria() {
		selectEvaluation();
		By createBy = By.cssSelector("fieldset.o_sel_commtrainer_evaluation_config a.o_sel_commtrainer_rubric_create");
		OOGraphene.waitElement(createBy, browser).click();
		OOGraphene.waitBusy(browser);
		By updateBy = By.cssSelector("fieldset.o_sel_commtrainer_evaluation_config a.o_sel_commtrainer_rubric_update");
		OOGraphene.waitElement(updateBy, browser);
		return this;
	}

	// ---- Course editor: tab "Grading" ----

	/**
	 * Opens the tab "Grading" of the course element.
	 *
	 * @return Itself
	 */
	public CommTrainerPage selectGrading() {
		By gradingBy = By.cssSelector("ul.o_node_config li.o_sel_commtrainer_score>a");
		OOGraphene.waitElement(gradingBy, browser).click();
		OOGraphene.waitBusy(browser);
		By scoreBy = By.cssSelector("button.o_sel_commtrainer_score");
		OOGraphene.waitElement(scoreBy, browser);
		return this;
	}

	/**
	 * Switches "Score granted" on or off. With the score on, the coach
	 * access "Private" is not possible.
	 *
	 * @param on true to switch the score on
	 * @return Itself
	 */
	public CommTrainerPage setScore(boolean on) {
		if (OOGraphene.toggle("button.o_sel_commtrainer_score", on, false, browser)) {
			OOGraphene.waitBusy(browser);
			String state = on ? "true" : "false";
			OOGraphene.waitElement(By.cssSelector("button.o_sel_commtrainer_score[aria-checked='" + state + "']"), browser);
		}
		return this;
	}

	/**
	 * Switches "Passed" on, with the score on, and fills the cut value.
	 * The switch "Passed" is the second switch of the section "Score", the
	 * cut value its last text field: both have no <code>o_sel_</code> class.
	 *
	 * @param cutValue The cut value
	 * @return Itself
	 */
	public CommTrainerPage setCutValue(String cutValue) {
		String passedToggle = GRADING_SCORE_FIELDSET + "//button[@role='switch'][not(contains(@class,'o_sel_commtrainer_score'))]";
		toggleByXpath(passedToggle, true);
		By cutBy = By.xpath("(" + GRADING_SCORE_FIELDSET + "//input[@type='text'])[last()]");
		OOGraphene.waitElement(cutBy, browser);
		OOGraphene.clearAndSendKeys(cutBy, cutValue, browser);
		return this;
	}

	/**
	 * Selects what the coaches see of the conversations, a card of the
	 * section "Access of coaches".
	 *
	 * @param access The access
	 * @return Itself
	 */
	public CommTrainerPage setCoachAccess(CommTrainerCoachAccess access) {
		By accessBy = By.cssSelector("div.o_radio_cards.o_sel_commtrainer_coach_access input[name='coach.access'][value='" + access.name() + "']");
		OOGraphene.waitElement(accessBy, browser);
		OOGraphene.click(accessBy, browser);
		return this;
	}

	/**
	 * Limits the number of conversations: switches the limit on and fills
	 * the maximum. The switch and the field are the only ones of the last
	 * section of the tab, the one with the button "Save": both have no
	 * <code>o_sel_</code> class.
	 *
	 * @param maxAttempts The maximum of conversations, 0 to switch the limit off
	 * @return Itself
	 */
	public CommTrainerPage setMaxAttempts(int maxAttempts) {
		String attemptsToggle = GRADING_ATTEMPTS_FIELDSET + "//button[@role='switch']";
		toggleByXpath(attemptsToggle, maxAttempts > 0);
		if (maxAttempts > 0) {
			By maxBy = By.xpath(GRADING_ATTEMPTS_FIELDSET + "//input[@type='text']");
			OOGraphene.waitElement(maxBy, browser);
			OOGraphene.clearAndSendKeys(maxBy, Integer.toString(maxAttempts), browser);
		}
		return this;
	}

	/**
	 * Clicks "Save" of the tab "Grading".
	 *
	 * @return Itself
	 */
	public CommTrainerPage saveGrading() {
		By saveBy = By.xpath(GRADING_ATTEMPTS_FIELDSET + "//button[contains(@class,'btn-primary')]");
		OOGraphene.click(saveBy, browser);
		OOGraphene.waitBusy(browser);
		return this;
	}

	private void toggleByXpath(String toggleXpath, boolean on) {
		By toggleBy = By.xpath(toggleXpath + "[@aria-checked='" + (on ? "false" : "true") + "']");
		List<WebElement> toggles = browser.findElements(toggleBy);
		if (toggles.size() == 1) {
			toggles.get(0).click();
			OOGraphene.waitBusy(browser);
			OOGraphene.waitElement(By.xpath(toggleXpath + "[@aria-checked='" + (on ? "true" : "false") + "']"), browser);
		}
	}

	// ---- Course editor: tab "AI prompts" ----

	/**
	 * Opens the tab "AI prompts" of the course element.
	 *
	 * @return Itself
	 */
	public CommTrainerPage selectAiPrompts() {
		By promptsBy = By.cssSelector("ul.o_node_config li.o_sel_commtrainer_prompts>a");
		OOGraphene.waitElement(promptsBy, browser).click();
		OOGraphene.waitBusy(browser);
		By instructionsBy = By.cssSelector("fieldset.o_sel_commtrainer_instructions");
		OOGraphene.waitElement(instructionsBy, browser);
		return this;
	}

	/**
	 * The tab "AI prompts" shows the state "generated" (green box).
	 *
	 * @return Itself
	 */
	public CommTrainerPage assertOnInstructionsGenerated() {
		By stateBy = By.cssSelector("fieldset.o_sel_commtrainer_instructions div.o_success.o_sel_commtrainer_instructions_state");
		OOGraphene.waitElement(stateBy, browser);
		return this;
	}

	// ---- Run view: start page ----

	/**
	 * The generic AI notice above the briefing, with the AI icon. It names
	 * no provider and no model.
	 *
	 * @return Itself
	 */
	public CommTrainerPage assertOnAiNotice() {
		By noticeBy = By.cssSelector("div.o_info.o_sel_commtrainer_ai_notice i.o_icon_ai");
		OOGraphene.waitElement(noticeBy, browser);
		return this;
	}

	/**
	 * The notice on the storage of the conversation and the access of the
	 * coaches: the second paragraph of the AI info box, with a hook of its
	 * access. The preview of a coach has no such notice.
	 *
	 * @param access The access that the notice announces
	 * @return Itself
	 */
	public CommTrainerPage assertOnAccessNotice(CommTrainerCoachAccess access) {
		By noticeBy = By.cssSelector("div.o_comm_trainer div.o_sel_commtrainer_ai_notice p.o_sel_commtrainer_access_notice"
				+ ".o_sel_commtrainer_access_" + access.name().toLowerCase(Locale.ROOT));
		OOGraphene.waitElement(noticeBy, browser);
		return this;
	}

	/**
	 * @param text A text of the briefing, for example a part of the title of
	 *        the scenario
	 * @return Itself
	 */
	public CommTrainerPage assertOnBriefing(String text) {
		By briefingBy = By.xpath("//div[contains(@class,'o_comm_trainer_briefing_panel')]//*[contains(text(),'" + text + "')]");
		OOGraphene.waitElement(briefingBy, browser);
		return this;
	}

	public CommTrainerPage assertOnStartButton() {
		By startBy = By.cssSelector("div.o_comm_trainer a.btn.btn-primary.o_sel_commtrainer_start");
		OOGraphene.waitElement(startBy, browser);
		return this;
	}

	/**
	 * The maximum of conversations is reached: the warning replaces the
	 * button "Start".
	 *
	 * @return Itself
	 */
	public CommTrainerPage assertOnAttemptsExhausted() {
		By exhaustedBy = By.cssSelector("div.o_comm_trainer div.o_warning.o_sel_commtrainer_attempts_exhausted");
		OOGraphene.waitElement(exhaustedBy, browser);
		OOGraphene.waitElementAbsence(By.cssSelector("div.o_comm_trainer a.o_sel_commtrainer_start"), 5, browser);
		return this;
	}

	// ---- Run view: conversation ----

	/**
	 * Clicks "Start", answers the AI consent dialog with "Allow once" if it
	 * appears (no stored choice in the AI settings) and waits for the panel
	 * of the transcript.
	 *
	 * @return Itself
	 */
	public CommTrainerPage startConversation() {
		By startBy = By.cssSelector("div.o_comm_trainer a.btn.btn-primary.o_sel_commtrainer_start");
		OOGraphene.waitElement(startBy, browser);
		OOGraphene.click(startBy, browser);
		OOGraphene.waitBusy(browser);
		// the dialog opens in the response of the click on "Start"
		By allowOnceBy = By.cssSelector("div.modal-dialog a.o_sel_ai_consent_allow_once");
		if (!browser.findElements(allowOnceBy).isEmpty()) {
			OOGraphene.click(allowOnceBy, browser);
			OOGraphene.waitBusy(browser);
			OOGraphene.waitModalDialogDisappears(browser);
		}
		By transcriptBy = By.xpath(RUN + "//div[contains(@class,'o_comm_trainer_transcript')]");
		OOGraphene.waitElement(transcriptBy, browser);
		return this;
	}

	/**
	 * With the speech features and the switch "Audio" on, selects the input
	 * mode "Text" in place of the speech input. Without the input mode
	 * the method does nothing.
	 *
	 * @return Itself
	 */
	public CommTrainerPage selectTextInput() {
		By textModeBy = By.xpath("//div[contains(@class,'o_sel_commtrainer_input_mode')]//label[input[@type='radio'][@value='text']]");
		List<WebElement> textModes = browser.findElements(textModeBy);
		if (!textModes.isEmpty()) {
			textModes.get(0).click();
			OOGraphene.waitBusy(browser);
		}
		By inputBy = By.cssSelector(".o_sel_commtrainer_input textarea");
		OOGraphene.waitElement(inputBy, browser);
		return this;
	}

	/**
	 * Types a turn in the text field of a chat conversation and clicks
	 * "Send", then waits until the transcript shows the turn. The text field
	 * and the button "Send" have no <code>o_sel_</code> class: the field is
	 * the text area of the input, the button the primary button of the
	 * footer.
	 *
	 * @param text The text of the turn, without quotes
	 * @return Itself
	 */
	public CommTrainerPage sendTurn(String text) {
		By inputBy = By.cssSelector(".o_sel_commtrainer_input textarea");
		OOGraphene.waitElement(inputBy, browser).sendKeys(text);
		By sendBy = By.xpath(FOOTER + "//div[contains(@class,'o_button_group')]//button[contains(@class,'btn-primary')]");
		OOGraphene.click(sendBy, browser);
		OOGraphene.waitBusy(browser);
		return assertOnLearnerTurn(text);
	}

	/**
	 * @param text A part of the text of a turn of the participant
	 * @return Itself
	 */
	public CommTrainerPage assertOnLearnerTurn(String text) {
		By turnBy = By.xpath(MESSAGES + "/div[contains(@class,'o_comm_trainer_turn_me')]//div[contains(@class,'o_im_body')][contains(.,'" + text + "')]");
		OOGraphene.waitElement(turnBy, browser);
		return this;
	}

	/**
	 * Waits until the Simulated person replied to the last turn of the
	 * participant: the waiting row with the AI animation is gone and a turn
	 * of the Simulated person follows the last turn of the participant.
	 *
	 * @return Itself
	 */
	public CommTrainerPage waitReply() {
		By waitingBy = By.xpath(RUN + "//div[contains(@class,'o_comm_trainer_transcript')]//div[contains(@class,'o_comm_trainer_waiting')]");
		OOGraphene.waitElementDisappears(waitingBy, AI_TIMEOUT_SECONDS, browser);
		By replyBy = By.xpath(MESSAGES + "/div[contains(@class,'o_comm_trainer_turn_me')][last()]"
				+ "/following-sibling::div[contains(@class,'o_comm_trainer_turn_person')]");
		OOGraphene.waitElement(replyBy, AI_TIMEOUT_SECONDS, browser);
		return this;
	}

	/**
	 * Clicks "End conversation" and waits for the end line of the
	 * transcript. The button has no <code>o_sel_</code> class: it is the
	 * last link button of the footer, after "Send" or "Retry".
	 *
	 * @return Itself
	 */
	public CommTrainerPage endConversation() {
		By endBy = By.xpath("(" + FOOTER + "//div[contains(@class,'o_button_group')]//a[contains(@class,'btn')]"
				+ "[not(contains(@class,'o_comm_trainer_reply'))])[last()]");
		OOGraphene.waitElement(endBy, browser);
		OOGraphene.click(endBy, browser);
		OOGraphene.waitBusy(browser);
		By endLineBy = By.xpath(RUN + "//div[contains(@class,'o_comm_trainer_transcript')]/div[contains(@class,'o_comm_trainer_end')]");
		OOGraphene.waitElement(endLineBy, browser);
		return this;
	}

	// ---- Run view: end page ----

	/**
	 * Waits until the AI evaluated the conversation: the placeholder of the
	 * panel "Evaluation" is gone and the panel shows at least one criterion.
	 *
	 * @return Itself
	 */
	public CommTrainerPage assertOnEvaluation() {
		By placeholderBy = By.xpath(END_EVALUATION + "//div[contains(@class,'o_comm_trainer_ai_placeholder')]");
		OOGraphene.waitElementDisappears(placeholderBy, AI_TIMEOUT_SECONDS, browser);
		By criterionBy = By.xpath(END_EVALUATION + "//div[contains(@class,'o_comm_trainer_criterion')]");
		OOGraphene.waitElement(criterionBy, AI_TIMEOUT_SECONDS, browser);
		return this;
	}

	/**
	 * @param criterionName The name of a criterion of the evaluation
	 * @return Itself
	 */
	public CommTrainerPage assertOnEvaluationCriterion(String criterionName) {
		By criterionBy = By.xpath(END_EVALUATION + "//div[contains(@class,'o_comm_trainer_criterion')]//*[contains(text(),'" + criterionName + "')]");
		OOGraphene.waitElement(criterionBy, browser);
		return this;
	}

	/**
	 * The score block of the evaluation on the end page, only with the score
	 * on.
	 *
	 * @param scoreText A part of the score text, for example "4 of 8"
	 * @return Itself
	 */
	public CommTrainerPage assertOnScore(String scoreText) {
		By scoreBy = By.xpath(END_EVALUATION + "//div[contains(@class,'o_comm_trainer_score')]/p[contains(@class,'o_comm_trainer_score_value')][contains(.,'" + scoreText + "')]");
		OOGraphene.waitElement(scoreBy, browser);
		return this;
	}

	/**
	 * @return The score text of the evaluation on the end page, for example "4 of 8"
	 */
	public String getScore() {
		By scoreBy = By.xpath(END_EVALUATION + "//div[contains(@class,'o_comm_trainer_score')]/p[contains(@class,'o_comm_trainer_score_value')]");
		return OOGraphene.waitElement(scoreBy, browser).getText().trim();
	}

	/**
	 * Passed or failed below the score, only with a cut value.
	 *
	 * @param passed true for passed, false for failed
	 * @return Itself
	 */
	public CommTrainerPage assertOnPassed(boolean passed) {
		By passedBy = By.xpath(END_EVALUATION + "//div[contains(@class,'o_comm_trainer_score')]/div[contains(@class,'o_assessment_mini_status')]"
				+ "[contains(@class,'" + (passed ? "o_passed" : "o_failed") + "')]");
		OOGraphene.waitElement(passedBy, browser);
		return this;
	}

	// ---- Run view: list of the stored conversations ----

	/**
	 * The list of the stored conversations: on the start page of the
	 * participant (only with at least one conversation) and in the detail of
	 * a participant of the coach. The newest conversation is the first row.
	 *
	 * @param numOfRuns The number of rows
	 * @return Itself
	 */
	public CommTrainerPage assertOnRuns(int numOfRuns) {
		By rowsBy = By.xpath(RUNS_ROWS);
		if (numOfRuns > 0) {
			OOGraphene.waitElement(By.xpath(RUNS_ROWS + "[" + numOfRuns + "]"), browser);
		}
		List<WebElement> rows = browser.findElements(rowsBy);
		Assert.assertEquals(numOfRuns, rows.size());
		return this;
	}

	/**
	 * Clicks "Open" of a row and waits for the dialog of the stored
	 * conversation. "Open" is the last column.
	 *
	 * @param row The row, 1 for the newest conversation
	 * @return Itself
	 */
	public CommTrainerPage openRun(int row) {
		By openBy = By.xpath(RUNS_ROWS + "[" + row + "]/td[last()]//a");
		OOGraphene.waitElement(openBy, browser);
		OOGraphene.click(openBy, browser);
		OOGraphene.waitModalDialog(browser);
		OOGraphene.waitElement(By.xpath(STORED_RUN), browser);
		return this;
	}

	/**
	 * "Make available to coaches" of a row, only for the participant: selects
	 * the access in the dialog and confirms it.
	 *
	 * @param row The row, 1 for the newest conversation
	 * @param access The access, wider than the current access of the conversation
	 * @return Itself
	 */
	public CommTrainerPage makeRunAvailable(int row, CommTrainerCoachAccess access) {
		By shareBy = By.xpath(RUNS_ROWS + "[" + row + "]/td//a[.//i[contains(@class,'o_icon_share')]]");
		OOGraphene.waitElement(shareBy, browser);
		OOGraphene.click(shareBy, browser);
		OOGraphene.waitModalDialog(browser);

		By accessBy = By.cssSelector("dialog div.o_radio_cards.o_sel_commtrainer_share_access input[name='share.access'][value='" + access.name() + "']");
		OOGraphene.waitElement(accessBy, browser);
		OOGraphene.click(accessBy, browser);
		By submitBy = By.xpath("//dialog//div[contains(@class,'modal-body')][.//div[contains(@class,'o_sel_commtrainer_share_access')]]//button[contains(@class,'btn-primary')]");
		OOGraphene.click(submitBy, browser);
		OOGraphene.waitModalDialogDisappears(browser);
		OOGraphene.waitAndCloseBlueMessageWindow(browser);
		return this;
	}

	/**
	 * "Delete" of a row, only for the participant and only for a
	 * conversation that is not available to the coaches: confirms the
	 * dialog with "Yes".
	 *
	 * @param row The row, 1 for the newest conversation
	 * @return Itself
	 */
	public CommTrainerPage deleteRun(int row) {
		By deleteBy = By.xpath(RUNS_ROWS + "[" + row + "]/td//a[.//i[contains(@class,'o_icon_delete_item')]]");
		OOGraphene.waitElement(deleteBy, browser);
		OOGraphene.click(deleteBy, browser);
		OOGraphene.waitModalDialog(browser);
		By yesBy = By.xpath("//div[contains(@class,'modal-dialog')]//a[contains(@onclick,'link_0')]");
		browser.findElement(yesBy).click();
		OOGraphene.waitModalDialogDisappears(browser);
		OOGraphene.waitAndCloseBlueMessageWindow(browser);
		return this;
	}

	/**
	 * @param row The row, 1 for the newest conversation
	 * @param available true if the row must offer "Make available to coaches"
	 * @return Itself
	 */
	public CommTrainerPage assertOnMakeAvailable(int row, boolean available) {
		By shareBy = By.xpath(RUNS_ROWS + "[" + row + "]/td//a[.//i[contains(@class,'o_icon_share')]]");
		if (available) {
			OOGraphene.waitElement(shareBy, browser);
		} else {
			OOGraphene.waitElement(By.xpath(RUNS_ROWS + "[" + row + "]"), browser);
			OOGraphene.waitElementAbsence(shareBy, 5, browser);
		}
		return this;
	}

	// ---- Dialog of a stored conversation ----

	/**
	 * The dialog shows the evaluation of the stored conversation with at
	 * least one criterion.
	 *
	 * @return Itself
	 */
	public CommTrainerPage assertOnStoredRunEvaluation() {
		By criterionBy = By.xpath(STORED_RUN + "//div[contains(@class,'o_comm_trainer_evaluation')]//div[contains(@class,'o_comm_trainer_criterion')]");
		OOGraphene.waitElement(criterionBy, browser);
		return this;
	}

	/**
	 * @param scoreText A part of the score text of the stored conversation
	 * @return Itself
	 */
	public CommTrainerPage assertOnStoredRunScore(String scoreText) {
		By scoreBy = By.xpath(STORED_RUN + "//div[contains(@class,'o_comm_trainer_score')]/p[contains(@class,'o_comm_trainer_score_value')][contains(.,'" + scoreText + "')]");
		OOGraphene.waitElement(scoreBy, browser);
		return this;
	}

	/**
	 * The dialog of a coach without the conversation: the participant made
	 * only the evaluation available.
	 *
	 * @return Itself
	 */
	public CommTrainerPage assertOnStoredRunConversationNotShared() {
		By notSharedBy = By.xpath(STORED_RUN + "//div[contains(@class,'o_sel_commtrainer_conversation_not_shared')]");
		OOGraphene.waitElement(notSharedBy, browser);
		OOGraphene.waitElementAbsence(By.xpath(STORED_RUN + "//div[contains(@class,'o_comm_trainer_transcript')]"), 5, browser);
		return this;
	}

	/**
	 * The button "Download PDF", or "Print" without the PDF service.
	 *
	 * @return Itself
	 */
	public CommTrainerPage assertOnStoredRunPrint() {
		By printBy = By.xpath(STORED_RUN + "//a[contains(@class,'o_sel_commtrainer_download')]");
		OOGraphene.waitElement(printBy, browser);
		return this;
	}

	/**
	 * The correction of a coach, with the score on: fills the corrected
	 * rubric points and clicks "Save correction".
	 *
	 * @param points The corrected sum of the rubric points
	 * @return Itself
	 */
	public CommTrainerPage correctStoredRun(String points) {
		By pointsBy = By.xpath(STORED_RUN + "//div[contains(@class,'o_comm_trainer_correction')]//div[contains(@class,'o_sel_commtrainer_correction_points')]//input[@type='text']");
		OOGraphene.waitElement(pointsBy, browser);
		OOGraphene.clearAndSendKeys(pointsBy, points, browser);
		By saveBy = By.xpath(STORED_RUN + "//div[contains(@class,'o_comm_trainer_correction')]//button[contains(@class,'btn-primary')]");
		OOGraphene.click(saveBy, browser);
		OOGraphene.waitBusy(browser);
		OOGraphene.waitAndCloseBlueMessageWindow(browser);
		return this;
	}

	/**
	 * Closes the dialog of the stored conversation with its close icon.
	 *
	 * @return Itself
	 */
	public CommTrainerPage closeStoredRun() {
		By closeBy = By.xpath(STORED_RUN_DIALOG + "//div[contains(@class,'modal-header')]//a[contains(@class,'close')]");
		OOGraphene.click(closeBy, browser);
		OOGraphene.waitModalDialogDisappears(browser);
		return this;
	}

	// ---- View of a coach ----

	/**
	 * Opens the segment "Overview" of the view of a coach.
	 *
	 * @return Itself
	 */
	public CommTrainerPage selectCoachOverview() {
		return selectCoachSegment("o_sel_commtrainer_overview");
	}

	/**
	 * Opens the segment "Participants" of the view of a coach: the list of
	 * the participants of the assessment tool. A participant opens with
	 * {@link AssessmentToolPage#selectUser}; the detail shows the list of the
	 * stored conversations ({@link #assertOnRuns(int)}).
	 *
	 * @return Itself
	 */
	public CommTrainerPage selectCoachParticipants() {
		return selectCoachSegment("o_sel_commtrainer_participants");
	}

	/**
	 * Opens the segment "Preview" of the view of a coach: the view of a
	 * participant with the preview notice, without a stored conversation.
	 *
	 * @return Itself
	 */
	public CommTrainerPage selectCoachPreview() {
		selectCoachSegment("o_sel_commtrainer_preview");
		By noticeBy = By.cssSelector("div.o_comm_trainer div.o_info.o_sel_commtrainer_ai_notice");
		OOGraphene.waitElement(noticeBy, browser);
		return this;
	}

	private CommTrainerPage selectCoachSegment(String segmentCss) {
		By segmentBy = By.cssSelector("div.o_segments a." + segmentCss);
		OOGraphene.waitElement(segmentBy, browser);
		OOGraphene.click(segmentBy, browser);
		OOGraphene.waitBusy(browser);
		By selectedBy = By.cssSelector("div.o_segments a.btn-primary." + segmentCss);
		OOGraphene.waitElement(selectedBy, browser);
		return this;
	}
}
