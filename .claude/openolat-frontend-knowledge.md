# OpenOlat Frontend Knowledge Base

> Compressed reference for developers working with the OpenOlat CSS/SASS framework and frontend rendering.
> For full documentation see `doc/openolat-frontend.md` and `doc/openolat-frontend.html`.
> The md and html references have the same 37 chapters: 11.1 overview navigation, 13.1 form section, 13.2 search element, 13.3 repeatable field group, 13.4 URL field, 16.1 callout a11y, 24.3 fact sheet, 24.4 sections, 25.10 progress bar, 25.11 empty state, 26 colour system, 35 info page pattern, 36 accessibility, 37 migration reference.
> State: release 21.2.0 (2026-12-08), 21.3.0 changes so far (2026-12-17). `**New in 21.3.0:**` marks changes on the 21.3 code line (master); `**New in 21.2.0:**` / `**Changed in 21.2.0:**` mark changes of 21.2.0; the 21.1.0 markers stay; changes shipped in a 21.0.x or 21.1.x update have no marker.

## 1. Technology Stack

- **Bootstrap 3.4.1** (SASS version): CSS foundation (grid, buttons, forms, navs, modals)
- **Font Awesome 6.7.2**: icons via `o_icon` base class + `o_icon_{name}` or `fa-{name}`
- **jQuery 3.7.1**: DOM manipulation, AJAX
- **Apache Velocity**: server-side HTML templating (`.html` files in `_content/`)
- **Java ComponentRenderers** (~540 classes): programmatic HTML generation
- **Custom SASS** (~120 modules): OpenOlat-specific styling, rules in mixins `o-rules-{module}`
- **Dart Sass >= 1.97.1**: compilation via `compiletheme.sh`; Sass module system (`@use`, `@forward`, OO-9995)
- **TinyMCE 6.8.6** (folder `js/tinymce4/`): rich text editing
- **FullCalendar 6.1.15**: calendar widget
- **Vanilla JS Datepicker 1.3.4** (`js/datepicker/`): date picker
- **jQuery UI 1.13.2**: dialog, drag and drop, resize, slider
- **Milkdown 7.23.0** (`js/milkdown`, bundle `@frentix/oomilkdown`, exact versions, **Changed in 21.2.0**): Markdown editor; **Paella** (`paella-core` ^1.50.6, `js/paella/oopaella`): video player; **qrcodejs** (loaded by `o_QRCode()`)
- **typeahead.js**: autocompletion (`tt-*`)
- **D3.js 7.9.0**: charts via jQuery plugins in `js/jquery/openolat/` (no Chart.js)
- **Leaflet 1.9.4**: maps (room management)
- **MathLive**: math input

No client-side framework (no React/Angular/Vue). All state lives on the server.

## 2. Theme Architecture

### Directory Layout
```
src/main/webapp/static/
  bootstrap/                    # Bootstrap 3.4.1 SASS partials
  themes/
    compiletheme.sh             # Compile script
    light/                      # BASE THEME (never modify directly)
      theme.scss                # Entry: @use "modules" as *; @include o-theme
      content.scss              # iFrame content styles: @include o-content
      email.scss                # Email notification styles: @include o-email
      oo-docs.scss              # Icons only → oo-docs.css for the user manual
      _config.scss              # Public module light/config: forwards all variables, functions, mixins
      _variables.scss           # All variables and functions in definition order
      _config_base.scss         # Variables 1/3: Bootstrap values on the neutral scale, $brand-primary, $o-tokens
      _config_bootstrap.scss    # Variables 2/3: Bootstrap values on the brand ramp, focus, selection
      _config_modules.scss      # Variables 3/3: OpenOlat module variables
      _config_removed.scss      # Removed variables, declared null (compile warning)
      _functions.scss           # luminance(), contrast(), o-a11y-color(), o-on-color()
      _functions_lightness.scss # o-lighter(), o-darker()
      _palette.scss             # Colour palette: $o-palette (14 hues x 10 text steps + fill step 450), $o-swatches, aliases
      _palette_theme.scss       # Theme colours theme1..N from $o-theme-colors (brand colours)
      _modules.scss             # Mixin o-theme: the rule mixins of theme.css in order
      _content_modules.scss     # Mixin o-content
      _email_modules.scss       # Mixin o-email
      _*.import.scss            # Import-only files for themes with @import
      modules/                  # SCSS partials by feature, rules in mixins o-rules-{module}
    openolat/                   # PRODUCT THEME (derives from light)
      theme.scss                # @use fonts → openolat_config → light/modules → openolat_theme; @include o-theme, openolat-theme
      _openolat_config.scss     # 42 settings, all !default: 10 colours $o-brand-* + @forward "light/config" with (...) (32 entries)
      _openolat_theme.scss      # Mixin openolat-theme: rule overrides (logo, login); openolat-content, openolat-email likewise
```

### Module Structure
```
mytheme_config: @forward "light/config" with ($brand-primary: ..., ...)   loaded first, configures light
light/config  = _variables.scss (functions, palette, palette_neutral, config_base, palette_theme,
                functions_scale, config_bootstrap, Bootstrap _variables, config_modules, config_removed, FA)
                + Bootstrap mixins (11 hidden) + modules/_focus, _button_variant, _state_variant, FA mixins, modules/_mixins
theme.scss    = @use "light/modules" as *; @use "mytheme_theme" as *; @include o-theme; @include mytheme-theme;
```

A map entry replaces the `!default` value in `light/config`; the first file of `_variables.scss` that declares a variable takes it, later `!default` declarations keep it. `@extend` reaches only the stylesheet and its upstream modules, so every module file holds its rules in a mixin (`o-rules-<module>`, `bootstrap-rules-<partial>`, `fa-rules-<partial>`) and the bundles `o-theme`, `o-content`, `o-email` include them in order into one stylesheet. Null sentinels (`$brand-primary`, `$input-border-focus`, the 16 old state colours, the 36 variables of `_config_removed.scss`: `null !default`) replace `meta.global-variable-exists()` for config values. Every configurable variable of `_config_*.scss` has `!default`; 7 calculated values have none and are not configurable (`$o-legacy-color-defaults`, `$o-legacy-color-values`, `$o-brand-primary-from-theme`, `$o-focus-color-from-input-border`, `$o-coursesite-start-color-default`, `$o-token-shades`, `$o-token-values`): a map entry for one of them, or for an undeclared name, stops the compile ("not declared with !default"). `@import "light/theme"` themes compile with identical CSS through the `*.import.scss` files (which use `@use`/`@forward`); Dart Sass warns only for their own files. With `@import "openolat/theme"` a value set before the import wins over the openolat value (up to 21.1: no effect).

### Three CSS Outputs
| File | Purpose |
|------|---------|
| `theme.css` | Main application styles (every page) |
| `content.css` | Learning content in iFrames |
| `email.css` | Email notification styles (inlined) |
| `oo-docs.css` | Icon classes + fonts, copied into OpenOLAT-docs |

### Variable Naming
- `$o-` prefix = OpenOlat-specific (e.g., `$o-navbar-height`, `$o-tree-link-color`)
- No prefix = Bootstrap standard (e.g., `$brand-primary`, `$font-size-base`)

### Key Variable Categories (files of light/config)
| Section | File | Examples |
|---------|------|---------|
| Bootstrap overrides | `_config_base.scss`, `_config_bootstrap.scss` | `$btn-default-bg`, `$btn-default-border`, `$input-border` |
| Status colours | none | `$o-states` (`_palette.scss`), `$o-state-wiring` (`modules/_states.scss`) |
| Brand colors | `_config_base.scss` (sentinels), `_config_bootstrap.scss` (defaults) | `$brand-primary`, `$brand-info`, `$brand-warning`, `$brand-danger`, `$brand-success` |
| Focus, selection | `_config_bootstrap.scss` | `$o-focus-color`, `$o-selection-step` |
| Layout, navbar, toolbar, form, tree, course, editor, QTI, email, fact sheet | `_config_modules.scss` | `$o-page-width-max`, `$o-navbar-bg`, `$o-toolbar-bg-color`, `$o-radio-card-*`, `$o-tree-*`, `$o-course-*`, `$o-editor-*`, `$o-qti-*`, `$o-email-*`, `$o-fact-*` |
| Removed | `_config_removed.scss` | 36 shorthand borders etc., null, compile warning |

`_config.scss` in the colour section below means the module `light/config`. Borders: `$btn-default-border` `o-neutral(500)` (buttons, dropdown toggles), `$input-border` `o-neutral(250)` (fields). Ghost button text = `$btn-primary-bg`. Section headings: `$o-font-size-section-title` (~18px).

### Accessibility Functions (_functions.scss)
```scss
luminance($color)                              // Relative luminance (0=black, 1=white)
contrast($color1, $color2)                     // Contrast ratio
o-a11y-color($color, $background, $target:4.5) // Auto-adjust for WCAG 4.5:1
o-on-color($bg, $candidates, $ratio:4.5)       // First candidate with enough contrast on $bg; compile error if none
o-contrast-hover($hover, $base, $background, $ratio:3) // Hover colour when it has $ratio or more contrast than the base, else the base
o-darkest-color($colors...)                    // The colour with the lowest luminance: adjust a colour against several backgrounds
o-scale-nearest($color)                        // (name, colour) of the nearest colour of the three scales (OKLab; grey -> neutral; brand wins a tie within 0.5)
o-scale-snap($source, $result, $distinct:true, $fg:null, $ratio:4.5) // Colour maths default: nearest scale step of $result when $source is a scale colour, else $result
o-scale-on-color($color, $bg, $ratio:4.5)      // A scale colour, or the nearest step of its scale with $ratio on $bg
o-scale-holder($color)                         // Name of the scale that holds a colour: "theme1", "blue", "neutral" or null (brand ramp first)
o-scale-tint($color, $step)                    // Step $step of the scale of $color, or of its own ramp (o-theme-scale()): the fills of a selection
o-contrast-shade-amount($fg, $bg, $max, $function:"darken", $ratio:4.5, $min:3%) // Largest amount from $min up to $max at which $fg keeps $ratio on the shaded $bg, else $max
o-contrast-state-text($fg, $bg, $state-bg, $ratio:4.5) // Text of a state: $fg, or $fg adjusted for the state fill (white or black when o-a11y-color() fails)
o-contrast-shade-text($fg, $bg, $max, $function:"darken", $ratio:4.5, $state-bg:null) // o-contrast-state-text() on the fill of o-contrast-shade-amount()
```

