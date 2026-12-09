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
package org.olat.core.commons.services.color;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.Assert;
import org.junit.Test;

/**
 * Checks the general rules of the colour tokens of modules/_tokens.scss in
 * the compiled light theme (OO-9994, OO-10043): every semantic token reads
 * its base colour, every state token reads a palette step, every token
 * resolves to a colour, every var(--o-*) of the compiled themes has a
 * definition, the token defaults read the three colour scales, the neutral
 * scale has its default values, no rule reads a fill token as text colour,
 * and the token pairs keep their contrast. The rules of single modules are
 * not checked here: ThemeColorRatchetTest keeps literal colours out of the
 * modules.
 *
 * Initial date: 8 Nov 2026<br>
 * @author gnaegi, https://www.frentix.com
 */
public class ColorTokensTest {

	private static final List<String> SEMANTIC = List.of("text", "text-muted", "text-disabled", "heading", "bg",
			"bg-subtle", "bg-hover", "bg-hover-subtle", "bg-selected", "bg-raised", "border", "border-subtle", "border-strong", "primary",
			"primary-fg", "primary-hover", "primary-text", "link", "link-hover", "focus", "shadow-color", "backdrop",
			"scrim");
	// The neutral scale of _palette_neutral.scss: step and default colour (hue 260, chroma 0.038)
	private static final Map<Integer, String> NEUTRAL = neutralDefaults();
	private static final List<String> STATES = List.of("neutral", "success", "warning", "critical", "danger",
			"finished", "inactive", "highlight");
	private static final List<String> ROLES = List.of("text", "bg", "fg", "border", "soft-bg", "soft-fg", "soft-border");

	private static final Pattern CUSTOM_PROPERTY = Pattern.compile("--o-([a-z0-9-]+)\\s*:\\s*([^;}]+)");
	private static final Pattern VAR_REFERENCE = Pattern.compile("var\\(--o-([a-z0-9-]+)\\)");
	private static final Pattern ANY_VAR_REFERENCE = Pattern.compile("var\\(--o-([a-z0-9-]+)");
	private static final Pattern PALETTE_REFERENCE = Pattern.compile("var\\(--o-(white|[a-z]+\\d*-\\d+)\\)");
	// A step of the three colour scales: white, the neutral scale, the brand ramp or a chromatic hue of the palette
	private static final Pattern SCALE_REFERENCE = Pattern.compile(
			"var\\(--o-(white|neutral-\\d+|theme\\d+-\\d+|(?:red|orange|yellow|lime|green|teal|cyan|blue|violet|magenta|pink|brown)-\\d+)\\)");
	private static final Pattern HEX = Pattern.compile("#[0-9A-F]{6}");
	private static final Pattern HEX_LITERAL = Pattern.compile("#[0-9A-Fa-f]{3,8}\\b");
	private static final Pattern COLOR = Pattern.compile("#[0-9A-Fa-f]{3,8}|rgba?\\([^)]*\\)|transparent");
	// A translucent token colour: the token mixed with transparent
	private static final Pattern COLOR_MIX = Pattern.compile("color-mix\\(in srgb, var\\(--o-([a-z0-9-]+)\\) [0-9.]+%, transparent\\)");
	// The buttons whose pressed fill is darker by the amount of Bootstrap at most:
	// the text keeps 4.5:1 (o-contrast-shade-amount() in _functions.scss)
	private static final List<String> CONTRAST_SHADE_BUTTONS = List.of("btn-primary-light", "btn-danger-light",
			"table-filter", "table-filter-active");
	// The rating buttons of selectus: fill hover and active (the border is btn-default-border)
	private static final List<String> SELECTUS_RATINGS = List.of("a", "b", "c", "abstain");
	// A custom property of the scales: palette step, neutral step, brand ramp, swatch role or white
	private static final Pattern SCALE_PROPERTY = Pattern.compile("(white|[a-z]+\\d*-\\d+|sw-[a-z-]+|theme\\d+)");
	// The compiled themes that emit the tokens (not email.css)
	private static final List<String> TOKEN_FILES = List.of("light/theme.css", "light/content.css", "light/oo-docs.css",
			"openolat/theme.css", "openolat/content.css");
	// Custom properties that are no colour tokens: a renderer sets them at runtime
	// in an inline style and the rule that reads them has a fallback.
	// onav-cols: the column count of a group of the overview navigation (OverviewNavigationRenderer)
	private static final Set<String> RUNTIME_PROPERTIES = Set.of("onav-cols");

