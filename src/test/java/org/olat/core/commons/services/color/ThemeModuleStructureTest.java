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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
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
 * Static checks of the theme SCSS on the Sass module system (OO-9995). The
 * test reads the SCSS files, it does not compile them.
 * <ul>
 * <li>A module file writes CSS only in a mixin: a stylesheet that loads it
 * gets no rule.</li>
 * <li>Every rules mixin (o-rules-*, bootstrap-rules-*, fa-rules-*) is in a
 * bundle: o-theme, o-content or o-email includes it.</li>
 * <li>The null sentinels of _config_removed.scss and the warning lists of
 * modules/_tokens.scss name the same variables.</li>
 * <li>Every variable of the configuration has !default, so a theme can set
 * it in its <code>@forward ... with (...)</code> map.</li>
 * <li>The import-only files load the core with @forward and @use, not with
 * @import.</li>
 * </ul>
 * The checks are in a class of their own and not in ThemeColorRatchetTest:
 * they check the structure of the modules, not the colours, and they need a
 * small SCSS scanner that the colour tests do not use.
 *
 * Initial date: 28 Nov 2026<br>
 * @author gnaegi, https://www.frentix.com
 */
public class ThemeModuleStructureTest {

	/** The static resources, relative to the project directory, as in ThemeColorRatchetTest */
	private static final Path STATIC = Path.of("src/main/webapp/static");
	private static final Path THEMES = STATIC.resolve("themes");
	private static final Path LIGHT = THEMES.resolve("light");
	private static final Path OPENOLAT = THEMES.resolve("openolat");

	/** The mixins that write the rules of theme.css, content.css and email.css */
	private static final List<String> BUNDLES = List.of("o-theme", "o-content", "o-email");

	private static final Pattern RULES_MIXIN = Pattern.compile("(?:o-rules|bootstrap-rules|fa-rules)-[\\w-]+");

	/**
	 * The rules mixins that no bundle includes. Each entry is an open decision.
	 * The test fails when a bundle includes an entry: then remove it here.
	 */
	private static final Map<String, String> NOT_IN_BUNDLE = Map.of(
			// light/modules/_card2brain.scss: no bundle includes it since before
			// the module system, so theme.css has no rule of it. To include it
			// changes theme.css. Open decision, not a fault of the test.
			"o-rules-card2brain", "open decision: to include it changes theme.css");

	/**
	 * Computed internal values of light/config without !default: a theme does
	 * not set them, it sets the variable that they are computed from.
	 */
	private static final Set<String> NOT_CONFIGURABLE = Set.of(
			"$o-legacy-color-defaults",
			"$o-legacy-color-values",
			"$o-brand-primary-from-theme",
			"$o-focus-color-from-input-border",
			"$o-coursesite-start-color-default",
			"$o-token-shades",
			"$o-token-values");

	/** Rules that write no CSS and can stand outside a mixin */
	private static final Set<String> NO_CSS_RULES = Set.of("@use", "@forward", "@charset", "@warn", "@debug", "@error", "@return");
	private static final Set<String> CONTROL_RULES = Set.of("@if", "@else", "@each", "@for", "@while");
	private static final Set<String> DEFINITIONS = Set.of("@mixin", "@function");

	private static final Pattern VARIABLE = Pattern.compile("\\$[\\w-]+");
	private static final Pattern DEFAULT_FLAG = Pattern.compile("!default(?![\\w-])");
	private static final Pattern MIXIN_DEFINITION = Pattern.compile("@mixin\\s+([\\w-]+)");
	private static final Pattern INCLUDE = Pattern.compile("@include\\s+(?:[\\w-]+\\.)?([\\w-]+)");
	private static final Pattern IMPORT = Pattern.compile("(?<![\\w-])@import(?![\\w-])");
	private static final Pattern QUOTED = Pattern.compile("\"([^\"]*)\"");
	private static final Pattern QUOTED_KEY = Pattern.compile("\"([^\"]*)\"\\s*:");

