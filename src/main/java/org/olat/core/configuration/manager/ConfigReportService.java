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
package org.olat.core.configuration.manager;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.TreeMap;

import org.apache.logging.log4j.Logger;
import org.olat.core.CoreSpringFactory;
import org.olat.core.configuration.AbstractSpringModule;
import org.olat.core.configuration.ConfigExport;
import org.olat.core.configuration.ConfigFact;
import org.olat.core.configuration.ConfigFactProvider;
import org.olat.core.configuration.ConfigOnOff;
import org.olat.core.configuration.SecretPropertyKeys;
import org.olat.core.helpers.Settings;
import org.olat.core.logging.Tracing;
import org.springframework.aop.framework.AopProxyUtils;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.PropertyPlaceholderHelper;
import org.springframework.util.ReflectionUtils;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * The configuration report of /metrics/config: level 1 the on/off state of
 * each module with ConfigOnOff, level 2 the fields with @ConfigExport, level 3
 * the facts of the ConfigFactProvider beans.
 * <p>
 * The modules and their fields are collected once. Each report reads only the
 * current field values.
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
@Service
public class ConfigReportService {
	
	private static final Logger log = Tracing.createLoggerFor(ConfigReportService.class);
	
	private static final String MODULE_SUFFIX = "module";
	private static final String SHIPPED_PROPERTIES = "/serviceconfig/olat.properties";
	private static final PropertyPlaceholderHelper PLACEHOLDERS = new PropertyPlaceholderHelper("${", "}", ":", null, true);
	
	private final ObjectMapper objectMapper = new ObjectMapper();
	private volatile List<ExportedModule> exportedModules;
	private volatile List<ConfigFactProvider> factProviders;
	
	/**
	 * @param beanName The Spring bean name of a module, for example bigBlueButtonModule
	 * @return The bean name in lower case without the suffix module, for example bigbluebutton
	 */
	public static String toModuleId(String beanName) {
		String id = beanName.toLowerCase(Locale.ROOT);
		return id.endsWith(MODULE_SUFFIX) ? id.substring(0, id.length() - MODULE_SUFFIX.length()) : id;
	}
	
	public ConfigReport getReport() {
		List<ModuleReport> modules = getExportedModules().stream()
				.map(ConfigReportService::toModuleReport)
				.toList();
		String generated = Instant.now().truncatedTo(ChronoUnit.SECONDS).toString();
		return new ConfigReport(generated, Settings.getVersion(), modules, getFacts());
	}
	
	private Map<String, List<ConfigFact>> getFacts() {
		Map<String, List<ConfigFact>> facts = new TreeMap<>();
		for (ConfigFactProvider provider : getFactProviders()) {
			try {
				List<ConfigFact> providerFacts = provider.getFacts();
				facts.computeIfAbsent(provider.getTopic(), topic -> new ArrayList<>()).addAll(providerFacts);
			} catch (Exception e) {
				log.warn("Cannot read the configuration facts of {}", provider.getTopic(), e);
			}
		}
		return facts;
	}
	
	private List<ConfigFactProvider> getFactProviders() {
		List<ConfigFactProvider> providers = factProviders;
		if (providers == null) {
			providers = CoreSpringFactory.getBeansOfType(ConfigFactProvider.class).values().stream()
					.sorted(Comparator.comparing(ConfigFactProvider::getTopic)
							.thenComparing(provider -> AopUtils.getTargetClass(provider).getName()))
					.toList();
			factProviders = providers;
		}
		return providers;
	}
	
	public void writeJson(OutputStream out) throws IOException {
		objectMapper.writeValue(out, getReport());
	}
	
	private static ModuleReport toModuleReport(ExportedModule module) {
		List<Parameter> parameters = module.fields().stream()
				.map(field -> toParameter(module.target(), field))
				.toList();
		Boolean enabled = module.target() instanceof ConfigOnOff onOff ? Boolean.valueOf(onOff.isEnabled()) : null;
		return new ModuleReport(module.id(), module.target().getClass().getName(), enabled, parameters);
	}
	
	private static Parameter toParameter(Object target, ExportedField exportedField) {
		Field field = exportedField.field();
		Object value = ConfigValues.normalize(ReflectionUtils.getField(field, target), field.getType());
		Object defaultValue = exportedField.defaultValue();
		String type = ConfigValues.type(value != null ? value : defaultValue, field.getType());
		return new Parameter(exportedField.key(), type, value, defaultValue, !Objects.equals(value, defaultValue));
	}
	