	private final Map<String, String> tokens = loadTokens();

	/**
	 * Each semantic token reads its base colour, and the base colour of the
	 * light theme reads a step of the three scales: the neutral scale, the
	 * brand ramp or white.
	 */
	@Test
	public void semanticTokensReadBaseColors() {
		for (String name : SEMANTIC) {
			Assert.assertEquals(name, "var(--o-base-" + name + ")", tokens.get(name));
			String base = tokens.get("base-" + name);
			Assert.assertNotNull("base-" + name, base);
			Assert.assertTrue("base-" + name + ": " + base, SCALE_REFERENCE.matcher(base).matches());
			Assert.assertTrue("base-" + name + ": " + base, HEX.matcher(resolve("base-" + name)).matches());
		}
	}

	@Test
	public void stateTokensReadPaletteSteps() {
		for (String state : STATES) {
			for (String role : ROLES) {
				String name = "state-" + state + "-" + role;
				String value = tokens.get(name);
				Assert.assertNotNull(name, value);
				Assert.assertTrue(name + ": " + value, PALETTE_REFERENCE.matcher(value).matches());
				Assert.assertTrue(name + ": " + value, HEX.matcher(resolve(name)).matches());
			}
		}
	}

	@Test
	public void stateContrast() {
		for (String state : STATES) {
			String prefix = "state-" + state + "-";
			assertContrast(prefix + "fg", prefix + "bg", 4.5);
			assertContrast(prefix + "soft-fg", prefix + "soft-bg", 4.5);
			assertContrast(prefix + "text", "white", 4.5);
			assertContrast(prefix + "text", prefix + "soft-bg", 4.5);
			// the border of the fill has no contrast rule: one step darker than the fill
		}
	}

	@Test
	public void semanticContrast() {
		assertContrast("text", "bg", 4.5);
		assertContrast("text-muted", "bg", 4.5);
		assertContrast("text", "bg-hover", 4.5);
		assertContrast("text", "bg-selected", 4.5);
		assertContrast("text", "bg-raised", 4.5);
		assertContrast("heading", "bg", 4.5);
		assertContrast("link", "bg", 4.5);
		assertContrast("link-hover", "bg", 4.5);
		assertContrast("primary-text", "bg", 4.5);
		assertContrast("primary-fg", "primary", 4.5);
		assertContrast("focus", "bg", 3.0);
		assertContrast("focus", "bg-subtle", 3.0);
	}

