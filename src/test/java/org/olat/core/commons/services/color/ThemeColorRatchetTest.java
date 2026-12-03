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
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.Assert;
import org.junit.Test;

/**
 * Ratchet for the colours of the light theme modules: the number of old
 * colour references per module (hex values, named colours, $brand-*,
 * Bootstrap and $o-* colour variables, colour maths) must not change
 * against <code>theme_color_baseline.properties</code>. New code reads
 * the colour tokens with <code>var(--o-*)</code> (doc/openolat-frontend.md,
 * chapter 26). When a module reads more tokens, lower its count in the
 * baseline.
 * <p>
 * A reference that stays by design has a marker, a silent Sass comment
 * (OO-10043): <code>// o-color-keep(reason)</code> at the end
 * of a line, or <code>// o-color-keep-start(reason)</code> and
 * <code>// o-color-keep-end</code> on own lines around a block. The module
 * count does not include a marked reference. The baseline has the total of
 * the marked references per reason (<code>keep.print=17</code>), so a new
 * kept literal is visible in the review. The reasons: {@link #KEEP_REASONS}.
 * <p>
 * The source count does not see every colour: a Sass variable of the theme
 * config can hold a colour under any name. {@link #CONFIG_COLOR_VARIABLES}
 * reads the colour variables from the config files, and
 * {@link #compiledLiteralColorsMatchBaseline()} counts the literal colours in
 * the compiled CSS of the light theme: a literal colour outside
 * <code>:root</code> counts unless it comes from a line with a marker or
 * from a file of {@link #COMPILED_ALLOWED_SOURCES}.
 *
 * Initial date: 8 Nov 2026<br>
 * @author gnaegi, https://www.frentix.com
 */
public class ThemeColorRatchetTest {

	/** The SCSS modules of the light theme, relative to the project directory */
	public static final Path LIGHT_MODULES = Path.of("src/main/webapp/static/themes/light/modules");

	private static final String BASELINE = "theme_color_baseline.properties";

	/**
	 * Not counted: the token sources may use colour values (the palette
	 * steps, the swatch tokens --o-sw-* of each hue and the element tokens),
	 * and _bootstrap.scss only hands the Sass variables to the Bootstrap
	 * import. _bootstrap.scss has no own rules: they are in the modules and
	 * count there (test bootstrapHasNoOwnRules).
	 */
	private static final Set<String> SKIPPED = Set.of("_bootstrap.scss", "_palette_vars.scss", "_swatches.scss", "_tokens.scss");

	private static final Path BOOTSTRAP = LIGHT_MODULES.resolve("_bootstrap.scss");

	private static final Pattern BLOCK_COMMENT = Pattern.compile("/\\*.*?\\*/", Pattern.DOTALL);
	private static final Pattern LINE_COMMENT = Pattern.compile("//[^\\n]*");
	private static final Pattern SASS_NAME = Pattern.compile("\\$[\\w-]+");

	/*
	 * The lookahead (?!...) of the $ variable patterns skips a variable whose
	 * name holds a colour word (border, bg, color, background) but whose value
	 * is no colour: a dimension word anywhere in the name ($btn-border-radius-base,
	 * $o-cn-style-border-width, $o-proj-header-background-height-max), "style"
	 * only at the end ($o-qti-match-source-border-style: dashed,
	 * $o-hs-podium-bg-gradientstyle: true). "style" is also the namespace of
	 * the course element styles: $o-cn-style-border and $o-cn-style-bg count.
	 * No colour either at the end of a name: a gradient
	 * direction ($o-login-bg-gradient-to), a gradient stop list
	 * ($o-login-form-bg-gradient-steps), an image path ($o-login-form-bg-img)
	 * and a background position ($o-login-form-bg-position-left, -top).
	 * Of the same kind: a ratio or a break point
	 * of a size ($o-proj-header-background-ratio, -break) and a blend mode
	 * ($o-cat2-header-noimage-bg-blend-mode).
	 * the name classes accept upper-case
	 * letters ($o-qti-textEntryInteraction-bg, $o-qti-badResponse-color).
	 */
	private static final List<Pattern> OLD_COLOR_REFERENCES = List.of(
			Pattern.compile("#[0-9a-fA-F]{3,8}\\b"),
			// $brand-primary, not a local variable $brand-primary-bg
			Pattern.compile("\\$brand-[a-zA-Z]+(?![\\w-])"),
			Pattern.compile("\\$(?![a-zA-Z0-9-]*(?:radius|width|height|padding|size|margin|offset)|[a-zA-Z0-9-]*(?:style|gradient-to|gradient-steps|-img|-position-left|-position-top|-ratio|-break|-blend-mode)(?![\\w-]))(?:gray(?:-[a-zA-Z]+)?|text-color|text-muted|link-color|link-hover-color|body-bg|state-[a-zA-Z]+-[a-zA-Z]+|panel-[a-zA-Z-]+|table-[a-zA-Z-]+|input-[a-zA-Z-]+|btn-[a-zA-Z-]+|navbar-[a-zA-Z-]+|label-[a-zA-Z-]+|alert-[a-zA-Z-]+)\\b"),
			// The colour variables of the other Bootstrap components: the name ends with color, bg or border
			// ($dropdown-link-hover-bg, $hr-border, $modal-content-border-color), not $modal-lg or $popover-arrow-width
			Pattern.compile("\\$(?![a-zA-Z0-9-]*(?:radius|width|height|padding|size|margin|offset)|[a-zA-Z0-9-]*(?:style|gradient-to|gradient-steps|-img|-position-left|-position-top|-ratio|-break|-blend-mode)(?![\\w-]))(?:dropdown|popover|modal|pre|hr|legend|blockquote|thumbnail|progress|tooltip|code|kbd|badge|pagination|pager|breadcrumb|list-group|well|jumbotron(?=-bg)|close|nav|carousel|component-active|headings-small|abbr|page-header)-[a-zA-Z-]*?(?:color|bg|border)(?![\\w-])"),
			Pattern.compile("\\$(?![a-zA-Z0-9-]*(?:radius|width|height|padding|size|margin|offset)|[a-zA-Z0-9-]*(?:style|gradient-to|gradient-steps|-img|-position-left|-position-top|-ratio|-break|-blend-mode)(?![\\w-]))o-[a-zA-Z0-9-]*(?:color|bg|border|background)[a-zA-Z0-9-]*"),
			// color-mix( is the decided form of a translucent token colour: only a Sass mix( or color.mix( counts.
			// The module functions color.adjust(, color.scale(, color.change( and o-lighter(, o-darker(
			// (_functions.scss) replace the global functions and count the same (OO-9995).
			Pattern.compile("\\b(?:darken|lighten|rgba|fade-in|fade-out|adjust-color|scale-color|transparentize|opacify)\\(|(?<![\\w-])mix\\("
					+ "|\\bcolor\\.(?:adjust|scale|change)\\(|\\bo-(?:lighter|darker)\\("),
			Pattern.compile("\\b(?:rgb|hsla?)\\("),
			// the functions of the theme config that return a colour value (_palette.scss,
			// _palette_neutral.scss, _palette_theme.scss, _functions.scss, _functions_scale.scss)
			Pattern.compile("\\bo-(?:a11y-color|state-color|palette|swatch-color|hex|swatch-alias-color|swatch-on-white|neutral|neutral-tint"
					+ "|on-color|contrast-text|contrast-hover|contrast-shade|contrast-shade-text|contrast-state-text|darkest-color|opaque-colors"
					+ "|color-round|own-or|palette-mid|scale-snap|scale-on-color|scale-a11y-color|scale-tint|scale-nearest|scale-best"
					+ "|theme-scale|theme-swatch)\\("),
			// a step of the neutral scale or a base colour: a module reads the
			// semantic or the element token of its role
			Pattern.compile("var\\(--o-(?:neutral-\\d+|base-[a-z0-9-]+)\\)"));