### Custom Theme Creation Pattern
1. Copy `openolat/` → `mytheme/`, rename `_openolat_*` → `_mytheme_*`, rename the mixins `openolat-theme|content|email` → `mytheme-theme|content|email`, delete the `_*.import.scss` files
2. `theme.scss`: `@use "fonts/fonts"; @use "mytheme_config"; @use "light/modules" as *; @use "mytheme_theme" as *; @include o-theme; @include mytheme-theme;` (content: `light/content_modules` + `o-content`; email: `light/email_modules` + `o-email`)
3. `_mytheme_config.scss` (typically 20-50 settings: brand colors, fonts, navbar, footer, login): own variables above, one map `@forward "light/config" with (...)`. No entry reads another entry; comma lists in parentheses; each name once; `o-darker()`/`o-lighter()` via `@use "light/functions_lightness" as *`
4. `_mytheme_theme.scss` (typically 50-150 lines: logo, login page): `@use "light/config" as *;`, all rules and variables inside `@mixin mytheme-theme`
5. Square: config forwards `light/styles/square_config`, `@include o-square-theme` after `o-theme`; realistic `@include o-realistic` after it
6. Compile: `./compiletheme.sh mytheme` (`--load-path light`, `--no-error-css`; a failed compile prints `FAILED (exit N): <theme>`, keeps the CSS of before except with `-w`, and sets a non-zero exit code)
7. On top of openolat (no copy): config `@forward "openolat/openolat_config" with (...)`: the 10 `$o-brand-*`, the 32 map entries, every `!default` setting of light/config; `theme.scss` includes `o-theme`, `openolat-theme` (from `openolat/openolat_theme`), then the own mixin. Needs own `images/` and `fonts/`; set `$o-brand-sea` for the brand colour (`$brand-primary` alone leaves links and `theme1` on Sea)

## 3. Page DOM Skeleton

```
<body id="o_body" class="[o_dmz]">
  #o_navbar_wrapper > #o_navbar_container > .o_navbar
    .o_navbar-brand                    // Logo
    .o_navbar_tabs                     // Site tabs (Home, Courses, Groups...)
    ul#o_navbar_tools_permanent        // #o_navbar_imclient, #o_navbar_search_opener, #o_navbar_my_menu (logout inside)
  #o_main_wrapper > #o_main_container
    TooledStackedPanel (.o_with_toolbar .o_with_breadcrumb)  // wraps toolbar + content
      #o_main_toolbar .o_toolbar       // SIBLING of #o_main (breadcrumb + tools)
      #o_main [CSS Grid]              // 3-column layout
        #o_main_left > #o_main_left_content     // Tree menu (resizable)
        #o_main_center > #o_main_center_content // Main content
        #o_main_right > #o_main_right_content   // Optional sidebar
  #o_footer_wrapper > #o_footer_container       // Footer
```

**Important:** `#o_main_toolbar` is a **sibling** of `#o_main`, NOT a child. Both are children of the TooledStackedPanel wrapper. Some pages (catalog, coaching) have no `#o_main`: they render directly inside the panel.

### CSS Grid Layout
```scss
#o_main {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;  // left | center | right
  &.o_hide_main_left  { grid-template-columns: minmax(0, 1fr) auto; }
  &.o_hide_main_right { grid-template-columns: auto minmax(0, 1fr); }
  &.o_hide_main_left.o_hide_main_right { grid-template-columns: minmax(0, 1fr); }
}
```

## 4. Component Rendering

### AJAX Cycle
```
User action → o_XHREvent() → POST → Server dispatch → Controller.event()
  → Business logic → setDirty(true) → RENDER dirty components
  → JSON: [{action:"updcmp", id:"o_c12345", content:"<html>"}]
  → jQuery('#o_c12345').replaceWith(newHTML)
```

### Component ID Convention
Every component: `id="o_c{dispatchID}"`. Used for AJAX DOM replacement.

### Key Renderers (~540 total)

**Containers:** VelocityContainerRenderer (templates), PanelRenderer, LayeredPanelRenderer (modals)

**Links:** LinkRenderer → `<a id="o_c{id}" onclick="o_XHREvent(...)">` with optional `.btn`, `.o_button_ghost`; disabled: `o_disabled disabled`

**Callout triggers:** `setAriaDialogOpener()` → `role="button" aria-haspopup="dialog" aria-expanded`; focus returns to the trigger on close (`pushdialogfocus`/`popdialogfocus`). **New in 21.1.0:** rolled out to table action columns, table tools, filters and many buttons; focus goes to the first visible element in the callout.

**Form Elements:**
| Element | DOM |
|---------|-----|
| TextElement | `<input type="text" class="form-control">` in `.form-group` |
| TextAreaElement | `<textarea class="form-control">` |
| SelectboxElement | `<select class="form-control">` |
| SingleSelection (radio) | `<div class="radio"><label><input type="radio">` |
| MultipleSelection | `<div class="checkbox"><label><input type="checkbox">` |
| DateChooser | `<div class="o_date"><div class="input-group o_date_picker"><input class="form-control o_date_day datepicker-input">` |
| FormToggle | `<button role="switch" class="o_button_toggle o_toggle_on">` |
| FormLink | `<a class="btn btn-default">` |
| FormSubmit | `<button class="btn btn-primary">` |
| ObjectSelection | `button.o_expand_button.o_selection_display[aria-haspopup=dialog]` + `button.o_selection_browse_button`; disabled: `disabled o_disabled`; current user first with "(me)" |
| RelativeDate | `div.o_relative_date.input-group` + read-only input |
| SearchElement (**New in 21.1.0**) | `div.o_search.o_search_{default,large,typeahead}[role=search] > .input-group > .o_search_input_wrapper > input.o_search_input[role=searchbox]` + `a.o_search_reset` + `a.o_search_button` |
| FormSection (**New in 21.1.0**) | `fieldset.o_form_section` > `div.o_section_sub_title` (SUB_TITLE) or `legend > h4.o_section_title[.o_section_toggle]` + `div.o_section_content[.collapse]` |
| RepeatableFieldGroup (**New in 21.2.0**) | `RepeatableFieldGroupController` + delegate → `div.o_rfg > .o_rfg_list > .o_rfg_head[aria-hidden] + .o_rfg_row[role=group] (.o_rfg_title, .o_rfg_fields > .o_rfg_cell.o_rfg_col_{xs,s,m,l,content,full}, .o_rfg_actions)` + `.o_rfg_add`; `o_initRepeatableFieldGroup()` chooses the line layout; titles visible from 6 rows |
| UrlElement / UrlComponent | `div.o_url_component > .input-group > input.o_url_input[readonly] + button.o_url_copy + button.o_url_qr[aria-expanded]` + `div.o_url_qr_panel[hidden]`; `o_urlComponent()` |
| ProgressBarItem (**Changed in 21.2.0**) | `uifactory.addProgressBar()`, see Progress Bar below |
| SliderElement (**Changed in 21.2.0**) | handle `span.ui-slider-handle[role=slider]` with `aria-valuemin/max/now/text`, `setValueTexts()` |

**Changed in 21.2.0:** a text field with an error has `aria-invalid="true"`; the time of a date field is a `div[role=group]` with hour and minute `aria-label`s.

**New in 21.1.0:** label icon `FormItem.setLabelIconCss("o_icon o_icon-fw o_icon_locked")` → `<i aria-hidden="true">` before the label text. Settings page blueprint: GUI demo "Example settings" (`GuiDemoSettingsController`).

**FlexiTable:** Full structure (each section optional):
```
.o_table_tabs                          // Tab buttons (Favoriten, Suche...)
.o_table_filters_wrapper.o_expanded    // Extended filter pills
  .o_table_filters_row > ul.nav.nav-pills.o_table_filters
    > li > a.btn.btn-default.o_table_filter[.o_filter_active]
      > span (label) + i.o_icon.o_icon-fw.o_icon_caret
.o_table_toolbar                       // Search (.o_table_search > .o_search, 21.1.0) + tools (.o_table_tools)
.o_table_batch_buttons                 // Bulk actions (shown when rows selected)
.o_table_wrapper.o_table_flexi         // Table container
  CLASSIC: .o_scrollable_wrapper > .o_scrollable > table.table > thead/tbody
  CUSTOM:  .o_table_body > .o_table_row > .o_repo_entry_list_item
  .o_table_pagination                  // Pagination
```
Filter buttons: `FlexiFiltersComponentRenderer` renders `<a class="btn btn-default o_table_filter">`. Active state `o_filter_active` goes on the `<a>`, NOT the `<li>`. Styled via `button-variant()` mixin with `$o-table-filter-color/bg/border` and `$o-table-filter-active-*` variables. Caret icon: `<i class="o_icon o_icon-fw o_icon_caret">`.

View toggle: `.o_sel_table` (classic) / `.o_sel_custom` (card/list). Active has `.active` class. Selected row: `tr.o_row_selected`.

**New in 21.1.0:** `TranslateCellRenderer` → link with `o_icon_language` + term (action `translate`).

**Changed in 21.2.0:** sortable header `th[aria-sort] > button.o_orderby` (no button look) + `o_icon_sort_order_asc|desc`, `aria-label="{header}, Ascending"` on the sorted column; `o_table_sort_dir` has the tooltip "Ascending" / "Descending". `a.o_orderby_asc|desc` only in the folder list and the legacy `TableRenderer`.

**Progress Bar (Changed in 21.2.0, OO-10053):** one `ProgressBar` for all bars (`ProgressBarFactory`, `ProgressBarCellRenderer`, `CompletionBarRenderer`); `RenderStyle` horizontal/radial/pie, `RenderSize` inline/small/medium/large, `Segment(value, BarColor, cssClass, label)`, `Marker(value, BarColor, label)`. Horizontal: `span.o_progress[role=progressbar|img] > span.progress[.o_progress-sm|-lg|-inline][.o_progress_with_markers] > span.progress-bar[.progress-bar-{color}|.o_progress-bar-{passed,failed,neutral}][aria-hidden] + span.o_progress_marker`; label `o_progress_label_wrapper` inside (medium, large) or after (`o_progress_label_after`). Radial: `span.radial-progress[.radial-progress-pie][data-progress] > svg > circle.radial-bg + circle.radial-bar | circle.radial-segment`. Removed: `MemoryElement`, `DoneChart`, `PassedChart`, Selectus `StackedProgressBar`.

**Empty State (Changed in 21.2.0, OO-10068):** `div.o_empty_state.o_empty_{auto,standard,small}[.o_empty_low] > .o_empty_inner > .o_empty_circle + .o_empty_body > (.o_empty_texts > .o_empty_msg + .o_empty_hint + .o_empty_help) + .o_empty_action`; `auto` (default of the component) runs `o_initEmptyStateAuto()`; size container, below 400px full-width buttons; no final dot in messages.