	/**
	 * The pairs of the element tokens (base, framework and component layers)
	 * of the light theme. The navbar text and the navbar tools pass
	 * (adjusted to 4.5:1 on the navbar). The hover, pressed and off states have the
	 * contrast of the normal state. The focus ring of the navbar
	 * passes on the navbar. No pair of the light theme fails.
	 */
	@Test
	public void elementContrast() {
		assertContrast("btn-primary-fg", "btn-primary-bg", 4.5);
		assertContrast("btn-default-fg", "btn-default-bg", 4.5);
		assertContrast("btn-dirty-fg", "btn-dirty-bg", 4.5);
		assertContrast("btn-danger-fg", "btn-danger-bg", 4.5);
		assertContrast("btn-dirty-fg", "btn-dirty-bg-hover", 4.5);
		assertContrast("coursesite-book-fg", "coursesite-book-bg-hover", 4.5);
		assertContrast("tag-selection-remove-selected-fg", "tag-selection-remove-selected-bg", 4.5);
		for (String button : List.of("btn-primary", "btn-default", "btn-danger", "coursesite-start")) {
			assertContrast(button + "-fg", button + "-bg-hover", 4.5);
			assertContrast(button + "-fg", button + "-bg-active", 4.5);
		}
		assertContrast("navbar-link", "navbar-bg", 4.5);
		assertContrast("navbar-text", "navbar-bg", 4.5);
		assertContrast("navbar-tools", "navbar-bg", 4.5);
		assertContrast("navbar-focus", "navbar-bg", 3.0);
		assertContrast("footer-focus", "footer-inner-bg", 3.0);
		assertContrast("footer-text", "footer-inner-bg", 4.5);
		assertContrast("footer-link", "footer-inner-bg", 4.5);
		assertContrast("dialog-header", "bg", 4.5);
		assertContrast("content-header", "bg", 4.5);
		assertContrast("content-link", "bg", 4.5);
		assertContrast("coursesite-start-fg", "coursesite-start-bg", 4.5);
		assertContrast("coursesite-book-fg", "coursesite-book-bg", 4.5);
		assertContrast("coursesite-start-xs-fg", "coursesite-start-xs-bg", 4.5);
		assertContrast("coursesite-title", "bg", 4.5);
		assertContrast("autocomplete-suggestion-fg", "autocomplete-suggestion-bg", 4.5);
		assertContrast("chelp-fg", "chelp-bg", 4.5);
		assertContrast("chelp-fg", "chelp-bg-hover", 4.5);
		assertContrast("coursesite-title-hover", "bg", 4.5);
		assertContrast("datecomp-day-fg", "datecomp-day-bg", 4.5);
		assertContrast("swiper-button-fg", "swiper-button-bg", 4.5);
		assertContrast("tag-selection-fg", "tag-selection-bg", 4.5);
		assertContrast("tag-selection-selected-fg", "tag-selection-selected-bg", 4.5);
		for (String state : List.of("-hover", "-active")) {
			assertContrast("tag-selection-fg", "tag-selection-bg" + state, 4.5);
			assertContrast("tag-selection-selected-fg", "tag-selection-selected-bg" + state, 4.5);
		}
		assertContrast("wizard-step-main-active-fg", "wizard-step-main-active-bg", 4.5);
		assertContrast("reminder-marker-fg", "reminder-marker-bg", 4.5);
		assertContrast("topicbroker-title-abbr-fg", "topicbroker-title-abbr-bg", 4.5);
		assertContrast("toolbar-breadcrumb-link", "toolbar-breadcrumb-bg", 4.5);
		assertContrast("forum-message-header-author", "forum-message-header-bg", 4.5);
		assertContrast("forum-message-header-modified", "forum-message-header-bg", 4.5);
		assertContrast("forum-message-footer-attachment", "forum-message-footer-bg", 4.5);
		assertContrast("link-subtle", "bg-subtle", 4.5);
		assertContrast("nav-link", "bg", 4.5);
		assertContrast("nav-link-hover", "bg", 4.5);
		assertContrast("segments-tab-link", "bg", 4.5);
		assertContrast("selectus-review-comment-link", "bg", 4.5);
		// the Bootstrap state buttons and labels on their hover and active fill
		for (String state : List.of("neutral", "success", "warning", "danger")) {
			assertContrast("state-" + state + "-fg", "state-" + state + "-bg-hover", 4.5);
		}
		assertContrast("state-neutral-fg", "state-neutral-bg-active", 4.5);
		assertContrast("state-success-fg", "state-success-bg-active", 4.5);
		// the text on the active fill of the bright buttons (16% darker)
		assertContrast("state-warning-fg", "state-warning-bg-active", 4.5);
		assertContrast("btn-dirty-fg", "btn-dirty-bg-active", 4.5);
		assertContrast("coursesite-book-fg", "coursesite-book-bg-active", 4.5);
		// the former contrast defects: the selected tag, the QTI error
		// box, the chat and the tab close icons on the navbar (3:1, non-text)
		for (String state : List.of("", "-hover", "-active")) {
			assertContrast("tag-selected-fg", "tag-selected-bg" + state, 4.5);
		}
		assertContrast("qti-error-fg", "qti-error-bg", 4.5);
		for (String icon : List.of("im-newmessage", "im-newmessage-hover", "navbar-tab-close", "navbar-tab-close-hover")) {
			assertContrast(icon, "navbar-bg", 3.0);
		}
		// the other buttons
		assertContrast("btn-ghost-fg", "bg", 4.5);
		assertContrast("btn-ghost-hover-fg", "bg", 4.5);
		for (String button : List.of("btn-primary-light", "btn-danger-light")) {
			assertContrast(button + "-fg", button + "-bg", 4.5);
			assertContrast(button + "-hover-fg", button + "-hover-bg", 4.5);
		}
		assertContrast("table-filter-fg", "table-filter-bg", 4.5);
		assertContrast("table-filter-active-fg", "table-filter-active-bg", 4.5);
		assertContrast("scope-toggle-fg", "scope-toggle-bg", 4.5);
		assertContrast("scope-toggle-fg", "scope-toggle-hover-bg", 4.5);
		assertContrast("scope-toggle-on-fg", "scope-toggle-on-bg", 4.5);
		assertContrast("toggle-on-text", "toggle-on-bg", 4.5);
		// the hover, pressed and off states: the text of the state on its fill
		for (String button : CONTRAST_SHADE_BUTTONS) {
			for (String state : List.of("-hover", "-active")) {
				assertContrast(button + "-fg" + state, button + "-bg" + state, 4.5);
			}
		}
		assertContrast("scope-toggle-on-hover-fg", "scope-toggle-on-hover-bg", 4.5);
		assertContrast("toggle-text", "toggle-bg", 4.5);
		for (String rating : SELECTUS_RATINGS) {
			for (String state : List.of("", "-hover", "-active")) {
				assertContrast("selectus-rating-" + rating + "-fg", "selectus-rating-" + rating + "-bg" + state, 4.5);
			}
		}
		// the text of a selected competence on its fill, under the pointer and pressed
		for (String state : List.of("", "-hover", "-active")) {
			assertContrast("competence-selected", "competence-bg" + state, 4.5);
		}
		// the close icon of a tab in the More dropdown
		assertContrast("dropdown-tab-close", "bg-raised", 3.0);
		assertContrast("dropdown-tab-close-hover", "bg-raised", 3.0);
		assertContrast("toggle-handle", "toggle-bg", 3.0);
		assertContrast("toggle-on-handle", "toggle-on-bg", 3.0);
		assertContrast("appointment-select-icon", "appointment-planned", 4.5);
		// coloured texts and icons of the message boxes, the evaluation form and QTI
		for (String token : List.of("box-info-text", "box-success-text", "box-warning-text", "box-error-text",
				"evaluation-insufficient-text", "evaluation-neutral-text", "evaluation-sufficient-text",
				"qti-bad-response-warning")) {
			assertContrast(token, "white", 4.5);
		}
	}