	/**
	 * The named colours of CSS that a module could write as a value. A named
	 * colour counts anywhere in the value of a declaration
	 * (<code>border: 1px solid gray</code>), not in a selector
	 * (<code>.green .o_icon</code>) and not in a quoted string (a hue name
	 * <code>"green"</code>).
	 */
	private static final Pattern NAMED_COLOR = Pattern.compile("(?<![\\w$#.-])(?:red|green|blue|yellow|orange|white|black|gray|grey"
			+ "|lightgrey|lightgray|darkgrey|darkgray|dimgray|dimgrey|silver|gainsboro|whitesmoke|purple|navy|maroon|fuchsia|olive"
			+ "|teal|aqua|lime|cyan|magenta|pink|brown|gold|darkblue|darkred|darkgreen)(?![\\w-])", Pattern.CASE_INSENSITIVE);
	private static final Pattern DECLARATION = Pattern.compile("(?<![\\w$-])[a-zA-Z-]+\\s*:([^;{}]*)(?=[;}])");
	private static final Pattern QUOTED = Pattern.compile("\"[^\"\\n]*\"|'[^'\\n]*'");

	/**
	 * The theme config files in the order of light/_variables.scss: the Sass
	 * variables that a module can read.
	 */
	private static final List<Path> CONFIG_FILES = List.of(
			LIGHT_MODULES.resolveSibling("_functions.scss"),
			LIGHT_MODULES.resolveSibling("_palette.scss"),
			LIGHT_MODULES.resolveSibling("_palette_neutral.scss"),
			LIGHT_MODULES.resolveSibling("_config_base.scss"),
			LIGHT_MODULES.resolveSibling("_palette_theme.scss"),
			LIGHT_MODULES.resolveSibling("_functions_scale.scss"),
			LIGHT_MODULES.resolveSibling("_config_bootstrap.scss"),
			Path.of("src/main/webapp/static/bootstrap/stylesheets/bootstrap/_variables.scss"),
			LIGHT_MODULES.resolveSibling("_config_modules.scss"),
			Path.of("src/main/webapp/static/font-awesome/scss/_variables.scss"));

	/**
	 * A value of the theme config that is a colour: a literal, a named colour,
	 * colour maths or a function of the theme that returns a colour. A
	 * color-mix() of tokens and a var() are no Sass colour.
	 */
	private static final Pattern CONFIG_COLOR_VALUE = Pattern.compile("#[0-9a-fA-F]{3,8}\\b|\\b(?:rgba?|hsla?)\\("
			+ "|\\b(?:darken|lighten|transparentize|opacify|fade-in|fade-out|adjust-hue|saturate|desaturate|complement|invert|grayscale"
			+ "|adjust-color|scale-color)\\(|(?<![\\w-])mix\\(|\\bcolor\\.(?:adjust|scale|change|mix)\\("
			+ "|" + NAMED_COLOR.pattern()
			+ "|\\bo-(?:a11y-color|state-color|palette|swatch-color|hex|swatch-alias-color|swatch-on-white|neutral|neutral-tint"
			+ "|on-color|contrast-text|contrast-hover|contrast-shade|contrast-shade-text|contrast-state-text|darkest-color|opaque-colors"
			+ "|color-round|own-or|palette-mid|scale-snap|scale-on-color|scale-a11y-color|scale-tint|scale-nearest|scale-best"
			+ "|theme-scale|theme-swatch|lighter|darker)\\(", Pattern.CASE_INSENSITIVE);

	/**
	 * The Sass variables of the theme config with a colour value whose name the
	 * patterns of {@link #OLD_COLOR_REFERENCES} do not match, e.g.
	 * <code>$o-d3chart-default: $brand-primary</code> or
	 * <code>$o-lp-done: o-state-color("success", "text")</code>. A variable is
	 * a colour variable when one of its definitions is a colour
	 * ({@link #CONFIG_COLOR_VALUE}) or reads a colour variable. A map (the
	 * palette, the swatches, the states) is no colour variable: a module reads
	 * its colours with a function that counts.
	 */
	static final Set<String> CONFIG_COLOR_VARIABLES = configColorVariables();

	private static final Pattern CONFIG_COLOR_REFERENCE = CONFIG_COLOR_VARIABLES.isEmpty() ? null
			: Pattern.compile("\\$(?:" + CONFIG_COLOR_VARIABLES.stream().sorted().map(Pattern::quote).collect(Collectors.joining("|")) + ")(?![\\w-])");