	private static Map<String, List<Mixin>> mixins;

	/**
	 * The module files write CSS only inside a mixin. A rule, a declaration,
	 * a loud comment (<code>/*! ... *&#47;</code>) or an <code>@include</code> of a
	 * mixin that writes CSS outside a mixin goes into every stylesheet that
	 * loads the file, and an @extend of the bundle does not reach it.
	 */
	@Test
	public void rulesOnlyInMixins() throws IOException {
		List<Path> files = new ArrayList<>();
		files.addAll(scssFiles(LIGHT.resolve("modules")));
		files.addAll(scssFiles(LIGHT));
		files.addAll(scssFiles(LIGHT.resolve("styles")));
		files.addAll(scssFiles(OPENOLAT));
		// the import-only files include the bundles where the file is
		// imported, and the entry files (theme.scss, ...) write the CSS
		files.removeIf(file -> !file.getFileName().toString().startsWith("_")
				|| file.getFileName().toString().endsWith(".import.scss"));
		Assert.assertTrue("No theme modules found: the working directory must be the project directory", files.size() > 100);

		List<String> faults = new ArrayList<>();
		for (Path file : files) {
			faults.addAll(cssOutsideMixins(read(file)));
		}
		Assert.assertTrue(faults.size() + " times CSS outside a mixin:\n" + String.join("\n", faults), faults.isEmpty());
	}

	/**
	 * Every rules mixin is in a bundle: o-theme, o-content or o-email includes
	 * it, or a mixin that one of them includes. A rules mixin in no bundle
	 * writes its rules into no CSS file.
	 */
	@Test
	public void everyRulesMixinInABundle() throws IOException {
		Map<String, List<Mixin>> all = mixins();
		for (String bundle : BUNDLES) {
			Assert.assertTrue("No mixin " + bundle + ": the bundles are in light/_modules.scss, light/_content_modules.scss and light/_email_modules.scss",
					all.containsKey(bundle));
		}
		Set<String> included = new HashSet<>();
		Deque<String> todo = new ArrayDeque<>(BUNDLES);
		while (!todo.isEmpty()) {
			String name = todo.pop();
			if (included.add(name)) {
				for (Mixin mixin : all.getOrDefault(name, List.of())) {
					todo.addAll(mixin.includes());
				}
			}
		}

		List<String> faults = new ArrayList<>();
		int rulesMixins = 0;
		for (Map.Entry<String, List<Mixin>> entry : new TreeMap<>(all).entrySet()) {
			String name = entry.getKey();
			if (!RULES_MIXIN.matcher(name).matches()) {
				continue;
			}
			rulesMixins++;
			Mixin mixin = entry.getValue().get(0);
			if (NOT_IN_BUNDLE.containsKey(name)) {
				if (included.contains(name)) {
					faults.add(mixin.scss().position(mixin.start()) + ": a bundle includes the mixin " + name
							+ " now. Remove it from NOT_IN_BUNDLE in this test.");
				}
			} else if (!included.contains(name)) {
				faults.add(mixin.scss().position(mixin.start()) + ": the mixin " + name
						+ " is in no bundle, so its rules are in no CSS file. Include it in o-theme (light/_modules.scss),"
						+ " o-content (light/_content_modules.scss) or o-email (light/_email_modules.scss),"
						+ " or in a mixin that one of them includes.");
			}
		}
		for (String name : NOT_IN_BUNDLE.keySet()) {
			if (!all.containsKey(name)) {
				faults.add("No file defines the mixin " + name + ". Remove it from NOT_IN_BUNDLE in this test.");
			}
		}
		Assert.assertTrue("No rules mixins found", rulesMixins > 100);
		Assert.assertTrue(String.join("\n", faults), faults.isEmpty());
	}