**Overview Navigation (New in 21.2.0, OO-10039):** `div.o_overview_nav.o_expanded|o_collapsed > button.o_overview_nav_menu + nav.o_overview_nav_panel > section.o_overview_nav_group > h3.o_overview_nav_heading + ul.o_overview_nav_items > li > a[aria-describedby] + span.o_overview_nav_desc` + `.o_overview_nav_toggle`; state in the GUI prefs; `o_overviewNav()`; coaching tool and course planner start pages.

**Dashboard table widget (Changed in 21.2.0, OO-10052):** `TableWidgetController` with `createTopArea()`, `createHeaderTools()`, `createFooterButtons()` (list), `setFooterText()`, `setEmptyState()` (variant auto); footer `.o_dashboard_widget_footer > .o_dashboard_widget_footer_text + .o_dashboard_widget_footer_buttons`.

**Section heading level (New in 21.2.0, OO-10143):** `$r.sectionHeader(id, title, headingLevel, collapsible, expanded)` renders `h2`..`h6` with the `h4` look.

**Tree:** `.o_tree > ul[role=tree].o_tree_l0 > li[role=treeitem] > div.o_tree_l{n}` → `a.o_tree_oc_l{n}` (opener) + `span.o_tree_link.o_tree_l{n} > a > span.o_tree_item`

**Toolbar:** `.o_toolbar` → `nav.o_breadcrumb_bar.o_breadcrumb[aria-label] > ol.breadcrumb` (**Changed in 21.2.0:** landmark, current crumb `span[aria-current=page]`) + `.o_tools_container > .o_tools.o_tools_{left|center|right|right_edge}` + `.o_tools_segments > li > div.o_segments.btn-group` (selected `a.btn-primary`)

**Modal:** `div.o_layered_panel.o_layer_{n}` → `dialog.dialog.modal.show[aria-modal]` → `.modal-dialog.modal-lg` → `.modal-content` → `.modal-header` + `.modal-body` + `.modal-footer`

**New in 21.1.0:** `FactSheet` → `.o_fact_sheet > h3.o_fact_sheet_title + .o_facts (grid, min 320px) > .o_fact > .o_fact_icon + .o_fact_body (.o_fact_label, .o_fact_value, .o_fact_sub_value)` + `.o_fact_sheet_footer_buttons`. `ComponentList` → `div.o_component_list` (flex, gap 10px). `Sections` → `.o_sections > .o_section > fieldset > legend > h4.o_section_title.o_section_toggle` + `.o_section_content.collapse` (same header as FormSection; one delegated handler in `functions.js`).

**TabbedPane:** `.o_tabbed_pane` → `ul.nav.nav-tabs[role=tablist]` + `.o_tabbed_pane_content[role=tabpanel]`

## 5. CSS Class Reference

### Naming Convention
| Prefix | Origin | Example |
|--------|--------|---------|
| (none) | Bootstrap 3 | `btn`, `form-control`, `table`, `nav-tabs` |
| `o_` | OpenOlat core | `o_toolbar`, `o_tree`, `o_table_wrapper` |
| `o_icon_` | Icon classes | `o_icon_delete`, `o_icon_edit` |
| `o_sel_` | Test selectors | `o_sel_course_add_member` |
| `fa-` | Font Awesome | `fa-check`, `fa-times` |

### Spacing
```
.o_block          // margin: 1em 0
.o_block_small    // margin: 0.5em 0
.o_block_large    // margin: 2em 0
.o_block_top      // margin-top: 1em
.o_block_bottom   // margin-bottom: 1em
```

### Flex Helpers
```
.o_flex_block_one_line_left  // flex, nowrap, width:100%
.o_flex_item_fix             // no grow, no shrink
.o_flex_item_max             // grow, overflow ellipsis
```

### Typography
```
.o_xsmall / .o_small / .o_large / .o_xlarge  // font sizes
.o_disabled / .o_dimmed / .o_muted            // visual states
.o_nowrap / .o_deleted / .o_selected          // text treatments
.o_clickable / .o_hidden / .o_undecorated     // interaction hints
```

### Button Variants
```
Bootstrap: .btn.btn-default, .btn.btn-primary, .btn.btn-danger, .btn-xs/sm/lg
OpenOlat:  .btn.o_button_ghost, .btn.o_button_mega, .btn.o_button_primary_light
           .btn.o_button_call_to_action, .btn.o_button_dirty
           .btn.o_button_ghost.btn-danger (New in 21.1.0)
Groups:    .o_button_group, .o_button_group_left, .o_button_group_right
           .o_button_group.compact (New in 21.1.0), .o_btn_group_nowrap.btn-group
Add-on:    a.btn.input-group-addon in .input-group (button border, field keeps $input-bg)
```

### Mega Buttons
```
ul.o_mega_buttons                      // CSS Grid: repeat(auto-fill, minmax(207px, 1fr)), gap 8px
  > li > button.btn.o_button_mega      // 55px height, flex row
    > i.o_icon.o_icon_{name}           // Left icon
    > span                             // Text container
```
Used in course element selection screens (e.g., course Planner "Add Element").

### Message Boxes
```
.o_info / .o_note / .o_tip / .o_important / .o_success / .o_warning / .o_error
.o_warning_line / .o_error_line  // inline variants
```

### Form Field Errors
`SimpleFormErrorText` renders as `<div class="o_error">` (block element, NOT `<span>`), positioned below the input within `.form-group`. **Changed in 21.2.0:** `TextElementRenderer` sets `aria-invalid="true"` on a text field with an error.

### Widgets
```
.o_widgets                             // CSS Grid container (auto-fill, minmax 260px)
  .o_widget                            // Card: border, flex column, min-height
    .o_widget_header                   // .o_widget_title + .o_widget_icon
    .o_widget_content                  // Content area
    .o_widget_additional               // Optional footer area
```
Widget content types: `.o_widget_main.o_widget_main_figure` (figure), `.o_widget_main.o_widget_main_text` (text), `.o_widget_main` + `.o_widget_link` (component, e.g. mini table). Dashboard: `o_dashboard_widget`.

### Scrolling
```
.o_scrollblock           // overflow-x: auto
.o_scrollable_wrapper    // with shadow indicators
.o_scrollable            // inner scrollable area
```

## 6. Status Colours and Token Layers

Status colours: 8 semantic states in `$o-states` (`_palette.scss`): neutral blue, success green, warning yellow, critical orange, danger red, finished brown, inactive slate, highlight magenta. 5 styles: solid (default), dark (counters, deleted), tint (draft, preparation), light (not seen), text (outline, `o_labeled_light`). All foregrounds reach 4.5:1, checked at compile time.

