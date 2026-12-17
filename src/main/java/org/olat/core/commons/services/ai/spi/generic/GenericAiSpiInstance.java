/**
 * <a href="https://www.openolat.org">
 * OpenOlat - Online Learning and Training</a><br>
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
package org.olat.core.commons.services.ai.spi.generic;

import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.apache.logging.log4j.Logger;
import org.olat.core.commons.services.ai.AiApiKeySPI;
import org.olat.core.commons.services.ai.AiEmbeddingSPI;
import org.olat.core.commons.services.ai.manager.LangChain4jHttpClientBuilder;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.logging.Tracing;
import org.olat.core.util.StringHelper;

import dev.langchain4j.model.chat.Capability;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.openai.OpenAiEmbeddingModel;
import dev.langchain4j.model.openai.OpenAiModelCatalog;

/**
 * A single instance of a generic OpenAI-compatible AI provider. Multiple
 * instances can coexist, each configured with its own base URL, API key,
 * and model list. Uses the OpenAI-compatible LangChain4j client which
 * works with vLLM, Ollama, LiteLLM, NeuralMagic, and similar servers.
 *
 * Initial date: 09.03.2026<br>
 *
 * @author Florian Gnägi, gnaegi, https://www.frentix.com
 *
 */
public class GenericAiSpiInstance implements AiEmbeddingSPI, AiApiKeySPI {
	private static final Logger log = Tracing.createLoggerFor(GenericAiSpiInstance.class);

	private final int instanceId;
	private final GenericAiSPI parent;

	private String name;
	private String baseUrl;
	private String apiKey;
	private String models;
	private boolean enabled;

	// True for the preset instance (id 0) defined via olat.properties. Its
	// values can still be overridden in the admin UI, but it cannot be deleted.
	private boolean preset;

	GenericAiSpiInstance(int instanceId, GenericAiSPI parent) {
		this.instanceId = instanceId;
		this.parent = parent;
	}

	void load(String name, String baseUrl, String apiKey, String models, boolean enabled) {
		this.name = name;
		this.baseUrl = baseUrl;
		this.apiKey = apiKey;
		this.models = models;
		this.enabled = enabled;
	}

	@Override
	public String getId() {
		return "Generic_" + instanceId;
	}

	@Override
	public String getName() {
		return StringHelper.containsNonWhitespace(name) ? name : "Generic #" + instanceId;
	}

	@Override
	public boolean isEnabled() {
		return enabled;
	}

