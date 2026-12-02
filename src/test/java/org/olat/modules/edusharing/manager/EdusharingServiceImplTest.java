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
package org.olat.modules.edusharing.manager;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.mockito.Spy;
import org.olat.core.id.Identity;
import org.olat.core.id.OLATResourceable;
import org.olat.core.util.cache.CacheWrapper;
import org.olat.core.util.resource.OresHelper;
import org.olat.modules.edusharing.EdusharingClient;
import org.olat.modules.edusharing.EdusharingConversionService;
import org.olat.modules.edusharing.EdusharingException;
import org.olat.modules.edusharing.EdusharingHtmlElement;
import org.olat.modules.edusharing.EdusharingHtmlService;
import org.olat.modules.edusharing.EdusharingModule;
import org.olat.modules.edusharing.EdusharingProvider;
import org.olat.modules.edusharing.EdusharingUsage;
import org.olat.modules.edusharing.Ticket;

/**
 * 
 * Initial date: 1 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class EdusharingServiceImplTest {
	
	private static final String IDENTIFIER = "c10079b1";
	private static final String HTML = "<p><img data-es_identifier='" + IDENTIFIER + "' data-es_objecturl='ccrep://repo/node' /></p>";
	
	@Mock
	private EdusharingModule edusharingModule;
	@Mock
	private EdusharingUsageDAO usageDao;
	@Mock
	private EdusharingClient client;
	@Mock
	private EdusharingConversionService conversionService;
	@Mock
	private EdusharingUserFactory userFactory;
	@Mock
	private CacheWrapper<Long, Ticket> ticketCache;
	@Mock
	private Identity identity;
	@Mock
	private EdusharingProvider provider;
	@Spy
	private EdusharingHtmlService htmlService = new EdusharingHtmlServiceImpl();
	
	@InjectMocks
	private EdusharingServiceImpl sut;
	
	private final OLATResourceable ores = OresHelper.createOLATResourceableInstance("RepositoryEntry", Long.valueOf(2));
	
	@Before
	public void setUp() {
		MockitoAnnotations.openMocks(this);
		when(edusharingModule.isEnabled()).thenReturn(Boolean.TRUE);
		when(provider.getOlatResourceable()).thenReturn(ores);
		when(provider.getSubPath()).thenReturn("repository-info");
	}
	
	@Test
	public void shouldRegisterUsageWithSameIdentifier() throws Exception {
		sut.registerUsages(identity, HTML, provider);
		
		ArgumentCaptor<EdusharingHtmlElement> elementCaptor = ArgumentCaptor.forClass(EdusharingHtmlElement.class);
		verify(client).createUsage(any(), any());
		verify(usageDao).create(any(), elementCaptor.capture(), any(), any());
		assertThat(elementCaptor.getValue().getIdentifier()).isEqualTo(IDENTIFIER);
	}
	
	@Test
	public void shouldNotRegisterUsageTwiceAtSamePlace() throws Exception {
		EdusharingUsage usage = mock(EdusharingUsage.class);
		when(usage.getIdentifier()).thenReturn(IDENTIFIER);
		when(usageDao.loadByResoureable(ores, "repository-info")).thenReturn(List.of(usage));
		
		sut.registerUsages(identity, HTML, provider);
		
		verify(client, never()).createUsage(any(), any());
		verify(usageDao, never()).create(any(), any(EdusharingHtmlElement.class), any(), any());
	}
	
	@Test
	public void shouldReuseUsageOfSameCourse() throws Exception {
		EdusharingUsage usage = mock(EdusharingUsage.class);
		when(usage.getOlatResourceable()).thenReturn(ores);
		when(usageDao.loadUsagesByIdentifier(IDENTIFIER)).thenReturn(List.of(usage));
		
		sut.registerUsages(identity, HTML, provider);
		
		verify(client, never()).createUsage(any(), any());
		verify(usageDao).create(any(), any(EdusharingHtmlElement.class), any(), any());
	}
	
	@Test
	public void shouldCreateUsageForOtherCourse() throws Exception {
		EdusharingUsage usage = mock(EdusharingUsage.class);
		when(usage.getOlatResourceable()).thenReturn(OresHelper.createOLATResourceableInstance("RepositoryEntry", Long.valueOf(3)));
		when(usageDao.loadUsagesByIdentifier(IDENTIFIER)).thenReturn(List.of(usage));
		
		sut.registerUsages(identity, HTML, provider);
		
		verify(client).createUsage(any(), any());
	}
	
	@Test
	public void shouldContinueIfUsageCreationFails() throws Exception {
		doThrow(new EdusharingException()).when(client).createUsage(any(), any());
		
		sut.registerUsages(identity, HTML + HTML.replace(IDENTIFIER, "d10079b1"), provider);
		
		verify(client, times(2)).createUsage(any(), any());
		verify(usageDao, never()).create(any(), any(EdusharingHtmlElement.class), any(), any());
	}
	
	@Test
	public void shouldNotRegisterUsagesIfDisabled() throws Exception {
		when(edusharingModule.isEnabled()).thenReturn(Boolean.FALSE);
		
		sut.registerUsages(identity, HTML, provider);
		
		verify(client, never()).createUsage(any(), any());
	}
	
}