	/**
	 * The reasons of the marker o-color-keep: the
	 * literal colour or the colour variable is correct and stays.
	 */
	static final Map<String, String> KEEP_REASONS = Map.ofEntries(
			Map.entry("hotspot", "hotspot styles of the QTI editor, copy of hotspotInteraction.html"),
			Map.entry("print", "print sheet, black and white on paper"),
			Map.entry("brand", "brand colour of another product"),
			Map.entry("devtool", "developer tools, debug mode only"),
			Map.entry("stored-content", "style that stored content uses"),
			Map.entry("gradient", "gradient variable whose stops read tokens"),
			Map.entry("mask", "mask image, only the alpha counts"),
			Map.entry("email", "mixin that email.css reads, no tokens there"),
			Map.entry("mixin-argument", "colour maths for a colour argument of a mixin"),
			Map.entry("vendor-copy", "copy of a third-party stylesheet"),
			Map.entry("a11y-checker", "maximum contrast for accessibility checkers"),
			Map.entry("shade-mix", "black or white that color-mix() mixes into a token for a hover state"));

	/** Prefix of the totals per reason in the baseline */
	static final String KEEP_PREFIX = "keep.";

	/** Prefix of the literal colours per compiled CSS file in the baseline */
	static final String COMPILED_PREFIX = "compiled.";

	/** A line comment that starts with o-color-keep is a marker and must have the syntax of a marker */
	private static final Pattern KEEP_MARKER = Pattern.compile("//\\s*o-color-keep");
	private static final Pattern KEEP_MARKER_SYNTAX = Pattern.compile("//\\s*o-color-keep(?:(-start)?\\(([^)]*)\\)|(-end))(?:\\s.*)?");

	/**
	 * The old colour references of a module.
	 *
	 * @param counted The references outside a marker
	 * @param kept The marked references per reason
	 */
	record ColorReferences(int counted, Map<String, Integer> kept) {
		//
	}

	@Test
	public void colorReferencesMatchBaseline() throws IOException {
		Properties baseline = loadBaseline();
		List<String> errors = new ArrayList<>();
		Map<String, Integer> kept = new TreeMap<>();
		try (Stream<Path> modules = Files.list(LIGHT_MODULES)) {
			for (Path module : modules.filter(p -> p.getFileName().toString().endsWith(".scss")).sorted().toList()) {
				String name = module.getFileName().toString();
				if (SKIPPED.contains(name)) {
					continue;
				}
				ColorReferences references;
				try {
					references = countColorReferences(Files.readString(module, StandardCharsets.UTF_8));
				} catch (IllegalArgumentException e) {
					errors.add(name + ", " + e.getMessage());
					continue;
				}
				references.kept().forEach((reason, c) -> kept.merge(reason, c, Integer::sum));
				int count = references.counted();
				int allowed = Integer.parseInt(baseline.getProperty(name, "0"));
				if (count > allowed) {
					errors.add(name + ": " + count + " old colour references, baseline " + allowed
							+ ". Use a colour token var(--o-*), see doc/openolat-frontend.md chapter 26.");
				} else if (count < allowed) {
					errors.add(name + ": " + count + " old colour references, baseline " + allowed
							+ ". Lower the count in " + BASELINE + " to " + count + ".");
				}
			}
		}
		for (String key : new TreeSet<>(baseline.stringPropertyNames())) {
			if (key.startsWith(KEEP_PREFIX) && !KEEP_REASONS.containsKey(key.substring(KEEP_PREFIX.length()))) {
				errors.add(BASELINE + ": " + key + " has an unknown reason. Reasons: " + new TreeSet<>(KEEP_REASONS.keySet()) + ".");
			}
		}
		for (String reason : new TreeSet<>(KEEP_REASONS.keySet())) {
			int count = kept.getOrDefault(reason, 0);
			int allowed = Integer.parseInt(baseline.getProperty(KEEP_PREFIX + reason, "0"));
			if (count > allowed) {
				errors.add("o-color-keep(" + reason + "): " + count + " references stay by design, baseline " + allowed
						+ ". New code uses a colour token var(--o-*). Mark only a reference that stays by design and set "
						+ KEEP_PREFIX + reason + "=" + count + " in " + BASELINE + ".");
			} else if (count < allowed) {
				errors.add("o-color-keep(" + reason + "): " + count + " references stay by design, baseline " + allowed
						+ ". Set " + KEEP_PREFIX + reason + "=" + count + " in " + BASELINE + ".");
			}
		}
		Assert.assertTrue(String.join("\n", errors), errors.isEmpty());
	}

	@Test
	public void keepLineMarker() {
		String scss = """
				.a { color: #000; background: #fff; } // o-color-keep(print) black and white on paper
				.b { color: var(--o-text); }
				""";
		ColorReferences references = countColorReferences(scss);
		Assert.assertEquals(0, references.counted());
		Assert.assertEquals(Map.of("print", 2), references.kept());
	}

	@Test
	public void keepBlockMarker() {
		String scss = """
				.a {
					// o-color-keep-start(hotspot)
					.b { border-color: #6E6E6E; }
					.c { background-color: rgba(45, 0, 255, 0.5); }
					// o-color-keep-end
					.d { color: #0000ff; }
				}
				.e { background: $o-not-available-bg; } // o-color-keep(gradient)
				""";
		ColorReferences references = countColorReferences(scss);
		// #0000ff of .d is outside the block
		Assert.assertEquals(1, references.counted());
		Assert.assertEquals(Map.of("hotspot", 2, "gradient", 1), references.kept());
	}

	@Test
	public void keepLiteralOutsideMarkerCounts() {
		String scss = """
				.a { color: #000; } // o-color-keep(print)
				.b { color: #000; }
				// o-color-keep-start(devtool)
				.c { color: #f0ad4e; }
				// o-color-keep-end
				.d { color: $text-color; } // a comment, no marker
				""";
		ColorReferences references = countColorReferences(scss);
		Assert.assertEquals(2, references.counted());
		Assert.assertEquals(Map.of("print", 1, "devtool", 1), references.kept());
	}