- New status: `<span class="o_labeled o_state_success">`, modifiers `o_state_dark` / `o_state_tint` / `o_state_light`, outline `o_labeled_light o_state_<state>`. Or add the status class to `$o-state-wiring` in `modules/_states.scss` (396 classes, generated, `@extend %o_state_<state>_<style>`, included last). Never set a colour on a status class in a module.
- Status colour without a label (icon, marker, bar, chart): `o-state-color($state, $role)`, roles `text` (text, icons), `bg` / `soft-bg` (fills), `border` (borders, markers, chart lines), `fg` / `soft-fg` / `soft-border`. Not `$brand-success|danger|warning|info` or `$state-*-text`.
- Fixed colour without a meaning (stars, pen colours): `o-palette($hue, $step)`. Swatch role of a hue: `o-swatch-color($hue, $role)`.
- No new Sass colour variable, no `darken()`/`lighten()`/`rgba($var)` on palette or state colours.
- Token layers (`modules/_tokens.scss`, OO-9994, OO-10043, not in `email.css`): **base** = palette (literal colours: `--o-{hue}-{step}`, `--o-theme{n}-{step}`, the neutral scale `--o-neutral-{step}`, `--o-white`, base colours `--o-base-*` from `$text-color`, `$brand-primary`, `$link-color`, ...; in light each reads its scale step, `var(--o-neutral-750)`), the 22 semantic tokens `--o-text`, `--o-text-muted`, `--o-text-disabled`, `--o-heading`, `--o-bg`, `--o-bg-subtle`, `--o-bg-hover`, `--o-bg-hover-subtle`, `--o-bg-selected`, `--o-bg-raised`, `--o-border`, `--o-border-subtle`, `--o-border-strong`, `--o-primary`, `--o-primary-fg`, `--o-primary-hover`, `--o-primary-text`, `--o-link`, `--o-link-hover`, `--o-focus`, `--o-shadow-color`, `--o-backdrop`, `--o-scrim` (the last 3 are opaque: the rule sets the transparency with `color-mix(in srgb, var(--o-backdrop) 50%, transparent)`; `shadow-color` = all shadows, `backdrop` = dark layer behind a modal dialog, `scrim` = light veil over content, dark in a dark mode), the 56 state tokens `--o-state-{state}-{role}`, and the global elements (buttons, content text and headings: `$o-token-layer-base`, 56); **framework** = layout and generic UI of `org.olat.core.gui` and `org.olat.core.commons.services` (navbar, footer, login, dialogs, tree, toolbar, scope toggle, table, wizard, form elements, tags, message boxes, labels, date picker, ...: `$o-token-layer-framework`, 490); **component** = elements of one feature module (course, course site, QTI tests and question pool, practice, forum, chat, lectures, topic broker, folder, selectus, immunity proof, evaluation form, rating, ...: `$o-token-layer-component`, 453).
- Element token = a token of the three layer maps, 999 in total, `--o-{element}-{part}`. Default `($sass-default, (tokens))` (813: 665 a Sass variable, 71 a Sass expression, 77 a fixed scale step such as `o-palette("yellow", 400)` or `o-neutral(150)`): the Sass value of the theme config feeds the token (client themes keep setting it), the token reads the first listed token whose default has the same colour (follows its override), else the scale step (palette, brand ramp, neutral scale, white), else `--o-base-{name}`. The Sass value is a colour or `transparent` (`none`, `inherit` or `!important` stops the compile); the tree fills (`tree-bg`, `tree-link-bg`, `tree-link-active-bg`) and the centre and right column (`main-center-bg`, `main-right-bg`) are `transparent` by default. The default can be a Sass expression for a text colour that `o-a11y-color()` adjusts for the background of one rule, e.g. `"link-subtle": (o-a11y-color($link-color, $panel-default-heading-bg), ("link",))`; the breadcrumb, table, course element and forum link tokens reference it. No module calls `o-a11y-color()` (test `rulesReadAdjustedTextTokens`): a new adjusted text colour is a new token. Default `"token-name"` (186): reference to another token of any layer, e.g. `"selectus-review-glow": "primary"` emits `var(--o-primary)`, `"qti-menu-link": "tree-link"`; no Sass variable, set with `$o-tokens`; loop or unknown name stops the compile. Three scales: every default reads the palette (12 chromatic hues, `o-palette("orange", 500)`), the neutral scale with white (`o-neutral(150)`) or the brand ramp (only the brand colour itself and the defaults that derive from `$brand-primary`, the primary or the link tokens; a fixed blue reads `blue`); a colour maths default keeps its source and reads the nearest step of its result (`o-scale-snap($source, darken($source, 5%))`, a client colour keeps the computed result), a text on a fill that needs a ratio `o-scale-on-color($color, $bg, $ratio)` (`_functions.scss`). In light no token holds a literal colour (test `tokenDefaultsReadScales`; `_tokens.scss` has no hex value outside comments and the white backgrounds of the pairs); a text adjusted for its background reads the nearest step with the ratio (`o-scale-a11y-color()`: `toggle-text` neutral-600, `login-help-link` and `badge-row-expanded-link-hover` theme1-600, they derive from `$link-color`). Literal values remain only for the own colours of a client theme. Every token is a `var()` reference. A module reads the element token of its element (`var(--o-selectus-review-glow)`, not `var(--o-primary)`), else an exact token; `_mixins.scss` stays Sass (email).
- Shade token = the darker or lighter colour of an element, semantic or state token, computed at compile time (`$o-token-shades` in `modules/_tokens.scss`, 144 tokens): `"name": ("token", percent)` darkens (116), `("token", percent, "lighten")` lightens (19), `("token", angle, "hue")` turns the hue with `adjust-hue()` (1), `("token", percent, "state")` darkens a state fill or lightens it when it cannot get darker (8, the `-bg-hover|active` of the light buttons and the table filters; `o-contrast-shade()`: a black active filter gets `#1A1A1A` and `#2B2B2B`). When the colour of its token is a scale step (light defaults; not the brand ramp of a theme with an own `$brand-primary`), the shade reads the nearest step of the scale of its token (same palette hue, neutral scale or brand ramp; never another hue) that differs from the token, lies on the side of the maths and keeps the contrast pairs of the shade (`o-token-shade-scale()`), else, for a bright fill with dark text (step 100 to 400 of a hue, e.g. the solid fill of yellow, step 300), the state goes one step lighter inside the hue, hover and pressed fill on the same step (`o-token-shade-lighter()`; light: `coursesite-book` and `state-warning` on yellow-300 get yellow-200, `selectus-rating-b` on yellow-400 gets yellow-300; their border shades stay darker; `btn-dirty` on yellow-300 is a text button of `$o-token-state-text-buttons`: hover yellow-200, pressed yellow-100), else the computed literal (only for a client colour). Hover and pressed fill of one token are two different steps (`o-token-shade-trio()`), except a bright fill that goes lighter. Button states (14 elements, 56 tokens): `--o-{element}-bg-hover` (10%), `-bg-active` (17%; 16% for a bright fill with dark text, `o-token-active-percent()`), `-border-hover` (12%), `-border-focus` (25%) for `btn-primary`, `btn-default`, `btn-danger`, `btn-dirty`, `btn-primary-light`, `btn-danger-light`, `state-neutral`, `state-success`, `state-warning`, `table-filter`, `table-filter-active`, `coursesite-start`, `coursesite-book`, `navbar-login`. Hover and pressed states keep the 4.5:1 of the normal state: the `-bg-hover` and `-bg-active` of `btn-primary-light`, `btn-danger-light`, `table-filter`, `table-filter-active` take `o-contrast-shade-amount($fg, $bg, $max)` (`_functions.scss`), the largest amount up to 10% or 17% (steps of 1%) at which the text keeps 4.5:1; `$max` when the text passes at `$max` or already fails on `$bg`; `$max` too when no amount from 3% passes (`$min`): the state keeps 10% or 17% and the text token of the state `{element}-fg-hover`, `-fg-active` (`o-contrast-shade-text()`, `_functions.scss`; follows `-fg` in light) holds the text adjusted for the fill, white or black when `o-a11y-color()` cannot reach 4.5:1 (light: the light buttons hover `neutral-25`, pressed `neutral-50`, the pressed table filter `neutral-250`). The compile stops when one of these 8 fills has the colour of its normal fill (`$o-token-state-fills`). The other 88 keep the percentage of the colour maths they replace (`rating-star-edge`: 20% darker than `rating-star`): tags, context help, immunity proof, `focus-edge`, tables in a message box (`box-*-table-border|stripe-bg|header-bg`), high score podium (`-stop-1|2|4`), labels without status (`labeled-*`), selectus rating buttons, catalog header (`catalog-header-noimage-stop-1|3|4`), state shades for the Bootstrap mixins (`state-*-soft-bg-hover` 5%, `state-*-text-hover` 10%, `state-danger-bg-hover`), the Bootstrap components (`label-default-bg-hover`, `label-primary-bg-hover`, `text-emphasis-primary-hover` 10%, `table-active-bg-hover` 5%, `jumbotron-bg-edge` 10%), ... Suffixes: `-hover`, `-active`, `-focus` (state), `-edge` (darker edge: border, outline, text stroke, e.g. `rating-star-edge`), `-tint` (lighter surface), `-stop-{n}` (gradient stop); a shade for an element without an own token takes the element and role name. It follows its token (Sass variable or `$o-tokens`), `$o-tokens` overrides it like an element token; a run time redefinition (dark mode) redefines the shade tokens too. A mixin with a token argument builds the shade name: `button-variant`, 6 mixins of `_state_variant.scss`, `o-make-glossy-bg`, `labeled-variant`. No `darken()` or `lighten()` of a token colour in a module: add or read a shade token.
- Translucent colour of a token = no token: `color-mix(in srgb, var(--o-backdrop) 50%, transparent)` for `rgba($modal-backdrop-bg, 0.5)` (same alpha). Black shadows read `color-mix(in srgb, var(--o-shadow-color) 20%, transparent)`, the dark modal layer `--o-backdrop`, light veils `--o-scrim`, each with the alpha of the old `rgba()`; the shadows with `rgba(16, 24, 40, a)` read `shadow-color` with the same alpha too. Colours without a role: dark tints read `backdrop` (skeleton, print, quiz overlay, AI feedback, admin tag stripes, `$dropdown-border`, `$o-lp-bg`), the immunity proof shadows `shadow-color`, the navbar highlight line `navbar-highlight` (`var(--o-white)`, not `scrim`: it stays light in a dark mode), the styled peekview `course-style-peekview-bg` (default `$o-cn-style-peekview-bg`, translucent), the stops of `$o-not-available-bg` read `primary`, `not-available-dark`, `not-available-light`. The dark layer of the video comment panel (`_video.scss`) reads `backdrop` 50%. A named `$o-*` variable with a translucent default stays the customisation point, its default is the `color-mix()` (`$o-login-bg-color`); it feeds an element token with that default (`"login-bg": ($o-login-bg-color, ())`; also `brand-box-bg`, `course-style-cover-text-bg`, `lp-bg`, `catalog-header-box-bg`, ...), the token has no contrast pair and no shade token. The state label hovers of `_states.scss` keep `color-mix(in srgb, var(--o-sw-bg), #000 10%)`. Muted text: `var(--o-text-muted)`, disabled text `var(--o-text-disabled)`, never `lighten($text-color, ...)`.
- Bootstrap colour variables that a module reads are framework tokens with the exact value (OO-10043): `input-bg`, `input-fg`, `input-disabled-bg`, `input-placeholder`, `table-border`, `table-striped-bg`, `table-hover-bg`, `dropdown-link`, `dropdown-link-hover`, `dropdown-link-hover-bg`, `dropdown-divider`, `popover-bg`, `popover-border`, `modal-content-border`, `modal-header-border`, `code-block-bg|fg|border` (`$pre-*`), `legend`, `legend-border`, `panel-bg`, `progress-bar-fg`, `thumbnail-border`, `blockquote-border`. A module reads `var(--o-input-bg)`, not `$input-bg`; a client theme keeps setting the Bootstrap variable. Every colour of a Bootstrap rule (`bootstrap/stylesheets/bootstrap/`) reads a token or a keyword (OO-10161): each Bootstrap colour variable that a rule needs is the default of a framework token (section "Bootstrap components", 89 tokens, e.g. `panel-footer-bg`, `list-group-border`, `pagination-*`, `label-default-bg`, `well-bg`); pure greys read the neutral scale (`_config_bootstrap.scss`), a component colour reads its role (`$panel-footer-bg: $panel-default-heading-bg`; `$panel-inner-border`, `$list-group-border`: `$panel-default-border`). The 79 colour variables that nothing reads are removed from `bootstrap/_variables.scss`; the colour declarations of unused classes (`.navbar-default`, `.navbar-inverse`, `.bg-primary`, `.page-header`, `.panel-primary`, ...) are deleted. The Bootstrap greys (`$gray`, `$gray-light`, `$gray-dark`, `$gray-lighter`) have element tokens of their element (`alert-close`, `chart-help-line`, `qti-help`, ...); a light border reads `--o-border-subtle`. White: `--o-white` for text on a fill, `--o-bg` for a surface, `--o-bg-raised` for a popover, dialog, lightbox or floating tool bar. A hex grey within 3 of 255 of a token reads the token (`--o-bg-subtle`, a neutral step). Greys read the semantic token of their role (text `text`, `heading`, `text-muted`, `input-placeholder`; lines `border`, `border-strong`, chart axes `text`, white rings `bg`; fills `bg-subtle`, `bg-hover`, `bg-raised`, `bg`), status icons and texts the state token of the meaning, decorative colours a palette step (`var(--o-orange-500)`), translucent literals `color-mix()` of `shadow-color`, `scrim`, `backdrop` or of an element token with a reference to a state fill (`ai-mark-*`, `*-glow`) with the alpha of today; own tokens with a scale step where the role has no token (`otp-*`, `offcanvas-link-hover`, `selectus-status-*`, `recorder-*`, `table-sticky-col-bg`, ...). Literals that stay: the QTI hotspot editor styles (copy of `hotspotInteraction.html`), styles stored in content (image styles, figures, `o_tm_*`), brand colours, `_devel.scss`, print sheets (marker `o-color-keep`); of the old rules without a reader only the styles that stored content can use stay (`.o_blue`, `.o_icon_rss_unsubscribe`, `.itemPrompt`, `table.inputHelp`). New code never adds a literal.
- Buttons: `@include button-variant(var(--o-btn-primary-fg), var(--o-btn-primary-bg), var(--o-btn-primary-border));` (`modules/_button_variant.scss`, replaces the Bootstrap mixin). A token argument reads the shade tokens for hover, focus and active, a token without shade tokens stops the compile; a colour argument keeps the Bootstrap `darken()` states. Optional 4th and 5th argument `$color-hover`, `$color-active`: the text of the states (default `$color`); light buttons and table filters pass `-fg-hover`, `-fg-active`. `light/config` forwards the mixin and hides the Bootstrap one. Contrast pairs: the `-fg` token on `-bg`, `-bg-hover` and `-bg-active`. `.btn-default`, `.btn-primary`, `.btn-danger` (`btn-danger-bg|fg|border`, defaults `state-danger-bg|fg|border`, `_bootstrap.scss` hands them to the Bootstrap rules), the dirty button and the course site start and book buttons read tokens; `.btn-success|info|warning` read the state tokens (`state-{success|neutral|warning}-fg|bg|border` and their 4 shades; no use in OpenOlat). Other buttons: ghost (`btn-ghost-*`), mega (`btn-mega-*`), light primary and danger (mixin with `btn-primary-light-*`, `btn-danger-light-*`, text tokens `-fg-hover`, `-fg-active`), table filter (`table-filter-*`, `table-filter-active-*`), toggle switch (`toggle-*`), scope toggle (`scope-toggle-*`, hover text `scope-toggle-on-hover-fg`), appointment confirm (`appointment-*`), selectus rating (`selectus-rating-*`; the rating bars A, B, C (`o_bar_rating_a|b|c`, bar A also `progress-bar-success`) have the solid fill of the marks `selectus-rating-{a,b,c}-mark` with the text `selectus-rating-{a,b,c}-mark-fg` (the `fg` of the state, pair 4.5:1), the abstention bar reads `selectus-rating-abstain-bg` and `-bg-hover` as gradient; marks `f_rating_1|2|3` read `selectus-rating-{c,b,a}-mark` (references to the solid fills `state-{danger,warning,success}-bg`, no pair on the rows; the border `btn-default-border` has 3:1 on the rows), no rating `f_rating_0` reads `btn-default-bg`, abstention `selectus-rating-abstain-bg`; letters `o_rating_expl` A, B, C `selectus-rating-{a,b,c}-text` 4.5:1; letters A, B, C: the nearest step of the hue with 4.5:1 on the darkest table row fill, `o-scale-a11y-color(o-palette(...), o-table-row-darkest-bg())` (light `green-600`, `yellow-600`, `red-600`), pairs on `bg`, `table-striped-bg`, `table-hover-bg`), disabled `.btn-link` (`text-disabled`).
- Text on a fill in the primary colour: a Sass default `o-a11y-color(o-neutral(0), $fill)` gives white, or the colour with 4.5:1 on the fill (`$btn-primary-color`, `$component-active-color` for the active entry of a dropdown, a list group and the nav pills, `$pagination-active-color`, `$progress-bar-color`; `_config_bootstrap.scss`, before the Bootstrap defaults, which set white). The token lists `primary-fg` and reads `var(--o-primary-fg)` on the default fill. The compile checks a contrast pair only when a token differs from its default: a Sass value of the client config that breaks a pair passes silently.
- Links: four families. `--o-link`/`--o-link-hover` (`$link-color`): the Bootstrap rules `a`, `a:hover|focus`, `.btn-link`, pagination hover read them (the Bootstrap partials read `var(--o-link)` and `var(--o-link-hover)`), plus element tokens with the reference `link` (`segments-tab-link` = filter tab row above tables, `selectus-review-comment-link`, `toolbar-dropdown-active`, `im-buddies-link`). `--o-link-subtle` (`$link-color` adjusted to 4.5:1 on `$panel-default-heading-bg`): referenced by `toolbar-breadcrumb-link`, `course-style-link`, `forum-message-header-author`; `table-link` is `$link-color` adjusted to 4.5:1 on the darkest table row fill (`o-table-row-darkest-bg()`, `_config.scss`; follows `link-subtle`, light `theme1-600`), `table-striped-link` references `table-link`; `$o-table-link-color`, `$o-toolbar-breadcrumb-link-color`, `$o-forum-message-header-author-color`, `$o-forum-message-footer-attachment-color` are removed. `--o-content-link` (`$o-content-link-color`): content links. `--o-nav-link`/`--o-nav-link-hover` (`$navbar-default-link-color`): tree and toolbar links (`tree-link`, `toolbar-link` follow it when their Sass variable has the same colour; `toolbar-nav-link` references `toolbar-link`). Tree, navbar, footer and login help keep own tokens. `.o_segments_linked` reads `link`. Hover colours of their own: `content-link-hover` (`$o-content-link-hover-color`, follows `link-hover`), `footer-link-hover` (`$o-footer-default-link-hover-color`); the navbar border reads `navbar-border` (`$o-navbar-border-color`). Elements that client themes coloured with own rules have tokens with a reference default: the login page navbar from 768px `login-navbar-bg`, `-link`, `-border` (follow `navbar-bg`, `navbar-link`, `navbar-border`; bottom border width `$o-login-navbar-border-width`, 1px; rules with `:where(#o_body.o_dmz)`), the bar under the active site or tab `navbar-tab-indicator` (follows `primary`, width `$o-navbar-tab-indicator-width`, default 0 = no bar, inset `box-shadow`), the footer top border `footer-border` (follows `border-subtle`, width `$o-footer-border-width`, default 0). The navbar drop shadow has no token: own rule with `color-mix(in srgb, var(--o-shadow-color) 10%, transparent)`.
- New customization point: add an element token with a reference default to the map of its layer and read it with `var()`; never a new Sass colour variable.
- New code reads `var(--o-*)`: `color: var(--o-text-muted)`, `border-left: 4px solid var(--o-state-success-border)`. No hex, no `$text-color`/`$gray-*`/`$brand-*`, no new Sass colour variable. `ThemeColorRatchetTest` fails when a module gets more old colour references than `theme_color_baseline.properties` (0 in 0 modules; counted: hex, named colours anywhere in a declaration value, `$brand-*`, Bootstrap and `$o-*` colour variables, every Sass variable of the theme config with a colour value whatever its name (`CONFIG_COLOR_VARIABLES`), colour maths, `rgb()`/`hsl()`, the compile-time colour functions (`o-palette()`, `o-hex()`, `o-neutral()`, `o-scale-*()`, ...), a direct read of a neutral step or a base colour `var(--o-neutral-100)`, `var(--o-base-*)`; not counted: `_bootstrap.scss`, `_tokens.scss`, `_palette_vars.scss`, `_swatches.scss`; `color-mix(` and the non-colour variables `-gradient-to`, `-gradient-steps`, `-img`, `-position-left|top`, `-ratio`, `-break`, `-blend-mode` do not count; names with upper-case letters count; `_` in a name counts as `-`). A reference that stays by design has a silent marker: `// o-color-keep(reason)` at the end of a line, `// o-color-keep-start(reason)` ... `// o-color-keep-end` on own lines around a block; reasons `hotspot`, `print`, `brand`, `devtool`, `stored-content`, `gradient`, `mask`, `email`, `mixin-argument`, `vendor-copy`, `a11y-checker`, `shade-mix` (`KEEP_REASONS`); the module count excludes it, the baseline line `keep.<reason>` holds the total (99) and must match. `compiledLiteralColorsMatchBaseline` counts the literal colours outside `:root` in the compiled `light` `theme.css`, `content.css`, `oo-docs.css` (baseline `compiled.<file>`: 0): the source map gives the source line, a marked line and the Font Awesome fallbacks do not count; compile the theme before the test. `o-make-message-box` reads `var(--o-box-heading)` for a token argument, the Sass colour for a colour argument (`email.css` has no tokens). Never mark a leftover that a token can replace.
- Client override: `$o-tokens: ("text-muted": "slate-600", "state-success-bg": "green-600", "state-success-fg": "white", "qti-menu-link": "link", "selectus-review-glow": "orange-500");` in the theme config; coloured navbar: `$o-navbar-bg` as Sass value with the brand colour (in the map the own variable, e.g. `$o-navbar-bg: $mytheme-blue,`; a map value cannot read `$brand-primary`) plus `$o-tokens: ("navbar-link": "primary-fg", "navbar-link-hover": "primary-fg", "navbar-brand": "primary-fg", "navbar-link-active": "primary-fg", "navbar-link-active-bg": "theme1-800")`, never `"navbar-bg": "primary"` (the tab close icon is adjusted to `$o-navbar-bg`, fails on the token, the compile stops); key = any semantic, state or element token, value = any token name (`var()` reference, chains allowed, a loop stops the compile), `"{hue}-{step}"`, `"neutral-{step}"`, `"white"` or a colour. Compile stops for unknown token/step and broken contrast pairs (element pairs too). An override does not reach rules that still read the Sass variable.
- Contrast check (palette, theme colours, `$o-tokens`): `$o-contrast-check: "error"` (default, compile stops) or `"warn"` (reports the pair, accepts it). Only a client theme whose client insists on the colours sets `"warn"` in its config; `light` and `openolat` never.
- Brand colours to states (OO-10043): all rules read the state tokens, never `$brand-success|info|warning|danger`, `$state-*-text|bg|border`, `$alert-*`, `$btn-success|info|warning|danger-*` (tests `stateRulesReadTokens`, `bootstrapStateRulesReadTokens`). Mapping: `$brand-{state}` = role `bg`, icons and texts = role `text`, `$state-*-text` = `text`, `$state-*-bg`/`$alert-*-bg` = `soft-bg`, `$state-*-border` = `soft-border`, alert text = `soft-fg`, text on a solid fill = `fg`; info = state `neutral`. A `_config.scss` variable with a state default uses `o-state-color(state, role)` and stays the customisation point. Dirty and book button: warning fill, dark `fg` text (`#301E06`); an own theme fill keeps the adjusted white.
- Bootstrap state rules: the Bootstrap partials call the state mixins with the state tokens; `modules/_state_variant.scss` replaces `label-variant`, `progress-bar-variant`, `alert-variant`, `form-control-validation`, `table-row-variant`, `list-group-item-variant`, `bg-variant`, `text-emphasis-variant` (token argument reads shade tokens, colour argument = the Bootstrap mixin via `meta.get-mixin()`). Labels and progress bars: fill `bg`, text `fg`; alerts: `soft-bg`, `soft-border`, `soft-fg`; panels: heading `text` on `soft-bg`, border `soft-border`; list groups, table rows, `.text-*`, `.bg-*`, `mark`, form validation: `text` and `soft-bg`. Message boxes of a state (info neutral, note inactive, success, warning, error danger): fill `box-*-bg` the soft fill, border `box-*-border` the soft border, icon `box-*-icon` the soft text of the state, coloured text `box-*-text` the text of the state; the info box differs: fill neutral 25 (near white), border `state-neutral-bg` (blue 500, 4.65:1 on the fill, pair), icon and coloured text `state-neutral-text`, and the info message at the top of the page (`.o_alert_info .alert`) reads the same fill and border with the text `text`; only the info box has a strong border and icon; tip: fill cyan 50, soft border cyan 100, icon cyan 700 (`box-tip-icon`); important: the soft swatch of violet, fill violet 50, border violet 100, icon violet 800 (`box-important-icon`); the error message under a form field (`form .o_form .o_error`) has the border of the field with the error, `form-error-border` = `state-danger-text` (4.58:1 on `box-error-bg`), the general error box keeps the soft border; a theme that sets `$o-box-*` or `$o-color-*` keeps its colours (`o-own-or()`, `_functions.scss`); evaluation form: `evaluation-{insufficient,neutral,sufficient}`, `-text`, `-fill`; `portlet-edit-bg|border`; `qti-bad-response-warning`.
- Old state variables: `$brand-danger|warning|success|info` and `$state-{danger,warning,success,info}-{text,bg,border}` still exist, but only the own rules of a client theme read them; in `email.css` no rule reads them (the done icon `.o_email_todo_icon_done` of the to-do mail reads `$o-email-todo-done-bg`, default `#5cb85c`). The login link of the guest navbar (`OlatGuestTopNavController`) is a primary button in `li#o_navbar_login.o_navbar_button` (base button size, like the login page navbar); it reads the tokens `navbar-login-bg`, `-fg`, `-border` (default the `btn-primary` tokens; their shade tokens are references to the `btn-primary` shades, nothing computed; own colours in `$o-tokens` give a flat fill); a primary button in `.o_navbar_button` has the focus ring `o-focus-ring-on-fill`. A client config that sets one of the 16 to a value other than the light default (`$o-legacy-color-defaults` in `_config.scss`) gets one compile warning for `theme.css` and one for `content.css`; switch `$o-legacy-color-warning: false;`. Change a state colour with `$o-palette`, `$o-states` or `$o-tokens` (test `legacyColorWarning`).
- Fixed colours and contrast fixes: rating stars read `rating-star` (palette `yellow-400`, 1.98:1 on white) with a 1px text stroke in the shade token `rating-star-edge` (`yellow-600`, 7.02:1, 3:1 pair) on the filled star; the empty star (`o_icon_rating_off`) has no stroke and the glyph colour `rating-star-edge`; the personal rating, the yes and no icons and the hovered stars of the evaluation form reset the stroke. Course element style border: `border: $o-cn-style-border-line-width $o-cn-style-border-line-style var(--o-course-style-border)` (the shorthand `$o-cn-style-border` is removed; a theme that sets it gets a compile warning). The other shorthand borders follow the same pattern: `border: $o-card-border-width $o-card-border-style var(--o-card-border)` (`card`, `widget`, `fact-sheet`, `fact-sheet-separator`, `dashboard-widget`, `table-details-container`, `activity-{add,modify,remove}`, `repo-info`, `repo-info-separator`, `editor-layout-inner-{h,v}`, `empty`, `icon-panel`, `lp`, `curriculum-widget`, `curriculum-widget-card`, `assessment-inspection`, `indicator-separator`, `user-info`, `user-info-profile`, `user-info-divider`, `user-info-portrait`, `panel-authentication`, and `$o-hs-podium-border-width` with the token `highscore-podium-border`, `folder-row-thumbnail-image`, `swiper-button`, `$o-ac-ba-border-width` with `ac-billing-address-border`, the `$o-tb-*` borders with `topicbroker-*-border`, `$o-step-border-line-width` with `step-border`); `$o-login-border` stays valid for a theme that sets it: the login rules read `o-login-border()` (`_config.scss`). `$o-hs-position-title-color` stays valid too: the switch is `$o-hs-position-title-gradient`, the colour without the gradient the token `highscore-position-title`. `tag-selected-fg` references `btn-dirty-fg`, `qti-error-fg` references `state-danger-fg`. The navbar icon hovers `im-newmessage-hover` and `navbar-tab-close-hover` get their default from `o-contrast-hover($hover, $base, $background)` (`_functions.scss`): the hover colour when it has 3:1 on the navbar or more contrast than the base, else the base. The compile adjusts `navbar-tab-close` and `-hover` to 3:1 on `navbar-bg` (`o-a11y-color(..., $o-navbar-bg, 3)`); the close icon in the "More" dropdown reads `dropdown-tab-close`, `-hover` (no adjustment, pair 3:1 on `bg-raised`). `competence-selected` follows `tag-selected-fg`, adjusted to 4.5:1 on the pressed competence fill. `toggle-text` is the muted text adjusted for the track, the scope toggle hover lightens by `o-contrast-shade-amount(..., "lighten")` (below 3%: 10% and `scope-toggle-on-hover-fg` adjusted; a hover fill of the theme keeps its text), selectus B has the fill `yellow-400` and the dark text `neutral-950` (hover and pressed fill `yellow-300`), selectus C the fill `red-500`.
- The word neutral: `--o-state-neutral-*` is the state (blue, Bootstrap `info`), `--o-neutral-{step}` the grey scale; the prefix `state-` keeps them apart.
- Contrast pairs: 518 in `$o-token-contrast-pairs` plus 40 from the loop over `$o-states` (558); every text token has a pair on the background it renders on (4.5:1 text, 3:1 icon), except 8 that fail with the light defaults (the decorative icons `folder-card-thumbnail-icon`, `practice-icon`, `empty-icon`, the fill `rating-star` and the large file size icons `files-size-okay`, `-warning`, `-large`, the trophy icon `icon-trophy`; the media icon without preview `editor-media-unavailable` is neutral 450, 3:1) (listed in `_tokens.scss` and `doc/openolat-frontend.md` 26.5), disabled texts and texts on a transparent fill (the tree items on `tree-bg`, `tree-link-bg`, `tree-link-active-bg`), a `color-mix()` background or a swatch colour; the selectus rating marks `selectus-rating-{a,b,c}-mark` (solid state fills) have no pair on the rows, their border `btn-default-border` has the pairs; test `contrastPairsPassInLight`. A fill token (`-bg`) is never the colour of a text or an icon (test `fillTokensAreNoTextColours`): a status glyph reads `state-*-text` or an own text token with a pair, a glyph on a solid fill the `-fg` of that fill; only a legend mark that samples a chart fill and a text hidden on purpose by the colour of its own fill read the fill token, with a comment; the pale glyph behind the number of a radial progress reads `radial-progress-passed-glyph`, `radial-progress-failed-glyph` (references to the soft fills). A declaration that colours a text or an icon in the brand colour reads `primary-text`, not `primary`. Hover, pressed and off states have pairs like the normal state: the text token of the state on its fill. No pair of the light defaults fails; an override must not break a pair. `navbar-text` and `navbar-tools` pass: `$o-navbar-color` and `$o-navbar-tools-permanent-color` default to `o-a11y-color($navbar-default-color, $o-navbar-bg)` (light `neutral-500`).
- Focus ring: one ring for every control on `:focus-visible`, `outline: 2px solid var(--o-focus); outline-offset: 2px` (`$o-focus-ring-width`, `$o-focus-ring-offset`). Token `focus` reads `$o-focus-color` (`_config.scss`): `$brand-primary` adjusted to 3:1 on `$body-bg` (light `#2E6BBF` 5.29:1, openolat `#126365`); a theme that sets `$input-border-focus` keeps it (null sentinel `$input-border-focus: null !default` in `_config_bootstrap.scss`, compared before the Bootstrap defaults); a theme value is not adjusted. `$input-border-focus` keeps its value; the checked radio card is a selection in the brand colour: border `primary`, fill `theme1-50`, label `primary-text` (4.95:1 on the fill in light, pair `radio-card-checked-label` on `radio-card-checked-bg`). `modules/_focus.scss` (mixins only, forwarded by `light/config` after the Bootstrap mixins): `o-focus-ring($offset, $color)`, `o-focus-ring-inset($color)` (-2px), `o-focus-ring-on-fill` (`currentColor`, -4px); `tab-focus` and `form-control-focus` replace the Bootstrap mixins: `outline: 0` on `:focus` (no ring after a click on a button, link or checkbox), the ring on `:focus-visible`, form fields with border `var(--o-focus)`, no halo, no glow. Fallback `:where(:focus-visible)` (`_accessibility.scss`, specificity 0). Inset ring (rule with `:focus:focus-visible`): button groups with 2 buttons or more, segments, input groups, pills and table filters, tabs, pagination, dropdown items (`_accessibility.scss`), navbar items and logo (`_navbar.scss`, colour `navbar-focus`), course list entry (`_coursesite.scss`), curriculum rows (`_curriculum.scss`), `.o_row_link` (`_table.scss`), the row of a tree entry (`_tree.scss`: `.o_tree li > div:has(> .o_tree_link > a:focus-visible)`, colour `tree-focus` = focus adjusted to 3:1 on the darkest row background; the link has no own ring, the opener keeps its ring); on a fill in the ring colour (primary, active, active filter, pagination active, active dropdown item, start and book button) `o-focus-ring-on-fill`. `navbar-focus`, `footer-focus`: the focus colour when it has 3:1 on the navbar (footer), else the navbar (footer) link colour, adjusted to 3:1. New code: no own focus style; a control that touches its neighbours or sits in an `overflow: hidden` container takes `o-focus-ring-inset`. Test `decisionD24FocusRing`. Details: `doc/openolat-frontend.md` 36.6.
- Selection fills: a selected or hovered row has the hue of the focus colour in a light version, `o-scale-tint($o-focus-color, $step)` (`_functions.scss`): the step of the scale that holds the focus colour (brand ramp first, then a palette hue, then the neutral scale; a colour on no scale gets its own ramp from `o-theme-scale()`). The two steps are set in one place, `$o-selection-hover-step` (default 100) and `$o-selection-step` (default 200) in `_config.scss`; a large area under the pointer (a course list row) reads the subtle fill `$o-bg-hover-subtle` (`bg-hover-subtle`, `$o-selection-hover-subtle-step` default 50, light `#F2F8FF`), the level 1 fill is too heavy there; `$o-selection-step` is the darker step; a step is a text step of the palette (no step 75). Level 1, the light fill = a row under the pointer, the opened row and its details row: `$table-bg-hover` (`bg-hover`, `table-hover-bg`), `$o-table-details-bg` (`table-details-bg`, default the level 1 step). Level 2, the dark fill = the selected row, the opened row under the pointer: `$table-bg-active` (`bg-selected`), default of `$o-table-row-selected-color` (`table-row-selected-bg`), `table-details-bg-hover`. Light `theme1-100` `#E1EDFF` and `theme1-200` `#C8DFFF`, openolat `#DFF0F0` and `#C1E3E4`. The two base colours search the scale of the focus colour first (`$o-token-base-scales`): `--o-base-bg-selected: var(--o-theme1-200)`, not a palette step with the same colour. `table-hover-bg` references `bg-hover`, `table-row-selected-bg` follows `bg-selected` while it has the same colour; the opened row fills read the scale steps and follow neither (`table-details-bg` `var(--o-theme1-100)`, `table-details-bg-hover` `var(--o-theme1-200)`). `table-details-bg-hover` = `o-table-details-bg-hover($o-table-details-bg)` (`_config.scss`): the level 2 fill while the details row has the level 1 fill, else 10% darker than an own `$o-table-details-bg`. The selected fill stays under the pointer (`_table.scss`): `.o_row_selected > td` and `.o_row_selected + .o_table_row_details > td` with `!important`. A selected row under the pointer (also with the pointer on its details row, not on a table in it) gets a soft inner shadow at the top and the bottom: token `table-row-selected-hover-shadow` (`$o-table-row-selected-hover-shadow-color`, default `o-scale-tint($o-focus-color, 700)`, opaque), drawn as two vertical gradients in the cells, `color-mix(in srgb, var(--o-table-row-selected-hover-shadow) 18%, transparent)` fading out over 2px, `background-image ... !important` (an inset `box-shadow` with a blur shades the cell sides and shows the column borders; `!important` keeps it on the sticky columns and the opened row); with an opened details row the top shadow is on the row, the bottom shadow on the details row. The hovered video category comes before the selected one (`_video_edit.scss`): the selected category keeps its fill. A table in a details row is a table of its own: the row rules reach only the cells of their own rows (child combinators), the rules of a scrolled table only the cells of the table in the scroll wrapper (`.o_scrollable_left > :where(.o_scrollable) > :where(table) > * > :where(tr) > .o_col_sticky_left`, `:where()` keeps the specificity); the pointer on a table in a details row changes no fill of the outer table (every details-row hover rule has `:where(:not(:has(table:hover)))` or `:not(:has(+ .o_table_row_details table:hover))`); a link in a cell of the inner table reads `table-link` (chain `:not(.o_table_row_details_container a:not(.o_table_row_details_container td a))`, also `_selectus.scss`), the striped link skips the details row (`tr:nth-of-type(odd):not(.o_table_row_details) a`); its rows have no stripes (no fill at rest, the hover fill under the pointer; sticky columns `table-details-container-bg`); test `nestedTablesKeepTheirOwnRowFills`, screen: members of a curriculum implementation, roles table in the details row. The Bootstrap rule `.table-hover > tbody > tr:hover` reads `table-hover-bg` (`_bootstrap.scss` hands the token to the Bootstrap rules); the Bootstrap `.active` row keeps the Sass value. The text tokens of a row are adjusted to 4.5:1 on the darkest row fill (`o-table-row-darkest-bg()`, `_config.scss`; the shadow is no fill): `table-link`, `badge-row-expanded-link`, `selectus-onhold` and `selectus-mail-disabled` (`neutral-600`), `selectus-rating-{a,b,c}-text`. `text` and `table-link` have pairs on both levels; `text-muted` (`neutral-500`, 4.12:1 and 3.59:1 in light) and `link` (4.47:1 and 3.89:1 in light) have none. `$dropdown-link-hover-bg` stays `neutral-50`. A resting fill never reads a hover token: the category edit button of the video editor (`video-category-edit-bg`, `neutral-50`) and the third level of a portfolio publication list (`portfolio-publication-nested-bg`, `neutral-50`) have own tokens; the rows of the video timeline (`.o_video_timeline_box`, labels and channels in two containers with the same row order) have the fills of a striped table (`:nth-child(odd)` `table-striped-bg`, else `bg`), the active channel `table-row-selected-bg`. Test `selectionFillsFollowTheFocusHue`.

