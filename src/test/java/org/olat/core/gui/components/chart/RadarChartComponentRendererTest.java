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
package org.olat.core.gui.components.chart;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.Test;
import org.olat.core.commons.services.color.ColorService;
import org.olat.core.commons.services.color.Palette;
import org.olat.core.commons.services.color.PaletteTest;

/**
 * The colours of the series of the radar chart: the own colours of the
 * series, else the series colours of the palette of the theme.
 *
 * Initial date: 3 Dec 2026<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class RadarChartComponentRendererTest {

	private static final List<String> PALETTE_COLORS = List.of("#2E6BBF", "#C24A00", "#1E7A3C");

	@Test
	public void allSeriesWithColorKeepTheirColors() {
		List<RadarSeries> series = List.of(new RadarSeries("a", "#111111"), new RadarSeries("b", "#222222"));

		List<String> colors = RadarChartComponentRenderer.colorRange(series, () -> {
			throw new AssertionError("The palette is not read when every series has a colour");
		});

		assertThat(colors).containsExactly("#111111", "#222222");
	}

	@Test
	public void seriesWithoutColorReadThePalette() {
		List<RadarSeries> series = List.of(new RadarSeries("a", "#111111"), new RadarSeries("b"));

		List<String> colors = RadarChartComponentRenderer.colorRange(series, () -> PALETTE_COLORS);

		assertThat(colors).isEqualTo(PALETTE_COLORS);
	}

	@Test
	public void blankColorReadsThePalette() {
		List<RadarSeries> series = List.of(new RadarSeries("a", " "));

		List<String> colors = RadarChartComponentRenderer.colorRange(series, () -> PALETTE_COLORS);

		assertThat(colors).isEqualTo(PALETTE_COLORS);
	}

	@Test
	public void withoutPaletteTheScriptKeepsItsDefault() {
		List<RadarSeries> series = List.of(new RadarSeries("a"));

		assertThat(RadarChartComponentRenderer.colorRange(series, List::of)).isEmpty();
		assertThat(RadarChartComponentRenderer.colorRange(series, () -> null)).isEmpty();
		assertThat(RadarChartComponentRenderer.colorRange(List.of(), List::of)).isEmpty();
	}

	@Test
	public void seriesColorsOfTheLightPalette() {
		Palette palette = PaletteTest.lightPalette();

		List<String> colors = ColorService.seriesColors(palette);

		assertThat(colors).hasSize(ColorService.SERIES_HUES.size());
		assertThat(colors.get(0)).isEqualTo(palette.hex("blue", 500));
		// yellow: the solid fill is step 300
		assertThat(colors.get(ColorService.SERIES_HUES.indexOf("yellow"))).isEqualTo(palette.hex("yellow", 300));
		assertThat(ColorService.seriesColors(null)).isEmpty();
	}
}