	/**
	 * The neutral scale --o-neutral-{step}: 18 steps with the default values
	 * of the table in _palette_neutral.scss, in the themes light and openolat
	 * (both keep the default hue and chroma). The anchors are the light
	 * values of the semantic tokens bg-subtle (25), border (150),
	 * border-strong (250) and text (750).
	 */
	@Test
	public void neutralScale() {
		Path themes = PaletteTest.LIGHT_THEME_CSS.getParent().getParent();
		for (String file : TOKEN_FILES) {
			Map<String, String> defined = parseTokens(read(themes.resolve(file)));
			for (Map.Entry<Integer, String> step : NEUTRAL.entrySet()) {
				Assert.assertEquals(file + ": --o-neutral-" + step.getKey(), step.getValue(), defined.get("neutral-" + step.getKey()));
			}
		}
		Assert.assertEquals(resolve("bg-subtle"), tokens.get("neutral-25"));
		Assert.assertEquals(resolve("border"), tokens.get("neutral-150"));
		Assert.assertEquals(resolve("border-strong"), tokens.get("neutral-250"));
		Assert.assertEquals(resolve("text"), tokens.get("neutral-750"));
		// step 450 is the lightest grey with 3:1 on white, step 500 has 4.5:1
		Assert.assertTrue(ColorContrast.contrast(tokens.get("neutral-450"), "#FFFFFF") >= 3.0);
		Assert.assertTrue(ColorContrast.contrast(tokens.get("neutral-500"), "#FFFFFF") >= 4.5);
	}