## 6a. Colour Palette (user colour choosers)

One palette in `_palette.scss`: `$o-palette` with 14 hues (red, orange, yellow, lime, green, teal, cyan, blue, violet, magenta, pink, brown, slate, gray) × 10 text steps (50 to 900) and the fill step 450, plus the theme colours `theme1` … `themeN` from `$o-theme-colors` (`_palette_theme.scss`, default `$brand-primary`, Dart Sass >= 1.97.1). Emitted as `--o-{hue}-{step}` on `:root` in `theme.css` and `content.css`, not in `email.css`.

- Fill step 450 (every hue and theme colour): the OKLab midpoint of steps 400 and 500 (`$o-palette-fill-steps: (450: (400, 500))`, `o-palette-mid()`; a map without it gets it at compile time). Fill or shape colour only: white text and the step on white 3.02:1 (violet) to 3.06:1 (brown), step 900 text 5.19:1 (brown) to 5.28:1 (violet). No swatch fill (only the border of a fill at step 400, `o-palette-border-step()`), no `.o_swatch_*` class, no chooser (`Palette.STEPS` = 10 text steps, `Palette.FILL_STEPS` = (450), `Palette.ALL_STEPS`). Automatic step choices skip it (`o-scale-auto-steps()`: nearest, candidates, on-color, shade tokens; `o-palette-darker-step(450)` = 500). A default reads it by name (`o-palette("orange", 450)`) or `o-scale-snap(..., $fill: true)`. Light: `chart-bar-light`, `highscore-bar-myself-hover` (`theme1-450`), `editor-hover-border` (`magenta-450`), `highscore-podium-third-bg` (`orange-450`), `recorder-record` (`red-450`); test `fillStepTokens`.

