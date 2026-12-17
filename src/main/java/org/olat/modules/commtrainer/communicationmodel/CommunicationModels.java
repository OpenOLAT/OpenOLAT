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
package org.olat.modules.commtrainer.communicationmodel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.olat.modules.commtrainer.CommTrainerModule;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * The registry of the communication models: every model bean, in a fixed
 * order, and the models that the administrator enables in the
 * {@link CommTrainerModule}. The order: the four models of OpenOlat, then
 * further models by key, then the user defined model.
 * <p>
 * The module stores the keys of the enabled models and does not know the
 * models: the module must not depend on beans that depend on it. Change the
 * enabled models here, with {@link #setEnabledModels(Collection)}: it
 * drops the unknown keys.
 * <p>
 * Code without Spring gets the models of OpenOlat with
 * {@link #createBuiltInModels()}.
 *
 * Initial date: 2026-12-10<br>
 * @author gnaegi, https://www.frentix.com
 *
 */
@Service
public class CommunicationModels {

	/** The models of OpenOlat with criteria, in the order of the user interface */
	public static final List<String> BUILT_IN_ORDER = List.of(ActiveListeningModel.KEY,
			MotivationalInterviewingModel.KEY, NonviolentCommunicationModel.KEY, FiveSentenceArgumentationModel.KEY);
	/** All keys of the models of OpenOlat, the user defined model last */
	public static final List<String> BUILT_IN_KEYS = List.of(ActiveListeningModel.KEY,
			MotivationalInterviewingModel.KEY, NonviolentCommunicationModel.KEY, FiveSentenceArgumentationModel.KEY,
			CustomCommunicationModel.KEY);

	private final List<CommunicationModel> models;
	private final Map<String, CommunicationModel> modelsByKey;
	private final CommTrainerModule trainerModule;

	@Autowired
	public CommunicationModels(List<CommunicationModel> models, CommTrainerModule trainerModule) {
		this.models = order(models);
		this.trainerModule = trainerModule;
		Map<String, CommunicationModel> byKey = new LinkedHashMap<>();
		for (CommunicationModel model : this.models) {
			if (byKey.put(model.getKey(), model) != null) {
				throw new IllegalStateException("Communication Trainer: two communication models with the key " + model.getKey());
			}
		}
		modelsByKey = Map.copyOf(byKey);
	}

	/**
	 * @return New instances of the models of OpenOlat in the order of
	 *         {@link #getModels()}, for code without Spring
	 */
	public static List<CommunicationModel> createBuiltInModels() {
		return order(List.of(new ActiveListeningModel(), new MotivationalInterviewingModel(),
				new NonviolentCommunicationModel(), new FiveSentenceArgumentationModel(), new CustomCommunicationModel()));
	}

	/**
	 * @return The models in the order of the user interface
	 */
	static List<CommunicationModel> order(Collection<CommunicationModel> models) {
		return models.stream().sorted(Comparator.comparingInt(CommunicationModels::rank)
				.thenComparing(CommunicationModel::getKey)).toList();
	}

	private static int rank(CommunicationModel model) {
		if (model.isCustom()) {
			return Integer.MAX_VALUE;
		}
		int index = BUILT_IN_ORDER.indexOf(model.getKey());
		return index < 0 ? BUILT_IN_ORDER.size() : index;
	}

	/**
	 * @param key The key of a model, can be <code>null</code>
	 * @return The model, <code>null</code> for an unknown key
	 */
	public CommunicationModel getModel(String key) {
		return key == null ? null : modelsByKey.get(key);
	}

	/**
	 * @return All models in the order of the user interface
	 */
	public List<CommunicationModel> getModels() {
		return models;
	}

	/**
	 * @return The models that the administrator enables, in the order of the
	 *         user interface. At least one: the user defined model if no
	 *         enabled key is known any more.
	 */
	public List<CommunicationModel> getEnabledModels() {
		return enabled(models, trainerModule.getModelKeys());
	}

	/**
	 * @return The keys of {@link #getEnabledModels()}
	 */
	public List<String> getEnabledModelKeys() {
		return getEnabledModels().stream().map(CommunicationModel::getKey).toList();
	}

	/**
	 * @param models The models in their order
	 * @param keys The keys of the enabled models
	 * @return The models with an enabled key, in their order. If none: the
	 *         user defined model, else all models.
	 */
	static List<CommunicationModel> enabled(List<CommunicationModel> models, Collection<String> keys) {
		Set<String> enabledKeys = keys == null ? Set.of() : new HashSet<>(keys);
		List<CommunicationModel> enabled = models.stream().filter(m -> enabledKeys.contains(m.getKey())).toList();
		if (!enabled.isEmpty()) {
			return enabled;
		}
		List<CommunicationModel> custom = models.stream().filter(CommunicationModel::isCustom).toList();
		return custom.isEmpty() ? models : custom;
	}

	/**
	 * @param keys The keys of the models to enable
	 * @return true if the keys are stored, false if none of the keys is the
	 *         key of a model: nothing changes
	 */
	public boolean setEnabledModels(Collection<String> keys) {
		List<String> known = knownKeys(models, keys);
		return !known.isEmpty() && trainerModule.setModelKeys(known);
	}

	/**
	 * @return The keys of the models that are in the list, in the order of
	 *         the models, without the unknown keys
	 */
	static List<String> knownKeys(List<CommunicationModel> models, Collection<String> keys) {
		List<String> known = new ArrayList<>();
		if (keys != null) {
			for (CommunicationModel model : models) {
				if (keys.contains(model.getKey())) {
					known.add(model.getKey());
				}
			}
		}
		return known;
	}
}