	@Test
	public void keepUnknownReason() {
		String scss = """
				.a { color: #000; } // o-color-keep(black)
				""";
		IllegalArgumentException e = Assert.assertThrows(IllegalArgumentException.class, () -> countColorReferences(scss));
		Assert.assertTrue(e.getMessage(), e.getMessage().contains("line 1") && e.getMessage().contains("unknown reason \"black\""));
	}

	@Test
	public void keepInvalidMarker() {
		for (String marker : List.of("// o-color-keep", "// o-color-keep-begin(print)", "// o-color-keep-end(print)")) {
			String scss = ".a { color: #000; } " + marker + "\n";
			Assert.assertThrows(marker, IllegalArgumentException.class, () -> countColorReferences(scss));
		}
	}

	@Test
	public void keepStartWithoutEnd() {
		String scss = """
				// o-color-keep-start(print)
				.a { color: #000; }
				""";
		IllegalArgumentException e = Assert.assertThrows(IllegalArgumentException.class, () -> countColorReferences(scss));
		Assert.assertTrue(e.getMessage(), e.getMessage().contains("line 1") && e.getMessage().contains("no o-color-keep-end"));
	}

	@Test
	public void keepNestedStart() {
		String scss = """
				// o-color-keep-start(print)
				.a { color: #000; }
				// o-color-keep-start(print)
				.b { color: #000; }
				// o-color-keep-end
				// o-color-keep-end
				""";
		IllegalArgumentException e = Assert.assertThrows(IllegalArgumentException.class, () -> countColorReferences(scss));
		Assert.assertTrue(e.getMessage(), e.getMessage().contains("line 3") && e.getMessage().contains("nested"));
	}

	@Test
	public void keepEndWithoutStart() {
		String scss = """
				.a { color: #000; } // o-color-keep(print)
				// o-color-keep-end
				""";
		IllegalArgumentException e = Assert.assertThrows(IllegalArgumentException.class, () -> countColorReferences(scss));
		Assert.assertTrue(e.getMessage(), e.getMessage().contains("line 2") && e.getMessage().contains("without o-color-keep-start"));
	}

	@Test
	public void keepMarkerWithoutReference() {
		// A marker holds at least one reference: no empty or loose markers
		List<String> sources = List.of(
				".a { color: var(--o-text); } // o-color-keep(print)\n",
				"// o-color-keep-start(print)\n.a { color: var(--o-text); }\n// o-color-keep-end\n",
				".a { // o-color-keep-start(print)\n color: #000; }\n// o-color-keep-end\n",
				"// o-color-keep-start(print)\n.a { color: #000; } // o-color-keep(print)\n// o-color-keep-end\n");
		for (String scss : sources) {
			Assert.assertThrows(scss, IllegalArgumentException.class, () -> countColorReferences(scss));
		}
	}

	@Test
	public void countReferences() {
		String scss = """
				/* #FFFFFF in a comment */
				.a { color: #333; background: $brand-primary; } // $text-color
				.b { border-color: darken($o-navbar-bg, 10%); color: var(--o-text); }
				.c { color: white; }
				""";
		// #333, $brand-primary, darken(, $o-navbar-bg, : white
		Assert.assertEquals(5, countOldColorReferences(scss));
	}

	@Test
	public void countBootstrapComponentReferences() {
		String scss = """
				.d { color: $dropdown-link-hover-color; border-top: 1px solid $hr-border; width: $modal-lg; }
				.e { background: $brand-primary-bg; margin: $popover-arrow-width; color: $brand-info; }
				.f { border-color: $modal-content-border-color; opacity: $modal-backdrop-opacity; color: $jumbotron-color; }
				""";
		// $dropdown-link-hover-color, $hr-border, $brand-info, $modal-content-border-color
		Assert.assertEquals(4, countOldColorReferences(scss));
	}

	@Test
	public void countUnderscoreVariables() {
		String scss = """
				.l { border-color: $o-o_speedometer-danger-border-color; color: $o_color_note; }
				.m { margin-left: $label_right_margin; height: $o_proj-header-background-height-max; }
				""";
		// the two colour variables, not the margin and the height
		Assert.assertEquals(2, countOldColorReferences(scss));
	}

	@Test
	public void countStyleVariables() {
		String scss = """
				.g { border: $o-cn-style-border; background-color: $o-cn-style-bg; color: $o-cn-style-cover-text-bg; }
				.h { border-radius: $o-cn-style-border-radius; border-width: $o-cn-style-border-width; }
				.i { border-style: $o-qti-match-source-border-style; @if $o-hs-podium-bg-gradientstyle { color: inherit; } }
				.j { border-radius: $btn-border-radius-base; height: $o-proj-header-background-height-max; }
				.k { border: $o-cn-style-border-line-width $o-cn-style-border-line-style var(--o-course-style-border); }
				""";
		// $o-cn-style-border, $o-cn-style-bg, $o-cn-style-cover-text-bg; not the width and the
		// style of the course style border
		Assert.assertEquals(3, countOldColorReferences(scss));
	}