- Neutral scale (greys, no hue): `_palette_neutral.scss`, `$o-neutral`, 18 steps 0, 25, 50, 100, 150, 200, 250, 300, 400, 450, 500, 600, 700, 750, 800, 900, 950, 1000 (0 white, 1000 black), emitted as `--o-neutral-{step}`. Slate-tinted default; anchors 25/150/250/750/950 = light `bg-subtle`, `border`, `border-strong`, `text`, shadow `#101828`. `$o-neutral-hue` (default 260) and `$o-neutral-chroma` (default 0.038, 0 = pure grey) change the tint in OKLCH, the lightness of each step stays; defaults give the table values exactly. `o-neutral($step)` at compile time. Modules never read a step directly (a semantic or element token reads it). Java skips it (`Palette.NEUTRAL`), the choosers do not offer it.

- `$o-swatches`: `$o-swatches` gives each hue and theme colour the roles `bg`, `fg`, `border`, `soft-bg`, `soft-fg`, `soft-border`, `text` and the variants tint, light, dark (`o_swatch_soft` turns the soft roles into the fill roles). Same luminance per step for all hues. Variant steps soft 50, light 200, tint 300, solid 500 (white text), dark 700; yellow soft 50, light 100, tint 200, solid 300 (dark text), dark 500 (`$o-palette-variant-steps`, `$o-palette-variant-steps-of-hue`). Border = the next step darker than the fill, a fill at 400 (theme colour anchored at 400) gets 450 (`o-palette-border-step()`); no 3:1 rule for swatch borders (3:1 stays for focus rings, form control borders, selection rings). Theme colours keep the exact brand colour as anchor (solid fill). `o-on-color()` picks the foreground and fails the compile below 4.5:1. The class `.o_swatch_{key}` sets `--o-sw-*`; components read `var(--o-sw-bg)` etc. Never add a hex literal for a chooser colour.
- **Chooser sets (`ColorSet`, in code, no configuration):** S = solid red, orange, yellow, green, blue, pink, slate + `theme1` (no chooser yet); M = the 14 hues solid + all theme colours (every chooser, the table styles `b_{key}`, the TinyMCE `color_map` after the neutral steps 0, 200, 450, 600, 750, 1000, badges after gold/silver/bronze); L = 5 variants soft, light, tint, solid, dark per hue and theme colour (no chooser yet; `ColorPickerElement.Presentation.GRID`: rows soft to dark, theme columns after a gap). The colour picker opens the list and the grid in a callout at window level (`ColorPickerPopupRenderer`, like the object selection), never clipped by a dialog, placed like a dropdown (`CalloutSettings.setAlignment()`: list `targetWidth`, grid `edge`; default `center` for all other callouts); `addColorPickerElement(..., WindowControl, colors)`; open and pick submit the form values (callout on the top modal layer, no redraw of the dialog below); a pick sets the hidden field, closes the callout and returns the focus to the button; a pick of the selected colour only closes it. Keys `{hue}`, `{hue}-{variant}`, `theme{n}`, `theme{n}-{variant}`; `ColorService.getColors(ColorSet)`, `toSwatchCssClass()`. `color.list`, `color.default`, `ceditor.table.styles`, `video.marker.styles` are removed from `olat.properties`. Report chart series (`ReportHelper`): solid fill of 13 hues (no gray), no chooser. `.o_day_selected` reads `--o-primary`.
- **Old values:** only swatches render; a stored swatch key renders as itself, any other old key or class is an alias (hue from the name, nearest of the 5 variants): `o_color_*`, `o_video_marker_*`, `o_alert_box_color_*`, `o_cal_{grey,maroon,navy,fuchsia,rebeccapurple,olive}`; `b_gray` renders slate. Alias map in `_palette.scss`, `ColorService.resolveStored()` in Java (test `aliasesAsCompiled`). The upgrader task `MIGRATE COLOR VALUES` (`OLATUpgrade_21_2_0`) rewrites `o_cal_use_config.c_cssclass`, `o_proj_project.p_avatar_css_class`, `o_user.u_initials_css_class`, `o_rm_building.r_color_css` to M keys (values only); the task `MIGRATE COLOR CATEGORIES` rewrites the 8 predefined classes in `o_course_color_category.c_css_class` to `o_swatch_{key}` (`o_colcat_dark_blue` `o_swatch_blue`, `o_colcat_light_blue` `o_swatch_cyan`, `o_colcat_purple` `o_swatch_magenta`, `o_colcat_light_green` `o_swatch_lime`, `o_colcat_dark_green` `o_swatch_green`), `ColorCategoryDAO` seeds them; so `o_proj_avatar_*`, `o_user_initials_*` (except `o_user_initials_grey`), the predefined `o_colcat_*` (except `o_colcat_nocolor`/`inherited`/`course`) and `o_cal_{yellow,orange,red,blue,lime,green}` have no alias any more.
- `modules/_swatches.scss`: `.o_swatch_{key}`, `.o_swatch_soft`, `.o_swatch_light`, `.o_swatch_tint`, `.o_swatch_dark` set `--o-sw-*`. Chooser components (`_colors`, `_cal`, `_course`, `_video*`, `_projects`, `_user`, `_room_management`, `_contenteditor`) read `var(--o-sw-*)`. Old classes (`o_color_*`, `o_cal_*`, `o_colcat_*`, ...) extend the swatch classes via the alias map.
- Java: `Theme.init()` parses `--o-{hue}-{step}` from the selected theme's `theme.css` (fallback `light`) into `Palette`; `ColorService.getPalette()`, `getColors(ColorSet)`, `resolveStored()`, `getNearestKey()`, `toSwatchCssClass()`. No generated file. Used by badges and report series. `getThemeColors()` returns only the theme colours the CSS defines; `resolve("theme3")` falls back to `theme1`.
- Reference: `doc/component-library/colors.html` (all swatches with live contrast values).

