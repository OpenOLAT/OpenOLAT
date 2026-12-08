# OpenOlat Frontend Architecture Reference

**Release:** OpenOlat 21.2.0 | **Last updated:** 2026-12-08 | **Companion pages:** `doc/openolat-frontend.html` (visual version with diagrams), `doc/component-library/index.html` (live component examples)

This Markdown file and the HTML version have the same 37 chapters with the same numbering and headings. The HTML version adds the SVG diagrams; the Markdown names them with their caption.

Markers: `**New in 21.2.0**` under a heading and `**New in 21.2.0:**` / `**Changed in 21.2.0:**` at the start of a paragraph flag elements and behaviour that came with release 21.2.0, for example the colour system of the epic OO-9989 and the focus and ARIA changes of OO-9603. The 21.1.0 markers of the previous release stay. Changes that shipped in a 21.0.x or 21.1.x update have no marker. Chapter 37 lists what a client theme must change for the colour system.

## 1. Architecture Overview

OpenOlat uses a **server-centric** UI architecture where all state lives on the server. The browser receives pre-rendered HTML fragments via AJAX. There is no client-side framework.

*Figure 1: OpenOlat frontend technology stack showing browser layer (CSS/JS) and server layer (rendering + controllers) (diagram in the HTML version)*

> **Key principle:** No business logic during the render phase. All DB access and service calls must complete before rendering begins. Controllers update state and mark components dirty; renderers only generate HTML.

## 2. Rendering Pipeline

*Figure 2: AJAX request-response cycle showing the full rendering pipeline from user action to DOM update (diagram in the HTML version)*

Every renderable component gets a unique DOM ID: `o_c{dispatchID}`. The server returns JSON commands instructing the browser which DOM elements to replace. Only **dirty** (changed) components are re-rendered, minimizing bandwidth.

## 3. Theme Structure

The theme system is built on **Bootstrap 3.4.1** (SASS version) with about 120 OpenOlat SCSS module files in `light/modules/` (the mixin `o-theme` in `_modules.scss` includes the rules of 112 of them). The `light` theme is the base; all custom themes derive from it. The themes use the Sass module system (`@use`, `@forward`, chapter 4).

*Figure 3: Theme inheritance model: Bootstrap feeds into the Light base theme, which is extended by the OpenOlat default theme and many client themes (diagram in the HTML version)*

Directory layout:

```
src/main/webapp/static/
├── bootstrap/                       # Bootstrap 3.4.1 (SASS version)
│   ├── stylesheets/bootstrap/       # Bootstrap SCSS partials (_variables.scss, _mixins.scss, ...)
│   └── OO_bootstrap_version         # "3.4.1"
├── themes/
│   ├── themes.README                # Theming guide
│   ├── compiletheme.sh              # Dart Sass compile script
│   ├── light/                       # BASE THEME (do not modify)
│   │   ├── theme.scss               # Main entry point → theme.css (@include o-theme)
│   │   ├── content.scss             # iFrame content → content.css (@include o-content)
│   │   ├── email.scss               # Email styles → email.css (@include o-email)
│   │   ├── oo-docs.scss             # Icon bundle for the user manual → oo-docs.css
│   │   ├── _config.scss             # Public module light/config: forwards all variables, functions, mixins
│   │   ├── _variables.scss          # All variables and functions in the order of their definitions
│   │   ├── _config_base.scss        # Variables 1/3: Bootstrap values on the neutral scale, $brand-primary
│   │   ├── _config_bootstrap.scss   # Variables 2/3: Bootstrap values on the brand ramp
│   │   ├── _config_modules.scss     # Variables 3/3: OpenOlat module variables (~1700 lines)
│   │   ├── _config_removed.scss     # Removed variables, declared null (compile warning)
│   │   ├── _functions.scss          # a11y functions: luminance, contrast
│   │   ├── _functions_lightness.scss # o-lighter(), o-darker()
│   │   ├── _modules.scss            # Mixin o-theme: the rules of theme.css in their order
│   │   ├── _content_modules.scss    # Mixin o-content: the rules of content.css
│   │   ├── _email_modules.scss      # Mixin o-email: the rules of email.css
│   │   ├── _patches.scss            # Last rules of theme.css
│   │   ├── _*.import.scss           # Import-only files for themes with @import
│   │   ├── modules/                 # ~120 SCSS partials, rules in mixins o-rules-{module} (_form.scss, _table.scss, ...)
│   │   ├── styles/                  # Optional variants: _square_config.scss, _square_theme.scss, _realistic.scss
│   │   ├── images/  fonts/  meta/   # Images, icon fonts, favicon and app icons
│   └── openolat/                    # DEFAULT DERIVED THEME
│       ├── theme.scss               # @use fonts → openolat_config → light/modules → openolat_theme; @include o-theme, openolat-theme
│       ├── _openolat_config.scss    # 10 colours $o-brand-* and @forward "light/config" with (...): 32 entries, all !default
│       ├── _openolat_theme.scss     # Mixin openolat-theme: rule overrides (logo, login page)
│       ├── _openolat_content.scss   # Mixin openolat-content: content CSS overrides
│       ├── _openolat_email.scss     # Mixin openolat-email: email CSS overrides
│       ├── _*.import.scss           # Import-only files for themes with @import "openolat/theme"
│       ├── fonts/  images/          # Roboto, logos, backgrounds
│       └── theme.js                 # Theme-specific JavaScript
```

### 3.1 Three CSS Output Files

| File | Purpose | Included Where |
|---|---|---|
| `theme.css` | Main application styles | Every OpenOlat page |
| `content.css` | Learning content in iFrames | Single pages, SCORM, CP iframes |
| `email.css` | Email notification styles | Inlined in email HTML |
| `oo-docs.css` | Icon classes and icon fonts only (`light/oo-docs.scss`) | Copied into the user manual (OpenOLAT-docs), so the manual shows the same icons as the application |

`compiletheme.sh` compiles every non-partial `.scss` file in a theme folder, so `oo-docs.css` is built together with `theme.css` for `light`. `oo-docs.scss` loads `light/config` and includes the rule mixins of `modules/icons`, `modules/palette_vars` and `modules/tokens` (`_icons.scss` reads tokens), and loads the fonts from a sibling `fonts/` folder.

## 4. Compilation Pipeline

**Changed in 21.2.0:** The themes use the Sass module system (OO-9995). A custom theme configures the light theme with the module `light/config` **first**, then includes the rules of the light theme and its own rules into one stylesheet:

```
theme.scss (entry point for a custom theme)
  @use "fonts/fonts"
  @use "mytheme_config"          // @forward "light/config" with ($brand-primary: ..., ...)
    light/config                 // _config.scss, the public module
      _variables.scss            // functions, palette, palette_neutral, config_base, palette_theme,
                                 // functions_scale, config_bootstrap, bootstrap/variables,
                                 // config_modules, config_removed, Font Awesome functions + variables
      Bootstrap mixins           // without the 11 mixins that OpenOlat replaces
      modules/_focus, _button_variant, _state_variant, Font Awesome mixins, modules/_mixins
  @use "light/modules" as *      // _modules.scss: loads the module files, defines the mixin o-theme
  @use "mytheme_theme" as *      // @use "light/config" as *; @mixin mytheme-theme { ... }
  @include o-theme               // the rules of theme.css: o-rules-bootstrap, o-rules-modal, ... o-rules-patches
  @include mytheme-theme         // the rules of the theme, after the light rules
```

- An entry of the configuration map replaces the `!default` value of the variable in `light/config`. The first file of `_variables.scss` that declares a variable takes the configured value; a later `!default` declaration keeps it.
- An `@extend` reaches only the CSS of the stylesheet itself and of its upstream modules (`@use`). Every module file therefore holds its rules in a mixin and writes no CSS when it is loaded: `o-rules-<module>` (`light/modules/`), `bootstrap-rules-<partial>` (Bootstrap partials), `fa-rules-<partial>` (Font Awesome partials). The bundles include them in their order: `o-theme` (`light/_modules.scss`, `theme.css`), `o-content` (`light/_content_modules.scss`, `content.css`), `o-email` (`light/_email_modules.scss`, `email.css`). The theme includes its own mixins after the bundle, in the same stylesheet, so the `@extend` rules of the light theme reach them.
- Include order: `o-theme`, `o-square-theme` (`light/styles/square_theme`), `o-realistic` (`light/styles/realistic`), the mixins of the theme. For the square style the config forwards `light/styles/square_config` in place of `light/config`.
- A new core module: `light/modules/_<name>.scss` with `@use "../config" as *;` and `@mixin o-rules-<name> { ... }`. `light/_modules.scss` loads it with `@use` and includes the mixin in `o-theme` at the place of its rules; for `content.css` the same in `_content_modules.scss` and `o-content`. A new variable goes into `_config_modules.scss` with `!default`.
- Null sentinels: in a module every `!default` variable exists, so `meta.global-variable-exists()` cannot tell whether the theme config set it. `$brand-primary`, `$input-border-focus`, the 16 old state colours and the 36 removed variables of `_config_removed.scss` are declared `null !default`, and the core compares them with `null`.
- Every variable of `_config_base.scss`, `_config_bootstrap.scss` and `_config_modules.scss` that a theme can set has `!default`. 7 values that `light/config` calculates have no `!default` and are not configurable: `$o-legacy-color-defaults`, `$o-legacy-color-values`, `$o-brand-primary-from-theme` (`_config_base.scss`), `$o-focus-color-from-input-border` (`_config_bootstrap.scss`), `$o-coursesite-start-color-default`, `$o-token-shades`, `$o-token-values` (`_config_modules.scss`). A map entry for one of them stops the compile ("This variable was not declared with !default in the @used module").
- The `openolat` theme follows the pattern of a custom theme: `theme.scss` loads `openolat_config`, `light/modules` and `openolat_theme`, then `@include o-theme` and `@include openolat-theme` (content: `o-content`, `openolat-content`; email: `o-email`, `openolat-email`). The 10 colours `$o-brand-*` and the 32 map entries of `_openolat_config.scss` have `!default`, so a theme on top of `openolat` can set them (chapter 7).
- A theme with `@import "light/theme"` compiles with the same CSS through the import-only files `light/_theme.import.scss`, `_content.import.scss`, `_email.import.scss`, `styles/_square_config.import.scss`, `styles/_square_theme.import.scss`, `styles/_realistic.import.scss` and `openolat/_theme.import.scss`, `_content.import.scss`, `_email.import.scss`. The import-only files use `@use` and `@forward`. Dart Sass then prints the deprecation warnings of the theme's own files; the light and openolat themes print none. Dart Sass 3.0 removes `@import` and the global functions (`darken()`, `lighten()`): migrate the theme before.
- With `@import "openolat/theme"` (also `openolat/content`, `openolat/email`), a global variable that the theme config sets before the import also configures `_openolat_config.scss`: the value of the theme wins over the value of the openolat theme. Up to 21.1 the openolat value replaced it, and the value of the theme had no effect.

Compile: `./compiletheme.sh mytheme` (requires Dart Sass ≥ 1.97.1; the committed core CSS and the client themes are compiled with 1.108.2, the reference version `SASS_REF_VERSION`; the script warns on another version). `./compiletheme.sh -c <themes dir>` hides the table style contrast warnings of client themes (26.5). The script runs sass with `--load-path light` and `--no-error-css`. A failed compile prints `FAILED (exit N): <theme>`, and the script writes back the CSS files of before (not in watch mode, `-w`). The script exits with 0 when all themes compile, else with the exit code of the last failed compile. The rules for a custom theme: `themes.README`, sections "The Sass module system", "Themes with @import" and "Creating a custom theme".

## 5. Variables & Config

Variables with `!default` in the files of `light/config` take the value of the theme config when the config sets one. A custom theme sets them as entries of the configuration map `@forward "light/config" with (...)` (chapter 7).

```
// Bootstrap variables (no prefix)
$brand-primary           : #2E6BBF;
$font-size-base          : 14px;
$btn-default-bg          : #fff;

// OpenOlat variables ($o- prefix)
$o-navbar-height         : $navbar-height;
$o-toolbar-bg-color      : $navbar-default-bg;
$o-tree-link-color       : $navbar-default-link-color;
```

All OpenOlat-specific variables use the `$o-` prefix. Bootstrap variables are unprefixed. The variables are in three files, organized by component; `light/config` forwards all of them:

| Category | File | Example Variables |
|---|---|---|
| Bootstrap overrides | `_config_base.scss` (neutral scale), `_config_bootstrap.scss` (brand ramp) | `$btn-default-bg`, `$input-border`, `$text-color` |
| Brand colour | `_config_base.scss` | `$brand-primary` (null sentinel, default `#2E6BBF`), `$o-tokens` |
| Status colours | none | `$o-states` in `_palette.scss`, `$o-state-wiring` in `modules/_states.scss` (chapter 26) |
| Brand colors | `_config_base.scss` (null sentinels), `_config_bootstrap.scss` (defaults) | `$brand-info`, `$brand-warning`, `$brand-danger` |
| Focus and selection | `_config_bootstrap.scss` | `$o-focus-color`, `$o-selection-step`, `$o-selection-hover-step` |
| Page layout | `_config_modules.scss` | `$o-page-width-max`, `$o-main-*-bg` |
| Navbar | `_config_modules.scss` | `$o-navbar-height`, `$o-navbar-bg`, `$o-navbar-link-*` |
| Toolbar | `_config_modules.scss` | `$o-toolbar-bg-color`, `$o-toolbar-breadcrumb-*` |
| Forms | `_config_modules.scss` | `$o-radio-card-*` |
| Tree menu | `_config_modules.scss` | `$o-tree-link-*`, `$o-tree-padding-*` |
| Course | `_config_modules.scss` | `$o-course-state-*`, `$o-lp-*` (learning path) |
| QTI Assessment | `_config_modules.scss` | `$o-qti-status-*`, `$o-qti-menu-*` |
| Content Editor | `_config_modules.scss` | `$o-editor-*`, `$o-ce-padding-*` |
| Email | `_config_modules.scss` | `$o-email-brand`, `$o-email-btn-*`, `$o-email-todo-done-*` |
| Fact sheet **(New in 21.1.0)** | `_config_modules.scss` | `$o-fact-sheet-*`, `$o-fact-*` (padding 20px, title 18px, icon 32px, `$o-fact-min-width: 320px`) |
| Removed variables | `_config_removed.scss` | `$o-card-border`, `$o-cn-style-border` and 34 more, declared null: a config that sets one gets a compile warning |

Where chapters 26 and 36 name `_config.scss` as the place of a variable or function, they mean the module `light/config`: the definition is in one of the files of this table or in `_functions.scss`.

Button and field borders use two tokens: `$btn-default-border` (`o-neutral(500)`, `#657286`) and `$btn-default-hover-border` (`o-neutral(500)`) for buttons and dropdown toggles, `$input-border` (`o-neutral(250)`, `#D0D5DD`) for text fields, radio cards, tag selection and the toolbar nav. Ghost buttons use the link colour `var(--o-link)` with a transparent hover background. `$o-font-size-section-title` (about 18px) sets the size of section headings.

## 6. Accessibility Functions

`_functions.scss` provides built-in WCAG contrast checking used throughout the config:

```
// Calculate relative luminance (0=black, 1=white)
@function luminance($color) { ... }

// Calculate contrast ratio (returns float, 4.5+ = WCAG AA)
@function contrast($color1, $color2) { ... }

// Auto-adjust color for WCAG 4.5:1 contrast
@function o-a11y-color($color, $background, $targetRatio: 4.5) { ... }

// Usage in config:
$btn-primary-color: o-a11y-color(#fff, $btn-primary-bg);

// The background with the lowest luminance: a colour that must keep its contrast
// on all of them is adjusted against it (OO-10043)
@function o-darkest-color($colors...) { ... }

// The fill of a state: $bg darker (or lighter) by $amount; a fill that cannot
// get darker (black) gets lighter by the same amount (OO-10043)
@function o-contrast-shade($bg, $amount, $function: "darken") { ... }

// Largest amount from $min up to $max (steps of 1%) at which $fg keeps $ratio
// on the darker (or lighter) $bg; used for hover and pressed fills (OO-10043)
@function o-contrast-shade-amount($fg, $bg, $max, $function: "darken", $ratio: 4.5, $min: 3%) { ... }

// The text of a state on its fill: $fg, or $fg adjusted for the fill
@function o-contrast-state-text($fg, $bg, $state-bg, $ratio: 4.5) { ... }
// o-contrast-state-text() on the fill of o-contrast-shade-amount()
@function o-contrast-shade-text($fg, $bg, $max, $function: "darken", $ratio: 4.5, $state-bg: null) { ... }

// Usage in the shade tokens and the text tokens of the states:
"btn-primary-light-bg-active": ("btn-primary-light-bg", o-contrast-shade-amount($o-button-primary-light-color, $o-button-primary-light-bg, 17%)),
"btn-primary-light-fg-active": (o-contrast-shade-text($o-button-primary-light-color, $o-button-primary-light-bg, 17%), ("btn-primary-light-fg",)),

// The three colour scales (OO-10043): palette (12 chromatic hues),
// neutral scale with white, brand ramp. The nearest scale colour of a colour
// (OKLab, a colour without a visible hue takes a neutral step, the brand ramp
// wins a tie within 0.5): (name, colour)
@function o-scale-nearest($color) { ... }
// A colour maths default on a scale colour: the nearest scale step of the
// result that differs from the source; a client colour keeps the result.
// The fill step 450 is a candidate only with $fill: true (a fill or shape
// without text, e.g. a chart bar)
@function o-scale-snap($source, $result, $distinct: true, $fg: null, $ratio: 4.5, $fill: false) { ... }
// A scale colour as text or mark on a fill: the nearest step of its scale with the ratio
@function o-scale-on-color($color, $bg, $ratio: 4.5) { ... }

// Usage in config:
$o-radio-card-border-color-hover: o-scale-snap($input-border, darken($input-border, 6%)) !default;
```

`o-a11y-color()` changes the lightness of a colour in steps of 1% until the pair has the ratio, at most 100 steps. The pair must have the ratio also with the channels of both colours rounded to 8 bit (`o-color-round()`), the value that the CSS holds, so the returned colour passes as hex value. When it does not reach the ratio, it returns a colour outside the range, e.g. `hsl(0, 0%, -48%)`. A browser shows such a colour with each channel at its limit (black or white). `o-hex()` of `_palette.scss` writes the same limit into the token. `o-token-literal()` of `_tokens.scss` does the same for a colour with transparency.

`o-contrast-shade-amount()` returns `$max` in three cases: the text passes at `$max` (no change), the text already fails on `$bg` (a shade cannot repair the normal state), or no amount from `$min` (3%) passes. A fill less than 3% darker or lighter does not show the state (`#FCFCFC` on white), so the state keeps the amount of Bootstrap and its text changes. 3% is the smallest amount of the default themes (`#F7F7F7`, light danger button).

`o-contrast-state-text()` returns `$fg` when it passes on the fill of the state, and when it fails on the fill of the normal state. Else it returns `o-a11y-color($fg, $state-bg)`. When `o-a11y-color()` cannot reach the ratio (dark text on a fill that gets darker), it returns white or black (`o-contrast-text()`). The adjusted text passes also as rounded hex value on the rounded fill. `o-contrast-shade-text()` applies it to the fill of `o-contrast-shade-amount()`. With `$state-bg` (a fill that a theme sets with a Sass variable, e.g. `$o-scope-toggle-on-bg-hover-color`), it changes the text only when the fill is the computed one.

### 6.1 Colour Palette for User Colour Choosers

**New in 21.2.0**

Every colour a user can pick (calendar, course element category, video markers, project avatar, user initials, rooms, page editor blocks, table styles, badges, the colour map of the HTML editor, evaluation form report series) comes from one palette in `light/_palette.scss`. The choosers offer the colours of three chooser sets S, M and L, defined in code (`ColorSet`).

```
$o-palette      14 hues × 11 steps: red, orange, yellow, lime, green, teal, cyan,
                blue, violet, magenta, pink, brown, slate, gray; text steps 50 … 900
                and the fill step 450, plus the theme colours theme1 … themeN
                (_palette_theme.scss)
$o-neutral      the neutral scale, 18 greys: steps 0 (white) … 1000 (black)
                (_palette_neutral.scss), no hue, no swatch, not in the choosers
$o-swatches     per hue: bg, fg, border, soft-bg, soft-fg, soft-border, text,
                tint-*, light-* and dark-* variants; fg chosen by o-on-color() at compile time,
                the compile fails below 4.5:1
.o_swatch_{hue} sets --o-sw-bg, --o-sw-fg, --o-sw-border, … (modules/_swatches.scss)
--o-{hue}-{step} every palette value on :root in theme.css and content.css
                (modules/_palette_vars.scss), not in email.css
--o-neutral-{step} every neutral step, same files
```

Rules:

- Chooser components read `var(--o-sw-*)`. They never carry a hex literal.
- **Old values:** only swatches render. A stored value that is a swatch key (`blue`, `blue-light`, `theme2`) renders as that swatch. Any other old key or old class is an alias of a swatch: the hue comes from the old name, the variant is the one of the 5 variants nearest to the old colour. The alias map in `_palette.scss` (`$o-swatch-alias-families`) extends the old classes from the swatch classes: `o_color_*`, `o_video_marker_*`, `o_alert_box_color_*` (keys of the removed `color.list`, badge colours `gold`, `silver`, `bronze` only with `o_color_`) and `o_cal_*` (the old calendar keys `grey`, `maroon`, `navy`, `fuchsia`, `rebeccapurple`, `olive`). `ColorService.resolveStored()` maps the same values in Java; the test `ColorServiceResolveTest.aliasesAsCompiled` compares both with the compiled CSS. The old table style `b_gray` renders slate (Sass only).
- **Upgrade to 21.2:** the upgrader task `MIGRATE COLOR VALUES` (`OLATUpgrade_21_2_0`) rewrites the 4 database columns that stored colour classes to keys of set M, values only, no DDL: `o_cal_use_config.c_cssclass`, `o_proj_project.p_avatar_css_class`, `o_user.u_initials_css_class`, `o_rm_building.r_color_css`. The hue comes from the old name, the target is the solid key of that hue (`o_cal_navy` gives `blue`). The task `MIGRATE COLOR CATEGORIES` rewrites the classes of the 8 predefined course colour categories in `o_course_color_category.c_css_class` to the swatch class of the solid key (`o_colcat_dark_blue` gives `o_swatch_blue`, `o_colcat_light_blue` `o_swatch_cyan`); `ColorCategoryDAO` creates new installations with these classes. Classes an administrator entered by hand stay. The alias families that only these columns stored are removed: `o_proj_avatar_*`, `o_user_initials_*`, the predefined categories `o_colcat_{dark_blue,light_blue,purple,red,orange,yellow,light_green,dark_green}` and the calendar classes of the 6 swatch keys `o_cal_{yellow,orange,red,blue,lime,green}`. `o_user_initials_grey` (guests, deleted and unknown users) and the technical categories `o_colcat_nocolor`, `o_colcat_inherited`, `o_colcat_course` are no stored colour and stay. Values in XML files (`.ics`, video, page editor, forms) are not rewritten; they render through the aliases.
- Java reads the palette from the compiled CSS. `Theme.init()` parses the `--o-{hue}-{step}` properties of the selected theme's `theme.css`, with fallback to `light/theme.css`, in the same way it loads `email.css`. `ColorService.getPalette()` returns the palette of the current GUI theme. There is no generated palette file, and `compiletheme.sh` writes nothing but CSS.
- A client theme may override the values of `$o-palette` (declared `!default`). It must keep all 14 hue names, the alias tables need them. Its `theme.css` then carries the client values, and badges and report series follow.
- **Swatch variants:** every hue and every theme colour has 5 variants, light to dark: soft, light, tint, solid, dark. The steps are the same for all hues: soft 50, light 200, tint 300, solid 500 (white text), dark 700. One exception is yellow, because step 500 with white text is an ochre: soft 50, light 100, tint 200, solid 300 (dark text, step 900), dark 500 (`$o-palette-variant-steps`, `$o-palette-variant-steps-of-hue`, `o-palette-variant-step()`). Each step has the same relative luminance in all hues, red and yellow included, so the solid row and the variant rows look even. `o-on-color()` selects the text of each fill, white or step 900, and stops the compile below 4.5:1. The modifier classes `o_swatch_soft`, `o_swatch_light`, `o_swatch_tint` and `o_swatch_dark` replace `--o-sw-bg`, `--o-sw-fg` and `--o-sw-border`.
- **Swatch borders:** the border of a fill is the next palette step darker than the fill: soft 50 / 100, light 200 / 300, tint 300 / 400, solid 500 / 600, dark 700 / 800 (yellow: 50 / 100, 100 / 200, 200 / 300, 300 / 400, 500 / 600). A fill at step 400 (a theme colour anchored at 400, a client step map) gets the fill step 450, because step 500 reads as a hard dark line around a light fill (`o-palette-border-step()`). A swatch border has no contrast rule on white: the text on the fill carries the contrast. The 3:1 rule stays for the focus rings, the borders of form controls and the selection rings.
- **Chooser sets:** `ColorSet` defines three sets in code; there is no configuration. The properties `color.list`, `color.default`, `ceditor.table.styles` and `video.marker.styles` are removed from `olat.properties`; `ColorServiceImpl` logs one line when an installation still sets `color.list` or `color.default`. **S:** the solid swatch of red, orange, yellow, green, blue, pink, slate and `theme1`. **M:** the solid swatch of the 14 hues and of all theme colours; every chooser uses M. **L:** the 5 variants of the 14 hues and of all theme colours. S and L have no chooser yet. `ColorService.getColors(ColorSet)` returns the keys, the theme colours of the active theme after the hues. Keys: `{hue}` (solid), `{hue}-{variant}` (e.g. `blue-light`), `theme{n}`, `theme{n}-{variant}`. `ColorService.toSwatchCssClass()` gives the classes, e.g. `o_swatch_blue o_swatch_light`.
- **Presentations:** `ColorPickerElement.setPresentation()` selects `Presentation.LIST` (default: square and name per entry) or `Presentation.GRID` (`ColorPickerGridRenderer`: one column per colour, one row per variant from soft at the top to dark at the bottom, the theme colours after a gap with their heading, the button "no colour" below; a cell shows the letter "a" in the roles of its swatch). Set L uses the grid. **(Changed in 21.2.0)** Both presentations open in a callout at window level (`CloseableCalloutWindowController`, `ColorPickerPopupComponent`, `ColorPickerPopupRenderer`), the same way as the object selection: a dialog or a scroll container no longer clips the colours. The callout sits below the button (above only if there is no room below), without arrow: the list exactly as wide as the button, the grid as wide as its columns at the left edge of the button (the right edge if there is no room on the right). The placement is the opt-in `CalloutSettings.setAlignment()` (`CalloutAlignment.targetWidth`, `edge`; default `center` keeps the placement of the other callouts). The button stays in the form with the hidden value field; the callout is on the top modal layer, so a dialog below it is not redrawn. Opening and picking submit the values of the form (typed text and selections stay). A pick sets the field, marks the form dirty, closes the callout, fires ONCHANGE if the element listens to it and returns the focus to the button; a pick of the selected colour only closes the callout. A picker without label is named "Color" plus the current colour (`color.picker`, `color.picker.value`). `FormUIFactory.addColorPickerElement()` takes the `WindowControl` of the controller. `setDropUp()` is removed: the callout opens below or above the button. For an old stored value a chooser preselects the nearest key of its set (`ColorService.getNearestKey()`) and keeps the old value on save until the user picks a colour (`ColorPickerElement.isColorPicked()`, `ColorUIFactory.getValueToSave()`).
- **Other uses of set M:** the table styles `b_{key}` of the content (`_content_embedded.scss`, roles in `$o-content-table-roles`: cells `soft-bg`, header `light-bg`, lines of the even rows `soft-border`; `b_gray_hue` is the hue gray, the old `b_gray` renders slate); the colour map of the HTML editor (`EditorColorMap`, TinyMCE `color_map`: the neutral steps 0, 200, 450, 600, 750, 1000, then the solid fill of set M); the random colours of project avatars and user initials (hues of M only). The report chart series of the evaluation forms (`ReportHelper`) take the solid fill of 13 hues in a fixed order, without gray and without theme colours. The selected day of the date component (`.o_day_selected`) reads `--o-primary`.
- **Fill step 450:** every hue and every theme colour has step 450 between 400 and 500, the midpoint of the two steps in OKLab (`$o-palette-fill-steps: (450: (400, 500))`, `o-palette-mid()`; a map without 450 gets it at compile time, `o-palette-add-fill-steps()`). It is a fill or shape colour only: white text on it and the step as a mark on white have 3.02:1 (violet) to 3.06:1 (brown), the text of step 900 5.19:1 (brown) to 5.28:1 (violet). No swatch fill, no variant, no `.o_swatch_*` class and no colour chooser reads it; it is the border of a fill at step 400 (`o-palette-border-step()`) (`Palette.STEPS` holds the 10 text steps, `Palette.FILL_STEPS` the fill step, `Palette.ALL_STEPS` both). The automatic step choices skip it (`o-scale-auto-steps()`: `o-scale-nearest()`, `o-scale-candidates()`, `o-scale-on-color()`, the shade tokens, `o-palette-darker-step()` gives 500 for 450); a source at step 450 is a scale colour, its shades read the text steps. A token default reads it by name, `o-palette("orange", 450)`, or with `o-scale-snap(..., $fill: true)`. Light tokens on step 450: `chart-bar-light` and `highscore-bar-myself-hover` (`theme1-450`), `editor-hover-border` (`magenta-450`), `highscore-podium-third-bg` (`orange-450`), `recorder-record` (`red-450`); test `ColorTokensTest.fillStepTokens`. The neutral scale has its own step 450 (below).
- **Theme colours:** `light/_palette_theme.scss` (loaded after `_config_base.scss`) generates the 10 text steps for each colour of `$o-theme-colors` (default `($brand-primary)`), in OKLCH with the luminance targets of the palette, and the fill step 450 from the final steps 400 and 500. The brand colour itself is the solid fill (the anchor) when a text colour reaches 4.5:1 on it, never lighter than step 300; otherwise the generated step 500. The variants of a theme colour: soft 50, light 200, tint 300 (anchor at 300: light 100, tint 200), dark two steps darker than the anchor; the border is the next step darker, 450 for an anchor at 400. Output: `--o-theme{n}-{step}`, `--o-theme{n}` (the solid fill), `.o_swatch_theme{n}`. Java: `Palette.getThemeColors()` / `ColorService.getThemeColors()` return only the colours the theme defines (`theme1` up to the first gap); `resolve("theme3")` falls back to `theme1`. The openolat theme defines 4 (Sea, Peach, Berry, Sprout). Needs Dart Sass 1.97.1 or later.
- **Neutral scale:** `light/_palette_neutral.scss` (loaded after `_palette.scss`, before `_config_base.scss`) defines the greys of the theme: 18 steps `0, 25, 50, 100, 150, 200, 250, 300, 400, 450, 500, 600, 700, 750, 800, 900, 950, 1000`, emitted as `--o-neutral-{step}`. 0 is white, 1000 is black. The default steps are tinted with slate (OKLCH hue 260, chroma 0.038). Steps 50 to 900 have the luminance of the palette steps. Steps 25, 150, 250, 750 and 950 are anchors: they keep the light colours of `--o-bg-subtle`, `--o-border`, `--o-border-strong`, `--o-text` and the shadow colour `rgba(16, 24, 40, a)`. Step 450 is the lightest grey with 3:1 on white. The scale is a fixed ramp: a client theme that sets `$text-color` does not change step 750.
- A theme config sets the tint with `$o-neutral-hue` (OKLCH hue, default `260`) and `$o-neutral-chroma` (OKLCH chroma, default `0.038`, `0` gives pure greys). The compile converts each default step to OKLCH, keeps its lightness, turns its hue by `$o-neutral-hue - 260` and multiplies its chroma by `$o-neutral-chroma / 0.038`. A colour outside of sRGB is mapped into sRGB (`local-minde`). With the default values the compile gives exactly the default hex values (`ColorTokensTest.neutralScale`). The contrast of a step on white changes by 0.08 or less for a pure grey scale.
- The modules do not read a neutral step directly. A semantic or element token reads a step, e.g. `$o-tokens: ("text-muted": "neutral-600")`. A dark mode maps the semantic tokens to other steps. Java does not read the neutral scale as a hue (`Palette.NEUTRAL`), the choosers do not offer it. SCSS: `o-neutral($step)` returns a step at compile time.
- Live reference with contrast values: `doc/component-library/colors.html`. The colour chooser with an example of each set (S and M as list, L as grid), its markup, Java usage, keyboard and ARIA: `doc/component-library/forms.html#colour-chooser`.

## 7. Theme Customization

To create a custom theme, copy `openolat/` for its images, fonts and `theme.js`. The `openolat` theme already has the structure of a theme on the Sass module system (`themes.README`, "Creating a custom theme"):

1. Copy `openolat/` → `mytheme/`
2. Rename `_openolat_*` files to `_mytheme_*`; rename the mixins `openolat-theme`, `openolat-content`, `openolat-email` in them to `mytheme-theme`, `mytheme-content`, `mytheme-email`; delete the import-only files `_theme.import.scss`, `_content.import.scss`, `_email.import.scss`
3. Write `theme.scss`, `content.scss`, `email.scss` as in chapter 4: `@use "mytheme_config"`, the bundle (`light/modules` and `@include o-theme`, `light/content_modules` and `o-content`, `light/email_modules` and `o-email`), then `@include mytheme-theme`, `mytheme-content`, `mytheme-email`
4. Set the variables in `_mytheme_config.scss` (typically 20–50 vars) as entries of one configuration map:

```scss
@use "light/functions_lightness" as *;   // only for o-darker() and o-lighter()
$mytheme-blue: #1E6FA8;                   // own variables of the theme, above the map
@forward "light/config" with (
	$brand-primary          : $mytheme-blue,
	$link-color             : #1A5C8F,
	$link-hover-color       : o-darker(#1A5C8F, 10%),
	$font-family-base       : ("Source Sans 3", Helvetica, Arial, sans-serif),
	$o-login-form-bg-img    : "images/login-bg.jpg",
	$o-login-form-align     : right,
	$o-tokens               : ("segments-tab-link": "content-link"),
);
```

- `$brand-primary`: main brand color
- `$text-color`, `$link-color`, `$headings-color`
- `$font-family-base`
- `$o-navbar-*`, `$o-footer-*`
- `$o-login-form-bg-img`, `$o-login-form-align`
- A map value cannot read another entry of the map (`$link-color: $brand-primary` stops the compile with "Undefined variable"): repeat the value or read an own variable above the map. A comma list needs parentheses. Each name once, `$o-tokens` too. "This variable was not declared with !default in the @used module" stops the compile for two causes: a name that `light/config` does not declare (a typo, a removed variable), or one of the 7 calculated values without `!default` (chapter 4).
- The copy of `_openolat_config.scss` has `!default` on every value. It matters only for a theme on top of your theme: keep it or delete it.
- `o-darker()` and `o-lighter()` (`light/_functions_lightness.scss`) give the result of the former `darken()` and `lighten()`. A config loads them with `@use "light/functions_lightness" as *`, never with `light/functions`: that module holds `$o-contrast-check`, and a module that is already loaded cannot be configured any more.
5. Write the CSS rules in `_mytheme_theme.scss` (typically 50–150 lines) inside `@mixin mytheme-theme { ... }`, with `@use "light/config" as *;` (and `@use "mytheme_config" as *;` for the own variables) at the top:

- `.o_navbar-brand` (logo image)
- `.o_login_logo` (login page logo)
- `#o_body.o_dmz` (login page layout)
- No rule and no variable outside the mixin. A rule outside the mixin goes into the CSS before the light rules; a top-level assignment to a variable of the light theme changes `light/config` itself.
6. Square style: the config forwards `light/styles/square_config` in place of `light/config` (theme.css, content.css and email.css are square), and `theme.scss` includes `o-square-theme` after `o-theme`. Realistic style: `o-realistic` after it.
7. Compile: `./compiletheme.sh mytheme`. Without changes, the CSS is the same as the CSS of `openolat`.

**A theme on top of `openolat`** (`themes.README`, "A theme on top of the openolat theme") keeps the configuration and the rules of `openolat` and changes some values. It copies no openolat file:

```scss
// _mytheme_config.scss
$mytheme-red: #AA0000;
@forward "openolat/openolat_config" with (
	$o-brand-sea    : $mytheme-red,       // an OpenOlat colour
	$headings-color : #222222,            // an entry of the openolat map
	$o-navbar-bg    : #F5F5F5             // a setting of light/config
);

// theme.scss: one stylesheet, so the @extend rules of light reach all rules
@charset "UTF-8";
@use "openolat/fonts/fonts";
@use "mytheme_config";
@use "light/modules" as *;
@use "openolat/openolat_theme" as *;
@use "mytheme_theme" as *;
@include o-theme;
@include openolat-theme;
@include mytheme-theme;
```

- `content.scss`: `light/content_modules`, `openolat/openolat_content`, `o-content`, `openolat-content`, the own mixin. `email.scss`: `light/email_modules`, `openolat/openolat_email`, `o-email`, `openolat-email`, the own mixin. A theme without own rules can load `@use "openolat/theme";` after the config.
- Configurable: the 10 colours `$o-brand-chocolate`, `-sprout`, `-forest`, `-sea`, `-peach`, `-berry`, `-red`, `-green`, `-yellow`, `-black`; the 32 entries of the openolat map; every `!default` setting of `light/config` that the openolat map does not set. Not configurable: the 7 calculated values (chapter 4). A name that neither module declares stops the compile.
- The openolat rules and fonts read `url("images/...")` and `url("fonts/...")` relative to the CSS of the new theme: the theme needs its own `images/` (`OpenOlat_Logo_RGB.svg`, `sunrise-surge.jpg`) and `fonts/`, or rules and settings that replace them.
- The openolat map reads its colours: `$brand-primary`, `$link-color`, `$link-hover-color`, the content links, `$o-theme-colors` and the start and book buttons of the course site read `$o-brand-sea`. `$o-brand-sea` changes all of them; `$brand-primary` alone changes only the primary colour, the links and `theme1` stay Sea.

## 8. Page DOM Structure

*Figure 4: Page DOM skeleton: the TooledStackedPanel renders `#o_main_toolbar` as a sibling above `#o_main`, which uses CSS Grid for its 3-column layout (diagram in the HTML version)*

Skeleton as HTML:

```
<body id="o_body" class="[o_dmz]">
  <a href="#o_main_container" class="sr-only">Skip to main content</a>
  <div id="o_navbar_wrapper" class="o_navbar" role="navigation" aria-label="Main navigation">
    <div id="o_navbar_container">
      <a class="o_navbar-brand" href="..."></a>                   <!-- logo -->
      <ul class="o_navbar-nav o_navbar_tabs">...site tabs...</ul>
      <ul id="o_navbar_more" class="nav o_navbar-nav o_dropdown_toggle">...</ul>
      <ul id="o_navbar_tools_permanent" class="nav o_navbar-nav o_navbar-right">
        <li id="o_navbar_imclient" class="o_navbar_tool">...</li>
        <li id="o_navbar_search_opener" class="o_navbar_tool dropdown">...#o_navbar_search...</li>
        <li id="o_navbar_my_menu" class="o_portrait">...</li>       <!-- personal menu, logout inside -->
      </ul>
    </div>
  </div>
  <div id="o_messages">...</div>                                  <!-- info boxes -->
  <div id="o_main_wrapper">
    <div id="o_main_container">
      <!-- TooledStackedPanel: #o_main_toolbar.o_toolbar is a sibling of #o_main -->
      <div id="o_main" class="[o_hide_main_left] [o_hide_main_right]">
        <div id="o_main_left"><div id="o_main_left_content">...tree...</div></div>
        <div id="o_main_center"><div id="o_main_center_content"><div id="o_main_center_content_inner">...</div></div></div>
        <div id="o_main_right"><div id="o_main_right_content">...</div></div>
      </div>
    </div>
  </div>
  <div id="o_footer_wrapper"><div id="o_footer_container">...</div></div>
</body>
```

## 9. CSS Grid Layout

`#o_main` uses CSS Grid for the 3-column layout. The center column fills all available space via `minmax(0, 1fr)`:

```
#o_main {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  column-gap: 15px;

  &.o_hide_main_left       { grid-template-columns: minmax(0, 1fr) auto; }
  &.o_hide_main_right      { grid-template-columns: auto minmax(0, 1fr); }
  &.o_hide_main_left.o_hide_main_right { grid-template-columns: minmax(0, 1fr); }
}
```

## 10. Toolbar & Breadcrumb

The toolbar (`#o_main_toolbar .o_toolbar`) is rendered by `TooledStackedPanel` as a **sibling above** `#o_main`. Both are children of the panel wrapper (`.o_with_toolbar`). The toolbar contains the breadcrumb trail and action tools organized by alignment:

| Tool Align | CSS Class | Position |
|---|---|---|
| left | `o_tools_left` | Left side of toolbar |
| center | `o_tools_center` | Center of toolbar |
| right | `o_tools_right` | Right side of toolbar |
| rightEdge | `o_tools_right_edge` | Far right (settings, close) |
| segment | `o_tools_segments` | Below toolbar as tab-like buttons |

`ToolBarRenderer` writes the slot lists in the visual order left, center, right, rightEdge, so the tab order and the reading order follow the visual order (WCAG 2.4.3). `.container-fluid` is a flex container: the center list takes the free space between left and right (`flex: 1 1 0`) and wraps its tools inside that space, so left and right stay in the first row; right and rightEdge get `margin-left: auto`. Do not position the slots with floats, CSS `order` or a positive `tabindex`.

Toolbar markup:

```
<div class="o_toolbar [o_toolbar_with_segments]">
  <nav id="o_c{id}" class="o_breadcrumb_bar o_breadcrumb" aria-label="Bread-crumb navigation">
    <ol class="breadcrumb">
      <li class="o_breadcrumb_back"><a>Back</a></li>
      <li class="o_breadcrumb_root"><a>Home</a></li>
      <li class="o_breadcrumb_more"><a class="dropdown-toggle" role="button" aria-haspopup="menu" aria-expanded="false">...</a>
        <ul class="o_breadcrumb_menu dropdown-menu" role="menu"><li class="o_breadcrumb_menu_item" role="menuitem">...</li></ul></li>
      <li class="o_breadcrumb_crumb o_display_none o_first_crumb"><a>Level 1</a></li>
      <li class="o_breadcrumb_crumb o_display_none o_last_crumb"><span aria-current="page">Current</span></li>
      <li class="o_breadcrumb_close"><a>Close</a></li>
    </ol>
  </nav>
  <div class="o_tools_container">
    <div class="container-fluid">
      <ul class="o_tools o_tools_left list-inline"><li class="o_tool"><a class="btn btn-sm">Action</a></li></ul>
      <ul class="o_tools o_tools_center list-inline">...</ul>
      <ul class="o_tools o_tools_right list-inline">...</ul>
      <ul class="o_tools o_tools_right_edge list-inline">...</ul>
    </div>
    <ul class="o_tools o_tools_segments list-inline">...</ul>
  </div>
</div>
```

**Changed in 21.2.0:** The breadcrumb (`BreadcrumbBarRenderer`) is a navigation landmark: `nav[aria-label]` with an `ol` of plain `li` elements. The current crumb is a `span[aria-current=page]`, not a link. Only the entries of the "more" menu have `role="menuitem"`; the close link is a plain list item (OO-9603). The script `oobreadcrumb()` shows the crumbs that fit (`o_display_none`) and moves the others into the "more" menu.

Segments are rendered by `SegmentViewComponent` as a justified button group. The selected segment is a primary button:

```
<ul class="o_tools o_tools_segments [o_tools_segments_alone] list-inline">
  <li>
    <div class="o_segments btn-group btn-group-justified" role="navigation">
      <a class="btn btn-primary">Tab 1</a>   <!-- selected -->
      <a class="btn btn-default">Tab 2</a>
    </div>
  </li>
</ul>
```

The personal tools in the navbar are in `ul#o_navbar_tools_permanent`: `li#o_navbar_imclient` (chat), `li#o_navbar_search_opener` (search dropdown with `#o_navbar_search`) and `li#o_navbar_my_menu` (portrait and personal menu, logout inside).

## 11. Navigation System

Navigation in OpenOlat is based on a **breadcrumb controller stack**. Each level represents a pushed controller:

- **BreadcrumbedStackedPanel**: manages the stack of breadcrumb links + content panel
- **TooledStackedPanel**: extends with toolbar, tools, segments, messages
- **pushController()**: adds a new breadcrumb level
- **popController()**: navigates back (removes level)

TabbedPane markup:

```
<div class="o_tabbed_pane">
  <ul role="tablist" class="nav nav-tabs">
    <li class="active"><a role="tab" aria-selected="true">Tab 1</a></li>
    <li><a role="tab" aria-selected="false">Tab 2</a></li>
  </ul>
  <div role="tabpanel" class="o_tabbed_pane_content">...active tab content...</div>
</div>
```

> **Tab navigation:** `TabbedPane` renders `<ul class="nav nav-tabs">` for internal tab switching. `SegmentViewComponent` renders segment buttons in the toolbar for view switching (list/card/etc.).

### 11.1 Overview Navigation

**New in 21.2.0**

`OverviewNavigation` (`org.olat.core.gui.components.overviewnav`, `OverviewNavigationFactory`) is the navigation on the start page of the coaching tool and the course planner (OO-10039). It shows groups of links. Each group has a heading. In the expanded state each link has a description below it. The toggle link switches between the expanded and the collapsed state; the state is stored in the GUI preferences (`guiPrefsKey`). Styles: `_overview_nav.scss`. Script: `o_overviewNav(id)` in `functions.js`.

```
<div id="o_onav_{id}" class="o_overview_nav o_expanded">          <!-- or o_collapsed; o_open on xs when the menu is open -->
  <button type="button" class="btn btn-default o_overview_nav_menu"
      aria-expanded="false" aria-controls="o_onav_{id}_panel">
    <i class="o_icon o_icon_list" aria-hidden="true"></i> Menu <i class="o_icon o_icon_caret" aria-hidden="true"></i>
  </button>
  <nav id="o_onav_{id}_panel" class="o_overview_nav_panel" aria-label="...">
    <section class="o_overview_nav_group" style="--o-onav-cols:2" aria-labelledby="o_onav_{id}_g0">
      <h3 id="o_onav_{id}_g0" class="o_overview_nav_heading">Group heading</h3>
      <ul class="o_overview_nav_items">
        <li class="o_overview_nav_item">
          <a id="o_c{linkId}" ... aria-describedby="o_onav_{linkId}_desc">...</a>
          <span id="o_onav_{linkId}_desc" class="o_overview_nav_desc">Description</span>   <!-- expanded only -->
        </li>
      </ul>
    </section>
  </nav>
  <div class="o_overview_nav_toggle">
    <a ... class="btn btn-default btn-xs o_button_details" aria-expanded="true">Collapse</a>
  </div>
</div>
```

- **Groups:** `OverviewNavigationFactory.createGroup(heading, items...)`, `createItem(link, description)`. A group without a visible link is not rendered. `--o-onav-cols` is half the number of visible links (rounded up); from a container width of 1250px the expanded groups grow in this ratio.
- **Description:** `Link.setAriaDescribedBy()` **(New in 21.2.0)** links the description to the link. `LinkRenderer` writes `aria-describedby` only when it is set.
- **Small screens (below `$screen-sm-min`):** the panel is hidden and the button `o_overview_nav_menu` opens it as a menu (`o_open`). Escape closes it and returns the focus to the button; a click outside and a focus that leaves the component close it too. The toggle link is hidden.

## 12. Component Renderers

```
User Action → AJAX POST → Server Dispatch
  → Controller.event() → Business Logic → Mark dirty
  → RENDER PHASE: Window → Component Tree traversal
      → ComponentRenderer.render(StringOutput, Component, args) → HTML string
  → JSON response: {action: "updcmp", id: "o_c12345", content: "..."}
  → Client: jQuery replaces the DOM element by ID
```

Every rendered component gets a unique DOM ID `o_c{dispatchID}`, for example `<div id="o_c12345">`. `VelocityContainerRenderer` processes the `.html` templates; templates include child components with `$r.render("name")`. `LayeredPanelRenderer` adds `o_layer_0`, `o_layer_1` for the modal stacking.

LinkRenderer output:

```
<a id="o_c{id}" href="javascript:;" onclick="o_XHREvent(...);" class="[btn btn-default] [o_button_ghost]">
  <i class="o_icon o_icon_{name}" aria-hidden="true"></i> <span>Link Text</span>
</a>
<!-- disabled -->
<a class="o_disabled disabled btn btn-default">...</a>
```

OpenOlat has **~540 ComponentRenderer implementations**. Each generates HTML for a specific component type. Key renderers:

| Renderer | Component | Key CSS Classes |
|---|---|---|
| VelocityContainerRenderer | Template-based views | varies (template-defined) |
| PanelRenderer | Stacked content panels | `o_layer_0`, `o_layer_1` |
| LinkRenderer | Links and buttons | `btn`, `btn-default`, `o_disabled` |
| FormLayoutRenderer | Form containers | `form-horizontal`, `form-group` |
| FlexiTableClassicRenderer | Data tables (classic) | `o_table_wrapper`, `o_rendertype_classic`, `table` |
| FlexiTableCustomRenderer | Data tables (card/list) | `o_table_wrapper`, `o_rendertype_custom`, `o_table_row` |
| MenuTreeRenderer | Tree navigation | `o_tree`, `o_tree_l{n}` |
| TabbedPaneRenderer | Tab navigation | `nav nav-tabs`, `o_tabbed_pane` |
| DropdownRenderer | Dropdown menus | `dropdown`, `dropdown-menu` |
| TooledStackedPanelRenderer | Toolbar + breadcrumb | `o_toolbar`, `o_breadcrumb`, `o_tools_*` |
| CloseableModalController | Modal dialogs | `dialog.modal`, `modal-dialog`, `modal-content` |
| SearchElementRenderer **(New in 21.1.0)** | Search fields | `o_search`, `o_search_default`, `o_search_large`, `o_search_typeahead` |
| FactSheetRenderer **(New in 21.1.0)** | Fact sheets | `o_fact_sheet`, `o_facts`, `o_fact` |
| SectionsRenderer / SectionHeaderRenderer **(New in 21.1.0)** | Collapsible sections | `o_sections`, `o_section`, `o_section_toggle` |
| ComponentListRenderer **(New in 21.1.0)** | Row of components | `o_component_list` |
| TranslateCellRenderer **(New in 21.1.0)** | Translatable term in a table cell | `o_icon_language` |
| ProgressBarRenderer **(Changed in 21.2.0)** | Progress bars: horizontal, radial and pie, stacked segments, markers (25.10) | `o_progress`, `progress`, `progress-bar`, `radial-progress`, `o_progress_marker` |
| EmptyStateRenderer **(Changed in 21.2.0)** | Empty state with the variants `auto`, `standard`, `small` (25.11) | `o_empty_state`, `o_empty_auto`, `o_empty_low` |
| OverviewNavigationRenderer **(New in 21.2.0)** | Start page navigation of the coaching tool and the course planner (11.1) | `o_overview_nav`, `o_overview_nav_group`, `o_overview_nav_item` |
| UrlComponentRenderer | Read-only URL with copy button and QR code (13.4) | `o_url_component`, `o_url_input`, `o_url_qr_panel` |

## 13. Form Elements

| Element | Renderer | DOM Output |
|---|---|---|
| Text input | TextElementRenderer | `<input class="form-control">` |
| Textarea | TextAreaElementRenderer | `<textarea class="form-control">` |
| Select | SelectboxRenderer | `<select class="form-control">` |
| Radio buttons | RadioElementRenderer | `<div class="radio"><label><input type="radio">` |
| Checkboxes | CheckboxElementRenderer | `<div class="checkbox"><label><input type="checkbox">` |
| Date picker | JSDateChooserRenderer | `<div class="o_date"><div class="input-group o_date_picker"><input class="form-control o_date_day datepicker-input">` + Vanilla JS Datepicker popup |
| Rich text | RichTextElementRenderer | TinyMCE wrapper |
| File upload | FileElementRenderer | `<input type="file">` + upload zone |
| Toggle switch | FormToggleRenderer | `<button type="button" role="switch" aria-checked="true" class="o_button_toggle o_toggle_on">` |
| Submit button | FormSubmitRenderer | `<button class="btn btn-primary">` |
| Static text | StaticTextElementRenderer | `<p class="form-control-static">` (wrapper element configurable) |
| Spacer | SpacerElementRenderer | `<hr class="o_spacer">`, optionally in `div.o_spacer_wrapper` |
| Form link | FormLinkRenderer | `<a class="btn btn-default">` |
| Object selection | ObjectSelectionComponentRenderer | `<button class="o_expand_button btn btn-default o_selection_display" aria-haspopup="dialog">` + optional `button.o_selection_browse_button` |
| Relative date | RelativeDateComponentRenderer | `<div class="o_relative_date input-group">` with read-only input |
| Search **(New in 21.1.0)** | SearchElementRenderer | `<div class="o_search o_search_default" role="search">` |
| Form section **(New in 21.1.0)** | `form_section.html` | `<fieldset class="o_form_section">` |
| Repeatable field group **(New in 21.2.0)** | `RepeatableFieldGroupController` (`repeatable_field_group.html`) | `<div class="o_rfg">` with one `div.o_rfg_row[role=group]` per row |
| URL | UrlComponentRenderer | `<div class="o_url_component">` with `input.o_url_input[readonly]` and copy and QR code buttons |

All form elements are wrapped in `<div class="form-group">` with a `<label class="control-label">`. Validation errors appear as `<div class="o_error">`.

**Changed in 21.2.0:** Accessible names and states of form elements (OO-9603):

- A text field with an error has `aria-invalid="true"` (`TextElementRenderer`). Before 21.2.0 it got the attribute `aria-label="null"`.
- The hour and minute fields of a date field (`input.o_date_ms`) have an `aria-label` "{label}, Hour" and "{label}, Minute"; with two dates "{label}, Begin, Hour" and "{label}, End, Hour". The time block is a `div[role=group]` labelled by its `label` (`{id}_time_lbl`).
- The handle of a slider (`SliderElement`) is `span.ui-slider-handle[role=slider]` with `aria-valuemin`, `aria-valuemax`, `aria-valuenow` (when the slider has a value) and `aria-orientation="vertical"` for a vertical slider. The name comes from the label (`aria-labelledby`) or from `setAriaLabel()`. `setValueTexts(List<String>)` gives one text per step for `aria-valuetext`, for example the step labels of the rubric of an evaluation form.

**New in 21.1.0:** `FormItem.setLabelIconCss(String)` renders an icon before the label text: `<label class="control-label"><i class="o_icon o_icon-fw o_icon_locked" aria-hidden="true"></i> Label</label>`. The mandatory marker `o_icon_mandatory` comes first. The course editor uses `o_icon o_icon-fw o_icon_locked text-primary` for fields that stay read-only until the edit mode is on.

Object selection: a disabled element renders `disabled o_disabled` and the `disabled` attribute on the button. The browse button stays visible and is disabled too. User selections list the current user first, with the suffix "(me)".

### 13.1 Form Section

**New in 21.1.0**

A form section groups the fields of one form under a heading. Java: `FormSection` (`uifactory.addFormSection(name, title, container, Level)`). The template `form_section.html` renders one `fieldset.o_form_section`. The items inside use the normal 3/9 horizontal layout. Styles: `.o_form_section` in `_form.scss`.

*Figure 6: Settings page blueprint from the GUI demo "Example settings": a module toggle and two form sections with the level SUB_TITLE (diagram in the HTML version)*

```
<!-- Level.SUB_TITLE -->
<fieldset id="o_c1000001513" class="o_form_section">
  <div class="o_section_sub_title"><span class="o_section_title_text">Configuration</span></div>
  <div id="o_c1000001513_content">...form-groups...</div>
</fieldset>

<!-- Level.TITLE + setCollapsible(true) -->
<fieldset id="o_c42" class="o_form_section">
  <legend>
    <h4 class="o_section_title o_section_toggle o_link_plain [collapsed]" id="o_c42_content_toggle"
        role="button" tabindex="0" data-target="o_c42_content"
        aria-controls="o_c42_content" aria-expanded="true">
      <span class="o_section_title_text">
        <i id="o_c42_content_toggler" aria-hidden="true" class="o_icon o_icon-fw o_icon_close_togglebox"> </i>Title
        <span id="o_c42_content_togglerLabel" class="sr-only">collapse</span>
      </span>
    </h4>
  </legend>
  <div id="o_c42_content" class="collapse o_section_content in">...</div>
</fieldset>
```

- **Levels:** `TITLE` renders `legend > h4.o_section_title`. `SUB_TITLE` renders `div.o_section_sub_title` with `$o-font-size-section-title` and a `::after` rule. Below `$screen-xs-max` the rule moves under the title.
- **Collapsible:** Bootstrap `collapse` on `.o_section_content`. One delegated handler in `functions.js` toggles on click, Enter and Space, and keeps `aria-expanded`, `collapsed`, the icon and the `sr-only` label in sync.
- **Persisted state:** `setPersistedStatusId(ureq, id)` stores the open/closed state in the GUI preferences.

### 13.2 Search Element

**New in 21.1.0**

One element for all search fields: FlexiTable quick search, navbar search, overview searches, object and tag selection. Java: `uifactory.addSearchElement(name, SearchVariant, container)`, or with a `ListProvider` for suggestions. Styles: `_search.scss`. GUI demo: **Flexi forms > Search**.

```
<div class="o_search o_search_default" role="search">
  <div class="input-group">
    <!-- only without search button: span.input-group-addon with o_icon_search -->
    <div class="o_search_input_wrapper">
      <input type="text" class="form-control o_search_input" role="searchbox" aria-label="Enter search term">
      <span id="{id}_resetWrap" style="display:none">   <!-- visible when the field has text -->
        <a class="btn btn-sm btn-default o_button_ghost o_search_reset" role="button">...o_icon_close...</a>
      </span>
    </div>
    <span class="input-group-btn">
      <a class="btn btn-default o_search_button" role="button">...o_icon_search...</a>
    </span>
  </div>
</div>
```

| Variant | Class | Behaviour |
|---|---|---|
| `SearchVariant.DEFAULT` | `o_search_default` | Search button with icon only, toolbar size |
| `SearchVariant.LARGE` | `o_search_large` | Search button with icon and text, `input-lg` sizing |
| `SearchVariant.TYPEAHEAD` | `o_search_typeahead` | No button, addon icon left, search while typing (300 ms debounce). With a `ListProvider` typeahead.js wraps the input (`.tt-input`, `.tt-menu`) |
| `setSearchButtonVisible(false)` | `o_search_default` | Same markup as typeahead, addon icon left |

Keyboard: Enter starts the search by AJAX, not by form submit. When a suggestion is highlighted (`.tt-cursor`), Enter commits the suggestion. In the typeahead variant Escape resets the field. Widths: `#o_navbar_search .o_search` 320px, `.o_table_search .o_search` max 340px, `.o_table_large_search .o_search` max 450px.

### 13.3 Repeatable Field Group

**New in 21.2.0**

A repeatable field group edits a list of rows with the same fields, for example the execution dates of a topic in the topic broker (OO-9889). Java: `RepeatableFieldGroupController<R extends RepeatableFieldGroupRow>` in `core.gui.components.form.flexible.impl.elements`, created with the root form of the parent controller, the translated name of one row ("Date") and the text of the add button ("Add date"). The `RepeatableFieldGroupDelegate<R>` creates the form items of a row (`createRow(id, container)`), copies a row for the duplicate action (`copyRow`), validates a row (`validateRow`) and gives the width class of each column (`getColumnCssClass(column)`). `setMinRows(n)` (default 1) disables the remove button at this number of rows. `addRow()` adds an empty row, for example to load the stored values. Styles: `_repeatable_field_group.scss`. Script: `o_initRepeatableFieldGroup(id)`. GUI demo: **Flexi forms > Repeatable field group**.

```
<div id="rfg{n}_group" class="o_rfg [o_rfg_numbered] [o_rfg_line o_rfg_line_text|o_rfg_line_actions]">
  <div class="o_rfg_list">
    <div class="o_rfg_head" aria-hidden="true">               <!-- column labels, shown in the line layout -->
      <div class="o_rfg_fields"><div class="o_rfg_cell o_rfg_col_m">Label</div>...</div>
      <div class="o_rfg_actions"></div>
    </div>
    <div class="o_rfg_row" role="group" aria-labelledby="rfg{n}_1_title">
      <div id="rfg{n}_1_title" class="o_rfg_title">Date 1</div>  <!-- visually hidden below 6 rows -->
      <div class="o_rfg_fields">
        <div class="o_rfg_cell o_rfg_col_m">...form item in the vertical layout...</div>
      </div>
      <div class="o_rfg_actions">...ghost buttons "Duplicate" (o_icon_duplicate) and "Remove" (o_icon_remove_entry)...</div>
    </div>
  </div>
  <div class="o_rfg_add">...button "Add date" (o_icon_add)...</div>
</div>
```

| Column class (`RepeatableFieldGroupColumnWidth`) | Width |
|---|---|
| `o_rfg_col_xs` | 110px to 150px |
| `o_rfg_col_s` | 160px to 200px |
| `o_rfg_col_m` (default) | from 180px, grows |
| `o_rfg_col_l` | from 240px, grows twice as much |
| `o_rfg_col_content` | the width of its content; the script gives all cells of the column the width of the widest cell |
| `o_rfg_col_full` | a full line of its own; the line layout then shows the labels in each row instead of the header |

- **Layout:** `o_initRepeatableFieldGroup()` tries the line layouts in this order and keeps the first in which the fields of every row fit on one line: `o_rfg_line o_rfg_line_text` (buttons with text), `o_rfg_line` (icon buttons), `o_rfg_line o_rfg_line_actions` (buttons on a line of their own). Else the fields wrap (no class). A `ResizeObserver` runs the check again when the width changes.
- **Row names:** each row is a `role="group"` with the title "{name} {n}". The title is visible from 6 rows (`o_rfg_numbered`). The buttons have the `aria-label` "Duplicate {title}" and "Remove {title}".
- **Focus:** after add and duplicate the focus goes to the first visible field of the new row; after remove to the first field of the next row (of the previous row when the last row was removed), or to the add button when no row is left.

### 13.4 URL Field

`UrlComponent` (`org.olat.core.gui.components.url`) and the form item `UrlElement` (`uifactory.addUrlElement(name, i18nLabel, url, container)`) show a URL in a read-only field with a copy button and an optional QR code (`setQrCodeEnabled(true)`). They replace the custom URL fields, for example of the share links, the offer links, WebDAV, the meetings and the file metadata. Script: `o_urlComponent(id)`. Styles: `.o_url_component` in `_form.scss`. GUI demo: **Flexi forms > A more advanced form**.

```
<div id="o_url_{id}" class="o_url_component" data-info-title="..." data-copied="..." data-qr-show="..." data-qr-hide="...">
  <div class="input-group">
    <input type="text" id="{formDispatchId}" class="form-control o_url_input" readonly value="https://..." aria-label="...">
    <span class="input-group-btn">
      <button type="button" class="btn btn-default o_url_copy" title="Copy to clipboard" aria-label="Copy to clipboard">
        <i class="o_icon o_icon_copy" aria-hidden="true"></i></button>
      <button type="button" class="btn btn-default o_url_qr" title="Show QR code" aria-label="Show QR code"
          aria-expanded="false" aria-controls="o_url_{id}_qr"><i class="o_icon o_icon_qrcode" aria-hidden="true"></i></button>
    </span>
  </div>
  <div id="o_url_{id}_qr" class="o_url_qr_panel" hidden>
    <div id="o_url_{id}_qr_code" class="o_qrcode"></div>
    <button type="button" class="btn btn-default o_url_qr_download">... Download PNG</button>
  </div>
</div>
```

The first click into the field selects the whole URL; a second click places the caret. The copy button calls `o_copyToClipboardInfo()`; when the clipboard is not available, the URL is selected in the field. The QR button toggles the panel, `aria-expanded`, the class `active` and its label ("Show QR code" / "Hide QR code"). The QR code (`o_QRCode()`, qrcodejs) is created on the first open; "Download PNG" saves the canvas as `qrcode.png`. The panel has the background `--o-bg` (white in light), so the QR code stays readable.

## 14. FlexiTable

FlexiTable is the primary data display component. It supports **4 render types**, selectable per table instance:

| Render Type | CSS Class | Description |
|---|---|---|
| **CLASSIC** | `o_rendertype_classic` | Traditional HTML `<table>` with headers, rows, and cells. Used by member lists, enrollment tables, admin tables, Autorenbereich |
| **CUSTOM** | `o_rendertype_custom` | Flex-based card/list view. No visible table headers. Used by course list, catalog, coaching dashboard |
| **EXTERNAL** | - | Fully custom external renderer |
| **VERTICAL_TIMELINE** | `o_vertical_timeline` | Date-grouped timeline with path connectors. Used by activity logs, course timelines |

Users toggle between CLASSIC and CUSTOM views via `.o_sel_table` / `.o_sel_custom` buttons in the toolbar (class `active` on the selected one).

### 14.1 FlexiTable Component Structure

A full FlexiTable with all features enabled has this overall layout. Each section is rendered only when applicable:

```
<!-- Component DIV (e.g. #o_c...) contains all parts as siblings: -->
<div class="o_table_tabs">                                    <!-- Tab buttons (Favoriten, Meine Kurse, Suche, etc.) -->
  <a class="btn btn-default btn-primary o_sel_author_bookmarks">...</a>
  <a class="btn btn-default o_sel_author_courses">...</a>
</div>
<div class="o_table_filters_wrapper o_expanded">              <!-- FlexiFiltersComponentRenderer -->
  <div class="o_table_filters_row">
    <ul class="nav nav-pills o_table_filters">
      <li role="presentation">
        <a class="btn btn-default o_table_filter o_filter_active"> <!-- active on <a>, NOT <li> -->
          <span>Type: Course</span> <i class="o_icon o_icon-fw o_icon_caret"></i>
        </a>
      </li>
      <li role="presentation">
        <a class="btn btn-default o_table_filter"><span>Status</span> <i class="o_icon o_icon-fw o_icon_caret"></i></a>
      </li>
    </ul>
  </div>
</div>
<div class="o_table_toolbar o_table_batch_hide clearfix">     <!-- Search + tools row -->
  <div class="o_table_search o_noprint">...</div>
  <div class="o_table_tools o_noprint">
    <div class="btn-group o_table_sort">...</div>             <!-- Sort split button, see 23.8 -->
    <div class="btn-group"><a class="btn btn-default">Columns</a></div>
    <div class="btn-group"><a class="btn btn-default">Download</a></div>
    <div class="btn-group o_table_settings">...</div>
  </div>
</div>
<div class="o_button_group o_table_batch_buttons o_table_batch_hide"> <!-- Bulk actions -->
  <a class="btn btn-default">E-Mail</a>
  <a class="btn btn-default o_sel_modify_status">Status</a>
</div>
<div class="o_table_wrapper o_table_flexi [o_table_bulk] [o_coursetable] o_rendertype_classic|custom">
  ...                                                          <!-- table or card body -->
</div>
```

### 14.2 Classic Table DOM

```
<div class="o_table_wrapper o_table_flexi o_table_bulk o_rendertype_classic">
  <div class="o_scrollable_wrapper">
    <table class="table table-condensed table-striped table-hover">
      <thead><tr>
        <th class="o_multiselect o_table_checkall o_col_sticky_left">...</th>
        <th class="o_col_favorit"><a>Favorit</a></th>
        <th aria-sort="ascending"><button type="button" class="o_orderby" aria-label="Typ, Ascending">Typ<i class="o_icon o_icon_sort_order_asc" aria-hidden="true"> </i></button></th>
        <th class="o_col_displayname"><button type="button" class="o_orderby">Titel</button></th>
        <th class="o_col_sticky_right o_col_action">...</th>
      </tr></thead>
      <tbody>
        <tr>
          <td class="o_multiselect o_col_sticky_left"><input type="checkbox"></td>
          <td class="text-left">...</td>
          <td class="text-left o_col_sticky_right o_col_action">...</td>
        </tr>
      </tbody>
    </table>
  </div>
  <div class="o_table_pagination">...</div>
</div>
```

### 14.3 Custom (Card/List) View DOM

```
<div class="o_table_wrapper o_table_flexi o_coursetable o_rendertype_custom">
  <div class="o_table_body">
    <div class="o_table_row row">
      <div class="o_repo_entry_list_item o_seminar_course">   <!-- type class varies -->
        <div class="o_visual">
          <a><img ...></a>                                    <!-- thumbnail -->
        </div>
        <div class="o_meta">
          <div class="o_go_xs visible-xs">...</div>
          <div class="o_ext_ref">
            <span class="o_technical_type">Lernpfad</span>
          </div>
          <h3 class="o_title"><a>Course Name</a></h3>
          <div class="o_flex_block_one_line_left o_education">
            <span class="o_educational_type">Seminar</span>
          </div>
          <div class="o_flex_block_one_line_left o_flex_block_last">
            <span class="o_performance">...</span>           <!-- progress -->
          </div>
        </div>
        <div class="o_access">
          <div class="o_social_actions">...</div>
          <div class="o_actions">...</div>
        </div>
      </div>
    </div>
  </div>
  <div class="o_table_pagination">...</div>
</div>
```

### 14.4 Course Type Classes on `o_repo_entry_list_item`

The card item gets an additional class based on the educational type / course format:

| Class | Course type |
|---|---|
| `o_standard_course` | Standard course (default) |
| `o_seminar_course` | Seminar format |
| `o_self_study_course` | Self-study course |
| `o_exam_course` | Exam course |

### 14.5 Course Table & Catalog Classes

| Class | Description |
|---|---|
| `o_coursetable` | Course table root container (works with both render types) |
| `o_repo_entry_list_item` | Single entry in custom/card view (gets course-type class) |
| `o_repo_entry_card` | Card variant of a repository entry |
| `o_visual` | Thumbnail/image container |
| `o_visual_not_available` | Placeholder when no image is available |
| `o_meta` | Metadata container (title, ext ref, educational type, performance) |
| `o_title` | Entry title (h3 in card view) |
| `o_technical_type` | Technical course type label (Lernpfad / Kurs) |
| `o_ext_ref` | External reference/ID code container |
| `o_educational_type` | Badge showing educational format (exam, seminar, etc.) |
| `o_education` | Wrapper for educational type with flex layout |
| `o_performance` | Performance indicators (progress bars, scores) |
| `o_teaser` | Short description/teaser text |
| `o_author` | Author name display |
| `o_taxonomy_levels` | Taxonomy tag labels |
| `o_lifecycle` | Start/end date display |
| `o_access` | Access controls and action buttons column |
| `o_social_actions` | Social actions within access (comments, ratings) |
| `o_actions` | Primary action buttons within access |
| `o_start` | Open/start button on course list entries |
| `o_catalog_open` | Book/open button on catalog entries |
| `o_bookmark` | Bookmark/favorite indicator |
| `o_entry_cards` | Grid container for card-mode entries |

### 14.6 Autorenbereich (Author Area) Table

The Autorenbereich uses a CLASSIC FlexiTable with tabs, filters, bulk operations, and extensive column configurations:

- **Tabs:** `o_sel_author_bookmarks`, `o_sel_author_courses`, `o_sel_author_my`, `o_sel_author_search`, `o_sel_author_deleted`
- **Key columns:** `o_col_favorit`, `o_col_displayname`, `o_col_lifecycleStart`, `o_col_lifecycleEnd`, `o_col_author`, `o_col_access` (status), `o_col_ac` (sharing), `o_col_references`
- **Sticky:** Checkbox column (`o_col_sticky_left`), actions column (`o_col_sticky_right o_col_action`)
- **Bulk actions:** E-Mail, Status, Verwendungszweck, Besitzer/innen, Metadaten, Kopieren, Löschen
- **Search tab filters:** `ul.nav.nav-pills.o_table_filters` with filter pills (Id, Favoriten, Technischer Typ, Durchführungsformat, Status, Typ, Mehr...)

### 14.7 Coaching Dashboard

The Coaching site uses a CUSTOM FlexiTable within a dashboard layout. Cards are wrapped in `o_bento` grid:

```
<div class="o_dashboard">
  <div class="o_bento">...</div>                              <!-- dashboard grid -->
</div>
<div class="o_table_wrapper o_table_flexi o_rendertype_custom">
  <div class="o_table_body container-fluid o_dashboard_table_max_height o_scrollable_vertical">
    <div class="o_table_row row">
      <a class="o_row_link o_link_uncolored">
        <div class="o_coaching_widget_course_row">
          <div class="o_row_course">...</div>
          <div class="o_row_completion">...</div>
          <div class="o_row_success_status">...</div>
        </div>
      </a>
    </div>
  </div>
</div>
```

### 14.8 Curriculum Table Classes

| Class | Description |
|---|---|
| `o_curriculumtable` | Curriculum element table root |
| `o_curriculum_course_cards` | Grid of course cards within curriculum |
| `o_curriculum_course_card` | Individual curriculum course card |
| `o_curriculum_offer_cards` | Offer/booking cards container |
| `o_curriculum_element_inactive` | Inactive curriculum element styling |

## 15. Tree Navigation

The `.o_tree` component renders hierarchical navigation with indentation levels controlled by CSS classes `o_tree_l0` through `o_tree_l11`, each adding `$o-tree-padding-steps-px` (15px) of left padding.

```
<div class="o_tree [o_tree_root_hidden]">
  <ul role="tree" class="o_tree_l0">
    <li role="treeitem" aria-selected="false" data-nodeid="...">
      <div id="dd{nodeid}" class="o_tree_l0">
        <a class="o_tree_oc_l0">...</a>                  <!-- opener, only for nodes with children -->
        <span class="o_tree_link o_tree_l0">
          <a href="javascript:;" title="..."><span class="o_tree_item">Node Title</span></a>
        </span>
      </div>
      <ul class="o_tree_l1">...children...</ul>
    </li>
  </ul>
</div>
```

## 16. Modals & Dialogs

Dialogs use Bootstrap's modal structure wrapped in OpenOlat's `LayeredPanel` for z-index stacking:

```
<div class="o_layered_panel o_layer_0">              <!-- LayeredPanelRenderer -->
  <dialog id="o_closablewapper_{id}" class="dialog modal show" aria-modal="true" aria-labelledby="o_md_{id}">
    <div class="modal-dialog modal-lg">
      <div class="modal-content">
        <div class="modal-header">...<h4 id="o_md_{id}">Title</h4></div>
        <div class="modal-body">...</div>
        <div class="modal-footer">...</div>   <!-- DialogBoxController -->
      </div>
    </div>
  </dialog>
</div>
```

Multiple modals stack with `o_layer_0`, `o_layer_1`, etc. The HTML element is a native `<dialog>` with the classes `dialog modal show`; `.modal-dialog` is the inner Bootstrap wrapper.

### 16.1 Callout Triggers and Focus (a11y)

A link or button that opens a callout uses the ARIA disclosure pattern. `Link.setAriaDialogOpener()` and `FormLink.setAriaDialogOpener()` render `role="button" aria-haspopup="dialog" aria-expanded="false"`. `CloseableCalloutWindowController` switches `aria-expanded` with the `setattribute` command and returns the focus to the trigger when the callout closes.

*Figure 7: ARIA state and focus handling when a callout opens and closes (diagram in the HTML version)*

**Changed in 21.1.0:** The pattern is rolled out to the "more actions" buttons of table action columns (`ActionsColumnModel`), table tools (sort, customize columns), filter buttons, relative date and multi-selection fields, and many feature controllers. Controllers pass the trigger component to `CloseableCalloutWindowController` instead of its DOM ID. When a callout opens, the focus moves to the first *visible* focusable element. The hidden close control is a `<button class="close">` in `div.sr-only` (before: `<a>`).

## 17. CSS Naming Conventions

| Prefix | Origin | Example |
|---|---|---|
| (none) | Bootstrap 3 | `btn`, `form-control`, `table`, `nav-tabs`, `panel` |
| `o_` | OpenOlat core | `o_toolbar`, `o_tree`, `o_table_wrapper`, `o_block` |
| `o_icon_` | Icon classes | `o_icon_delete`, `o_icon_edit`, `o_icon_user` |
| `o_sel_` | Selenium test selectors | `o_sel_course_add_member`, `o_sel_author_courses` |
| `fa-` | Font Awesome 6 | `fa-check`, `fa-times`, `fa-spinner` |
| `#o_` | Page structure IDs | `#o_body`, `#o_main`, `#o_navbar_wrapper` |
| `o_colcat_` | Color category | `o_colcat_bg`, `o_colcat_left`, `o_colcat_nocolor` |
| `o_lp_` | Learning path status | `o_lp_done`, `o_lp_in_progress` |
| `o_ce_` | Content editor | `o_ce_add`, `o_ce_edit_wrapper`, `o_ce_layout_normal` |

The `o_sel_` prefix is reserved exclusively for Selenium test selectors. These classes carry no CSS styling and should never be used for visual purposes. They provide stable anchors for automated UI testing.

## 18. Layout & Spacing Classes

### 18.1 Block Spacing

| Class | Effect |
|---|---|
| `o_block` | margin: 1em 0 (standard vertical spacing between sections) |
| `o_block_top` / `o_block_bottom` | margin-top / margin-bottom: 1em only |
| `o_block_small` | margin: 0.5em 0 (tight vertical spacing) |
| `o_block_small_top` / `o_block_small_bottom` | margin-top / margin-bottom: 0.5em only |
| `o_block_large` | margin: 2em 0 (wide vertical spacing) |
| `o_block_large_top` / `o_block_large_bottom` | margin-top / margin-bottom: 2em only |
| `o_block_move_up` | Negative top margin (-1em) to pull element upward |
| `o_block_move_up_small` / `o_block_move_up_large` | Negative top margin (-0.5em / -2em) |
| `o_block_inline` | display: inline-block; vertical-align: top |
| `o_block_inline_left` / `o_block_inline_right` | Inline-block with left/right margin spacing |
| `o_block_inline_both` | Inline-block with spacing on both sides |

### 18.2 Flexbox Utilities

| Class | Effect |
|---|---|
| `o_flex_block_one_line_left` | Flex row, nowrap, width:100%. Combine with `o_flex_item_fix` and `o_flex_item_max` children |
| `o_flex_item_fix` | flex: 0 0 auto (fixed-size child, does not grow/shrink) |
| `o_flex_item_max` | flex: 1 1 auto with overflow:hidden and text-overflow:ellipsis |
| `o_flex_first_grow` | First child takes remaining horizontal space |
| `o_flex_first_grow_vertical` | First child takes remaining vertical space in column layout |

### 18.3 Grid Layouts

| Class | Effect |
|---|---|
| `o_two_col_metadata` | CSS Grid: 2 equal columns (collapses to 1 on small screens) |
| `o_two_span` | Spans full width in a 2-column grid |
| `o_metadata_horizontal` | Flex horizontal metadata layout with 45px column gap |
| `o_block_with_icon_left` | Grid: 32px icon column + auto content column |
| `o_form_two_cols` | 2-column grid for form layouts (from `$screen-sm-max`, 991px), gap 10px |

### 18.4 Centering & Positioning

| Class | Effect |
|---|---|
| `o_block_centered_wrapper` + `o_block_centered_content` | Table-based vertical & horizontal centering |
| `o_block_imagebg` | Full background image with semi-transparent text overlay |
| `o_header_with_buttons` | Heading with right-floated button group, clearfix |
| `o_centered_form` | Center-aligned text with inline fieldset |

### 18.5 Scrolling

| Class | Effect |
|---|---|
| `o_scrollblock` | overflow-x: auto; overflow-y: hidden (horizontal scroll only) |
| `o_scrollable_wrapper` | Scroll container with left/right shadow indicators via pseudo-elements |
| `o_scrollable` | Inner scrollable area (overflow:auto, -webkit-overflow-scrolling:touch) |
| `o_scrollable_left` | Shows left shadow indicator when scrolled right |
| `o_scrollable_right` | Shows right shadow indicator when more content to scroll |

### 18.6 Padding Helpers

| Class | Effect |
|---|---|
| `o_flow_padding_left_large` | 2em left padding |
| `o_flow_padding_left_small` | 0.5em left padding |
| `o_spacer_left` | 2.5em left margin |
| `o_list_unstyled_left` | 20px left padding for unstyled lists |
| `o_list_left_aligned` | Removes left padding from a list while keeping the bullets visible (uses `list-style-position: inside`) |

## 19. Typography & Text Classes

### 19.1 Font Size

| Class | Effect |
|---|---|
| `o_xsmall` | Extra small font (~10px) |
| `o_small` | Small font size |
| `o_large` | Large font size |
| `o_xlarge` | Extra large font size |

### 19.2 Visual State

| Class | Effect |
|---|---|
| `o_disabled` | Muted color, default cursor, no text decoration. Indicates non-interactive element |
| `o_dimmed` | opacity: 0.4, visually fades the element |
| `o_muted` | color: $text-muted (Bootstrap muted color) |
| `o_selected` | font-weight: bold, highlights selected item |
| `o_deleted` | text-decoration: line-through |
| `o_highlight_on_hover` | Background color change on hover (for row highlighting) |

### 19.3 Text Handling

| Class | Effect |
|---|---|
| `o_nowrap` | white-space: nowrap; overflow: hidden; text-overflow: ellipsis |
| `o_wrap_anywhere` | overflow-wrap: anywhere (breaks on any character) |
| `o_wrap_break_word` | overflow-wrap: break-word |
| `o_with_hyphens` | CSS hyphenation (webkit/moz/ms/standard) |
| `first-letter-capitalize` | Capitalizes first letter via :first-letter pseudo-element |

### 19.4 Interaction

| Class | Effect |
|---|---|
| `o_clickable` | cursor: pointer |
| `o_undecorated` | No underline on hover/focus (for links) |
| `o_dragable` | cursor: grab (changes to grabbing on active) |
| `o_hidden` | visibility: hidden (reserves space but invisible) |

### 19.5 Link Variants

| Class | Effect |
|---|---|
| `o_link_plain` | Remove link color and decoration entirely |
| `o_link_uncolored` | Remove link color, keep other properties |
| `o_button_textstyle` | Minimal text-only button rendered as `[text]` with brackets |

### 19.6 Code & Monospace

| Class | Effect |
|---|---|
| `o_copy_code` | Monospace text with background, horizontal scroll for input/textarea |
| `o_markdown_striped` | Pre-formatted text with white-space: pre-wrap |
| `o_static_textelement_bold` | Bold text for static form display elements |

## 20. Button Variants

### 20.1 Bootstrap Button Types

| Class | Description |
|---|---|
| `btn btn-default` | Standard button (grey border, white bg) |
| `btn btn-primary` | Primary action button ($brand-primary color) |
| `btn btn-success` | Success action button (green) |
| `btn btn-warning` | Warning action button (orange) |
| `btn btn-danger` | Destructive action button (red) |
| `btn btn-link` | Button styled as a text link |
| `btn-xs` / `btn-sm` / `btn-lg` | Button size variants (extra small, small, large) |

### 20.2 OpenOlat Button Extensions

| Class | Description |
|---|---|
| `btn o_button_ghost` | Transparent background, primary-colored text (`$btn-primary-bg`), primary border on hover. Used for low-emphasis actions |
| `btn o_button_ghost btn-danger` **(New in 21.1.0)** | Ghost button for destructive actions: `--o-state-danger-text` as text and hover border. Java: `link.setGhost(true)` plus `btn-danger`. Example: "Leave course" on the info page |
| `btn o_button_mega` | Large button with flex layout for icon + title + subtitle. Used in selection screens |
| `btn o_button_primary_light` | Primary color outline variant (lighter emphasis than btn-primary) |
| `btn o_button_call_to_action` | Large, bold CTA button (min-width: 30%, wide padding) |
| `btn o_button_dirty` | Warning-colored button indicating unsaved changes |

### 20.3 Button Groups & Layout

| Class | Description |
|---|---|
| `o_button_group` | Center-aligned button container with standard margins |
| `o_button_group_left` | Left-aligned button group |
| `o_button_group_right` | Right-aligned button group |
| `o_button_group_top` | Remove top margin from button group |
| `o_button_group_bottom` | Remove bottom margin from button group |
| `o_mega_buttons` | CSS Grid container for mega buttons (`repeat(auto-fill, minmax(207px, 1fr))`, gap 8px) |
| `o_button_group compact` **(New in 21.1.0)** | Button group with small vertical margin, for example the "enable edit mode" button inside an info box |
| `o_btn_group_nowrap` | With `btn-group`: `display: flex`, split buttons do not wrap |

Disabled buttons: `LinkRenderer` writes `<a class="o_disabled disabled btn btn-default">`. Button borders use `$btn-default-border` (`o-neutral(500)`), text fields the lighter `$input-border` (`o-neutral(250)`). A `FormLink` with the class `input-group-addon` in an input group gets the button border and background (`_form_bootstrap.scss`); the text field keeps `$input-bg`, also when it is disabled.

## 21. Messages & Alerts

### 21.1 Message Boxes

Full-width message boxes with icon and colored styling. Available in two forms: basic (text only) and `_with_icon` (icon + content layout). The text has the text colour (`text`). Only the info box has a strong border and a strong icon. The other boxes have the soft border (step 100) and an icon in the soft text colour (step 700; important: violet 800). A theme that sets `$o-box-*` or `$o-color-*` keeps its fill and border colour; the icon of a box of a state then has the border colour, as before.

| Class | Colour | Icon | Usage |
|---|---|---|---|
| `o_info` / `o_info_with_icon` | Near white fill (neutral 25), strong border in the fill of the state `neutral` (blue 500), icon in the text of the state `neutral` (blue 500) | info-circle | Informational messages |
| `o_note` / `o_note_with_icon` | Soft fill (slate 50), soft border (slate 100) and icon in the soft text (slate 700) of the state `inactive` | lightbulb | Notes and tips |
| `o_tip` / `o_tip_with_icon` | Fill cyan 50, soft border cyan 100, icon cyan 700 | hand-pointer | Usage tips and hints |
| `o_important` / `o_important_with_icon` | Fill violet 50, soft border violet 100, icon violet 800 | exclamation | Important notices |
| `o_success` / `o_success_with_icon` | Soft fill (step 50), soft border (step 100) and icon in the soft text (step 700) of the state `success` (green) | check-circle | Success confirmations |
| `o_warning` / `o_warning_with_icon` | Soft fill (step 50), soft border (step 100) and icon in the soft text (step 700) of the state `warning` (yellow) | triangle-excl. | Warning messages |
| `o_error` / `o_error_with_icon` | Soft fill (step 50), soft border (step 100) and icon in the soft text (step 700) of the state `danger` (red) | circle-xmark | Error messages |

### 21.2 Inline Variants

| Class | Description |
|---|---|
| `o_warning_line` | Compact inline warning (left border only, no full box) |
| `o_error_line` | Compact inline error (left border only, no full box) |
| `o_hint` | Simple hint text without box styling |
| `o_instruction` | Warning-style message with top padding (for instructions) |

### 21.3 System Alerts

| Class | Description |
|---|---|
| `#o_msg_sticky` | Danger-colored sticky bar at top of page (system announcements) |
| `.o_alert_info` | Auto-disappearing notification fixed at top (z-index 2000), fill and border of the info box (`box-info-bg`, `box-info-border`). `showInfoBox()` puts it into the topmost open modal `<dialog>` (not `#o_ajax_busy`), else into `#o_messages`: a modal dialog is in the top layer of the browser and covers every other element, so the message must be inside it to be visible over dialogs, wizards and callouts |
| `.o_msg_sticky_fullscreen` | Sticky message without top margin (for fullscreen mode) |

## 22. Form Classes

### 22.1 Form Containers

| Class | Description |
|---|---|
| `.form-group` | Bootstrap standard form group wrapper (label + input + help) |
| `.form-control` | Bootstrap standard form input styling |
| `o_form_two_cols` | 2-column grid for side-by-side form fields (from 991px). Template `form_two_cols.html` renders a container with this class |
| `o_form_section` **(New in 21.1.0)** | Form section fieldset, see [Form Section](#131-form-section) |
| `o_form_button_right` | Grid: form area (100fr) + button (1fr) side-by-side |
| `o_inline_cont.form-inline` | Inline form where children display as inline-block |
| `o_form_label` | Inline-block, bold, 5px bottom margin |
| `o_muted_labels` | Muted color for all labels within this container |

### 22.2 Form Feedback

| Class | Description |
|---|---|
| `.o_form .o_desc` | Info-style description below a field |
| `.o_form .o_error` | Red error message below a field |
| `.o_form .o_warning` | Warning message below a field |
| `.o_form .o_hint` | Hint text below a field |
| `.o_form .o_form_example` | Example text (90% font-size, muted) |
| `.o_form .o_form_explanation` | Warning-colored explanation text |
| `.o_form .o_form_chelp` | Context help icon positioned near label |

**Form field errors** are rendered by `SimpleFormErrorText` as a block `<div class="o_error">` (not a `<span>`) positioned below the input within the `.form-group`. This is distinct from message boxes: form errors are inline field-level feedback.

### 22.3 Date Picker

| Class | Description |
|---|---|
| `o_date` | Flex container with 20px column-gap, 15px row-gap (wrapping) |
| `o_date_picker` | 11em width input-group for date selection |
| `o_date_ms` | 3em width input for milliseconds |
| `o_first_date` / `o_second_ms` | Padding for date range (from/to) layout |
| `o_table_filter_date_range` | Date range picker within table filter |

### 22.4 Radio Cards

Rich selection controls that render as visual cards instead of plain radio buttons:

| Class | Description |
|---|---|
| `o_radio_cards_wrapper .o_radio_cards` | Flex container (column or row wrap) for radio card layout |
| `o_radio_card` | Individual card: flex row, center aligned, with padding and border |
| `o_radio_label` | Bold label text within card |
| `o_radio_desc` | Description text (90% font-size) below label |
| `o_radio_icon` | Icon area within card (fixed size, no shrink) |
| `o_radio_cards_sm` / `o_radio_cards_lg` | Small / large size variants for cards |
| `o_radio_cards_vcenter` | Vertically center items within cards |
| `o_radio_card_top_to_bottom` | Grid layout with icon above label (vertical card) |

### 22.5 Toggle & Switch Controls

| Class | Description |
|---|---|
| `o_button_toggle` | On/off toggle switch (border, rounded, inline-block) |
| `o_toggle_block` | Display: block modifier for toggle |
| `o_toggle_disabled` | 50% opacity disabled state |
| `o_toggle_check` | Circular toggle checkbox (18px, 1.5em border-radius) |
| `o_toggle_button` | Button-style toggle with text and icon |
| `o_toggle_link` | Link-colored background variant of toggle |

### 22.6 File Upload

| Class | Description |
|---|---|
| `o_fileinput` | File input wrapper (layers real input over styled fake) |
| `o_fakechooser` | Visible styled button (z-index 1) |
| `o_realchooser` | Transparent real file input overlay (z-index 2) |
| `o_fileinput.o_area` | Drag-drop area (dashed border, 5px 20px padding) |
| `o_dnd_over` | Active state when file is dragged over drop zone |
| `o_filepreview` | Flex wrap preview of uploaded file thumbnails |

### 22.7 Colour & Icon Pickers

| Class | Description |
|---|---|
| `o_color_picker_button` | Full-width button with color swatch |
| `o_color_picker_colored_area` | 20×20px colored square with border and radius |
| `o_icon_selector_button` | Full-width button showing selected icon |
| `o_compact` | Compact grid of color/icon swatches (32px cells) |
| `o_color_picker_group` | Group of colours in the list presentation, e.g. the theme colours after the hues: divider, heading and nested list |
| `o_color_picker_popup` | The colours in the callout (`ColorPickerPopupRenderer`), `o_color_picker_popup_list` or `o_color_picker_popup_grid`; the callout content has no padding |
| `o_color_picker_list`, `o_color_picker_link` | List presentation in the callout: one entry per line, the selected entry (`li.o_selected`) on `--o-primary`, max. 13.5 entries high (the cut entry shows that more follow), scrolls |
| `o_color_picker_grid`, `o_color_picker_grid_row` | Grid of the colour cells: one column per colour, one row per variant, soft at the top, dark at the bottom |
| `o_color_picker_grid_group`, `o_color_picker_grid_gap` | Heading of a group of columns and the gap before it (the theme colours); the heading text (`o_color_picker_grid_group_label`) is in the span of the last column of the group (`o_color_picker_grid_group_end`, aligned to the end, extends over the empty headings before it), for a group in the first column in its first span (`o_color_picker_grid_group_start`) |
| `o_color_picker_cell` | Colour cell (28px) with the swatch roles `--o-sw-bg`, `--o-sw-fg`, `--o-sw-border`; `o_selected` has a ring in `--o-primary` outside the cell. Content: the name as `sr-only` text (the accessible name, no `aria-label`) and the letter "a" (`aria-hidden`, fills the cell, the name as `title` for the tooltip) |
| `o_color_picker_grid_unselect` | Button "no colour" below the grid |

## 23. Table Classes

### 23.1 FlexiTable Structure

| Class | Description |
|---|---|
| `o_table_wrapper.o_table_flexi` | Main FlexiTable container |
| `o_table_body` | Table body area (margin-top: line-height) |
| `o_table_toolbar` | Toolbar above table (flex align-center, space-between, 100% width) |
| `o_table_footer` | Footer with pagination and info |

### 23.2 Table Search & Filters

| Class | Description |
|---|---|
| `o_table_search` | Search area in the toolbar. **(Changed in 21.1.0)** Contains the `SearchElement` (`.o_search.o_search_default`, max 340px, 170px below 540px) and the row count |
| `o_table_large_search` | Large search above the table. **(Changed in 21.1.0)** Contains `.o_search.o_search_large` (max 450px) and `.o_table_rowcount` |
| `o_reset_quick_search` | Reset button within search field |
| `o_table_tabs` | Tab bar above table (flex, space-between, border-bottom) |
| `o_table_filters_wrapper` | Filter area (z-index 3, relative, centered) |
| `o_table_filter` | Individual filter button |
| `o_filter_active` | Active filter state (colored) |
| `o_table_add_filter` | Button to add new filter (200px width) |
| `o_table_filter_callout` | Filter popup/callout container |

### 23.3 Table Rows & Columns

| Class | Description |
|---|---|
| `o_row_selected` | Selected row: the selected fill (level 2). Under the pointer the fill stays, a soft inner shadow marks the top and the bottom of the row |
| `o_table_row_expanded` | Opened row: the fill of the details row (level 1), level 2 under the pointer |
| `o_table_row_details` | Detail content row with padding and no side borders |
| `o_marked` | Bold text for marked/important rows |
| `o_marked_deleted` | Italic, muted, strikethrough text for deleted items |
| `o_col_action` | 35px min-width column for action icons |
| `o_cell_stretch` | width: 100% to fill available column space |
| `o_multiselect` | 20px checkbox column with centered text |
| `o_singleselect` | 32px radio column with centered text |

**New in 21.1.0:** `TranslateCellRenderer` marks a translatable term in a cell: a link with `o_icon_language`, the title and `sr-only` text "Translate "{term}"" (core key `translate.name`), then the term. The link fires the table action `translate`. First use: grade scales.

### 23.4 Sticky Columns

| Class | Description |
|---|---|
| `o_col_sticky_left` | position:sticky; left:0 (freezes column on horizontal scroll) |
| `o_col_sticky_right` | position:sticky; right:0 (freezes column on horizontal scroll) |

When the table scrolls, shadow indicators appear on sticky columns via the `o_scrollable_left` / `o_scrollable_right` classes on the wrapper.

A table in a details row (`.o_table_row_details`) is a table of its own. It reacts only to the pointer on its own rows:

- The row rules of `_table.scss` reach only the cells of their own rows (child combinators: `tr.o_row_selected > td`, `tr:hover > .o_col_sticky_left`).
- The rules of a scrolled table reach only the cells of the table in the scroll wrapper: `.o_scrollable_left > :where(.o_scrollable) > :where(table) > * > :where(tr) > .o_col_sticky_left`. `:where()` keeps the specificity of the former descendant rule, so the striped, the opened and the selected rows still win over it.
- The pointer on a table in a details row changes no fill of the outer table. Every rule of a details row under the pointer excludes a table under the pointer: `tr.o_table_row_details:hover:where(:not(:has(table:hover)))`, `tr.o_table_row_expanded:has(+ .o_table_row_details:hover):where(:not(:has(+ .o_table_row_details table:hover)))`. The pointer on the outer row or on the details row outside of a table changes no fill of the inner table.
- A link in a cell of the inner table reads `table-link` (`td a:not(... .o_table_row_details_container a:not(.o_table_row_details_container td a))`, the same chain in `_selectus.scss`). The other links of a details row keep the link colour. The striped link does not reach the inner table through the details row (`tr:nth-of-type(odd):not(.o_table_row_details) a`).
- A table in a details row has no stripes: its rows have no fill at rest, only the row under the pointer gets the hover fill (`.o_table_row_details_container .table-striped > tbody > tr:nth-of-type(odd):not(:hover)`). Its sticky columns keep an opaque fill: `table-details-container-bg`, or `table-sticky-col-bg` in a scrolled table.

Test `nestedTablesKeepTheirOwnRowFills`. Example screen: the members of an implementation of a curriculum, with the roles table in the details row of a member (`MemberRolesDetailsController`).

### 23.5 Batch Operations

| Class | Description |
|---|---|
| `o_table_batch_buttons` | Container for batch action buttons (appears when rows selected) |
| `o_table_batch_hide` | display: none when no rows selected |
| `o_table_batch_label` | Label text for batch area (80% font-size) |

### 23.6 Table Variants

| Class | Description |
|---|---|
| `o_table_reduced` | Compact table: hidden header/footer, flex rows, inline-block cells |
| `o_table_edit` | Edit mode with distinct border-top and background |
| `o_table_no_margin` | Remove all margins from table |
| `o_thead_sr_only` | Screen-reader only table header (visually hidden) |

### 23.7 Vertical Timeline

| Class | Description |
|---|---|
| `o_table_flexi.o_vertical_timeline` | Timeline layout variant of FlexiTable |
| `o_vertical_timeline_year` | Year header with border and padding |
| `o_vertical_timeline_row` | Grid row: 90px date column + 1fr content |
| `o_vertical_timeline_item` | Timeline item with path connector and content |

### 23.8 Sort Indicators

| Class | Description |
|---|---|
| `button.o_orderby` | **(Changed in 21.2.0)** Sortable column header of `FlexiTableClassicRenderer`: a `button` with the id `{dispatchId}_ob_{columnIndex}` and the header text, no button look (`_table.scss`). The sorted column adds the icon `o_icon_sort_order_asc` or `o_icon_sort_order_desc` (`aria-hidden`, colour `primary-text`) and the `aria-label` "{header}, Ascending" or "{header}, Descending". Before 21.2.0 the header was a link `a.o_orderby` with `o_orderby_asc` or `o_orderby_desc` (OO-9603) |
| `<th aria-sort>` | `ascending` or `descending` on the header of the first sort key only |
| `a.o_orderby` with `o_orderby_asc` / `o_orderby_desc` | Sort link of the folder list (`ListRenderer`) and of the legacy `TableRenderer`; the icon (`arrow-up-short-wide`, `arrow-down-short-wide`) comes from `:after` |
| `o_table_sort` | Sort split button (`btn-group`) in `o_table_tools` |
| `o_table_sort_dir` | Left part of the split button: current sort, a click toggles the direction. **(Changed in 21.2.0)** Tooltip "Ascending" or "Descending" (`title`) |
| `o_icon_sort_order_asc` / `o_icon_sort_order_desc` | Direction icons in the split button, the sort menu, the table settings and the legacy `TableSortRenderer` |

The sort split button (`AbstractFlexiTableRenderer.renderSortSplitButton`):

```html
<div class="btn-group o_table_sort">
  <button type="button" id="{id}_sortdir" class="btn btn-default o_table_sort_dir" title="Ascending"
      aria-label="Sorted by &quot;Title&quot;, ascending. Change to descending.">
    <i class="o_icon o_icon-fw o_icon_sort_order_asc" aria-hidden="true"></i> <span>Title</span>
  </button>
  <button type="button" id="{id}_sort" class="btn btn-default dropdown-toggle" data-toggle="dropdown"
      aria-haspopup="menu" aria-expanded="false" title="Sort table" aria-label="Sort table">
    <i class="o_icon o_icon_caret" aria-hidden="true"></i>   <!-- no sort selected: o_icon_sort_menu before the caret -->
  </button>
  <ul class="dropdown-menu dropdown-menu-right" role="menu" aria-labelledby="{id}_sort">
    <li role="none"><a role="menuitemradio" aria-checked="false">Relevance</a></li>   <!-- area 1 -->
    <li class="divider" role="separator"></li>
    <li role="none"><a role="menuitemradio" aria-checked="true">Title</a></li>        <!-- area 2 -->
  </ul>
</div>
```

Sortable column header (`FlexiTableClassicRenderer.renderHeader`), sorted ascending:

```html
<th class="o_col_title" aria-sort="ascending">
  <button type="button" id="{id}_ob_1" class="o_orderby" aria-label="Title, Ascending" onclick="o_ffXHREvent(...)">
    Title<i class="o_icon o_icon_sort_order_asc" aria-hidden="true"> </i>
  </button>
</th>
```

## 24. Cards & Widgets

### 24.1 Card Layout

| Class | Description |
|---|---|
| `o_card` | Standard card with border and border-radius |
| `o_card_title a` | Link styling within card title |
| `o_cards` | Flex wrap container with 10px gap |
| `o_cards.o_cards_4` | 4-column responsive grid (3 on md, 2 on sm, 1 on xs) |
| `o_cards.o_cards_5` | 5-column responsive grid |
| `o_card_radio_select` | Card with selectable radio input (grid, center-aligned) |

### 24.2 Widgets

| Class | Description |
|---|---|
| `o_widget` | Compact widget card (min-width, fixed height, flex column, border) |
| `o_widget_header` | Widget header with title + right-aligned icon |
| `o_widget_content` | Widget main content area |
| `o_widget_main_text` | Text-based widget content |
| `o_widget_main_figure` | Large number/figure widget content |
| `o_widget_main_download` | Download document widget content |
| `o_widget_text_success` / `o_widget_text_danger` | Success (green) / danger (red) color variants |
| `o_widgets` | CSS Grid auto-fill container (minmax 260px) |

#### Widget DOM Structure

Widgets are rendered in a responsive CSS Grid. Each widget is a card with a header and content area. Widget types include figures, text, tables, and downloads.

```
<div class="o_widgets">                         <!-- WidgetGroupRenderer, CSS Grid: auto-fill minmax(260px, 1fr) -->
  <div class="o_widget">                         <!-- WidgetRenderer -->
    <div class="o_widget_header">
      <div class="o_widget_title o_flex_item_max">Widget Title</div>
      <div class="o_widget_icon"><i class="o_icon ..."></i></div>
    </div>
    <div class="o_widget_content">
      <div class="o_widget_main o_widget_main_figure">   <!-- FigureWidgetRenderer -->
        <div class="o_widget_figure o_flex_item_max">...</div>
      </div>
      <!-- or: div.o_widget_main.o_widget_main_text (TextWidgetRenderer)
           or: div.o_widget_main + div.o_widget_link (ComponentWidgetRenderer, e.g. a mini table) -->
    </div>
    <div class="o_widget_additional">...</div>   <!-- optional -->
  </div>
</div>
```

### 24.3 Fact Sheet

**New in 21.1.0**

`FactSheet` (`org.olat.core.gui.components.factsheet`, `FactSheetFactory`) shows key facts with icons in a responsive grid. The info page of courses and implementations uses it. GUI demo: **Fact Sheets**. Styles: `_card.scss`, variables `$o-fact-sheet-*` and `$o-fact-*`.

```
<div class="o_fact_sheet">
  <h3 class="o_fact_sheet_title">Fact sheet</h3>
  <div class="o_facts">                        <!-- grid: repeat(auto-fill, minmax($o-fact-min-width, 1fr)) -->
    <div class="o_fact">
      <div class="o_fact_icon"><i class="o_icon o_icon_location"> </i></div>
      <div class="o_fact_body">
        <div class="o_fact_label text-muted">Location</div>
        <div class="o_fact_value">Lviv</div>    <!-- text or a component -->
        <div class="o_fact_sub_value">Campus Pidzamche, room B3.12</div>
      </div>
    </div>
  </div>
  <div class="o_fact_sheet_footer"><div class="o_fact_sheet_footer_buttons">...</div></div>
</div>
```

| Class | Description |
|---|---|
| `o_fact_sheet` | Box with border (`$o-fact-sheet-border-width`, `$o-fact-sheet-border-style`, token `fact-sheet-border`), radius and 20px padding |
| `o_fact_sheet_title` | `h3`, 18px, bold, separator line below |
| `o_facts` | CSS Grid, columns of at least 320px (`$o-fact-min-width`), gap 20px |
| `o_fact_icon` | 32px circle, icon in `$brand-primary` on 10% tint |
| `o_fact_label` / `o_fact_value` / `o_fact_sub_value` | Muted label, value (16px), optional smaller sub-value |
| `o_fact_sheet_footer_buttons` | Right-aligned footer buttons; `o_fact_sheet_footer_full` on a link makes it full width |
| `o_component_list` | `ComponentList` output: wrapping flex row, gap 10px (e.g. group links in one fact value) |

### 24.4 Sections

**New in 21.1.0**

`Sections` (`org.olat.core.gui.components.sections`, `SectionsFactory`) renders titled, collapsible blocks outside of forms, for example on the redesigned info page. `SectionHeaderRenderer` writes the same header as the collapsible [Form Section](#131-form-section), and the same `functions.js` handler toggles it.

```
<div id="o_sections_{id}" class="o_sections">
  <div class="o_section">
    <fieldset>
      <legend><h4 class="o_section_title o_section_toggle o_link_plain" role="button" tabindex="0"
                  aria-controls="o_sections_{id}_{sectionId}" aria-expanded="true">...</h4></legend>
      <div id="o_sections_{id}_{sectionId}" class="collapse o_section_content in">...</div>
    </fieldset>
  </div>
</div>
```

**New in 21.2.0:** The heading level of the title style is configurable (OO-10143). `SectionHeaderRenderer.render(sb, id, title, level, headingLevel, collapsible, expanded, translator)` and `$r.sectionHeader(id, title, headingLevel, collapsible, expanded)` in templates render `h2` to `h6`; a value outside 2 to 6 renders the default `h4`. A level other than 4 adds the Bootstrap class `h4`, so the look stays the one of the `h4` title. Use it for a section that is not below an `h3` in the heading order of the page. The sub-title style (`div.o_section_sub_title`) has no heading level.

### 24.5 Dashboard

| Class | Description |
|---|---|
| `o_dashboard_widget` | Dashboard widget with border, radius, bg-color, flex column |
| `o_dashboard_widget_header` | Widget header with h3 |
| `o_dashboard_widget_footer` | Footer: optional text left, buttons right (flex, wraps) |
| `o_dashboard_widget_footer_text` | **(New in 21.2.0)** Text of the footer: the number of shown rows, the total and the label of the key figure, "{0} of {1} – {2}" (`TableWidgetController.setFooterText()`) |
| `o_dashboard_widget_footer_buttons` | **(Changed in 21.2.0)** One or more buttons (`createFooterButtons()` returns a list of names) |
| `o_dashboard_widget_header_content` | **(New in 21.2.0)** Flex row of the header: title, header tools (`createHeaderTools()`), settings button (ghost button `prefs`) |
| `o_dashboard_widget_indicators` | Area above the table: key figure cards (`createTopArea()`) |
| `o_dashboard_table_max_height` | Max-height with scroll gradient overlay |
| `o_dashboard_edit` | Dashboard edit mode container |
| `o_dashboard_edit_item` | Draggable widget in edit mode (transition, grab cursor) |
| `o_empty_state` | Empty state placeholder styling (25.11) |

**Changed in 21.2.0:** Table widget (`TableWidgetController`, template `widget_table.html`, OO-10052). A subclass implements `createTopArea()` (was `createIndicators()`) and `createFooterButtons()` (was `createShowAll()`, which returned one name). `setFooterText(numShown, numTotal, figureLabel)` writes the footer text. `setEmptyState(tableEl, iconCss, objects, figureKey)` sets an empty state of the variant `auto` with a message and a hint for the selected key figure. GUI demo: **Dashboard widgets > Tables** (a widget with a second footer button).

```
<div class="o_dashboard_widget o_dashboard_table_widget o_bento_content">
  <div class="o_dashboard_widget_header">
    <div class="o_dashboard_widget_header_content o_flex_first_grow_base">
      <div class="o_dashboard_widget_title"><h3>Title</h3></div>
      ...header tools...  <a class="btn ... o_button_ghost">...settings (prefs)...</a>
    </div>
  </div>
  <div class="o_dashboard_widget_indicators">...key figure cards...</div>   <!-- optional -->
  <div class="o_dashboard_widget_table">...FlexiTable...</div>              <!-- or div.o_dashboard_widget_empty -->
  <div class="o_dashboard_widget_space"></div>                               <!-- pushes the footer down -->
  <div class="o_dashboard_widget_footer">                                    <!-- only with a text or a visible button -->
    <div class="o_dashboard_widget_footer_text">5 of 12 – Key figure</div>
    <div class="o_dashboard_widget_footer_buttons">...button 1... ...button 2...</div>
  </div>
</div>
```

### 24.6 Panels

| Class | Description |
|---|---|
| `panel-imagebg` | Panel with background image |
| `panel-placeholder` | Dashed border placeholder panel ("add content here") |

## 25. State & Visibility

### 25.1 Drag & Drop

| Class | Description |
|---|---|
| `o_dragable` | cursor: grab; on :active changes to cursor: grabbing |
| `o_draging` | cursor: grabbing state during drag |
| `o_dnd_item` | Draggable item (cursor: move, z-index 100) |
| `o_dnd_proxy` | 40% opacity drag placeholder |
| `o_dnd_over` | Yellow highlight when dragging over a drop target |
| `o_dnd_sibling` | 7px height drop zone between siblings |
| `gu-mirror` | Dragula.js mirror element (box-shadow during drag) |
| `gu-transit` | Dragula.js transit element (dashed border) |

### 25.2 Activity Indicators

| Class | Description |
|---|---|
| `o_activity_add` | Green border circle with plus icon (add activity) |
| `o_activity_modify` | Yellow border circle with pencil icon (modify activity) |
| `o_activity_remove` | Red border circle with trash icon (remove activity) |

### 25.3 Skeleton Loading

| Class | Description |
|---|---|
| `o_skeleton` | Flex column with gap 10px and top border |
| `o_skeleton_bar` | 12px tall grey bar with border-radius 6px |
| `o_skeleton_bar_full` | 100% width skeleton bar |
| `o_skeleton_bar_long` | 80% width skeleton bar |
| `o_skeleton_bar_medium` | 55% width skeleton bar |
| `o_skeleton_bar_short` | 35% width skeleton bar |

### 25.4 Assessment Status

| Class | Description |
|---|---|
| `o_passed` | Text colour of the success state (`$o-course-state-passed-color`) |
| `o_failed` | Text colour of the danger state (`var(--o-state-danger-text)`) |
| `o_unknown` | Text colour of the warning state (`var(--o-state-warning-text)`) |
| `o_noinfo` | Muted text colour (`$text-muted`) |

### 25.5 Learning Path Status

| Class | Description |
|---|---|
| `o_lp_not_accessible` | Not accessible (ban icon, dotted connector path) |
| `o_lp_ready` | Ready to start (circle icon, grey connector) |
| `o_lp_in_progress` | In progress (play icon, blue connector) |
| `o_lp_in_review` | In review (highlighter icon) |
| `o_lp_done` | Completed (check icon, green connector) |

### 25.6 Labeled Badges

| Class | Description |
|---|---|
| `o_labeled.o_results_visible` | Results visible badge |
| `o_labeled.o_results_hidden` | Results hidden badge |
| `o_labeled.o_evaluation_in_progress` | Evaluation in progress badge |
| `o_labeled.o_evaluation_done` | Evaluation done badge |

The colour of each badge comes from its state in `$o-state-wiring` ([Colour System](#26-colour-system)).

### 25.7 Repository Entry Status

| Class | Description |
|---|---|
| `o_repo_status_preparation` | Entry in preparation (draft) |
| `o_repo_status_review` | Entry under review |
| `o_repo_status_published` | Published and available |
| `o_repo_status_coachpublished` | Published for coaches only |
| `o_repo_status_closed` | Closed / archived |
| `o_repo_status_trash` | In trash / deleted |

### 25.8 Educational Course Types

| Class | Description |
|---|---|
| `o_educational_type` | Base class: inline-block with border and color |
| `o_standard_course` | Standard course type |
| `o_exam_course` | Exam course type |
| `o_certification_course` | Certification course type |
| `o_date_course` / `o_seminar_course` | Date-based / seminar course types |
| `o_blendedlearning_course` / `o_selfstudy_course` | Blended learning / self-study types |

### 25.9 Course Colour Categories

| Class | Description |
|---|---|
| `o_swatch_{key}` | Class of a category: a hue or a theme colour of set M (6.1) |
| `o_colcat_bg` | Fill of the category colour (label, table cell) |
| `o_colcat_left` / `o_colcat_top` | Left / top border in the category colour |
| `o_colcat_nocolor` | Diagonal stripe pattern fallback (no color assigned) |
| `o_colcat_inherited` / `o_colcat_course` | Technical categories: no colour of their own |

Every category with a colour stores the class `o_swatch_{key}`: the 8 predefined categories (`dark.blue` `o_swatch_blue`, `light.blue` `o_swatch_cyan`, `purple` `o_swatch_magenta`, `red`, `orange`, `yellow`, `light.green` `o_swatch_lime`, `dark.green` `o_swatch_green`) and the categories of the administration chooser. `.o_colcat_bg`, `.o_colcat_left` and `.o_colcat_top` read the swatch tokens. An old class an administrator entered by hand brings its own rules. The old predefined classes `o_colcat_dark_blue`, ... have no rule any more (upgrade to 21.2, 6.1).

### 25.10 Progress Bar

**Changed in 21.2.0:** One component draws every progress bar, radial chart and pie chart (OO-10053). `ProgressBar` (`org.olat.core.gui.components.progressbar`) has segments and markers as data; the total is the sum of the segments. The component replaces `MemoryElement`, `DoneChart`, `PassedChart`, the Selectus `StackedProgressBar` and the custom bars and radial charts of the modules. Java: `ProgressBarFactory.createProgressBar(name, vc, locale)` and `ProgressBarFactory.setValue(bar, value, BarColor)`; in a form `uifactory.addProgressBar(name, i18nLabel, container)` (`ProgressBarItem`); in a table `ProgressBarCellRenderer(RenderStyle, RenderSize, LabelFormat, BarColor)`; as HTML string `CompletionBarRenderer`. Styles: `.o_progress` in `_various_modules.scss`, `.radial-progress` in `_radial-progress.scss`. GUI demo: **Progress bar**.

| Setting | Values |
|---|---|
| `setRenderStyle(RenderStyle)` | `horizontal` (default), `radial`, `pie` |
| `setRenderSize(RenderSize)` | `inline` (6em wide, in a line of text), `small` (5px high), `medium` (default), `large` (40px high) |
| `setLabelFormat(LabelFormat)` | `none` (default), `percent`, `value` ("6/10 MB"), `percentAndValue` |
| `setLabelPosition(LabelPosition)` | `auto`: in the bar for medium and large, after the bar for small and inline; `after` |
| `setSegments(List<Segment>)` | `Segment(value, BarColor, cssClass, label)`; the colour belongs to the segment; radial and pie draw one arc per segment |
| `setMarkers(List<Marker>)` | `Marker(value, BarColor, label)`: a vertical line in a horizontal bar, a line from the centre in a radial or pie chart |
| `setSegmentLabelFormat()` | `none`, `label`, `valueAndLabel`: text in the segments |
| `setMax()`, `setNoMax(true)`, `setUnitLabel()`, `setInfo()` | Maximum, no maximum (the value label has no "/max"), unit, info text after the label |
| `setAriaLabel()`, `setAriaHidden(true)`, `setCssClass()`, `setProgressAnimationEnabled(true)` | Accessible name, decorative bar, width class (`o_progress_quota` 250px, `o_progress_completion` 100px), striped animation or radial animation (`o_animateRadialProgress()`) |

| `BarColor` | Class of a bar segment | Radial class |
|---|---|---|
| `primary` | (none: `progress-bar-bg`) | (none) |
| `success`, `info`, `warning`, `danger` | `progress-bar-success`, `-info`, `-warning`, `-danger` | `radial-progress-success`, `-info`, `-warning`, `-danger` |
| `passed`, `failed` | `o_progress-bar-passed`, `o_progress-bar-failed` (`course-state-passed`, `course-state-failed`) | `radial-progress-passed`, `-failed` |
| `neutral` (also for `null`) | `o_progress-bar-neutral` (`progress-bar-neutral-bg`) | `radial-progress-neutral` |

Horizontal bar with two segments, a marker and a label after the bar:

```
<span class="o_progress o_progress_label_after" id="o_c{id}" role="img" aria-label="Members: 6 active, 2 pending of 10, minimum 5">
  <span class="progress o_progress-sm o_progress_with_markers">
    <span class="progress-bar progress-bar-success o_progress_bar_first" style="width:60%;" title="6 active" aria-hidden="true"></span>
    <span class="progress-bar progress-bar-warning" style="width:20%;" title="2 pending" aria-hidden="true"></span>
    <span class="o_progress_marker o_progress_marker_neutral" style="left:50%;" title="minimum 5" aria-hidden="true"></span>
  </span>
  <span class="o_progress_label_wrapper">80%<span class="o_progress_info">...</span></span>
</span>
```

Radial chart (`RenderStyle.radial`; `pie` adds `radial-progress-pie`):

```
<span class="o_progress" role="progressbar" aria-label="Progress" aria-valuemin="0" aria-valuemax="100" aria-valuenow="65" aria-valuetext="65%">
  <span class="radial-progress radial-progress-success [radial-progress-sm|-lg|-inline]" data-progress="65" title="65%">
    <svg viewBox="0 0 32 32" aria-hidden="true">
      <circle r="16" cx="16" cy="16" class="radial-bg"/>
      <circle r="16" cx="16" cy="16" class="radial-bar"/>      <!-- several segments: circle.radial-segment.radial-segment-{color} -->
    </svg>
    <span class="percentage"><span class="centeredWrapper"><span class="number"><span>65%</span></span></span></span>
  </span>
</span>
```

- **Accessibility:** a bar with one segment and no marker has `role="progressbar"` with `aria-valuemin`, `aria-valuemax`, `aria-valuenow` (not with `setNoMax(true)`) and `aria-valuetext`. Its name is `setAriaLabel()`, else the label of the segment, else "Progress". A bar with several segments or with markers has `role="img"` and a name built from the segments and markers ("{aria label}: 6 active, 2 pending of 10, minimum 5"). All segment and marker elements are `aria-hidden`; their text is in `title`.
- **Corners:** `o_progress_bar_first` and `o_progress_bar_full` keep the rounded corners of the bar when `o_progress_with_markers` sets `overflow: visible`.
- **Markers:** 4px wide, 5px above and below the bar, a 1px ring in `--o-bg`; the default colour is `state-danger-bg`, `o_progress_marker_{color}` sets the colour of the other `BarColor` values.

### 25.11 Empty State

**Changed in 21.2.0:** The empty state is fully responsive (OO-10068). `EmptyStateVariant` has the values `auto`, `standard` and `small`. An `EmptyState` component without a variant renders `auto`; a FlexiTable empty state without a variant renders `standard` (`AbstractFlexiTableRenderer`). The hint alignment of OO-9955 (`EmptyStateHintAlignment`) is removed again: the layout decides. Messages have no final dot. Java: `EmptyStateFactory`, `uifactory.addEmptyState(name, i18nLabel, container)` (`EmptyStateItem`), `tableEl.setEmptyStateConfig(EmptyStateConfig.builder()...build())`. Styles: `.o_empty_state` in `_various_modules.scss`. GUI demo: **Empty States**.

```
<div class="o_empty_state o_empty_auto o_empty_low" id="{domId}">     <!-- o_empty_standard / o_empty_small: no o_empty_low, no script -->
  <div class="o_empty_inner">
    <div class="o_empty_circle"><i class="o_icon o_icon_courserun" aria-hidden="true"></i></div>
    <div class="o_empty_body">
      <div class="o_empty_texts">
        <div class="o_empty_msg">No courses found</div>
        <div class="o_empty_hint">Hint text</div>                           <!-- optional -->
        <div class="o_empty_help"><a href="..." target="_blank">... <i class="o_icon o_icon_help"></i></a></div>   <!-- optional -->
      </div>
      <div class="o_empty_action">...primary button, secondary buttons...</div>   <!-- optional -->
    </div>
  </div>
  <script>o_initEmptyStateAuto('{domId}');</script>
</div>
```

| Variant | Layout |
|---|---|
| `standard` | Large: circle 80px with the icon above the texts, centred, the state fills the free height (`flex: 1 1 auto`) |
| `small` | Low: circle 56px left, texts and buttons in a row, left-aligned |
| `auto` | `o_initEmptyStateAuto()` measures the free height with the low layout: the standard layout stays only if it fits, else the class `o_empty_low` gives the low layout. A `ResizeObserver` on the parent runs the check again. Used by the table widgets of the dashboards |

- **Width:** the state is a size container (`container-type: inline-size`). Below a container width of 400px the buttons take the full width, one per line, minimum height 44px. In a popover the state has a minimum width of `min(360px, 100vw - 32px)`.
- **Dialogs:** in a modal dialog the empty state has the normal font size; only panels, portlets and peekviews make it smaller.

## 26. Colour System

**Changed in 21.2.0:** The status colours come from 8 semantic states on the palette (OO-10042). The `$o-labeled-*` variables and the `%o_labeled_<colour>` placeholders are removed. The theme emits the colour tokens of three layers as CSS custom properties (OO-9994, OO-10043, 26.1, 26.5). The modules read the tokens with `var(--o-*)` (OO-10043). `_config.scss` no longer has the 226 colour variables that nothing read. The chooser colours follow one rule for all hues and come in three chooser sets (OO-9993, 6.1).

### 26.1 Token Layers

**New in 21.2.0**

Every colour token belongs to one of three layers. The layer tells which code owns the element. It does not limit the references: a token can reference a token of any layer.

*Figure 5: The three colour token layers: base, framework, component (diagram in the HTML version)*

| Layer | Holds | Example | Map in `modules/_tokens.scss` | Tokens |
|---|---|---|---|---|
| Base | the palette with the literal colours: `--o-{hue}-{step}`, `--o-theme{n}-{step}`, the neutral scale `--o-neutral-{step}`, `--o-white`, the base colours `--o-base-{name}`; the semantic tokens; the state tokens `--o-state-{state}-{role}`; the tokens of the global elements: buttons, content text and headings | `--o-yellow-400`, `--o-base-text`, `--o-primary`, `--o-state-success-text`, `--o-btn-default-fg`, `--o-content-h1` | `$o-token-base` (base colours), `$o-token-layer-base` (global elements) | 22 semantic, 56 state, 56 element tokens, 53 shade tokens; 18 neutral steps |
| Framework | layout and generic UI elements of `org.olat.core.gui` and `org.olat.core.commons.services`: navigation bar, footer, login page, dialogs, menu tree, toolbar, scope selection, table, wizard, form elements, tags, date picker, ... | `--o-navbar-bg`, `--o-tree-link`, `--o-tag-bg` | `$o-token-layer-framework` | 490 element tokens, 48 shade tokens |
| Component | the elements of one feature module: course, course site, tests and question pool (QTI 2.1), practice, forum, chat, lectures, topic broker, folder, selectus, ... | `--o-coursesite-start-bg`, `--o-qti-menu-link`, `--o-selectus-review-glow` | `$o-token-layer-component` | 452 element tokens, 43 shade tokens |

The palette steps come from `_palette.scss`, `_palette_theme.scss`, `_palette_neutral.scss` and `modules/_palette_vars.scss`. All other tokens come from `modules/_tokens.scss`.

An **element token** is a token of the maps `$o-token-layer-base`, `$o-token-layer-framework` and `$o-token-layer-component`: 998 tokens `--o-{element}-{part}`. A **shade token** is the darker or lighter colour of an element token or a semantic token for a state, an edge or a tint, e.g. `--o-btn-primary-bg-hover` (26.5). The layer of a shade token is the layer of its token. The tokens read colours only from three scales: the palette (12 chromatic hues), the neutral scale with white and the brand ramp `theme{n}` (OO-10043). Every token is a `var()` reference: to a semantic token, to a scale step, to another token or to its base colour. A literal value remains only for the own colour of a client theme; in light no token holds a literal colour.

Goal: the modules read every colour with `var(--o-*)`. A client theme changes a colour with one CSS line, a dark mode redefines the semantic tokens, and the removal of Bootstrap ports modules that already read tokens. Spec and module inventory: OO-10043.

### 26.2 Semantic States

**New in 21.2.0**

`$o-states` in `_palette.scss` maps each state to a palette hue (`!default`, a client theme can change the hue of a state):

| State | Hue | Meaning |
|---|---|---|
| `neutral` | blue | planned, in preparation, running, information |
| `success` | green | done, valid, active, published |
| `warning` | yellow | waits for an action: review, pending, ready |
| `critical` | orange | needs attention: expired, late, declined, invalid |
| `danger` | red | failed, revoked, rejected, locked |
| `finished` | brown | finished, closed, kept for the record |
| `inactive` | slate | inactive, cancelled, in the trash, deleted, not seen |
| `highlight` | magenta | must stand out: AI, surplus |

Each state has 5 styles. All foreground colours come from the swatch of the hue and reach 4.5:1; the compile fails otherwise.

| Style | Look | Use |
|---|---|---|
| `solid` | fill of the hue, tested text colour | default status label |
| `dark` | darker fill | stronger weight: counters (`o_mid*`), deleted entries |
| `tint` | light fill, dark text | draft, preparation, in review |
| `light` | very light fill, dark text | not seen, in process |
| `text` | white fill, text and border in the text colour of the hue | outline label (`o_labeled_light`) |

Classes for new code:

```html
<span class="o_labeled o_state_success">Published</span>              <!-- solid -->
<span class="o_labeled o_state_neutral o_state_tint">Draft</span>      <!-- tint -->
<span class="o_labeled_light o_state_danger">Revoked</span>           <!-- text -->
```

The existing status classes keep their names. `$o-state-wiring` in `modules/_states.scss` assigns each of the 396 status classes (e.g. `o_repo_status_published`, `o_lp_in_progress`, `label-success`) a state and a style; the module `@extend`s the placeholder `%o_state_<state>_<style>`. The map is generated; do not edit it by hand. Two statuses have no state and are wired to the hue lime (`$o-state-hue-exceptions`): course published for coaches, topic broker enrolment running. The curriculum statuses: preparation `neutral` solid, provisional `warning` solid, confirmed and active `success` solid (confirmed and active mean the same), outline variants `o_labeled_light` in the text style of the same state. An exception has the styles of a state, but no class `.o_state_*`. The mixin `o-theme` includes `o-rules-states` after all other modules. GUI demo: Colors > tab "Badges / Status".

**New in 21.2.0:** A status label as an entry of a dropdown menu (`.dropdown-menu > li > a.o_labeled`, for example the status dropdown of a course or a question) has no fill: the text reads `dropdown-link`, hover and focus read `dropdown-link-hover-bg` and `dropdown-link-hover`, and only the icon has the colour of the state (`var(--o-sw-text)`) (`_states.scss`, OO-10156).

### 26.3 Status Colour Without a Label

**New in 21.2.0**

A component that shows a status without a label (icon, marker, progress bar, chart, timeline) takes the colour of the matching state with `o-state-color($state, $role, $style)`:

| Role | Use |
|---|---|
| `text` | text and icons on white |
| `bg`, `soft-bg` | fills |
| `border` | borders, markers, chart lines and bars |
| `fg`, `soft-fg`, `soft-border` | text on a fill, hover colour, light borders |

```scss
.o_icon_ok        { color: o-state-color("success", "text"); }
.o_lectures_absent { color: o-state-color("danger", "text") !important; }
.bar_green        { fill: o-state-color("success", "border"); }
.o_badge_added    { @extend %o_state_success_solid; }
```

`o-swatch-color($hue, $role)` returns a swatch colour of a hue for a colour that is not a status. `o-palette($hue, $step)` returns a palette step.

### 26.4 Rules for New Code

**New in 21.2.0**

1. A new status uses a state: `o_labeled o_state_<state>` in the template, or a status class added to `$o-state-wiring`. Do not set a colour on a status class in a module.
2. Choose the state by the meaning (26.2), not by the colour.
3. A status colour outside a label reads the state token `var(--o-state-<state>-<role>)` (26.5). `o-state-color()` returns the same colour at compile time, for `email.scss` and for Sass that needs the value. Do not use `$brand-success`, `$brand-danger`, `$brand-warning`, `$brand-info` or `$state-*-text` for a status.
4. A fixed colour that is not a status (rating stars, pen colours, chart series) comes from the palette (`o-palette()`), not from a hex value.
5. Do not add a Sass colour variable. A new customization point is an element token in the map of its layer (26.1, 26.5), with a reference to an existing token as default: `"my-element-border": "primary"`. The module reads `var(--o-my-element-border)`.
6. Do not use colour maths (`darken()`, `lighten()`, `mix()`, `rgba($var)`) on a palette or state colour. Use a role (`soft-fg`, `dark-bg`) or another palette step.
7. Text, surface, border, brand, link and focus colours read the semantic tokens (`var(--o-text)`, `var(--o-border)`, ...), not `$text-color`, `$gray-*` or a hex value. The unit test `ThemeColorRatchetTest` fails when a module gets more old colour references than `theme_color_baseline.properties` allows. A reference that stays by design has the marker `// o-color-keep(reason)` (26.5, **Kept references**).
8. Keep `modules/_mixins.scss` in Sass colours, without `var()`. `email.scss` uses its mixins, and mail clients do not support custom properties.
9. A colour default reads one of the three scales: the palette (12 chromatic hues, `o-palette("orange", 500)`), the neutral scale with white (`o-neutral(150)`) or the brand ramp (`o-palette("theme1", 50)`, in `_config.scss` after `$brand-primary`; only for the brand colour itself and for a default that derives from `$brand-primary`, the primary or the link tokens: a fixed blue reads `blue`, it does not follow the client brand). Do not write a hex value as a default. A colour maths default keeps its source and reads the nearest scale step of its result: `o-scale-snap($source, darken($source, 10%))`; a text or mark on a fill that must keep a ratio: `o-scale-on-color($color, $bg, $ratio)` (`_functions.scss`). Only a calculated text colour on a fill (`o-a11y-color()`, `o-on-color()`) may give a colour outside the scales. The test `tokenDefaultsReadScales` fails for a new literal.

The module rules, the Bootstrap state rules (`.btn-success`, `.btn-info`, `.btn-warning`, alerts, labels, progress bars, panels, list groups, form validation, contextual table rows, `.text-*`, `.bg-*`, `mark`), the message boxes and the evaluation form read the state tokens (26.5). The Bootstrap variables `$brand-*` and `$state-*` do not change these rules. Only the own rules of a client theme still read them (26.5, **Old state variables**).

### 26.5 Colour Tokens

**New in 21.2.0**

`modules/_tokens.scss` emits the tokens on `:root` in `theme.css`, `content.css` and `oo-docs.css`, not in `email.css` (mail clients do not support custom properties). The component library page "Colours", section "Colour Tokens", shows every token with its value and contrast for the selected theme.

**Base colours** (base layer, palette) carry the colour inputs of the theme. A client theme keeps setting the Sass variables in its config. The light defaults read the scale step of their colour (`--o-base-border: var(--o-neutral-150)`); a colour of a client theme that is no scale step stays a literal value.

| Token | Source | Semantic token | Use |
|---|---|---|---|
| `--o-base-text` | `$text-color` | `--o-text` | body text |
| `--o-base-text-muted` | `$text-muted` | `--o-text-muted` | secondary text |
| `--o-base-heading` | `$headings-color`, else `$text-color` | `--o-heading` | headings, legend, dialog title |
| `--o-base-bg` | `$body-bg` | `--o-bg` | page surface |
| `--o-base-bg-subtle` | `$panel-default-heading-bg` | `--o-bg-subtle` | panel heading, striped row |
| `--o-base-border` | `$panel-default-border` | `--o-border` | panel, divider |
| `--o-base-border-strong` | `$input-border` | `--o-border-strong` | form field |
| `--o-base-primary` | `$brand-primary` | `--o-primary` | brand fill, primary button |
| `--o-base-primary-fg` | text colour on `$brand-primary` with 4.5:1 | `--o-primary-fg` | text on primary |
| `--o-base-primary-hover` | `$brand-primary` 10 % darker (Bootstrap button hover) | `--o-primary-hover` | primary button hover |
| `--o-base-primary-text` | `$o-brand-text` | `--o-primary-text` | brand colour as text on white |
| `--o-base-link` | `$link-color` | `--o-link` | link |
| `--o-base-link-hover` | `$link-hover-color` | `--o-link-hover` | link hover |
| `--o-base-focus` | `$o-focus-color`: `$brand-primary` adjusted to 3:1 on the darkest of `$body-bg`, `$panel-default-heading-bg` and `$table-bg-accent`, or `$input-border-focus` when the theme sets it (36.6) | `--o-focus` | focus ring of every control |
| `--o-base-text-disabled` | `$btn-link-disabled-color` (Bootstrap `$gray-light`) | `--o-text-disabled` | text of a disabled control |
| `--o-base-bg-hover` | `$table-bg-hover` | `--o-bg-hover` | row or item under the pointer: level 1, the light fill, step $o-selection-hover-step (100) in the hue of the focus colour |
| `--o-base-bg-hover-subtle` | `$o-bg-hover-subtle` | `--o-bg-hover-subtle` | a large area under the pointer, e.g. a row of the course list: the subtle fill, step $o-selection-hover-subtle-step (50) in the hue of the focus colour |
| `--o-base-bg-selected` | `$table-bg-active` | `--o-bg-selected` | selected row or item: level 2, the dark fill, step $o-selection-step (200) in the hue of the focus colour |
| `--o-base-bg-raised` | `$dropdown-bg` | `--o-bg-raised` | dropdown menu, popover, dialog |
| `--o-base-border-subtle` | `$hr-border` | `--o-border-subtle` | light separator line: `hr`, list item, blockquote |
| `--o-base-shadow-color` | black, the colour of all shadows | `--o-shadow-color` | shadows |
| `--o-base-backdrop` | `$modal-backdrop-bg` | `--o-backdrop` | dark layer behind a modal dialog |
| `--o-base-scrim` | white, the colour of the light veils of the modules | `--o-scrim` | light veil over content, an image or a video (dark in a dark mode) |

Each semantic token reads its base colour: `--o-text: var(--o-base-text)`. A dark mode redefines the semantic tokens.

The light and openolat values of the last 9 tokens: `text-disabled` `#657286` (neutral-500), `bg-hover`, `bg-hover-subtle` and `bg-selected` see **Selection fills** below, `bg-raised` `#FFFFFF`, `border-subtle` `#EAECF0` (neutral-100), `shadow-color` and `backdrop` `#000000` (neutral-1000), `scrim` `#FFFFFF`. A base colour of light reads the scale step of its colour: `--o-base-text: var(--o-neutral-750)`, `--o-base-primary: var(--o-theme1-500)`. `shadow-color`, `backdrop` and `scrim` are opaque. A rule sets the transparency: `color-mix(in srgb, var(--o-backdrop) 50%, transparent)`. `--o-backdrop` is the dark layer behind a modal dialog. `--o-scrim` is the light veil over content; a dark mode redefines it as a dark colour.

**Selection fills:** a selected or hovered row has the hue of the focus colour (`$o-focus-color`) in a light version. `o-scale-tint($color, $step)` (`_functions.scss`) gives step `$step` of the scale that holds the colour: a brand ramp first, then a chromatic hue of the palette, then the neutral scale (`o-scale-holder()`). A colour on no scale (the own focus colour of a client theme) gets the step of its own ramp: `o-theme-scale()` builds it with the hue and the chroma of the colour. The two steps are set in one place in `_config.scss`: `$o-selection-hover-step` (level 1, the light fill, default 100) and `$o-selection-step` (level 2, the dark fill, default 200). `$o-selection-step` is the darker step. A large area under the pointer, where the level 1 fill is too heavy (a row of the course list), reads the subtle fill: `$o-selection-hover-subtle-step` (default 50). A step is a text step of the palette (50, 100, 200, ...): the scales have no step 75. `_config.scss` resolves `$o-focus-color` before the two Bootstrap variables.

| Level | Step | Sass variable (default) | Tokens | light | openolat |
|---|---|---|---|---|---|
| 1, light: row under the pointer, opened row and its details row | `$o-selection-hover-step`, 100 | `$table-bg-hover: o-scale-tint($o-focus-color, $o-selection-hover-step)`; `$o-table-details-bg: o-scale-tint($o-focus-color, $o-selection-hover-step)` | `bg-hover`, `table-hover-bg`, `evaluation-slider-hover-bg`, `table-details-bg` | `theme1-100` `#E1EDFF` | `theme1-100` `#DFF0F0` |
| 2, dark: selected row, opened row and its details row under the pointer | `$o-selection-step`, 200 | `$table-bg-active: o-scale-tint($o-focus-color, $o-selection-step)`; `$o-table-row-selected-color` defaults to `$table-bg-active` | `bg-selected`, `table-row-selected-bg`, `table-details-bg-hover` | `theme1-200` `#C8DFFF` | `theme1-200` `#C1E3E4` |
| subtle: a large area under the pointer (a row of the course list, the catalog and the coaching tool) | `$o-selection-hover-subtle-step`, 50 | `$o-bg-hover-subtle: o-scale-tint($o-focus-color, $o-selection-hover-subtle-step)`; `$o-coursesite-rowelem-hover-bg` defaults to `$o-bg-hover-subtle` | `bg-hover-subtle`, `coursesite-row-hover-bg` | `theme1-50` `#F2F8FF` | `theme1-50` `#F2F8F8` |
| shadow of a selected row under the pointer (the rule mixes it at 18%) | 700 | `$o-table-row-selected-hover-shadow-color: o-scale-tint($o-focus-color, 700)` | `table-row-selected-hover-shadow` | `theme1-700` `#144587` | `theme1-700` `#034F51` |

The base colours `bg-hover`, `bg-hover-subtle` and `bg-selected` search the scale of the focus colour first (`$o-token-base-scales` in `_tokens.scss`): `--o-base-bg-selected` is `var(--o-theme1-200)`, not a palette step with the same colour. The hover and the selected table tokens are own customisation points: `table-hover-bg` references `bg-hover`, `table-row-selected-bg` follows `bg-selected` while it has the same colour. The fills of the opened row read the scale steps and follow neither token (`table-details-bg` `var(--o-theme1-100)`, `table-details-bg-hover` `var(--o-theme1-200)`): a resting fill never reads a hover token. `table-details-bg-hover` (`o-table-details-bg-hover($o-table-details-bg)`, `_config.scss`) is the level 2 fill while the details row has the level 1 fill; an own colour of `$o-table-details-bg` gets the step of its scale that is 10% darker, or the computed colour. The selected fill stays under the pointer (`_table.scss`): `.o_row_selected > td` and `.o_row_selected + .o_table_row_details > td` have `!important`. A soft inner shadow marks the top and the bottom of a selected row under the pointer, also with the pointer on its details row (not on a table in it). Two vertical gradients in the cells draw the shadow: the token `table-row-selected-hover-shadow` (a dark step of the focus scale, opaque) mixed at 18% with `transparent`, fading out over 2px (`background-image: linear-gradient(to bottom, color-mix(in srgb, var(--o-table-row-selected-hover-shadow) 18%, transparent), transparent 2px), linear-gradient(to top, ...) !important`). An inset `box-shadow` with a blur also shades the left and the right edge of every cell and shows the column borders; the gradient has no horizontal edge. `!important` keeps the shadow on the sticky columns and on the opened row, whose rules set the `background` shorthand. With an opened details row the top shadow is on the row and the bottom shadow on the details row (`.table-hover > tbody > tr.o_row_selected:where(:hover, :has(+ .o_table_row_details:hover):not(:has(+ .o_table_row_details table:hover))) > td`, `tr.o_row_selected:where(:hover) + .o_table_row_details > td`, `tr.o_row_selected + .o_table_row_details:where(:hover:not(:has(table:hover))) > td`). The sticky columns of an opened striped row read `table-details-bg-hover` under the pointer (`tr:nth-child(odd).o_table_row_expanded:is(:hover, :where(:has(+ .o_table_row_details:hover):not(:has(+ .o_table_row_details table:hover)))) > .o_col_sticky_left`). In `_video_edit.scss` the selected rule of a category comes after the hover rule: the selected category keeps its fill under the pointer. The Bootstrap rule `.table-hover > tbody > tr:hover` reads `table-hover-bg` (`_bootstrap.scss` hands the token to the import); the Bootstrap `.active` row reads the Sass value `$table-bg-active`. A text of a table row has 4.5:1 on the darkest row fill (`o-table-row-darkest-bg()`, `_config.scss`; the shadow is no fill): `table-link` and `badge-row-expanded-link` (light `theme1-600`, openolat follows the link), `selectus-onhold` and `selectus-mail-disabled` (`neutral-600`), `selectus-rating-a-text`, `-b-text`, `-c-text` (`green-600`, `yellow-600`, `red-600`). The muted text `text-muted` (`neutral-500`) has 4.12:1 and 3.59:1 on the two levels in light, 4.14:1 and 3.57:1 in openolat; the link `link` has 4.47:1 and 3.89:1 in light. They have no pair on the two levels. `$dropdown-link-hover-bg` keeps `neutral-50`. A resting fill never reads a hover token: the category edit button of the video editor (`video-category-edit-bg`) and the third level of a portfolio publication list (`portfolio-publication-nested-bg`) have own tokens with `neutral-50`. The rows of the video timeline (`.o_video_timeline_box`: the channel labels and the channels are in two containers with the same order of rows) have the fills of a striped table: `:nth-child(odd)` reads `table-striped-bg`, the others `bg`, the active channel `table-row-selected-bg`. Test `selectionFillsFollowTheFocusHue`.

**State tokens:** `--o-state-{state}-{role}` for the 8 states of `$o-states` (26.2) and the roles `text`, `bg`, `fg`, `border`, `soft-bg`, `soft-fg`, `soft-border` (56 tokens). Each one reads the palette step of its hue, e.g. `--o-state-success-bg: var(--o-green-500)`, `--o-state-danger-fg: var(--o-white)`. The word "neutral" names two things: the state `neutral` (`--o-state-neutral-*`, blue: information, planned, running; the Bootstrap name is `info`) and the neutral scale of greys (`--o-neutral-{step}`, 6.1). The prefix `state-` keeps them apart.

**Element tokens:** `--o-{element}-{part}` holds the colour of one element: a global element (base layer), a framework element or a component element (26.1). 998 tokens in `$o-token-layer-base`, `$o-token-layer-framework` and `$o-token-layer-component` of `modules/_tokens.scss`. The default of an element token has one of two forms:

| Default | Tokens | Meaning | Example |
|---|---|---|---|
| `($sass-default, (tokens))` | 811 | A Sass value feeds the token. For 664 tokens it is a Sass variable of the theme config: a client theme that sets the Sass variable keeps working. For 71 tokens it is a Sass expression: the text colour that `o-a11y-color()` adjusts for the background of one rule (`"link-subtle": (o-a11y-color($link-color, $panel-default-heading-bg), ("link",))`; also for a pressed fill or the navigation bar: `competence-selected`, `toggle-text`, `navbar-tab-close`; the focus rings `navbar-focus` and `footer-focus`, 3:1 on the navigation bar and the footer; `tree-focus`, the focus colour adjusted to 3:1 on the darkest opaque row background of a tree, `o-darkest-color(o-opaque-colors(...))`), a fill that `o-a11y-color()` adjusts for its text (`selectus-rating-c-bg`), a text of a table row that `o-scale-a11y-color()` adjusts to 4.5:1 on the darkest row fill (`o-table-row-darkest-bg()`, `_config.scss`: page, striped row, row under the pointer, selected row, opened details row: `table-link`, `badge-row-expanded-link`, `selectus-onhold`, `selectus-mail-disabled`, `selectus-rating-a-text`, `-b-text`, `-c-text`), the fill of the opened row under the pointer (`table-details-bg-hover`: `o-table-details-bg-hover($o-table-details-bg)`), the text of a state while the Sass variable of the element has its default (`box-*-text`, `evaluation-*-text`; the soft text of the state for the icon `box-*-icon`; the icon of the tip and the important box, cyan 700 and violet 800, `box-tip-icon`, `box-important-icon`; the text of the state danger for the border of the error message under a form field `form-error-border`), the text of a hover or pressed state on its fill (`o-contrast-shade-text()`: `btn-primary-light-fg-hover`, `-fg-active`, the same for `btn-danger-light`, `table-filter`, `table-filter-active`, and `scope-toggle-on-hover-fg`), or a computed fill (`page-code-box-bg`), or a state colour (`lecture-rollcall-pending`, `user-status-inactive-border`: `o-state-color("inactive", "bg")`; `qpool-arrow-draft-border`: `o-state-color("neutral", "bg")`), or the colour of a removed shorthand border (`activity-add-border`: `o-state-color("success", "bg")`), or a swatch role (`figure-card-icon-blue`: `o-swatch-color("blue", "tint-fg")`), or a function of the theme config (`highscore-position-title`: `o-hs-position-title-color()`), or the opaque colour of a translucent Sass value (`swiper-button-hover-shadow`: `color.change($btn-default-border, $alpha: 1)`), or the nearest scale step of a Bootstrap colour maths (`help-block`: `o-scale-snap($text-color, o-lighter($text-color, 25%))`). For 77 tokens it is a fixed colour without a Sass variable: a scale step (`"rating-star": (o-palette("yellow", 400), ())`, `"card-border": (o-neutral(150), ())`, the dark text of the contact tracing confirmation `"contact-tracing-confirmation-fg": (o-palette("lime", 900), ())`; also `labeled-fg`, `selectus-rating-b-fg` (`o-neutral(950)`), `navbar-highlight`, `not-available-dark`, `selectus-rating-a-bg`, `selectus-onhold-decision`, `course-style-border` and the borders of the removed shorthand variables `card-border`, `widget-border`, `dashboard-widget-border`, `table-details-container-border`, `repo-info-border`, `repo-info-separator-border`, `empty-border`, `icon-panel-border`, `assessment-inspection-border`, `curriculum-widget-border`, `curriculum-widget-card-border`, `highscore-podium-border`, `user-info-border`, `user-info-profile-border`, `user-info-portrait-border`, `panel-authentication-border`, `step-border`, `ac-billing-address-border`, `folder-row-thumbnail-image-border`, `topicbroker-placeholder-title-abbr-border`, the one-time code field `otp-*`, the recorder `recorder-*`, the sticky table columns, the drop target of the menu tree, the Bootstrap colours of `mark`, `fieldset`, the close button and the print rules (`mark-fg`, `fieldset-border`, `close-shadow`, `print-*`) and 5 more; no default holds a literal colour). The Sass value must be a colour or `transparent`: `none`, `inherit`, an invalid hex value or `!important` stops the compile. The fills of the menu tree (`tree-bg`, `tree-link-bg`, `tree-link-active-bg`) and of the centre and the right column (`main-center-bg`, `main-right-bg`) are `transparent` by default. A named Sass variable with a translucent default feeds the token with that value: `"login-bg": ($o-login-bg-color, ())` emits `--o-base-login-bg: color-mix(in srgb, var(--o-scrim) 95%, transparent)`; such a token has no contrast pair and no shade token (the compile stops). A rule reads the token or an element token with a reference to it. No module calls `o-a11y-color()`. | `"navbar-bg": ($o-navbar-bg, ("bg",))` |
| `"token-name"` | 186 | A reference to another token. There is no Sass variable: a client theme changes the token with `$o-tokens`. A loop or an unknown name stops the compile. | `"selectus-review-glow": "primary"` emits `--o-selectus-review-glow: var(--o-primary)`; `"qti-menu-link": "tree-link"` emits `var(--o-tree-link)` |

An element token reads, in this order:

1. the value of `$o-tokens` for it (client override, see below);
2. its reference default `"token-name"`;
3. the first token of its list whose default has the colour of the Sass value; the element token then follows an override of that token;
4. the scale step with the same colour: palette, brand ramp, neutral scale or white;
5. its base colour `--o-base-{name}`, a literal value next to the token: the own colour of a client theme or a calculated text colour.

The light theme has these defaults. "Sass default" is `-` for a token with a reference default. The groups are the comments of the maps in `modules/_tokens.scss`.

**Base layer: global elements** (`$o-token-layer-base`, 56 tokens: 45 with a Sass default, 11 with a reference default):

| Group | Token | Sass default | Default in light |
|---|---|---|---|
| Buttons | `--o-btn-primary-bg` | `$btn-primary-bg` | `var(--o-primary)` |
| Buttons | `--o-btn-primary-fg` | `$btn-primary-color` | `var(--o-primary-fg)` |
| Buttons | `--o-btn-primary-border` | `$btn-primary-border` | `var(--o-theme1-600)` |
| Buttons | `--o-btn-default-bg` | `$btn-default-bg` | `var(--o-bg)` |
| Buttons | `--o-btn-default-fg` | `$btn-default-color` | `var(--o-text)` |
| Buttons | `--o-btn-default-border` | `$btn-default-border` | `var(--o-neutral-500)` |
| Buttons | `--o-btn-dirty-bg` | `$o-button-dirty-bg` | `var(--o-state-warning-bg)` |
| Buttons | `--o-btn-dirty-fg` | `$o-button-dirty-color` | `var(--o-state-warning-fg)` |
| Buttons | `--o-btn-dirty-border` | `$o-button-dirty-border` | `var(--o-yellow-400)` |
| Buttons | `--o-btn-ghost-fg` | - | `var(--o-link)` |
| Buttons | `--o-btn-ghost-bg` | `$o-button-ghost-background-color` | `transparent` (base colour) |
| Buttons | `--o-btn-ghost-border` | `$o-button-ghost-border-color` | `transparent` (base colour) |
| Buttons | `--o-btn-ghost-hover-fg` | `$o-button-ghost-hover-color` | `var(--o-link)` |
| Buttons | `--o-btn-ghost-hover-bg` | `$o-button-ghost-hover-background-color` | `transparent` (base colour) |
| Buttons | `--o-btn-ghost-hover-border` | `$o-button-ghost-hover-border-color` | `var(--o-link)` |
| Buttons | `--o-btn-mega-bg` | `$o-button-mega-bg-color` | `var(--o-white)` |
| Buttons | `--o-btn-mega-hover-bg` | `$o-button-mega-hover-bg-color` | `var(--o-neutral-150)` |
| Buttons | `--o-btn-primary-light-bg` | `$o-button-primary-light-bg` | `var(--o-white)` |
| Buttons | `--o-btn-primary-light-fg` | `$o-button-primary-light-color` | `var(--o-theme1-500)` |
| Buttons | `--o-btn-primary-light-border` | `$o-button-primary-light-border` | `var(--o-btn-primary-light-fg)` |
| Buttons | `--o-btn-primary-light-hover-bg` | `$o-button-primary-light-hover-bg` | `var(--o-btn-primary-light-fg)` |
| Buttons | `--o-btn-primary-light-hover-fg` | `$o-button-primary-light-hover-color` | `var(--o-btn-primary-light-bg)` |
| Buttons | `--o-btn-primary-light-hover-border` | `$o-button-primary-light-hover-border` | `var(--o-neutral-500)` |
| Buttons | `--o-btn-danger-light-bg` | `$o-button-danger-light-bg` | `var(--o-white)` |
| Buttons | `--o-btn-danger-light-fg` | `$o-button-danger-light-color` | `var(--o-red-500)` |
| Buttons | `--o-btn-danger-light-border` | `$o-button-danger-light-border` | `var(--o-btn-danger-light-fg)` |
| Buttons | `--o-btn-danger-light-hover-bg` | `$o-button-danger-light-hover-bg` | `var(--o-btn-danger-light-fg)` |
| Buttons | `--o-btn-danger-light-hover-fg` | `$o-button-danger-light-hover-color` | `var(--o-btn-danger-light-bg)` |
| Buttons | `--o-btn-danger-light-hover-border` | `$o-button-danger-light-hover-border` | `var(--o-btn-danger-light-fg)` |
| Buttons | `--o-btn-primary-light-fg-hover` | `o-contrast-shade-text($o-button-primary-light-color, $o-button-primary-light-bg, 10%)`: the text on the fill of the mixin states | `var(--o-btn-primary-light-fg)` |
| Buttons | `--o-btn-primary-light-fg-active` | the same with 17%: the text on the pressed fill | `var(--o-btn-primary-light-fg)` |
| Buttons | `--o-btn-danger-light-fg-hover` | `o-contrast-shade-text($o-button-danger-light-color, $o-button-danger-light-bg, 10%)` | `var(--o-btn-danger-light-fg)` |
| Buttons | `--o-btn-danger-light-fg-active` | the same with 17% | `var(--o-btn-danger-light-fg)` |
| Buttons | `--o-btn-danger-bg` | - | `var(--o-state-danger-bg)` |
| Buttons | `--o-btn-danger-fg` | - | `var(--o-state-danger-fg)` |
| Buttons | `--o-btn-danger-border` | - | `var(--o-state-danger-border)` |
| Content text and headings | `--o-content-header` | `$o-content-header-base-color` | `var(--o-heading)` |
| Content text and headings | `--o-content-link` | `$o-content-link-color` | `var(--o-link)` |
| Content text and headings | `--o-content-link-hover` | `$o-content-link-hover-color` | `var(--o-link-hover)` |
| Content text and headings | `--o-content-bg` | - | `var(--o-bg)` |
| Content text and headings | `--o-content-dimmed` | `$o-content-dimmed-color` | `var(--o-text-muted)` |
| Content text and headings | `--o-content-disabled` | - | `var(--o-text-muted)` |
| Content text and headings | `--o-content-h1` | - | `var(--o-content-header)` |
| Content text and headings | `--o-content-h2` | - | `var(--o-content-header)` |
| Content text and headings | `--o-content-h3` | - | `var(--o-content-header)` |
| Content text and headings | `--o-content-h4` | - | `var(--o-content-header)` |
| Content text and headings | `--o-content-h5` | `$o-content-h5-color` | `var(--o-content-header)` |
| Content text and headings | `--o-content-text` | - | `var(--o-text)` |
| Content text and headings | `--o-content-hr` | `$o-content-hr-color` | `var(--o-neutral-100)` |
| Content text and headings | `--o-content-fieldset-legend` | `$o-content-fieldset-legend-color` | `var(--o-text)` |
| Content text and headings | `--o-content-border-box-border` | `$o-content-border-box-border` | `var(--o-neutral-500)` |
| Content text and headings | `--o-content-table-border` | `$o-content-table-border` | `var(--o-neutral-500)` |
| Content text and headings | `--o-content-border-img-border` | `$o-content-border-img-border` | `var(--o-thumbnail-border)` |
| Content text and headings | `--o-content-table-header-bg` | `$gray-lighter` | `var(--o-neutral-100)` |
| Content text and headings | `--o-content-table-bordered-header-bg` | `$gray-base` | `var(--o-neutral-1000)` |
| Links | `--o-link-subtle` | `o-a11y-color($link-color, $panel-default-heading-bg)` | `var(--o-link)` |

**Framework layer** (`$o-token-layer-framework`, 490 tokens: 411 with a Sass default, 79 with a reference default):

| Group | Token | Sass default | Default in light |
|---|---|---|---|
| Alert and message boxes | `--o-alert-close` | `$gray-light` | `var(--o-neutral-500)` |
| Alert and message boxes | `--o-alert-close-hover` | `$gray` | `var(--o-neutral-600)` |
| Alert and message boxes | `--o-message-table-border` | `$gray-dark` | `var(--o-neutral-800)` |
| Blockquote and code blocks | `--o-blockquote-border` | `$blockquote-border-color` | `var(--o-border-subtle)` |
| Blockquote and code blocks | `--o-code-block-bg` | `$pre-bg` | `var(--o-neutral-50)` |
| Blockquote and code blocks | `--o-code-block-fg` | `$pre-color` | `var(--o-neutral-800)` |
| Blockquote and code blocks | `--o-code-block-border` | `$pre-border-color` | `var(--o-base-code-block-border)` |
| Bootstrap components | `--o-mark-fg` | `o-neutral(1000)` | `var(--o-neutral-1000)` |
| Bootstrap components | `--o-heading-small` | `$headings-small-color` | `var(--o-text-muted)` |
| Bootstrap components | `--o-blockquote-small` | `$blockquote-small-color` | `var(--o-text-muted)` |
| Bootstrap components | `--o-text-emphasis-primary` | `$brand-primary` | `var(--o-primary)` |
| Bootstrap components | `--o-help-block` | `o-scale-snap($text-color, o-lighter($text-color, 25%))` | `var(--o-text-muted)` |
| Bootstrap components | `--o-kbd-fg` | `$kbd-color` | `var(--o-white)` |
| Bootstrap components | `--o-kbd-bg` | `$kbd-bg` | `var(--o-neutral-800)` |
| Bootstrap components | `--o-fieldset-border` | `o-neutral(400)` | `var(--o-neutral-400)` |
| Bootstrap components | `--o-print-text` | `o-neutral(1000)` | `var(--o-neutral-1000)` |
| Bootstrap components | `--o-print-border` | `o-neutral(450)` | `var(--o-neutral-450)` |
| Bootstrap components | `--o-print-table-bg` | `o-neutral(0)` | `var(--o-white)` |
| Bootstrap components | `--o-print-table-border` | - | `var(--o-table-border)` |
| Bootstrap components | `--o-thumbnail-bg` | `$thumbnail-bg` | `var(--o-bg)` |
| Bootstrap components | `--o-thumbnail-caption` | `$thumbnail-caption-color` | `var(--o-text)` |
| Bootstrap components | `--o-table-bg` | `$table-bg` | `var(--o-base-table-bg)` |
| Bootstrap components | `--o-table-active-bg` | `$table-bg-active` | `var(--o-bg-selected)` |
| Bootstrap components | `--o-input-border` | `$input-border` | `var(--o-border-strong)` |
| Bootstrap components | `--o-input-group-addon-bg` | `$input-group-addon-bg` | `var(--o-neutral-50)` |
| Bootstrap components | `--o-input-group-addon-border` | `$input-group-addon-border-color` | `var(--o-input-border)` |
| Bootstrap components | `--o-dropdown-link-disabled` | `$dropdown-link-disabled-color` | `var(--o-text-disabled)` |
| Bootstrap components | `--o-dropdown-header` | `$dropdown-header-color` | `var(--o-text-muted)` |
| Bootstrap components | `--o-nav-link-hover-bg` | `$nav-link-hover-bg` | `var(--o-neutral-100)` |
| Bootstrap components | `--o-nav-disabled-link` | `$nav-disabled-link-color` | `var(--o-text-disabled)` |
| Bootstrap components | `--o-nav-disabled-link-hover` | `$nav-disabled-link-hover-color` | `var(--o-nav-disabled-link)` |
| Bootstrap components | `--o-nav-tabs-border` | `$nav-tabs-border-color` | `var(--o-border)` |
| Bootstrap components | `--o-nav-tabs-link-hover-border` | `$nav-tabs-link-hover-border-color` | `var(--o-border-subtle)` |
| Bootstrap components | `--o-nav-tabs-active-link` | `$nav-tabs-active-link-hover-color` | `var(--o-neutral-600)` |
| Bootstrap components | `--o-nav-tabs-active-link-bg` | `$nav-tabs-active-link-hover-bg` | `var(--o-bg)` |
| Bootstrap components | `--o-nav-tabs-active-link-border` | `$nav-tabs-active-link-hover-border-color` | `var(--o-nav-tabs-border)` |
| Bootstrap components | `--o-nav-pills-active-link` | `$nav-pills-active-link-hover-color` | `var(--o-primary-fg)` |
| Bootstrap components | `--o-nav-pills-active-link-bg` | `$nav-pills-active-link-hover-bg` | `var(--o-primary)` |
| Bootstrap components | `--o-breadcrumb-bg` | `$breadcrumb-bg` | `var(--o-neutral-50)` |
| Bootstrap components | `--o-breadcrumb-separator` | `$breadcrumb-color` | `var(--o-neutral-300)` |
| Bootstrap components | `--o-breadcrumb-active` | `$breadcrumb-active-color` | `var(--o-text-muted)` |
| Bootstrap components | `--o-pager-hover-bg` | `$pager-hover-bg` | `var(--o-neutral-100)` |
| Bootstrap components | `--o-pager-disabled` | `$pager-disabled-color` | `var(--o-text-disabled)` |
| Bootstrap components | `--o-pagination-fg` | `$pagination-color` | `var(--o-text)` |
| Bootstrap components | `--o-pagination-bg` | `$pagination-bg` | `var(--o-bg)` |
| Bootstrap components | `--o-pagination-border` | `$pagination-border` | `var(--o-neutral-500)` |
| Bootstrap components | `--o-pagination-hover-bg` | `$pagination-hover-bg` | `var(--o-neutral-100)` |
| Bootstrap components | `--o-pagination-hover-border` | `$pagination-hover-border` | `var(--o-pagination-border)` |
| Bootstrap components | `--o-pagination-active-fg` | `$pagination-active-color` | `var(--o-primary-fg)` |
| Bootstrap components | `--o-pagination-active-bg` | `$pagination-active-bg` | `var(--o-primary)` |
| Bootstrap components | `--o-pagination-active-border` | `$pagination-active-border` | `var(--o-pagination-active-bg)` |
| Bootstrap components | `--o-pagination-disabled-fg` | `$pagination-disabled-color` | `var(--o-text-disabled)` |
| Bootstrap components | `--o-pagination-disabled-bg` | `$pagination-disabled-bg` | `var(--o-pagination-bg)` |
| Bootstrap components | `--o-pagination-disabled-border` | `$pagination-disabled-border` | `var(--o-pagination-border)` |
| Bootstrap components | `--o-label-fg` | `$label-color` | `var(--o-white)` |
| Bootstrap components | `--o-label-link-hover` | `$label-link-hover-color` | `var(--o-label-fg)` |
| Bootstrap components | `--o-label-default-bg` | `$label-default-bg` | `var(--o-neutral-500)` |
| Bootstrap components | `--o-label-default-fg` | - | `var(--o-label-fg)` |
| Bootstrap components | `--o-label-primary-bg` | `$label-primary-bg` | `var(--o-primary)` |
| Bootstrap components | `--o-label-primary-fg` | - | `var(--o-label-fg)` |
| Bootstrap components | `--o-badge-active-fg` | `$badge-active-color` | `var(--o-link)` |
| Bootstrap components | `--o-badge-active-bg` | `$badge-active-bg` | `var(--o-bg)` |
| Bootstrap components | `--o-badge-link-hover` | `$badge-link-hover-color` | `var(--o-white)` |
| Bootstrap components | `--o-jumbotron-bg` | `$jumbotron-bg` | `var(--o-neutral-100)` |
| Bootstrap components | `--o-progress-bg` | `$progress-bg` | `var(--o-neutral-50)` |
| Bootstrap components | `--o-list-group-bg` | `$list-group-bg` | `var(--o-bg)` |
| Bootstrap components | `--o-list-group-border` | `$list-group-border` | `var(--o-border)` |
| Bootstrap components | `--o-list-group-disabled` | `$list-group-disabled-color` | `var(--o-text-disabled)` |
| Bootstrap components | `--o-list-group-disabled-bg` | `$list-group-disabled-bg` | `var(--o-neutral-100)` |
| Bootstrap components | `--o-list-group-active-fg` | `$list-group-active-color` | `var(--o-primary-fg)` |
| Bootstrap components | `--o-list-group-active-bg` | `$list-group-active-bg` | `var(--o-primary)` |
| Bootstrap components | `--o-list-group-active-border` | `$list-group-active-border` | `var(--o-list-group-active-bg)` |
| Bootstrap components | `--o-list-group-link` | `$list-group-link-color` | `var(--o-neutral-600)` |
| Bootstrap components | `--o-list-group-link-hover` | `$list-group-link-hover-color` | `var(--o-list-group-link)` |
| Bootstrap components | `--o-list-group-hover-bg` | `$list-group-hover-bg` | `var(--o-neutral-50)` |
| Bootstrap components | `--o-panel-default-heading-fg` | `$panel-default-text` | `var(--o-neutral-800)` |
| Bootstrap components | `--o-panel-default-heading-bg` | `$panel-default-heading-bg` | `var(--o-bg-subtle)` |
| Bootstrap components | `--o-panel-default-badge-fg` | - | `var(--o-panel-default-heading-bg)` |
| Bootstrap components | `--o-panel-default-badge-bg` | - | `var(--o-panel-default-heading-fg)` |
| Bootstrap components | `--o-panel-footer-bg` | `$panel-footer-bg` | `var(--o-panel-default-heading-bg)` |
| Bootstrap components | `--o-panel-inner-border` | `$panel-inner-border` | `var(--o-panel-default-border)` |
| Bootstrap components | `--o-panel-success-badge-fg` | - | `var(--o-state-success-soft-bg)` |
| Bootstrap components | `--o-panel-info-badge-fg` | - | `var(--o-state-neutral-soft-bg)` |
| Bootstrap components | `--o-panel-warning-badge-fg` | - | `var(--o-state-warning-soft-bg)` |
| Bootstrap components | `--o-panel-danger-badge-fg` | - | `var(--o-state-danger-soft-bg)` |
| Bootstrap components | `--o-well-bg` | `$well-bg` | `var(--o-neutral-50)` |
| Bootstrap components | `--o-well-border` | `$well-border` | `var(--o-border)` |
| Bootstrap components | `--o-close-fg` | `$close-color` | `var(--o-neutral-1000)` |
| Bootstrap components | `--o-close-shadow` | `o-neutral(0)` | `var(--o-white)` |
| Bootstrap components | `--o-modal-content-bg` | `$modal-content-bg` | `var(--o-bg-raised)` |
| Bootstrap components | `--o-modal-footer-border` | `$modal-footer-border-color` | `var(--o-modal-header-border)` |
| Bootstrap components | `--o-tooltip-bg` | `$tooltip-bg` | `var(--o-neutral-1000)` |
| Bootstrap components | `--o-tooltip-fg` | `$tooltip-color` | `var(--o-white)` |
| Bootstrap components | `--o-tooltip-arrow` | `$tooltip-arrow-color` | `var(--o-tooltip-bg)` |
| Bootstrap components | `--o-popover-arrow-outer` | `$popover-arrow-outer-color` | `var(--o-base-popover-arrow-outer)` |
| Bootstrap components | `--o-popover-arrow` | `$popover-arrow-color` | `var(--o-popover-bg)` |
| Bookmarks | `--o-bookmark` | `$o-bookmark-color` | `var(--o-red-600)` |
| Comments | `--o-comment-highlight-glow` | - | `var(--o-state-warning-bg)` |
| Cards and fact sheet | `--o-card-hover` | - | `var(--o-primary)` |
| Cards and fact sheet | `--o-card-title` | - | `var(--o-coursesite-title)` |
| Cards and fact sheet | `--o-fact-icon` | - | `var(--o-primary)` |
| Cards and fact sheet | `--o-widget-subtitle` | `$o-widget-subtitle-color` | `var(--o-neutral-500)` |
| Cards and fact sheet | `--o-widget-text-additional` | `$o-widget-text-additional-color` | `var(--o-neutral-500)` |
| Cards and fact sheet | `--o-widget-figure-desc` | `$o-widget-figure-desc-color` | `var(--o-neutral-900)` |
| Cards and fact sheet | `--o-dashboard-widget-bg` | `$o-dashboard-widget-bg-color` | `var(--o-panel-bg)` |
| Cards and fact sheet | `--o-dashboard-widget-header-footer-bg` | `$o-dashboard-widget-header-footer-bg-color` | `var(--o-neutral-25)` |
| Cards and fact sheet | `--o-dashboard-widget-table-bg` | `$o-dashboard-widget-table-bg-color` | `var(--o-white)` |
| Cards and fact sheet | `--o-fact-icon-bg` | `$o-fact-icon-bg-color` | `var(--o-base-fact-icon-bg)` |
| Cards and fact sheet | `--o-card-border` | `o-neutral(150)` | `var(--o-neutral-150)` |
| Cards and fact sheet | `--o-card-bg` | `$o-card-bg-color` | `var(--o-neutral-25)` |
| Cards and fact sheet | `--o-widget-border` | `o-neutral(150)` | `var(--o-neutral-150)` |
| Cards and fact sheet | `--o-fact-sheet-border` | - | `var(--o-repo-info-border)` |
| Cards and fact sheet | `--o-fact-sheet-separator-border` | - | `var(--o-repo-info-separator-border)` |
| Cards and fact sheet | `--o-dashboard-widget-border` | `o-neutral(150)` | `var(--o-neutral-150)` |
| Charts | `--o-chart-help-line` | `$gray-light` | `var(--o-neutral-500)` |
| Charts | `--o-chart-bar-light` | `$o-d3chart-light` | `var(--o-theme1-450)` |
| Charts | `--o-chart-bar-dark` | `$o-d3chart-dark` | `var(--o-theme1-700)` |
| Charts | `--o-chart-default` | `$o-d3chart-default` | `var(--o-primary)` |
| Charts | `--o-radar-chart-grid` | `o-neutral(300)` | `var(--o-neutral-300)` |
| Charts | `--o-radar-chart-axis` | - | `var(--o-bg)` |
| Charts | `--o-radar-chart-level` | - | `var(--o-text-muted)` |
| Charts | `--o-radar-chart-axis-label` | - | `var(--o-text)` |
| Charts | `--o-radar-chart-legend` | - | `var(--o-text-muted)` |
| Charts | `--o-radar-chart-tooltip` | - | `var(--o-text)` |
| Context help | `--o-chelp-bg` | `$o-chelp-bg` | `var(--o-btn-primary-bg)` |
| Context help | `--o-chelp-border` | `$o-chelp-border` | `var(--o-btn-primary-border)` |
| Context help | `--o-chelp-fg` | - | `var(--o-btn-primary-fg)` |
| Context help | `--o-chelp-tooltip` | `$o-chelp-tooltip-color` | `var(--o-text-muted)` |
| Glossary | `--o-gloss-tooltip-border` | `$o-gloss-tooltip-border-color` | `var(--o-neutral-400)` |
| Date component and date picker | `--o-datecomp-day-bg` | - | `var(--o-bg)` |
| Date component and date picker | `--o-datecomp-day-fg` | - | `var(--o-text)` |
| Date component and date picker | `--o-datecomp-month-bg` | - | `var(--o-primary)` |
| Date component and date picker | `--o-datecomp-month-fg` | `$o-datecomp-month-color` | `var(--o-white)` |
| Date component and date picker | `--o-datecomp-border` | `$o-datecomp-border` | `var(--o-neutral-600)` |
| Date component and date picker | `--o-datepicker-today-border` | - | `var(--o-primary)` |
| Date component and date picker | `--o-datepicker-today` | - | `var(--o-primary)` |
| Date component and date picker | `--o-day-nav-day-bg` | `$o-day-nav-day-bg-color` | `var(--o-white)` |
| Date component and date picker | `--o-day-nav-day-hover-border` | `$o-day-nav-day-hover-border-color` | `var(--o-neutral-450)` |
| Date component and date picker | `--o-day-nav-day-selected-bg` | `$o-day-nav-day-selected-bg-color` | `var(--o-primary)` |
| Date component and date picker | `--o-day-nav-day-selected-fg` | `$o-day-nav-day-selected-color` | `var(--o-primary-fg)` |
| Date component and date picker | `--o-day-nav-day-weekend-bg` | `$o-day-nav-day-weekend-bg-color` | `var(--o-neutral-25)` |
| Dialogs | `--o-dialog-header` | `$o-dialog-header-color` | `var(--o-primary-text)` |
| Dialogs | `--o-dialog-header-bg` | `$o-dialog-header-background` | `var(--o-neutral-25)` |
| Dialogs | `--o-dialog-footer-bg` | `$o-dialog-footer-background` | `var(--o-dialog-header-bg)` |
| Dropdown menus | `--o-dropdown-link` | `$dropdown-link-color` | `var(--o-neutral-800)` |
| Dropdown menus | `--o-dropdown-link-hover` | `$dropdown-link-hover-color` | `var(--o-neutral-900)` |
| Dropdown menus | `--o-dropdown-link-hover-bg` | `$dropdown-link-hover-bg` | `var(--o-neutral-50)` |
| Dropdown menus | `--o-dropdown-divider` | `$dropdown-divider-bg` | `var(--o-neutral-150)` |
| Dropdown menus | `--o-dropdown-border` | `$dropdown-border` | `var(--o-base-dropdown-border)` |
| Dropdown menus | `--o-dropdown-link-active` | `$dropdown-link-active-color` | `var(--o-primary-fg)` |
| Dropdown menus | `--o-dropdown-link-active-bg` | `$dropdown-link-active-bg` | `var(--o-primary)` |
| Empty state and indicators | `--o-box-plot-values` | - | `var(--o-primary)` |
| Empty state and indicators | `--o-box-plot-quartile-fill` | `$o-box-plot-quartile-fill` | `var(--o-theme1-100)` |
| Empty state and indicators | `--o-box-plot-axis` | `$o-box-plot-axis-color` | `var(--o-neutral-800)` |
| Empty state and indicators | `--o-empty-msg` | `$o-empty-msg-color` | `var(--o-text)` |
| Empty state and indicators | `--o-empty-panel-icon` | - | `var(--o-primary)` |
| Empty state and indicators | `--o-empty-border` | `o-neutral(150)` | `var(--o-neutral-150)` |
| Empty state and indicators | `--o-empty-indicator` | `$o-empty-indicator-color` | `var(--o-neutral-700)` |
| Empty state and indicators | `--o-empty-icon` | `$o-empty-icon-color` | `var(--o-neutral-300)` |
| Empty state and indicators | `--o-empty-panel-icon-bg` | `$o-empty-panel-icon-bg-color` | `var(--o-base-empty-panel-icon-bg)` |
| Empty state and indicators | `--o-icon-panel-border` | `o-neutral(150)` | `var(--o-neutral-150)` |
| Empty state and indicators | `--o-icon-panel-icon-bg` | `$o-icon-panel-icon-bg-color` | `var(--o-neutral-25)` |
| Empty state and indicators | `--o-icon-panel-content-bg` | `$o-icon-panel-content-bg-color` | `var(--o-panel-bg)` |
| Empty state and indicators | `--o-not-available-dark` | `o-neutral(1000)` | `var(--o-neutral-1000)` |
| Empty state and indicators | `--o-not-available-light` | `o-neutral(0)` | `var(--o-white)` |
| Empty state and indicators | `--o-indicator-label` | - | `var(--o-text-muted)` |
| Empty state and indicators | `--o-indicator-separator-border` | `$o-dialog-cn-box-border-color` | `var(--o-border)` |
| Empty state and indicators | `--o-speedometer-not-border` | `$o-o_speedometer-not-border-color` | `var(--o-neutral-100)` |
| Empty state and indicators | `--o-speedometer-default-border` | `$o-o_speedometer-default-border-color` | `var(--o-state-neutral-border)` |
| Empty state and indicators | `--o-speedometer-success-border` | `$o-o_speedometer-success-border-color` | `var(--o-state-success-border)` |
| Empty state and indicators | `--o-speedometer-warning-border` | `$o-o_speedometer-warning-border-color` | `var(--o-yellow-500)` |
| Empty state and indicators | `--o-speedometer-danger-border` | `$o-o_speedometer-danger-border-color` | `var(--o-state-danger-border)` |
| Empty state and indicators | `--o-speedometer-default-text` | `$o-o_speedometer-default-border-color` | `var(--o-speedometer-default-border)` |
| Empty state and indicators | `--o-speedometer-success-text` | `$o-o_speedometer-success-border-color` | `var(--o-speedometer-success-border)` |
| Empty state and indicators | `--o-speedometer-warning-text` | `$o-o_speedometer-warning-border-color` | `var(--o-speedometer-warning-border)` |
| Empty state and indicators | `--o-speedometer-danger-text` | `$o-o_speedometer-danger-border-color` | `var(--o-speedometer-danger-border)` |
| Empty state and indicators | `--o-radial-progress-addon` | - | `var(--o-text-muted)` |
| Empty state and indicators | `--o-radial-progress-inset-bg` | `$o-radial-progress-inset-color` | `var(--o-white)` |
| Empty state and indicators | `--o-radial-progress-circle-bg` | `$o-radial-progress-circle-bg` | `var(--o-neutral-100)` |
| Empty state and indicators | `--o-radial-progress-circle` | `$o-radial-progress-circle-color` | `var(--o-progress-bar-bg)` |
| Empty state and indicators | `--o-radial-progress-number` | `$o-radial-progress-number-color` | `var(--o-progress-bar-bg)` |
| Empty state and indicators | `--o-radial-progress-circle-success` | `$o-radial-progress-circle-success-color` | `var(--o-state-success-bg)` |
| Empty state and indicators | `--o-radial-progress-percentage-success` | `$o-radial-progress-percentage-success-color` | `var(--o-state-success-text)` |
| Empty state and indicators | `--o-radial-progress-circle-neutral` | `$o-radial-progress-circle-neutral-color` | `var(--o-progress-bar-neutral-bg)` |
| Empty state and indicators | `--o-radial-progress-percentage-neutral` | `$o-radial-progress-percentage-neutral-color` | `var(--o-state-success-text)` |
| Empty state and indicators | `--o-radial-progress-circle-info` | `$o-radial-progress-circle-info-color` | `var(--o-state-neutral-bg)` |
| Empty state and indicators | `--o-radial-progress-percentage-info` | `$o-radial-progress-percentage-info-color` | `var(--o-state-neutral-text)` |
| Empty state and indicators | `--o-radial-progress-circle-danger` | `$o-radial-progress-circle-danger-color` | `var(--o-state-danger-bg)` |
| Empty state and indicators | `--o-radial-progress-percentage-danger` | `$o-radial-progress-percentage-danger-color` | `var(--o-state-danger-text)` |
| Empty state and indicators | `--o-radial-progress-circle-warning` | `$o-radial-progress-circle-warning-color` | `var(--o-state-warning-bg)` |
| Empty state and indicators | `--o-radial-progress-percentage-warning` | `$o-radial-progress-percentage-warning-color` | `var(--o-state-warning-text)` |
| Empty state and indicators | `--o-radial-progress-passed-glyph` | - | `var(--o-state-success-soft-bg)` |
| Empty state and indicators | `--o-radial-progress-failed-glyph` | - | `var(--o-state-danger-soft-bg)` |
| Figure cards | `--o-figure-card-figure` | - | `var(--o-primary)` |
| Figure cards | `--o-figure-card-icon` | `$o-figure-card-icon-color` | `var(--o-primary)` |
| Figure cards | `--o-figure-card-bg` | `$o-figure-card-bg-color` | `var(--o-white)` |
| Figure cards | `--o-figure-card-icon-bg` | `$o-figure-card-icon-bg-color` | `var(--o-base-figure-card-icon-bg)` |
| Figure cards | `--o-figure-card-icon-blue` | `o-swatch-color("blue", "tint-fg")` | `var(--o-blue-900)` |
| Figure cards | `--o-figure-card-icon-blue-bg` | `o-swatch-color("blue", "tint-bg")` | `var(--o-blue-300)` |
| Figure cards | `--o-figure-card-icon-green` | `o-swatch-color("green", "tint-fg")` | `var(--o-green-900)` |
| Figure cards | `--o-figure-card-icon-green-bg` | `o-swatch-color("green", "tint-bg")` | `var(--o-green-300)` |
| Figure cards | `--o-figure-card-icon-yellow` | `o-swatch-color("yellow", "tint-fg")` | `var(--o-yellow-900)` |
| Figure cards | `--o-figure-card-icon-yellow-bg` | `o-swatch-color("yellow", "tint-bg")` | `var(--o-yellow-200)` |
| Figure cards | `--o-figure-card-icon-orange` | `o-swatch-color("orange", "tint-fg")` | `var(--o-orange-900)` |
| Figure cards | `--o-figure-card-icon-orange-bg` | `o-swatch-color("orange", "tint-bg")` | `var(--o-orange-300)` |
| Figure cards | `--o-figure-card-icon-red` | `o-swatch-color("red", "tint-fg")` | `var(--o-red-900)` |
| Figure cards | `--o-figure-card-icon-red-bg` | `o-swatch-color("red", "tint-bg")` | `var(--o-red-300)` |
| Figure cards | `--o-figure-card-icon-grey` | `o-swatch-color("gray", "tint-fg")` | `var(--o-gray-900)` |
| Figure cards | `--o-figure-card-icon-grey-bg` | `o-swatch-color("gray", "tint-bg")` | `var(--o-gray-300)` |
| Footer | `--o-footer-bg` | `$o-footer-outer-bg` | `var(--o-neutral-25)` |
| Footer | `--o-footer-inner-bg` | `$o-footer-inner-bg` | `var(--o-neutral-25)` |
| Footer | `--o-footer-text` | `$o-footer-default-color` | `var(--o-text-muted)` |
| Footer | `--o-footer-link` | `$o-footer-default-link-color` | `var(--o-text-muted)` |
| Footer | `--o-footer-link-hover` | `$o-footer-default-link-hover-color` | `var(--o-neutral-750)` |
| Footer | `--o-footer-border` | - | `var(--o-border-subtle)` |
| Footer | `--o-footer-focus` | `o-a11y-color(o-contrast-hover($o-focus-color, $o-footer-default-link-color, $o-footer-inner-bg, 3), $o-footer-inner-bg, 3)` | `var(--o-focus)` |
| Form elements | `--o-input-bg` | - | `var(--o-bg)` |
| Form elements | `--o-input-fg` | `$input-color`, follows `text` | `var(--o-text)` |
| Form elements | `--o-input-disabled-bg` | `$input-bg-disabled` | `var(--o-bg-subtle)` |
| Form elements | `--o-input-placeholder` | `$input-color-placeholder` | `var(--o-neutral-500)` |
| Form elements | `--o-legend` | `$legend-color` | `var(--o-neutral-800)` |
| Form elements | `--o-legend-border` | `$legend-border-color` | `var(--o-neutral-150)` |
| Form elements | `--o-form-error-border` | `$o-box-error-color`; with the light `$o-color-error` the text of the state danger, the border of the field with the error (border of the error message under a form field, `form .o_form .o_error`; 4.58:1 on `box-error-bg`) | `var(--o-state-danger-text)` |
| Form elements | `--o-addremove-add-bg` | `$o-addremove-add-color` | `var(--o-state-success-soft-bg)` |
| Form elements | `--o-addremove-remove-bg` | `$o-addremove-remove-color` | `var(--o-state-danger-soft-bg)` |
| Form elements | `--o-autocomplete-suggestion-bg` | - | `var(--o-btn-primary-bg)` |
| Form elements | `--o-autocomplete-suggestion-fg` | - | `var(--o-btn-primary-fg)` |
| Form elements | `--o-autocomplete-fg` | `$o-autocomplete-color` | `var(--o-input-fg)` |
| Form elements | `--o-autocomplete-bg` | `$o-autocomplete-bg-color` | `var(--o-input-bg)` |
| Form elements | `--o-file-upload-border` | - | `var(--o-text-muted)` |
| Form elements | `--o-panel-placeholder-border-active` | - | `var(--o-primary)` |
| Form elements | `--o-panel-placeholder-border` | `$o-panel-placeholder-border-color` | `var(--o-neutral-250)` |
| Form elements | `--o-panel-placeholder-bg` | `$o-panel-placeholder-bg` | `var(--o-white)` |
| Form elements | `--o-panel-placeholder-fg` | `$o-panel-placeholder-color` | `var(--o-neutral-500)` |
| Form elements | `--o-panel-placeholder-bg-active` | `$o-panel-placeholder-bg-active` | `var(--o-neutral-25)` |
| Image text and activity log | `--o-imagebg-text-bg` | `$o-imagebg-text-background` | `var(--o-base-imagebg-text-bg)` |
| Image text and activity log | `--o-activity-add-border` | `o-state-color("success", "bg")` | `var(--o-state-success-bg)` |
| Image text and activity log | `--o-activity-modify-border` | `o-state-color("warning", "bg")` | `var(--o-state-warning-bg)` |
| Image text and activity log | `--o-activity-remove-border` | `o-swatch-color("gray", "border")` | `var(--o-gray-600)` |
| Form elements | `--o-radio-card-border` | - | `var(--o-border-strong)` |
| Form elements | `--o-radio-card-image-border` | - | `var(--o-border-strong)` |
| Form elements | `--o-radio-card-label-hover` | - | `var(--o-btn-default-fg)` |
| Form elements | `--o-radio-card-hover-border` | `$o-radio-card-border-color-hover` | `var(--o-neutral-300)` |
| Form elements | `--o-radio-card-hover-bg` | `$o-radio-card-bg-hover` | `var(--o-neutral-50)` |
| Form elements | `--o-radio-card-checked-border` | `$o-radio-card-border-color-checked` | `var(--o-primary)` |
| Form elements | `--o-radio-card-checked-bg` | `$o-radio-card-bg-checked` | `var(--o-blue-50)` |
| Form elements | `--o-radio-card-checked-label` | `$o-radio-card-label-color-checked` | `var(--o-primary-text)` |
| Form elements | `--o-radio-card-bg` | `$o-radio-card-bg` | `var(--o-input-bg)` |
| Form elements | `--o-color-picker-selected-fg` | `$o-bright-text-and-border` | `var(--o-neutral-25)` |
| Form elements | `--o-slider-handler-bg` | - | `var(--o-primary)` |
| Form elements | `--o-slider-handler-border` | - | `var(--o-primary)` |
| Form elements | `--o-slider-border` | `$o-slider-border` | `var(--o-neutral-400)` |
| Form elements | `--o-slider-bg` | `$o-slider-background` | `var(--o-neutral-25)` |
| jQuery UI dialog | `--o-dialog-window-bg` | `$o-dialog-window-bg` | `var(--o-white)` |
| jQuery UI dialog | `--o-dialog-window-bar-bg` | `$o-dialog-window-bar-bg` | `var(--o-neutral-50)` |
| Form elements | `--o-toggle-on-bg` | - | `var(--o-primary)` |
| Form elements | `--o-toggle-on-border` | - | `var(--o-primary)` |
| Form elements | `--o-toggle-text` | `o-scale-a11y-color($text-muted, $o-toggle-bg)`: the muted text, the nearest scale step with 4.5:1 on the track | `var(--o-neutral-600)` |
| Form elements | `--o-toggle-border` | `$o-toggle-border-color` | `var(--o-neutral-500)` |
| Form elements | `--o-toggle-bg` | `$o-toggle-bg` | `var(--o-neutral-100)` |
| Form elements | `--o-toggle-handle` | `$o-toggle-color` | `var(--o-neutral-500)` |
| Form elements | `--o-toggle-on-handle` | `$o-toggle-on-color` | `var(--o-neutral-100)` |
| Form elements | `--o-toggle-on-text` | `$o-toggle-on-text-color` | `var(--o-neutral-50)` |
| Form elements | `--o-tinymce-danger-bg` | - | `var(--o-state-danger-soft-bg)` |
| Icons | `--o-icon-changes` | `$o-base-blue-color` | `var(--o-blue-600)` |
| Icons | `--o-colored-icon-blue` | `$o-base-blue-color` | `var(--o-blue-600)` |
| Icons | `--o-colored-icon-green` | `$o-base-green-color` | `var(--o-green-500)` |
| Icons | `--o-colored-icon-orange` | `$o-base-orange-color` | `var(--o-orange-500)` |
| Icons | `--o-icon-mandatory` | `$o-base-orange-color` | `var(--o-orange-500)` |
| Labels without a status class | `--o-labeled-fg` | `o-neutral(0)` | `var(--o-white)` |
| Labels without a status class | `--o-labeled-bg` | `o-palette("gray", 600)` | `var(--o-gray-600)` |
| Labels without a status class | `--o-labeled-border` | `o-palette("gray", 700)` | `var(--o-gray-700)` |
| Labels without a status class | `--o-labeled-light-fg` | `o-palette("gray", 600)` | `var(--o-gray-600)` |
| Labels without a status class | `--o-labeled-light-bg` | `o-neutral(0)` | `var(--o-white)` |
| Labels without a status class | `--o-labeled-light-border` | `o-palette("gray", 600)` | `var(--o-gray-600)` |
| Login page | `--o-login-header` | `$o-login-header-color` | `var(--o-primary-text)` |
| Login page | `--o-login-help-link` | `$o-login-help-link-color` | `var(--o-theme1-600)` |
| Login page | `--o-login-lead` | `$o-login-lead-color` | `var(--o-text)` |
| Login page | `--o-login-lead-header` | `$o-login-lead-header-color` | `var(--o-content-header)` |
| Login page | `--o-login-infomessage-border` | `$o-login-infomessage-border` | `transparent` (base colour) |
| Login page | `--o-login-help-bg` | `$o-login-help-bg-color` | `var(--o-neutral-150)` |
| Login page | `--o-login-border` | `$o-login-border-color` | `var(--o-neutral-150)` |
| Login page | `--o-login-bg` | `$o-login-bg-color` | `var(--o-base-login-bg)` |
| Login page | `--o-login-infomessage-bg` | `$o-login-infomessage-bg` | `var(--o-base-login-infomessage-bg)` |
| Login page | `--o-login-navbar-bg` | - | `var(--o-navbar-bg)` |
| Login page | `--o-login-navbar-link` | - | `var(--o-navbar-link)` |
| Login page | `--o-login-navbar-border` | - | `var(--o-navbar-border)` |
| Login page | `--o-otp-cell-bg` | `o-neutral(100)` | `var(--o-neutral-100)` |
| Login page | `--o-otp-cell-active-bg` | `o-neutral(400)` | `var(--o-neutral-400)` |
| Login page | `--o-otp-caret` | `o-palette("gray", 900)` | `var(--o-gray-900)` |
| Menu tree | `--o-tree-bg` | `$o-tree-bg` | `transparent` (base colour) |
| Menu tree | `--o-tree-link-bg` | `$o-tree-link-bg` | `transparent` (base colour) |
| Menu tree | `--o-tree-link-active-bg` | `$o-tree-link-active-bg` | `transparent` (base colour) |
| Menu tree | `--o-tree-link` | `$o-tree-link-color` | `var(--o-nav-link)` |
| Menu tree | `--o-tree-link-hover` | `$o-tree-link-hover-color` | `var(--o-nav-link-hover)` |
| Menu tree | `--o-tree-link-hover-bg` | `$o-tree-link-hover-bg` | `var(--o-white)` |
| Menu tree | `--o-tree-link-active` | `$o-tree-link-active-color` | `var(--o-link)` |
| Menu tree | `--o-tree-link-active-hover` | `$o-tree-link-active-hover-color` | `var(--o-link-hover)` |
| Menu tree | `--o-tree-link-active-hover-bg` | `$o-tree-link-active-hover-bg` | `var(--o-neutral-100)` |
| Menu tree | `--o-tree-link-active-parent` | `$o-tree-link-active-parent-color` | `var(--o-tree-link)` |
| Menu tree | `--o-tree-link-active-parent-hover` | `$o-tree-link-active-parent-hover-color` | `var(--o-tree-link-hover)` |
| Menu tree | `--o-tree-focus` | `o-a11y-color($o-focus-color, o-darkest-color(o-opaque-colors($body-bg, $o-tree-bg, $o-tree-link-bg, $o-tree-link-hover-bg, $o-tree-link-active-hover-bg)...), 3)`: the focus ring inside the row of a tree entry and around the opener, 3:1 on the row backgrounds | `var(--o-focus)` |
| Menu tree | `--o-tree-dnd-over-bg` | `o-palette("yellow", 300)` | `var(--o-yellow-300)` |
| Menu tree | `--o-tree-dnd-hover-bg` | `$o-tree-dnd-hover` | `var(--o-state-warning-bg)` |
| Menu tree | `--o-tree-border` | `$o-tree-border-color` | `var(--o-neutral-150)` |
| Menu tree | `--o-tree-insertion-disabled` | `$o-tree-insertion-disabled-color` | `var(--o-neutral-500)` |
| Menu tree | `--o-tree-insertion-source-border` | `$o-tree-insertion-source-border` | `var(--o-orange-200)` |
| Menu tree | `--o-tree-insertion-source-bg` | `$o-tree-insertion-source-bg` | `var(--o-orange-300)` |
| Menu tree | `--o-tree-insertion-source-fg` | `$o-tree-insertion-source-color` | `var(--o-yellow-800)` |
| Main layout | `--o-main-outer-bg` | `$o-main-outer-bg` | `var(--o-white)` |
| Main layout | `--o-main-inner-bg` | `$o-main-inner-bg` | `var(--o-white)` |
| Main layout | `--o-main-left-bg` | `$o-main-left-bg` | `var(--o-white)` |
| Main layout | `--o-main-center-bg` | `$o-main-center-bg` | `transparent` (base colour) |
| Main layout | `--o-main-right-bg` | `$o-main-right-bg` | `transparent` (base colour) |
| Message boxes of a state | `--o-box-info-border` | `$o-box-info-color`; with the light `$o-color-info` the fill of the state `neutral` (border of `.o_info` and `.o_alert_info`) | `var(--o-state-neutral-bg)` |
| Message boxes of a state | `--o-box-info-text` | `$o-box-info-color`; with its default the text of the state `neutral` | `var(--o-state-neutral-text)` |
| Message boxes of a state | `--o-box-info-icon` | `$o-box-info-color`; with its default the text of the state `neutral` (icon of `.o_info_with_icon`) | `var(--o-state-neutral-text)` |
| Message boxes of a state | `--o-box-success-border` | `$o-box-success-color`; with the light `$o-color-success` the soft border of the state `success` | `var(--o-state-success-soft-border)` |
| Message boxes of a state | `--o-box-success-text` | `$o-box-success-color`; with its default the text of the state `success` | `var(--o-state-success-text)` |
| Message boxes of a state | `--o-box-success-icon` | `$o-box-success-color`; with its default the soft text of the state `success` (icon of `.o_success_with_icon`) | `var(--o-state-success-soft-fg)` |
| Message boxes of a state | `--o-box-warning-border` | `$o-box-warning-color`; with the light `$o-color-warning` the soft border of the state `warning` | `var(--o-state-warning-soft-border)` |
| Message boxes of a state | `--o-box-warning-text` | `$o-box-warning-color`; with its default the text of the state `warning` | `var(--o-state-warning-text)` |
| Message boxes of a state | `--o-box-warning-icon` | `$o-box-warning-color`; with its default the soft text of the state `warning` (icon of `.o_warning_with_icon`) | `var(--o-state-warning-soft-fg)` |
| Message boxes of a state | `--o-box-error-border` | `$o-box-error-color`; with the light `$o-color-error` the soft border of the state `danger` | `var(--o-state-danger-soft-border)` |
| Message boxes of a state | `--o-box-error-text` | `$o-box-error-color`; with its default the text of the state `danger` | `var(--o-state-danger-text)` |
| Message boxes of a state | `--o-box-error-icon` | `$o-box-error-color`; with its default the soft text of the state `danger` (icon of `.o_error_with_icon`) | `var(--o-state-danger-soft-fg)` |
| Message boxes of a state | `--o-box-info-bg` | `$o-box-info-bg`; with the light `$o-color-info-text-bg` near white (fill of `.o_info` and `.o_alert_info`) | `var(--o-neutral-25)` |
| Message boxes of a state | `--o-box-note-bg` | `$o-box-note-bg`; with the light `$o-color-note-text-bg` the soft fill of the state `inactive` | `var(--o-state-inactive-soft-bg)` |
| Message boxes of a state | `--o-box-success-bg` | `$o-box-success-bg`; with the light `$o-color-success-text-bg` the soft fill of the state `success` | `var(--o-state-success-soft-bg)` |
| Message boxes of a state | `--o-box-warning-bg` | `$o-box-warning-bg`; with the light `$o-color-warning-text-bg` the soft fill of the state `warning` | `var(--o-state-warning-soft-bg)` |
| Message boxes of a state | `--o-box-error-bg` | `$o-box-error-bg`; with the light `$o-color-error-text-bg` the soft fill of the state `danger` | `var(--o-state-danger-soft-bg)` |
| Message boxes | `--o-box-note-border` | `$o-box-note-color`; with the light `$o-color-note` the soft border of the state `inactive` | `var(--o-state-inactive-soft-border)` |
| Message boxes | `--o-box-note-icon` | `$o-box-note-color`; with its default the soft text of the state `inactive` (icon of `.o_note_with_icon` and of the note box of the page editor) | `var(--o-state-inactive-soft-fg)` |
| Message boxes | `--o-box-note-text` | `$o-box-note-color`; with its default `$o-color-note` | `var(--o-neutral-500)` |
| Message boxes | `--o-box-tip-bg` | `$o-box-tip-bg`; while `$o-color-tip-text-bg` has its light value: cyan 50 | `var(--o-cyan-50)` |
| Message boxes | `--o-box-tip-border` | `$o-box-tip-color`; while `$o-color-tip` has its light value: the soft border cyan 100 | `var(--o-cyan-100)` |
| Message boxes | `--o-box-important-bg` | `$o-box-important-bg`; while `$o-color-important-text-bg` has its light value: the soft fill of violet, violet 50 | `var(--o-violet-50)` |
| Message boxes | `--o-box-important-border` | `$o-box-important-color`; while `$o-color-important` has its light value: the soft border of violet, violet 100 | `var(--o-violet-100)` |
| Message boxes | `--o-box-tip-icon` | `o-own-or($o-box-tip-color, o-palette("cyan", 100), o-own-or($o-color-tip, o-neutral(600), o-palette("cyan", 700)))`: the icon of `.o_tip_with_icon`, cyan 700; a theme that sets `$o-box-tip-color` or `$o-color-tip` keeps its colour | `var(--o-cyan-700)` |
| Message boxes | `--o-box-important-icon` | `o-own-or($o-box-important-color, o-swatch-color("violet", "soft-border"), o-own-or($o-color-important, o-swatch-color("violet", "text"), o-palette("violet", 800)))`: the icon of `.o_important_with_icon`, violet 800 | `var(--o-violet-800)` |
| Message boxes | `--o-box-heading` | `$text-color`: the headings h2 to h5 in a message box of `theme.css` and `content.css` (`o-make-message-box()` with a token argument) | `var(--o-text)` |
| Message boxes | `--o-message-line-warning-bg` | `$o-line-warning-bg` | `var(--o-orange-300)` |
| Message boxes | `--o-message-line-warning-fg` | `$o-line-warning-color` | `var(--o-orange-900)` |
| Message boxes | `--o-message-line-error-bg` | `$o-line-error-bg` | `var(--o-red-300)` |
| Message boxes | `--o-message-line-error-fg` | `$o-line-error-color` | `var(--o-red-900)` |
| Message boxes of a state | `--o-brand-box-border` | `$o-brand-box-border` | `var(--o-theme1-600)` |
| Message boxes of a state | `--o-brand-box-bg` | `$o-brand-box-bg` | `var(--o-base-brand-box-bg)` |
| Modal dialogs and popovers | `--o-modal-content-border` | `$modal-content-border-color` | `var(--o-border)` |
| Modal dialogs and popovers | `--o-modal-header-border` | `$modal-header-border-color` | `var(--o-neutral-150)` |
| Modal dialogs and popovers | `--o-popover-bg` | - | `var(--o-bg-raised)` |
| Modal dialogs and popovers | `--o-popover-border` | `$popover-border-color` | `var(--o-base-popover-border)` |
| Modal dialogs and popovers | `--o-popover-title-bg` | `$popover-title-bg` | `var(--o-neutral-50)` |
| Modal dialogs and popovers | `--o-popover-fallback-border` | `$popover-fallback-border-color` | `var(--o-neutral-300)` |
| Navigation bar | `--o-navbar-bg` | `$o-navbar-bg` | `var(--o-bg)` |
| Navigation bar | `--o-navbar-border` | `$o-navbar-border-color` | `var(--o-neutral-100)` |
| Navigation bar | `--o-navbar-tab-indicator` | - | `var(--o-primary)` |
| Navigation bar | `--o-navbar-text` | `$o-navbar-color` (default `o-a11y-color($navbar-default-color, $o-navbar-bg)`) | `var(--o-neutral-500)` |
| Navigation bar | `--o-navbar-link` | `$o-navbar-link-color` | `var(--o-neutral-600)` |
| Navigation bar | `--o-navbar-link-hover` | `$o-navbar-link-hover-color` | `var(--o-neutral-750)` |
| Navigation bar | `--o-navbar-link-hover-bg` | `$o-navbar-link-hover-bg` | `transparent` (base colour) |
| Navigation bar | `--o-navbar-link-active` | `$o-navbar-link-active-color` | `var(--o-neutral-700)` |
| Navigation bar | `--o-navbar-link-active-bg` | `$o-navbar-link-active-bg` | `var(--o-neutral-100)` |
| Navigation bar | `--o-navbar-link-disabled` | `$o-navbar-link-disabled-color` | `var(--o-neutral-300)` |
| Navigation bar | `--o-navbar-link-disabled-bg` | `$o-navbar-link-disabled-bg` | `transparent` (base colour) |
| Navigation bar | `--o-navbar-tools` | `$o-navbar-tools-permanent-color` (default `o-a11y-color($navbar-default-color, $o-navbar-bg)`) | `var(--o-neutral-500)` |
| Navigation bar | `--o-navbar-toggle-hover-bg` | `$o-navbar-toggle-hover-bg` | `var(--o-gray-200)` |
| Navigation bar | `--o-navbar-toggle-icon` | `$o-navbar-toggle-icon-bar-bg` | `var(--o-neutral-450)` |
| Navigation bar | `--o-navbar-toggle-border` | `$o-navbar-toggle-border-color` | `var(--o-gray-200)` |
| Navigation bar | `--o-navbar-brand` | `$o-navbar-brand-color` | `var(--o-neutral-600)` |
| Navigation bar | `--o-navbar-brand-hover` | `$o-navbar-brand-hover-color` | `var(--o-neutral-750)` |
| Navigation bar | `--o-navbar-brand-hover-bg` | `$o-navbar-brand-hover-bg` | `transparent` (base colour) |
| Navigation bar | `--o-navbar-tab-close` | `o-a11y-color($o-navbar-tab-close-color, $o-navbar-bg, 3)` | `var(--o-state-danger-text)` |
| Navigation bar | `--o-navbar-tab-close-hover` | `o-a11y-color($o-navbar-tab-close-hover-color, $o-navbar-bg, 3)` | `var(--o-state-danger-text-hover)` |
| Navigation bar | `--o-dropdown-tab-close` | `$o-navbar-tab-close-color` | `var(--o-state-danger-text)` |
| Navigation bar | `--o-dropdown-tab-close-hover` | `$o-navbar-tab-close-hover-color` | `var(--o-state-danger-text-hover)` |
| Navigation bar | `--o-navbar-focus` | `o-a11y-color(o-contrast-hover($o-focus-color, $o-navbar-link-color, $o-navbar-bg, 3), $o-navbar-bg, 3)` | `var(--o-focus)` |
| Navigation bar | `--o-navbar-highlight` | `o-neutral(0)` | `var(--o-white)` |
| Navigation bar | `--o-navbar-logout` | `$o-navbar-logout-color` | `var(--o-state-danger-text)` |
| Navigation bar | `--o-navbar-login-bg` | - | `var(--o-btn-primary-bg)` |
| Navigation bar | `--o-navbar-login-fg` | - | `var(--o-btn-primary-fg)` |
| Navigation bar | `--o-navbar-login-border` | - | `var(--o-btn-primary-border)` |
| Navigation links | `--o-nav-link` | `$navbar-default-link-color` | `var(--o-neutral-600)` |
| Navigation links | `--o-nav-link-hover` | `$navbar-default-link-hover-color` | `var(--o-neutral-800)` |
| Offcanvas menu | `--o-offcanvas-logout` | `$o-offcanvas-logout-color` | `var(--o-red-300)` |
| Offcanvas menu | `--o-offcanvas-logout-hover` | `$o-offcanvas-logout-hover-color` | `var(--o-red-400)` |
| Offcanvas menu | `--o-offcanvas-link-hover` | `$o-offcanvas-link-hover-color` | `var(--o-neutral-450)` |
| Offcanvas menu | `--o-offcanvas-category-border` | `o-neutral(450)` | `var(--o-neutral-450)` |
| Offcanvas menu | `--o-offcanvas-link` | `$o-offcanvas-link-color` | `var(--o-neutral-400)` |
| Offcanvas menu | `--o-offcanvas-link-hover-bg` | `$o-offcanvas-link-hover-bg` | `transparent` (base colour) |
| Offcanvas menu | `--o-offcanvas-dropdown-bg` | `$o-offcanvas-dropdown-bg` | `var(--o-gray-900)` |
| Offcanvas menu | `--o-offcanvas-link-active-bg` | `$o-offcanvas-link-active-bg` | `var(--o-neutral-950)` |
| Offcanvas menu | `--o-offcanvas-link-active` | `$o-offcanvas-link-active-color` | `var(--o-white)` |
| Offcanvas menu | `--o-offcanvas-bg` | `$o-offcanvas-bg` | `var(--o-gray-900)` |
| Offcanvas menu | `--o-offcanvas-border` | `$o-offcanvas-border` | `var(--o-neutral-950)` |
| Panels, progress bars and thumbnails | `--o-panel-bg` | `$panel-bg` | `var(--o-bg)` |
| Panels, progress bars and thumbnails | `--o-panel-default-border` | `$panel-default-border` | `var(--o-neutral-150)` |
| Panels, progress bars and thumbnails | `--o-progress-bar-fg` | `$progress-bar-color` | `var(--o-primary-fg)` |
| Panels, progress bars and thumbnails | `--o-progress-bar-bg` | `$progress-bar-bg` | `var(--o-primary)` |
| Panels, progress bars and thumbnails | `--o-progress-bar-neutral-bg` | `$progress-bar-neutral-bg` | `var(--o-blue-600)` |
| Panels, progress bars and thumbnails | `--o-thumbnail-border` | `$thumbnail-border` | `var(--o-neutral-200)` |
| Portal and portlets | `--o-portlet-border` | - | `var(--o-border)` |
| Portal and portlets | `--o-portlet-header-bg` | - | `var(--o-bg-subtle)` |
| Portal and portlets | `--o-portlet-edit-bg` | `$o-portlet-edit-bg` | `var(--o-state-warning-soft-bg)` |
| Portal and portlets | `--o-portlet-edit-border` | `$o-portlet-edit-border` | `var(--o-state-warning-soft-border)` |
| Portal and portlets | `--o-portlet-bg` | `$o-portlet-bg` | `var(--o-panel-bg)` |
| Scope selection | `--o-scope-toggle-border` | - | `var(--o-primary)` |
| Scope selection | `--o-scope-toggle-fg` | - | `var(--o-text)` |
| Scope selection | `--o-scope-toggle-on-bg` | `$o-scope-toggle-on-bg-color` | `var(--o-primary)` |
| Scope selection | `--o-scope-toggle-bg` | `$o-scope-toggle-bg-color` | `var(--o-white)` |
| Scope selection | `--o-scope-toggle-hover-bg` | `$o-scope-toggle-bg-hover-color` | `var(--o-neutral-150)` |
| Scope selection | `--o-scope-toggle-on-fg` | `$o-scope-toggle-on-color` | `var(--o-white)` |
| Scope selection | `--o-scope-toggle-on-border` | `$o-scope-toggle-on-border-color` | `var(--o-white)` |
| Scope selection | `--o-scope-toggle-on-hover-bg` | `$o-scope-toggle-on-bg-hover-color` | `var(--o-theme1-600)` |
| Scope selection | `--o-scope-toggle-on-hover-fg` | `o-contrast-shade-text($o-scope-toggle-on-color, $o-scope-toggle-on-bg-color, 10%, "lighten", $state-bg: $o-scope-toggle-on-bg-hover-color)` | `var(--o-scope-toggle-on-fg)` |
| Segments | `--o-segments-tab-link` | - | `var(--o-link)` |
| Table | `--o-table-border` | `$table-border-color` | `var(--o-neutral-200)` |
| Table | `--o-table-striped-bg` | `$table-bg-accent` | `var(--o-bg-subtle)` |
| Table | `--o-table-hover-bg` | - | `var(--o-bg-hover)` |
| Table | `--o-table-header` | - | `var(--o-text)` |
| Table | `--o-table-link` | `o-scale-a11y-color($link-color, o-table-row-darkest-bg())`, follows `link-subtle` | `var(--o-theme1-600)` |
| Table | `--o-table-striped-link` | - | `var(--o-table-link)` |
| Table | `--o-table-details-bg` | `$o-table-details-bg` (level 1 step) | `var(--o-theme1-100)` |
| Table | `--o-table-details-bg-hover` | `o-table-details-bg-hover($o-table-details-bg)` (level 2 step) | `var(--o-theme1-200)` |
| Table | `--o-table-details-container-bg` | `$o-table-details-container-bg` | `var(--o-white)` |
| Table | `--o-table-edit-border` | `$o-table-edit-border` | `var(--o-orange-400)` |
| Table | `--o-table-edit-bg` | `$o-table-edit-bg` | `var(--o-neutral-25)` |
| Table | `--o-table-row-selected-bg` | `$o-table-row-selected-color`, follows `bg-selected` | `var(--o-bg-selected)` |
| Table | `--o-table-row-selected-hover-shadow` | `$o-table-row-selected-hover-shadow-color` (step 700 of the focus scale, the rule mixes it at 18%) | `var(--o-theme1-700)` |
| Table | `--o-table-filter-collapse-border` | `$o-table-filter-collapse-color` | `var(--o-neutral-150)` |
| Table | `--o-table-details-container-border` | `o-neutral(150)` | `var(--o-neutral-150)` |
| Table | `--o-table-sticky-col-bg` | `o-neutral(25)` | `var(--o-neutral-25)` |
| Table | `--o-table-sticky-col-striped-bg` | `o-neutral(50)` | `var(--o-neutral-50)` |
| Table | `--o-table-filter-fg` | `$o-table-filter-color` | `var(--o-btn-primary-border)` |
| Table | `--o-table-filter-bg` | `$o-table-filter-bg` | `var(--o-white)` |
| Table | `--o-table-filter-border` | `$o-table-filter-border` | `var(--o-btn-primary-border)` |
| Table | `--o-table-filter-active-fg` | `$o-table-filter-active-color` | `var(--o-white)` |
| Table | `--o-table-filter-active-bg` | `$o-table-filter-active-bg` | `var(--o-btn-primary-border)` |
| Table | `--o-table-filter-active-border` | `$o-table-filter-active-border` | `var(--o-btn-primary-border)` |
| Table | `--o-table-filter-fg-hover` | `o-contrast-shade-text($o-table-filter-color, $o-table-filter-bg, 10%)` | `var(--o-table-filter-fg)` |
| Table | `--o-table-filter-fg-active` | the same with 17% | `var(--o-table-filter-fg)` |
| Table | `--o-table-filter-active-fg-hover` | `o-contrast-shade-text($o-table-filter-active-color, $o-table-filter-active-bg, 10%)` | `var(--o-table-filter-active-fg)` |
| Table | `--o-table-filter-active-fg-active` | the same with 17% | `var(--o-table-filter-active-fg)` |
| Tags | `--o-tag-bg` | `$o-tag-background-color` | `var(--o-primary)` |
| Tags | `--o-tag-selected-bg` | `$o-tag-selected-background-color` | `var(--o-btn-dirty-bg)` |
| Tags | `--o-tag-selected-fg` | - | `var(--o-btn-dirty-fg)` |
| Tags | `--o-tag-selected-border` | `$o-tag-selected-border-color` | `var(--o-btn-dirty-border)` |
| Tags | `--o-tag-selection-bg` | `$o-tag-selection-background-color` | `var(--o-btn-default-bg)` |
| Tags | `--o-tag-selection-border` | `$o-tag-selection-border-color` | `var(--o-border-strong)` |
| Tags | `--o-tag-selection-fg` | - | `var(--o-btn-default-fg)` |
| Tags | `--o-tag-selection-selected-bg` | `$o-tag-selection-selected-background-color` | `var(--o-btn-primary-bg)` |
| Tags | `--o-tag-selection-selected-border` | `$o-tag-selection-selected-border-color` | `var(--o-btn-primary-border)` |
| Tags | `--o-tag-selection-selected-fg` | - | `var(--o-btn-primary-fg)` |
| Tags | `--o-tag-selection-remove-selected-bg` | `$o-tag-selection-remove-selected-background-color` | `var(--o-btn-danger-bg)` |
| Tags | `--o-tag-selection-remove-selected-border` | `$o-tag-selection-remove-selected-border-color` | `var(--o-btn-danger-border)` |
| Tags | `--o-tag-selection-remove-selected-fg` | `$o-tag-selection-remove-selected-font-color` | `var(--o-btn-danger-fg)` |
| Tags | `--o-tag-fg` | `$o-tag-font-color` | `var(--o-white)` |
| Timeline and swiper | `--o-swiper-button-bg` | - | `var(--o-btn-default-bg)` |
| Timeline and swiper | `--o-swiper-button-fg` | - | `var(--o-btn-default-fg)` |
| Timeline and swiper | `--o-swiper-button-hover` | - | `var(--o-primary)` |
| Timeline and swiper | `--o-swiper-theme` | `$o-swiper-color` | `var(--o-btn-primary-bg)` |
| Timeline and swiper | `--o-swiper-button-border` | `$btn-default-border` | `var(--o-btn-default-border)` |
| Timeline and swiper | `--o-swiper-button-hover-shadow` | `color.change($btn-default-border, $alpha: 1)`: the opaque colour of `$btn-default-border`; `$o-swiper-button-hover-box-shadow` mixes it with 50% `transparent` | `var(--o-btn-default-border)` |
| Timeline and swiper | `--o-timeline-path` | - | `var(--o-border)` |
| Timeline and swiper | `--o-timeline-row-bg` | `$o-v-timeline-row-bg` | `var(--o-white)` |
| Toolbar and breadcrumb | `--o-toolbar-breadcrumb-bg` | `$o-toolbar-breadcrumb-bg-color` | `var(--o-bg-subtle)` |
| Toolbar and breadcrumb | `--o-toolbar-close` | `$o-toolbar-close-color` | `var(--o-state-danger-text)` |
| Toolbar and breadcrumb | `--o-toolbar-breadcrumb-link` | - | `var(--o-link-subtle)` |
| Toolbar and breadcrumb | `--o-toolbar-dropdown-active` | - | `var(--o-link)` |
| Toolbar and breadcrumb | `--o-toolbar-link` | `$o-toolbar-link-color` | `var(--o-nav-link)` |
| Toolbar and breadcrumb | `--o-toolbar-link-hover` | `$o-toolbar-link-hover-color` | `var(--o-nav-link-hover)` |
| Toolbar and breadcrumb | `--o-toolbar-link-active` | `$o-toolbar-link-active-color` | `var(--o-link)` |
| Toolbar and breadcrumb | `--o-toolbar-nav-link` | - | `var(--o-toolbar-link)` |
| Toolbar and breadcrumb | `--o-toolbar-nav-link-hover` | - | `var(--o-toolbar-link-hover)` |
| Toolbar and breadcrumb | `--o-toolbar-link-disabled` | `$o-toolbar-link-disabled-color` | `var(--o-text-disabled)` |
| Toolbar and breadcrumb | `--o-toolbar-nav-link-disabled` | `$o-toolbar-nav-link-disabled-color` | `var(--o-toolbar-link-disabled)` |
| Toolbar and breadcrumb | `--o-toolbar-nav-border` | - | `var(--o-border-strong)` |
| Toolbar and breadcrumb | `--o-toolbar-border` | `$o-toolbar-border-color` | `var(--o-neutral-100)` |
| Toolbar and breadcrumb | `--o-toolbar-bg` | `$o-toolbar-bg-color` | `var(--o-white)` |
| Toolbar and breadcrumb | `--o-toolbar-link-active-bg` | `$o-toolbar-link-active-bg` | `transparent` (base colour) |
| Toolbar and breadcrumb | `--o-toolbar-dropdown-active-bg` | `$o-toolbar-dropdown-active-bg` | `transparent` (base colour) |
| Toolbar and breadcrumb | `--o-toolbar-nav-bg` | `$o-toolbar-nav-bg-color` | `var(--o-neutral-100)` |
| Toolbar and breadcrumb | `--o-toolbar-edit-bg` | `$o-toolbar-edit-bg-color` | `var(--o-white)` |
| Toolbar and breadcrumb | `--o-toolbar-edit-stripe` | `$o-toolbar-edit-stripe-color` | `var(--o-yellow-100)` |
| Wizard | `--o-wizard-step-main-active-bg` | - | `var(--o-btn-primary-bg)` |
| Wizard | `--o-wizard-step-main-active-fg` | - | `var(--o-btn-primary-fg)` |
| Wizard | `--o-wizard-step-sub-active-border` | - | `var(--o-primary)` |
| Wizard | `--o-wizard-step-sub-active` | - | `var(--o-text)` |
| Wizard | `--o-wizard-steps-border` | `$o-wizard-steps-border-color` | `var(--o-neutral-250)` |
| Wizard | `--o-wizard-steps-bg` | `$o-wizard-steps-bg-color` | `var(--o-neutral-25)` |
| Wizard | `--o-wizard-step-bg` | `$o-wizard-step-bg-color` | `var(--o-neutral-100)` |

**Component layer** (`$o-token-layer-component`, 452 tokens: 356 with a Sass default, 96 with a reference default):

| Group | Token | Sass default | Default in light |
|---|---|---|---|
| Absences and lectures | `--o-lecture-timeline-next-bg` | - | `var(--o-state-warning-soft-bg)` |
| Absences and lectures | `--o-lecture-timeline-next-border` | - | `var(--o-state-warning-text)` |
| Absences and lectures | `--o-lecture-timeline-running-bg` | - | `var(--o-state-neutral-soft-bg)` |
| Absences and lectures | `--o-lecture-timeline-running-border` | - | `var(--o-state-neutral-border)` |
| Absences and lectures | `--o-lecture-timeline-path` | - | `var(--o-border)` |
| Absences and lectures | `--o-lecture-rollcall-pending` | `o-state-color("inactive", "bg")` | `var(--o-slate-500)` |
| Absences and lectures | `--o-lecture-current-border` | `$o-lm-current-border-color` | `transparent` (base colour) |
| Absences and lectures | `--o-lecture-current-bg` | `$o-lm-current-bg` | `var(--o-white)` |
| Absences and lectures | `--o-lecture-excluded` | `$o-lm-excluded-color` | `var(--o-state-danger-text)` |
| Absences and lectures | `--o-lecture-timeline-row-bg` | `$o-lm-timeline-row-bg` | `var(--o-white)` |
| AI feedback | `--o-ai-mark-correct` | - | `var(--o-state-success-bg)` |
| AI feedback | `--o-ai-mark-ambiguous` | - | `var(--o-state-warning-bg)` |
| AI feedback | `--o-ai-mark-wrong` | - | `var(--o-state-danger-bg)` |
| Appointments | `--o-appointment-planned` | `$o-ap-planned-color` | `var(--o-state-warning-bg)` |
| Appointments | `--o-appointment-select-icon` | `$o-ap-select-icon-color` | `var(--o-state-warning-fg)` |
| Appointments | `--o-appointment-confirmed` | `$o-ap-confirmed-color` | `var(--o-state-success-bg)` |
| Calendar | `--o-cal-desc-bg` | `$o-cal-desc-background-color` | `var(--o-white)` |
| Badges | `--o-badge-row-expanded-link` | `o-scale-a11y-color($link-color, $o-table-details-bg)` | `var(--o-theme1-600)` |
| Badges | `--o-badge-row-expanded-link-hover` | `o-scale-a11y-color($link-color, o-table-details-bg-hover($o-table-details-bg))` | `var(--o-badge-row-expanded-link)` |
| Badges | `--o-badge-status-info` | `o-a11y-color(o-state-color("neutral", "text"), $o-toolbar-bg-color)` | `var(--o-state-neutral-text)` |
| Badges | `--o-badge-status-success` | `o-a11y-color(o-state-color("success", "text"), $o-toolbar-bg-color)` | `var(--o-state-success-text)` |
| Badges | `--o-badge-status-warning` | `o-a11y-color(o-state-color("warning", "text"), $o-toolbar-bg-color)` | `var(--o-state-warning-text)` |
| Badges | `--o-badge-status-danger` | `o-a11y-color(o-state-color("danger", "text"), $o-toolbar-bg-color)` | `var(--o-state-danger-text)` |
| Badges | `--o-badge-template-selected-bg` | `o-palette("gray", 200)` | `var(--o-gray-200)` |
| Badges | `--o-export-area-meta` | `$o-export-area-meta-color` | `var(--o-neutral-500)` |
| Credit points | `--o-creditpoint-withdraw` | `$o-cp-withdraw-color` | `var(--o-state-danger-text)` |
| Credit points | `--o-creditpoint-deposit` | `$o-cp-deposit-color` | `var(--o-state-success-text)` |
| Course quota | `--o-course-quota-intern-quota` | `$o-course-quota-progress-iq-text-color` | `var(--o-cyan-500)` |
| Course quota | `--o-course-quota-intern` | `$o-course-quota-progress-i-text-color` | `var(--o-orange-500)` |
| Course quota | `--o-course-quota-extern` | `$o-course-quota-progress-ex-text-color` | `var(--o-magenta-700)` |
| Course quota | `--o-course-quota-intern-quota-bg` | `$o-course-quota-progress-iq-bg-color` | `var(--o-cyan-500)` |
| Course quota | `--o-course-quota-intern-bg` | `$o-course-quota-progress-i-bg-color` | `var(--o-orange-500)` |
| Course quota | `--o-course-quota-extern-bg` | `$o-course-quota-progress-ex-bg-color` | `var(--o-magenta-700)` |
| Contact tracing | `--o-contact-tracing-confirmation-bg` | `$o-ct-confirmation-bg-color` | `var(--o-lime-400)` |
| Contact tracing | `--o-contact-tracing-confirmation-fg` | `o-palette("lime", 900)` | `var(--o-lime-900)` |
| Contact tracing | `--o-contact-tracing-validated-fg` | `o-palette("lime", 900)` | `var(--o-lime-900)` |
| Contact tracing | `--o-contact-tracing-claimed-fg` | `o-palette("orange", 900)` | `var(--o-orange-900)` |
| Course element File dialog | `--o-dialog-cn-label-new-border` | `$o-dialog-cn-label-new-border-color` | `var(--o-neutral-600)` |
| Course element File dialog | `--o-dialog-cn-label-new` | `$o-dialog-cn-label-new-color` | `var(--o-yellow-500)` |
| To-dos | `--o-todo-overdue` | `$o-todo-overdue-color` | `var(--o-state-danger-text)` |
| Certification | `--o-certification-certified` | `$o-base-green-color` | `var(--o-green-500)` |
| Certification | `--o-certification-certifying` | `$o-base-blue-color` | `var(--o-blue-600)` |
| Certification | `--o-certification-input-disabled-bg` | `o-neutral(100)` | `var(--o-neutral-100)` |
| Chat | `--o-im-summary-bg` | `$o-im-summary-bg` | `var(--o-neutral-500)` |
| Chat | `--o-im-buddies-link` | - | `var(--o-link)` |
| Chat | `--o-im-buddies-link-hover` | - | `var(--o-link-hover)` |
| Chat | `--o-im-chat-date` | - | `var(--o-im-chat-from)` |
| Chat | `--o-im-groupchat-user` | - | `var(--o-text)` |
| Chat | `--o-im-chat-from` | `$o-im-chat-from-color` | `var(--o-neutral-600)` |
| Chat | `--o-im-chat-roster-bg` | `$o-im-chat-roster-bg` | `var(--o-neutral-25)` |
| Chat | `--o-im-summary-fg` | `$o-im-summary-color` | `var(--o-white)` |
| Chat | `--o-im-chat-border` | `$o-im-chat-border` | `var(--o-neutral-100)` |
| Chat | `--o-im-chat-history-border` | `$o-im-chat-history-border` | `var(--o-neutral-100)` |
| Chat | `--o-im-chat-message-bg` | `$o-im-chat-message-bg` | `var(--o-white)` |
| Chat | `--o-im-chat-message-status-bg` | `$o-im-chat-message-bg-status` | `var(--o-state-warning-soft-bg)` |
| Chat | `--o-im-chat-message-error-bg` | `$o-im-chat-message-bg-error` | `var(--o-state-danger-soft-bg)` |
| Chat | `--o-im-chat-message-me-bg` | `$o-im-chat-message-bg-me` | `var(--o-neutral-50)` |
| Chat | `--o-im-groupchat-vip` | `$o-im-groupchat-vip-color` | `var(--o-state-success-text)` |
| Chat | `--o-im-groupchat-anonymous` | `$o-im-groupchat-anonymous-color` | `var(--o-state-neutral-text)` |
| Chat | `--o-im-newmessage` | `$o-im-newmessage-color` | `var(--o-state-danger-text)` |
| Chat | `--o-im-newmessage-hover` | `$o-im-newmessage-hover-color` | `var(--o-state-warning-text)` |
| Chat | `--o-im-status-available` | `$o-im-status-available-color` | `var(--o-state-success-text)` |
| Chat | `--o-im-status-dnd` | `$o-im-status-dnd-color` | `var(--o-state-critical-text)` |
| Chat | `--o-im-status-unavailable` | `$o-im-status-unavailable-color` | `var(--o-state-danger-text)` |
| Coaching | `--o-coaching-success-undefined-bg` | `o-neutral(50)` | `var(--o-neutral-50)` |
| Competences | `--o-competence-selected` | `o-a11y-color($o-button-dirty-color, darken(o-neutral(0), 15%))`: the text of the selected tag, adjusted to 4.5:1 on the pressed competence fill | `var(--o-tag-selected-fg)` |
| Competences | `--o-competence-selected-border` | `$o-competences-selected-border-color` | `var(--o-btn-dirty-border)` |
| Competences | `--o-competence-bg` | `o-neutral(0)` | `var(--o-white)` |
| Competences | `--o-competence-border` | `$o-competences-color` | `var(--o-theme1-600)` |
| Competences | `--o-competence-fg` | `$o-competences-font-color` | `var(--o-competence-border)` |
| Content editor | `--o-editor-inspector-title` | - | `var(--o-primary)` |
| Content editor | `--o-editor-layout-pseudo-icon-bg-active` | - | `var(--o-primary)` |
| Content editor | `--o-editor-selected-border` | `$o-editor-selected-border-color` | `var(--o-primary)` |
| Content editor | `--o-editor-selected-bg` | - | `var(--o-primary)` |
| Content editor | `--o-editor-media-unavailable` | `$gray-lighter`; with the light value neutral 450, the icon of a media without preview (3:1) | `var(--o-neutral-450)` |
| Content editor | `--o-editor-part-toolbar-link` | `o-neutral(0)` | `var(--o-white)` |
| Content editor | `--o-editor-image-shadow-border` | `$gray` | `var(--o-neutral-600)` |
| Content editor | `--o-editor-title-dark` | `$o-editor-title-dark` | `var(--o-neutral-1000)` |
| Content editor | `--o-editor-title-bright` | `$o-editor-title-bright` | `var(--o-neutral-25)` |
| Content editor | `--o-editor-border` | `$o-editor-border-color` | `var(--o-neutral-250)` |
| Content editor | `--o-editor-inspector-border` | `$o-editor-inspector-border-color` | `var(--o-editor-border)` |
| Content editor | `--o-editor-layout-inner-h-border` | `$o-editor-border-color` | `var(--o-editor-border)` |
| Content editor | `--o-editor-layout-inner-v-border` | `$o-editor-border-color` | `var(--o-editor-border)` |
| Content editor | `--o-editor-layout-pseudo-icon-border` | `$o-editor-layout-pseudo-icon-border-color` | `var(--o-neutral-500)` |
| Content editor | `--o-editor-layout-pseudo-icon-bg` | `$o-editor-layout-pseudo-icon-bg-color` | `var(--o-neutral-100)` |
| Content editor | `--o-editor-container-border` | `$o-editor-container-border-color` | `var(--o-neutral-100)` |
| Content editor | `--o-editor-hover-border` | `$o-editor-hover-border-color` | `var(--o-magenta-450)` |
| Content editor | `--o-editor-edit-bg` | `$o-editor-edit-background-color` | `var(--o-neutral-50)` |
| Content editor | `--o-editor-alert-box-active-border` | `$o-color-light-gray` | `var(--o-gray-700)` |
| Content editor | `--o-page-code-box-bg` | `o-scale-snap($o-color-light-gray, color.mix($o-color-light-gray, o-neutral(0), 5%))` | `var(--o-neutral-50)` |
| Content editor | `--o-page-table-border` | `$gray-base` | `var(--o-neutral-1000)` |
| Content editor | `--o-milkdown-table-border` | `$gray-base` | `var(--o-neutral-1000)` |
| Content editor | `--o-milkdown-table-header-bg` | `$gray-base` | `var(--o-neutral-1000)` |
| Course | `--o-course-style-bg` | `$o-cn-style-bg` | `var(--o-neutral-25)` |
| Course | `--o-course-style-border` | `o-neutral(150)`: the colour of the old shorthand `$o-cn-style-border`, follows `border`; width and style are `$o-cn-style-border-line-width` (1px) and `$o-cn-style-border-line-style` (solid) | `var(--o-border)` |
| Course | `--o-course-style-image-bg` | `$o-cn-style-image-bg` | `var(--o-primary)` |
| Course | `--o-course-style-link` | - | `var(--o-link-subtle)` |
| Course | `--o-course-style-peekview-link` | `o-a11y-color($link-color, o-token-peekview-bg())`: the peekview background `$o-cn-style-peekview-bg` (translucent) on `$o-cn-style-bg` | `var(--o-link)` |
| Course | `--o-course-assessment-part-bg` | - | `var(--o-bg-subtle)` |
| Course | `--o-assessment-mode-today-border` | `$o-assessment-mode-today-border-color` | `var(--o-state-success-text)` |
| Course | `--o-assessment-mode-today-bg` | `$o-assessment-mode-today-bg` | `var(--o-state-success-soft-bg)` |
| Course | `--o-assessment-mode-end-soon-border` | `$o-assessment-mode-end-soon-border-color` | `var(--o-state-danger-text)` |
| Course | `--o-assessment-mode-end-soon-bg` | `$o-assessment-mode-end-soon-bg` | `var(--o-state-danger-soft-bg)` |
| Course | `--o-assessment-inspection-border` | `o-neutral(250)` | `var(--o-neutral-250)` |
| Course | `--o-course-state-failed` | - | `var(--o-state-danger-text)` |
| Course | `--o-course-state-passed` | `$o-course-state-passed-color` | `var(--o-state-success-text)` |
| Course | `--o-course-state-unknown` | - | `var(--o-state-warning-text)` |
| Course | `--o-course-file-box-border` | `$o-dialog-cn-box-border-color` | `var(--o-border)` |
| Course | `--o-course-node-deleted` | `$o-course-node-deleted` | `var(--o-text-disabled)` |
| Course | `--o-course-node-locked` | `$o-course-node-locked` | `var(--o-state-neutral-text)` |
| Course | `--o-course-style-cover-text-bg` | `$o-cn-style-cover-text-bg` | `var(--o-base-course-style-cover-text-bg)` |
| Course | `--o-edu-type-standard-course` | `$o-edu-type-standard-course-color` | `var(--o-neutral-600)` |
| Course | `--o-edu-type-exam-course` | `$o-edu-type-exam-course-color` | `var(--o-red-500)` |
| Course | `--o-edu-type-certification-course` | `$o-edu-type-certification-course-color` | `var(--o-orange-500)` |
| Course | `--o-edu-type-date-course` | `$o-edu-type-date-course-color` | `var(--o-magenta-700)` |
| Course | `--o-edu-type-seminar-course` | `$o-edu-type-seminar-course-color` | `var(--o-cyan-500)` |
| Course | `--o-edu-type-lecture-course` | `$o-edu-type-lecture-course-color` | `var(--o-lime-500)` |
| Course | `--o-edu-type-blendedlearning-course` | `$o-edu-type-blendedlearning-course-color` | `var(--o-yellow-500)` |
| Course | `--o-edu-type-selfstudy-course` | `$o-edu-type-selfstudy-course-color` | `var(--o-green-500)` |
| Course | `--o-lp-in-progress` | `$o-lp-in-progress` | `var(--o-state-neutral-text)` |
| Course | `--o-lp-default` | `$o-lp-default` | `var(--o-neutral-450)` |
| Course | `--o-lp-not-accessible` | `$o-lp-not-accessible` | `var(--o-state-inactive-text)` |
| Course | `--o-lp-ready` | `$o-lp-ready` | `var(--o-state-warning-text)` |
| Course | `--o-lp-in-review` | `$o-lp-in-review` | `var(--o-state-warning-text)` |
| Course | `--o-lp-done` | `$o-lp-done` | `var(--o-state-success-text)` |
| Course | `--o-lp-pagination-in-progress-border` | - | `var(--o-state-neutral-text)` |
| Course | `--o-lp-pagination-in-progress-icon` | - | `var(--o-state-neutral-text)` |
| Course | `--o-lp-pagination-in-progress-icon-hover` | - | `var(--o-state-neutral-text)` |
| Course | `--o-lp-border` | `$navbar-default-border` | `var(--o-neutral-100)` |
| Course | `--o-lp-bg` | `$o-lp-bg` | `var(--o-base-lp-bg)` |
| Course | `--o-lp-icon-bg` | `$o-lp-icon-bg-color` | `var(--o-white)` |
| Course | `--o-lp-pagination-done-bg` | `$o-lp-pagination-done-bgcolor` | `var(--o-state-success-text)` |
| Course | `--o-lp-pagination-done-border` | `$o-lp-pagination-done-border-color` | `var(--o-lime-600)` |
| Course | `--o-lp-pagination-done-fg` | `$o-lp-pagination-done-color` | `var(--o-white)` |
| Course | `--o-lp-pagination-in-progress-bg` | `$o-lp-pagination-in-progress-bgcolor` | `var(--o-base-lp-pagination-in-progress-bg)` |
| Course | `--o-lp-pagination-in-progress-icon-bg` | `$o-lp-pagination-in-progress-icon-bgcolor` | `var(--o-neutral-25)` |
| Course | `--o-reminder-marker-bg` | - | `var(--o-btn-primary-bg)` |
| Course | `--o-reminder-marker-fg` | - | `var(--o-btn-primary-fg)` |
| Course | `--o-course-peekview-bg` | - | `var(--o-bg)` |
| Course | `--o-course-style-peekview-bg` | `$o-cn-style-peekview-bg` | `var(--o-base-course-style-peekview-bg)` |
| Course element Task | `--o-step-active` | - | `var(--o-state-warning-text)` |
| Course element Task | `--o-step-done` | - | `var(--o-state-success-border)` |
| Course element Task | `--o-step-done-marker` | - | `var(--o-step-done)` |
| Course element Task | `--o-step-expired` | - | `var(--o-state-danger-border)` |
| Course element Task | `--o-step-status-expired` | - | `var(--o-state-danger-text)` |
| Course element Task | `--o-step-status-extended` | - | `var(--o-state-neutral-text)` |
| Course element Task | `--o-step-status-late` | - | `var(--o-state-critical-text)` |
| Process steps | `--o-step-border` | `o-neutral(150)` | `var(--o-neutral-150)` |
| Process steps | `--o-step-border-header-bg` | `$o-step-border-header-bg-color` | `var(--o-neutral-25)` |
| Process steps | `--o-step-marker` | `$o-step-color` | `var(--o-neutral-450)` |
| Process steps | `--o-step-active-marker` | `$o-step-active-marker-color` | `var(--o-step-marker)` |
| Process steps | `--o-step-notavailable` | `$o-step-notavailable-color` | `var(--o-step-marker)` |
| Process steps | `--o-step-notavailable-marker` | `$o-step-notavailable-marker-color` | `var(--o-step-notavailable)` |
| Process steps | `--o-step-expired-marker` | `$o-step-expired-marker-color` | `var(--o-step-marker)` |
| Course site and repository | `--o-coursesite-start-bg` | `$o-coursesite-start-bg` | `var(--o-btn-primary-bg)` |
| Course site and repository | `--o-coursesite-start-fg` | `$o-coursesite-start-color` | `var(--o-white)` |
| Course site and repository | `--o-coursesite-start-border` | `$o-coursesite-start-border` | `var(--o-theme1-600)` |
| Course site and repository | `--o-coursesite-book-bg` | `$o-coursesite-book-bg` | `var(--o-state-warning-bg)` |
| Course site and repository | `--o-coursesite-book-fg` | `$o-coursesite-book-color` | `var(--o-state-warning-fg)` |
| Course site and repository | `--o-coursesite-book-border` | `$o-coursesite-book-border` | `var(--o-yellow-400)` |
| Course site and repository | `--o-coursesite-border` | `$o-coursesite-rowelem-border` | `var(--o-border-strong)` |
| Course site and repository | `--o-coursesite-title` | `$o-coursesite-meta-title-color` | `var(--o-heading)` |
| Course site and repository | `--o-coursesite-catalog-border` | `$o-coursesite-catalog-border` | `var(--o-coursesite-border)` |
| Course site and repository | `--o-coursesite-start-xs-bg` | - | `var(--o-coursesite-start-bg)` |
| Course site and repository | `--o-coursesite-start-xs-fg` | `$o-coursesite-go-xs-color` | `var(--o-coursesite-start-fg)` |
| Course site and repository | `--o-coursesite-meta-lifecycle` | - | `var(--o-text)` |
| Course site and repository | `--o-coursesite-meta-author` | `$o-coursesite-meta-author-color` | `var(--o-text)` |
| Course site and repository | `--o-coursesite-sidecol-bg` | - | `var(--o-bg-subtle)` |
| Course site and repository | `--o-coursesite-sidecol-border` | - | `var(--o-border)` |
| Course site and repository | `--o-coursesite-row-bg` | `$o-coursesite-rowelem-bg` | `var(--o-white)` |
| Course site and repository | `--o-coursesite-row-hover-bg` | `$o-coursesite-rowelem-hover-bg` | `var(--o-bg-hover-subtle)` |
| Course site and repository | `--o-coursesite-progress-icon` | `$progress-bar-neutral-bg` | `var(--o-progress-bar-neutral-bg)` |
| Course site and repository | `--o-entry-benefit-border` | `$o-entry-benefit-border-color` | `var(--o-blue-500)` |
| Course site and repository | `--o-entry-benefit` | `$o-entry-benefit-color` | `var(--o-blue-500)` |
| Course site and repository | `--o-catalog-header-box-bg` | `$o-cat2-header-box-bg-color` | `var(--o-base-catalog-header-box-bg)` |
| Course site and repository | `--o-repo-info-border` | `o-neutral(250)` | `var(--o-neutral-250)` |
| Course site and repository | `--o-repo-info-separator-border` | `o-neutral(250)` | `var(--o-neutral-250)` |
| Course site and repository | `--o-repo-access-denied-cross` | `$o-repo-access-denied-cross-fill` | `var(--o-primary)` |
| Course site and repository | `--o-ac-billing-address-bg` | `$o-ac-ba-bg-color` | `var(--o-neutral-25)` |
| Course site and repository | `--o-ac-billing-address-border` | `o-neutral(250)` | `var(--o-neutral-250)` |
| Course site and repository | `--o-ac-billing-address-temporary-bg` | `$o-ac-ba-no-ident-bg-color` | `var(--o-white)` |
| Curriculum | `--o-curriculum-avatar-bg` | - | `var(--o-primary)` |
| Curriculum | `--o-curriculum-element-inactive` | `$o-curriculum-element-inactive-color` | `var(--o-neutral-500)` |
| Curriculum | `--o-curriculum-avatar-fg` | `$o-curriculum-avatar-color` | `var(--o-white)` |
| Curriculum | `--o-curriculum-widget-card-border` | `o-neutral(250)` | `var(--o-neutral-250)` |
| Curriculum | `--o-curriculum-widget-border` | `o-neutral(150)` | `var(--o-neutral-150)` |
| Curriculum | `--o-curriculum-widget-bg` | `$o-curriculum-widget-bg-color` | `var(--o-panel-bg)` |
| Curriculum | `--o-curriculum-import-error-bg` | `$o-curriculum-import-bg-error` | `var(--o-neutral-25)` |
| Curriculum | `--o-curriculum-import-new-bg` | `$o-curriculum-import-bg-new` | `var(--o-neutral-50)` |
| Curriculum | `--o-curriculum-import-changed-bg` | `$o-curriculum-import-bg-changed` | `var(--o-neutral-25)` |
| Curriculum | `--o-curriculum-import-ignored-bg` | `$o-curriculum-import-bg-ignored` | `var(--o-neutral-25)` |
| Evaluation form and quality | `--o-evaluation-insufficient` | `$o-evaluation-insufficient-color` | `var(--o-state-danger-bg)` |
| Evaluation form and quality | `--o-evaluation-insufficient-text` | `$o-evaluation-insufficient-color`; with its default the text of the state `danger` | `var(--o-state-danger-text)` |
| Evaluation form and quality | `--o-evaluation-insufficient-fill` | `$o-evaluation-insufficient-fill` | `var(--o-red-200)` |
| Evaluation form and quality | `--o-evaluation-neutral` | `$o-evaluation-neutral-color` | `var(--o-state-warning-bg)` |
| Evaluation form and quality | `--o-evaluation-neutral-text` | `$o-evaluation-neutral-color`; with its default the text of the state `warning` | `var(--o-state-warning-text)` |
| Evaluation form and quality | `--o-evaluation-neutral-fill` | `$o-evaluation-neutral-fill` | `var(--o-yellow-100)` |
| Evaluation form and quality | `--o-evaluation-sufficient` | `$o-evaluation-sufficient-color` | `var(--o-state-success-bg)` |
| Evaluation form and quality | `--o-evaluation-sufficient-text` | `$o-evaluation-sufficient-color`; with its default the text of the state `success` | `var(--o-state-success-text)` |
| Evaluation form and quality | `--o-evaluation-sufficient-fill` | `$o-evaluation-sufficient-fill` | `var(--o-green-200)` |
| Evaluation form and quality | `--o-evaluation-step-bg` | `$o-evaluation-step-background-color` | `var(--o-table-striped-bg)` |
| Evaluation form and quality | `--o-evaluation-slider-hover-bg` | `$o-evaluation-slider-hover-background-color` | `var(--o-table-hover-bg)` |
| Evaluation form and quality | `--o-quality-heatmap-base-bg` | `$o-qual-hm-base-background-color` | `var(--o-cyan-500)` |
| Evaluation form and quality | `--o-quality-unrated` | `$o-qual-hm-base-background-color` | `var(--o-quality-heatmap-base-bg)` |
| Folder | `--o-folder-card-thumbnail-folder-icon` | - | `var(--o-primary)` |
| Folder | `--o-folder-muted` | - | `var(--o-text-muted)` |
| Folder | `--o-folder-row-thumbnail-folder-icon` | - | `var(--o-primary)` |
| Folder | `--o-folder-row-thumbnail-image-border` | `o-neutral(150)` | `var(--o-neutral-150)` |
| Folder | `--o-folder-card-thumbnail-icon` | `$o-folder-card-thumbnail-icon-color` | `var(--o-neutral-300)` |
| Folder | `--o-files-size-okay` | `$o-files-size-okay`: the size icons of the large files in the administration | `var(--o-lime-300)` |
| Folder | `--o-files-size-warning` | `$o-files-size-warning` | `var(--o-orange-400)` |
| Folder | `--o-files-size-large` | `$o-files-size-large` | `var(--o-red-500)` |
| Forum | `--o-forum-message-footer-bg` | - | `var(--o-forum-message-header-bg)` |
| Forum | `--o-forum-message-footer-border` | - | `var(--o-forum-message-header-border)` |
| Forum | `--o-forum-message-header-bg` | `$o-forum-message-header-bg` | `var(--o-bg-subtle)` |
| Forum | `--o-forum-message-header-border` | - | `var(--o-border)` |
| Forum | `--o-forum-message-header-author` | - | `var(--o-link-subtle)` |
| Forum | `--o-forum-message-header-modified` | `$o-forum-message-header-modified-color` | `var(--o-state-warning-text)` |
| Forum | `--o-forum-message-footer-attachment` | - | `var(--o-forum-message-header-author)` |
| Forum | `--o-forum-quote-author` | - | `var(--o-text-muted)` |
| Forum | `--o-forum-quote` | `$o-forum-quote-color` | `var(--o-neutral-600)` |
| Forum | `--o-citation-quote` | `$o-cit-quote-color` | `var(--o-neutral-600)` |
| Forum | `--o-forum-message-new-glow` | - | `var(--o-state-success-bg)` |
| Forum | `--o-forum-message-highlight-glow` | - | `var(--o-state-warning-bg)` |
| High score | `--o-highscore-bar-myself` | - | `var(--o-primary)` |
| High score | `--o-highscore-score` | - | `var(--o-text-muted)` |
| High score | `--o-highscore-podium-first-bg` | `$o-hs-podium-first-bg` | `var(--o-yellow-300)` |
| High score | `--o-highscore-position-title` | `o-hs-position-title-color()` | `var(--o-text)` |
| High score | `--o-highscore-podium-second-bg` | `$o-hs-podium-second-bg` | `var(--o-neutral-400)` |
| High score | `--o-highscore-podium-third-bg` | `$o-hs-podium-third-bg` | `var(--o-orange-450)` |
| High score | `--o-highscore-bar-myself-hover` | `$o-hs-histogram-bar-myself-hover-color` | `var(--o-theme1-450)` |
| High score | `--o-highscore-bar-other-hover` | `$o-hs-histogram-bar-other-hover-color` | `var(--o-neutral-450)` |
| High score | `--o-highscore-podium-border` | `o-neutral(200)` | `var(--o-neutral-200)` |
| High score | `--o-highscore-rank-first` | `$o-hs-rank-first-color` | `var(--o-yellow-900)` |
| High score | `--o-highscore-rank-second` | `$o-hs-rank-second-color` | `var(--o-neutral-900)` |
| High score | `--o-highscore-rank-third` | `$o-hs-rank-third-color` | `var(--o-orange-900)` |
| High score | `--o-highscore-histogram-text` | `$o-hs-histogram-text-color`, follows `text-muted` | `var(--o-text-muted)` |
| High score | `--o-highscore-histogram-axis` | `$o-hs-histogram-axis-color` | `var(--o-neutral-450)` |
| High score | `--o-highscore-bar-other` | `$o-hs-histogram-bar-other-color` | `var(--o-neutral-500)` |
| High score | `--o-highscore-bar-empty` | `$o-hs-histogram-bar-empty-color` | `var(--o-neutral-1000)` |
| Immunity proof | `--o-immunity-proof-validated-bg` | `$o-ip-validated-bg-color` | `var(--o-lime-300)` |
| Immunity proof | `--o-immunity-proof-claimed-bg` | `$o-ip-claimed-bg-color` | `var(--o-orange-400)` |
| Immunity proof | `--o-immunity-proof-none-bg` | `$o-ip-none-bg-color` | `var(--o-red-500)` |
| Portfolio | `--o-portfolio-lead-bg` | `$o-portfolio-lead-background-color` | `var(--o-neutral-50)` |
| Portfolio | `--o-portfolio-lead-border` | `$o-portfolio-lead-border-color` | `var(--o-neutral-200)` |
| Portfolio | `--o-portfolio-lead-ended-bg` | `$o-portfolio-lead-ended-background-color` | `var(--o-state-danger-soft-bg)` |
| Portfolio | `--o-portfolio-lead-ended-border` | `$o-portfolio-lead-ended-border-color` | `var(--o-state-danger-soft-border)` |
| Projects | `--o-proj-avatar-fg` | `$o-proj-avatar-color` | `var(--o-white)` |
| Projects | `--o-proj-timeline-overdue` | `$o-proj-timeline-overdue-color` | `var(--o-state-danger-bg)` |
| Projects | `--o-proj-timeline-today` | `$o-proj-timeline-today-color` | `var(--o-state-neutral-bg)` |
| Portfolio | `--o-portfolio-assignment` | `$o-portfolio-assignment-color` | `var(--o-state-danger-bg)` |
| Portfolio | `--o-portfolio-assignment-bg` | `$o-portfolio-assignment-background-color` | `var(--o-state-danger-soft-bg)` |
| Portfolio | `--o-portfolio-media-content-bg` | `$o-portfolio-media-content-background-color` | `var(--o-neutral-25)` |
| Portfolio | `--o-portfolio-publication-nested-bg` | `o-neutral(50)`: the third level of the list of a publication | `var(--o-neutral-50)` |
| Portfolio | `--o-media-version-label-border` | `$o-media-version-label-color` | `var(--o-state-neutral-text)` |
| Portfolio | `--o-media-version-label-fg` | `$o-media-version-label-text` | `var(--o-state-neutral-text)` |
| Portfolio | `--o-media-version-label-bg` | `$o-media-version-label-bg` | `var(--o-state-neutral-soft-bg)` |
| Practice | `--o-practice-challenge-progress-bg` | - | `var(--o-primary)` |
| Practice | `--o-practice-level-disc` | - | `var(--o-primary)` |
| Practice | `--o-practice-play-main-border` | - | `var(--o-primary)` |
| Practice | `--o-practice-rank-me` | - | `var(--o-primary)` |
| Practice | `--o-practice-icon` | `o-neutral(300)` | `var(--o-neutral-300)` |
| Practice | `--o-practice-progress-not-bg` | `$o-practice-progress-not-bg-color` | `var(--o-neutral-300)` |
| Practice | `--o-practice-progress-l1-bg` | `$o-practice-progress-l1-bg-color` | `var(--o-cyan-500)` |
| Practice | `--o-practice-progress-l2-bg` | `$o-practice-progress-l2-bg-color` | `var(--o-magenta-700)` |
| Practice | `--o-practice-progress-l3-bg` | `$o-practice-progress-l3-bg-color` | `var(--o-orange-500)` |
| Practice | `--o-practice-progress-l4-bg` | `$o-practice-progress-l4-bg-color` | `var(--o-yellow-300)` |
| Practice | `--o-practice-progress-l5-bg` | `$o-practice-progress-l5-bg-color` | `var(--o-lime-500)` |
| Practice | `--o-practice-play-bg` | `$o-practice-play-bg-color` | `var(--o-neutral-25)` |
| Practice | `--o-practice-play-border` | `$o-practice-play-border-color` | `var(--o-neutral-150)` |
| Practice | `--o-practice-play-main-bg` | `$o-practice-play-main-bg-color` | `var(--o-base-practice-play-main-bg)` |
| Practice | `--o-practice-play-start-link-bg` | `$o-practice-play-start-link-bg-color` | `var(--o-neutral-50)` |
| Rating | `--o-rating-star` | `o-palette("yellow", 400)` | `var(--o-yellow-400)` |
| Room management | `--o-room-status-inactive` | `$gray-light` | `var(--o-neutral-500)` |
| Users and authentication | `--o-user-info-portrait-border` | `o-neutral(0)` | `var(--o-white)` |
| Users and authentication | `--o-user-initials-fg` | `$o-user-initials-color` | `var(--o-white)` |
| Users and authentication | `--o-user-initials-base-bg` | `$o-user-initials-base-bg-color` | `var(--o-neutral-500)` |
| Users and authentication | `--o-user-info-profile-border` | `o-neutral(300)` | `var(--o-neutral-300)` |
| Users and authentication | `--o-user-status-inactive-border` | `o-state-color("inactive", "bg")` | `var(--o-slate-500)` |
| Users and authentication | `--o-user-status-deleted-border` | `o-state-color("inactive", "border", "dark")` | `var(--o-slate-800)` |
| Users and authentication | `--o-user-info-border` | `o-neutral(250)` | `var(--o-neutral-250)` |
| Users and authentication | `--o-user-info-divider-border` | - | `var(--o-user-info-border)` |
| Users and authentication | `--o-panel-authentication-border` | `o-neutral(150)` | `var(--o-neutral-150)` |
| Users and authentication | `--o-authentication-level1` | `$o-authentication-color-level1` | `var(--o-orange-700)` |
| Users and authentication | `--o-authentication-level2` | `$o-authentication-color-level2` | `var(--o-blue-800)` |
| Users and authentication | `--o-authentication-level3` | `$o-authentication-color-level3` | `var(--o-lime-700)` |
| Selectus | `--o-selectus-review-glow` | - | `var(--o-primary)` |
| Selectus | `--o-selectus-review-comment-link` | - | `var(--o-link)` |
| Selectus | `--o-selectus-review-comments-bg` | `$navbar-default-bg` | `var(--o-bg)` |
| Selectus | `--o-selectus-review-comments-border` | `$navbar-default-border` | `var(--o-neutral-100)` |
| Selectus | `--o-selectus-onhold` | `o-scale-a11y-color($o-selectus-onhold-color, o-table-row-darkest-bg())`, follows `text-muted` | `var(--o-neutral-600)` |
| Selectus | `--o-selectus-onhold-decision` | `o-neutral(700)`: the text of a row on hold with a decision | `var(--o-neutral-700)` |
| Selectus | `--o-selectus-review-comment-glow` | `$o-selectus-review-comment-glowing-color` | `var(--o-state-warning-bg)` |
| Selectus | `--o-selectus-review-comment-date` | `$o-selectus-review-comment-date-color` | `var(--o-neutral-500)` |
| Selectus | `--o-selectus-mail-disabled` | `o-scale-a11y-color($o-selectus-mail-disabled-color, o-table-row-darkest-bg())`, follows `text-muted` | `var(--o-neutral-600)` |
| Selectus | `--o-selectus-rating-a-bg` | `o-palette("green", 500)` | `var(--o-green-500)` |
| Selectus | `--o-selectus-rating-a-fg` | `o-neutral(0)` | `var(--o-white)` |
| Selectus | `--o-selectus-rating-b-bg` | `o-palette("yellow", 400)` | `var(--o-yellow-400)` |
| Selectus | `--o-selectus-rating-b-fg` | `o-neutral(950)`: dark text, 10.98:1 on the hover and the pressed fill `yellow-300` | `var(--o-neutral-950)` |
| Selectus | `--o-selectus-rating-c-bg` | `o-palette("red", 500)`: the red fill of the palette, 4.5:1 for the white text | `var(--o-red-500)` |
| Selectus | `--o-selectus-rating-c-fg` | `o-neutral(0)` | `var(--o-white)` |
| Selectus | `--o-selectus-rating-abstain-bg` | `o-neutral(600)` | `var(--o-neutral-600)` |
| Selectus | `--o-selectus-rating-abstain-fg` | `o-neutral(0)` | `var(--o-white)` |
| Selectus | `--o-selectus-rating-a-text` | `o-scale-a11y-color(o-palette("green", 500), o-table-row-darkest-bg())`, follows `selectus-rating-a-bg`: the letter A in the explanation of the rating policy, 4.5:1 on the darkest table row fill | `var(--o-green-600)` |
| Selectus | `--o-selectus-rating-b-text` | `o-scale-a11y-color(o-palette("yellow", 500), o-table-row-darkest-bg())`: the letter B in the explanation of the rating policy, 4.5:1 on the darkest table row fill | `var(--o-yellow-600)` |
| Selectus | `--o-selectus-rating-c-text` | `o-scale-a11y-color(o-palette("red", 500), o-table-row-darkest-bg())`: the letter C in the explanation of the rating policy, the fill of button C adjusted to 4.5:1 on the darkest table row fill | `var(--o-red-600)` |
| Selectus | `--o-selectus-rating-a-mark` | `"state-success-bg"`: the mark of rating A in the overview and of the own rating, the solid fill of the state; no pair, the border of the mark has 3:1 on the rows | `var(--o-state-success-bg)` |
| Selectus | `--o-selectus-rating-b-mark` | `"state-warning-bg"`: the mark of rating B, the solid fill of the state | `var(--o-state-warning-bg)` |
| Selectus | `--o-selectus-rating-c-mark` | `"state-danger-bg"`: the mark of rating C, the solid fill of the state | `var(--o-state-danger-bg)` |
| Selectus | `--o-selectus-rating-a-mark-fg` | - | `var(--o-state-success-fg)` |
| Selectus | `--o-selectus-rating-b-mark-fg` | - | `var(--o-state-warning-fg)` |
| Selectus | `--o-selectus-rating-c-mark-fg` | - | `var(--o-state-danger-fg)` |
| Selectus | `--o-selectus-decision-a-bg` | `$o-selectus-table-a-decision-bg` | `var(--o-green-200)` |
| Selectus | `--o-selectus-decision-b-bg` | `$o-selectus-table-b-decision-bg` | `var(--o-yellow-100)` |
| Selectus | `--o-selectus-decision-c-bg` | `$o-selectus-table-c-decision-bg` | `var(--o-red-100)` |
| Selectus | `--o-selectus-decision-a-hover-bg` | `$o-selectus-table-a-decision-bg-hover` | `var(--o-green-300)` |
| Selectus | `--o-selectus-decision-b-hover-bg` | `$o-selectus-table-b-decision-bg-hover` | `var(--o-yellow-200)` |
| Selectus | `--o-selectus-decision-c-hover-bg` | `$o-selectus-table-c-decision-bg-hover` | `var(--o-red-200)` |
| Selectus | `--o-selectus-status-preparation` | - | `var(--o-state-neutral-text)` |
| Selectus | `--o-selectus-status-published` | - | `var(--o-state-success-text)` |
| Selectus | `--o-selectus-status-published-screening` | - | `var(--o-state-success-text)` |
| Selectus | `--o-selectus-status-screening` | -; the back circle of the two screening icons, never shown alone | `var(--o-state-warning-bg)` |
| Selectus | `--o-selectus-status-closed-screening` | - | `var(--o-state-critical-text)` |
| Selectus | `--o-selectus-status-closed` | - | `var(--o-state-danger-text)` |
| Selectus | `--o-selectus-status-reporting` | - | `var(--o-state-finished-text)` |
| Selectus | `--o-selectus-status-deactivated` | - | `var(--o-state-inactive-text)` |
| Tests and question pool | `--o-drawing-border` | - | `var(--o-primary)` |
| Tests and question pool | `--o-drawing-select-border` | - | `var(--o-primary)` |
| Tests and question pool | `--o-drawing-select-bg` | `$o-drawing-select-bg` | `var(--o-base-drawing-select-bg)` |
| Tests and question pool | `--o-qpool-arrow-selected-bg` | - | `var(--o-navbar-link-active-bg)` |
| Tests and question pool | `--o-qpool-arrow-selected-fg` | - | `var(--o-navbar-link-active)` |
| Tests and question pool | `--o-qpool-arrow-bg` | `$o-qpool-arrow-bg-color` | `var(--o-white)` |
| Tests and question pool | `--o-qpool-arrow-draft-border` | `o-state-color("neutral", "bg")` | `var(--o-blue-500)` |
| Tests and question pool | `--o-qti-attempts` | - | `var(--o-text-muted)` |
| Tests and question pool | `--o-qti-gap-border` | `$o-qti-gap-border-color` | `var(--o-border-strong)` |
| Tests and question pool | `--o-qti-text-entry-border` | `$o-qti-textEntryInteraction-border-color` | `var(--o-qti-gap-border)` |
| Tests and question pool | `--o-qti-text-entry-bg` | `$o-qti-textEntryInteraction-bg` | `var(--o-white)` |
| Tests and question pool | `--o-qti-text-entry-fg` | `$o-qti-textEntryInteraction-color` | `var(--o-text)` |
| Tests and question pool | `--o-qti-text-entry-filled-fg` | `$o-qti-textEntryInteraction-filled-color` | `var(--o-text)` |
| Tests and question pool | `--o-qti-text-entry-filled-bg` | `$o-qti-textEntryInteraction-filled-bg` | `var(--o-state-neutral-soft-bg)` |
| Tests and question pool | `--o-qti-text-entry-filled-border` | `$o-qti-textEntryInteraction-filled-border-color` | `var(--o-state-neutral-soft-border)` |
| Tests and question pool | `--o-qti-gap-drag-border` | - | `var(--o-primary)` |
| Tests and question pool | `--o-qti-gap-selected-border` | - | `var(--o-primary)` |
| Tests and question pool | `--o-qti-text-gap-border` | `o-neutral(1000)` | `var(--o-neutral-1000)` |
| Tests and question pool | `--o-qti-gaptext-alternative-bg` | `$gray-lighter` | `var(--o-neutral-100)` |
| Tests and question pool | `--o-qti-gaptext-alternative-fg` | `$gray` | `var(--o-neutral-600)` |
| Tests and question pool | `--o-qti-help` | `$gray-light` | `var(--o-neutral-500)` |
| Tests and question pool | `--o-qti-match-selected-bg` | `$o-qti-match-selected-bg` | `var(--o-yellow-200)` |
| Tests and question pool | `--o-qti-match-drop-accept-border` | `$o-qti-match-drop-accept-border-color` | `var(--o-blue-800)` |
| Tests and question pool | `--o-qti-match-true-false-unanswered-bg` | `$o-qti-match-true-false-unanswered-bg` | `var(--o-neutral-25)` |
| Tests and question pool | `--o-qti-match-true-false-wrong-bg` | `$o-qti-match-true-false-wrong-bg` | `var(--o-pink-300)` |
| Tests and question pool | `--o-qti-match-kprim-wrong-bg` | `$o-qti-match-kprim-wrong-bg` | `var(--o-pink-300)` |
| Tests and question pool | `--o-qti-order-drop-accept-border` | `$o-qti-order-drop-accept-border-color` | `var(--o-blue-800)` |
| Tests and question pool | `--o-qti-hottext-checked` | - | `var(--o-text)` |
| Tests and question pool | `--o-qti-hottext` | - | `var(--o-text)` |
| Tests and question pool | `--o-qti-menu-link-active` | - | `var(--o-tree-link-active)` |
| Tests and question pool | `--o-qti-menu-link-active-hover-bg` | - | `var(--o-tree-link-active-hover-bg)` |
| Tests and question pool | `--o-qti-menu-link-active-hover` | - | `var(--o-tree-link-active-hover)` |
| Tests and question pool | `--o-qti-menu-link` | - | `var(--o-tree-link)` |
| Tests and question pool | `--o-qti-menu-link-hover` | - | `var(--o-tree-link-hover)` |
| Tests and question pool | `--o-qti-status-correct` | - | `var(--o-state-success-text)` |
| Tests and question pool | `--o-qti-status-incorrect` | - | `var(--o-state-danger-text)` |
| Tests and question pool | `--o-qti-status-review` | - | `var(--o-state-warning-text)` |
| Tests and question pool | `--o-qti-status-ended` | `$o-qti-status-ended-color` | `var(--o-state-finished-text)` |
| Tests and question pool | `--o-qti-status-invalid` | `$o-qti-status-invalid-color` | `var(--o-state-danger-text)` |
| Tests and question pool | `--o-qti-status-not-presented` | `$o-qti-status-notPresented-color` | `var(--o-slate-500)` |
| Tests and question pool | `--o-qti-status-not-answered` | `$o-qti-status-notAnswered-color` | `var(--o-state-critical-text)` |
| Tests and question pool | `--o-qti-bar-green` | `$o-qti-bar-green` | `var(--o-state-success-border)` |
| Tests and question pool | `--o-qti-bar-red` | `$o-qti-bar-red` | `var(--o-state-danger-border)` |
| Tests and question pool | `--o-qti-math-entry-gradient` | `o-neutral(50)` | `var(--o-neutral-50)` |
| Tests and question pool | `--o-qti-bad-response-warning` | `$o-qti-badResponse-warning-color` | `var(--o-state-warning-text)` |
| Tests and question pool | `--o-qti-bad-response` | `$o-qti-badResponse-color` | `var(--o-state-danger-text)` |
| Tests and question pool | `--o-qti-success-bg` | `$o-qti-success` | `var(--o-state-success-bg)` |
| Tests and question pool | `--o-qti-failure-bg` | `$o-qti-failure` | `var(--o-state-warning-bg)` |
| Tests and question pool | `--o-qti-error-bg` | `$o-qti-error` | `var(--o-state-danger-bg)` |
| Tests and question pool | `--o-qti-error-fg` | - | `var(--o-state-danger-fg)` |
| Tests and question pool | `--o-qti-menu-bg` | `$o-qti-menu-bg` | `var(--o-white)` |
| Tests and question pool | `--o-qti-menu-border` | `$o-qti-menu-border-color` | `var(--o-toolbar-border)` |
| Tests and question pool | `--o-qti-run-infos-bg` | `$o-qti-run-infos-bg` | `var(--o-qti-menu-bg)` |
| Tests and question pool | `--o-qti-run-infos-border` | `$o-qti-run-infos-border-color` | `var(--o-qti-menu-border)` |
| Tests and question pool | `--o-qti-run-infos-progress-bg` | `$o-qti-run-infos-progress-bg` | `var(--o-neutral-100)` |
| Tests and question pool | `--o-qti-run-infos-score-progress-bg` | `$o-qti-run-infos-score-progress-color` | `var(--o-progress-bar-neutral-bg)` |
| Tests and question pool | `--o-qti-run-infos-question-progress-bg` | `$o-qti-run-infos-question-progress-color` | `var(--o-progress-bar-neutral-bg)` |
| Tests and question pool | `--o-qti-item-title-bg` | `$o-qti-item-title-bg` | `var(--o-qti-menu-bg)` |
| Tests and question pool | `--o-qti-item-title-border` | `$o-qti-item-title-border-color` | `var(--o-qti-menu-border)` |
| Tests and question pool | `--o-qti-item-border` | `$o-qti-item-border-color` | `var(--o-qti-menu-border)` |
| Tests and question pool | `--o-qti-item-controls-bg` | `$o-qti-item-controls-bg` | `var(--o-qti-menu-bg)` |
| Tests and question pool | `--o-qti-item-controls-border` | `$o-qti-item-controls-border-color` | `var(--o-qti-menu-border)` |
| Tests and question pool | `--o-qti-item-max-score-border` | `$o-qti-item-max-score-border-color` | `var(--o-neutral-1000)` |
| Tests and question pool | `--o-qti-order-source-bg` | `$o-qti-order-source-bg` | `var(--o-state-warning-soft-bg)` |
| Tests and question pool | `--o-qti-order-sources-bg` | `$o-qti-order-sources-bg` | `var(--o-qti-run-infos-bg)` |
| Tests and question pool | `--o-qti-order-sources-border` | `$o-qti-order-sources-border-color` | `var(--o-qti-run-infos-border)` |
| Tests and question pool | `--o-qti-order-target-bg` | `$o-qti-order-target-bg` | `var(--o-state-neutral-soft-bg)` |
| Tests and question pool | `--o-qti-order-target-border` | `$o-qti-order-target-border-color` | `var(--o-state-neutral-bg)` |
| Tests and question pool | `--o-qti-choice-tablelayout-bg` | `$o-qti-choice-tablelayout-bg` | `var(--o-neutral-150)` |
| Tests and question pool | `--o-qti-match-kprim-correct-bg` | `$o-qti-match-kprim-correct-bg` | `var(--o-state-success-soft-bg)` |
| Tests and question pool | `--o-qti-match-sources-bg` | `$o-qti-match-sources-bg` | `var(--o-qti-run-infos-bg)` |
| Tests and question pool | `--o-qti-match-sources-border` | `$o-qti-match-sources-border-color` | `var(--o-qti-run-infos-border)` |
| Tests and question pool | `--o-qti-match-source-bg` | `$o-qti-match-source-bg` | `var(--o-state-warning-soft-bg)` |
| Tests and question pool | `--o-qti-match-selected-border` | `$o-qti-match-selected-border-color` | `var(--o-state-warning-bg)` |
| Tests and question pool | `--o-qti-match-drag-border` | `$o-qti-match-drag-border-color` | `var(--o-state-warning-bg)` |
| Tests and question pool | `--o-qti-match-target-bg` | `$o-qti-match-target-bg` | `var(--o-state-neutral-soft-bg)` |
| Tests and question pool | `--o-qti-match-target-border` | `$o-qti-match-target-border-color` | `var(--o-state-neutral-bg)` |
| Tests and question pool | `--o-qti-match-choosed-border` | `$o-qti-match-choosed-border-color` | `var(--o-neutral-500)` |
| Tests and question pool | `--o-qti-match-true-false-right-bg` | `$o-qti-match-true-false-right-bg` | `var(--o-state-success-soft-bg)` |
| Tests and question pool | `--o-qti-hottext-bg` | `$o-qti-hottext-bg` | `var(--o-qti-menu-bg)` |
| Tests and question pool | `--o-qti-hottext-border` | `$o-qti-hottext-border-color` | `var(--o-qti-menu-border)` |
| Tests and question pool | `--o-qti-hottext-checked-bg` | `$o-qti-hottext-checked-bg` | `var(--o-state-neutral-soft-bg)` |
| Tests and question pool | `--o-qti-hottext-checked-border` | `$o-qti-hottext-checked-border-color` | `var(--o-state-neutral-soft-border)` |
| Tests and question pool | `--o-qti-highlight-border` | `$o-qti-highlight-color` | `var(--o-state-danger-bg)` |
| Tests and question pool | `--o-qti-box-text` | `$o-qti-box-color` | `var(--o-neutral-500)` |
| Tests and question pool | `--o-qti-box-bg` | `$o-qti-box-bg` | `var(--o-neutral-100)` |
| Tests and question pool | `--o-qti-editor-box-border` | `$o-qti-editor-box-border-color` | `var(--o-neutral-150)` |
| Tests and question pool | `--o-qti-log-viewer-manual-correction-bg` | `$o-qti-log-viewer-manual-correction-bg-color` | `var(--o-yellow-50)` |
| Tests and question pool | `--o-qti-inline-choice-print-border` | `$o-qti-inline-choice-print-border-color` | `var(--o-neutral-450)` |
| Topic broker | `--o-topicbroker-enrolled` | - | `var(--o-state-success-text)` |
| Topic broker | `--o-topicbroker-fillin` | - | `var(--o-text-muted)` |
| Topic broker | `--o-topicbroker-waiting` | - | `var(--o-state-warning-text)` |
| Topic broker | `--o-topicbroker-title-abbr-bg` | - | `var(--o-btn-primary-bg)` |
| Topic broker | `--o-topicbroker-title-abbr-fg` | - | `var(--o-btn-primary-fg)` |
| Topic broker | `--o-topicbroker-title-abbr-border` | `$btn-primary-color` | `var(--o-btn-primary-fg)` |
| Topic broker | `--o-topicbroker-placeholder-title-abbr-border` | `o-neutral(0)` | `var(--o-white)` |
| Topic broker | `--o-topicbroker-details-separator-border` | `$panel-default-border` | `var(--o-panel-default-border)` |
| Topic broker | `--o-topicbroker-weighting-grid-border` | `$panel-default-border` | `var(--o-panel-default-border)` |
| User authentication | `--o-authentication-label-bg` | - | `var(--o-primary)` |
| Video | `--o-video-slider-bg` | `$gray` | `var(--o-neutral-600)` |
| Video | `--o-video-bright` | `$o-video-color` | `var(--o-neutral-25)` |
| Video | `--o-video-border` | `$o-video-border-color` | `var(--o-neutral-25)` |
| Video | `--o-video-controls-bg` | `$o-video-controls-bg` | `var(--o-base-video-controls-bg)` |
| Video | `--o-video-marker-bg` | `$o-video-marker-bg-color` | `var(--o-neutral-100)` |
| Video | `--o-video-time-marker-default-bg` | `$o-video-time-marker-default-bg-color` | `var(--o-state-neutral-bg)` |
| Video | `--o-video-timeline-correct-bg` | `$o-video-timeline-correct-bg` | `var(--o-state-success-bg)` |
| Video | `--o-video-timeline-incorrect-bg` | `$o-video-timeline-incorrect-bg` | `var(--o-state-danger-bg)` |
| Video | `--o-recorder-decoration` | `o-neutral(1000)` | `var(--o-neutral-1000)` |
| Video | `--o-recorder-recording` | `o-palette("red", 300)` | `var(--o-red-300)` |
| Video | `--o-recorder-record` | `o-palette("red", 450)` | `var(--o-red-450)` |
| Video | `--o-recorder-record-hover` | `o-palette("red", 600)` | `var(--o-red-600)` |
| Video | `--o-recorder-record-active` | `o-palette("red", 700)` | `var(--o-red-700)` |
| Video | `--o-recorder-symbol` | `o-neutral(1000)` | `var(--o-neutral-1000)` |
| Video | `--o-recorder-symbol-hover` | `o-neutral(900)` | `var(--o-neutral-900)` |
| Video | `--o-recorder-symbol-active` | `o-neutral(750)` | `var(--o-neutral-750)` |
| Video | `--o-video-category-active-bg` | `o-palette("gray", 200)` | `var(--o-gray-200)` |
| Video | `--o-video-category-edit-bg` | `o-neutral(50)`: the button that edits the categories of a segment | `var(--o-neutral-50)` |
| Video task | `--o-video-startbox-main-border` | - | `var(--o-primary)` |
| Video task | `--o-video-startbox-main-bg` | `$o-video-startbox-main-bg-color` | `var(--o-base-video-startbox-main-bg)` |
| Video task | `--o-video-practice` | `$o-video-color-practice` | `var(--o-white)` |
| Video task | `--o-video-recording-info-bg` | `$o-color-note-text-bg` | `var(--o-neutral-25)` |
| Video task | `--o-video-recording-info-fg` | `$o-color-note` | `var(--o-neutral-500)` |
| Video task | `--o-video-correct-segments` | `$o-video-correct-segments-color` | `var(--o-state-success-text)` |
| Video task | `--o-video-notcorrect-segments` | `$o-video-notcorrect-segments-color` | `var(--o-state-danger-text)` |
| Video task | `--o-videotask-marker-assign-bg` | `$gray-dark` | `var(--o-neutral-800)` |
| Video task | `--o-icon-trophy` | `o-palette("yellow", 300)`: the trophy icon `.o_icon_trophy` at the end of a practice, the step nearest to `gold` | `var(--o-yellow-300)` |

**Shade tokens:** a shade token holds the darker or lighter colour of an element token, a semantic token or a state token. `$o-token-shades` in `modules/_tokens.scss` holds 144 shade tokens in four forms: `"name": ("token", percent)` is darker (116 tokens), `"name": ("token", percent, "lighten")` is lighter (19), `"name": ("token", angle, "hue")` turns the hue with `adjust-hue()` (1, a stop of a gradient), `"name": ("token", percent, "state")` is a state fill: darker, lighter by the same amount when it cannot get darker (8, the hover and pressed fills of the light buttons and the table filters, `o-contrast-shade()`). The compile computes the colour from the colour of the token. When that colour is a scale step (palette, neutral scale, brand ramp of a theme without an own `$brand-primary`), the shade token reads the nearest step of the scale of its token (`o-token-shade-scale()`: the same palette hue, the neutral scale or the brand ramp, never another hue): a step that differs from the token colour, on the same side (darker or lighter), and that keeps each contrast pair of the shade that the computed colour keeps; else the next nearest step. The token, its hover and its pressed fill are three different colours (`o-token-shade-trio()`), except a bright fill that goes lighter. Without such a step a bright fill with dark text (step 100 to 400 of a hue, e.g. the solid fill of yellow, step 300) goes one step lighter inside the hue; the hover and the pressed fill have the same step (`o-token-shade-lighter()`); for the own colour of a client theme the shade emits the computed literal value. The browser does no colour maths. The name is the name of the token and a suffix:

| Suffix | Colour | Example |
|---|---|---|
| `-hover`, `-active`, `-focus` | the colour of a state of a control | `--o-btn-primary-bg-hover`, `--o-tag-bg-active` |
| `-edge` | a darker edge around a fill: border, outline, text stroke | `--o-focus-edge`, `--o-immunity-proof-none-bg-edge`, `--o-rating-star-edge` |
| `-tint` | a lighter tint of the colour as a surface | `--o-immunity-proof-none-bg-tint` |
| `-stop-{n}` | the stop `n` of a gradient, from 1 | `--o-highscore-podium-first-bg-stop-1`, `--o-catalog-header-noimage-stop-4` |

A shade for an element without an own token for the role takes the name of the element and the role: `--o-file-upload-btn-bg-hover` (`btn-default-bg`, 5% darker, the button in the drop area of the file upload) and `--o-immunity-proof-{state}-fg` (the text on the fill, lighter).

| Shade token | Colour | Button state |
|---|---|---|
| `--o-{element}-bg-hover` | `{element}-bg`, 10% darker (light buttons and table filters: at most 10%; 10% lighter for a dark text on the five buttons of the direction rule below) | background: hover, focus, active |
| `--o-{element}-bg-active` | `{element}-bg`, 17% darker (16% for a bright fill with dark text; light buttons and table filters: at most 17%; lighter for a dark text on the five buttons of the direction rule below) | background: active together with hover or focus |
| `--o-{element}-border-hover` | `{element}-border`, 12% darker | border: hover, active |
| `--o-{element}-border-focus` | `{element}-border`, 25% darker | border: focus, active together with hover or focus |

The percentages are the percentages of the Bootstrap mixin `button-variant`, with two exceptions. First, `o-token-active-percent($fg, $bg)` in `modules/_tokens.scss` gives the active fill 16% when the text is darker than the fill, else 17%. A fill with light text keeps 17%, so its contrast does not go down. In light, `btn-dirty`, `coursesite-book` and `state-warning` get 16%. On their fill, the solid fill of yellow (step 300, `#F6C600`), neither amount keeps the dark text `#301E06` at 4.5:1 (16% gives `#A48400`, 4.47:1): their hover and pressed fills go one step lighter (see below).

Second, hover and pressed states keep the contrast of the normal state. The fills of `btn-primary-light`, `btn-danger-light`, `table-filter` and `table-filter-active` get darker by the largest amount up to 10% (hover) and 17% (pressed) at which the text keeps 4.5:1. `o-contrast-shade-amount($fg, $bg, $max)` in `_functions.scss` (chapter 6) computes the amount at compile time. In light, the light primary button gets 7% for both states, the light danger button 3%, the pressed table filter 14%. The borders keep 12% and 25%.

Third, a state must be visible. When no amount from 3% keeps 4.5:1 (a client theme whose button text has about 4.5:1 on white), the fill keeps 10% and 17% and the text of the state changes: the text tokens `{element}-fg-hover` and `{element}-fg-active` (`o-contrast-shade-text()`, chapter 6) hold the text adjusted for the fill. The mixin `button-variant` reads them as its optional arguments `$color-hover` (states with `-bg-hover`) and `$color-active` (pressed with hover or focus, `-bg-active`). In light and openolat the text tokens follow `-fg`. In 86 client themes the light primary button, in 9 the table filter and in 7 the active filter get the darker fill with the adjusted text; on the active filter the dark text turns white. A black fill cannot get darker: `o-contrast-shade()` (chapter 6) makes it lighter by the same amount (9 client themes with a black active filter get `#1A1A1A` under the pointer and `#2B2B2B` when pressed, the white text stays). The compile stops when one of the 8 fills has the colour of its normal fill (`$o-token-state-fills`).

These 14 elements have the 4 button shade tokens (56 tokens). The mixin `button-variant` reads them. The table shows the light value: a scale step, for `navbar-login` the shade token of the primary button. The solid fill of yellow (step 300, dark text: `state-warning`, `coursesite-book`) has no darker step of its hue that keeps the text: its hover and its pressed fill read step 200 of the hue (`o-token-shade-lighter()`). `btn-dirty` is a button of `$o-token-state-text-buttons` (see below): its dark text gives a lighter hover (step 200) and a lighter pressed fill (step 100):

| Element | Layer | `-bg-hover` | `-bg-active` | `-border-hover` | `-border-focus` | Read by |
|---|---|---|---|---|---|---|
| `btn-primary` | base | `theme1-600` | `theme1-700` | `theme1-800` | `theme1-900` | `.btn-primary` (`_bootstrap.scss`), the primary buttons of the modules |
| `btn-default` | base | `neutral-150` | `neutral-250` | `neutral-600` | `neutral-800` | `.btn-default` (`_bootstrap.scss`), `_cal.scss` |
| `btn-danger` | base | `red-600` | `red-700` | `red-800` | `red-900` | `.btn-danger` (`_bootstrap.scss`) |
| `btn-dirty` | base | `yellow-200` | `yellow-100` | `yellow-500` | `yellow-700` | dirty button `.o_button_dirty` (`_form.scss`) |
| `btn-primary-light` | base | `neutral-25` | `neutral-50` | `theme1-700` | `theme1-800` | `.o_button_primary_light` (`_helpers.scss`) |
| `btn-danger-light` | base | `neutral-25` | `neutral-50` | `red-600` | `red-800` | `.o_button_danger_light` (`_helpers.scss`) |
| `state-neutral` | base | `blue-600` | `blue-700` | `blue-800` | `blue-900` | `.btn-info` (`_bootstrap.scss`); `-bg-hover` also `.label-info[href]:hover` |
| `state-success` | base | `green-700` | `green-800` | `green-900` | `green-900` | `.btn-success` (`_bootstrap.scss`); `-bg-hover` also `.label-success[href]:hover` |
| `state-warning` | base | `yellow-200` | `yellow-200` | `yellow-500` | `yellow-700` | `.btn-warning` (`_bootstrap.scss`); `-bg-hover` also `.label-warning[href]:hover` |
| `table-filter` | framework | `neutral-150` | `neutral-250` | `theme1-800` | `theme1-900` | filter button of a table `.o_table_filter` (`_table.scss`) |
| `table-filter-active` | framework | `theme1-700` | `theme1-800` | `theme1-800` | `theme1-900` | active and open filter button (`_table.scss`) |
| `coursesite-start` | component | `theme1-600` | `theme1-700` | `theme1-800` | `theme1-900` | start button of the course site (`_coursesite.scss`) |
| `coursesite-book` | component | `yellow-200` | `yellow-200` | `yellow-500` | `yellow-700` | book button of the course site (`_coursesite.scss`) |
| `navbar-login` | framework | `btn-primary-bg-hover` | `btn-primary-bg-active` | `btn-primary-border-hover` | `btn-primary-border-focus` | login button of the navigation bar, guest navigation bar and login page (`_navbar.scss`) |

Direction of the hover and the pressed fill: six buttons can have a dark text (`$o-token-state-text-buttons` in `modules/_tokens.scss`: `btn-primary`, `chelp`, `tag-selection-selected`, `coursesite-start`, `navbar-login`, `btn-dirty`). Their `-bg-hover` and `-bg-active` take the direction from the colours of the `-fg` and `-bg` tokens after the overrides (`o-token-state-lighter()`). A text darker than the fill (a light primary colour) gives a lighter hover and pressed fill. A light text gives darker fills. A white fill cannot get lighter and gets darker. The percentages stay the same. In light the first five have white text on the primary colour, and the fills get darker; `btn-dirty` has dark text on `yellow-300`, and the fills get lighter (hover `yellow-200`, pressed `yellow-100`). With the realistic style (`styles/_realistic.scss`), a button with dark text has the flat fills of its tokens, without the black layer. The compile stops when the text of one of these buttons has its ratio on the normal fill but not on the hover or the pressed fill (`o-token-state-text-check()`, 37.1).

The login button of the navigation bar has the tokens `navbar-login-bg`, `navbar-login-fg` and `navbar-login-border`. Their defaults are references to `btn-primary-bg`, `btn-primary-fg` and `btn-primary-border`. While `navbar-login-bg` and `navbar-login-border` follow the primary button, their shade tokens are references to the shade tokens of the primary button (`$o-token-shade-aliases`): `--o-navbar-login-bg-hover: var(--o-btn-primary-bg-hover)`, also when the theme overrides the shade of the primary button. The compile computes no colour for them. When the theme sets `navbar-login-bg` or `navbar-login-border` in `$o-tokens`, their shade tokens follow the new colour like every shade token. A theme that sets one of the `navbar-login-*` tokens gives the button a flat fill, also with the realistic style (`o-navbar-login-own-colors()`, `_functions.scss`).

The other 88 shade tokens keep the percentage of the colour maths that they replace; the edge of a rating star (`rating-star-edge`) is 20% darker than `rating-star`. The shades of the state tokens are 5% darker for a soft fill and 10% darker for a text. A client theme that sets the Sass variable of the token gets the same colour as before. A mixin with a token argument builds the name of the shade token: `label-variant`, `table-row-variant`, `list-group-item-variant`, `bg-variant`, `text-emphasis-variant` and `form-control-validation` (`modules/_state_variant.scss`), `o-make-glossy-bg` (`modules/_mixins.scss`), `labeled-variant` (`modules/_various_modules.scss`).

| Shade token | Token | Colour | Light | Read by |
|---|---|---|---|---|
| `--o-selectus-rating-a-bg-hover` | `selectus-rating-a-bg` | 10% darker | `green-700` | rating buttons of selectus (`_selectus.scss`, mixin `button-variant`) |
| `--o-selectus-rating-a-bg-active` | `selectus-rating-a-bg` | 17% darker | `green-800` | rating buttons of selectus (`_selectus.scss`, mixin `button-variant`) |
| `--o-selectus-rating-b-bg-hover` | `selectus-rating-b-bg` | 10% darker | `yellow-300` | rating buttons of selectus (`_selectus.scss`, mixin `button-variant`) |
| `--o-selectus-rating-b-bg-active` | `selectus-rating-b-bg` | 17% darker | `yellow-300` | rating buttons of selectus (`_selectus.scss`, mixin `button-variant`) |
| `--o-selectus-rating-c-bg-hover` | `selectus-rating-c-bg` | 10% darker | `red-600` | rating buttons of selectus (`_selectus.scss`, mixin `button-variant`) |
| `--o-selectus-rating-c-bg-active` | `selectus-rating-c-bg` | 17% darker | `red-700` | rating buttons of selectus (`_selectus.scss`, mixin `button-variant`) |
| `--o-selectus-rating-abstain-bg-hover` | `selectus-rating-abstain-bg` | 10% darker | `neutral-750` | rating buttons of selectus (`_selectus.scss`, mixin `button-variant`) |
| `--o-selectus-rating-abstain-bg-active` | `selectus-rating-abstain-bg` | 17% darker | `neutral-800` | rating buttons of selectus (`_selectus.scss`, mixin `button-variant`) |
| `--o-addremove-add-bg-hover` | `addremove-add-bg` | 10% darker | `green-200` | `_addremove.scss` |
| `--o-addremove-remove-bg-hover` | `addremove-remove-bg` | 10% darker | `red-200` | `_addremove.scss` |
| `--o-competence-selected-border-hover` | `competence-selected-border` | 10% darker | `yellow-500` | `_taxonomy.scss` |
| `--o-competence-selected-border-active` | `competence-selected-border` | 15% darker | `yellow-600` | `_taxonomy.scss` |
| `--o-chelp-bg-hover` | `chelp-bg` | 8% darker | `theme1-600` | `_various_modules.scss` |
| `--o-chelp-border-hover` | `chelp-border` | 12% darker | `theme1-800` | `_various_modules.scss` |
| `--o-content-h5-hover` | `content-h5` | 10% darker | `neutral-900` | `_course.scss` |
| `--o-content-dimmed-hover` | `content-dimmed` | 10% darker | `neutral-600` | `_course.scss` |
| `--o-coursesite-title-hover` | `coursesite-title` | 10% darker | `neutral-900` | `_coursesite.scss` |
| `--o-focus-edge` | `focus` | 10% darker | `theme1-600` | `_card.scss` |
| `--o-file-upload-btn-bg-hover` | `btn-default-bg` | 5% darker | `neutral-50` | `_form.scss` |
| `--o-immunity-proof-validated-bg-tint` | `immunity-proof-validated-bg` | 31% lighter | `lime-50` | `_immunity_proof.scss` |
| `--o-immunity-proof-validated-fg` | `immunity-proof-validated-bg` | 33% lighter | `lime-50` | `_immunity_proof.scss` |
| `--o-immunity-proof-validated-bg-edge` | `immunity-proof-validated-bg` | 31% darker | `lime-500` | `_immunity_proof.scss` |
| `--o-immunity-proof-claimed-bg-tint` | `immunity-proof-claimed-bg` | 45% lighter | `orange-50` | `_immunity_proof.scss` |
| `--o-immunity-proof-claimed-fg` | `immunity-proof-claimed-bg` | 45% lighter | `orange-50` | `_immunity_proof.scss` |
| `--o-immunity-proof-claimed-bg-edge` | `immunity-proof-claimed-bg` | 23% darker | `orange-500` | `_immunity_proof.scss` |
| `--o-immunity-proof-none-bg-tint` | `immunity-proof-none-bg` | 48% lighter | `red-200` | `_immunity_proof.scss` |
| `--o-immunity-proof-none-fg` | `immunity-proof-none-bg` | 48% lighter | `red-200` | `_immunity_proof.scss` |
| `--o-immunity-proof-none-bg-edge` | `immunity-proof-none-bg` | 25% darker | `red-800` | `_immunity_proof.scss` |
| `--o-tag-bg-hover` | `tag-bg` | 10% darker | `theme1-600` | `_tags.scss` |
| `--o-tag-bg-active` | `tag-bg` | 15% darker | `theme1-700` | `_tags.scss` |
| `--o-tag-selected-bg-hover` | `tag-selected-bg` | 10% darker | `yellow-400` | `_tags.scss` |
| `--o-tag-selected-bg-active` | `tag-selected-bg` | 15% darker | `yellow-400` | `_tags.scss` |
| `--o-tag-selection-bg-hover` | `tag-selection-bg` | 10% darker | `neutral-150` | `_tags.scss` |
| `--o-tag-selection-bg-active` | `tag-selection-bg` | 15% darker | `neutral-200` | `_tags.scss` |
| `--o-tag-selection-border-hover` | `tag-selection-border` | 12% darker | `neutral-400` | `_tags.scss` |
| `--o-tag-selection-selected-bg-hover` | `tag-selection-selected-bg` | 10% darker | `theme1-600` | `_tags.scss` |
| `--o-tag-selection-selected-bg-active` | `tag-selection-selected-bg` | 15% darker | `theme1-700` | `_tags.scss` |
| `--o-tag-selection-selected-border-hover` | `tag-selection-selected-border` | 10% darker | `theme1-700` | `_tags.scss` |
| `--o-tag-selection-selected-border-active` | `tag-selection-selected-border` | 15% darker | `theme1-800` | `_tags.scss` |
| `--o-tag-selected-border-hover` | `tag-selected-border` | 10% darker | `yellow-500` | `_tags.scss` |
| `--o-tag-selected-border-active` | `tag-selected-border` | 15% darker | `yellow-600` | `_tags.scss` |
| `--o-tag-selection-remove-selected-bg-hover` | `tag-selection-remove-selected-bg` | 10% darker | `red-600` | `_tags.scss` |
| `--o-tag-selection-remove-selected-bg-active` | `tag-selection-remove-selected-bg` | 15% darker | `red-700` | `_tags.scss` |
| `--o-tag-selection-remove-selected-border-hover` | `tag-selection-remove-selected-border` | 10% darker | `red-700` | `_tags.scss` |
| `--o-tag-selection-remove-selected-border-active` | `tag-selection-remove-selected-border` | 15% darker | `red-800` | `_tags.scss` |
| `--o-tinymce-danger-bg-edge` | `tinymce-danger-bg` | 25% darker | `red-400` | `_tinymce.scss` |
| `--o-toolbar-close-hover` | `toolbar-close` | 15% darker | `red-700` | `_breadcrumb.scss`, `_toolbar.scss` |
| `--o-registration-otp-error-bg-focus` | `box-error-bg` | 10% darker | `red-200` | `_dmz.scss` |
| `--o-page-spacer-border-hover` | `border-subtle` | 10% darker | `neutral-250` | `_contenteditor.scss` |
| `--o-editor-part-toolbar-link-hover` | `editor-part-toolbar-link` | 10% darker | `neutral-150` | `_contenteditor.scss` |
| `--o-popover-title-bg-edge` | `popover-title-bg` | 5% darker | `neutral-150` | `_dialog.scss` |
| `--o-im-chat-from-hover` | `im-chat-from` | 10% darker | `neutral-750` | `_im.scss` |
| `--o-rating-star-edge` | `rating-star` | 20% darker | `yellow-600` | text stroke around a rating star (`_rating_and_comments.scss`) |
| `--o-panel-placeholder-border-hover` | `panel-placeholder-border` | 10% darker | `neutral-400` | `_form.scss` |
| `--o-highscore-podium-first-bg-stop-1` | `highscore-podium-first-bg` | 40% lighter | `yellow-100` | podium of the high score (`_highscore.scss`, mixin `o-make-glossy-bg`) |
| `--o-highscore-podium-first-bg-stop-2` | `highscore-podium-first-bg` | 10% lighter | `yellow-200` | podium of the high score (`_highscore.scss`, mixin `o-make-glossy-bg`) |
| `--o-highscore-podium-first-bg-stop-4` | `highscore-podium-first-bg` | 20% lighter | `yellow-200` | podium of the high score (`_highscore.scss`, mixin `o-make-glossy-bg`) |
| `--o-highscore-podium-second-bg-stop-1` | `highscore-podium-second-bg` | 40% lighter | `white` | podium of the high score (`_highscore.scss`, mixin `o-make-glossy-bg`) |
| `--o-highscore-podium-second-bg-stop-2` | `highscore-podium-second-bg` | 10% lighter | `neutral-250` | podium of the high score (`_highscore.scss`, mixin `o-make-glossy-bg`) |
| `--o-highscore-podium-second-bg-stop-4` | `highscore-podium-second-bg` | 20% lighter | `neutral-100` | podium of the high score (`_highscore.scss`, mixin `o-make-glossy-bg`) |
| `--o-highscore-podium-third-bg-stop-1` | `highscore-podium-third-bg` | 40% lighter | `orange-100` | podium of the high score (`_highscore.scss`, mixin `o-make-glossy-bg`) |
| `--o-highscore-podium-third-bg-stop-2` | `highscore-podium-third-bg` | 10% lighter | `orange-400` | podium of the high score (`_highscore.scss`, mixin `o-make-glossy-bg`) |
| `--o-highscore-podium-third-bg-stop-4` | `highscore-podium-third-bg` | 20% lighter | `orange-300` | podium of the high score (`_highscore.scss`, mixin `o-make-glossy-bg`) |
| `--o-table-sticky-col-edge` | `table-border` | 10% darker | `neutral-300` | `_table.scss` |
| `--o-text-emphasis-primary-hover` | `text-emphasis-primary` | 10% darker | `theme1-600` | `.text-primary` (`bootstrap/_type.scss`, mixin `text-emphasis-variant`) |
| `--o-label-default-bg-hover` | `label-default-bg` | 10% darker | `neutral-600` | `.label-default[href]:hover` (`bootstrap/_labels.scss`) |
| `--o-label-primary-bg-hover` | `label-primary-bg` | 10% darker | `theme1-600` | `.label-primary[href]:hover` (`bootstrap/_labels.scss`) |
| `--o-table-active-bg-hover` | `table-active-bg` | 5% darker | `theme1-300` | `.table-hover` row `.active` (`bootstrap/_tables.scss`, mixin `table-row-variant`) |
| `--o-jumbotron-bg-edge` | `jumbotron-bg` | 10% darker | `neutral-250` | `.jumbotron hr` (`bootstrap/_jumbotron.scss`) |
| `--o-competence-bg-hover` | `competence-bg` | 10% darker | `neutral-150` | `_taxonomy.scss` |
| `--o-competence-bg-active` | `competence-bg` | 15% darker | `neutral-200` | `_taxonomy.scss` |
| `--o-labeled-bg-hover` | `labeled-bg` | 10% darker | `gray-700` | label without a status class `.o_labeled`, `.o_labeled_light` (`_various_modules.scss`, mixin `labeled-variant`) |
| `--o-labeled-border-hover` | `labeled-border` | 12% darker | `gray-900` | label without a status class `.o_labeled`, `.o_labeled_light` (`_various_modules.scss`, mixin `labeled-variant`) |
| `--o-labeled-light-bg-hover` | `labeled-light-bg` | 10% darker | `neutral-150` | label without a status class `.o_labeled`, `.o_labeled_light` (`_various_modules.scss`, mixin `labeled-variant`) |
| `--o-labeled-light-border-hover` | `labeled-light-border` | 12% darker | `gray-800` | label without a status class `.o_labeled`, `.o_labeled_light` (`_various_modules.scss`, mixin `labeled-variant`) |
| `--o-video-bright-edge` | `video-bright` | 10% darker | `neutral-200` | `_videotask.scss` |
| `--o-catalog-header-noimage-stop-1` | `primary` | 80% lighter | `blue-50` | catalog header without an image: default of `$o-cat2-header-noimage-bg` (`_config.scss`) |
| `--o-catalog-header-noimage-stop-3` | `primary` | 55% lighter | `blue-50` | catalog header without an image: default of `$o-cat2-header-noimage-bg` (`_config.scss`) |
| `--o-catalog-header-noimage-stop-4` | `primary` | hue 5deg | `theme1-600` | catalog header without an image: default of `$o-cat2-header-noimage-bg` (`_config.scss`) |
| `--o-state-danger-bg-hover` | `state-danger-bg` | 10% darker | `red-600` | `.label-danger[href]:hover` (mixin `label-variant`) |
| `--o-state-neutral-soft-bg-hover` | `state-neutral-soft-bg` | 5% darker | `blue-100` | `.table-hover` row `tr.*`, `.list-group-item-*`, `a.bg-*` (mixins `table-row-variant`, `list-group-item-variant`, `bg-variant`) |
| `--o-state-success-soft-bg-hover` | `state-success-soft-bg` | 5% darker | `green-100` | `.table-hover` row `tr.*`, `.list-group-item-*`, `a.bg-*` (mixins `table-row-variant`, `list-group-item-variant`, `bg-variant`) |
| `--o-state-warning-soft-bg-hover` | `state-warning-soft-bg` | 5% darker | `yellow-100` | `.table-hover` row `tr.*`, `.list-group-item-*`, `a.bg-*` (mixins `table-row-variant`, `list-group-item-variant`, `bg-variant`) |
| `--o-state-danger-soft-bg-hover` | `state-danger-soft-bg` | 5% darker | `red-100` | `.table-hover` row `tr.*`, `.list-group-item-*`, `a.bg-*` (mixins `table-row-variant`, `list-group-item-variant`, `bg-variant`) |
| `--o-state-neutral-text-hover` | `state-neutral-text` | 10% darker | `blue-600` | `a.text-*` hover, focus border of `.has-*` (mixins `text-emphasis-variant`, `form-control-validation`) |
| `--o-state-success-text-hover` | `state-success-text` | 10% darker | `green-700` | `a.text-*` hover, focus border of `.has-*` (mixins `text-emphasis-variant`, `form-control-validation`) |
| `--o-state-warning-text-hover` | `state-warning-text` | 10% darker | `yellow-700` | `a.text-*` hover, focus border of `.has-*` (mixins `text-emphasis-variant`, `form-control-validation`) |
| `--o-state-danger-text-hover` | `state-danger-text` | 10% darker | `red-600` | `a.text-*` hover, focus border of `.has-*` (mixins `text-emphasis-variant`, `form-control-validation`) |

A lighter shade of a light colour stops at white: `lighten()` does not go above a lightness of 100%.

**Translucent colours:** a translucent colour is no token. The rule mixes the token with `transparent` and keeps the alpha of the Sass call: `rgba($modal-backdrop-bg, 0.5)` is `color-mix(in srgb, var(--o-backdrop) 50%, transparent)`. The browser gives the same colour, and an override of the token changes the translucent colour too. A named `$o-*` variable with a translucent default stays the customisation point: its default is the `color-mix()`, e.g. `$o-login-bg-color: color-mix(in srgb, var(--o-scrim) 95%, transparent)`. A client theme that sets the variable keeps its value.

Three semantic tokens exist only for translucent colours. They are opaque, and the rule sets the alpha of the old value:

| Token | Light | Meaning | Example |
|---|---|---|---|
| `--o-shadow-color` | `#000000` | the colour of all shadows: the Bootstrap shadows, the text shadows and the shadows of panels, dropdown menus, the toolbar, the login box, the cards and the content editor | `rgba(0, 0, 0, .2)` is `color-mix(in srgb, var(--o-shadow-color) 20%, transparent)` |
| `--o-backdrop` | `#000000` | the dark layer behind a modal dialog: `dialog::backdrop`, the callout overlay, the lightbox | `color-mix(in srgb, var(--o-backdrop) 50%, transparent)` |
| `--o-scrim` | `#FFFFFF` | the light veil over content: below a text, a video control or a progress indicator. A dark mode redefines it as a dark colour. | `color-mix(in srgb, var(--o-scrim) 95%, transparent)` |

The shadows with the colour `rgba(16, 24, 40, a)` read `--o-shadow-color` with the same alpha: `$o-dropdown-box-shadow`, `$o-toolbar-box-shadow`, `$o-login-box-shadow`, `$o-cc-box-shadow`, `$o-card-box-shadow`, `$o-card-box-hover-shadow` and `.panel`. The Sass variables stay customisation points. The two shadows of the immunity proof (`.o_immunity_proof_wrapper`, `.o_immunity_proof_status`) read `--o-shadow-color` with their alpha too.

Colours without a role read a token with the alpha of the old `rgba()`:

| Colour | Token | Rules |
|---|---|---|
| dark tints | `--o-backdrop` | skeleton (`_helpers.scss`), print progress bar (`_print.scss`), dark overlay of a quiz box (`_contenteditor_quiz.scss`), AI feedback paragraph (`_ai_feedback.scss`), image comparison handle (`_thirdparty.scss`), stripes of the admin tags (`_various_modules.scss`), dark layer of the video comment panel (`.o_video_comment_container`, `_video.scss`, 50%), the defaults of `$dropdown-border` and `$o-lp-bg` |
| white highlight line at the top of the navigation bar (`box-shadow` inset) | `--o-navbar-highlight` (framework, `var(--o-white)`) | `_navbar.scss` |
| background of the peekview of a styled course element | `--o-course-style-peekview-bg` (component, default `$o-cn-style-peekview-bg`, translucent `rgba(16, 24, 40, 0.02)`) | `_course.scss` |
| stops of the gradients of the not available visual | `--o-primary`, `--o-not-available-dark` (black), `--o-not-available-light` (white) | default of `$o-not-available-bg` |

`$o-not-available-bg` is a background with gradients, not a colour: it stays the customisation point, its stops read the tokens. The three gradients of the default interpolate in sRGB (`linear-gradient(40deg in srgb, ...)`), as the `rgba()` stops of 21.1 did: with `color-mix()` stops the default interpolation of current browsers is Oklab. The syntax needs Chrome and Edge 111, Safari 16.2 or Firefox 127; an older browser shows no gradient. A theme that sets `$o-not-available-bg` keeps its value. `navbar-highlight` is not `scrim`: a highlight stays light in a dark mode, the veil does not. The dark layer of the video comment panel `.o_video_comment_container` reads `backdrop`, not `scrim`: `scrim` would turn the dark layer white under the white close icon.

The module sources and the defaults of `_config.scss` hold 58 references of `--o-shadow-color`, 14 of `--o-backdrop` and 20 of `--o-scrim`.

Rules for a shade token:

- It follows its token. A new value of the Sass variable (`$btn-primary-bg`) or an override of the token in `$o-tokens` gives a new shade colour.
- `$o-tokens` overrides it like an element token, e.g. `"btn-primary-bg-hover": "blue-800"`.
- The background and the border have separate tokens. A theme that overrides `btn-primary-bg` in `$o-tokens` overrides `btn-primary-border` too. Without that, the border keeps the colour of `$btn-primary-border`.
- The compile computes the colour. A stylesheet that redefines a token at run time (dark mode) redefines its shade tokens too.
- Its token is an element token, a semantic token or a state token. A shade of a shade token or of a palette step stops the compile.

**Mixin `button-variant`:** `modules/_button_variant.scss` replaces the Bootstrap mixin `button-variant($color, $background, $border)` with the same rules and selectors. Each argument is a colour or a token:

- A colour gets the state colours of Bootstrap, computed with `darken()` at compile time. A client theme that calls the mixin with colours keeps working.
- A token `var(--o-{name})` gets the shade tokens of the table above. A token without shade tokens stops the compile.
- Two optional arguments give the text of the states: `$color-hover` for focus, hover and active (fill `-bg-hover`), `$color-active` for the pressed state with hover or focus (fill `-bg-active`). Default: `$color`. The light buttons and the table filters pass their text tokens `-fg-hover` and `-fg-active`.

`light/config` forwards the mixin after the Bootstrap mixins and hides the Bootstrap `button-variant`, so `theme.css`, `content.css` and the rules of a theme read this mixin.

```scss
.my_button { @include button-variant(var(--o-btn-primary-fg), var(--o-btn-primary-bg), var(--o-btn-primary-border)); }
```

The Bootstrap classes `.btn-default`, `.btn-primary` and `.btn-danger`, the dirty button, the start and book buttons of the course site and the button rules of the modules read the tokens with this mixin. `.btn-success`, `.btn-info` and `.btn-warning` read the state tokens: `_bootstrap.scss` hands `var(--o-state-{state}-fg)`, `-bg` and `-border` of the states `success`, `neutral` and `warning` to the Bootstrap rules, and the mixin reads their shade tokens. The text is the role `fg` of the state: white on success and on neutral, `#301E06` on warning. No OpenOlat page uses these three classes. `.btn-link` reads the link tokens (see **Links** below), and its disabled text reads `--o-text-disabled`. A new button with its own colours needs the element tokens `{element}-fg`, `{element}-bg`, `{element}-border` and 4 rows in `$o-token-shades`.

The other buttons of OpenOlat read their own element tokens:

| Button | Rule | Tokens |
|---|---|---|
| ghost button | `.btn.o_button_ghost` (`_helpers.scss`) | `btn-ghost-fg` (reference `link`), `btn-ghost-bg`, `btn-ghost-border`; under the pointer `btn-ghost-hover-fg`, `btn-ghost-hover-bg`, `btn-ghost-hover-border`. With `.btn-danger` the text and the hover border read `--o-state-danger-text`. |
| mega button | `.btn.o_button_mega` (`_helpers.scss`) | `btn-mega-bg`, `btn-mega-hover-bg` |
| light primary and light danger button | `.o_button_primary_light`, `.o_button_danger_light` (`_helpers.scss`) | mixin `button-variant` with `btn-primary-light-fg`, `-bg`, `-border` (and `btn-danger-light-*`), their 4 shade tokens and the text tokens of the states `-fg-hover`, `-fg-active`; the hover and focus rule reads `-hover-fg`, `-hover-bg`, `-hover-border` |
| filter button of a table | `.o_table_filter`, `.o_filter_active`, `.o_filter_open` (`_table.scss`) | mixin `button-variant` with `table-filter-fg`, `-bg`, `-border` and `table-filter-active-fg`, `-bg`, `-border`, their shade tokens and the text tokens of the states `-fg-hover`, `-fg-active` |
| toggle switch | `.o_button_toggle` (`_form.scss`) | `toggle-border`, `toggle-bg`, `toggle-handle`, `toggle-text`, `toggle-on-bg`, `toggle-on-border`, `toggle-on-handle`, `toggle-on-text` |
| scope toggle | `.o_scope_toggle` (`_scope.scss`) | `scope-toggle-fg`, `-bg`, `-border`, `-hover-bg`, `-on-fg`, `-on-bg`, `-on-border`, `-on-hover-bg`, `-on-hover-fg` |
| confirm button of the appointments | `.o_appointments ... .o_button_confirm` (`_appointments.scss`) | `appointment-planned` (reference to the fill of the warning state), `appointment-select-icon` |
| rating buttons of selectus | `.o_btn_rating_on`, `.o_btn_rating_abstain` (`_selectus.scss`) | mixin `button-variant` with `selectus-rating-{a,b,c,abstain}-fg` and `-bg` (scale steps: A `green-500`, B `yellow-400` with the text `neutral-950`, hover and pressed fill one step lighter, `yellow-300`, C `red-500`, abstention `neutral-600`) and the border `btn-default-border`; shade tokens `-bg-hover`, `-bg-active`. The bars of the ratings A, B and C in the statistics (`.progress-bar.o_bar_rating_a`, `_b`, `_c`) have the solid fill of the marks `selectus-rating-a-mark`, `-b-mark`, `-c-mark` and the text `selectus-rating-a-mark-fg`, `-b-mark-fg`, `-c-mark-fg` (the `fg` of the state, 4.5:1); bar A is a `progress-bar-success` segment with the class `o_bar_rating_a`. The abstention bar (`.o_bar_rating_abstain`) reads the fill of the abstention button and its hover shade as gradient (mixin `progress-bar-rating-styles($token)`): `neutral-600` to `neutral-750` with the white text `selectus-rating-abstain-fg`. The marks of the ratings (`f_rating_0|1|2|3`, `f_rating_abstention`) read `btn-default-bg` for no rating (a rating button that is not selected), the mark tokens `selectus-rating-c-mark`, `-b-mark`, `-a-mark` (the solid fill of the state danger, warning, success: `red-500`, `yellow-300`, `green-500`) and `selectus-rating-abstain-bg`; the border `btn-default-border` keeps 3:1 on the rows. The letters of the explanation (`o_rating_expl`) read `selectus-rating-a-bg`, `selectus-rating-b-text` and `selectus-rating-c-text` (4.5:1). The letters B and C keep their ratio on a white, a striped and a hovered table row |
| rows of selectus on hold | `tr.fx_r_onhold` (`_selectus.scss`) | text and links `selectus-onhold`, in italic as the second cue (buttons keep the upright font); a row on hold with a decision (`fx_r_a_decision`, `_b_`, `_c_`) keeps the decision fill `selectus-decision-{a,b,c}-bg` and its hover, the text and the links read `selectus-onhold-decision` (`neutral-700`), the links stay underlined. The link rules have the chain of the table link rule, buttons, `o_practice_play`, `o_link_uncolored` and the row details stay excluded |

**State rules of Bootstrap:** the Bootstrap rules of the states read the state tokens: the Bootstrap partials (`bootstrap/stylesheets/bootstrap/`) call the state mixins with the token arguments. `modules/_state_variant.scss` replaces the Bootstrap mixins `label-variant`, `progress-bar-variant`, `alert-variant`, `form-control-validation`, `table-row-variant`, `list-group-item-variant`, `bg-variant` and `text-emphasis-variant` with the same rules and selectors. A token argument reads the shade tokens of the token. A colour argument includes the Bootstrap mixin as it is (`meta.get-mixin()`), so a client theme that calls a mixin with colours compiles as before. The Bootstrap name `info` is the state `neutral`. A rule for `danger` and `error` reads the state `danger`.

| Bootstrap rules | Colours | Under the pointer or with the focus |
|---|---|---|
| `.btn-success`, `.btn-info`, `.btn-warning` | fill `bg`, text `fg`, border `border` | mixin `button-variant`: `state-*-bg-hover`, `-bg-active`, `-border-hover`, `-border-focus` |
| labels `.label-success`, `-info`, `-warning`, `-danger` | fill `bg`, text `fg` | `[href]:hover`: `state-*-bg-hover` |
| labels `.label-default`, `.label-primary` | fill `label-default-bg`, `label-primary-bg`, text `label-default-fg`, `label-primary-fg` (reference `label-fg`) | `[href]:hover`: `label-default-bg-hover`, `label-primary-bg-hover` (10% darker) |
| progress bars `.progress-bar-success`, `-info`, `-warning`, `-danger` | fill `bg`, text `fg` | - |
| alerts `.alert-success`, `-info`, `-warning`, `-danger` | fill `soft-bg`, border `soft-border`, text `soft-fg`; `hr` the border token, `.alert-link` the text token | - |
| panels `.panel-success`, `-info`, `-warning`, `-danger` | heading text `text`, heading fill `soft-bg`, borders `soft-border`; badge in the heading: fill `text`, text `panel-{success,info,warning,danger}-badge-fg` (reference `soft-bg`) | - |
| list groups `.list-group-item-*` | text `text`, fill `soft-bg`; `.active` fill and border `text`, text `--o-white` | `a.`, `button.` hover: `state-*-soft-bg-hover` |
| form validation `.has-success`, `.has-warning`, `.has-error` | text and border `text`, fill of the add-on `soft-bg` | focus border `state-*-text-hover`, glow `color-mix(in srgb, var(--o-state-*-text) 60%, transparent)` |
| contextual table rows `tr.success`, `.info`, `.warning`, `.danger` | fill `soft-bg` | `.table-hover` row: `state-*-soft-bg-hover` |
| table row `tr.active` | fill `table-active-bg` (`$table-bg-active`, follows `bg-selected`) | `.table-hover` row: `table-active-bg-hover` (5% darker) |
| `.text-success`, `-info`, `-warning`, `-danger` | text `text` | `a.text-*:hover`, `:focus`: `state-*-text-hover` |
| `.text-primary` | text `text-emphasis-primary` (`$brand-primary`, follows `primary`) | `a.text-primary:hover`, `:focus`: `text-emphasis-primary-hover` (10% darker) |
| `.bg-success`, `-info`, `-warning`, `-danger`, `mark` | fill `soft-bg` (`mark`: warning, text `mark-fg`) | `a.bg-*:hover`, `:focus`: `state-*-soft-bg-hover` |

The print rules of the progress bars (`_print.scss`) read the role `bg`, the sticky cells of `tr.success` (`_table.scss`) the role `soft-bg`.

**Bootstrap components (OO-10161):** every colour that a Bootstrap rule (`bootstrap/stylesheets/bootstrap/`) writes into `theme.css` and `content.css` reads a token `var(--o-*)` or is a keyword (`transparent`, `inherit`, `currentColor`). Each Bootstrap colour variable that a rule needs is the default of one component token of the framework layer (`$o-token-layer-framework`, section "Bootstrap components"): a client theme keeps setting the Bootstrap variable, or sets the token in `$o-tokens`. The colour maths of Bootstrap (`darken()`) is a shade token; a translucent colour mixes a token with `transparent` (`color-mix(in srgb, var(--o-shadow-color) 12.5%, transparent)` for the shadow of a pressed button, `var(--o-scrim)` for the stripes of a progress bar).

| Bootstrap rules | Tokens (Bootstrap variable) |
|---|---|
| `body`, `a`, `hr`, headings, `small` of a heading, `blockquote` | `text`, `bg`, `link`, `link-hover`, `border-subtle`, `heading` (when `$headings-color` is a colour), `heading-small` (`$headings-small-color`), `blockquote-border`, `blockquote-small` (`$blockquote-small-color`) |
| `mark`, `kbd`, `pre`, `fieldset` (`content.css`) | `mark-fg`, `kbd-fg` (`$kbd-color`), `kbd-bg` (`$kbd-bg`), `code-block-border`, `fieldset-border` |
| `.img-thumbnail`, `.thumbnail` | `thumbnail-bg` (`$thumbnail-bg`), `thumbnail-border` (`$thumbnail-border`), `thumbnail-caption` (`$thumbnail-caption-color`) |
| tables | `table-bg` (`$table-bg`, transparent), `table-border` (`$table-border-color`), `table-striped-bg`, `table-hover-bg`, `table-active-bg` |
| form fields, input groups, legend, help text | `input-fg`, `input-bg`, `input-border` (`$input-border`), `input-disabled-bg` (`$input-bg-disabled`), `input-placeholder`, `input-group-addon-bg`, `input-group-addon-border`, `legend`, `legend-border`, `help-block` (the body text 25% lighter, on the scale: `text-muted` in light) |
| dropdown menus | `bg-raised`, `dropdown-border`, `dropdown-divider`, `dropdown-link`, `-link-hover`, `-link-hover-bg`, `-link-active`, `-link-active-bg`, `dropdown-link-disabled` (`$dropdown-link-disabled-color`), `dropdown-header` (`$dropdown-header-color`) |
| navs, tabs, pills | `nav-link-hover-bg`, `nav-disabled-link`, `nav-disabled-link-hover`, `nav-tabs-border`, `nav-tabs-link-hover-border`, `nav-tabs-active-link`, `nav-tabs-active-link-bg`, `nav-tabs-active-link-border`, `nav-pills-active-link`, `nav-pills-active-link-bg` (the `$nav-*` variables) |
| breadcrumb, pager, pagination | `breadcrumb-bg`, `breadcrumb-separator` (`$breadcrumb-color`), `breadcrumb-active`, `pager-hover-bg`, `pager-disabled`, `pagination-fg`, `-bg`, `-border`, `-hover-bg`, `-hover-border`, `-active-fg`, `-active-bg`, `-active-border`, `-disabled-fg`, `-disabled-bg`, `-disabled-border`; the text of a pagination item under the pointer reads `link-hover` |
| labels, badges | `label-fg` (`$label-color`), `label-link-hover`, `label-default-bg`, `label-primary-bg` and their shades (table above), `badge-active-fg`, `badge-active-bg`, `badge-link-hover`; the fill and the text of `.badge` come from the state wiring (`_states.scss`) |
| jumbotron, progress bar, list group | `jumbotron-bg`, `jumbotron-bg-edge` (shade, 10% darker), `progress-bg`, `progress-bar-fg`, `progress-bar-bg`, `list-group-bg`, `list-group-border`, `list-group-disabled`, `list-group-disabled-bg`, `list-group-active-fg`, `-active-bg`, `-active-border`, `list-group-link`, `list-group-link-hover`, `list-group-hover-bg` |
| panels, wells | `panel-bg`, `panel-default-border`, `panel-default-heading-fg` (`$panel-default-text`), `panel-default-heading-bg`, `panel-default-badge-fg`, `panel-default-badge-bg`, `panel-footer-bg`, `panel-inner-border`, `well-bg`, `well-border` |
| close icon, modal dialog, tooltip, popover | `close-fg` (`$close-color`), `close-shadow`, `modal-content-bg`, `modal-content-border`, `modal-header-border`, `modal-footer-border`, `backdrop`, `tooltip-fg`, `tooltip-bg`, `tooltip-arrow`, `popover-bg`, `popover-border`, `popover-arrow`, `popover-arrow-outer`, `popover-title-bg`, `popover-title-bg-edge` |
| print (`_print.scss`) | `print-text`, `print-border`, `print-table-bg`, `print-table-border` (reference `table-border`) |

The defaults read the scales (26.4, rule 9). A pure Bootstrap grey reads the nearest step of the neutral scale: `$table-border-color` and `$thumbnail-border` (`#ddd`) neutral 200, `$breadcrumb-bg`, `$progress-bg`, `$list-group-hover-bg` and `$well-bg` (`#f5f5f5`) neutral 50, `$kbd-bg` (`#333`) neutral 800, `$list-group-link-color` (`#555`) neutral 600, `$breadcrumb-color` (`#ccc`) neutral 300, `$well-border` neutral 150, `fieldset-border` neutral 400, `print-border` neutral 450 (`_config_bootstrap.scss`). A colour that belongs to a component reads the colour of its role: the panel footer has the fill of the panel heading (`$panel-footer-bg: $panel-default-heading-bg`, neutral 25); the inner border of a panel, the border of a list group item and the border of the active tab have the colour of the panel border (`$panel-inner-border`, `$list-group-border`, `$nav-tabs-active-link-hover-border-color`: `$panel-default-border`, neutral 150). The menu tree reads `$list-group-border` (`$o-tree-border-color`). A shade of a Bootstrap rule reads the nearest scale step of the darker colour (26.5, shade tokens).

The colour declarations of the Bootstrap classes that OpenOLAT does not use are removed: `.navbar-default`, `.navbar-inverse` (the off-canvas menu keeps `$navbar-inverse-bg` and its link colours), the shadows of `.navbar-collapse` and `.navbar-form`, the colours of the justified tabs, `.nav-divider`, `.bg-primary`, `.page-header`, `.panel-primary`, `.list-group-item-text` and `.list-group-item-heading`. A declaration that a later rule of the same selector always overrides is removed too: the IE8 fallback borders of the dropdown menu, the modal dialog and the popover and its arrows, the `-webkit-` and `-o-` gradients of the striped progress bars, the shadow of `.dropdown-menu` (`_dropdown.scss`) and `.panel` (`_panel.scss`), the colours of `code` and `pre` (`_helpers.scss`), the colour of `caption` (`_content_embedded.scss`), the fill and the text of `.badge` (`_states.scss`), the background `#ff0` of `mark` and the fallback border of `.well blockquote`. The 79 Bootstrap colour variables that no rule and no token reads any more are removed from `bootstrap/_variables.scss` (37).

**Message boxes and evaluation form:** element tokens follow the state tokens. A client theme that sets the Sass variable gets its colour for the border, the icon and the text.

| Element | Tokens | Default |
|---|---|---|
| message boxes `.o_info`, `.o_note`, `.o_success`, `.o_warning`, `.o_error` and their `_with_icon` variants (`_dialog.scss`); the state boxes and icons of 8 more modules (`_qti21.scss`, `_practice.scss`, `_contenteditor.scss`, `_contenteditor_quiz.scss`, `_curriculum.scss`, `_dmz.scss`, `_toolbar.scss`, `_videotask.scss`) | `box-{info,note,success,warning,error}-border` (border), `box-*-icon` (icon of `_with_icon`, page editor note), `box-*-text` (coloured text, the icons of QTI, practice and the page editor) | `$o-box-*-color`: with the light `$o-color-*` the `soft-border` of the state (step 100; note: `inactive`); the icon the `soft-fg` (step 700), the text the `text` of the state while `$o-box-*-color` has its default. Info box and info message at the top of the page (`.o_alert_info`): the border is the `bg` of the state `neutral` (blue 500), the icon and the text the `text` of the state |
| fill of the message boxes | `box-{info,note,success,warning,error}-bg` (`$o-box-*-bg`) | with the light `$o-color-*-text-bg` the `soft-bg` of the state, for info neutral 25 (near white) |
| tip and important boxes | `box-tip-bg`, `box-tip-border`, `box-tip-icon`, `box-important-bg`, `box-important-border`, `box-important-icon` | tip: fill cyan 50, soft border cyan 100, icon cyan 700; important: the soft swatch of violet, fill violet 50, border violet 100, icon violet 800 (while the theme keeps the light `$o-color-tip`, `$o-color-important` and `$o-color-*-text-bg`) |
| evaluation form and quality: charts, heat map, box plot lines | `evaluation-{insufficient,neutral,sufficient}` | `$o-evaluation-*-color`, default the `bg` of the states danger, warning and success |
| rubric icons, radio card text, slider labels, trend text | `evaluation-*-text` | the `text` of the state while `$o-evaluation-*-color` has its default |
| box of the box plot | `evaluation-*-fill` | `$o-evaluation-*-fill`, default the light variant of the hue of the state (step 200, yellow step 100) |
| portlet in the edit mode of the portal (`_portal.scss`) | `portlet-edit-bg`, `portlet-edit-border` | `soft-bg` and `soft-border` of the warning state |
| bad response warning of a test question (`_qti21.scss`) | `qti-bad-response-warning` | `text` of the warning state |

**Rating stars:** the filled and the empty star of `.o_rating .o_rating_items .o_icon` read the component token `rating-star` (`_rating_and_comments.scss`). The default is the fixed palette step `yellow-400` (`#DFB300` in light). The star is a fixed colour without a meaning, not a status: a client theme changes it with `$o-tokens: ("rating-star": "orange-400")`. The bright star has 1.98:1 on white: a text stroke of 1px in the shade token `rating-star-edge` (20% darker, `yellow-600` `#7D4F00`, 7.02:1) gives the shape of the filled star (`o_icon_rating_on`) 3:1 on the page (`-webkit-text-stroke` on the Font Awesome glyph). The empty star (`o_icon_rating_off`, the outline glyph) has no stroke, its glyph has the colour `rating-star-edge`; under the pointer of an editable rating it shows the filled star with the edge. The personal rating (`primary-text`, also under the pointer), the yes and no icons and the stars under the pointer of an evaluation form (`primary-text`) have no stroke.

**Text and icons on a fill:** the selected tag reads `tag-selected-fg` (reference `btn-dirty-fg`, the text of the dirty button on the same fill). The error box of a test question reads `qti-error-fg` (reference `state-danger-fg`) on `qti-error-bg`. The text of a selected competence reads `competence-selected`: the text of the selected tag, adjusted by the compile to 4.5:1 on the pressed competence fill when it is too light (a theme with white text on its dirty fill). The chat icon in the navigation bar (`im-newmessage`, `im-newmessage-hover`) and the close icon of a tab (`navbar-tab-close`, `navbar-tab-close-hover`) stand on `--o-navbar-bg`. The Sass defaults of their hover colours call `o-contrast-hover($hover, $base, $background)` (`_functions.scss`). The function returns the hover colour when it has 3:1 on the background or more contrast than the base colour, else the base colour. The compile adjusts the close icon and its hover to 3:1 on the navigation bar with `o-a11y-color(..., $o-navbar-bg, 3)`. `light` and `openolat` do not change (4.89:1 and 6.79:1 on white). The close icon of a tab in the "More" dropdown stands on the raised surface of the dropdown, not on the navigation bar. It reads `dropdown-tab-close` and `dropdown-tab-close-hover`: the Sass colours without the adjustment. The contrast pairs below check the four navigation bar icons on `navbar-bg` and the two dropdown icons on `bg-raised` (3:1).

The off text of the toggle switch reads `toggle-text`: the muted text, adjusted to 4.5:1 on the track (`neutral-600`, `#4E596D` in light). The fill of the selected scope toggle under the pointer (`$o-scope-toggle-on-bg-hover-color`) is lighter by the largest amount from 3% up to 10% at which the white text keeps 4.5:1 (`o-contrast-shade-amount(..., "lighten")`, `#3374CE` in light). When no amount from 3% passes, the fill is 10% lighter and its text `scope-toggle-on-hover-fg` is adjusted for it (in 23 client themes the white text turns dark, e.g. `#333333` on `#00AACA`). A hover fill that the theme sets keeps the white text.

**Links:** the links have four colour families:

| Family | Tokens | Read by |
|---|---|---|
| link | `--o-link`, `--o-link-hover` (`$link-color`, `$link-hover-color`) | the Bootstrap rules `a`, `a:hover`, `a:focus`, `.btn-link` and its hover, the pagination hover, the border of `.nav .open > a` and `a.thumbnail`; the element tokens with the reference `link`, e.g. `toolbar-dropdown-active`, `im-buddies-link`, `segments-tab-link`, `selectus-review-comment-link` |
| subtle link | `--o-link-subtle` (`$link-color`, adjusted to 4.5:1 on `$panel-default-heading-bg`) | the element tokens with the reference `link-subtle`: `toolbar-breadcrumb-link`, `course-style-link`, `forum-message-header-author` (and `forum-message-footer-attachment` through it); `table-link` follows it while it has 4.5:1 on the darkest table row fill, `table-striped-link` references `table-link` |
| content link | `--o-content-link` (`$o-content-link-color`) | links in the content (`content.css`, `.o_user_content_block`) |
| navigation link | `--o-nav-link`, `--o-nav-link-hover` (`$navbar-default-link-color`, `$navbar-default-link-hover-color`) | the menu tree links (`tree-link`, `tree-link-hover`; the QTI menu through them) and the toolbar links (`toolbar-link`, `toolbar-nav-link`) |

The Bootstrap rules read `var(--o-link)` and `var(--o-link-hover)`. An override of `link` with `$o-tokens` reaches the standard link rules.

The menu tree, the toolbar, the navigation bar, the footer and the login help keep their own tokens, because client themes set their Sass variables. `tree-link`, `tree-link-hover`, `toolbar-link` and `toolbar-link-hover` follow `nav-link` and `nav-link-hover` when their Sass variable has the same colour. The Sass variables `$o-table-link-color`, `$o-toolbar-breadcrumb-link-color`, `$o-forum-message-header-author-color` and `$o-forum-message-footer-attachment-color` are removed: set `link-subtle` or the element token with `$o-tokens`. The filter tab row above a table (`.o_segments_tab`) reads `segments-tab-link`: the text of the tabs, the line of the selected tab and the line under the row. The linked segments (`.o_segments_linked`) read `link`.

The hover colours of the content links and of the footer links have own element tokens: `content-link-hover` (`$o-content-link-hover-color`, follows `link-hover`) and `footer-link-hover` (`$o-footer-default-link-hover-color`). The border of the navigation bar and of the navbar search reads `navbar-border` (`$o-navbar-border-color`). A theme without a border sets the Sass variable to `transparent`.

Three elements that client themes coloured with own rules have element tokens with a reference default (the light look does not change):

- the navigation bar of the login page from 768px: fill `login-navbar-bg` (follows `navbar-bg`), link text `login-navbar-link` (follows `navbar-link`, pair 4.5:1 on `login-navbar-bg`), bottom border `login-navbar-border` (follows `navbar-border`, width `$o-login-navbar-border-width`, default 1px). The rules use `:where(#o_body.o_dmz)`: the links under the pointer, the active link, the tool links and the off-canvas menu keep their colours;
- the bar under the active site or tab, under the item of the pointer and next to the active item of the "More" dropdown: `navbar-tab-indicator` (follows `primary`, pairs 3:1 on `navbar-bg` and `bg-raised`), width `$o-navbar-tab-indicator-width` (default 0: no bar). The bar is an inset `box-shadow` of the link: the height of the navigation bar does not change;
- the top border of the footer (`#o_footer_wrapper`): `footer-border` (follows `border-subtle`), width `$o-footer-border-width` (default 0: no border).

The drop shadow below the navigation bar has no token: its geometry differs per theme, and the shadows read `shadow-color` (see **Translucent colours** above). A theme writes its own rule, e.g. `#o_navbar_wrapper { box-shadow: 0 1px 5px color-mix(in srgb, var(--o-shadow-color) 10%, transparent); }`.

`$o-button-primary-light-color` and `$o-button-danger-light-color` (default from `o-a11y-color()`) feed the tokens `btn-primary-light-fg` and `btn-danger-light-fg` of the light buttons. Three modules still read a Sass variable with a default from `o-a11y-color()`: `_topicbroker.scss` (`$o-button-primary-light-color`), `_course.scss` (`$o-edu-type-standard-course-color`) and `_dialog_coursenode.scss` (`$o-dialog-cn-label-new-color`).

**Contrast pairs:** `$o-token-contrast-pairs` in `modules/_tokens.scss` holds 525 pairs of semantic, element and shade tokens. A loop over `$o-states` adds 5 pairs per state (40 pairs): `fg` on `bg`, `soft-fg` on `soft-bg`, `text` on white and on `soft-bg` (4.5:1), `border` on white (3:1). The compile knows 565 pairs. The 525 pairs of the list (3:1 for the focus rings, the handles of the toggle switch and the icons on the navigation bar and in its "More" dropdown):

| Foreground | Background | Ratio |
|---|---|---|
| `text` | `bg`, `bg-hover`, `bg-hover-subtle`, `bg-selected`, `bg-raised` | 4.5:1 |
| `text-muted` | `bg` | 4.5:1 |
| `heading` | `bg` | 4.5:1 |
| `link` | `bg` | 4.5:1 |
| `link-hover` | `bg` | 4.5:1 |
| `primary-text` | `bg` | 4.5:1 |
| `primary-fg` | `primary` | 4.5:1 |
| `focus` | `bg` | 3:1 |
| `btn-primary-fg` | `btn-primary-bg`, `btn-primary-bg-hover`, `btn-primary-bg-active` | 4.5:1 |
| `navbar-login-fg` | `navbar-login-bg`, `navbar-login-bg-hover`, `navbar-login-bg-active` | 4.5:1 |
| `btn-default-fg` | `btn-default-bg`, `btn-default-bg-hover`, `btn-default-bg-active` | 4.5:1 |
| `btn-dirty-fg` | `btn-dirty-bg`, `btn-dirty-bg-hover`, `btn-dirty-bg-active` | 4.5:1 |
| `btn-danger-fg` | `btn-danger-bg`, `btn-danger-bg-hover`, `btn-danger-bg-active` | 4.5:1 |
| `btn-ghost-fg` | `bg` | 4.5:1 |
| `btn-ghost-hover-fg` | `bg` | 4.5:1 |
| `btn-primary-light-fg` | `btn-primary-light-bg` | 4.5:1 |
| `btn-primary-light-fg-hover`, `btn-primary-light-fg-active` | `btn-primary-light-bg-hover`, `btn-primary-light-bg-active` (the text of the state on its fill) | 4.5:1 |
| `btn-primary-light-hover-fg` | `btn-primary-light-hover-bg` | 4.5:1 |
| `btn-danger-light-fg` | `btn-danger-light-bg` | 4.5:1 |
| `btn-danger-light-fg-hover`, `btn-danger-light-fg-active` | `btn-danger-light-bg-hover`, `btn-danger-light-bg-active` | 4.5:1 |
| `btn-danger-light-hover-fg` | `btn-danger-light-hover-bg` | 4.5:1 |
| `table-filter-fg` | `table-filter-bg` | 4.5:1 |
| `table-filter-fg-hover`, `table-filter-fg-active` | `table-filter-bg-hover`, `table-filter-bg-active` | 4.5:1 |
| `table-filter-active-fg` | `table-filter-active-bg` | 4.5:1 |
| `table-filter-active-fg-hover`, `table-filter-active-fg-active` | `table-filter-active-bg-hover`, `table-filter-active-bg-active` | 4.5:1 |
| `toggle-text` | `toggle-bg` | 4.5:1 |
| `toggle-on-text` | `toggle-on-bg` | 4.5:1 |
| `radio-card-checked-label` | `radio-card-checked-bg` | 4.5:1 |
| `toggle-handle` | `toggle-bg` | 3:1 |
| `toggle-on-handle` | `toggle-on-bg` | 3:1 |
| `scope-toggle-fg` | `scope-toggle-bg`, `scope-toggle-hover-bg` | 4.5:1 |
| `scope-toggle-on-fg` | `scope-toggle-on-bg` | 4.5:1 |
| `scope-toggle-on-hover-fg` | `scope-toggle-on-hover-bg` | 4.5:1 |
| `tag-selected-fg` | `tag-selected-bg`, `tag-selected-bg-hover`, `tag-selected-bg-active` | 4.5:1 |
| `competence-selected` | `competence-bg`, `competence-bg-hover`, `competence-bg-active` | 4.5:1 |
| `navbar-tab-close` | `navbar-bg` | 3:1 |
| `navbar-tab-close-hover` | `navbar-bg` | 3:1 |
| `navbar-focus` | `navbar-bg` | 3:1 |
| `navbar-tab-indicator` | `navbar-bg`, `bg-raised` | 3:1 |
| `footer-focus` | `footer-inner-bg` | 3:1 |
| `dropdown-tab-close` | `bg-raised` | 3:1 |
| `dropdown-tab-close-hover` | `bg-raised` | 3:1 |
| `im-newmessage` | `navbar-bg` | 3:1 |
| `im-newmessage-hover` | `navbar-bg` | 3:1 |
| `labeled-fg` | `labeled-bg`, `labeled-bg-hover` | 4.5:1 |
| `labeled-light-fg` | `labeled-light-bg`, `labeled-light-bg-hover` | 4.5:1 |
| `chelp-tooltip` | `bg` | 4.5:1 |
| `qti-error-fg` | `qti-error-bg` | 4.5:1 |
| `appointment-select-icon` | `appointment-planned` | 4.5:1 |
| `selectus-rating-a-fg` | `selectus-rating-a-bg`, `selectus-rating-a-bg-hover`, `selectus-rating-a-bg-active` | 4.5:1 |
| `selectus-rating-b-fg` | `selectus-rating-b-bg`, `selectus-rating-b-bg-hover`, `selectus-rating-b-bg-active` | 4.5:1 |
| `selectus-rating-c-fg` | `selectus-rating-c-bg`, `selectus-rating-c-bg-hover`, `selectus-rating-c-bg-active` | 4.5:1 |
| `selectus-rating-abstain-fg` | `selectus-rating-abstain-bg`, `selectus-rating-abstain-bg-hover`, `selectus-rating-abstain-bg-active` | 4.5:1 |
| `selectus-rating-a-mark-fg` | `selectus-rating-a-mark` | 4.5:1 |
| `selectus-rating-b-mark-fg` | `selectus-rating-b-mark` | 4.5:1 |
| `selectus-rating-c-mark-fg` | `selectus-rating-c-mark` | 4.5:1 |
| `selectus-rating-a-text`, `selectus-rating-b-text`, `selectus-rating-c-text` | `bg`, `table-striped-bg`, `table-hover-bg` | 4.5:1 |
| `btn-default-border` (border of the selectus rating marks), `selectus-rating-abstain-bg` | `bg`, `table-striped-bg`, `table-hover-bg` | 3:1 |
| `btn-default-border` (border of the selectus rating marks), `selectus-rating-abstain-bg` | `selectus-decision-a-bg`, `-b-bg`, `-c-bg`, `-a-hover-bg`, `-b-hover-bg`, `-c-hover-bg` | 3:1 |
| `state-neutral-fg` | `state-neutral-bg-hover`, `state-neutral-bg-active` | 4.5:1 |
| `state-success-fg` | `state-success-bg-hover`, `state-success-bg-active` | 4.5:1 |
| `state-warning-fg` | `state-warning-bg-hover`, `state-warning-bg-active` | 4.5:1 |
| `state-danger-fg` | `state-danger-bg-hover` | 4.5:1 |
| `box-info-text` | white | 4.5:1 |
| `box-success-text` | white | 4.5:1 |
| `box-warning-text` | white | 4.5:1 |
| `box-error-text` | white | 4.5:1 |
| `text` | `box-info-bg`, `box-note-bg`, `box-success-bg`, `box-warning-bg`, `box-error-bg`, `box-tip-bg`, `box-important-bg` | 4.5:1 |
| `box-heading` (the headings h2 to h5 in a message box) | `box-info-bg`, `box-note-bg`, `box-success-bg`, `box-warning-bg`, `box-error-bg`, `box-tip-bg`, `box-important-bg` | 4.5:1 |
| `box-info-text`, `box-success-text`, `box-warning-text`, `box-error-text` | the fill of the box (`box-*-bg`) | 4.5:1 |
| `box-info-icon`, `box-note-icon`, `box-success-icon`, `box-warning-icon`, `box-error-icon` | the fill of the box (`box-*-bg`) | 3:1 |
| `box-info-border` (border of the info box) | `box-info-bg` | 3:1 |
| `box-tip-icon`, `box-important-icon` (icon of the tip and the important box) | `box-tip-bg`, `box-important-bg` | 3:1 |
| `form-error-border` | `box-error-bg`, `bg` | 3:1 |
| `state-warning-text` | `bg` (the warning icons `.o_icon_warn`, `.o_icon_important`) | 3:1 |
| `state-danger-text` | `box-error-bg`, `registration-otp-error-bg-focus` (border of the one-time code cells with an error) | 3:1 |
| `evaluation-insufficient-text` | white | 4.5:1 |
| `evaluation-neutral-text` | white | 4.5:1 |
| `evaluation-sufficient-text` | white | 4.5:1 |
| `qti-bad-response-warning` | white | 4.5:1 |
| `tag-selection-remove-selected-fg` | `tag-selection-remove-selected-bg` | 4.5:1 |
| `navbar-text` | `navbar-bg` | 4.5:1 |
| `navbar-link` | `navbar-bg` | 4.5:1 |
| `login-navbar-link` | `login-navbar-bg` | 4.5:1 |
| `navbar-tools` | `navbar-bg` | 4.5:1 |
| `footer-text` | `footer-inner-bg` | 4.5:1 |
| `footer-link` | `footer-inner-bg` | 4.5:1 |
| `footer-link-hover` | `footer-inner-bg` | 4.5:1 |
| `dialog-header` | `bg` | 4.5:1 |
| `content-header` | `bg` | 4.5:1 |
| `content-link` | `bg` | 4.5:1 |
| `content-link-hover` | `bg` | 4.5:1 |
| `link-subtle` | `bg-subtle` | 4.5:1 |
| `nav-link` | `bg` | 4.5:1 |
| `nav-link-hover` | `bg` | 4.5:1 |
| `segments-tab-link` | `bg` | 4.5:1 |
| `selectus-review-comment-link` | `bg` | 4.5:1 |
| `toolbar-breadcrumb-link` | `toolbar-breadcrumb-bg` | 4.5:1 |
| `coursesite-start-fg` | `coursesite-start-bg`, `coursesite-start-bg-hover`, `coursesite-start-bg-active` | 4.5:1 |
| `coursesite-book-fg` | `coursesite-book-bg`, `coursesite-book-bg-hover`, `coursesite-book-bg-active` | 4.5:1 |
| `coursesite-start-xs-fg` | `coursesite-start-xs-bg` | 4.5:1 |
| `coursesite-title` | `bg` | 4.5:1 |
| `autocomplete-suggestion-fg` | `autocomplete-suggestion-bg` | 4.5:1 |
| `chelp-fg` | `chelp-bg`, `chelp-bg-hover` | 4.5:1 |
| `coursesite-title-hover` | `bg` | 4.5:1 |
| `datecomp-day-fg` | `datecomp-day-bg` | 4.5:1 |
| `swiper-button-fg` | `swiper-button-bg` | 4.5:1 |
| `tag-selection-fg` | `tag-selection-bg`, `tag-selection-bg-hover`, `tag-selection-bg-active` | 4.5:1 |
| `tag-selection-selected-fg` | `tag-selection-selected-bg`, `tag-selection-selected-bg-hover`, `tag-selection-selected-bg-active` | 4.5:1 |
| `wizard-step-main-active-fg` | `wizard-step-main-active-bg` | 4.5:1 |
| `reminder-marker-fg` | `reminder-marker-bg` | 4.5:1 |
| `topicbroker-title-abbr-fg` | `topicbroker-title-abbr-bg` | 4.5:1 |
| `forum-message-header-author` | `forum-message-header-bg` | 4.5:1 |
| `forum-message-header-modified` | `forum-message-header-bg` | 4.5:1 |
| `forum-message-footer-attachment` | `forum-message-footer-bg` | 4.5:1 |
| `otp-caret` | `otp-cell-bg`, `otp-cell-active-bg` | 4.5:1 |
| `offcanvas-link-hover` | `$o-offcanvas-bg` (the Sass colour of the menu) | 4.5:1 |
| `qti-text-gap-border` | `bg` | 3:1 |
| `selectus-status-preparation`, `-published`, `-published-screening`, `-closed-screening`, `-closed`, `-reporting`, `-deactivated` | `bg` | 3:1 |
| `selectus-status-published-screening`, `selectus-status-closed-screening` | `selectus-status-screening` (back circle) | 3:1 |
| `recorder-record`, `recorder-record-hover`, `recorder-symbol`, `recorder-symbol-hover`, `recorder-symbol-active` | `bg` | 3:1 |
| `message-line-warning-fg` | `message-line-warning-bg` | 4.5:1 |
| `message-line-error-fg` | `message-line-error-bg` | 4.5:1 |
| `dialog-header` | `dialog-header-bg` | 4.5:1 |
| `login-lead`, `login-lead-header` | `bg` | 4.5:1 |
| `login-help-link` | `login-help-bg` | 4.5:1 |
| `widget-figure-desc` | `bg` | 4.5:1 |
| `radar-chart-level`, `radar-chart-axis-label`, `radar-chart-legend`, `radar-chart-tooltip` | `bg` | 4.5:1 |
| `navbar-logout` | `bg-raised` | 4.5:1 |
| `offcanvas-link` | `$o-offcanvas-bg`, `offcanvas-dropdown-bg` | 4.5:1 |
| `offcanvas-link-active` | `offcanvas-link-active-bg` | 4.5:1 |
| `tree-insertion-source-fg` | `tree-insertion-source-bg` | 4.5:1 |
| `panel-placeholder-fg` | `panel-placeholder-bg` | 4.5:1 |
| `icon-changes`, `icon-mandatory`, `certification-certified`, `certification-certifying`, `portfolio-assignment`, `im-status-available`, `im-status-dnd`, `im-status-unavailable`, `qti-status-ended`, `qti-status-invalid`, `lecture-rollcall-pending` | `bg` | 3:1 |
| `box-note-text` | `box-note-bg` | 4.5:1 |
| `qti-box-text` | `qti-order-sources-bg`, `qti-order-target-bg` | 4.5:1 |
| `coursesite-meta-author`, `video-correct-segments`, `video-notcorrect-segments` | `bg` | 4.5:1 |
| `practice-progress-l2-bg` | `bg` | 3:1 |
| `datecomp-month-fg` | `datecomp-month-bg` | 4.5:1 |
| `day-nav-day-selected-fg` | `day-nav-day-selected-bg` | 4.5:1 |
| `empty-indicator`, `colored-icon-blue`, `-green`, `-orange`, `coursesite-progress-icon`, `user-status-inactive-border`, `user-status-deleted-border` | `bg` | 3:1 |
| `radial-progress-number`, `radial-progress-percentage-{success,neutral,info,danger,warning}` | `radial-progress-inset-bg` | 4.5:1 |
| `radial-progress-number` | `radial-progress-passed-glyph`, `radial-progress-failed-glyph` | 4.5:1 |
| `figure-card-icon-{blue,green,yellow,orange,red,grey}` | `figure-card-icon-{hue}-bg` | 3:1 |
| `im-summary-fg` | `im-summary-bg` | 4.5:1 |
| `im-groupchat-vip`, `im-groupchat-anonymous` | `im-chat-message-bg` | 4.5:1 |
| `edu-type-*-course` (8), `entry-benefit`, `proj-timeline-overdue`, `proj-timeline-today`, `authentication-level{1,2,3}` | `bg` | 4.5:1 |
| `lp-pagination-done-fg` | `lp-pagination-done-bg` | 4.5:1 |
| `curriculum-avatar-fg` | `curriculum-avatar-bg` | 4.5:1 |
| `highscore-rank-first`, `highscore-rank-second`, `highscore-rank-third` | `highscore-podium-<place>-bg` and its stops `-stop-1`, `-stop-2`, `-stop-4` | 3:1 (large number) |
| `user-initials-fg` | `user-initials-base-bg` | 4.5:1 |
| `content-fieldset-legend`, `lecture-excluded`, `creditpoint-withdraw`, `creditpoint-deposit`, `course-quota-intern-quota`, `course-quota-intern`, `course-quota-extern`, `todo-overdue`, `quality-unrated`, `forum-quote`, `citation-quote`, `qti-bad-response` | `bg` | 4.5:1 |
| `dropdown-link-active` | `dropdown-link-active-bg` | 4.5:1 |
| `autocomplete-fg` | `autocomplete-bg` | 4.5:1 |
| `color-picker-selected-fg` | `primary` | 4.5:1 |
| `tag-fg` | `tag-bg`, `tag-bg-hover`, `tag-bg-active` | 4.5:1 |
| `competence-fg` | `competence-bg`, `competence-bg-hover` | 4.5:1 |
| `media-version-label-fg` | `media-version-label-bg` | 4.5:1 |
| `qti-text-entry-fg` | `qti-text-entry-bg` | 4.5:1 |
| `qti-text-entry-filled-fg` | `qti-text-entry-filled-bg` | 4.5:1 |
| `highscore-position-title` | `bg` | 3:1 (large text) |
| `qti-status-not-presented`, `qti-status-not-answered` | `bg` | 3:1 |
| `qpool-arrow-draft-border` | `qpool-arrow-bg` | 3:1 |
| `speedometer-default-text`, `speedometer-success-text`, `speedometer-warning-text`, `speedometer-danger-text` | `bg` | 3:1 (value, 48px) |
| `video-recording-info-fg` | `video-recording-info-bg` | 4.5:1 |
| `tree-focus` | `tree-link-hover-bg`, `tree-link-active-hover-bg` | 3:1 |
| `content-text`, `content-h1` to `content-h5`, `content-dimmed`, `course-state-passed`, `-failed`, `-unknown`, `curriculum-element-inactive`, `editor-inspector-title`, `export-area-meta`, `folder-muted`, `forum-quote-author`, `im-buddies-link`, `-hover`, `im-groupchat-user`, `qti-help`, `room-status-inactive`, `step-status-expired`, `-extended`, `-late`, `topicbroker-fillin`, `empty-msg`, `indicator-label`, `legend`, `table-header`, `table-link`, `widget-subtitle`, `widget-text-additional`, `wizard-step-sub-active` | `bg` | 4.5:1 |
| `folder-card-thumbnail-folder-icon`, `folder-row-thumbnail-folder-icon`, `practice-level-disc`, `qti-status-correct`, `-incorrect`, `-review`, `step-active`, `step-done`, `step-expired`, `step-notavailable`, `topicbroker-enrolled`, `topicbroker-waiting`, `bookmark` | `bg` (icons) | 3:1 |
| `badge-status-danger`, `-info`, `-success`, `-warning`, `toolbar-link`, `toolbar-link-active`, `toolbar-link-hover`, `toolbar-dropdown-active` | `toolbar-bg` | 4.5:1 |
| `toolbar-close` | `toolbar-bg`, `toolbar-breadcrumb-bg` | 3:1 |
| `toolbar-nav-link`, `toolbar-nav-link-hover` | `toolbar-nav-bg` | 4.5:1 |
| `tree-link-hover`, `tree-link-active-parent-hover` | `tree-link-hover-bg` | 4.5:1 |
| `tree-link-active-hover` | `tree-link-active-hover-bg` | 4.5:1 |
| `qti-menu-link`, `qti-menu-link-hover`, `qti-menu-link-active` | `qti-menu-bg` | 4.5:1 |
| `qti-menu-link-active-hover` | `qti-menu-link-active-hover-bg` | 4.5:1 |
| `navbar-brand`, `navbar-brand-hover`, `navbar-link-hover` | `navbar-bg` | 4.5:1 |
| `navbar-toggle-icon` | `navbar-bg` | 3:1 |
| `navbar-link-active` | `navbar-link-active-bg` | 4.5:1 |
| `offcanvas-logout`, `offcanvas-logout-hover` | `offcanvas-bg` | 4.5:1 |
| `im-chat-from`, `im-chat-date` | `im-chat-message-bg`, `im-chat-message-status-bg`, `im-chat-message-error-bg`, `im-chat-message-me-bg` | 4.5:1 |
| `badge-row-expanded-link` | `table-details-bg` | 4.5:1 |
| `badge-row-expanded-link-hover` | `table-details-bg-hover` | 4.5:1 |
| `table-striped-link` | `table-striped-bg`, `table-hover-bg`, `table-row-selected-bg` | 4.5:1 |
| `table-link` | `table-hover-bg`, `table-row-selected-bg`, `table-details-bg`, `table-details-bg-hover` | 4.5:1 |
| `text` | `table-hover-bg`, `table-row-selected-bg`, `table-details-bg`, `table-details-bg-hover` | 4.5:1 |
| `text` | `table-striped-bg` (the rows of the video timeline), `portfolio-publication-nested-bg` | 4.5:1 |
| `btn-default-fg` | `video-category-edit-bg` | 4.5:1 |
| `card-title`, `card-hover` | `card-bg` | 4.5:1 |
| `code-block-fg` | `code-block-bg` | 4.5:1 |
| `course-style-link` | `course-style-bg` | 4.5:1 |
| `coursesite-meta-lifecycle` | `coursesite-row-bg` | 4.5:1 |
| `datepicker-today`, `dropdown-link` | `bg-raised` | 4.5:1 |
| `dropdown-link-hover` | `dropdown-link-hover-bg` | 4.5:1 |
| `dialog-cn-label-new` | `state-warning-soft-bg` | 4.5:1 |
| `figure-card-figure` | `figure-card-bg` | 4.5:1 |
| `input-fg` | `input-bg` | 4.5:1 |
| `lp-pagination-in-progress-icon`, `-hover` | `lp-pagination-in-progress-icon-bg` | 3:1 |
| `panel-placeholder-border-active` | `panel-placeholder-bg-active` | 3:1 |
| `progress-bar-fg` | `progress-bar-bg` | 4.5:1 |
| `qpool-arrow-selected-fg` | `qpool-arrow-selected-bg` | 4.5:1 |
| `qti-attempts` | `bg-subtle` | 4.5:1 |
| `qti-gaptext-alternative-fg` | `qti-gaptext-alternative-bg` | 4.5:1 |
| `qti-hottext`, `qti-hottext-checked` | `qti-hottext-bg`, `qti-hottext-checked-bg` | 4.5:1 |
| `radial-progress-addon` | `radial-progress-inset-bg` | 4.5:1 |
| `radio-card-label-hover` | `radio-card-hover-bg` | 4.5:1 |
| `selectus-review-comment-date` | `selectus-review-comments-bg` | 4.5:1 |
| `swiper-button-hover` | `swiper-button-bg` | 3:1 |
| `alert-close`, `alert-close-hover` | `box-info-bg` | 3:1 |
| `text` (the underlined links on a decision row of selectus) | `selectus-decision-{a,b,c}-bg`, `selectus-decision-{a,b,c}-hover-bg` | 4.5:1 |
| `highscore-histogram-text` | `bg` | 4.5:1 |
| `selectus-onhold`, `selectus-mail-disabled` | `bg`, `table-striped-bg`, `table-hover-bg` | 4.5:1 |
| `selectus-onhold-decision` (the text and the links of a selectus row on hold with a decision) | `selectus-decision-{a,b,c}-bg`, `selectus-decision-{a,b,c}-hover-bg` | 4.5:1 |
| `input-placeholder` | `input-bg`, `input-disabled-bg` | 4.5:1 |
| `label-default-fg` | `label-default-bg`, `label-default-bg-hover` | 4.5:1 |
| `label-primary-fg` | `label-primary-bg`, `label-primary-bg-hover` | 4.5:1 |
| `text-emphasis-primary` | `bg` | 4.5:1 |
| `pagination-fg` | `pagination-bg` | 4.5:1 |
| `pagination-active-fg` | `pagination-active-bg` | 4.5:1 |
| `list-group-link` | `list-group-bg` | 4.5:1 |
| `list-group-link-hover` | `list-group-hover-bg` | 4.5:1 |
| `list-group-active-fg` | `list-group-active-bg` | 4.5:1 |
| `nav-tabs-active-link` | `nav-tabs-active-link-bg` | 4.5:1 |
| `nav-pills-active-link` | `nav-pills-active-link-bg` | 4.5:1 |
| `panel-default-heading-fg` | `panel-default-heading-bg` | 4.5:1 |
| `thumbnail-caption` | `thumbnail-bg` | 4.5:1 |
| `dropdown-header` | `bg-raised` | 4.5:1 |
| `kbd-fg` | `kbd-bg` | 4.5:1 |
| `tooltip-fg` | `tooltip-bg` | 4.5:1 |
| `contact-tracing-confirmation-fg`, `contact-tracing-validated-fg`, `contact-tracing-claimed-fg` | `contact-tracing-confirmation-bg`, `immunity-proof-validated-bg`, `immunity-proof-claimed-bg` | 4.5:1 |
| `rating-star-edge` | `bg`, `table-striped-bg` | 3:1 |
| `editor-media-unavailable` (the icon of a media without preview on the media card) | `bg`, `bg-raised` | 3:1 |
| `lp-default`, `lp-not-accessible`, `lp-ready`, `lp-in-progress`, `lp-in-review`, `lp-done` (the icons of the learning path states in the step list) | `bg` | 3:1 |

The compile checks a pair only when one of its colours differs from the default, with the rules of the client override below.

Text tokens without a pair: 8 tokens fail with the light defaults and get no pair, their colour stays: the decorative icons `folder-card-thumbnail-icon`, `practice-icon`, `empty-icon` (1.61:1 at most) on `bg` (the empty state has its message, the practice card its title and button, the folder card the file name), the fill of a rating star `rating-star` (1.98:1; its edge `rating-star-edge` has the pair), and the size icons of the large files in the administration `files-size-okay`, `files-size-warning`, `files-size-large` (lime 300, orange 400, red 500; the size is written next to the icon), and the decorative trophy icon `icon-trophy` (yellow 300, the step nearest to the former `gold`). No pair by design: the disabled texts (`text-disabled`, `content-disabled`, `navbar-link-disabled`, `toolbar-link-disabled`, `toolbar-nav-link-disabled`, `tree-insertion-disabled`, `course-node-deleted`; WCAG 1.4.3 exempts them), the texts on a transparent fill (`tree-link`, `tree-link-active`, `tree-link-active-parent` on `tree-bg`, `tree-link-bg` and `tree-link-active-bg`), on a background with a `color-mix()` value (`course-style-peekview-link`, `practice-rank-me`, `empty-panel-icon`, `fact-icon`, `figure-card-icon`, `login-header`, `video-bright`), on the swatch colour of a user choice (`proj-avatar-fg`), on an image (`editor-title-dark`, `editor-title-bright`) and on a background without a token (`badge-row-expanded-link-hover`, `editor-part-toolbar-link`, `highscore-score`). The solid state fills of the selectus rating marks (`selectus-rating-a-mark`, `-b-mark`, `-c-mark`) have no pair on the rows: the border of the mark (`btn-default-border`) has the pairs on the rows. The text of the rating bars has its pair on the fill of the mark.

Hover, pressed and off states must keep 4.5:1 like the normal state. The light buttons, the table filters, the toggle switch, the scope toggle and the rating buttons of selectus pass in light. An override that breaks one of their pairs stops the compile. The pair of a hover or pressed state is the text token of the state on its fill. The 8 hover and pressed fills of the light buttons and the table filters must differ from their normal fill (`$o-token-state-fills`; a black fill gets lighter): an equal colour stops the compile like a contrast pair (`$o-contrast-check: "warn"` reports it).

No pair of the light defaults fails. The navbar text and the navbar tools reach 4.5:1: `$o-navbar-color` and `$o-navbar-tools-permanent-color` default to `o-a11y-color($navbar-default-color, $o-navbar-bg)`, `$navbar-default-color` adjusted to 4.5:1 on the navbar. In light this is `neutral-500` (`#657286`), which passes without an adjustment. A theme that sets the variables keeps its value.

```css
.my_note        { color: var(--o-text-muted); border: 1px solid var(--o-border); background: var(--o-bg-subtle); }
.my_marker_done { border-left: 4px solid var(--o-state-success-border); }
```

**Client override:** a client theme sets the map `$o-tokens` in its config, as an entry of the configuration map (chapter 7). The key is the name of a semantic, state or element token without `--o-`. The value is one of these:

- the name of any other token: semantic, state or element (`"primary"`, `"state-success-text"`, `"tree-link"`). It gives a `var()` reference to that token. A chain of references is allowed: `"qti-menu-link": "link"` and `"link": "blue-700"` give the QTI menu link the colour `blue-700`. A loop of references stops the compile;
- a palette step `"{hue}-{step}"`, also `"theme1-500"`. It gives `var(--o-{hue}-{step})`;
- a neutral step `"neutral-{step}"`, e.g. `"neutral-600"`. It gives `var(--o-neutral-{step})`;
- `"white"` or a colour. A colour that is not a scale step gives a literal value; for an element token, the literal value is its base colour `--o-base-{name}`.

```scss
// entries of the configuration map: $mytheme-blue is the brand colour of the theme
$o-navbar-bg: $mytheme-blue,
$o-tokens: (
	"text-muted": "slate-600",
	"state-success-bg": "green-600",
	"state-success-fg": "white",
	"link": #1A4F99,
	"navbar-link": "primary-fg",
	"navbar-link-hover": "primary-fg",
	"navbar-brand": "primary-fg",
	"navbar-link-active": "primary-fg",
	"navbar-link-active-bg": "theme1-800",
	"qti-menu-link": "link",
	"selectus-review-glow": "orange-500",
),
```

A coloured navigation bar sets the background as Sass variable `$o-navbar-bg` and the links as tokens; the active link and its fill go together. The compile adjusts the text and the tool icons (`$o-navbar-color`, `$o-navbar-tools-permanent-color`) to 4.5:1 and the tab close icon to 3:1 on `$o-navbar-bg`. `theme1-800` fits white text (`primary-fg`); for a dark `primary-fg` take a light step such as `theme1-200`. Do not set `"navbar-bg": "primary"` in `$o-tokens`: the tab close icon is adjusted to the Sass value `$o-navbar-bg`, it then fails on the token and the compile stops. On a navigation bar in or near the primary colour, the login button needs own colours (`navbar-login-*`, see the login link below and `themes.README`).

An override changes every rule that reads the token. A rule that still reads the Sass variable (colour maths) keeps the Sass value. To change both, set the Sass variable of the theme: this works only for an element token with a Sass variable default.

Example: `"btn-primary-bg": "green-700"` changes the background of the primary button, its shade tokens `-bg-hover` and `-bg-active` and the shadow of `.btn-primary` (`color-mix()` of the token). The border token `btn-primary-border` and its shade tokens keep the colour of the Sass variable. A theme that sets `$btn-primary-bg` changes all of them.

A shade token is not an element token: the default of an element token cannot be a shade token. An override in `$o-tokens` can reference a shade token (`"tree-link": "btn-primary-bg-hover"`).

The compile stops for an unknown token, an unknown palette step, a value that is not a colour, and an override that breaks a contrast pair: 4.5:1 for text (`text`, `text-muted`, `heading`, `link`, `link-hover`, `primary-text` on `bg`; `text` on `bg-hover`, `bg-hover-subtle`, `bg-selected` and `bg-raised`; `primary-fg` on `primary`; per state `fg` on `bg`, `soft-fg` on `soft-bg`, `text` on white and on `soft-bg`), 3:1 for `focus` on `bg` and the state `border` on white. A pair that already fails with the default colours fails only when its foreground is overridden or when its ratio gets lower than with the default colours.

The contrast check covers the palette, the theme colours and `$o-tokens`. `$o-contrast-check` in `_functions.scss` sets its mode: `"error"` (default) stops the compile at a pair below its ratio, `"warn"` reports each such pair as a Sass warning and accepts it. A client theme whose client insists on colours with too little contrast sets `$o-contrast-check: "warn";` in its config; the theme then does not meet WCAG 2.1 AA. The `light` and `openolat` themes always use `"error"`. One check only warns, with any value of `$o-contrast-check`: the text and the link of the content on the fills of the table styles `b_{key}` and on white (4.5:1, mixin `o-content-table-contrast-check` in `modules/_tokens.scss`). It prints one warning per content colour below 4.5:1, with the lowest ratio, the ratio on white and the number of table styles below 4.5:1, e.g. `WARNING: table styles: 'content-link' #8EA3BF has less than 4.5:1 in 15 of 15 table styles. Lowest: 2.4:1 on 'green-50' #F1F9F0 (b_green). On white: 2.58:1, fails.` The mixin `o-theme` runs it once per theme, in the compile of `theme.css`; `content.css` has the same config and does not repeat it. A course layout with its own content colours runs it with `@include o-content-table-contrast-check;` after `@include o-content;`. `compiletheme.sh -c` hides these warnings for client themes; `light` and `openolat` always show them.

**Fill tokens and text:** a fill token (`-bg`) is never the colour of a text or an icon (test `fillTokensAreNoTextColours`). (a) A glyph or text with a status meaning on a page or row background reads the text role of its state (`state-*-text`) or an own text token with a contrast pair: `.o_icon_progress_success` and `.o_icon_progress_danger` read `state-success-text` and `state-danger-text` (before: the soft fills, 1.07:1 on white), the letter A of the selectus rating policy reads `selectus-rating-a-text`. (b) A glyph on a solid fill of the same component reads the `-fg` token of that fill. (c) A legend mark that is a sample of a chart fill (`.o_practice_statistics_legend i`) and a text hidden on purpose by the colour of its own fill (the selectus marks `f_rating_*`, the marker line of a video timeline selection) read the fill token, with a comment in the module (the legend entry names the level and gives its value as text). The pale success and failure glyph behind the number of the radial progress (`.o_progress_passed .percentage:before`, `.o_progress_failed`, also in `_print.scss`) reads its own tokens `radial-progress-passed-glyph` and `radial-progress-failed-glyph` (references to the soft fill of the state; the number has 4.5:1 on them).

**Modules:** a module reads a token where a token has exactly the same colour: `color: $text-muted` is now `color: var(--o-text-muted)`, `o-state-color("success", "text")` is `var(--o-state-success-text)`, `o-palette("blue", 500)` is `var(--o-blue-500)`. A colour of an element with an element token reads that token, not the shared token of the same colour: `var(--o-selectus-review-glow)`, not `var(--o-primary)`. The buttons read their tokens through the mixin `button-variant`. An override of a token changes every module rule that reads the token. `theme_color_baseline.properties` counts the old colour references that remain: 0, plus 99 marked references that stay by design (see **Kept references** below). The trophy icon `.o_icon_trophy` reads `icon-trophy` (yellow 300, the scale step nearest to the former `gold`); the pink shadow of `.oo-accepted` in the portfolio listing is removed. These colours stay Sass, because no exact token exists or a token changes the colour:

- the literals that stay by design: the 5 hotspot styles of the QTI editor (they copy the colours of `hotspotInteraction.html`, a comment names the template), the image styles, figures and text markers stored in content, the brand colours of third-party logins and of XING, the developer tools (`_devel.scss`) and the print sheets (member list, offline test);
- the styles that stored content can use (`.o_blue`, `.o_icon_rss_unsubscribe`, `.itemPrompt`, `table.inputHelp`; marker `stored-content`) and the label hovers of the MediaElement source and caption choosers (marker `vendor-copy`); the other rules without a reader and the invalid declarations are removed;
- the copy of the edu-sharing stylesheet (`_edusharing.scss`);
- the three Sass variables with a default from `o-a11y-color()`;
- the headings of `o-make-message-box` (`_mixins.scss`) for a colour argument: `email.css` calls the mixin with Sass colours and has no tokens, `MailManagerImpl` puts it into the `<head>` of the mail. A token argument (`theme.css`, `content.css`) reads `var(--o-box-heading)`. `o-alert-variant` reads `var(--o-text)`, `email.css` does not include it. The `darken()` of `_button_variant.scss` for a colour argument;
- values inside Sass functions and the arguments of mixins that do not take tokens;
- `o-state-color()` with the styles `tint`, `light` and `dark` in a function or a mixin (no state token; a rule reads an element token with the Sass expression as default: `lecture-rollcall-pending`, `user-status-inactive-border`, `user-status-deleted-border`);
- the gradient stop list `$o-login-form-bg-gradient-steps` (not counted). A named variable with a translucent `color-mix()` default feeds an element token with that default (`login-bg`, `login-infomessage-bg`, `imagebg-text-bg`, `fact-icon-bg`, `drawing-select-bg`, `practice-play-main-bg`, `video-startbox-main-bg`), and the shorthand border variables are width, style and a colour token: `border: $o-card-border-width $o-card-border-style var(--o-card-border)` (`card-border`, `widget-border`, `fact-sheet-border`, `fact-sheet-separator-border`, `dashboard-widget-border`, `table-details-container-border`, `activity-{add,modify,remove}-border`, `repo-info-border`, `repo-info-separator-border`, `editor-layout-inner-{h,v}-border`). The shorthands are removed: a theme that sets one gets one compile warning per stylesheet, the value has no effect. `$o-login-border` stays valid (default `null`): when a theme sets it, the login box uses the value as it is (`o-login-border()` in `_config.scss`) and the compile prints a warning. The same holds for the course, curriculum, user, chat, high score, projects, radial progress, Selectus and various modules: 14 more shorthands are removed (colour tokens `empty-border`, `icon-panel-border`, `lp-border`, `curriculum-widget-border`, `curriculum-widget-card-border`, `assessment-inspection-border`, `highscore-podium-border` of `$o-hs-podium-border`, `user-info-portrait-border` of `$o-user-info-portrait-border` and `$o-users-portrait-img-border`, `user-info-border`, `user-info-profile-border`, `user-info-divider-border`, `panel-authentication-border`, `indicator-separator-border`), and 7 more translucent defaults feed a token (`brand-box-bg`, `empty-panel-icon-bg`, `figure-card-icon-bg`, `course-style-cover-text-bg`, `lp-bg`, `lp-pagination-in-progress-bg`, `catalog-header-box-bg`). The gradients `$o-not-available-bg` and `$o-cat2-header-noimage-bg` stay the customisation point, their stops read tokens. The other modules read element tokens of their Sass variables too, and 8 more shorthands are removed (colour tokens `step-border` of `$o-step-border` with `$o-step-border-line-width`, `-style`; `ac-billing-address-border` of `$o-ac-ba-border`; `folder-row-thumbnail-image-border`; `swiper-button-border`; `topicbroker-details-separator-border`, `topicbroker-title-abbr-border`, `topicbroker-placeholder-title-abbr-border`, `topicbroker-weighting-grid-border` of the `$o-tb-*` shorthands). `$o-hs-position-title-color` stays valid (default `null`): the switch is `$o-hs-position-title-gradient` (default `true`), the colour without the gradient is the token `highscore-position-title`; a theme that sets the old variable keeps its gradient or colour (`o-hs-position-title-gradient()`, `o-hs-position-title-color()` in `_config.scss`) and the compile prints a warning.

**Colour maths:** a hover, active, edge, tint or gradient colour of a token reads a shade token (see **Shade tokens** above). A translucent colour mixes its token with `transparent` (see **Translucent colours** above). A named `$o-*` colour variable with an opaque computed default (`$o-qti-match-selected-bg`, `$o-scope-toggle-on-bg-hover-color`, ...) feeds its own element token, and the default keeps its maths in `_config.scss`. `rgba(x, 0)` is the keyword `transparent`. A muted text reads `--o-text-muted`, a disabled text `--o-text-disabled`, never `lighten($text-color, ...)`: the help texts of the file upload and of the TinyMCE dialogs, the unfiltered curriculum rows, the context help icon next to a label and the help tooltip (`chelp-tooltip`), the deleted course elements in the editor overview (`course-node-deleted`) and the disabled toolbar links (`toolbar-link-disabled`, `toolbar-nav-link-disabled`). The state label hovers of `_states.scss` keep `color-mix()` with black.

Five rules read the semantic tokens, because the rule held exactly the Sass variable of the token in the same role: `.o_highlight_on_hover:hover` (`_helpers.scss`) and the hovered video category (`_video_edit.scss`) read `--o-bg-hover`; the item of `ul.o_dropdown` (`_various_modules.scss`) reads `--o-bg-raised`; the two item lines of `.o_assistance_accordion` read `--o-border-subtle`. The sticky columns of a hovered table row (`_table.scss`) and the Bootstrap rule of a hovered table row read the table token `--o-table-hover-bg`. The other references of `$table-bg-hover`, `$hr-border` and `$dropdown-bg` have another role and stay Sass for now.

**Bootstrap colour variables and hex values:** the Bootstrap colour variables that the modules read are tokens with the exact value (the variables of the Bootstrap rules: 26.5, **Bootstrap components**): `$input-*` (`input-bg`, `input-fg`, `input-disabled-bg`, `input-placeholder`), `$table-*` (`table-border`, `table-striped-bg`, `table-hover-bg`), `$dropdown-*`, `$popover-*`, `$modal-*`, `$pre-*` (`code-block-bg`, `code-block-fg`, `code-block-border`), `$legend-*`, `$panel-bg`, `$progress-bar-color`, `$thumbnail-border`, `$blockquote-border-color` and `$navbar-default-bg`, `$navbar-default-border` of the selectus review comments. A token with a Sass variable default keeps the Bootstrap variable as customisation point. `$dropdown-border` has a translucent default (`color-mix()` of `--o-backdrop` with 3%) and feeds `dropdown-border` with it: the border of the overview navigation on small screens (`_overview_nav.scss`). `input-bg`, `popover-bg` and `table-hover-bg` reference the semantic token whose base colour has the value of the Bootstrap variable in every theme; `input-disabled-bg` reads `$input-bg-disabled` and follows `bg-subtle`. The Bootstrap greys `$gray`, `$gray-light`, `$gray-dark`, `$gray-lighter` and `$gray-base` are element tokens of their element with the exact value (`alert-close`, `chart-help-line`, `qti-gaptext-alternative-bg`, `page-table-border`, ...). A light border with `$gray-lighter` or `$hr-border` reads `--o-border-subtle` (`$gray-lighter` is `$hr-border` in every theme), `$input-border-focus` reads `--o-focus`, `$text-color` reads `--o-text`. White reads `--o-white` as text on a fill, `--o-bg` as a surface, and `--o-bg-raised` as the surface of a popover, a dialog, a lightbox or a floating tool bar. A hex value within 3 of 255 of a token reads the token: light surfaces read `--o-bg-subtle`, a disabled field reads `--o-neutral-100`, a gradient stop reads `--o-neutral-50`, the text on the video task markers reads `--o-neutral-0`. `#EEEEEE` as a border reads `--o-border-subtle`.

**Brand colours to states:** the rules read the state tokens instead of the Bootstrap state colours. The role follows the kind of the reference: `$brand-{state}` is the role `bg`, `$state-*-text` and `$alert-*-text` are `text`, `$state-*-bg` and `$alert-*-bg` are `soft-bg`, `$state-*-border` is `soft-border`. An alert text is `soft-fg`, a text on a solid fill is `fg`. `info` is the state `neutral`. An icon or a text that read `$brand-*` reads the role `text` (`var(--o-state-danger-text)`), because the role `bg` of success and warning has less than 3:1 on white. A Sass variable of `_config.scss` with a state colour as default (`$o-toolbar-close-color`, `$o-qti-success`, `$o-im-newmessage-color`, `$o-color-info`, ...) gets the default `o-state-color(state, role)`: `text` when all its rules set a text or icon colour, else the role of the reference. The variable stays the customisation point. The selected table row and the right cells of the Kprim and true/false tables read the soft fill of their state. The dirty button and the book button of the course site have the fill of the warning state and the dark text of the role `fg` (`#301E06`, 10.18:1); a theme that sets its own fill keeps the adjusted white text. `.btn-danger` reads the tokens `btn-danger-bg`, `btn-danger-fg`, `btn-danger-border` with the defaults `state-danger-bg`, `state-danger-fg`, `state-danger-border` and 4 shade tokens. `_bootstrap.scss` hands them to the Bootstrap rules, like the tokens of the primary button. A client theme changes the danger button alone with `$o-tokens: ("btn-danger-bg": ..., "btn-danger-border": ...)` and the whole danger state with the state tokens.

**Old state variables:** the rules of `theme.css` and `content.css` do not read the Bootstrap variables `$brand-danger`, `$brand-warning`, `$brand-success`, `$brand-info` and `$state-{danger,warning,success,info}-{text,bg,border}` any more (tests `stateRulesReadTokens`, `bootstrapStateRulesReadTokens`). These variables still exist. Only the own rules of a client theme read them. `email.css` does not read them either: the mail clients do not support custom properties, so `email.scss` reads Sass values (`$o-box-info-color`, ...). The done icon of the to-do mail (`.o_email_todo_icon_done`) has the variables `$o-email-todo-done-bg` (default `#5cb85c`) and `$o-email-todo-done-color` (default `#fff`).

The login link of the navigation bar for guests (`OlatGuestTopNavController`, `li#o_navbar_login.o_navbar_button`) is a primary button (`btn btn-primary`, the login icon and the text), like the login button of the navigation bar of the login page (`OlatDmzTopNavController`). The rule `.o_navbar .o_navbar_button .btn` gives it the base button size: 34px high, 7px below the top of the 50px navigation bar, at every width, with a gap of 7px to the tool before it (the item has no class `o_navbar_tool`, so the navigation bar script never moves it into the off-canvas menu). It has no own colour variable. It reads the tokens `navbar-login-bg`, `navbar-login-fg` and `navbar-login-border`; their defaults are the `btn-primary` tokens, their hover and pressed fills the shade tokens of the primary button (see **Shade tokens** above). A theme whose navigation bar has the colour of the primary button sets other colours for the button in `$o-tokens` (variants in `themes.README`). The navbar items have the inset ring in `navbar-focus`; the primary button in the navbar (guest navbar and login page) has the ring in the text colour of its fill instead (`o-focus-ring-on-fill`, `navbar-login-fg` 5.28:1 on the fill in light).

A client config that sets one of the 16 variables to a value other than the default of the light theme gets one compile warning for `theme.css` and one for `content.css`, none for `email.css`. `$o-legacy-color-defaults` in `_config.scss` holds the light defaults, the mixin `o-legacy-color-warning` in `modules/_tokens.scss` compares them. The warning does not stop the compile. To change a state colour, set `$o-palette` (the colour of a hue), `$o-states` (the hue of a state) or `$o-tokens` (one token), e.g. `$o-tokens: ("state-danger-bg": "red-600", "state-danger-text": "red-600")`. A theme that keeps the variables on purpose sets `$o-legacy-color-warning: false;` in its config. `themes.README` has the steps for theme authors.

OO-10043 removed 226 colour variables from `_config.scss` that nothing read (checked in `light`, `openolat` and 198 client themes). A client theme that sets one of them compiles without an error, and the setting has no effect. 125 of them gave the colour of a module element before OO-10043: this colour is now an element token with a reference default, e.g. `$o-selectus-review-glowing-color` is `--o-selectus-review-glow`. A theme changes it with `$o-tokens`.

`oo-docs.scss` (icons for the user manual) includes the rule mixins of `modules/palette_vars` and `modules/tokens` after `modules/icons`, because `_icons.scss` reads tokens.

**Tests:** `ColorTokensTest` checks the compiled `light/theme.css`: the semantic, state and element tokens, the contrast pairs (`elementContrast` for the element tokens), the shade tokens of the buttons, each with the colour of `darken()` or a scale step on the side of `darken()` that differs from its token, for the light buttons and the table filters with the amount of `o-contrast-shade-amount()` (`buttonShadeTokens`), that the button rules read the tokens and the shade tokens (`buttonRulesReadTokens`), the shade tokens of the module colour maths, each with the colour of `darken()` or `lighten()` or a scale step on that side (`moduleShadeTokens`), that a rule reads each of them, that the translucent colours mix the token and that the muted texts read the text tokens (`colorMathRulesReadTokens`), that the gradient stops, the labels, the named variables and the translucent defaults of the remaining colour maths read tokens (`remainingColorMathRulesReadTokens`), that no module calls `o-a11y-color()` and that a rule reads each token with an adjusted text colour (`rulesReadAdjustedTextTokens`), that the link rules read the link tokens (`linkRulesReadTokens`), the light values of the new semantic tokens (`newSemanticTokenDefaults`) and the rules that read them (`surfaceRulesReadTokens`), the light values of the tokens of the Bootstrap colour variables and greys and a rule that reads each of them (`bootstrapComponentTokens`), the shadows, the dark modal layer and the light veils (`shadowAndVeilRulesReadTokens`), the 18 default steps of the neutral scale in all token files (`neutralScale`), that no module reads a Bootstrap state colour and that the rules read the state tokens (`stateRulesReadTokens`), that the Bootstrap state rules read the state tokens (`bootstrapStateRulesReadTokens`), the shade tokens of the state tokens and a rule that reads each of them (`stateShadeTokens`), the defaults of the danger, dirty and book button tokens and of the selected tags and the soft fills of the selected row and the right cells (`stateButtonTokens`), the tokens of the message boxes, the evaluation form, the portlet edit mode and the bad response warning (`messageBoxAndEvaluationTokens`), the rating stars, the shadow colour and the four contrast fixes of the selected tag, the chat icon hover, the QTI error text and the close icon of a tab on a dark navigation bar (`decisionRulesReadTokens`), the selected competence, the hover, pressed and off states, the close icons of a tab, the dark tints, the immunity proof shadows, the navigation bar highlight, the peekview background, the not available visual and the removed dead block of `_config.scss` (`decisionD8ToD11RulesReadTokens`), the video comment layer, the text tokens of the hover and pressed states and their rules, the fills of light, the minimum amount of 3% and the selectus rating bars (`decisionD12D13D15RulesReadTokens`), the selectus abstention bar, the label of bar B, the rating marks and explanation texts and their contrast, the course style border, the shade function `"state"` of the 8 state fills with its model for a black fill and the navbar text (`decisionD16ToD23RulesReadTokens`), the selectus bar A as a success segment with the class `o_bar_rating_a` in the Java code, the mark B and the letters B and C on a white, a striped and a hovered table row with their adjustment against the darkest row, the 8 state fills as the only shade tokens with the function `"state"` and the marks of no rating and of the abstention (`decisionD25ToD28Selectus`), the literal colours: the rules read the token of their role, including the long selector lists of the file upload hover, the element tokens of the AI marks and the glows reference the state fills, the own tokens read scale steps, the new pairs pass, the kept literals and the stored content styles are still in the SCSS, the other rules without a reader are removed (`decisionD29LiteralsReadTokens`), the focus ring: the token default, the ring rule on `:focus-visible`, no ring of the browser, no halo or glow on a focused field, the inset rings, the navigation bar and footer tokens, the radio cards with the mapped colours of `$input-border-focus` and no literal of the old focus colour in the theme SCSS (`decisionD24FocusRing`), the framework modules: the rules read the element tokens of their Sass variables and the new pairs pass (`frameworkModulesReadTokens`), the assessment and content modules, the translucent defaults and the split shorthand borders (`assessmentAndContentModulesReadTokens`), the course, curriculum, user, chat, high score, projects, radial progress, Selectus and various modules (`courseUserAndVariousModulesReadTokens`), the other modules, the toolbar, the high score switch and the variables with upper-case letters (`otherModulesReadTokens`), the other button rules (`otherButtonRulesReadTokens`), the fills of the menu tree and of the centre and the right column, the border of the navigation bar and the hover colours of the content links and of the footer links (`layoutFillsAndLinkHoversReadTokens`), the navigation bar of the login page, the tab indicator and the footer border (`loginNavbarTabIndicatorAndFooterBorderTokens`), the compile warning for the old state variables and its switch (`legacyColorWarning`), that every token of `_tokens.scss` resolves to a colour or to a `color-mix()` of a colour (`tokensResolveToColors`), that no token of light holds a literal colour and that `_tokens.scss` holds no hex colour outside the comments and the white background of a contrast pair (`tokenDefaultsReadScales`), that the hover and the pressed fill of the bright fills go one step lighter inside their hue, for the dirty button hover `yellow-200` and pressed `yellow-100` (`brightFillStatesGoLighter`), and that every `var(--o-*)` in `theme.css`, `content.css` and `oo-docs.css` of `light` and `openolat` has a definition (`referencesHaveDefinitions`). `ThemeColorRatchetTest` compares the old colour references per module with `theme_color_baseline.properties`: the baseline is 0 references and 99 marked references (see **Kept references** below). It does not count `color-mix(`, the form of a translucent colour; a Sass `mix(` or `color.mix(` counts (pattern `(?<![\w-])mix\(`). It counts hex values, named colours, `$brand-*` (not a local variable such as `$brand-primary-bg`), the Bootstrap colour variables of all components (`$panel-*`, `$dropdown-*`, `$popover-*`, `$modal-*`, `$hr-border`, ...), the `$o-*` colour variables, colour maths, `rgb()` and `hsl()` literals and the compile-time colour functions (`o-a11y-color()`, `o-state-color()`, `o-palette()`, `o-swatch-color()`, `o-hex()`, `o-neutral()`, `o-swatch-alias-color()`, `o-own-or()`, `o-scale-*()`, ...). A named colour counts anywhere in the value of a declaration (`border: 1px solid gray`), not in a selector or a quoted hue name. A module that reads a step of the neutral scale or a base colour directly (`var(--o-neutral-100)`, `var(--o-base-text)`) counts: it reads the semantic or the element token of the role. Every Sass variable of the theme config with a colour value counts, whatever its name (`CONFIG_COLOR_VARIABLES`: the test reads the definitions of `_config_base.scss`, `_config_bootstrap.scss`, `_config_modules.scss`, the palette files, the Bootstrap and the Font Awesome variables; a variable is a colour when one definition is a colour value or reads a colour variable; a map is none), e.g. `$o-d3chart-default: $brand-primary` or `$o-lp-done: o-state-color("success", "text")`. It does not count variables with radius, width, height, padding, size, margin or offset in the name (`$btn-border-radius-base`, `$o-proj-header-background-height-max`), nor variables whose name ends with "style" (`$o-qti-match-source-border-style`: `dashed`), "gradient-to", "gradient-steps", "-img", "-position-left", "-position-top", "-ratio", "-break" or "-blend-mode" (the direction, the stop list, the image and the position of the login background; the ratio and the break point of the project header image and the blend mode of the catalog header). The name classes of the patterns accept upper-case letters (`$o-qti-textEntryInteraction-bg`, `$o-qti-badResponse-color`). Sass treats `_` and `-` in a name as equal, so the test replaces `_` by `-` in a variable name before the count (`$o-o_speedometer-danger-border-color`, `$o_color_note`; test `countUnderscoreVariables`). The variables of the course element styles count (`$o-cn-style-bg`, `$o-cn-style-cover-text-bg`): "style" in the middle of a name is their namespace, not the property (test `countStyleVariables`). The shorthand `$o-cn-style-border` is split into `$o-cn-style-border-line-width`, `$o-cn-style-border-line-style` (not counted) and the token `course-style-border`; a theme that still sets `$o-cn-style-border` gets one compile warning per stylesheet, the value has no effect. It does not count `_bootstrap.scss`, `_tokens.scss`, `_palette_vars.scss` and `_swatches.scss`: the first only hands the Sass variables to the Bootstrap rules, the others are the token sources (the swatch tokens `--o-sw-*` of each hue). The test `compiledLiteralColorsMatchBaseline` counts the literal colours outside of `:root` in the compiled `theme.css`, `content.css` and `oo-docs.css` of `light` (baseline `compiled.<file>`: 0 for each file). The source map (`theme.css.map`) gives the source line of each declaration with a literal colour; a literal does not count when that line has a marker `o-color-keep` or comes from Font Awesome (the fallback colour of its own custom properties, `COMPILED_ALLOWED_SOURCES`). `transparent`, a colour in a `url()` and the value of a custom property do not count. So the check also sees a colour that a mixin, a function or a Sass variable of any name brings into a rule, and the rules of Bootstrap. The `openolat` theme is not checked: its own rules and its Sass values hold literal colours by design. Compile the theme before the test, else the test reads the CSS of before. The test `bootstrapHasNoOwnRules` fails when `_bootstrap.scss` gets a rule; put the rule into the module of its component.

**Kept references (marker `o-color-keep`, OO-10043):** a literal colour or a colour variable that stays by design has a marker. The marker is a silent Sass comment, so the compiled CSS does not change.

```scss
.o_icon_xing { @include o-add-brand-icon('xing'); color: #cfdc00;} // o-color-keep(brand)

// o-color-keep-start(hotspot)
&.o_qti_hotspot-standard  { ... }
&.o_qti_hotspot-light  { ... }
// o-color-keep-end
```

- `// o-color-keep(reason)` at the end of a line marks the references of this line. Text after the marker is allowed: `// o-color-keep(gradient) Display in print`.
- `// o-color-keep-start(reason)` and `// o-color-keep-end` stand on own lines. They mark the references between them.
- `ThemeColorRatchetTest` does not count a marked reference in the module count. A reference outside a marker counts.
- The baseline has one line per reason with the total of the marked references (`keep.print=18`). The test fails when a total differs, so a new kept literal is visible in the review.
- The test fails for an unknown reason, a marker with a wrong syntax, a nested marker, a start without an end, an end without a start and a marker without a reference (tests `keep*`).
- Keep a marker tight: mark the line or the smallest block that holds only references that stay. Do not mark a leftover that a token can replace.
- A new reason is a new key of `ThemeColorRatchetTest.KEEP_REASONS`. Add it only after a review.

| Reason | Use | References |
|---|---|---|
| `hotspot` | hotspot styles of the QTI editor, copy of `hotspotInteraction.html` | 20 |
| `print` | print sheets: `_print.scss`, the print view of the member list, the offline test sheet | 18 |
| `stored-content` | styles that stored content uses: image styles, figures and the table of contents of TinyMCE, `o_tm_*`, `.o_blue`, `.o_icon_rss_unsubscribe`, `.itemPrompt`, `table.inputHelp` | 22 |
| `devtool` | developer tools in `_devel.scss` (debug mode only) | 11 |
| `gradient` | gradient variable whose stops read tokens: `$o-not-available-bg`, `$o-cat2-header-noimage-bg` | 6 |
| `brand` | brand colours of other products: third-party login icons, XING | 6 |
| `mask` | mask image of the portrait ring, only the alpha counts | 4 |
| `a11y-checker` | `.sr-only`: maximum contrast for accessibility checkers | 2 |
| `email` | mixin that `email.css` reads (`o-make-message-box`) | 1 |
| `mixin-argument` | `darken()` for a colour argument of `button-variant` | 1 |
| `vendor-copy` | copy of the edu-sharing stylesheet, label hovers and the checked label (`$o-video-controls-selected`, the MediaElement colour `#21f8f8`) of the MediaElement source and caption choosers (the player script writes the labels) | 6 |
| `shade-mix` | black that `color-mix()` mixes into the swatch fill and border for the hover of a status label (`_states.scss`) | 2 |
| Total | | 99 |

## 27. SCSS Module Index

Each module file in `light/modules/` holds its rules in the mixin `o-rules-<module>` and writes no CSS when it is loaded (chapter 4). `_mixins.scss`, `_focus.scss`, `_button_variant.scss` and `_state_variant.scss` hold only mixins; `light/config` forwards them.

### 27.1 Core Modules

| Module | Purpose |
|---|---|
| `_bootstrap.scss` | Mixin `o-rules-bootstrap`: includes the Bootstrap 3.4.1 rule mixins (`bootstrap-rules-*`), has no own rules; the Bootstrap rules read the colour tokens |
| `_tooltip.scss`, `_modal.scss`, `_progress.scss`, `_panel.scss`, `_form_bootstrap.scss`, `_buttons.scss`, `_navbar_bootstrap.scss`, `_dropdown.scss`, `_accessibility.scss` | Own rules of the Bootstrap components (tooltip, popover and glossary tooltip, modal, progress bar, panel, form controls and input groups, buttons, navbar, dropdown, `.sr-only`). `o-theme` includes them directly after `o-rules-bootstrap` (OO-10043) |
| `_button_variant.scss` | Mixin `button-variant` that reads the colour tokens and their shade tokens (replaces the Bootstrap mixin) |
| `_mixins.scss` | OpenOlat SASS mixins (message boxes, icons, buttons), part of `light/config` |
| `_icons.scss` | Font Awesome 6 icon definitions |
| `_helpers.scss` | Spacing, flex, scrolling, buttons, typography utilities |
| `_fonts.scss` | Font imports and declarations |
| `_colors.scss` | Colour classes of the colour chooser (`o_color_*`) on the swatch tokens |
| `_swatches.scss` | Swatch classes `o_swatch_{hue}` with the tokens `--o-sw-*` |
| `_palette_vars.scss` | Palette values as `--o-{hue}-{step}` on `:root` |
| `_states.scss` | Semantic states: `o_state_*` classes and the wiring of the status classes (included after all other modules) |
| `_tokens.scss` | Base, semantic, state, element and shade tokens on `:root`, client overrides `$o-tokens` (not in `email.css`) |
| `_type.scss` | Typography and heading styles |

### 27.2 Layout Modules

| Module | Purpose |
|---|---|
| `_layout.scss` | html/body base, footer margin |
| `_main.scss` | CSS Grid 3-column layout (#o_main) |
| `_navbar.scss` | Top navigation bar, tabs, brand, tools |
| `_toolbar.scss` | Breadcrumb + tools container |
| `_footer.scss` | Page footer |
| `_offcanvas.scss` | Mobile off-canvas menu |

### 27.3 Component Modules

| Module | Purpose |
|---|---|
| `_form.scss` | Forms, date pickers, radio cards, toggles |
| `_table.scss` | FlexiTable, filters, pagination, sticky columns |
| `_tree.scss` | Menu tree navigation, DnD, badges |
| `_dialog.scss` | Modal dialogs, floating windows |
| `_breadcrumb.scss` | Breadcrumb trail styling |
| `_wizard.scss` | Multi-step wizard progress |
| `_card.scss` | Card layouts, dashboard widgets; **(New in 21.1.0)** fact sheet |
| `_search.scss` | **Changed in 21.1.0:** Unified `SearchElement` styles (variants, reset button, navbar and table widths) |
| `_bento.scss` | Bento grid layout |
| `_autocomplete.scss` | Autocompletion (typeahead.js `tt-*` classes) |
| `_overview_nav.scss` | **(New in 21.2.0)** Overview navigation (`o_overview_nav`, container queries `o_overview_nav`, `o_overview_nav_group`) |
| `_repeatable_field_group.scss` | **(New in 21.2.0)** Repeatable field group (`o_rfg`, line layouts, column widths `o_rfg_col_*`) |
| `_radial-progress.scss` | Radial and pie progress (`radial-progress`); **(Changed in 21.2.0)** arcs per segment (`radial-segment-{color}`) and marker lines |

### 27.4 Feature Modules (selection of ~60)

| Module | Feature |
|---|---|
| `_contenteditor.scss` | Page/content editor |
| `_course.scss` | Course node styles, learning path |
| `_qti21.scss` | Assessment interactions |
| `_cal.scss` | Calendar (FullCalendar) |
| `_forum.scss` | Forum messages, quotes |
| `_portfolio_v2.scss` | Portfolio entries, binders |
| `_repository.scss` | Course catalog |
| `_dmz.scss` | Login page |
| `_curriculum.scss` | Curriculum browser |
| `_video.scss` | Video player |
| `_projects.scss` | Project management |
| `_todo.scss` | To-do lists |
| `_print.scss` | Print styles |
| `_room_management.scss` | Buildings, rooms, room scheduling |
| `_ai_pulse.scss` | Animated SVG indicator for AI activity (`o_ai_pulse`, `o_ai_pulse_active`, sizes `o_ai_pulse_xs` to `o_ai_pulse_xl`, reduced-motion fallback) |
| `_ai_feedback.scss` | AI essay correction marks (`o_ai_mark_correct`, `o_ai_mark_ambiguous`, `o_ai_mark_wrong`) |
| `_selectus.scss` | Selectus application and review module |

## 28. AJAX Mechanism

OpenOlat uses a custom AJAX framework (not REST). User actions trigger `o_XHREvent()` which POSTs to the server. The response contains JSON commands that update specific DOM elements. Background polling (`jQuery.periodic`) provides server-push capability.

1. **User action:** JavaScript captures the event (click, submit, change).
2. **XHR POST:** `o_XHREvent()` or a form event (`o_ffXHREvent()`) sends the request.
3. **Server dispatch:** the window finds the target component by ID.
4. **Controller event:** business logic, state updates, `setDirty(true)`.
5. **Render phase:** only dirty components are re-rendered.
6. **JSON response:** array of commands, for example `[{action: "updcmp", id: "o_c12345", content: "..."}]`.
7. **DOM update:** `jQuery('#o_c12345').replaceWith(newHTML)`.

Form events send the request data as an array of `{name, value}` pairs, not as an object, so a checkbox group with several checked boxes sends all values. Explicit parameters override form fields with the same name; `dispatchuri`, `dispatchevent` and `_csrf` are always added.

Background polling for server-push updates:

```
jQuery.periodic({period: 5000, decay: 1.005}, function() {
  jQuery.ajax({
    method: 'POST', url: '/olat/auth/ajax',
    data: {_csrf: token, oow: window.name},
    success: function(commands) { o_ainvoke(commands); }
  });
});
```

### 28.1 Key JavaScript Functions

| Function | Purpose |
|---|---|
| `o_XHREvent()` | Send AJAX request for link/button clicks |
| `o_ffXHREvent()` / `o_ffXHRNFEvent()` | Send AJAX request for form element events. Data is sent as an array of `{name, value}` pairs, so all values of a checkbox group arrive |
| `o_ainvoke()` | Execute JSON command array from server. Handles `pushdialogfocus`, `popdialogfocus` and `setattribute` for callout focus and ARIA state |
| `setFlexiFormDirty()` | Track unsaved form changes |
| `o_waitForVisibleThenFocusDialog()` | Focus the first focusable element of a new dialog. **(Changed in 21.1.0)** Skips clipped elements |
| `o_scrollToElementIfInvisible()` | Scroll only when the element is outside the viewport or the modal content |
| `o_shareCopyLink()` **(New in 21.1.0)** | Copy a share link to the clipboard and show a confirmation (new share component `o_share_links`) |
| `o_table_toggleCheck()` | Toggle table row selection |
| `o_initScrollableOverflowIndicator()` | Show scroll shadow indicators |
| `o_initEmptyStateAuto(id)` **(New in 21.2.0)** | Chooses the large or the low layout of an empty state of the variant `auto` (25.11) |
| `o_initRepeatableFieldGroup(id)` **(New in 21.2.0)** | Chooses the line layout of a repeatable field group and sizes the content columns (13.3) |
| `o_overviewNav(id)` **(New in 21.2.0)** | Menu button, Escape and outside click of the overview navigation on small screens (11.1) |
| `o_urlComponent(id)` | Copy button, click selection and QR code panel of the URL field (13.4) |
| `o_focusModalField(dialog)` **(New in 21.2.0)** | Moves the focus from the close link of a new modal to its `[autofocus]` field or first text field (36.1) |

## 29. Dirty Marking

Only components marked **dirty** are re-rendered. This minimizes the HTML payload in AJAX responses:

```
// In controller event handler
if (itemDeleted) {
  tableComponent.setDirty(true);   // Re-render table
  messagePanel.setDirty(true);     // Show success message
  // Navbar, toolbar stay clean → not re-rendered
}
```

## 30. Responsive Design

Bootstrap 3 breakpoints:

| Breakpoint | Variable | Width |
|---|---|---|
| xs (phone) | `$screen-xs-max` | < 768px |
| sm (tablet) | `$screen-sm-max` | < 992px |
| md (desktop) | `$screen-md-max` | < 1200px |
| lg (large) | - | ≥ 1200px |

Key responsive behaviors: navbar collapses to hamburger on xs/sm; left column becomes offcanvas drawer on xs; tables get horizontal scroll with shadow indicators; toolbar tools shrink/hide text on smaller screens.

- `o_form_two_cols` is a 2-column grid only from `$screen-sm-max` (991px) upwards.
- **New in 21.1.0:** Below `$screen-xs-max` the rule of `.o_section_sub_title` moves under the title.
- **New in 21.1.0:** `.o_facts` uses `auto-fill` columns of at least 320px, so the fact sheet shows 1 to n columns without media queries.
- **New in 21.1.0:** Below 540px the table quick search shrinks to 170px.

## 31. Third-Party Libraries

| Library | Version | Purpose | CSS Impact |
|---|---|---|---|
| Bootstrap | 3.4.1 (SASS, JS partly removed) | CSS framework | Grid, buttons, forms, navs, modals |
| Font Awesome | 6.7.2 | Icon set | `fa-*` / `o_icon_*` classes |
| jQuery | 3.7.1 | DOM manipulation | (no CSS) |
| TinyMCE | 6.8.6 (folder `js/tinymce4/`) | Rich text editor | Themed via `_tinymce.scss` |
| FullCalendar | 6.1.15 | Calendar widget | `fc-*` classes, `_cal.scss` |
| Vanilla JS Datepicker | 1.3.4 | Date picker of `JSDateChooserRenderer` | `datepicker-*` classes |
| jQuery UI | 1.13.2 | Dialog, drag and drop, resize, slider | `ui-*` classes, `_thirdparty.scss` |
| typeahead.js | bundle in `js/jquery/typeahead/` | Autocompletion, `SearchElement` with `ListProvider` | `tt-*` classes, `_autocomplete.scss` |
| MathLive | - | Math input | `_mathlive.scss` |
| D3.js | 7.9.0 | Charts (pie, bar, radar, statistics) via the jQuery plugins in `js/jquery/openolat/` | SVG, minimal CSS |
| Leaflet | 1.9.4 | Maps in room management (building address) | `leaflet.css` |
| Milkdown | **(Changed in 21.2.0)** 7.23.0, exact versions (`js/milkdown/package.json`, bundle `@frentix/oomilkdown`) | Markdown editor, with tables (OO-9909) | `--o-milkdown-*` tokens |
| Paella Player | `paella-core` ^1.50.6 (bundle `js/paella/oopaella`) | Video player | own styles of the bundle |
| QRCode.js | `js/jquery/qrcodejs/qrcode.min.js`, loaded on demand by `o_QRCode()` | QR codes (URL field, info page print) | `.o_qrcode` |

Other OpenOlat scripts: `js/openolat/resize.js` holds `o_adjustContentHeightForAbsoluteElement()`, and `js/edusharing/edusharing.js` holds the edu-sharing integration. Both were moved out of `functions.js`.

## 32. Print Styles

`_print.scss` defines `@media print` rules:

- Hides navbar, footer, toolbar tools, tree menu
- Shows breadcrumb as text trail
- Forces white backgrounds
- Avoids page breaks in tables and forms; helpers `o_print_break_avoid`, `o_print_break_before`, `o_print_break_after`
- Adds print-specific header with logo via `#o_print_brand`

**New in 21.1.0:** The info page of courses and implementations (`.o_info_page`, `_repository.scss`) has its own `@media print` block. It forces the one-column order of the mobile layout, hides interactive parts, and shows the QR code (`.o_info_page_qrcode`) next to the header instead of the teaser image.

## 33. Key CSS IDs

| ID | Element | Purpose |
|---|---|---|
| `#o_body` | `<body>` | Root body, gets `.o_dmz` on login page |
| `#o_navbar_wrapper` / `#o_navbar_container` | `<div>` | Top navigation bar |
| `#o_navbar_tools_permanent` | `<ul>` | Personal tools: `#o_navbar_imclient`, `#o_navbar_search_opener`, `#o_navbar_my_menu` |
| `#o_main_wrapper` / `#o_main_container` | `<div>` | Main content wrappers |
| `#o_main` | `<div>` | CSS Grid 3-column layout |
| `#o_main_left` / `#o_main_center` / `#o_main_right` | `<div>` | Tree menu / content / sidebar |
| `#o_main_center_content_inner` | `<div>` | Content area inner wrapper |
| `#o_footer_wrapper` / `#o_footer_container` | `<div>` | Footer |
| `#o_toplink` | `<a>` | Scroll-to-top link |
| `#o_bg` | `<div>` | Background image (login page) |

## 34. Renderer Statistics

| Category | Count | Key Renderers |
|---|---|---|
| Form elements | 24 | TextElementRenderer, SelectboxRenderer, CheckboxElementRenderer, SearchElementRenderer |
| FlexiTable | 9 | FlexiTableClassicRenderer, FlexiFilterTabsComponentRenderer |
| Panels/Containers | 13 | PanelRenderer, IconPanelRenderer, VelocityContainerRenderer, SectionsRenderer |
| Navigation | 10 | TabbedPaneRenderer, DropdownRenderer, MenuTreeRenderer |
| Widgets | 4 | WidgetRenderer, TextWidgetRenderer, FigureWidgetRenderer |
| Media/Files | 4 | ImageRenderer, DownloadComponentRenderer |
| Charts | 7 | BarChartComponentRenderer, ProgressBarRenderer |
| Assessment/QTI | 10 | AssessmentTestComponentRenderer |
| Content Editor | 6 | ContentEditorComponentRenderer |
| Specialized Cell | 250+ | PassedCellRenderer, CompletionRenderer, GradeCellRenderer, TranslateCellRenderer |
| Other | 200+ | Curriculum, Portfolio, Badge, Lecture, FactSheet renderers |
| **Total** | **~540** |  |

## 35. Page Pattern: Info Page

**New in 21.1.0**

The info page of courses and implementations was redesigned in 21.1.0 (OO-8728). Template: `repository/ui/list/_content/info_page.html`. Styles: `.o_info_page` in `_repository.scss`. Library entry: [Layout & Containers, Info Page](component-library/layout.html#info-page).

```
<div class="o_info_page [o_{educationalType}_course] [o_info_page_member]">
  <div class="o_info_page_column_aside">
    <div class="o_info_page_item o_info_page_thumbnail">...</div>
    <div class="o_info_page_item o_info_page_get_started">...offers, start button...</div>
    <div class="o_info_page_item o_info_page_my_course">...FactSheet "My course"...</div>
    <div class="o_info_page_item o_info_page_events">...dates...</div>
  </div>
  <div class="o_info_page_column_main">
    <div class="o_info_page_item o_info_page_header">
      <div class="o_header">...o_meta, h2 title, o_header_actions, o_header_offers...
        <div class="o_info_page_qrcode">...</div>          <!-- print only -->
      </div>
    </div>
    <div class="o_info_page_item o_info_page_facts">...FactSheet...</div>
    <div class="o_info_page_item o_info_page_sections">...Sections...</div>
    <div class="o_info_page_item o_info_page_licence">...</div>
    <fieldset class="o_info_page_item o_info_page_rating"><legend>Rating</legend>...</fieldset>
  </div>
</div>
```

*Figure 8: The info page items sorted by `order` in the one-column layout (left) and placed in two columns on desktop (right). Orange items belong to the aside column. (diagram in the HTML version)*

- **Mobile (below `$screen-sm-min`):** one grid column, gap 20px. The two column wrappers get `display: contents`, so the items become grid children and `order` 1 to 10 sorts them.
- **Tablet (sm):** `grid-template-columns: 1fr auto`; the thumbnail (max 285px) sits next to the header.
- **Desktop (from `$screen-md-min`):** `grid-template-columns: 2fr 1fr`; each column wrapper is a flex column with gap 20px.
- **Print:** back to the one-column order, interactive parts hidden, `.o_info_page_qrcode` shown next to the header.
- **Building blocks:** the facts and "My course" are [Fact Sheets](#243-fact-sheet), the description is [Sections](#244-sections), "Leave course" is a ghost danger button with `o_fact_sheet_footer_full`, share is a dialog opener.

## 36. Accessibility

This chapter collects the accessibility mechanisms of the frontend layer. Markers show what changed in 21.1.0 and in 21.2.0.

### 36.1 Focus Management

**Changed in 21.2.0:** One rule in `o_ainvoke()` puts the focus back after a server redraw. It replaces `o_info.lastFormFocusEl` and the class `o_can_have_focus`, which are removed (OO-9603).

| Mechanism | Behaviour |
|---|---|
| Intentional focus move | `FormItem.setFocus()` and `Link.setFocus()` render `autofocus` or an inline `focus()`. Use them only when the focus must move to a new place. |
| Form focus (command 11) | The server sends command 11 with `formName`, `formItemId` and `validation`. `o_ffSetFocusArray()` tries each target with `o_ffSetFocus()`. Priority: 1. the first error field (`o_errorFieldSelector`) when `validation` is `true`; 2. the given `formItemId`; 3. weak: an error field without the flag, then `[autofocus]`. A weak candidate does not act when the response returns the focus to a dialog opener, or when the element that had the focus survives a redraw. When the redraw removed that element, the weak candidate wins over the ancestor fallback (for example the password field after the user name step of the login). Only command 11 selects the text of an input. Nothing happens while the focus is inside an open `<dialog>`. |
| Validation flag | `FormBasicController` sets `validation: true` on `EVNT_VALIDATION_NOK` and after `formInnerEvent()` when the source is a `FormLink` and the base `validateFormLogic()` ran in that event (for example a confirm link that validates the form). Inner events without a validation, and field changes that validate, keep the focus where it is. |
| Redraw rule | When command 2 replaces a component, `o_redrawFocusAnchor()` records the focused element (after a mouse click: the clicked element, see "Mouse opener"). At the end of the response, `o_restoreFocus(o_resolveFocusTarget(anchor))` puts the focus back, but only when the focus is on `body`, no dialog opens, no dialog opener got the focus back and no deferred focus is pending. The rule also covers a redraw that arrives with a later poll (for example after a download). |
| Fallback chain | `o_resolveFocusTarget()`: the same id, else the table row with the same `data-row-key` and the same slot, else the table, else the closest ancestor that survived the redraw and has a height (an empty container with 0 px is skipped). The ancestor gets a temporary `tabindex="-1"` (`o_focusableUntilBlur()`) and the focus moves there without scrolling, because a container is often taller than the window. The focus never falls back to `body`. |
| Busy dialog | While `#o_ajax_busy` is open, `o_applyFocus()` defers the focus of a visible, focusable element; `removeAjaxBusy()` applies it. Any other element is not deferred, so the next candidate gets its chance. |
| Mouse opener | Safari and Firefox do not focus a button or link on click. A `mousedown` listener in the capture phase records the clicked link, button, form control or `label.control` in `o_info.lastClickedEl`. `o_beforeserver()` keeps it as `o_info.focusBeforeServer`; `o_ainvoke()` reads this value once and uses it for the dialog stack and the redraw rule. |
| Scroll and focus | `o_scrollTopAndFocus()` scrolls to the top first, then sets the focus, so the page does not jump twice. A redraw with a scroll to the top restores the focus without scrolling. |
| Dialogs and callouts | `o_waitForVisibleThenFocusDialog()` waits until the new dialog is visible and focuses its first focusable element. **(Changed in 21.1.0)** Clipped (hidden) elements are skipped, so the focus no longer lands on the `sr-only` close button. |
| First field of a modal | **(Changed in 21.2.0)** `showModal()` puts the focus on the close link in the header of a new `dialog.modal`. `o_focusModalField()` moves it to the first usable `[autofocus]` field, else to the first text field, `select` or `textarea` of `.modal-body`. It skips disabled, read-only and clipped fields and fields that open a popup on focus (`.o_date_day`, `.tt-input`, `[role=combobox]`, `[aria-autocomplete]`). A box without such a field (confirmation) keeps the focus on the close link. Do not call `setFocus(true)` on the first field of a modal form. |
| Modal focus return | **(Changed in 21.2.0)** `GuiStackNiceImpl` sends `pushdialogfocus` when it pushes a modal dialog (also on the top modal layer) and `popdialogfocus` when it removes it, so the focus returns to the opener. `o_ainvoke()` takes as opener the given trigger id, else the trigger of a callout that closed in the same response (the modal takes over its focus anchor), else the element that had the focus before the request (`o_info.focusBeforeServer`). A modal controller does not send these commands itself. |
| Licence and image description | **(Changed in 21.2.0)** open in a callout (`CloseableCalloutWindowController`) instead of a Bootstrap popover, so the focus moves into the information and returns to the trigger | `LicenseInfoController`, `LicenseCellRenderer` |
| Focus return | `pushdialogfocus` / `popdialogfocus` keep a stack of focus anchors (`o_info.focusReturnStack`). After the close, `o_ainvoke()` resolves `o_info.pendingFocusReturn` with `o_resolveFocusTarget()` (same fallback chain as the redraw rule) and scrolls it into view only when needed (`o_scrollToElementIfInvisible()`). See [Callout Triggers and Focus](#161-callout-triggers-and-focus-a11y). |
| Dropdown return | An action in a Bootstrap dropdown returns the focus to the toggle (`hide.bs.dropdown`). A focus anchor of a menu item points to the toggle of its menu, except when a redraw replaces only a part inside the open menu. |
| Skip link | The first element of the page is `<a href="#o_main_container" class="sr-only">` "Skip to main content" (`fullwebapplayout.html`). |

*Figure 9: Focus after a server response: command 2 records the focused element, then command 11, the dialog return, the dialog open focus and the redraw rule run in this order; the dialog return and the redraw rule share the fallback chain (diagram in the HTML version)*

Order at the end of `o_ainvoke()`:

```
command 2   record the anchor of the focused element (first replaced component only)
1.          command 11: first error (validation), formItemId, weak candidates
2.          dialog return (pendingFocusReturn)
3.          focus into a newly opened dialog (pendingDialogFocus)
4.          redraw rule, only when the focus is on body
```

Rules for new code:

- Do not add focus opt-in classes or `onfocus` hooks. The redraw rule covers every focusable element.
- A focusable element needs a DOM id that stays the same across redraws. Give it an id in the renderer, and keep component objects when a controller rebuilds its toolbar (for example `RepositoryEntryRuntimeController.initToolbar()` reuses the status and role dropdowns).
- Do not send command 11 to restore the focus after a redraw. Use `setFocus()` only for an intentional move.

### 36.2 ARIA Patterns

| Pattern | Markup | Where |
|---|---|---|
| Modal dialog | `<dialog class="dialog modal" aria-modal="true" aria-labelledby="o_md_{id}">` | `CloseableModalController`, `DialogBoxController`, dirty form dialog |
| Dialog opener (callout trigger) | `role="button" aria-haspopup="dialog" aria-expanded` (+ `aria-controls` on object selection) | `Link`/`FormLink.setAriaDialogOpener()`, **(Changed in 21.1.0)** action columns, table tools, filters |
| Disclosure | toggle with `role="button"`, `aria-expanded`, `aria-controls`; body with Bootstrap `collapse` | [Form Section](#131-form-section) and [Sections](#244-sections) (**New in 21.1.0**), `InfoPanel`, assistance accordion, `FormExpandButton` |
| Switch | `button role="switch" aria-checked` | `FormToggle` (`o_button_toggle`) |
| Toggle button | `button role="checkbox" aria-checked`; the hidden text has `aria-hidden="true"` | scopes (`o_toggle_button o_scope_toggle`) |
| Tabs | `role="tablist"`, `role="tab" aria-selected`, `role="tabpanel"` | `TabbedPane` |
| Tree | `ul role="tree"`, `li role="treeitem" aria-selected` | `MenuTree` |
| Search | `div role="search"`, `input role="searchbox" aria-label` | [Search Element](#132-search-element) (**New in 21.1.0**) |
| Landmarks | `role="navigation" aria-label` on `#o_navbar_wrapper` and `#o_offcanvas_right`; **(Changed in 21.2.0)** `nav[aria-label]` on the breadcrumb and on the panel of the overview navigation | page layout, `BreadcrumbBarRenderer`, [Overview Navigation](#111-overview-navigation) |
| Current page | **(Changed in 21.2.0)** `span[aria-current=page]` for the last crumb | `BreadcrumbBarRenderer` |
| Disabled link button | **(Changed in 21.2.0)** a disabled link with an ARIA role (`Link.BUTTON*`, `setAriaRole`, `setAriaDialogOpener`) keeps `role`, gets `aria-disabled="true"` and keeps `aria-haspopup` and its `aria-label`; a disabled icon link without text keeps its title as `sr-only` text. Plain links get no `aria-disabled` | `LinkRenderer` |
| Slider | **(Changed in 21.2.0)** `span.ui-slider-handle[role=slider]` with `aria-valuemin`, `aria-valuemax`, `aria-valuenow`, `aria-valuetext`, `aria-orientation` | `SliderElementRenderer`, rubric of the evaluation form |
| Progress | **(Changed in 21.2.0)** one segment: `role="progressbar"` with `aria-valuenow` and `aria-valuetext`; several segments or markers: `role="img"` with a name from the segments | [Progress Bar](#2510-progress-bar) |
| Sortable column header | **(Changed in 21.2.0)** `button.o_orderby` with `aria-label` "{header}, Ascending"; `th[aria-sort]` on the first sort key | `FlexiTableClassicRenderer` |
| Group of fields | **(New in 21.2.0)** `div[role=group][aria-labelledby]` per row of a repeatable field group; the time fields of a date field | [Repeatable Field Group](#133-repeatable-field-group), `JSDateChooserRenderer` |
| Invalid field | **(Changed in 21.2.0)** `aria-invalid="true"` on a text field with an error | `TextElementRenderer` |
| Images | user initials `role="img" aria-label="{name}"`; AI pulse SVG `role="img" aria-label="OpenOlat AI"`; decorative icons `aria-hidden="true"` | portraits, AI UI, all `o_icon` in links |

### 36.3 Live Regions

- **Status:** AI job overlays and messages use `role="status"` (question generation overlay `o_ai_questions_overlay` and essay correction overlay also `aria-live="polite"`).
- **Announcements:** the dashboard edit mode writes into `#o_dashboard_edit_live` (`sr-only`, `aria-live="polite" aria-atomic="true"`).
- **Errors:** the AI correction error box uses `role="alert"`.
- **Progress:** the AJAX busy dialog `#o_ajax_busy` contains a `role="progressbar"` with `aria-valuenow`, updated by `functions.js`.
- **Gap:** the info messages of `showInfoBox()` are prepended to the topmost open modal dialog or to `#o_messages`. Neither is a live region. Screen readers do not announce them.

### 36.4 Keyboard Patterns

| Key | Behaviour |
|---|---|
| Enter / Space on `role="button"` links | `triggerClick(event, enter, space)` prevents the default action and clicks the element. `LinkRenderer` adds it for form links and links with the button role; Enter on a link inside a form never submits the form. |
| Escape | `o_doEscapeDispatch()` closes the top layer: lightbox, then the last layered panel, callout or modal (its close button). Ignored in selects and in the date picker. |
| Enter / Escape in search fields | Enter searches by AJAX instead of submitting the form; in the typeahead variant Escape resets (**New in 21.1.0**). |
| Enter / Space on section headers | Toggles the section (**New in 21.1.0**). |
| Space / Enter in the icon selector | Selects the entry and closes the dropdown. **(Changed in 21.2.0)** One `keydown` handler with `preventDefault()`: Enter no longer submits the surrounding form. |
| Colour picker | **(Changed in 21.2.0)** Enter, Space, Arrow Down or Arrow Up on the button opens the callout; the selected entry (else the first) has the focus. List: Arrow Down / Arrow Up, Home / End move, Enter / Space pick. Grid: WAI-ARIA grid (arrows, Home / End, Ctrl+Home / Ctrl+End, Page Up / Page Down, Enter / Space pick), Tab reaches the button "no colour" (Enter / Space). Escape and a click outside close without a change; the focus returns to the button. |
| Enter / Space / Arrow Down / Arrow Up on a dropdown toggle | Opens the menu. When a key opened it, the focus moves to the first item (Arrow Up: the last item). |
| Escape in a dropdown | Closes the menu and returns the focus to the toggle, also when the focus is in a field of the menu. |
| Tab in a dropdown | Closes the menu when the focus leaves it; in a `role="menu"` menu the focus moves on from the toggle. |
| Escape in the overview navigation | **(New in 21.2.0)** On small screens Escape closes the open menu and returns the focus to the button `o_overview_nav_menu`. |
| Enter on a button of the URL field | Activates the copy or QR code button; the event does not reach the form, so the form is not submitted. |
| Arrow keys on a slider handle | jQuery UI slider; **(Changed in 21.2.0)** the handle updates `aria-valuenow` and `aria-valuetext`. |

### 36.5 A11y Helpers in the JS Layer

| Function / command | Purpose |
|---|---|
| `o_ffSetFocus()`, `o_ffSetFocusArray()` | Form focus (command 11): error field, `formItemId`, `[autofocus]` |
| `o_redrawFocusAnchor()` | Records the focused element when command 2 replaces its component (**Changed in 21.2.0**) |
| `o_focusAnchor()`, `o_resolveFocusAnchor()` | Anchor of an element (id, ancestor ids, table, row key, slot) and its lookup after a table reload |
| `o_resolveFocusTarget()` | Anchor lookup with the fallback to the closest surviving ancestor, never `body` (**Changed in 21.2.0**) |
| `o_restoreFocus()` | Puts the focus back without selecting the text; keeps the caret when the value did not change (**Changed in 21.2.0**) |
| `o_applyFocus()` | Focuses an element, defers it while the busy dialog is open, reports success; when the focus succeeded, a second attempt after the next tick keeps it against typeahead.js (**Changed in 21.2.0**) |
| `o_waitForVisibleThenFocusDialog()` | Initial focus in dialogs and callouts |
| `pushdialogfocus`, `popdialogfocus` | Focus return to the trigger |
| `setattribute` | Change one attribute (e.g. `aria-expanded`) without re-render |
| `o_scrollToElementIfInvisible()` | Scroll only when needed, also inside modal content |
| `triggerClick()` | Keyboard activation for link buttons |
| `o_doEscapeDispatch()` | Escape closes the top layer |
| section handler (`click.oSection keydown.oSection`) | Disclosure state for `.o_section_toggle` (**New in 21.1.0**) |

### 36.6 A11y Rules of the Theme

- **Contrast:** `o-a11y-color()` in `_functions.scss` adjusts text colours to 4.5:1 against their background (see [Accessibility Functions](#6-accessibility-functions)).
- **Screen-reader text:** `.sr-only` is forced to black on white (`_accessibility.scss`, not in `content.css`) so contrast checkers do not report it; templates use `$r.screenreaderOnly("text")`.
- **Visible focus:** one focus ring for every control, see the focus ring below.
- **Reduced motion:** `prefers-reduced-motion` rules in 10 modules, for example ghost button transitions (`_helpers.scss`), the AI pulse (all animation off) and the wavy AI marks (solid).
- **Icons:** icon fonts are decorative; links render them with `aria-hidden="true"` and put the text in a `span` or `sr-only` span.

**Focus ring (OO-10043).** Every control shows the same ring on `:focus-visible`: `outline: 2px solid var(--o-focus); outline-offset: 2px`. The gap of 2px shows the background around the control, so the ring needs 3:1 on that background (contrast pair `focus` on `bg`). A mouse click on a button, a link or a checkbox shows no ring. A text field shows the ring also after a click (the browser rule of `:focus-visible`).

- Colour: the token `focus`, base colour `$o-focus-color` (`_config.scss`). Default: `$brand-primary` adjusted with `o-a11y-color()` to 3:1 on the darkest of `$body-bg`, `$panel-default-heading-bg` and `$table-bg-accent` (page, panel heading, striped table row), as 8-bit colour (`o-color-round()`). A theme that sets `$input-border-focus` keeps that colour (`_config_bootstrap.scss` declares `$input-border-focus: null !default` before the Bootstrap defaults and sets `$o-focus-color-from-input-border: $input-border-focus != null`). A value that the theme sets for `$o-focus-color` or `$input-border-focus` is not adjusted. Light `#2E6BBF` (5.29:1 on white, 5.06:1 on `neutral-25`), openolat `#126365` (7.00:1 and 6.70:1). `$input-border-focus` keeps its value, the radio cards read it.
- Mixins (`modules/_focus.scss`, forwarded by `light/config` after the Bootstrap mixins): `o-focus-ring($offset, $color)`, `o-focus-ring-inset($color)` (offset minus the ring width), `o-focus-ring-on-fill` (`currentColor`, offset minus twice the ring width). `tab-focus` and `form-control-focus` replace the Bootstrap mixins: the Bootstrap rules of links, buttons, checkboxes, radios, file inputs and `.form-control` set `outline: 0` on `:focus` and the ring on `:focus-visible`. A focused form field has the border `var(--o-focus)`, no halo and no glow (`.form-control`, TinyMCE dialog fields, QTI text entry, file chooser, table search, autocomplete menu, formula field).
- Fallback: `:where(:focus-visible)` in `_accessibility.scss` gives the ring to every other focusable element. Its specificity is 0, so a rule that sets an outline wins, as over the ring of the browser.
- Width and gap: `$o-focus-ring-width` (2px), `$o-focus-ring-offset` (2px).
- Navigation bar and footer: the tokens `navbar-focus` and `footer-focus` are the focus colour when it has 3:1 on the navigation bar (footer), else the link colour of the navigation bar (footer), adjusted to 3:1 (`o-contrast-hover()`, `o-a11y-color()`). The dropdown menus of the navigation bar keep `focus`.
- New code: no own focus style. A control that touches its neighbours or that a container with `overflow: hidden` cuts gets `@include o-focus-ring-inset;` in a rule with `:focus:focus-visible`; on a fill in the colour of the ring `@include o-focus-ring-on-fill;`.

| Controls | Ring | Reason |
|---|---|---|
| Button groups with two buttons or more (`.btn-group:has(...)`), `.btn-group-vertical`, segments (`.o_segments .btn`) | inset | the buttons touch (margin -1px) |
| Input groups (`.input-group .form-control`, `.input-group-btn > .btn`) | inset | the field and its buttons touch |
| Pills and table filters (`.nav-pills > li > a`), tabs (`.nav-tabs > li > a`) | inset | pills are 2px apart; tabs touch each other and the line below them |
| Pagination (`.pagination > li > a`, `> span`) | inset | the items touch |
| Dropdown menu items (`.dropdown-menu > li > a`) | inset | the item has the full width of the menu, and the menu can scroll |
| Checkbox button group (`.o_checkbox_button_group > div:has(input:focus-visible)`) | inset, on the item | the radio is invisible; the items touch |
| Navigation bar items and logo (`.o_navbar .o_navbar-nav > li > a`, `.o_navbar-brand`) | inset, `navbar-focus` | the top edge of the window cuts the ring; the items touch |
| Course list entry (`.o_repo_entry_list_item a, button`) | inset | image, title and access area cut their content (`overflow: hidden`) |
| Curriculum implementation row (`.o_row_implementation a, button`) | inset | the row cuts its content |
| Custom table row link (`.o_row_link`) | inset | the link is the full row: the rows touch, a scrolling table body cuts the ring |
| Tree entry (`.o_tree li > div:has(> .o_tree_link > a:focus-visible)`, course menu, course editor, administration and the other menu trees) | inset, on the row, `tree-focus` | the ring marks the full-width row of the level, not the text; the tree cuts its content (`overflow: hidden`); the link has no ring of its own (`@supports selector(:has(a))`, a browser without `:has()` keeps the ring of the link); the opener keeps its ring outside its icon in `tree-focus` |
| A fill in the colour of the ring in these groups: `.btn-primary`, `.btn.active`, `.nav-pills > li.active > a`, `.o_filter_active`, `.o_filter_open`, `.pagination > .active`, `.dropdown-menu > .active > a`, start and book button of the course list | `currentColor`, offset -4px (`o-focus-ring-on-fill`) | an inset ring in the colour of the fill has 1:1; the text colour of the fill has 4.5:1 (contrast pairs); at -4px the fill shows on both sides of the ring |
| Radio card (`.o_radio_cards label input:focus-visible ~ .o_radio_card`) | with the gap, on the card | the card is the control; the radio or checkbox inside it shows no ring |
| File chooser (`.o_realchooser:focus-visible + .o_fakechooser`, `+ .o_dnd .btn`) | on the visible field or button | the chooser input is invisible |
| Formula field (`math-field:focus`, `:focus-within`) | ring also after a click | a text field; the focus is in the shadow tree of the field |

### 36.7 Known Gaps (verified 2026-09-25, updated 2026-12-08)

- Only text fields (`TextElementRenderer`) have `aria-invalid` and link the error text with `aria-describedby`. Other error fields (selects, checkboxes, date fields) have neither.
- An element without a stable id falls back to the closest surviving ancestor. Example: after a stack panel pop (assessment form "Zwischenspeichern") the focus goes to the stack panel container.
- `#o_messages` info boxes are not announced (no live region).
- AI essay marks carry the meaning by colour and `title` only.
- Question pool AI overlay: the classes `o_ai_questions_overlay` and `o_ai_questions_generating` have no rule in the light theme.

## 37. Migration Reference

**New in 21.2.0**

This chapter lists what a client theme must change for the colour system of chapter 26 (OO-9989, OO-10042, OO-9994, OO-10043, OO-9993). Each row names a removed or changed variable or token, its replacement and the result of the compile when a theme still sets the old name.

Two general rules apply:

- An override in `$o-tokens` with a token name that does not exist stops the compile with the message "unknown token".
- A Sass variable that the theme config sets and that no file reads has no effect. The compile gives no warning.
- In the configuration map of a theme on the Sass module system (chapter 7), two kinds of names stop the compile with "This variable was not declared with !default in the @used module": a name that `light/config` does not declare, and the 7 values that `light/config` calculates (chapter 4). Delete it. The first kind applies to the removed variables of the table below with "no effect". The removed variables of `_config_removed.scss` (the shorthand borders, `$o-cn-style-border`) are declared and give the warning of the table.

| Removed or changed | Replacement | Compile when a theme still sets it |
|---|---|---|
| `@import "light/theme"` (also `light/content`, `light/email`, `light/styles/*`, `openolat/*`) and global variables in the theme config | the Sass module system: the config `@forward "light/config" with (...)`, the rules in a mixin, `theme.scss` with `@use "light/modules" as *`, `@include o-theme` and the mixin of the theme (chapter 7, `themes.README`) | compiles with the same CSS; Dart Sass deprecation warnings of the theme's own files |
| a global variable that an `@import` theme config sets before `@import "openolat/theme"` (also `openolat/content`, `openolat/email`) | none: the value configures `openolat/_openolat_config.scss` (all values `!default`) | the value of the theme wins over the openolat value; up to 21.1 the openolat value replaced it |
| `darken()` and `lighten()` on a colour value | `o-darker()` and `o-lighter()`, same result; a config loads them with `@use "light/functions_lightness" as *` | compiles; Dart Sass deprecation warning |
| `$o-labeled-*` variables and the placeholders `%o_labeled_<colour>` | the status classes `o_labeled o_state_<state>` and the map `$o-states` ([Semantic States](#262-semantic-states)); a label without a status class reads the `labeled-*` tokens | a variable has no effect; an `@extend` of a removed placeholder stops the compile |
| 226 colour variables of `_config.scss` that no rule read | none | no effect |
| 79 colour variables of Bootstrap that no rule and no token reads (OO-10161), listed below the table | none: the state classes read the state tokens, the other classes have no colour any more | a config on the module system stops the compile ("not declared with !default"): delete the variable; an `@import` config: no effect |
| the colour declarations of the Bootstrap classes `.navbar-default`, `.navbar-inverse`, `.bg-primary`, `.page-header`, `.panel-primary`, `.nav-divider`, the justified tabs, `.list-group-item-text` and `.list-group-item-heading` | OpenOLAT does not use these classes; a theme that uses one writes the colours in its own rules with tokens | no message, the class has no colour |
| a Bootstrap colour variable of a Bootstrap rule (`$panel-footer-bg`, `$well-bg`, `$list-group-border`, `$label-default-bg`, ...) | none: the variable is the default of a component token (26.5, **Bootstrap components**); `$o-tokens` sets the token | compiles, the value reaches the rule through the token |
| `$brand-success` as the fill of the done icon of the to-do mail (`email.css`) | `$o-email-todo-done-bg` (default `#5cb85c`) and `$o-email-todo-done-color` (default `#fff`) | `$brand-success` has no effect on `email.css` |
| `$brand-success`, `$brand-info`, `$brand-warning`, `$brand-danger`, `$state-{success,info,warning,danger}-{text,bg,border}` | `$o-palette` (the colour of a hue), `$o-states` (the hue of a state) or `$o-tokens` (one token), e.g. `$o-tokens: ("state-danger-bg": "red-600")`; the variables feed only the own rules of the theme | a value other than the light default gives one warning for `theme.css` and one for `content.css`; `$o-legacy-color-warning: false;` hides it |
| the gradients of the realistic style (`styles/_realistic.scss`), computed from `$btn-*-bg`, `$brand-*`, `$state-*`, `$alert-*`, `$navbar-default-bg` and `$o-toolbar-*-color` | a soft depth over the token fills: a blurred light at the top and shade at the bottom, faint shadows in the token `shadow-color`, a slight black layer under a light text, rounder button corners; the fill colour with `$o-tokens`, the depth with `$o-realistic-radius` (6px), `$o-realistic-highlight` (0.28), `$o-realistic-edge` (0.12), `$o-realistic-body-top` (0.07), `$o-realistic-body-bottom` (0.11), `$o-realistic-elevation-1`, `-2`, `-3`, `$o-realistic-pressed`, `$o-realistic-sunken` and `$o-realistic-border-blend` (true: a button with a coloured fill has a transparent border, the default button keeps its border); an element with dark text, the ghost button and the light buttons have the flat fill; the mixin `btn-styles($color)` gives an own rule with a literal colour the same depth | no message, the old values have no effect on the style |
| `$o-table-link-color`, `$o-toolbar-breadcrumb-link-color`, `$o-forum-message-header-author-color`, `$o-forum-message-footer-attachment-color` | the tokens `table-link`, `toolbar-breadcrumb-link`, `forum-message-header-author` (default `link-subtle`) and `forum-message-footer-attachment` (default `forum-message-header-author`), set with `$o-tokens` | no effect |
| `$o-cn-style-border` | `$o-cn-style-border-line-width`, `$o-cn-style-border-line-style` and the token `course-style-border` | one warning per stylesheet, the value has no effect |
| the shorthand border variables `$o-card-border`, `$o-widget-border`, `$o-fact-sheet-border`, `$o-fact-sheet-separator-border`, `$o-dashboard-widget-border`, `$o-table-details-container-border`, `$o-activity-add-border`, `$o-activity-modify-border`, `$o-activity-remove-border`, `$o-repo-info-border`, `$o-repo-info-separator-border`, `$o-editor-layout-inner-h-border`, `$o-editor-layout-inner-v-border`, `$o-icon-panel-border`, `$o-indicator-separator-border`, `$o-curriculum-widget-border`, `$o-curriculum-widget-card-border`, `$o-lp-border`, `$o-user-info-border`, `$o-user-info-divider-border`, `$o-user-info-profile-border`, `$o-user-info-portrait-border`, `$o-panel-authentication-border`, `$o-folder-row-thumbnail-image-border`, `$o-swiper-button-border` | `$o-{name}-width`, `$o-{name}-style` and the colour token `{name}` without `o-`, e.g. `$o-card-border-width`, `$o-card-border-style` and `card-border` | one warning per stylesheet, the value has no effect |
| `$o-empty-border-color` | `$o-empty-border-width`, `$o-empty-border-style`, token `empty-border` | one warning per stylesheet, the value has no effect |
| `$o-assessment-inspection-border-color` | `$o-assessment-inspection-border-width`, `-style`, token `assessment-inspection-border` | one warning per stylesheet, the value has no effect |
| `$o-hs-podium-border` | `$o-hs-podium-border-width`, `-style`, token `highscore-podium-border` | one warning per stylesheet, the value has no effect |
| `$o-users-portrait-img-border` | `$o-user-info-portrait-border-width`, `-style`, token `user-info-portrait-border` | one warning per stylesheet, the value has no effect |
| `$o-step-border` | `$o-step-border-line-width`, `$o-step-border-line-style`, token `step-border` | one warning per stylesheet, the value has no effect |
| `$o-ac-ba-border` | `$o-ac-ba-border-width`, `-style`, token `ac-billing-address-border` | one warning per stylesheet, the value has no effect |
| `$o-tb-details-separator-border-bottom` | `$o-tb-details-separator-border-bottom-width`, `-style`, token `topicbroker-details-separator-border` | one warning per stylesheet, the value has no effect |
| `$o-tb-topic-card-title-abbr-border` | `$o-tb-topic-card-title-abbr-border-width`, `-style`, token `topicbroker-title-abbr-border` | one warning per stylesheet, the value has no effect |
| `$o-tb-topic-placeholder-title-abbr-border` | `$o-tb-topic-placeholder-title-abbr-border-width`, `-style`, token `topicbroker-placeholder-title-abbr-border` | one warning per stylesheet, the value has no effect |
| `$o-coursesite-rowelem-hover-box-shadow` and the token `coursesite-row-hover` (OO-10087: a row of the course list, the catalog and the coaching tool under the pointer) | the fill `coursesite-row-hover-bg` (default `$o-coursesite-rowelem-hover-bg`: the subtle hover fill `bg-hover-subtle`, step 50 of the focus colour, lighter than the hover fill of a table row) reaches `$o-coursesite-rowelem-hover-bleed` (default 15px) beyond the row on the left and the right, with the corners `$o-coursesite-rowelem-hover-border-radius` (default 12px); the lines above and below the row disappear; `$o-coursesite-rowelem-hover-visual-transform` (default `scale(1.05)`, at most 5%) zooms the image inside its frame, the frame keeps its size | `$o-coursesite-rowelem-hover-box-shadow`: a config on the module system stops the compile ("not declared with !default"): delete the variable; an `@import` config: no effect. `coursesite-row-hover` in `$o-tokens`: the compile stops ("unknown token") |
| `$o-tb-weighting-grid-border` | `$o-tb-weighting-grid-border-width`, `-style`, token `topicbroker-weighting-grid-border` | one warning per stylesheet, the value has no effect |
| `$o-hs-position-title-color` (stays valid) | `$o-hs-position-title-gradient: false` and the token `highscore-position-title` | one warning per stylesheet, the value is used as it is |
| `$o-login-border` (stays valid) | `$o-login-border-width`, `$o-login-border-style` and `$o-login-border-color` or the token `login-border` | one warning per stylesheet, the value is used as it is |
| the colour variable and the token of the login link in the guest navigation bar (names in `themes.README`) | the login link is a primary button with the tokens `navbar-login-bg`, `navbar-login-fg` and `navbar-login-border`; their default is the primary button (`btn-primary-*` tokens) | the variable has no effect; the token in `$o-tokens` stops the compile ("unknown token") |
| the text token of the slot name in the page editor | none, the rule is removed | the token in `$o-tokens` stops the compile ("unknown token") |
| `$o-curriculum-widget-template-label-border` | none, the template label of a curriculum widget has no border | no effect |
| own rules of the theme on `#o_navbar_tools_permanent > li > a` | exclude the login item, e.g. `> li:not(#o_navbar_login) > a`: the id selector wins over the button rules | the rule also styles the login button |
| `none`, `inherit`, an invalid colour (`#efefefe`) or a value with `!important` in `$o-navbar-border-color`, `$o-tree-bg`, `$o-tree-link-bg`, `$o-tree-link-active-bg`, `$o-main-center-bg`, `$o-main-right-bg`, `$o-content-link-hover-color` or `$o-footer-default-link-hover-color` | `transparent` or a colour. The variables feed the tokens `navbar-border`, `tree-bg`, `tree-link-bg`, `tree-link-active-bg`, `main-center-bg`, `main-right-bg`, `content-link-hover` and `footer-link-hover`; the core default of the tree and main column variables is `transparent` | the compile stops ("the token 'navbar-border' needs a colour, got 'none'") |
| own rules of the theme on the navigation bar of the login page (`#o_body.o_dmz .o_navbar`: `background-color`, `border-bottom`; `#o_body.o_dmz .o_navbar-nav > li > a`: `color`) | the tokens `login-navbar-bg`, `login-navbar-border`, `login-navbar-link` (from 768px, default: the tokens of the navigation bar) and `$o-login-navbar-border-width` (default 1px), e.g. `$o-login-navbar-border-width: 7px; $o-tokens: ("login-navbar-bg": "white", "login-navbar-border": "orange-500");` | no message, the own rule wins over the token rules |
| own rules of the theme for a bar under the active site or tab (`border-bottom` on `li.active` of `.o_navbar_sites`, `.o_navbar_tabs`, `#o_navbar_more`; `border-left` in the "More" dropdown) | `$o-navbar-tab-indicator-width` (default 0: no bar) and the token `navbar-tab-indicator` (default `primary`), e.g. `$o-navbar-tab-indicator-width: 3px; $o-tokens: ("navbar-tab-indicator": "orange-500");`. The bar is an inset shadow: delete the padding that made room for the border | no message, the own rule stays |
| own rule of the theme on `#o_footer_wrapper` (`border-top`) | `$o-footer-border-width` (default 0: no border) and the token `footer-border` (default `border-subtle`) | no message, the own rule wins |
| own `box-shadow` of the theme below the navigation bar | no token: keep the rule and write the colour with the shadow token, e.g. `box-shadow: 0 1px 5px color-mix(in srgb, var(--o-shadow-color) 10%, transparent)` | no effect |
| the 16 tokens of the coloured content tables: `content-table-blue-bg`, `content-table-blue-{border,stripe-bg,header-bg}`, `box-{note,success,warning,error}-table-{border,stripe-bg,header-bg}` | the table styles `b_{key}` read the swatch roles of their key, `$o-content-table-roles` in `_config.scss` (cells `soft-bg`, header `light-bg`, lines `soft-border`); change the roles or `$o-palette` | the token in `$o-tokens` stops the compile ("unknown token") |
| `$o-palette-bright` (the hues with a solid fill at step 400) and the second argument of `o-palette-swatches()` | one rule for all hues: `$o-palette-variant-steps` (soft 50, light 200, tint 300, solid 500, dark 700) and `$o-palette-variant-steps-of-hue` (the exception yellow) | the variable has no effect; a call of `o-palette-swatches()` with two arguments stops the compile |
| `o-swatch-alias-on-white()` | `o-swatch-on-white($hue, $variant)` | Sass does not know the function: it writes the call into the CSS as text, or the compile stops where a colour function reads the value |
| own rules of the theme on `o_proj_avatar_*`, `o_user_initials_*` (except `o_user_initials_grey`), `o_cal_{yellow,orange,red,blue,lime,green}` and the predefined categories `o_colcat_{dark_blue,light_blue,purple,red,orange,yellow,light_green,dark_green}` | the swatch classes `o_swatch_{key}`: the upgrade to 21.2 writes keys of set M (categories: `o_swatch_{key}`) into the database columns of these values | no message, the rule matches no element |
| `$o-swatch-alias-keys-category`, `o-swatch-alias-color("o_colcat_dark_blue")` and the other predefined categories | `o-swatch-color($hue, "bg")`, e.g. `o-swatch-color("blue", "bg")`; `$o-cn-style-cat-*-color` keep their names and read the solid swatch | the map has no effect; `o-swatch-alias-color()` stops the compile ("unknown legacy class") |

The 79 removed Bootstrap colour variables (OO-10161): `$abbr-border-color`, `$alert-danger-bg`, `$alert-danger-border`, `$alert-danger-text`, `$alert-info-bg`, `$alert-info-border`, `$alert-info-text`, `$alert-success-bg`, `$alert-success-border`, `$alert-success-text`, `$alert-warning-bg`, `$alert-warning-border`, `$alert-warning-text`, `$btn-danger-bg`, `$btn-danger-border`, `$btn-danger-color`, `$btn-info-bg`, `$btn-info-border`, `$btn-info-color`, `$btn-success-bg`, `$btn-success-border`, `$btn-success-color`, `$btn-warning-bg`, `$btn-warning-border`, `$carousel-caption-color`, `$carousel-control-color`, `$carousel-indicator-active-bg`, `$carousel-indicator-border-color`, `$code-bg`, `$code-color`, `$dropdown-caret-color`, `$dropdown-fallback-border`, `$gray-darker`, `$label-danger-bg`, `$label-info-bg`, `$label-success-bg`, `$label-warning-bg`, `$list-group-active-text-color`, `$list-group-disabled-text-color`, `$list-group-link-heading-color`, `$modal-content-fallback-border-color`, `$nav-tabs-justified-active-link-border-color`, `$nav-tabs-justified-link-border-color`, `$navbar-inverse-brand-color`, `$navbar-inverse-brand-hover-bg`, `$navbar-inverse-brand-hover-color`, `$navbar-inverse-color`, `$navbar-inverse-link-color`, `$navbar-inverse-link-disabled-bg`, `$navbar-inverse-link-disabled-color`, `$navbar-inverse-toggle-border-color`, `$navbar-inverse-toggle-hover-bg`, `$navbar-inverse-toggle-icon-bar-bg`, `$page-header-border-color`, `$pager-active-bg`, `$pager-active-color`, `$pager-bg`, `$pager-border`, `$pagination-hover-color`, `$panel-danger-border`, `$panel-danger-heading-bg`, `$panel-danger-text`, `$panel-info-border`, `$panel-info-heading-bg`, `$panel-info-text`, `$panel-primary-border`, `$panel-primary-heading-bg`, `$panel-primary-text`, `$panel-success-border`, `$panel-success-heading-bg`, `$panel-success-text`, `$panel-warning-border`, `$panel-warning-heading-bg`, `$panel-warning-text`, `$popover-arrow-outer-fallback-color`, `$progress-bar-danger-bg`, `$progress-bar-info-bg`, `$progress-bar-success-bg`, `$progress-bar-warning-bg`.

### 37.1 Contrast Check of a Theme

**New in 21.2.0**

The core gives default colours and compile checks. It does not choose a colour for a client theme. Where a default does not fit the colours of the theme, the theme sets the token in `$o-tokens` or the Sass variable to a plain colour (literal value, palette step, colour variable of the theme). A client theme does not calculate a colour with a Sass function, a mixin or `@if`. The examples are in `themes.README`, section "Checking the contrast of a theme".

The compile checks:

- the palette, the theme colours and every pair of a token that `$o-tokens` sets (`$o-contrast-check`, 26.5);
- the text and the link of the content on the table styles `b_{key}` and on white (4.5:1): one warning per content colour, the compile continues (26.5);
- the text of `btn-primary`, `chelp`, `tag-selection-selected`, `coursesite-start`, `navbar-login` and `btn-dirty` on the hover and the pressed fill (`o-token-state-text-check()`, `modules/_tokens.scss`): the compile stops when the text has its ratio on the fill but not on a state fill. The hover and pressed fills of these 6 buttons get lighter when the text is darker than the fill and the fill is not white, else darker (`o-token-state-lighter()`, read on the tokens after the overrides).

The compile does not check a Sass value of the theme config (`$btn-primary-color: #fff`, `$text-color`, `$link-color`, `$o-navbar-color`, `$o-focus-color`), the edge of the login button against `navbar-bg`, and a grey `text` on `bg-selected` and `bg-hover`.

| Problem | Ratio | Fix | Compile stops |
|---|---|---|---|
| Login button on a navbar in or near the primary colour | edge 3:1 on `navbar-bg`, text 4.5:1 | `navbar-login-bg`, `navbar-login-fg`, `navbar-login-border` in `$o-tokens`: `"white"` with `"navbar-bg"` (the navbar colour has 4.5:1 on `neutral-250`), `"white"` with `"neutral-900"`, or `"neutral-900"` with `"white"` (light navbar) | text yes, edge no |
| Light primary colour | 4.5:1 | keep the dark defaults of `$btn-primary-color`, `$component-active-color` (active entry of a dropdown, a list group and the nav pills), `$pagination-active-color` and `$progress-bar-color`: white, or the colour with 4.5:1 on the fill (`o-a11y-color()`, `_config_bootstrap.scss`); for white text a darker `$btn-primary-bg`; a darker `$link-color` | no |
| Own fill of the course start button (`$o-coursesite-start-bg`) | 4.5:1 | keep the default of `$o-coursesite-start-color`: on the primary fill the text of the primary button, on an own fill white, or a dark text when white has less than 4.5:1 (as `$btn-primary-color`) | no |
| Black primary colour | state visible | `primary-hover`, `btn-primary-border-hover`, `table-filter-fg-hover`: `"neutral-800"`; `table-filter-fg-active`: `"neutral-700"` | no |
| Grey body text | 4.5:1 on `bg`, `bg-subtle`, `bg-selected`, `bg-hover` | `#595959` or darker; up to about `#6B6B6B` with `$o-selection-step: 100` and `$o-selection-hover-step: 50` | no |
| Navbar text and tools set in the config | 4.5:1 on `navbar-bg` | delete `$o-navbar-color` and `$o-navbar-tools-permanent-color` | no |
| Navbar links on a coloured navbar | 4.5:1 on `navbar-bg` | `$o-navbar-bg` as Sass value; `navbar-link`, `navbar-link-hover`, `navbar-brand`, `navbar-link-active`, `navbar-link-active-bg` in `$o-tokens`; not `"navbar-bg": "primary"` (`navbar-tab-close` follows the Sass value) | for `$o-tokens` |
| Own rules reach the login button | | `> li:not(#o_navbar_login) > a` (table above) | no |
| Focus colour set in the config | 3:1 on `bg` and `bg-subtle` | keep the default (36.6) or check the value | no |
| Filter tabs | 4.5:1 on `bg` | `segments-tab-link` in `$o-tokens` | for `$o-tokens` |
| Old colours of status labels and icons | | delete the rules on status classes and the old state variables; `$o-states` or `$o-tokens` | warning (table above) |
| Fill token as text colour in own rules | 4.5:1 | `primary-text`, `state-{state}-text`, not `primary`, `state-{state}-bg` | no |