	/**
	 * light/_config_removed.scss declares a null sentinel for every removed
	 * variable that modules/_tokens.scss warns about: the lists
	 * $o-token-removed-shorthands and $o-token-removed-shorthands-renamed and
	 * the warning of $o-cn-style-border. A sentinel without a warning hides
	 * the setting of a theme. A warning without a sentinel never shows, and
	 * a theme that sets the variable in its map stops the compile.
	 */
	@Test
	public void removedVariablesMatchWarningLists() throws IOException {
		Scss removed = read(LIGHT.resolve("_config_removed.scss"));
		Scss tokens = read(LIGHT.resolve("modules/_tokens.scss"));
		List<String> faults = new ArrayList<>();

		Map<String, Integer> sentinels = new LinkedHashMap<>();
		for (Statement statement : statements(removed, 0, removed.code().length())) {
			String prelude = statement.prelude();
			Matcher name = VARIABLE.matcher(prelude);
			if (!statement.isBlock() && name.lookingAt()
					&& prelude.substring(name.end()).matches("\\s*:\\s*null\\s+!default")) {
				if (sentinels.put(name.group().substring(1), statement.start()) != null) {
					faults.add(removed.position(statement.start()) + ": " + name.group() + " is declared twice. Remove one.");
				}
			} else {
				faults.add(removed.position(statement.start()) + ": \"" + shorten(prelude)
						+ "\" is no null sentinel. The file holds only \"$name: null !default;\".");
			}
		}

		// name of the variable without "$" -> source of the warning
		Map<String, String> warned = new LinkedHashMap<>();
		Statement shorthands = topLevelAssignment(tokens, "$o-token-removed-shorthands");
		Statement renamed = topLevelAssignment(tokens, "$o-token-removed-shorthands-renamed");
		Statement cnStyleBorder = null;
		for (Statement statement : statements(tokens, 0, tokens.code().length())) {
			if (statement.isBlock() && statement.prelude().matches("@if\\s+\\$o-cn-style-border\\s*!=\\s*null")) {
				cnStyleBorder = statement;
			}
		}
		Assert.assertNotNull("No $o-token-removed-shorthands in modules/_tokens.scss. Adapt this test to the new warning.", shorthands);
		Assert.assertNotNull("No $o-token-removed-shorthands-renamed in modules/_tokens.scss. Adapt this test to the new warning.", renamed);
		Assert.assertNotNull("No warning \"@if $o-cn-style-border != null\" in modules/_tokens.scss. Adapt this test to the new warning.", cnStyleBorder);
		addWarned(warned, faults, tokens, shorthands, QUOTED);
		addWarned(warned, faults, tokens, renamed, QUOTED_KEY);
		warned.put("o-cn-style-border", tokens.position(cnStyleBorder.start()));

		for (Map.Entry<String, String> entry : warned.entrySet()) {
			if (!sentinels.containsKey(entry.getKey())) {
				faults.add(removed.file() + ": no null sentinel for $" + entry.getKey() + ", which the warning at "
						+ entry.getValue() + " names. Add \"$" + entry.getKey() + ": null !default;\".");
			}
		}
		for (Map.Entry<String, Integer> entry : sentinels.entrySet()) {
			if (!warned.containsKey(entry.getKey())) {
				faults.add(removed.position(entry.getValue()) + ": $" + entry.getKey()
						+ " is in no warning list of modules/_tokens.scss. Add it to $o-token-removed-shorthands"
						+ " or $o-token-removed-shorthands-renamed, or remove the sentinel.");
			}
		}
		Assert.assertTrue(String.join("\n", faults), faults.isEmpty());
	}

