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
package org.olat.selenium;

import java.io.IOException;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.UUID;

import org.jboss.arquillian.container.test.api.RunAsClient;
import org.jboss.arquillian.junit.Arquillian;
import org.jboss.arquillian.test.api.ArquillianResource;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.olat.selenium.page.LoginPage;
import org.olat.selenium.page.NavigationPage;
import org.olat.selenium.page.course.CommTrainerPage;
import org.olat.selenium.page.course.CourseEditorPageFragment;
import org.olat.selenium.page.course.CoursePageFragment;
import org.olat.selenium.page.course.MembersPage;
import org.olat.selenium.page.repository.UserAccess;
import org.olat.selenium.page.user.UserToolsPage;
import org.olat.test.rest.UserRestClient;
import org.olat.user.restapi.UserVO;
import org.openqa.selenium.WebDriver;

/**
 * Selenium tests of the course element "Communication Trainer". The AI
 * feature is off by default: each test switches it on in the administration
 * with a dummy generic provider (see {@link CommTrainerPage}). The
 * tests never start a conversation, thus never send a turn and never call a
 * model. Guest and read-only access are covered by
 * <code>CommTrainerRunControllerTest</code>.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@RunWith(Arquillian.class)
public class CommTrainerTest extends Deployments {

	/** The example of the communication model "5-Satz-Argumentation" */
	private static final String EXAMPLE_ARGUMENTATION = "example-five-sentence-argumentation-de.md";
	/** A part of the title of the scenario, the scenario file is German only */
	private static final String SCENARIO_ARGUMENTATION_TITLE = "Pilot Fokuszeit";
	private static final String DUMMY_MODEL = "selenium-dummy-model";

	private WebDriver browser = getWebDriver(0);
	@ArquillianResource
	private URL deploymentUrl;

	/**
	 * An administrator switches the AI feature on with a dummy provider. An
	 * author creates a course and adds a Communication Trainer. In the
	 * dialog "Create scenario" the author creates the scenario from the
	 * example of the communication model "5-Satz-Argumentation" with the form
	 * of the model, saves the scenario and publishes the course. The owner
	 * gets the view of a coach: its segment "Preview" shows the briefing of
	 * the scenario, the AI notice and the start button.
	 */
	@Test
	@RunAsClient
	public void ownerAddsElementAndCreatesScenario()
	throws IOException, URISyntaxException, InterruptedException {
		String providerName = "Selenium AI " + UUID.randomUUID();
		enableCommTrainer(providerName);

		UserVO author = new UserRestClient(deploymentUrl).createAuthor();
		LoginPage.load(browser, deploymentUrl)
			.loginAs(author.getLogin(), author.getPassword());

		String courseTitle = "Communication Trainer " + UUID.randomUUID();
		NavigationPage navBar = NavigationPage.load(browser);
		CoursePageFragment course = navBar
			.openAuthoringEnvironment()
			.createCourse(courseTitle)
			.clickToolbarBack();

		String nodeTitle = "Trainer";
		CourseEditorPageFragment courseEditor = course
			.edit()
			.createNode("commtrainer")
			.nodeTitle(nodeTitle);

		CommTrainerPage trainerConfig = new CommTrainerPage(browser);
		trainerConfig
			.selectConfiguration()
			.createScenarioFromExample(EXAMPLE_ARGUMENTATION)
			.saveScenario();

		courseEditor
			.publish()
			.quickPublish(UserAccess.membersOnly);
		course = courseEditor
			.clickToolbarBack();
		course
			.tree()
			.selectWithTitle(nodeTitle);

		// the owner gets the view of a coach, the segment "Preview" shows
		// the view of a participant
		new CommTrainerPage(browser)
			.selectCoachPreview()
			.assertOnAiNotice()
			.assertOnBriefing(SCENARIO_ARGUMENTATION_TITLE)
			.assertOnStartButton();
	}

	/**
	 * An administrator switches the AI feature on with a dummy provider. An
	 * author creates a course with a Communication Trainer and a participant.
	 * The participant opens the course element: before the start of a
	 * conversation the generic AI notice and the start button are visible. The participant does not start.
	 */
	@Test
	@RunAsClient
	public void participantSeesAiNoticeBeforeStart()
	throws IOException, URISyntaxException, InterruptedException {
		String providerName = "Selenium AI " + UUID.randomUUID();
		enableCommTrainer(providerName);

		WebDriver participantBrowser = getWebDriver(1);
		UserVO author = new UserRestClient(deploymentUrl).createAuthor();
		UserVO participant = new UserRestClient(deploymentUrl).createRandomUser("Nicola");
		LoginPage.load(browser, deploymentUrl)
			.loginAs(author.getLogin(), author.getPassword());

		String courseTitle = "Communication Trainer " + UUID.randomUUID();
		NavigationPage navBar = NavigationPage.load(browser);
		CoursePageFragment course = navBar
			.openAuthoringEnvironment()
			.createCourse(courseTitle)
			.clickToolbarBack();

		MembersPage members = course
			.members();
		members
			.addMember()
			.searchMember(participant, true)
			.nextUsers()
			.nextOverview()
			.selectRepositoryEntryRole(false, false, true)
			.nextPermissions()
			.finish();
		members
			.clickToolbarBack();

		String nodeTitle = "Trainer";
		CourseEditorPageFragment courseEditor = course
			.edit()
			.createNode("commtrainer")
			.nodeTitle(nodeTitle);
		new CommTrainerPage(browser)
			.selectConfiguration()
			.createScenarioFromExample(EXAMPLE_ARGUMENTATION);
		courseEditor
			.publish()
			.quickPublish(UserAccess.membersOnly);
		courseEditor
			.clickToolbarBack();

		// the participant opens the course element
		LoginPage.load(participantBrowser, deploymentUrl)
			.loginAs(participant.getLogin(), participant.getPassword());
		NavigationPage participantNavBar = NavigationPage.load(participantBrowser);
		participantNavBar
			.assertOnNavigationPage()
			.openMyCourses()
			.select(courseTitle);
		CoursePageFragment participantCourse = CoursePageFragment.getCourse(participantBrowser);
		participantCourse
			.tree()
			.selectWithTitle(nodeTitle);

		new CommTrainerPage(participantBrowser)
			.assertOnAiNotice()
			.assertOnStartButton();
	}

	/**
	 * An administrator adds a dummy generic provider and switches the AI
	 * feature "Communication Trainer" on with it, then logs out. The browser
	 * shows the login page afterwards.
	 *
	 * @param providerName The unique name of the dummy provider
	 */
	private void enableCommTrainer(String providerName)
	throws IOException, URISyntaxException, InterruptedException {
		UserVO administrator = new UserRestClient(deploymentUrl).getOrCreateAdministrator();
		LoginPage.load(browser, deploymentUrl)
			.loginAs(administrator)
			.resume();

		NavigationPage navBar = NavigationPage.load(browser);
		new CommTrainerPage(browser)
			.openAiAdministration(navBar.openAdministration())
			.addDummyProvider(providerName, DUMMY_MODEL)
			.enableFeature(providerName, DUMMY_MODEL);

		new UserToolsPage(browser)
			.logout();
	}
}
