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
package org.olat.core.dispatcher.mapper.manager;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.logging.log4j.Logger;
import org.olat.core.dispatcher.DispatcherModule;
import org.olat.core.dispatcher.mapper.Mapper;
import org.olat.core.dispatcher.mapper.MapperService;
import org.olat.core.dispatcher.mapper.model.PersistedMapper;
import org.olat.core.id.Identity;
import org.olat.core.logging.Tracing;
import org.olat.core.util.Encoder;
import org.olat.core.util.StringHelper;
import org.olat.core.util.UserSession;
import org.olat.core.util.WebappHelper;
import org.olat.core.util.cache.CacheWrapper;
import org.olat.core.util.coordinate.CoordinatorManager;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 
 * @author srosse, stephane.rosse@frentix.com, http://www.frentix.com
 */
@Service("mapperService")
public class MapperServiceImpl implements MapperService, InitializingBean {
	
	private static final Logger log = Tracing.createLoggerFor(MapperServiceImpl.class);
	
	private Map<MapperKey,Mapper> mapperKeyToMapper = new ConcurrentHashMap<>();
	private Map<String,List<MapperKey>> sessionIdToMapperKeys = new ConcurrentHashMap<>();

	private CacheWrapper<String, Mapper> mapperCache;
	private CacheWrapper<String,SandboxedMapper> sandboxMapperCache;
	
	@Autowired
	private MapperDAO mapperDao;
	@Autowired
	private CoordinatorManager coordinatorManager;
	
	@Override
	public void afterPropertiesSet() throws Exception {
		mapperCache = coordinatorManager.getCoordinator().getCacher().getCache(MapperService.class.getSimpleName(), "mapper");
		sandboxMapperCache = coordinatorManager.getCoordinator().getCacher().getCache(MapperService.class.getSimpleName(), "sandboxedmapper");
	}
	
	@Override
	public int inMemoryCount() {
		return mapperKeyToMapper.size() + sessionIdToMapperKeys.size();
	}

	@Override
	public MapperKey register(UserSession session, Mapper mapper) {
		String mapid = UUID.randomUUID().toString().replace("-", "");
		mapid = Encoder.md5hash(mapid);
		
		MapperKey mapperKey = new MapperKey(session, mapid);
		mapperKeyToMapper.put(mapperKey, mapper);
		if(session == null) {
			mapperKey.setUrl(WebappHelper.getServletContextPath() + DispatcherModule.PATH_MAPPED + mapid);
			return mapperKey;
		}
		
		String sessionId = session.getSessionId();
		sessionIdToMapperKeys
			.computeIfAbsent(sessionId, sid -> new ArrayList<>())
			.add(mapperKey);
		if(mapper instanceof Serializable sMapper) {
			mapperDao.persistMapper(sessionId, mapid, sMapper, -1);
		}
		mapperKey.setUrl(WebappHelper.getServletContextPath() + DispatcherModule.PATH_MAPPED + mapid);
		return mapperKey;
	}	

	/**
	 * Cacheable mapper, not session dependant
	 */
	@Override
	public MapperKey register(UserSession session, String mapperId, Mapper mapper) {
		return register(session, mapperId, mapper, -1);
	}

	@Override
	public MapperKey register(UserSession session, String mapperId, Mapper mapper, int expirationTime) {
		String encryptedMapId = Encoder.md5hash(mapperId);
		MapperKey mapperKey = new MapperKey(session, encryptedMapId);
		boolean alreadyLoaded = mapperKeyToMapper.containsKey(mapperKey);
		if(mapper instanceof Serializable sMapper) {
			if(alreadyLoaded) {
				if(!mapperDao.updateConfiguration(encryptedMapId, sMapper, expirationTime)) {
					mapperDao.persistMapper(null, encryptedMapId, sMapper, expirationTime);
				}
			} else {
				PersistedMapper persistedMapper = mapperDao.loadByMapperId(encryptedMapId);
				if(persistedMapper == null) {
					mapperDao.persistMapper(null, encryptedMapId, sMapper, expirationTime);
				} else {
					mapperDao.updateConfiguration(encryptedMapId, sMapper, expirationTime);
				}
			}
		} else if(expirationTime > 0) {
			mapperCache.put(encryptedMapId, mapper, expirationTime, expirationTime);
		}
		
		if(session != null) {
			sessionIdToMapperKeys
				.computeIfAbsent(mapperKey.getSessionId(), sid -> new ArrayList<>())
				.add(mapperKey);
		}
		
		mapperKeyToMapper.put(mapperKey, mapper);
		mapperKey.setUrl(WebappHelper.getServletContextPath() + DispatcherModule.PATH_MAPPED + encryptedMapId);
		
		log.debug("Mappers: with key: {} with sessions: {}", mapperKeyToMapper.size(), sessionIdToMapperKeys.size());
		
		return mapperKey;
	}