	/**
	 * The literal colours in the compiled CSS of the light theme, outside of
	 * <code>:root</code>, must not change against the baseline
	 * (<code>compiled.theme.css=0</code>): a rule reads a token. The source
	 * map (<code>theme.css.map</code>) gives the source line of each
	 * declaration with a literal colour. The literal does not count when that
	 * line has a marker <code>o-color-keep</code>, or when the file is in
	 * {@link #COMPILED_ALLOWED_SOURCES}. Not literal: <code>transparent</code>
	 * (Sass writes <code>rgba(0,0,0,0)</code>), a colour in a
	 * <code>url()</code> (an SVG image) and the value of a custom property
	 * (the palette, the tokens, the swatch tokens --o-sw-*). The check sees
	 * what the source count cannot see: a colour that a mixin, a function or
	 * a Sass variable of any name brings into a rule, and the rules of
	 * Bootstrap and Font Awesome.
	 * <p>
	 * The openolat theme is not checked: it is a theme with own colours, its
	 * rules and the Bootstrap and module rules that read its Sass values hold
	 * literal colours by design. Its module rules are the rules of light.
	 * Compile the theme after a change (compiletheme.sh), else the test reads
	 * the CSS of before.
	 */
	@Test
	public void compiledLiteralColorsMatchBaseline() throws IOException {
		Properties baseline = loadBaseline();
		List<String> errors = new ArrayList<>();
		for (String name : COMPILED_CSS) {
			Path css = LIGHT_MODULES.resolveSibling(name);
			Path map = css.resolveSibling(name + ".map");
			List<String> open = new ArrayList<>();
			for (CompiledLiteral literal : compiledLiterals(Files.readString(css, StandardCharsets.UTF_8), Files.readString(map, StandardCharsets.UTF_8))) {
				Path source = css.getParent().resolve(literal.source()).normalize();
				if (isAllowedSource(literal.source())) {
					continue;
				}
				if (Files.exists(source) && keptLines(Files.readString(source, StandardCharsets.UTF_8)).contains(literal.line())) {
					continue;
				}
				open.add("  " + literal.selector() + " { " + literal.declaration() + " } from " + literal.source() + ":" + literal.line());
			}
			int allowed = Integer.parseInt(baseline.getProperty(COMPILED_PREFIX + name, "0"));
			if (open.size() > allowed) {
				errors.add(name + ": " + open.size() + " literal colours, baseline " + allowed + ". Use a colour token var(--o-*), "
						+ "see doc/openolat-frontend.md chapter 26, or mark a literal that stays by design with o-color-keep:\n"
						+ String.join("\n", open));
			} else if (open.size() < allowed) {
				errors.add(name + ": " + open.size() + " literal colours, baseline " + allowed + ". Set " + COMPILED_PREFIX + name
						+ "=" + open.size() + " in " + BASELINE + ".\n" + String.join("\n", open));
			}
		}
		Assert.assertTrue(String.join("\n", errors), errors.isEmpty());
	}

	@Test
	public void compiledLiteralsFromSourceMap() {
		// transparent, a colour in a url() and a custom property of :root are no literal colours
		String css = "a{color:#123;background:rgba(0,0,0,0)}\n:root{--o-x:#fff}c{border:1px solid red;fill:url(\"data:image/svg+xml,<svg fill='%23fff'/>\")}";
		// line 0: a at column 0 (source 0, line 0), color at column 2 (source 0, line 1)
		// line 1: c at column 17 (source 1, line 4), border at column 19 (source 1, line 5)
		String map = "{\"version\":3,\"sources\":[\"modules/_a.scss\",\"../../font-awesome/scss/_b.scss\"],"
				+ "\"mappings\":\"AAAA,EACA;iBCGA,EACA\"}";
		List<CompiledLiteral> literals = compiledLiterals(css, map);
		Assert.assertEquals(2, literals.size());
		Assert.assertEquals(new CompiledLiteral("modules/_a.scss", 2, "a", "color:#123"), literals.get(0));
		Assert.assertEquals(new CompiledLiteral("../../font-awesome/scss/_b.scss", 6, "c", "border:1px solid red"), literals.get(1));
		Assert.assertTrue(isAllowedSource(literals.get(1).source()));
	}

	@Test
	public void keptLinesOfMarkers() {
		String scss = """
				.a { color: #000; } // o-color-keep(print)
				.b { color: #000; }
				// o-color-keep-start(devtool)
				.c { color: #f0ad4e; }
				// o-color-keep-end
				""";
		Assert.assertEquals(Set.of(1, 4), keptLines(scss));
	}

	@Test
	public void countConfigColorVariables() {
		// the name does not hold color, bg or border
		Assert.assertTrue(CONFIG_COLOR_VARIABLES.contains("o-d3chart-default"));
		Assert.assertTrue(CONFIG_COLOR_VARIABLES.contains("o-lp-done"));
		Assert.assertTrue(CONFIG_COLOR_VARIABLES.contains("o-files-size-large"));
		// the old patterns count these
		Assert.assertFalse(CONFIG_COLOR_VARIABLES.contains("o-tree-bg"));
		Assert.assertFalse(CONFIG_COLOR_VARIABLES.contains("brand-primary"));
		// no colour: a size, a map, a color-mix() of tokens
		Assert.assertFalse(CONFIG_COLOR_VARIABLES.contains("o-lp-path-width"));
		Assert.assertFalse(CONFIG_COLOR_VARIABLES.contains("o-palette"));
		Assert.assertFalse(CONFIG_COLOR_VARIABLES.contains("o-swatches"));
		Assert.assertFalse(CONFIG_COLOR_VARIABLES.contains("o-card-box-shadow"));
		String scss = """
				.a { fill: $o-d3chart-default; border-left: $o-lp-path-width solid $o-lp-done; }
				.b { color: var(--o-lp-done); }
				""";
		Assert.assertEquals(2, countOldColorReferences(scss));
	}

	@Test
	public void countNamedColorsAndColorFunctions() {
		String scss = """
				.a { border: 1px solid gray; color: Black; }
				.green .o_icon:before { color: var(--o-gray-900); background: o-palette("green", 500); }
				.b { border-left: 5px solid o-hex(map.get($swatch, "bg")); color: o-swatch-alias-color($class); }
				.c { background-color: var(--o-neutral-100); color: var(--o-base-text); fill: var(--o-white); }
				.d { color: o-contrast-shade-amount($fg, $bg, 10%); }
				""";
		// gray, Black, o-palette(, o-hex(, o-swatch-alias-color(, neutral-100, base-text;
		// not the selector .green, the hue name "green", --o-gray-900, --o-white, o-contrast-shade-amount(
		Assert.assertEquals(7, countOldColorReferences(scss));
	}

	/** The compiled CSS of the light theme that compiledLiteralColorsMatchBaseline() checks */
	private static final List<String> COMPILED_CSS = List.of("theme.css", "content.css", "oo-docs.css");

	/**
	 * Source files of the compiled CSS whose literal colours stay, relative to
	 * the light theme directory, with the reason. Font Awesome: the fallback
	 * colour of its own custom properties (--o_icon-border-color,
	 * --o_icon-inverse) of the classes o_icon-border and o_icon-inverse.
	 */
	static final Map<String, String> COMPILED_ALLOWED_SOURCES = Map.of(
			"../../font-awesome/", "vendor-copy: Font Awesome, fallback colour of its own custom properties");