## 7. Key SCSS Modules

### Core
| Module | Purpose |
|--------|---------|
| `_bootstrap.scss` | Mixin `o-rules-bootstrap`: includes the Bootstrap 3.4.1 rule mixins, no own rules; the Bootstrap rules read the tokens (test `bootstrapHasNoOwnRules`) |
| `_tooltip`, `_modal`, `_progress`, `_panel`, `_form_bootstrap`, `_buttons`, `_navbar_bootstrap`, `_dropdown`, `_accessibility` | Own rules of the Bootstrap components, included in `o-theme` directly after `o-rules-bootstrap` (OO-10043); `.sr-only` in `_accessibility` (not in `content.css`) |
| `_mixins.scss` | `o-make-message-box`, `o-make-icon`, `o-add-icon`, `o-add-button-hover` |
| `_icons.scss` | Font Awesome 6 definitions, `o_icon` base |
| `_helpers.scss` | Spacing, flex, scrolling, buttons, panels, typography, DnD, skeleton |

### Layout
| Module | Purpose |
|--------|---------|
| `_layout.scss` | `html`/`body` base |
| `_main.scss` | CSS Grid 3-column layout |
| `_navbar.scss` | Top navigation bar |
| `_toolbar.scss` | Breadcrumb + tools bar |
| `_footer.scss` | Footer |
| `_offcanvas.scss` | Mobile right-side menu |

