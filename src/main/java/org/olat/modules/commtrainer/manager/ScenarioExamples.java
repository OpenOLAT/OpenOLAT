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
package org.olat.modules.commtrainer.manager;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.annotation.PostConstruct;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.modules.bc.FolderModule;
import org.olat.core.logging.Tracing;
import org.olat.modules.commtrainer.CommTrainerModule;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown.ImportRules;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown.Problem;
import org.olat.modules.commtrainer.manager.ScenarioMarkdown.Reading;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * The examples of scenarios of the instance: Markdown files of
 * {@link ScenarioMarkdown} in one folder of the shared file system
 * (<code>bcroot/commtrainer/examples</code>), thus all nodes of a cluster
 * see the same files.
 * <p>
 * The examples of the release ({@link #RELEASE_EXAMPLES}) are on the
 * classpath. The first start copies them into the folder and sets a marker
 * in the {@link CommTrainerModule}: an example that the administrator
 * deletes stays deleted. {@link #restoreReleaseExamples()} writes them
 * again and overwrites only the files of the same name.
 * <p>
 * {@link #list()} and {@link #load(String)} parse the files on each call:
 * only the course editor and the administration need them, never a
 * Learner. An example with a model that is unknown or not enabled, or in a
 * language that is not a language of the scenarios, stays in the list and
 * is not usable. {@link #add(String, byte[])} accepts only a file name of
 * {@link #FILE_NAME} and a file that passes the parser, the checks of the
 * editor and the input guard. The service never resolves a name outside its
 * folder.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Service
public class ScenarioExamples {

	private static final Logger log = Tracing.createLoggerFor(ScenarioExamples.class);

	/** The most files of the folder that the list reads */
	public static final int MAX_FILES = 100;
	/** The name of an example: lower case letters, digits and hyphens, at most 60 characters, and .md */
	public static final Pattern FILE_NAME = Pattern.compile("[a-z0-9][a-z0-9-]{0,59}\\.md");
	/** The examples of the release on the classpath, in the folder <code>_resources</code> of this package */
	public static final List<String> RELEASE_EXAMPLES = List.of(
			"example-active-listening-de.md",
			"example-motivational-interviewing-de.md",
			"example-nonviolent-communication-de.md",
			"example-five-sentence-argumentation-de.md");

	/** Message of a refused file name */
	public static final String MSG_FILE_NAME = "examples.error.file.name";
	/** Message of a full folder, argument: {@link #MAX_FILES} */
	public static final String MSG_TOO_MANY = "examples.error.too.many";
	/** Message of a file that cannot be read */
	public static final String MSG_UNREADABLE = "examples.error.unreadable";

	/**
	 * The light description of one example for a list.
	 *
	 * @param fileName The file name in the folder
	 * @param title The title of the scenario, the file name if the file
	 *        cannot be read
	 * @param modelKey The key of the communication model, <code>null</code> if unknown
	 * @param language The language code, <code>null</code> if unknown
	 * @param medium The medium, <code>null</code> if unknown
	 * @param usable true if a new scenario can start from this example
	 * @param finding The first finding of an example that is not usable,
	 *        else <code>null</code>
	 */
	public record ExampleDescriptor(String fileName, String title, String modelKey, String language,
			CommTrainerMedium medium, boolean usable, ScenarioFinding finding) {
		//
	}

	/**
	 * @param scenario The scenario of the file, <code>null</code> if the
	 *        parser refused it
	 * @param findings Why the file is not usable, empty for a usable file
	 */
	record Checked(CommTrainerScenario scenario, List<ScenarioFinding> findings) {

		Checked {
			findings = List.copyOf(findings);
		}

		boolean isUsable() {
			return scenario != null && findings.isEmpty();
		}
	}

	@Autowired
	private FolderModule folderModule;
	@Autowired
	private CommTrainerModule trainerModule;
	@Autowired
	private CommunicationModels communicationModels;

	/** The folder of a test, <code>null</code> for the folder of the instance */
	private final Path testRoot;

	public ScenarioExamples() {
		testRoot = null;
	}

	/**
	 * Test seam: the service without Spring.
	 */
	ScenarioExamples(Path root, CommTrainerModule trainerModule, CommunicationModels communicationModels) {
		this.testRoot = root;
		this.trainerModule = trainerModule;
		this.communicationModels = communicationModels;
	}

	@PostConstruct
	void init() {
		try {
			installReleaseExamplesOnce();
		} catch (RuntimeException e) {
			log.error("Communication Trainer: the examples of the release cannot be installed", e);
		}
	}

	/**
	 * Copies the examples of the release into the folder if they were never
	 * installed, and sets the marker.
	 *
	 * @return true if the examples were copied now
	 */
	public boolean installReleaseExamplesOnce() {
		if (trainerModule.isExamplesInstalled()) {
			return false;
		}
		restoreReleaseExamples();
		trainerModule.setExamplesInstalled(true);
		return true;
	}

	/**
	 * Writes the examples of the release into the folder. A file of the same
	 * name is overwritten, the other files stay.
	 *
	 * @return The number of written files
	 */
	public int restoreReleaseExamples() {
		int written = 0;
		for (String fileName : RELEASE_EXAMPLES) {
			try {
				write(fileName, releaseExample(fileName));
				written++;
			} catch (IOException | IllegalStateException e) {
				log.error("Communication Trainer: the example {} cannot be written", fileName, e);
			}
		}
		return written;
	}

	/**
	 * @return The examples of the folder, at most {@link #MAX_FILES}, sorted by
	 *         title. Reads and checks every file.
	 */
	public List<ExampleDescriptor> list() {
		List<ExampleDescriptor> descriptors = new ArrayList<>();
		for (Path file : files()) {
			descriptors.add(describe(file));
		}
		descriptors.sort(Comparator.comparing(ExampleDescriptor::title, String.CASE_INSENSITIVE_ORDER)
				.thenComparing(ExampleDescriptor::fileName));
		return descriptors;
	}

	/**
	 * @param fileName The file name of an example
	 * @return The scenario of the example, empty if the name is invalid, the
	 *         file is missing or the example is not usable
	 */
	public Optional<CommTrainerScenario> load(String fileName) {
		Path file = resolve(fileName);
		if (file == null || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
			return Optional.empty();
		}
		Checked checked = check(file);
		return checked.isUsable() ? Optional.of(checked.scenario()) : Optional.empty();
	}

	/**
	 * @param fileName The file name of an example
	 * @return The content of the file as it is, also of an example that is
	 *         not usable; empty if the name is invalid, the file is missing
	 *         or larger than {@link ScenarioMarkdown#MAX_BYTES}
	 */
	public Optional<byte[]> read(String fileName) {
		Path file = resolve(fileName);
		try {
			if (file == null || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)
					|| Files.size(file) > ScenarioMarkdown.MAX_BYTES) {
				return Optional.empty();
			}
			return Optional.of(Files.readAllBytes(file));
		} catch (IOException e) {
			log.warn("Communication Trainer: the example {} cannot be read", fileName);
			return Optional.empty();
		}
	}

	/**
	 * Adds an example, or replaces the example of the same name. The file
	 * must pass the limits and the structure rules of the parser, the checks
	 * of the editor and the input guard.
	 *
	 * @param fileName The file name, see {@link #FILE_NAME}
	 * @param bytes The content of the file
	 * @return The findings, empty if the example is stored
	 */
	public List<ScenarioFinding> add(String fileName, byte[] bytes) {
		Path file = resolve(fileName);
		if (file == null || bytes == null) {
			return List.of(ScenarioFinding.of(null, MSG_FILE_NAME));
		}
		if (!Files.exists(file, LinkOption.NOFOLLOW_LINKS) && files().size() >= MAX_FILES) {
			return List.of(ScenarioFinding.of(null, MSG_TOO_MANY, Integer.valueOf(MAX_FILES)));
		}
		Checked checked = check(bytes, importRules(), trainerModule.getLanguages());
		if (!checked.isUsable()) {
			return checked.findings();
		}
		try {
			write(fileName, bytes);
		} catch (IOException e) {
			log.error("Communication Trainer: the example {} cannot be written", fileName, e);
			return List.of(ScenarioFinding.of(null, MSG_UNREADABLE));
		}
		return List.of();
	}

	/**
	 * @param fileName The file name of an example
	 * @return true if the example was deleted
	 */
	public boolean delete(String fileName) {
		Path file = resolve(fileName);
		if (file == null) {
			return false;
		}
		try {
			return Files.deleteIfExists(file);
		} catch (IOException e) {
			log.error("Communication Trainer: the example {} cannot be deleted", fileName, e);
			return false;
		}
	}

	/**
	 * @param fileName A file name of {@link #RELEASE_EXAMPLES}
	 * @return The content of the example of the release
	 * @throws IllegalStateException if the file is missing
	 */
	public static byte[] releaseExample(String fileName) {
		if (!RELEASE_EXAMPLES.contains(fileName)) {
			throw new IllegalStateException("Communication Trainer: no example of the release: " + fileName);
		}
		try (InputStream in = ScenarioExamples.class.getResourceAsStream("_resources/" + fileName)) {
			if (in == null) {
				throw new IllegalStateException("Communication Trainer: the example of the release is missing: " + fileName);
			}
			return in.readAllBytes();
		} catch (IOException e) {
			throw new IllegalStateException("Communication Trainer: the example of the release cannot be read: " + fileName, e);
		}
	}

	/**
	 * Parses and checks the content of an example.
	 *
	 * @param bytes The content of the file
	 * @param rules The models and the languages that the file can name
	 * @param languages The languages of the scenarios
	 * @return The scenario and the findings
	 */
	static Checked check(byte[] bytes, ImportRules rules, List<String> languages) {
		Reading reading = ScenarioMarkdown.read(bytes, rules);
		if (reading.problem() != null) {
			return new Checked(null, List.of(finding(reading.problem())));
		}
		CommTrainerScenario scenario = ScenarioMarkdown.apply(reading.imported(), null, false).scenario();
		List<ScenarioFinding> findings = InstructionInputGuard.addGuardFindings(
				ScenarioValidator.check(scenario, Integer.MAX_VALUE, languages), scenario);
		return new Checked(scenario, findings);
	}

	private Checked check(Path file) {
		try {
			if (Files.size(file) > ScenarioMarkdown.MAX_BYTES) {
				return new Checked(null, List.of(ScenarioFinding.of(null, ScenarioMarkdown.MSG_SIZE,
						Integer.valueOf(ScenarioMarkdown.MAX_BYTES / 1024))));
			}
			return check(Files.readAllBytes(file), importRules(), trainerModule.getLanguages());
		} catch (IOException e) {
			log.warn("Communication Trainer: the example {} cannot be read", file.getFileName());
			return new Checked(null, List.of(ScenarioFinding.of(null, MSG_UNREADABLE)));
		}
	}

	private ExampleDescriptor describe(Path file) {
		String fileName = file.getFileName().toString();
		Checked checked = check(file);
		CommTrainerScenario s = checked.scenario();
		if (s == null) {
			// refused by the rules of the instance: the model, the language and the title of the file, if it can be read
			s = lenient(file);
		}
		ScenarioFinding first = checked.findings().isEmpty() ? null : checked.findings().get(0);
		if (s == null) {
			return new ExampleDescriptor(fileName, fileName, null, null, null, false, first);
		}
		String title = s.title() == null || s.title().isBlank() ? fileName : s.title();
		return new ExampleDescriptor(fileName, title, s.modelKey(), s.language(), s.medium(), checked.isUsable(), first);
	}

	/**
	 * @return The scenario of the file read with every known model and every
	 *         language code, <code>null</code> if the file cannot be read so
	 */
	private CommTrainerScenario lenient(Path file) {
		try {
			if (Files.size(file) > ScenarioMarkdown.MAX_BYTES) {
				return null;
			}
			List<String> allLanguages = Arrays.stream(Locale.getISOLanguages())
					.filter(CommunicationModel::isLanguage).toList();
			List<CommunicationModel> models = communicationModels.getModels();
			Reading reading = ScenarioMarkdown.read(Files.readAllBytes(file), ImportRules.of(models, models, allLanguages));
			return reading.problem() == null ? ScenarioMarkdown.apply(reading.imported(), null, false).scenario() : null;
		} catch (IOException e) {
			return null;
		}
	}

	private ImportRules importRules() {
		return ImportRules.of(communicationModels.getModels(), communicationModels.getEnabledModels(),
				trainerModule.getLanguages());
	}

	private static ScenarioFinding finding(Problem problem) {
		return new ScenarioFinding(null, problem.messageKey(), problem.args());
	}

	/**
	 * @return The files of the examples, at most {@link #MAX_FILES}, sorted by
	 *         name
	 */
	private List<Path> files() {
		Path root = root();
		List<Path> files = new ArrayList<>();
		if (!Files.isDirectory(root)) {
			return files;
		}
		try (DirectoryStream<Path> stream = Files.newDirectoryStream(root, "*.md")) {
			for (Path file : stream) {
				if (FILE_NAME.matcher(file.getFileName().toString()).matches()
						&& Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
					files.add(file);
				}
			}
		} catch (IOException e) {
			log.error("Communication Trainer: the folder of the examples cannot be read", e);
		}
		files.sort(Comparator.comparing(file -> file.getFileName().toString()));
		return files.size() > MAX_FILES ? new ArrayList<>(files.subList(0, MAX_FILES)) : files;
	}

	/**
	 * @param fileName The file name of an example
	 * @return The path of the file in the folder, <code>null</code> if the
	 *         name is invalid or leaves the folder
	 */
	Path resolve(String fileName) {
		if (fileName == null || !FILE_NAME.matcher(fileName).matches()) {
			return null;
		}
		Path root = root().toAbsolutePath().normalize();
		Path file = root.resolve(fileName).normalize();
		return root.equals(file.getParent()) ? file : null;
	}

	/**
	 * Writes the file over a temporary file in the same folder: a reader never
	 * sees half a file.
	 */
	private void write(String fileName, byte[] bytes) throws IOException {
		Path file = resolve(fileName);
		if (file == null) {
			throw new IOException("Invalid file name");
		}
		Files.createDirectories(file.getParent());
		Path temp = file.resolveSibling("." + UUID.randomUUID() + ".tmp");
		try {
			Files.write(temp, bytes);
			try {
				Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	/**
	 * @return The folder of the examples
	 */
	Path root() {
		if (testRoot != null) {
			return testRoot;
		}
		return Paths.get(folderModule.getCanonicalRoot(), "commtrainer", "examples");
	}
}
