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
package org.olat.core.commons.services.ai.conversation;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.junit.Test;

/**
 * The dependency rules of the conversation engine and the Communication
 * Trainer, read from the source tree (<code>src/main/java</code>):
 * <ul>
 * <li>the engine imports nothing of the course and nothing of the
 * Communication Trainer,</li>
 * <li>the module of the Communication Trainer imports nothing of the
 * course: the course element is in the course,</li>
 * <li>a <code>model</code> package imports no <code>manager</code> and no
 * <code>ui</code> package, in both layers.</li>
 * </ul>
 *
 * Initial date: 2026-11-30<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
public class PackageDependencyTest {

	private static final Path SOURCES = Path.of("src", "main", "java");
	private static final Path ENGINE = SOURCES.resolve(Path.of("org", "olat", "core", "commons", "services", "ai", "conversation"));
	private static final Path TRAINER = SOURCES.resolve(Path.of("org", "olat", "modules", "commtrainer"));

	@Test
	public void noClassInConversationImportsCourse() {
		List<Path> files = javaFiles(ENGINE);
		assertThat(files).as("the engine package has classes").isNotEmpty();
		assertThat(imports(files, "org.olat.course")).as("imports of the course in the engine").isEmpty();
	}

	@Test
	public void noClassInConversationImportsTrainer() {
		List<Path> files = javaFiles(ENGINE);
		assertThat(files).as("the engine package has classes").isNotEmpty();
		assertThat(imports(files, "org.olat.modules.commtrainer")).as("imports of the trainer in the engine").isEmpty();
	}

	@Test
	public void noClassInTrainerModuleImportsCourse() {
		List<Path> files = javaFiles(TRAINER);
		assertThat(files).as("the trainer module has classes").isNotEmpty();
		assertThat(imports(files, "org.olat.course")).as("imports of the course in the trainer module").isEmpty();
	}

	/**
	 * @return The import lines of the files into the package and its sub packages
	 */
	private static List<String> imports(List<Path> files, String packageName) {
		List<String> violations = new ArrayList<>();
		for (Path file : files) {
			for (String line : lines(file)) {
				String trimmed = line.strip();
				if (trimmed.startsWith("import " + packageName + ".") || trimmed.startsWith("import static " + packageName + ".")) {
					violations.add(file + ": " + trimmed);
				}
			}
		}
		return violations;
	}

	/**
	 * The rule holds for every <code>model</code> package that a layer has.
	 * The test names no package of the engine: it passes with and without
	 * a model package of the engine.
	 */
	@Test
	public void modelImportsNoManagerOrUi() {
		List<Path> files = new ArrayList<>(modelFiles(TRAINER));
		assertThat(files).as("the trainer model package has classes").isNotEmpty();
		files.addAll(modelFiles(ENGINE));

		List<String> violations = new ArrayList<>();
		for (Path file : files) {
			for (String line : lines(file)) {
				String trimmed = line.strip();
				if (trimmed.startsWith("import ") && (trimmed.contains(".manager.") || trimmed.contains(".ui."))) {
					violations.add(file + ": " + trimmed);
				}
			}
		}
		assertThat(violations).as("imports of manager or ui in a model package").isEmpty();
	}

	/**
	 * @return The Java files of all packages named <code>model</code> below the directory
	 */
	private static List<Path> modelFiles(Path dir) {
		return javaFiles(dir).stream()
				.filter(file -> file.getParent() != null && "model".equals(file.getParent().getFileName().toString()))
				.toList();
	}

	private static List<Path> javaFiles(Path dir) {
		if (!Files.isDirectory(dir)) {
			return List.of();
		}
		try (Stream<Path> paths = Files.walk(dir)) {
			return paths.filter(p -> p.toString().endsWith(".java")).sorted().toList();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static List<String> lines(Path file) {
		try {
			return Files.readAllLines(file, StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