	/**
	 * Every token of the :root block of _tokens.scss (the block with
	 * --o-white) resolves to a colour. A keyword like "none" in a token
	 * behaves differently from the same keyword in the rule. A translucent
	 * default of a named Sass variable is a color-mix() of a token that
	 * resolves to a colour.
	 */
	@Test
	public void tokensResolveToColors() {
		String css = read(PaletteTest.LIGHT_THEME_CSS);
		int white = css.indexOf("--o-white:");
		Assert.assertTrue("No --o-white in " + PaletteTest.LIGHT_THEME_CSS, white >= 0);
		String block = css.substring(css.lastIndexOf('{', white), css.indexOf('}', white));
		Map<String, String> colorTokens = parseTokens(block);
		Assert.assertTrue("Too few tokens: " + colorTokens.size(), colorTokens.size() > 100);
		for (String name : colorTokens.keySet()) {
			String value = resolve(name);
			Matcher mix = COLOR_MIX.matcher(value);
			if (mix.matches()) {
				value = resolve(mix.group(1));
			}
			Assert.assertTrue("--o-" + name + ": " + value, COLOR.matcher(value).matches());
		}
	}

	/**
	 * The element tokens, the shade tokens and the base colours of the light
	 * theme read the three colour scales: the palette, the neutral scale with
	 * white and the brand ramp. In the compiled light
	 * theme.css only the scales themselves hold a literal colour: no base
	 * colour --o-base-{name} and no shade token. _tokens.scss holds no hex
	 * colour outside the comments and the white background of a contrast
	 * pair: a default reads o-neutral(), o-palette() or a token.
	 */
	@Test
	public void tokenDefaultsReadScales() {
		Matcher property = CUSTOM_PROPERTY.matcher(read(PaletteTest.LIGHT_THEME_CSS));
		List<String> literals = new ArrayList<>();
		while (property.find()) {
			String name = property.group(1);
			String value = property.group(2).trim();
			if (COLOR.matcher(value).matches() && !"transparent".equals(value) && !SCALE_PROPERTY.matcher(name).matches()) {
				literals.add(name + ": " + value);
			}
		}
		Assert.assertTrue("Tokens with a literal colour: " + literals, literals.isEmpty());
		String scss = ThemeColorRatchetTest.withoutComments(read(ThemeColorRatchetTest.LIGHT_MODULES.resolve("_tokens.scss")));
		Pattern pairBackground = Pattern.compile("^\\s*\\(\"[a-z0-9#{}$-]+\", #FFFFFF, [0-9.]+\\),?\\s*\\)?\\)?;?\\s*$");
		List<String> hex = new ArrayList<>();
		for (String line : scss.split("\n")) {
			if (HEX_LITERAL.matcher(line).find() && !pairBackground.matcher(line).matches()) {
				hex.add(line.trim());
			}
		}
		Assert.assertTrue("Hex colours in _tokens.scss: " + hex, hex.isEmpty());
	}

	/**
	 * Every var(--o-*) in the compiled theme.css, content.css and oo-docs.css
	 * of the themes light and openolat has a definition in the same file.
	 * The compile does not check the names. Exception: the custom properties
	 * that a renderer sets at runtime (RUNTIME_PROPERTIES).
	 */
	@Test
	public void referencesHaveDefinitions() {
		Path themes = PaletteTest.LIGHT_THEME_CSS.getParent().getParent();
		for (String file : TOKEN_FILES) {
			String css = read(themes.resolve(file));
			Map<String, String> defined = parseTokens(css);
			Matcher m = ANY_VAR_REFERENCE.matcher(css);
			while (m.find()) {
				Assert.assertTrue(file + ": var(--o-" + m.group(1) + ") has no definition",
						defined.containsKey(m.group(1)) || RUNTIME_PROPERTIES.contains(m.group(1)));
			}
		}
	}

