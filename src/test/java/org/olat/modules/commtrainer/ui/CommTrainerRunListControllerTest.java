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

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;

import org.junit.Test;
import org.olat.core.gui.render.StringOutput;
import org.olat.modules.commtrainer.ui.CommTrainerRunListController.RunPassedCellRenderer;
import org.olat.test.OlatTestCase;

/**
 * The column "Passed" of the run tables: a run without points has no
 * result, the cell stays empty instead of "Undefined".
 *
 * Initial date: 2026-12-15<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class CommTrainerRunListControllerTest extends OlatTestCase {

	@Test
	public void passedCell_emptyWithoutResult() {
		RunPassedCellRenderer renderer = new RunPassedCellRenderer(Locale.GERMAN);

		assertThat(render(renderer, null)).isEmpty();
		assertThat(render(renderer, Boolean.TRUE)).isNotEmpty().isEqualTo(render(renderer, Boolean.TRUE));
		assertThat(render(renderer, Boolean.FALSE)).isNotEmpty().isNotEqualTo(render(renderer, Boolean.TRUE));
	}

	/**
	 * The export rendering, without a renderer: the text of the cell.
	 */
	private static String render(RunPassedCellRenderer renderer, Boolean passed) {
		StringOutput target = new StringOutput();
		renderer.render(null, target, passed, 0, null, null, null);
		return target.toString();
	}
}