	@Override
	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
		parent.setInstanceProperty(instanceId, "enabled", String.valueOf(enabled));
	}

	@Override
	public Controller createAdminController(UserRequest ureq, WindowControl wControl, boolean readOnly) {
		return new GenericAiSpiAdminController(ureq, wControl, this, readOnly);
	}

	@Override
	public ChatModel buildChatModel(String modelName, int maxTokens) {
		return buildChatModel(modelName, maxTokens, null);
	}

	@Override
	public ChatModel buildChatModel(String modelName, int maxTokens, Duration timeout) {
		return chatModelBuilder(modelName, maxTokens, timeout).build();
	}

	@Override
	public ChatModel buildChatModel(String modelName, int maxTokens, Duration timeout, int maxRetries) {
		// no retry of the library and none of the Apache HttpClient with 0
		return chatModelBuilder(modelName, maxTokens, timeout).maxRetries(Integer.valueOf(maxRetries))
				.httpClientBuilder(new LangChain4jHttpClientBuilder().automaticRetries(maxRetries > 0)).build();
	}

	private OpenAiChatModel.OpenAiChatModelBuilder chatModelBuilder(String modelName, int maxTokens, Duration timeout) {
		var builder = OpenAiChatModel.builder()
				.httpClientBuilder(new LangChain4jHttpClientBuilder())
				.baseUrl(baseUrl)
				.modelName(modelName)
				.maxCompletionTokens(maxTokens)
				.supportedCapabilities(Set.of(Capability.RESPONSE_FORMAT_JSON_SCHEMA));
		if (StringHelper.containsNonWhitespace(apiKey)) {
			builder.apiKey(apiKey);
		} else {
			builder.apiKey("no-key");
		}
		if (timeout != null) {
			builder.timeout(timeout);
		}
		return builder;
	}

	@Override
	public List<String> getAvailableModels() {
		if (StringHelper.containsNonWhitespace(baseUrl)) {
			try {
				List<String> serverModels = fetchModelsFromServer(apiKey);
				if (!serverModels.isEmpty()) {
					return serverModels;
				}
			} catch (Exception e) {
				log.debug("Could not fetch models from generic server [{}], using configured list", getName(), e);
			}
		}
		return getModelList();
	}

	@Override
	public String getApiKey() {
		return apiKey;
	}

	@Override
	public void setApiKey(String apiKey) {
		this.apiKey = apiKey;
		parent.setInstanceProperty(instanceId, "api.key", apiKey);
	}

	@Override
	public List<String> verifyApiKey(String testApiKey) throws Exception {
		if (!StringHelper.containsNonWhitespace(baseUrl)) {
			throw new IllegalStateException("Base URL is not configured");
		}
		return fetchModelsFromServer(testApiKey);
	}

	@Override
	public String getAdminTitleI18nKey() {
		return "ai.generic.title";
	}

	@Override
	public String getAdminDescI18nKey() {
		return "ai.generic.desc";
	}

	@Override
	public String getAdminApiKeyI18nKey() {
		return "ai.generic.apikey";
	}

	public int getInstanceId() {
		return instanceId;
	}

	/**
	 * @return true if this is the preset instance (id 0) defined via
	 *         olat.properties. Preset instances cannot be deleted in the UI.
	 */
	public boolean isPreset() {
		return preset;
	}

	void setPreset(boolean preset) {
		this.preset = preset;
	}

	public String getBaseUrl() {
		return baseUrl;
	}

	public void setBaseUrl(String baseUrl) {
		this.baseUrl = baseUrl;
		parent.setInstanceProperty(instanceId, "base.url", baseUrl);
	}

	public String getModels() {
		return models;
	}

	public void setModels(String models) {
		this.models = models;
		parent.setInstanceProperty(instanceId, "models", models);
	}

	public void setName(String name) {
		this.name = name;
		parent.setInstanceProperty(instanceId, "name", name);
	}

	public void delete() {
		parent.deleteInstance(instanceId);
	}

	private List<String> fetchModelsFromServer(String key) throws Exception {
		var builder = OpenAiModelCatalog.builder()
				.httpClientBuilder(new LangChain4jHttpClientBuilder())
				.baseUrl(baseUrl);
		if (StringHelper.containsNonWhitespace(key)) {
			builder.apiKey(key);
		} else {
			builder.apiKey("no-key");
		}
		return builder.build()
				.listModels()
				.stream()
				.map(m -> m.name())
				.sorted()
				.collect(Collectors.toList());
	}

	List<String> getModelList() {
		if (!StringHelper.containsNonWhitespace(models)) {
			return List.of();
		}
		return Arrays.stream(models.split(","))
				.map(String::trim)
				.filter(StringHelper::containsNonWhitespace)
				.toList();
	}

	@Override
	public boolean isEmbeddingEnabled() {
		return enabled && StringHelper.containsNonWhitespace(baseUrl);
	}

	@Override
	public EmbeddingModel buildEmbeddingModel(String modelName) {
		var builder = OpenAiEmbeddingModel.builder()
				.httpClientBuilder(new LangChain4jHttpClientBuilder())
				.baseUrl(baseUrl)
				.modelName(modelName);
		if (StringHelper.containsNonWhitespace(apiKey)) {
			builder.apiKey(apiKey);
		} else {
			builder.apiKey("no-key");
		}
		return builder.build();
	}

	@Override
	public List<String> getAvailableEmbeddingModels() {
		return getAvailableModels();
	}

	@Override
	public int getEmbeddingDimension(String modelName) {
		return -1;
	}
}
