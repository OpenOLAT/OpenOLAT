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
package org.olat.core.gui.themes;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.olat.core.commons.services.color.Palette;
import org.olat.core.dispatcher.impl.StaticMediaDispatcher;
import org.olat.core.gui.render.StringOutput;
import org.olat.core.helpers.GUISettings;
import org.olat.core.helpers.Settings;
import org.apache.logging.log4j.Logger;
import org.olat.core.logging.Tracing;
import org.olat.core.util.WebappHelper;

/**
 * <h3>Description:</h3> A class that represents a GUI theme
 * <p>
 * Initial Date: 31.03.2008 <br>
 * 
 * @author Florian Gnaegi, frentix GmbH, http://www.frentix.com
 */
public class Theme {

	private static final Logger log = Tracing.createLoggerFor(Theme.class);
	
	public static final String DEFAULTTHEME = "light";
	private static final String CUSTOM_JS_FILENAME = "theme.js";
	private static final String CUSTOM_FAVICON_ICO_FILENAME = "favicon.ico"; // legacy
	private static final String CUSTOM_FAVICON_PNG16_FILENAME = "meta/favicon16.png";
	private static final String CUSTOM_FAVICON_PNG32_FILENAME = "meta/favicon32.png";
	private static final String CUSTOM_FAVICON_PNG64_FILENAME = "meta/favicon64.png";
	private static final String CUSTOM_APPICON_PNG180_FILENAME = "meta/appicon180.png";
	private static final String CUSTOM_TILEICON_PNG70_FILENAME = "meta/tileicon70.png";
	private static final String CUSTOM_TILEICON_PNG150_FILENAME = "meta/tileicon150.png";
	private static final String CUSTOM_TILEICON_PNG310_FILENAME = "meta/tileicon310.png";
	private static final String CUSTOM_MANIFEST_FILENAME = "meta/manifest.json";
	private static final String CUSTOM_MS_APPLICATION_CONFIG_FILENAM = "meta/msapplication-config.xml";
	private static final String CUSTOM_EMAIL_CSS_FILENAME = "email.css";
	private static final String THEME_CSS_FILENAME = "theme.css";
	private static final String CUSTOM_SOCIAL_PREVIEW_JPG_FILENAME = "meta/socialpreview.jpg";
	private static final String CUSTOM_SOCIAL_PREVIEW_PNG_FILENAME = "meta/socialpreview.png";

	
	private String identifyer;
	private String baseURI;
	private String relPathToThemesDir;
	private String htmlHeaderElements;
	private String emailCss;
	private Palette palette;
	private File socialPreviewImage;
	private final GUISettings guiSettings;

	/**
	 * Theme is cached and shared with all sessions.
	 * 
	 * @param name
	 *            The unique theme identifyer
	 */
	public Theme(GUISettings guiSettings, String themeIdentifyer) {
		this.guiSettings = guiSettings;
		init(themeIdentifyer);
	}

	/**
	 * @return The identifyer of the theme
	 */
	public String getIdentifyer() {
		return identifyer;
	}

	/**
	 * @return The base URI for this theme, e.g.
	 *         'http://www.myserver.com/olat/raw/61x/themes/default/'
	 */
	public String getBaseURI() {
		return baseURI;
	}

	/**
	 * @return the http header elements used to implement this theme
	 */
	public String renderHTMLHeaderElements() {
		return htmlHeaderElements;
	}
	
	/**
	 * returns the relative path to the custom js <br />
	 * ( check first with <code>hasCustomJS()</code> )<br />
	 * <p>
	 * Example usage:<br />
	 * <br />
	 * 
	 * <code>if (currTheme.hasCustomJS()) <br />
	 * 	  CustomJSComponent customJS = new CustomJSComponent("customThemejs", new String[] { currTheme.getFullPathToCustomJS() });</code>
	 * </p>
	 * 
	 * @return the path to the custom layout js ::
	 *         themes/frentix/theme.js
	 */
	public String getRelPathToCustomJS() {
		return relPathToThemesDir + CUSTOM_JS_FILENAME;
	}
	
	public String getEmailCss() {
		return emailCss;
	}
	
	public File getSocialPreviewImage() {
		return socialPreviewImage;
	}

	/**
	 * @return The colour palette of the theme, read from the custom properties
	 * 		in its theme.css, fallback the palette of the light theme. Null if
	 * 		neither CSS has a palette.
	 */
	public Palette getPalette() {
		return palette;
	}