### Components
| Module | Purpose |
|--------|---------|
| `_form.scss` | Form layouts, radio cards, toggles, sliders |
| `_table.scss` | FlexiTable, filters, pagination, sticky columns |
| `_tree.scss` | Menu tree, indentation levels (0-11), DnD |
| `_dialog.scss` | Modal dialogs |
| `_wizard.scss` | Multi-step wizard |
| `_card.scss` | Card layouts, dashboard widgets, fact sheet (**New in 21.1.0**) |
| `_search.scss` | `SearchElement` styles (**New in 21.1.0:** rewritten) |
| `_bento.scss` | Bento grid |
| `_autocomplete.scss` | Auto-complete inputs |
| `_overview_nav.scss` | Overview navigation (**New in 21.2.0**) |
| `_repeatable_field_group.scss` | Repeatable field group (**New in 21.2.0**) |
| `_radial-progress.scss` | Radial and pie progress, segments and markers (**Changed in 21.2.0**) |

### Feature Modules (selection)
| Module | Purpose |
|--------|---------|
| `_contenteditor.scss` | Page builder, drag-drop, inspector |
| `_course.scss` | Course nodes, learning path, assessment |
| `_qti21.scss` | Assessment interactions, review |
| `_cal.scss` | FullCalendar integration |
| `_forum.scss` | Forum messages, quotes |
| `_portfolio_v2.scss` | Portfolio entries, binders |
| `_repository.scss` | Course catalog |
| `_dmz.scss` | Login/registration page |
| `_room_management.scss` | Buildings, rooms, scheduling |
| `_ai_pulse.scss` / `_ai_feedback.scss` | AI activity indicator (`o_ai_pulse`), AI correction marks |
| `_selectus.scss` | Selectus module |

## 8. Key Mixins

```scss
@mixin o-make-message-box($color, $bg)      // Message box with icon + content
@mixin o-alert-variant($bg, $border, $text)  // Alert box styling
@mixin o-make-icon($width, $height, $lh)     // Icon base sizing
@mixin o-add-icon-font($icon, $weight)        // Font Awesome icon assignment
@mixin o-add-icon($selector, $icon, $weight)  // Icon by CSS class
@mixin o-add-button-icon-left($icon, $w)      // Button with left icon
@mixin o-add-button-hover($color)             // Button hover effect
@mixin o-make-glossy-bg($color)               // Gradient background
```

## 9. Responsive Design

Bootstrap 3 breakpoints:
| Breakpoint | Max Width |
|-----------|-----------|
| xs (phone) | < 768px |
| sm (tablet) | < 992px |
| md (desktop) | < 1200px |
| lg (large) | >= 1200px |

Responsive behaviors: navbar → hamburger, left column → offcanvas drawer, tables → horizontal scroll with shadow, toolbar text hides, forms go full-width, card column count reduces. `o_form_two_cols` is 2 columns only from 991px. **New in 21.1.0:** section sub-title rule moves under the title on xs; fact sheet columns via `auto-fill`; table quick search 170px below 540px.

AJAX form data: `o_ffXHREvent()` sends `{name, value}` pairs (all values of checkbox groups).

## 10. Key CSS IDs

| ID | Purpose |
|----|---------|
| `#o_body` | Root body, `.o_dmz` on login page |
| `#o_navbar_wrapper` | Top navigation |
| `#o_main_toolbar` | Toolbar (breadcrumb + tools), **sibling** of `#o_main` |
| `#o_main` | CSS Grid 3-column layout |
| `#o_main_left` | Left column (tree menu, resizable) |
| `#o_main_center` | Center column (content) |
| `#o_main_right` | Right column (sidebar, optional) |
| `#o_footer_wrapper` | Footer |

## 11. Accessibility (chapter 36 of the reference)

- Focus: **Changed in 21.2.0 (OO-9603):** redraw rule in `o_ainvoke()`: command 2 records the focused element (`o_redrawFocusAnchor()`), the end of the response restores it with `o_restoreFocus(o_resolveFocusTarget(anchor))` when the focus is on `body`. Order: command 11 (`o_ffSetFocus()`: first error field only with `validation: true`, set on `EVNT_VALIDATION_NOK` and after a validating `FormLink`; else `formItemId`; weak: error field, `[autofocus]`), dialog return, dialog open focus, redraw rule. Fallback chain: id, row key + slot, table, closest surviving ancestor, never `body`. `o_info.lastFormFocusEl` and `o_can_have_focus` are removed. Skipped while an open `<dialog>` has focus; `o_waitForVisibleThenFocusDialog()` for new dialogs (**New in 21.1.0:** skips clipped elements); `pushdialogfocus`/`popdialogfocus` focus return; skip link `a.sr-only[href="#o_main_container"]`.
- ARIA: `dialog.modal[aria-modal][aria-labelledby=o_md_*]`; dialog opener `role=button aria-haspopup=dialog aria-expanded`; disclosure `role=button aria-expanded aria-controls` + `collapse`; FormToggle `role=switch`; scopes `role=checkbox`; tabs/tree roles; search `role=search`/`searchbox`.
- Modals (**Changed in 21.2.0**): `GuiStackNiceImpl` sends `pushdialogfocus`/`popdialogfocus` for every modal (focus returns to the opener); `o_focusModalField()` moves the open focus to `[autofocus]` or the first text field (skips date, typeahead, combobox fields). No `setFocus(true)` on the first field of a modal form.
- ARIA (**Changed in 21.2.0**): slider `role=slider` with values, progress `role=progressbar` (one segment) or `role=img`, repeatable field group rows `role=group`, breadcrumb and overview navigation `nav[aria-label]`, sortable header `button.o_orderby[aria-label]`.
- Live regions (**New in 21.3.0**, OO-10252): one common region `#o_live_regions` (`sr-only`, rendered once) with `.o_live_polite[role=status]` and `.o_live_assertive[role=alert]`; inside an open modal `o_liveRegion()` uses regions in the topmost `<dialog>` (outside content is inert). `o_announce(text, assertive)` clears the region, writes after 250 ms (1000 ms while typing in a text field); texts of one response are joined, a later response replaces waiting polite texts, errors stay. Sources: server command `announce` (`WindowControl.announce()`/`announceError()`), renderer `<script>o_announce('...')</script>` (FlexiTable, day navigation, countdown), `showInfoBox()`, file chooser (name and size). No own `aria-live`/`role=status`/`role=alert` for a changing text. Local roles left: quiz AI boxes and question pool overlay `role=status`, AI essay correction error `role=alert`.
- Keyboard: `triggerClick(event, enter, space)`; Escape → `o_doEscapeDispatch()` closes the top layer; dropdown: a key on the toggle focuses the first item (Arrow Up: last), Escape returns to the toggle; icon selector entries handle Enter and Space on `keydown` with `preventDefault()` (no form submit); colour picker: a callout, focus on the selected entry, list arrows/Home/End, grid WAI-ARIA keys, Escape and a click outside close, the focus returns to the button.
- Theme: `o-a11y-color()`, `.sr-only` forced black on white, one focus ring for every control (`modules/_focus.scss`, see the colour section), `prefers-reduced-motion` in 10 modules.
- Known gaps: only text fields have `aria-invalid` and `aria-describedby` for the error (not selects, checkboxes, date fields); an element without a stable id falls back to the closest surviving container.

## 12. Info Page Pattern (**New in 21.1.0**, chapter 35)

`.o_info_page > .o_info_page_column_aside (thumbnail, get_started, my_course, events) + .o_info_page_column_main (header, facts, sections, licence, rating)`, items `o_info_page_item`. Mobile: one column, wrappers `display: contents`, `order` 1-10. sm: `1fr auto`. md+: `2fr 1fr`. Print: one column + `.o_info_page_qrcode`.

## 13. Print Styles

`_print.scss` (`@media print`): hides navbar/footer/toolbar/tree, white backgrounds, avoids page breaks in tables/forms (`o_print_break_avoid/before/after`), print header via `#o_print_brand`. **New in 21.1.0:** info page print layout (`.o_info_page`, one column, QR code `.o_info_page_qrcode`).