	/**
	 * Every variable of light/config and of the OpenOLAT theme config has
	 * !default. A theme sets a variable in its
	 * <code>@forward ... with (...)</code> map, and Dart Sass stops the compile
	 * for a variable without !default ("This variable was not declared with
	 * !default in the @used module"). In a <code>@forward ... with (...)</code>
	 * map of the core, every value has !default, so a theme on top can change
	 * it. Exceptions: the computed internal values of {@link #NOT_CONFIGURABLE}.
	 */
	@Test
	public void configVariablesHaveDefault() throws IOException {
		List<Path> files = new ArrayList<>(scssFiles(LIGHT));
		files.removeIf(file -> !file.getFileName().toString().startsWith("_config_"));
		Assert.assertTrue("No light/_config_*.scss found", files.size() >= 4);
		files.add(OPENOLAT.resolve("_openolat_config.scss"));
		files.add(LIGHT.resolve("styles/_square_config.scss"));

		List<String> faults = new ArrayList<>();
		Set<String> notConfigurableFound = new HashSet<>();
		for (Path file : files) {
			faults.addAll(variablesWithoutDefault(read(file), notConfigurableFound));
		}
		for (String name : NOT_CONFIGURABLE) {
			if (!notConfigurableFound.contains(name)) {
				faults.add(name + " is in NOT_CONFIGURABLE, but no config file assigns it without !default."
						+ " Remove it from NOT_CONFIGURABLE in this test.");
			}
		}
		Assert.assertTrue(String.join("\n", faults), faults.isEmpty());
	}

	/**
	 * The import-only files (*.import.scss) of the light theme, its styles and
	 * the OpenOLAT theme load the core with @forward and @use. An @import
	 * there gives a theme with @import deprecation warnings for core files.
	 */
	@Test
	public void importOnlyFilesUseNoImport() throws IOException {
		List<Path> files = new ArrayList<>();
		files.addAll(scssFiles(LIGHT));
		files.addAll(scssFiles(LIGHT.resolve("styles")));
		files.addAll(scssFiles(OPENOLAT));
		files.removeIf(file -> !file.getFileName().toString().endsWith(".import.scss"));
		Assert.assertTrue("No import-only files found", files.size() >= 9);

		List<String> faults = new ArrayList<>();
		for (Path file : files) {
			Scss scss = read(file);
			Matcher m = IMPORT.matcher(scss.code());
			while (m.find()) {
				faults.add(scss.position(m.start()) + ": @import in an import-only file gives deprecation warnings"
						+ " for core files. Load the file with @forward (configuration, variables, functions, mixins)"
						+ " and @use (rules), as light/_theme.import.scss does.");
			}
		}
		Assert.assertTrue(String.join("\n", faults), faults.isEmpty());
	}

	/**
	 * The checks find a fault in a small source: the scanner skips comments,
	 * strings, interpolations and unquoted URLs.
	 */
	@Test
	public void scannerFindsFaults() {
		Scss module = new Scss(Path.of("_test.scss"), """
				@use "sass:map";
				// .comment { color: red; }
				/* .comment { color: red; } */
				$o-test: "{ ; }" !default;
				@mixin o-rules-test {
					.o_#{$o-test} { background: url(http://example.com/a.png); }
				}
				@if $o-test { @warn "a { b }"; }
				.o_outside { color: red; }
				@include o-rules-test;
				@if $o-test { .o_in_control { color: red; } }
				/*! loud */
				""");
		List<String> faults = cssOutsideMixins(module);
		Assert.assertEquals(String.join("\n", faults), 4, faults.size());
		Assert.assertTrue(faults.get(0), faults.get(0).startsWith("_test.scss:9:"));
		Assert.assertTrue(faults.get(1), faults.get(1).startsWith("_test.scss:10:"));
		Assert.assertTrue(faults.get(2), faults.get(2).startsWith("_test.scss:11:"));
		Assert.assertTrue(faults.get(3), faults.get(3).startsWith("_test.scss:12:"));

		Scss config = new Scss(Path.of("_config_test.scss"), """
				$o-a: 1px !default;
				$o-b: 2px;
				@forward "light/config" with (
					$brand-primary: #aa0000 !default,
					$link-color: map.get((a: 1, b: 2), a),
				);
				""");
		List<String> missing = variablesWithoutDefault(config, new HashSet<>());
		Assert.assertEquals(String.join("\n", missing), 2, missing.size());
		Assert.assertTrue(missing.get(0), missing.get(0).startsWith("_config_test.scss:2: $o-b "));
		Assert.assertTrue(missing.get(1), missing.get(1).startsWith("_config_test.scss:5: $link-color "));
	}

