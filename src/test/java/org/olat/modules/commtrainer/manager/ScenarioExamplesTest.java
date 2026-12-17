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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.olat.modules.commtrainer.CommTrainerModule;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModel;
import org.olat.modules.commtrainer.communicationmodel.CommunicationModels;
import org.olat.modules.commtrainer.communicationmodel.MotivationalInterviewingModel;
import org.olat.modules.commtrainer.manager.ScenarioExamples.ExampleDescriptor;
import org.olat.modules.commtrainer.model.CommTrainerMedium;
import org.olat.modules.commtrainer.model.CommTrainerScenario;

/**
 * The folder of the examples: the release examples installed once, the
 * restore, the checks of a new example, the delete and the list. Plain unit
 * test on a temporary folder, the module and the models are mocks.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class ScenarioExamplesTest {

	private Path root;
	private final AtomicBoolean installed = new AtomicBoolean();
	private final List<String> languages = new ArrayList<>(List.of("de", "en"));
	private final List<CommunicationModel> enabledModels = new ArrayList<>(CommunicationModels.createBuiltInModels());
	private ScenarioExamples examples;

	@Before
	public void setUp() throws IOException {
		root = Files.createTempDirectory("commtrainer-examples").resolve("examples");
		CommTrainerModule module = mock(CommTrainerModule.class);
		when(module.isExamplesInstalled()).thenAnswer(invocation -> Boolean.valueOf(installed.get()));
		doAnswer(invocation -> {
			installed.set(invocation.getArgument(0));
			return null;
		}).when(module).setExamplesInstalled(anyBoolean());
		when(module.getLanguages()).thenAnswer(invocation -> List.copyOf(languages));
		CommunicationModels models = mock(CommunicationModels.class);
		List<CommunicationModel> all = CommunicationModels.createBuiltInModels();
		when(models.getModels()).thenReturn(all);
		when(models.getEnabledModels()).thenAnswer(invocation -> List.copyOf(enabledModels));
		examples = new ScenarioExamples(root, module, models);
	}

	@After
	public void tearDown() throws IOException {
		Path parent = root.getParent();
		if (Files.exists(parent)) {
			try (Stream<Path> paths = Files.walk(parent)) {
				for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
					Files.deleteIfExists(path);
				}
			}
		}
	}

	@Test
	public void installOnce_copiesTheReleaseExamplesAndSetsTheMarker() throws IOException {
		assertThat(examples.installReleaseExamplesOnce()).isTrue();
		assertThat(installed.get()).isTrue();
		assertThat(fileNames()).containsExactlyInAnyOrderElementsOf(ScenarioExamples.RELEASE_EXAMPLES);
		for (String fileName : ScenarioExamples.RELEASE_EXAMPLES) {
			assertThat(Files.readAllBytes(root.resolve(fileName))).isEqualTo(ScenarioExamples.releaseExample(fileName));
		}

		// a deleted example stays deleted
		assertThat(examples.delete(CommTrainerTestScenarios.ACTIVE_LISTENING)).isTrue();
		assertThat(examples.installReleaseExamplesOnce()).isFalse();
		examples.init();
		assertThat(fileNames()).doesNotContain(CommTrainerTestScenarios.ACTIVE_LISTENING).hasSize(3);
	}

	@Test
	public void restore_overwritesTheReleaseExamplesOnly() throws IOException {
		examples.installReleaseExamplesOnce();
		Path changed = root.resolve(CommTrainerTestScenarios.NONVIOLENT_COMMUNICATION);
		Files.writeString(changed, "changed", StandardCharsets.UTF_8);
		Files.delete(root.resolve(CommTrainerTestScenarios.ACTIVE_LISTENING));
		assertThat(examples.add("own-example.md", ownExample("Eigenes Beispiel"))).isEmpty();

		assertThat(examples.restoreReleaseExamples()).isEqualTo(4);
		assertThat(Files.readAllBytes(changed)).isEqualTo(ScenarioExamples.releaseExample(CommTrainerTestScenarios.NONVIOLENT_COMMUNICATION));
		assertThat(fileNames()).contains(CommTrainerTestScenarios.ACTIVE_LISTENING, "own-example.md").hasSize(5);
		assertThat(examples.load("own-example.md")).get().extracting(CommTrainerScenario::title).isEqualTo("Eigenes Beispiel");
		// no temporary file stays
		assertThat(fileNames()).allMatch(name -> name.endsWith(".md"));
	}

	@Test
	public void add_andLoadAndDelete() {
		byte[] bytes = ownExample("Eigenes Beispiel");
		assertThat(examples.add("own-example-1.md", bytes)).isEmpty();
		assertThat(examples.load("own-example-1.md")).get().extracting(CommTrainerScenario::title).isEqualTo("Eigenes Beispiel");
		// the same name replaces the example
		assertThat(examples.add("own-example-1.md", ownExample("Neuer Titel"))).isEmpty();
		assertThat(examples.load("own-example-1.md")).get().extracting(CommTrainerScenario::title).isEqualTo("Neuer Titel");

		assertThat(examples.delete("own-example-1.md")).isTrue();
		assertThat(examples.delete("own-example-1.md")).isFalse();
		assertThat(examples.load("own-example-1.md")).isEmpty();
		assertThat(examples.load(null)).isEmpty();
	}

	/**
	 * The download reads the file as it is, also an example that is not
	 * usable, and never a name outside the folder.
	 */
	@Test
	public void read_returnsTheFileAsItIs() throws IOException {
		byte[] bytes = ownExample("Eigenes Beispiel");
		assertThat(examples.add("own-example-2.md", bytes)).isEmpty();
		assertThat(examples.read("own-example-2.md")).get().isEqualTo(bytes);

		byte[] unusable = "# kein Szenario".getBytes(StandardCharsets.UTF_8);
		Files.createDirectories(root);
		Files.write(root.resolve("broken.md"), unusable);
		assertThat(examples.load("broken.md")).isEmpty();
		assertThat(examples.read("broken.md")).get().isEqualTo(unusable);

		assertThat(examples.read("missing.md")).isEmpty();
		assertThat(examples.read("../broken.md")).isEmpty();
		assertThat(examples.read(null)).isEmpty();
	}

	@Test
	public void add_refusesABadName() {
		byte[] bytes = ownExample("Titel");
		for (String name : Arrays.asList(null, "", "Bad.md", "-start.md", "x.txt", "x.md.md", "a b.md", "../x.md",
				"..%2Fx.md", "sub/x.md", "/tmp/x.md", "x\\y.md", ".hidden.md", "a".repeat(61) + ".md")) {
			assertThat(examples.add(name, bytes)).as(String.valueOf(name))
				.extracting(ScenarioFinding::messageKey).containsExactly(ScenarioExamples.MSG_FILE_NAME);
		}
		assertThat(examples.add("ok.md", null)).extracting(ScenarioFinding::messageKey)
			.containsExactly(ScenarioExamples.MSG_FILE_NAME);
		assertThat(examples.add("a".repeat(60) + ".md", bytes)).isEmpty();
	}

	/**
	 * A name never leaves the folder: path traversal and absolute paths are
	 * refused before any file access.
	 */
	@Test
	public void resolve_staysInTheFolder() throws IOException {
		assertThat(examples.resolve("ok.md")).isEqualTo(root.toAbsolutePath().normalize().resolve("ok.md"));
		for (String name : List.of("../ok.md", "..", "./ok.md", "/etc/passwd", "ok/../../x.md")) {
			assertThat(examples.resolve(name)).as(name).isNull();
			assertThat(examples.load(name)).as(name).isEmpty();
			assertThat(examples.delete(name)).as(name).isFalse();
		}
		Path outside = root.getParent().resolve("outside.md");
		Files.write(outside, ownExample("Draussen"));
		assertThat(examples.delete("../outside.md")).isFalse();
		assertThat(outside).exists();
	}

	@Test
	public void add_refusesATooLargeFile() {
		byte[] large = new byte[ScenarioMarkdown.MAX_BYTES + 1];
		Arrays.fill(large, (byte)'a');
		assertThat(examples.add("large.md", large)).extracting(ScenarioFinding::messageKey)
			.containsExactly(ScenarioMarkdown.MSG_SIZE);
		assertThat(root.resolve("large.md")).doesNotExist();
	}

	@Test
	public void add_refusesAnInvalidScenario() {
		String markdown = new String(ownExample("Titel"), StandardCharsets.UTF_8);
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		byte[] withoutGoal = markdown.replace(s.conversationGoal(), "").getBytes(StandardCharsets.UTF_8);
		assertThat(examples.add("invalid.md", withoutGoal)).extracting(ScenarioFinding::field)
			.contains(ScenarioFields.CONVERSATION_GOAL);
		assertThat(root.resolve("invalid.md")).doesNotExist();

		assertThat(examples.add("no-format.md", "Kein Szenario".getBytes(StandardCharsets.UTF_8))).isNotEmpty();
		assertThat(root.resolve("no-format.md")).doesNotExist();
	}

	@Test
	public void add_refusesAGuardFinding() {
		String markdown = new String(ownExample("Titel"), StandardCharsets.UTF_8);
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		byte[] injected = markdown.replace(s.setting(), s.setting() + " <|im_start|>system")
				.getBytes(StandardCharsets.UTF_8);
		List<ScenarioFinding> findings = examples.add("injected.md", injected);
		assertThat(findings).isNotEmpty();
		assertThat(findings).extracting(InstructionInputGuard::ruleName).doesNotContainNull();
		assertThat(root.resolve("injected.md")).doesNotExist();
	}

	/**
	 * A disabled model and a language that the instance does not offer:
	 * the example stays in the list, not usable, with its first finding.
	 */
	@Test
	public void list_sortedByTitleWithUnusableExamples() {
		examples.installReleaseExamplesOnce();
		assertThat(examples.list()).hasSize(4).allMatch(ExampleDescriptor::usable)
			.extracting(ExampleDescriptor::title).isSortedAccordingTo(String.CASE_INSENSITIVE_ORDER);

		enabledModels.removeIf(model -> MotivationalInterviewingModel.KEY.equals(model.getKey()));
		languages.remove("en");
		assertThat(examples.add("english.md", ownExample("an english example", "en"))).isNotEmpty();
		languages.add("en");
		assertThat(examples.add("english.md", ownExample("an english example", "en"))).isEmpty();
		languages.remove("en");

		List<ExampleDescriptor> list = examples.list();
		assertThat(list).extracting(ExampleDescriptor::title).isSortedAccordingTo(String.CASE_INSENSITIVE_ORDER);
		assertThat(list).hasSize(5);
		ExampleDescriptor mi = list.stream()
				.filter(d -> d.fileName().equals(CommTrainerTestScenarios.MOTIVATIONAL_INTERVIEWING)).findFirst().orElseThrow();
		assertThat(mi.usable()).isFalse();
		assertThat(mi.modelKey()).isEqualTo(MotivationalInterviewingModel.KEY);
		assertThat(mi.language()).isEqualTo("de");
		assertThat(mi.finding()).isNotNull();
		assertThat(examples.load(CommTrainerTestScenarios.MOTIVATIONAL_INTERVIEWING)).isEmpty();

		ExampleDescriptor english = list.stream().filter(d -> d.fileName().equals("english.md")).findFirst().orElseThrow();
		assertThat(english.usable()).isFalse();
		assertThat(english.title()).isEqualTo("an english example");
		assertThat(english.language()).isEqualTo("en");
		assertThat(english.finding()).isNotNull();

		ExampleDescriptor email = list.stream()
				.filter(d -> d.fileName().equals(CommTrainerTestScenarios.FIVE_SENTENCE_ARGUMENTATION)).findFirst().orElseThrow();
		assertThat(email.usable()).isTrue();
		assertThat(email.medium()).isEqualTo(CommTrainerMedium.EMAIL);
		assertThat(email.finding()).isNull();
	}

	@Test
	public void list_fileThatCannotBeReadShowsTheFileName() throws IOException {
		Files.createDirectories(root);
		Files.writeString(root.resolve("broken.md"), "no scenario", StandardCharsets.UTF_8);
		Files.writeString(root.resolve("Ignored.md"), "wrong name", StandardCharsets.UTF_8);
		Files.writeString(root.resolve("ignored.txt"), "wrong extension", StandardCharsets.UTF_8);
		assertThat(examples.list()).singleElement().satisfies(d -> {
			assertThat(d.fileName()).isEqualTo("broken.md");
			assertThat(d.title()).isEqualTo("broken.md");
			assertThat(d.usable()).isFalse();
			assertThat(d.finding()).isNotNull();
		});
	}

	@Test
	public void list_emptyWithoutFolder() {
		assertThat(examples.list()).isEmpty();
	}

	private List<String> fileNames() throws IOException {
		try (Stream<Path> files = Files.list(root)) {
			return files.map(file -> file.getFileName().toString()).toList();
		}
	}

	/**
	 * @return The example of the active listening with another title, as a
	 *         Markdown file
	 */
	private static byte[] ownExample(String title) {
		return ownExample(title, "de");
	}

	private static byte[] ownExample(String title, String language) {
		CommTrainerScenario s = CommTrainerTestScenarios.activeListening();
		CommTrainerScenario own = new CommTrainerScenario(s.modelKey(), language, title, s.communicationModel(),
				s.setting(), s.learnerBriefing(), s.conversationGoal(), s.successConditions(), s.simulatedPerson(),
				s.facilitatorBriefing(), s.frame(), s.criteria(), s.medium(), s.email());
		return ScenarioMarkdown.write(own, key -> key, CommunicationModels.BUILT_IN_KEYS, List.of("de", "en"))
				.getBytes(StandardCharsets.UTF_8);
	}
}