	private List<ExportedModule> getExportedModules() {
		List<ExportedModule> modules = exportedModules;
		if (modules == null) {
			modules = loadExportedModules();
			exportedModules = modules;
		}
		return modules;
	}
	
	private static List<ExportedModule> loadExportedModules() {
		Properties shipped = loadShippedProperties();
		List<ExportedModule> modules = new ArrayList<>();
		for (Map.Entry<String, AbstractSpringModule> entry : CoreSpringFactory.getBeansOfType(AbstractSpringModule.class).entrySet()) {
			Object target = Objects.requireNonNullElse(AopProxyUtils.getSingletonTarget(entry.getValue()), entry.getValue());
			List<ExportedField> fields = new ArrayList<>();
			for (Field field : getExportFields(target.getClass())) {
				String violation = checkField(target.getClass(), field);
				if (violation == null) {
					fields.add(toExportedField(field, shipped));
				} else {
					log.warn("Configuration parameter not exported: {}", violation);
				}
			}
			if (target instanceof ConfigOnOff || !fields.isEmpty()) {
				modules.add(new ExportedModule(toModuleId(entry.getKey()), target, List.copyOf(fields)));
			}
		}
		modules.sort(Comparator.comparing(ExportedModule::id));
		return List.copyOf(modules);
	}
	
	private static ExportedField toExportedField(Field field, Properties shipped) {
		ReflectionUtils.makeAccessible(field);
		String expression = field.getAnnotation(Value.class).value();
		return new ExportedField(field, getKey(expression), getDefault(expression, field.getType(), shipped));
	}
	
	static Object getDefault(String expression, Class<?> fieldType, Properties shipped) {
		String key = getKey(expression);
		String defaultText = shipped.containsKey(key) ? shipped.getProperty(key) : getInlineDefault(expression);
		if (defaultText != null) {
			defaultText = PLACEHOLDERS.replacePlaceholders(defaultText, shipped);
		}
		return ConfigValues.normalize(defaultText, fieldType);
	}
	
	static List<String> findViolations(Class<?> moduleClass) {
		return getExportFields(moduleClass).stream()
				.map(field -> checkField(moduleClass, field))
				.filter(Objects::nonNull)
				.toList();
	}
	
	private static String checkField(Class<?> moduleClass, Field field) {
		Value value = field.getAnnotation(Value.class);
		if (value == null) {
			return moduleClass.getName() + "." + field.getName() + " has no @Value";
		}
		String key = getKey(value.value());
		if (field.getType() == String.class && (SecretPropertyKeys.isSecret(key) || SecretPropertyKeys.isSecret(field.getName()))) {
			return moduleClass.getName() + "." + field.getName() + " (" + key + ") is a secret";
		}
		return null;
	}
	
	private static List<Field> getExportFields(Class<?> moduleClass) {
		List<Field> fields = new ArrayList<>();
		ReflectionUtils.doWithFields(moduleClass, fields::add, field -> field.isAnnotationPresent(ConfigExport.class));
		return fields;
	}
	
	private static String getKey(String expression) {
		String content = stripPlaceholder(expression);
		int colon = content.indexOf(':');
		return colon < 0 ? content : content.substring(0, colon);
	}
	
	private static String getInlineDefault(String expression) {
		String content = stripPlaceholder(expression);
		int colon = content.indexOf(':');
		return colon < 0 ? null : content.substring(colon + 1);
	}
	
	private static String stripPlaceholder(String expression) {
		return expression.startsWith("${") && expression.endsWith("}")
				? expression.substring(2, expression.length() - 1)
				: expression;
	}
	
	private static Properties loadShippedProperties() {
		Properties properties = new Properties();
		try (InputStream in = ConfigReportService.class.getResourceAsStream(SHIPPED_PROPERTIES)) {
			if (in != null) {
				properties.load(in);
			}
		} catch (IOException e) {
			log.error("Cannot load the shipped properties {}", SHIPPED_PROPERTIES, e);
		}
		return properties;
	}
	
	private record ExportedModule(String id, Object target, List<ExportedField> fields) {
		//
	}
	
	private record ExportedField(Field field, String key, Object defaultValue) {
		//
	}
	
	public record ConfigReport(String generated, String version, List<ModuleReport> modules, Map<String, List<ConfigFact>> facts) {
		//
	}
	
	public record ModuleReport(String module, @JsonProperty("class") String className, Boolean enabled, List<Parameter> parameters) {
		//
	}
	
	public record Parameter(String key, String type, Object value, @JsonProperty("default") Object defaultValue, boolean changed) {
		//
	}
}