	/**
	 * @return The faults of the CSS that the file writes outside a mixin
	 */
	private static List<String> cssOutsideMixins(Scss scss) {
		// the faults by offset, in the order of the file
		Map<Integer, String> faults = new TreeMap<>();
		List<int[]> definitions = new ArrayList<>();
		cssOutsideMixins(scss, 0, scss.code().length(), definitions, faults);
		for (int loud : scss.loudComments()) {
			if (definitions.stream().noneMatch(range -> range[0] <= loud && loud < range[1])) {
				faults.put(loud, scss.position(loud) + ": the loud comment /*! outside a mixin goes into every stylesheet"
						+ " that loads the file. Move it into the mixin o-rules-* of the file, or use /* or //.");
			}
		}
		return new ArrayList<>(faults.values());
	}

	private static void cssOutsideMixins(Scss scss, int from, int to, List<int[]> definitions, Map<Integer, String> faults) {
		for (Statement statement : statements(scss, from, to)) {
			String head = statement.head();
			String what;
			if (statement.isBlock()) {
				if (DEFINITIONS.contains(head)) {
					definitions.add(new int[] { statement.bodyStart(), statement.bodyEnd() });
					continue;
				}
				if (CONTROL_RULES.contains(head)) {
					cssOutsideMixins(scss, statement.bodyStart(), statement.bodyEnd(), definitions, faults);
					continue;
				}
				what = "the rule \"" + shorten(statement.prelude()) + " {...}\"";
			} else if (head.startsWith("$") || NO_CSS_RULES.contains(head)) {
				continue;
			} else if ("@include".equals(head)) {
				String mixin = includedMixin(statement.prelude());
				if (!writesCss(mixin, new HashSet<>())) {
					continue;
				}
				what = "\"@include " + mixin + "\" (a mixin that writes CSS, or that the test cannot find)";
			} else {
				what = "\"" + shorten(statement.prelude()) + "\"";
			}
			faults.put(statement.start(), scss.position(statement.start()) + ": " + what + " outside a mixin goes into every stylesheet that"
					+ " loads the file. Move it into the mixin o-rules-* of the file (module pattern, themes.README).");
		}
	}

	/**
	 * @return true if the mixin writes CSS, or if no theme file defines it
	 */
	private static boolean writesCss(String name, Set<String> visiting) {
		if (!visiting.add(name)) {
			return false;
		}
		List<Mixin> definitions;
		try {
			definitions = mixins().get(name);
		} catch (IOException e) {
			throw new AssertionError("Cannot read the theme files", e);
		}
		if (definitions == null) {
			return true;
		}
		for (Mixin mixin : definitions) {
			if (bodyWritesCss(mixin.scss(), mixin.bodyStart(), mixin.bodyEnd(), visiting)) {
				return true;
			}
		}
		return false;
	}

	private static boolean bodyWritesCss(Scss scss, int from, int to, Set<String> visiting) {
		if (scss.loudComments().stream().anyMatch(loud -> from <= loud && loud < to)) {
			return true;
		}
		for (Statement statement : statements(scss, from, to)) {
			String head = statement.head();
			if (statement.isBlock()) {
				if (!CONTROL_RULES.contains(head) || bodyWritesCss(scss, statement.bodyStart(), statement.bodyEnd(), visiting)) {
					return true;
				}
			} else if ("@include".equals(head)) {
				if (writesCss(includedMixin(statement.prelude()), visiting)) {
					return true;
				}
			} else if (!head.startsWith("$") && !NO_CSS_RULES.contains(head)) {
				// a declaration, @content, @extend
				return true;
			}
		}
		return false;
	}

	private static String includedMixin(String prelude) {
		Matcher m = INCLUDE.matcher(prelude);
		return m.lookingAt() ? sassName(m.group(1)) : prelude;
	}