	private static boolean isAllowedSource(String source) {
		for (String prefix : COMPILED_ALLOWED_SOURCES.keySet()) {
			if (source.startsWith(prefix)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * A declaration with a literal colour in the compiled CSS.
	 *
	 * @param source The source file, as the source map has it
	 * @param line The line in the source file, from 1
	 */
	record CompiledLiteral(String source, int line, String selector, String declaration) {
		//
	}

	private static final Pattern COMPILED_COLOR = Pattern.compile("#[0-9a-fA-F]{3,8}\\b|\\b(?:rgba?|hsla?|hwb|lab|lch|oklab|oklch)\\([^)]*\\)"
			+ "|" + NAMED_COLOR.pattern(), Pattern.CASE_INSENSITIVE);
	private static final Pattern COMPILED_TRANSPARENT = Pattern.compile("rgba\\(\\s*0\\s*,\\s*0\\s*,\\s*0\\s*,\\s*0\\s*\\)");
	private static final String BASE64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";

	/**
	 * @param css The compiled CSS
	 * @param map The source map of the CSS (version 3)
	 * @return The declarations outside of :root and @font-face with a literal colour, with their source line
	 */
	static List<CompiledLiteral> compiledLiterals(String css, String map) {
		Matcher sourcesMatcher = Pattern.compile("\"sources\"\\s*:\\s*\\[(.*?)\\]", Pattern.DOTALL).matcher(map);
		Matcher mappingsMatcher = Pattern.compile("\"mappings\"\\s*:\\s*\"([^\"]*)\"").matcher(map);
		Assert.assertTrue("No sources in the source map", sourcesMatcher.find());
		Assert.assertTrue("No mappings in the source map", mappingsMatcher.find());
		List<String> sources = new ArrayList<>();
		Matcher source = Pattern.compile("\"([^\"]*)\"").matcher(sourcesMatcher.group(1));
		while (source.find()) {
			sources.add(source.group(1));
		}
		List<int[][]> segments = decodeMappings(mappingsMatcher.group(1));

		List<CompiledLiteral> literals = new ArrayList<>();
		List<String> selectors = new ArrayList<>();
		int line = 0;
		int lineStart = 0;
		int start = 0;
		for (int i = 0; i < css.length(); i++) {
			char c = css.charAt(i);
			if (c == '/' && i + 1 < css.length() && css.charAt(i + 1) == '*') {
				int end = css.indexOf("*/", i + 2);
				end = end < 0 ? css.length() : end + 2;
				for (int j = i; j < end; j++) {
					if (css.charAt(j) == '\n') {
						line++;
						lineStart = j + 1;
					}
				}
				i = end - 1;
				start = end;
			} else if (c == '"' || c == '\'') {
				int end = css.indexOf(c, i + 1);
				i = end < 0 ? css.length() - 1 : end;
			} else if (c == '\n') {
				line++;
				lineStart = i + 1;
			} else if (c == '{') {
				selectors.add(css.substring(start, i).strip());
				start = i + 1;
			} else if (c == ';' || c == '}') {
				String declaration = css.substring(start, i);
				int colon = declaration.indexOf(':');
				if (colon > 0 && !selectors.isEmpty()) {
					int offset = start + (declaration.length() - declaration.stripLeading().length());
					String property = declaration.substring(0, colon).strip();
					String value = declaration.substring(colon + 1);
					boolean inRoot = selectors.stream().anyMatch(sel -> sel.startsWith(":root") || sel.startsWith("@font-face"));
					if (!inRoot && !property.startsWith("--") && hasLiteralColor(value)) {
						// the column of the source map counts UTF-16 units, as Java does
						int[] origin = sourceOf(segments, line, offset - lineStart);
						String file = origin == null ? "?" : sources.get(origin[0]);
						int sourceLine = origin == null ? 0 : origin[1] + 1;
						literals.add(new CompiledLiteral(file, sourceLine, selectors.get(selectors.size() - 1), declaration.strip()));
					}
				}
				if (c == '}' && !selectors.isEmpty()) {
					selectors.remove(selectors.size() - 1);
				}
				start = i + 1;
			}
		}
		return literals;
	}

	private static boolean hasLiteralColor(String value) {
		String code = COMPILED_TRANSPARENT.matcher(withoutUrls(value)).replaceAll("transparent");
		return COMPILED_COLOR.matcher(code).find();
	}

	// The value without url(...): an SVG image in a data URL holds colours of its own
	private static String withoutUrls(String value) {
		StringBuilder sb = new StringBuilder();
		int from = 0;
		int url;
		while ((url = value.indexOf("url(", from)) >= 0) {
			sb.append(value, from, url);
			int depth = 0;
			char quote = 0;
			int i = url + 3;
			for (; i < value.length(); i++) {
				char c = value.charAt(i);
				if (quote != 0) {
					if (c == quote) {
						quote = 0;
					}
				} else if (c == '"' || c == '\'') {
					quote = c;
				} else if (c == '(') {
					depth++;
				} else if (c == ')' && --depth == 0) {
					break;
				}
			}
			from = i + 1;
		}
		if (from < value.length()) {
			sb.append(value.substring(from));
		}
		return sb.toString();
	}

	/**
	 * @return The segments per generated line: generated column, source index, source line
	 */
	private static List<int[][]> decodeMappings(String mappings) {
		List<int[][]> lines = new ArrayList<>();
		int sourceIndex = 0;
		int sourceLine = 0;
		int sourceColumn = 0;
		for (String generatedLine : mappings.split(";", -1)) {
			List<int[]> segments = new ArrayList<>();
			int column = 0;
			for (String segment : generatedLine.split(",")) {
				if (segment.isEmpty()) {
					continue;
				}
				List<Integer> fields = new ArrayList<>();
				int value = 0;
				int shift = 0;
				for (int i = 0; i < segment.length(); i++) {
					int digit = BASE64.indexOf(segment.charAt(i));
					value |= (digit & 31) << shift;
					if ((digit & 32) != 0) {
						shift += 5;
					} else {
						fields.add((value & 1) == 1 ? -(value >> 1) : value >> 1);
						value = 0;
						shift = 0;
					}
				}
				column += fields.get(0);
				if (fields.size() >= 4) {
					sourceIndex += fields.get(1);
					sourceLine += fields.get(2);
					sourceColumn += fields.get(3);
					segments.add(new int[] { column, sourceIndex, sourceLine, sourceColumn });
				}
			}
			lines.add(segments.toArray(new int[0][]));
		}
		return lines;
	}

	/**
	 * @return The source index and the source line (from 0) of the last segment
	 *         of the line at or before the column, null when there is none
	 */
	private static int[] sourceOf(List<int[][]> segments, int line, int column) {
		if (line >= segments.size()) {
			return null;
		}
		int[] found = null;
		for (int[] segment : segments.get(line)) {
			if (segment[0] > column) {
				break;
			}
			found = segment;
		}
		return found == null ? null : new int[] { found[1], found[2] };
	}

	/**
	 * @return The lines (from 1) with a marker o-color-keep or in a block of
	 *         markers o-color-keep-start ... o-color-keep-end
	 */
	static Set<Integer> keptLines(String scss) {
		Set<Integer> kept = new TreeSet<>();
		String[] lines = scss.split("\n", -1);
		boolean block = false;
		for (int i = 0; i < lines.length; i++) {
			int slash = lines[i].indexOf("//");
			String comment = slash < 0 ? "" : lines[i].substring(slash).strip();
			Matcher marker = KEEP_MARKER_SYNTAX.matcher(comment);
			if (marker.matches()) {
				if (marker.group(3) != null) {
					block = false;
				} else if (marker.group(1) != null) {
					block = true;
				} else {
					kept.add(i + 1);
				}
			} else if (block) {
				kept.add(i + 1);
			}
		}
		return kept;
	}

	/**
	 * _bootstrap.scss only hands the Sass variables to the Bootstrap import and
	 * imports Bootstrap. A rule there would escape the ratchet: put it into the
	 * module of its component.
	 */
	@Test
	public void bootstrapHasNoOwnRules() throws IOException {
		String code = withoutComments(Files.readString(BOOTSTRAP, StandardCharsets.UTF_8));
		// the module system (OO-9995): the content of the file is the mixin
		// o-rules-bootstrap, its braces are no rule
		String wrapper = "@mixin o-rules-bootstrap {";
		int open = code.indexOf(wrapper);
		int close = code.lastIndexOf('}');
		Assert.assertTrue("_bootstrap.scss has no mixin o-rules-bootstrap", open >= 0 && close > open);
		code = code.substring(0, open) + code.substring(open + wrapper.length(), close) + code.substring(close + 1);
		Assert.assertFalse("_bootstrap.scss has an own rule. Put it into the module of its component.", code.contains("{"));
	}

	/**
	 * Sass treats "_" and "-" in a name as equal: $o-o_speedometer-danger-border-color
	 * is $o-o-speedometer-danger-border-color.
	 * The variable names get "-" before the count.
	 */
	static String sassNames(String code) {
		Matcher m = SASS_NAME.matcher(code);
		StringBuilder sb = new StringBuilder();
		while (m.find()) {
			m.appendReplacement(sb, Matcher.quoteReplacement(m.group().replace('_', '-')));
		}
		m.appendTail(sb);
		return sb.toString();
	}

	// The SCSS source without block and line comments
	static String withoutComments(String scss) {
		return LINE_COMMENT.matcher(BLOCK_COMMENT.matcher(scss).replaceAll("")).replaceAll("");
	}

	/**
	 * Counts the old colour references outside and inside the markers
	 * o-color-keep. A block comment does not hold a marker. A marker holds
	 * at least one reference, a block start and end stand on own lines.
	 *
	 * @param scss The source of a module
	 * @return The references outside the markers and the marked references per reason
	 * @throws IllegalArgumentException for a marker with a wrong syntax or an unknown
	 *         reason, a nested block, a block without an end, an end without a start
	 *         or a marker without a reference
	 */
	static ColorReferences countColorReferences(String scss) {
		// The block comments keep their line breaks, so the line numbers stay
		String[] lines = BLOCK_COMMENT.matcher(scss).replaceAll(m -> m.group().replaceAll("[^\\n]", "")).split("\n", -1);
		StringBuilder outside = new StringBuilder();
		Map<String, Integer> kept = new TreeMap<>();
		StringBuilder block = null;
		String blockReason = null;
		int blockStart = 0;
		for (int i = 0; i < lines.length; i++) {
			int lineNumber = i + 1;
			int slash = lines[i].indexOf("//");
			String code = slash < 0 ? lines[i] : lines[i].substring(0, slash);
			String comment = slash < 0 ? "" : lines[i].substring(slash).strip();
			if (!KEEP_MARKER.matcher(comment).lookingAt()) {
				(block == null ? outside : block).append(code).append('\n');
				continue;
			}
			Matcher marker = KEEP_MARKER_SYNTAX.matcher(comment);
			if (!marker.matches()) {
				throw new IllegalArgumentException("line " + lineNumber + ": invalid marker \"" + comment
						+ "\". Use // o-color-keep(reason), // o-color-keep-start(reason) or // o-color-keep-end.");
			}
			String reason = marker.group(2);
			if (reason != null && !KEEP_REASONS.containsKey(reason)) {
				throw new IllegalArgumentException("line " + lineNumber + ": unknown reason \"" + reason
						+ "\". Reasons: " + new TreeSet<>(KEEP_REASONS.keySet()) + ".");
			}
			outside.append('\n');
			if (marker.group(3) != null) {
				// o-color-keep-end
				if (block == null) {
					throw new IllegalArgumentException("line " + lineNumber + ": o-color-keep-end without o-color-keep-start.");
				}
				if (!code.isBlank()) {
					throw new IllegalArgumentException("line " + lineNumber + ": o-color-keep-end must stand on its own line.");
				}
				addKept(kept, blockReason, countOldColorReferences(block.toString()), blockStart);
				block = null;
			} else if (block != null) {
				throw new IllegalArgumentException("line " + lineNumber + ": nested marker in the block of line " + blockStart
						+ ". Close the block with // o-color-keep-end first.");
			} else if (marker.group(1) != null) {
				// o-color-keep-start(reason)
				if (!code.isBlank()) {
					throw new IllegalArgumentException("line " + lineNumber + ": o-color-keep-start must stand on its own line.");
				}
				block = new StringBuilder();
				blockReason = reason;
				blockStart = lineNumber;
			} else {
				addKept(kept, reason, countOldColorReferences(code), lineNumber);
			}
		}
		if (block != null) {
			throw new IllegalArgumentException("line " + blockStart + ": o-color-keep-start(" + blockReason + ") has no o-color-keep-end.");
		}
		return new ColorReferences(countOldColorReferences(outside.toString()), kept);
	}

	private static void addKept(Map<String, Integer> kept, String reason, int count, int lineNumber) {
		if (count == 0) {
			throw new IllegalArgumentException("line " + lineNumber + ": the marker o-color-keep(" + reason
					+ ") holds no old colour reference. Remove the marker.");
		}
		kept.merge(reason, count, Integer::sum);
	}

	static int countOldColorReferences(String scss) {
		String code = sassNames(withoutComments(scss));
		int count = 0;
		for (Pattern pattern : OLD_COLOR_REFERENCES) {
			Matcher matcher = pattern.matcher(code);
			while (matcher.find()) {
				count++;
			}
		}
		if (CONFIG_COLOR_REFERENCE != null) {
			Matcher matcher = CONFIG_COLOR_REFERENCE.matcher(code);
			while (matcher.find()) {
				count++;
			}
		}
		Matcher declaration = DECLARATION.matcher(QUOTED.matcher(code).replaceAll("\"\""));
		while (declaration.find()) {
			Matcher named = NAMED_COLOR.matcher(declaration.group(1));
			while (named.find()) {
				count++;
			}
		}
		return count;
	}

	/**
	 * @return The names (with "-" for "_") of the colour variables of the theme
	 *         config that no pattern of {@link #OLD_COLOR_REFERENCES} matches
	 */
	private static Set<String> configColorVariables() {
		Map<String, List<String>> definitions = new LinkedHashMap<>();
		for (Path file : CONFIG_FILES) {
			try {
				readTopLevelDefinitions(withoutComments(Files.readString(file, StandardCharsets.UTF_8)), definitions);
			} catch (IOException e) {
				throw new IllegalStateException("Cannot read " + file, e);
			}
		}
		Set<String> maps = new TreeSet<>();
		for (Map.Entry<String, List<String>> definition : definitions.entrySet()) {
			for (String value : definition.getValue()) {
				if (value.startsWith("(") && value.contains(":") || value.startsWith("map.")) {
					maps.add(definition.getKey());
				}
			}
		}
		Set<String> colors = new TreeSet<>();
		boolean changed = true;
		while (changed) {
			changed = false;
			for (Map.Entry<String, List<String>> definition : definitions.entrySet()) {
				String name = definition.getKey();
				if (colors.contains(name) || maps.contains(name)) {
					continue;
				}
				for (String value : definition.getValue()) {
					if (isColorValue(value, colors)) {
						colors.add(name);
						changed = true;
						break;
					}
				}
			}
		}
		Set<String> unmatched = new TreeSet<>();
		for (String name : colors) {
			if (!matchesOldVariablePattern("$" + name)) {
				unmatched.add(name);
			}
		}
		return Set.copyOf(unmatched);
	}

	private static boolean isColorValue(String value, Set<String> colors) {
		String code = QUOTED.matcher(value).replaceAll("\"\"");
		if ("null".equals(code) || code.isBlank()) {
			return false;
		}
		if (CONFIG_COLOR_VALUE.matcher(code).find()) {
			return true;
		}
		Matcher reference = SASS_NAME.matcher(code);
		while (reference.find()) {
			if (colors.contains(reference.group().substring(1))) {
				return true;
			}
		}
		return false;
	}

	private static boolean matchesOldVariablePattern(String variable) {
		for (Pattern pattern : OLD_COLOR_REFERENCES) {
			Matcher m = pattern.matcher(variable);
			if (m.lookingAt() && m.end() == variable.length()) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Reads the definitions <code>$name: value;</code> outside of a block
	 * (not in a function, a mixin or a map entry), with the flags !default and
	 * !global removed. The names get "-" for "_".
	 */
	private static void readTopLevelDefinitions(String code, Map<String, List<String>> definitions) {
		int depth = 0;
		// a parameter of a function or a mixin is no definition: $background in o-a11y-color($color, $background: #fff)
		int outerParens = 0;
		for (int i = 0; i < code.length(); i++) {
			char c = code.charAt(i);
			if (c == '{') {
				depth++;
			} else if (c == '}') {
				depth--;
			} else if (c == '(') {
				outerParens++;
			} else if (c == ')') {
				outerParens--;
			} else if (c == '$' && depth == 0 && outerParens == 0 && (i == 0 || Character.isWhitespace(code.charAt(i - 1)) || code.charAt(i - 1) == ';')) {
				Matcher name = SASS_NAME.matcher(code).region(i, code.length());
				if (!name.lookingAt()) {
					continue;
				}
				int colon = name.end();
				while (colon < code.length() && Character.isWhitespace(code.charAt(colon))) {
					colon++;
				}
				if (colon >= code.length() || code.charAt(colon) != ':') {
					continue;
				}
				// the value ends at a ";" outside of parentheses
				int parens = 0;
				int end = colon + 1;
				for (; end < code.length(); end++) {
					char v = code.charAt(end);
					if (v == '(') {
						parens++;
					} else if (v == ')') {
						parens--;
					} else if ((v == ';' && parens == 0) || v == '{' || v == '}') {
						break;
					}
				}
				String value = code.substring(colon + 1, Math.min(end, code.length()))
						.replace("!default", "").replace("!global", "").strip();
				definitions.computeIfAbsent(name.group().substring(1).replace('_', '-'), k -> new ArrayList<>()).add(value);
				i = end - 1;
			}
		}
	}

	private Properties loadBaseline() throws IOException {
		Properties baseline = new Properties();
		try (InputStream in = ThemeColorRatchetTest.class.getResourceAsStream(BASELINE)) {
			Assert.assertNotNull("Missing " + BASELINE, in);
			baseline.load(in);
		}
		return baseline;
	}
}