	@Override
	public boolean isSandbox(String id) {
		int index = id.indexOf(DispatcherModule.PATH_MAPPED);
		if(index >= 0) {
			id = id.substring(index + DispatcherModule.PATH_MAPPED.length(), id.length());
		}
		return sandboxMapperCache.containsKey(id);
	}

	@Override
	public MapperKey sandbox(UserSession session, String mapperId, Mapper mapper) {
		String encryptedMapId = Encoder.md5hash(mapperId);
		MapperKey mapperKey = new MapperKey(session, encryptedMapId);
		mapperKey.setUrl(WebappHelper.getServletContextPath() + DispatcherModule.PATH_MAPPED + encryptedMapId);
		String token = UUID.randomUUID().toString();
		mapperKey.setToken(token);
		sandboxMapperCache.put(encryptedMapId, new SandboxedMapper(session, mapper, token));
		return mapperKey;
	}

	@Override
	public synchronized Mapper getSandboxMapper(UserSession newSession, String id, String token) {
		if(sandboxMapperCache.containsKey(id)) {
			SandboxedMapper sandboxedMapper = sandboxMapperCache.get(id);
			Mapper mapper = sandboxedMapper.mapper();
			UserSession parentSession = sandboxedMapper.usess();
			if(newSession.getIdentity() != null && !newSession.getIdentity().equals(parentSession.getIdentity())) {
				return null;
			}

			if(token != null && sandboxedMapper.token() != null && token.equals(sandboxedMapper.token())) {
				// Transfer the user session only once
				if(newSession.getIdentity() == null && newSession.getSessionInfo() == null) {
					Identity identity = parentSession.getIdentity();
					if(identity != null) {
						Tracing.setIdentity(identity);
						newSession.setIdentity(identity);
						newSession.setRoles(parentSession.getRoles());
					}
					newSession.setLocale(parentSession.getLocale());
					parentSession.addSandboxSession(newSession);
				}
			
				MapperKey mapperKey = new MapperKey(parentSession, id);// sandbox() returns a MapperKey with the parent session
				mapperKeyToMapper.putIfAbsent(mapperKey, mapper);
				sessionIdToMapperKeys
					.computeIfAbsent(mapperKey.getSessionId(), sid -> new ArrayList<>())
					.add(mapperKey);
				sandboxedMapper.consumeToken();
			}
			return mapper;
		}
		return null;
	}

	@Override
	public Mapper getMapperById(UserSession session, String id) {
		if(!StringHelper.containsNonWhitespace(id)) {
			return null;
		}
		
		int index = id.indexOf(DispatcherModule.PATH_MAPPED);
		if(index >= 0) {
			id = id.substring(index + DispatcherModule.PATH_MAPPED.length(), id.length());
		}
		
		MapperKey mapperKey = new MapperKey(session, id);
		Mapper mapper = mapperKeyToMapper.get(mapperKey);
		if(mapper == null) {
			mapper = mapperCache.get(id);
			if(mapper == null) {
				mapper = mapperDao.retrieveMapperById(id);
				if(mapper != null) {
					mapperCache.put(id, mapper);
				}
			}
		}
		return mapper;
	}

	@Override
	public void slayZombies() {
		Calendar cal = Calendar.getInstance();
		cal.add(Calendar.HOUR_OF_DAY, -6);
		mapperDao.deleteMapperByDate(cal.getTime());
	}

	@Override
	public void cleanUp(String sessionId) {
		List<MapperKey> mapKeys = sessionIdToMapperKeys.remove(sessionId);
		if(mapKeys != null && !mapKeys.isEmpty()) {
			for(MapperKey mapKey:mapKeys) {
				Mapper mapper = mapperKeyToMapper.remove(mapKey);
				if(mapper instanceof Serializable sMapper) {
					mapperDao.updateConfiguration(mapKey.getMapperId(), sMapper, -1);
				}
				sandboxMapperCache.remove(mapKey.getMapperId());
			}
		}
		
		log.debug("Mappers: with key: {} with sessions: {} sandboxed: {}", mapperKeyToMapper.size(), sessionIdToMapperKeys.size(), sandboxMapperCache.size());
	}
	
	@Override
	public void cleanUp(List<MapperKey> mapperKeys) {
		if(mapperKeys == null || mapperKeys.isEmpty()) return;
		for(MapperKey mapperKey:mapperKeys) {
			Mapper mapper = mapperKeyToMapper.remove(mapperKey);
			if(mapper instanceof Serializable sMapper) {
				mapperDao.updateConfiguration(mapperKey.getMapperId(), sMapper, -1);
			}
			sandboxMapperCache.remove(mapperKey.getMapperId());
		}
		
		log.debug("Mappers: with key: {} with sessions: {} sandboxed: {}", mapperKeyToMapper.size(), sessionIdToMapperKeys.size(), sandboxMapperCache.size());
	}
}