	/**
	 * @param notConfigurable Collects the names of NOT_CONFIGURABLE that the file assigns without !default
	 * @return The faults of the variables without !default
	 */
	private static List<String> variablesWithoutDefault(Scss scss, Set<String> notConfigurable) {
		List<String> faults = new ArrayList<>();
		String fix = " has no !default, so a theme cannot set it: Dart Sass stops the compile (\"This variable was"
				+ " not declared with !default in the @used module\"). Add !default, or add the name to"
				+ " NOT_CONFIGURABLE in this test if the value is computed and no theme sets it.";
		for (Statement statement : statements(scss, 0, scss.code().length())) {
			String prelude = statement.prelude();
			Matcher name = VARIABLE.matcher(prelude);
			if (statement.isBlock()) {
				continue;
			}
			if (name.lookingAt()) {
				if (!DEFAULT_FLAG.matcher(prelude).find()) {
					if (NOT_CONFIGURABLE.contains(name.group())) {
						notConfigurable.add(name.group());
					} else {
						faults.add(scss.position(statement.start()) + ": " + name.group() + fix);
					}
				}
			} else if ("@forward".equals(statement.head())) {
				for (int[] entry : forwardConfiguration(scss, statement)) {
					String value = scss.code().substring(entry[0], entry[1]);
					Matcher entryName = VARIABLE.matcher(value);
					if (entryName.lookingAt() && !DEFAULT_FLAG.matcher(value).find()) {
						faults.add(scss.position(entry[0]) + ": " + entryName.group() + " in the @forward ... with (...) map" + fix);
					}
				}
			}
		}
		return faults;
	}

	/**
	 * @return The offsets [start, end) of the entries of the map of "@forward ... with (...)"
	 */
	private static List<int[]> forwardConfiguration(Scss scss, Statement statement) {
		List<int[]> entries = new ArrayList<>();
		String code = scss.code();
		Matcher with = Pattern.compile("\\swith\\s*\\(").matcher(code);
		with.region(statement.start(), statement.end());
		if (!with.find()) {
			return entries;
		}
		int depth = 0;
		int entryStart = with.end();
		for (int i = with.end(); i < statement.end(); i++) {
			char c = code.charAt(i);
			if (c == '(') {
				depth++;
			} else if ((c == ',' && depth == 0) || (c == ')' && depth == 0)) {
				int start = skipSpace(code, entryStart, i);
				if (start < i) {
					entries.add(new int[] { start, i });
				}
				entryStart = i + 1;
				if (c == ')') {
					break;
				}
			} else if (c == ')') {
				depth--;
			}
		}
		return entries;
	}

	private static Statement topLevelAssignment(Scss scss, String variable) {
		for (Statement statement : statements(scss, 0, scss.code().length())) {
			Matcher name = VARIABLE.matcher(statement.prelude());
			if (!statement.isBlock() && name.lookingAt() && name.group().equals(variable)) {
				return statement;
			}
		}
		return null;
	}

	private static void addWarned(Map<String, String> warned, List<String> faults, Scss scss, Statement list, Pattern pattern) {
		// the strings are blank in the code: read them in the source
		Matcher m = pattern.matcher(scss.source());
		m.region(list.start(), list.end());
		String position = scss.position(list.start());
		while (m.find()) {
			if (warned.put(m.group(1), position) != null) {
				faults.add(position + ": $" + m.group(1) + " is twice in the warning lists. Remove one.");
			}
		}
	}

	// ---- the SCSS scanner ----