	/**
	 * A fill token (-bg) is never the colour of a text or an icon. A glyph
	 * with a status meaning reads the text role of its state, a letter reads
	 * a text token. Allowed: a legend mark that is a sample of its chart fill,
	 * an icon that is a sample of the fill of the progress bar it refers to
	 * and a text that is hidden on purpose by the colour of its own fill
	 * (each with a comment in the module).
	 */
	@Test
	public void fillTokensAreNoTextColours() throws IOException {
		Map<String, Integer> allowed = Map.of("_curriculum.scss", 2, "_practice.scss", 6, "_selectus.scss", 2, "_video.scss", 2);
		Pattern fillAsColor = Pattern.compile("(?<![-\\w])color\\s*:\\s*[^;{}]*var\\(--o-[a-z0-9-]*-bg(?:-hover|-active)?\\)");
		Map<String, Integer> found = new TreeMap<>();
		try (Stream<Path> modules = Files.list(ThemeColorRatchetTest.LIGHT_MODULES)) {
			for (Path module : modules.filter(p -> p.toString().endsWith(".scss")).toList()) {
				Matcher m = fillAsColor.matcher(ThemeColorRatchetTest.withoutComments(read(module)));
				while (m.find()) {
					found.merge(module.getFileName().toString(), 1, Integer::sum);
				}
			}
		}
		Assert.assertEquals("Rules that read a fill token as text colour", new TreeMap<>(allowed), found);
	}

	/**
	 * Every contrast pair of two tokens in _tokens.scss passes with the
	 * defaults of the light theme, the pairs of the text tokens included.
	 */
	@Test
	public void contrastPairsPassInLight() {
		String scss = ThemeColorRatchetTest.withoutComments(read(ThemeColorRatchetTest.LIGHT_MODULES.resolve("_tokens.scss")));
		Matcher m = Pattern.compile("\\(\"([a-z0-9-]+)\", \"([a-z0-9-]+)\", ([0-9.]+)\\)").matcher(scss);
		int count = 0;
		while (m.find()) {
			assertContrast(m.group(1), m.group(2), Double.parseDouble(m.group(3)));
			count++;
		}
		Assert.assertTrue("Too few pairs found: " + count, count > 400);
	}

	private void assertContrast(String fg, String bg, double ratio) {
		String fgHex = resolve(fg);
		String bgHex = resolve(bg);
		double contrast = ColorContrast.contrast(fgHex, bgHex);
		Assert.assertTrue(fg + " " + fgHex + " on " + bg + " " + bgHex + ": " + contrast, contrast >= ratio);
	}

	/**
	 * @param name The token name without "--o-"
	 * @return The hex value after following the var() references
	 */
	private String resolve(String name) {
		String value = tokens.get(name);
		for (int i = 0; value != null && i < 10; i++) {
			Matcher m = VAR_REFERENCE.matcher(value);
			if (!m.matches()) {
				return value;
			}
			value = tokens.get(m.group(1));
		}
		throw new AssertionError("Cannot resolve --o-" + name);
	}

	private static Map<Integer, String> neutralDefaults() {
		Map<Integer, String> steps = new LinkedHashMap<>();
		String[] values = { "0", "#FFFFFF", "25", "#F9FAFB", "50", "#F6F7FA", "100", "#EAECF0", "150", "#E4E7EC",
				"200", "#D9DDE3", "250", "#D0D5DD", "300", "#C6CCD6", "400", "#B1B8C5", "450", "#8B95A7",
				"500", "#657286", "600", "#4E596D", "700", "#3B485B", "750", "#344054", "800", "#2A3649",
				"900", "#182233", "950", "#101828", "1000", "#000000" };
		for (int i = 0; i < values.length; i += 2) {
			steps.put(Integer.valueOf(values[i]), values[i + 1]);
		}
		return steps;
	}

	private static Map<String, String> loadTokens() {
		return parseTokens(read(PaletteTest.LIGHT_THEME_CSS));
	}

	private static Map<String, String> parseTokens(String css) {
		Map<String, String> tokens = new HashMap<>();
		Matcher m = CUSTOM_PROPERTY.matcher(css);
		while (m.find()) {
			tokens.putIfAbsent(m.group(1), m.group(2).trim());
		}
		return tokens;
	}

	private static String read(Path file) {
		try {
			return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new AssertionError("Cannot read " + file.toAbsolutePath(), e);
		}
	}
}