	/**
	 * Update values in this theme with the values from the given identifyer.
	 * 
	 * @param theme
	 */
	public void init(String themeIdentifyer) {
		this.identifyer = themeIdentifyer;
		// Themes are delivered as static resources by StaticMediaDispatcher
		this.relPathToThemesDir = "themes/" + themeIdentifyer + "/";
		StringOutput themePath = new StringOutput();
		StaticMediaDispatcher.renderStaticURI(themePath, relPathToThemesDir);
		this.baseURI = themePath.toString();
		
		// Build theme header include string with resources available in the theme
		this.htmlHeaderElements = buildHTMLHeaderElements();
		
		this.emailCss = loadEmailCss();
		this.palette = loadPaletteSafely();
		this.socialPreviewImage = loadSocialPreviewImage();
	}

	
	/**
	 * Helper to generate the theme relevant html header elements
	 * @return
	 */
	private String buildHTMLHeaderElements() {
		StringBuilder sb = new StringBuilder(512);
		File themeFolder = getThemeFolder();
		// Include the theme css file
		sb.append("<link id='o_theme_css' href='").append(baseURI).append("theme.css' rel='stylesheet'>\n");
		// Include the email css file. It is necessary because AntiSAMY filters the styles in the OpenOLAT email module.
		Path cssPath = getEmailCssPath();
		if (Files.exists(cssPath)) {
			sb.append("<link id='o_email_css' href='").append(baseURI).append("email.css' rel='stylesheet'>\n");
		}
		// Include custom theme javascript file, for login caroussel, js-based layout patches etc
		if (new File(themeFolder,CUSTOM_JS_FILENAME).exists()) {
			sb.append("<script src='").append(baseURI).append(CUSTOM_JS_FILENAME).append("'></script>\n");
		}
		// Include the favicons in legacy .ico format and others in png format and different resolutions
		if (new File(themeFolder,CUSTOM_FAVICON_ICO_FILENAME).exists()) {	
			sb.append("<link rel='icon' href='").append(baseURI).append(CUSTOM_FAVICON_ICO_FILENAME).append("' type='image/x-icon'>\n");
		}
		if (new File(themeFolder,CUSTOM_FAVICON_PNG16_FILENAME).exists()) {
			sb.append("<link rel='icon' href='").append(baseURI).append(CUSTOM_FAVICON_PNG16_FILENAME).append("' type='image/png' sizes='16x16'>\n");
		}
		if (new File(themeFolder,CUSTOM_FAVICON_PNG32_FILENAME).exists()) {
			sb.append("<link rel='icon' href='").append(baseURI).append(CUSTOM_FAVICON_PNG32_FILENAME).append("' type='image/png' sizes='32x32'>\n");
		}
		if (new File(themeFolder,CUSTOM_FAVICON_PNG64_FILENAME).exists()) {
			sb.append("<link rel='icon' href='").append(baseURI).append(CUSTOM_FAVICON_PNG64_FILENAME).append("' type='image/png' sizes='64x64'>\n");
		}
		// Include high-res apple app/touch icon
		if (new File(themeFolder,CUSTOM_APPICON_PNG180_FILENAME).exists()) {
			sb.append("<link rel='apple-touch-icon' href='").append(baseURI).append(CUSTOM_APPICON_PNG180_FILENAME).append("' type='image/png' sizes='180x180'>\n");
		}
		// Include Google manifest file
		if (new File(themeFolder,CUSTOM_MANIFEST_FILENAME).exists()) {
			sb.append("<link rel='manifest' href='").append(baseURI).append(CUSTOM_MANIFEST_FILENAME).append("'>\n");
		}
		// Include Microsoft application config file (make sure any referenced image in the file has absolute path configuration
		if (new File(themeFolder,CUSTOM_MS_APPLICATION_CONFIG_FILENAM).exists()) {
			sb.append("<meta name='msapplication-config' content='").append(baseURI).append(CUSTOM_MS_APPLICATION_CONFIG_FILENAM).append("'>\n");
		} else {
			sb.append("<meta name='msapplication-TileColor' content='").append("#ffffff").append("'>\n");
			if (new File(themeFolder,CUSTOM_TILEICON_PNG70_FILENAME).exists()) {
				sb.append("<meta name='msapplication-square70x70logo' content='").append(baseURI).append(CUSTOM_TILEICON_PNG70_FILENAME).append("'>\n");
			}
			if (new File(themeFolder,CUSTOM_TILEICON_PNG150_FILENAME).exists()) {
				sb.append("<meta name='msapplication-square150x150logo' content='").append(baseURI).append(CUSTOM_TILEICON_PNG150_FILENAME).append("'>\n");
			}
			if (new File(themeFolder,CUSTOM_TILEICON_PNG310_FILENAME).exists()) {
				sb.append("<meta name='msapplication-square310x310logo' content='").append(baseURI).append(CUSTOM_TILEICON_PNG310_FILENAME).append("'>\n");
			}
		}
		
		return sb.toString();
	}
	