	/**
	 * The mixins of the light theme, the OpenOLAT theme, Bootstrap and Font
	 * Awesome by name.
	 */
	private static synchronized Map<String, List<Mixin>> mixins() throws IOException {
		if (mixins == null) {
			Map<String, List<Mixin>> all = new HashMap<>();
			List<Path> files = new ArrayList<>();
			for (Path dir : List.of(LIGHT, OPENOLAT, STATIC.resolve("bootstrap/stylesheets"), STATIC.resolve("font-awesome/scss"))) {
				try (Stream<Path> walk = Files.walk(dir)) {
					walk.filter(file -> file.getFileName().toString().endsWith(".scss")).sorted().forEach(files::add);
				}
			}
			for (Path file : files) {
				Scss scss = read(file);
				Matcher m = MIXIN_DEFINITION.matcher(scss.code());
				while (m.find()) {
					int open = scss.code().indexOf('{', m.end());
					int close = matchingBrace(scss, open);
					Set<String> includes = new HashSet<>();
					Matcher include = INCLUDE.matcher(scss.code());
					include.region(open + 1, close);
					while (include.find()) {
						includes.add(sassName(include.group(1)));
					}
					String name = sassName(m.group(1));
					all.computeIfAbsent(name, n -> new ArrayList<>()).add(new Mixin(scss, name, m.start(), open + 1, close, includes));
				}
			}
			mixins = all;
		}
		return mixins;
	}

	/**
	 * The statements of one block level, in their order.
	 */
	private static List<Statement> statements(Scss scss, int from, int to) {
		String code = scss.code();
		List<Statement> list = new ArrayList<>();
		int start = from;
		int paren = 0;
		for (int i = from; i < to; i++) {
			char c = code.charAt(i);
			if (c == '(') {
				paren++;
			} else if (c == ')') {
				paren--;
			} else if (paren == 0 && c == ';') {
				addStatement(list, code, start, i, -1, -1, i + 1);
				start = i + 1;
			} else if (paren == 0 && c == '{') {
				int close = matchingBrace(scss, i);
				addStatement(list, code, start, i, i + 1, close, close + 1);
				i = close;
				start = close + 1;
			} else if (paren == 0 && c == '}') {
				throw new AssertionError(scss.position(i) + ": \"}\" without \"{\"");
			}
		}
		addStatement(list, code, start, to, -1, -1, to);
		return list;
	}

	private static void addStatement(List<Statement> list, String code, int start, int preludeEnd, int bodyStart, int bodyEnd, int end) {
		int s = skipSpace(code, start, preludeEnd);
		String prelude = code.substring(s, preludeEnd).strip();
		if (!prelude.isEmpty() || bodyStart >= 0) {
			list.add(new Statement(prelude, s, bodyStart, bodyEnd, end));
		}
	}

	private static int matchingBrace(Scss scss, int open) {
		String code = scss.code();
		int depth = 0;
		for (int i = open; i < code.length(); i++) {
			char c = code.charAt(i);
			if (c == '{') {
				depth++;
			} else if (c == '}' && --depth == 0) {
				return i;
			}
		}
		throw new AssertionError(scss.position(open) + ": \"{\" without \"}\"");
	}

	private static int skipSpace(String code, int from, int to) {
		int i = from;
		while (i < to && Character.isWhitespace(code.charAt(i))) {
			i++;
		}
		return i;
	}

	private static Scss read(Path file) throws IOException {
		return new Scss(file, Files.readString(file, StandardCharsets.UTF_8));
	}

	private static List<Path> scssFiles(Path dir) throws IOException {
		try (Stream<Path> list = Files.list(dir)) {
			return list.filter(file -> file.getFileName().toString().endsWith(".scss")).sorted().toList();
		}
	}

	/** Sass treats "_" and "-" in a name as equal */
	private static String sassName(String name) {
		return name.replace('_', '-');
	}

	private static String shorten(String text) {
		String line = text.replaceAll("\\s+", " ");
		return line.length() > 60 ? line.substring(0, 57) + "..." : line;
	}

