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
 * frentix GmbH, https://www.frentix.com
 * <p>
 */
package org.olat.modules.commtrainer.ui;

import java.util.Date;
import java.util.List;

import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.Component;
import org.olat.core.gui.components.chart.RadarChartComponent;
import org.olat.core.gui.components.chart.RadarChartComponent.Format;
import org.olat.core.gui.components.velocity.VelocityContainer;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.controller.BasicController;
import org.olat.core.id.Identity;
import org.olat.core.util.Formatter;
import org.olat.modules.commtrainer.ui.CommTrainerChatView.CriteriaChart;
import org.olat.repository.RepositoryEntry;
import org.olat.user.UserPropertiesInfoController;
import org.olat.user.UserInfoProfileConfig;

/**
 * The print view of an ended conversation, the source of its PDF: the same
 * view model ({@link CommTrainerChatView}) and the same template
 * parts as the end view of the run controller, all open, without buttons.
 * The header as the print view of a form participation has it
 * (<code>FormParticipationPrintController</code>): on the left the context,
 * the info card of the course with the course element, the scenario and the
 * date of the conversation ({@link CommTrainerInfoCardController}),
 * on the right the user information of the person
 * (<code>UserPropertiesInfoController</code>) without its actions.
 * <p>
 * The radar chart is drawn by its script, as in the run view: the PDF
 * service renders the page in a browser engine.
 *
 * Initial date: 2026-12-01<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerPrintController extends BasicController {

	/**
	 * @param owner The person of the conversation
	 * @param view The view model of the ended conversation
	 * @param mediumKey The i18n key of the channel, as the run view shows it
	 * @param subIdent The ident of the course element
	 * @param elementTitle The long title of the course element
	 * @param courseEntry The course
	 * @param start The start of the conversation, <code>null</code> if not known
	 * @param score The score of the conversation, <code>null</code> without the score on
	 * @param chartColor The colour of the series of the chart, <code>null</code>
	 *        for the default colours
	 * @param printDialog true to open the print dialog of the browser
	 * @param showConversation false to print the evaluation without the
	 *        conversation: a coach with the access of the run to the
	 *        evaluation only, the view has no turns then
	 * @param reason The note of a stored run without evaluation instead of
	 *        the evaluation, <code>null</code> for the evaluation of the view
	 */
	public CommTrainerPrintController(UserRequest ureq, WindowControl wControl, Identity owner,
			CommTrainerChatView view, String mediumKey, String subIdent, String elementTitle, RepositoryEntry courseEntry,
			Date start, CommTrainerScoreView score, String chartColor, boolean printDialog,
			boolean showConversation, String reason) {
		super(ureq, wControl);

		VelocityContainer mainVC = createVelocityContainer("comm_trainer_print");
		mainVC.contextPut("view", view);
		mainVC.contextPut("showConversation", Boolean.valueOf(showConversation));
		mainVC.contextPut("reason", reason);
		mainVC.contextPut("score", score);
		mainVC.contextPut("mediumKey", mediumKey);
		mainVC.contextPut("briefingKey", "print");
		mainVC.contextPut("print", Boolean.TRUE);
		mainVC.contextPut("printDialog", Boolean.valueOf(printDialog));
		mainVC.contextPut("printTitle", elementTitle);

		// left the context: course, course element, scenario and date
		String date = start == null ? "" : Formatter.getInstance(getLocale()).formatDateAndTime(start);
		var entryCtrl = new CommTrainerInfoCardController(ureq, wControl, courseEntry, subIdent, elementTitle,
				view.getTitle(), date);
		listenTo(entryCtrl);
		mainVC.put("repo", entryCtrl.getInitialComponent());

		// right the person, without the actions of the card: a print has nothing to click
		var userCtrl = new UserPropertiesInfoController(ureq, wControl, owner, printProfileConfig());
		listenTo(userCtrl);
		mainVC.put("user", userCtrl.getInitialComponent());

		List<CriteriaChart> charts = view.getCriteriaCharts();
		for (int i = 0; i < charts.size(); i++) {
			CriteriaChart chart = charts.get(i);
			RadarChartComponent chartCmp = new RadarChartComponent("criteriaChart_" + i);
			chartCmp.setLevels(chart.getLevels());
			chartCmp.setMaxValue(chart.getMaxValue());
			chartCmp.setFormat(chart.isPercent() ? Format.percent : Format.integer);
			chartCmp.setShowLegend(false);
			chartCmp.setAxis(CommTrainerRunController.chartAxes(chart));
			chartCmp.setSeries(List.of(CommTrainerRunController.chartSeries(chart,
					translate("evaluation.chart.series.facilitator"), chartColor)));
			mainVC.put(chartCmp.getComponentName(), chartCmp);
		}
		putInitialPanel(mainVC);
	}

	/**
	 * The card of the person without the actions that it can switch off:
	 * chat, coaching tool and user management. The card always creates
	 * "Visiting card" and "E-mail" (<code>UserInfoProfileController</code>):
	 * the print template hides the commands of the card.
	 */
	static UserInfoProfileConfig printProfileConfig() {
		UserInfoProfileConfig config = new UserInfoProfileConfig();
		config.setChatEnabled(false);
		config.setCoachingLinkEnabled(false);
		config.setUserManagementLinkEnabled(false);
		return config;
	}

	@Override
	protected void event(UserRequest ureq, Component source, Event event) {
		// a view without actions
	}
}