	private File loadSocialPreviewImage() {
		File themeFolder = getThemeFolder();
		File jpg = new File(themeFolder, CUSTOM_SOCIAL_PREVIEW_JPG_FILENAME);
		if (jpg.exists()) {
			return jpg;
		}
		File png = new File(themeFolder, CUSTOM_SOCIAL_PREVIEW_PNG_FILENAME);
		return png.exists()? png: null;
	}
	
	private String loadEmailCss() {
		Path css = getEmailCssPath();
		if (Files.exists(css)) {
			try {
				return new String(Files.readAllBytes(css));
			} catch (IOException e) {
				log.error("Loading the email CSS file of the the theme failed.", e);
			}
		}
		return "";
	}

	/**
	 * The palette is not needed to show the theme: a failure to read it must
	 * not stop the theme, nor the start.
	 *
	 * @return The palette, or null if reading it fails
	 */
	private Palette loadPaletteSafely() {
		try {
			return loadPalette();
		} catch (RuntimeException | LinkageError e) {
			log.warn("Reading the colour palette of the theme failed, the theme has no palette", e);
			return null;
		}
	}

	/**
	 * Reads the palette from the theme.css of the theme. If the file is missing
	 * or has no palette, the palette of the light theme of the release is used.
	 */
	private Palette loadPalette() {
		Path themeCss = getThemeFolder().toPath().resolve(THEME_CSS_FILENAME);
		Palette themePalette = loadPalette(themeCss);
		if (themePalette != null) {
			log.info("Colour palette with {} hues and {} theme colours loaded from the theme: {}",
					themePalette.getHues().size(), themePalette.getThemeColors().size(), themeCss);
			return themePalette;
		}

		Path lightCss = Path.of(getThemesFolderPath(), DEFAULTTHEME, THEME_CSS_FILENAME);
		Palette lightPalette = themeCss.equals(lightCss) ? null : loadPalette(lightCss);
		if (lightPalette != null) {
			// the brand colours of light are not the brand colours of this theme
			lightPalette = lightPalette.withoutThemeColors();
			log.info("Colour palette with {} hues loaded from the fallback theme: {} (no palette in {})",
					lightPalette.getHues().size(), lightCss, themeCss);
		} else {
			log.warn("No colour palette found in {} nor in {}", themeCss, lightCss);
		}
		return lightPalette;
	}

	private Palette loadPalette(Path css) {
		if (Files.isRegularFile(css)) {
			try {
				return Palette.fromCss(new String(Files.readAllBytes(css), StandardCharsets.UTF_8));
			} catch (IOException e) {
				log.error("Loading the CSS file {} of the theme failed.", css, e);
			}
		}
		return null;
	}

	private Path getEmailCssPath() {
		File themeFolder = getThemeFolder();
		return themeFolder.toPath().resolve(CUSTOM_EMAIL_CSS_FILENAME);
	}

	private File getThemeFolder() {
		// 1) lookup theme in release files
		String staticThemesPath = getThemesFolderPath();
		String guiThemIdentifyer = guiSettings.getGuiThemeIdentifyer();
		File themeFolder = new File(staticThemesPath, guiThemIdentifyer);
		if (!themeFolder.exists() && Settings.getGuiCustomThemePath() != null) {
			// 2) fallback to custom themes folder
			themeFolder = new File(Settings.getGuiCustomThemePath(), guiThemIdentifyer);
		}
		return themeFolder;
	}

	private String getThemesFolderPath() {
		String staticThemesPath = WebappHelper.getContextRealPath("/static/themes/");
		if (staticThemesPath == null) {
			staticThemesPath = WebappHelper.getContextRoot() + "/static/themes/";
		}
		return staticThemesPath;
	}
}