	/**
	 * Replaces comments, the content of strings, interpolations #{...} and
	 * unquoted url(...) with spaces. The line breaks stay, so an offset in
	 * the code is the same offset in the source.
	 *
	 * @param loudComments Collects the offsets of the comments /*!
	 */
	static String mask(String source, List<Integer> loudComments) {
		char[] code = source.toCharArray();
		int n = code.length;
		int i = 0;
		while (i < n) {
			char c = source.charAt(i);
			int end;
			if (source.startsWith("//", i)) {
				end = source.indexOf('\n', i);
				end = end < 0 ? n : end;
				blank(code, i, end);
			} else if (source.startsWith("/*", i)) {
				if (source.startsWith("/*!", i)) {
					loudComments.add(i);
				}
				end = source.indexOf("*/", i + 2);
				end = end < 0 ? n : end + 2;
				blank(code, i, end);
			} else if (c == '"' || c == '\'') {
				end = endOfString(source, i) + 1;
				blank(code, i + 1, end - 1);
			} else if (source.startsWith("#{", i)) {
				end = endOfInterpolation(source, i) + 1;
				blank(code, i, end);
			} else if (source.startsWith("url(", i) && (i == 0 || !isNameChar(source.charAt(i - 1))) && !isQuoted(source, i + 4)) {
				end = source.indexOf(')', i);
				end = end < 0 ? n : end;
				blank(code, i + 4, end);
			} else {
				end = i + 1;
			}
			i = Math.max(end, i + 1);
		}
		return new String(code);
	}

	private static boolean isNameChar(char c) {
		return Character.isLetterOrDigit(c) || c == '-' || c == '_';
	}

	// true if the first character after the spaces is a quote
	private static boolean isQuoted(String source, int from) {
		int i = skipSpace(source, from, source.length());
		return i < source.length() && (source.charAt(i) == '"' || source.charAt(i) == '\'');
	}

	private static int endOfString(String source, int start) {
		char quote = source.charAt(start);
		int i = start + 1;
		while (i < source.length() && source.charAt(i) != quote) {
			i += source.charAt(i) == '\\' ? 2 : 1;
		}
		return Math.min(i, source.length() - 1);
	}

	private static int endOfInterpolation(String source, int start) {
		int depth = 0;
		for (int i = start + 1; i < source.length(); i++) {
			char c = source.charAt(i);
			if (c == '{') {
				depth++;
			} else if (c == '}' && --depth == 0) {
				return i;
			} else if (c == '"' || c == '\'') {
				i = endOfString(source, i);
			}
		}
		return source.length() - 1;
	}

	private static void blank(char[] code, int from, int to) {
		for (int i = from; i < to && i < code.length; i++) {
			if (code[i] != '\n') {
				code[i] = ' ';
			}
		}
	}

	/**
	 * An SCSS file: the source and the code without comments, strings and
	 * interpolations (see {@link ThemeModuleStructureTest#mask(String, List)}).
	 */
	record Scss(Path file, String source, String code, List<Integer> loudComments) {

		Scss(Path file, String source) {
			this(file, source, new ArrayList<>());
		}

		private Scss(Path file, String source, List<Integer> loudComments) {
			this(file, source, mask(source, loudComments), loudComments);
		}

		/**
		 * @return file:line of the offset
		 */
		String position(int offset) {
			int line = 1;
			for (int i = 0; i < offset && i < source.length(); i++) {
				if (source.charAt(i) == '\n') {
					line++;
				}
			}
			return file.toString().replace('\\', '/') + ":" + line;
		}
	}

	/**
	 * A statement: a prelude with ";" or with a block {...}.
	 *
	 * @param start The offset of the prelude
	 * @param bodyStart The offset after "{", -1 without a block
	 * @param bodyEnd The offset of "}", -1 without a block
	 * @param end The offset after the statement
	 */
	record Statement(String prelude, int start, int bodyStart, int bodyEnd, int end) {

		boolean isBlock() {
			return bodyStart >= 0;
		}

		/** The first word: "$name", "@include", "@if", a selector */
		String head() {
			String[] words = prelude.split("[\\s(:;]", 2);
			return prelude.startsWith("$") ? "$" : words[0];
		}
	}

	record Mixin(Scss scss, String name, int start, int bodyStart, int bodyEnd, Set<String> includes) {
		//
	}
}
