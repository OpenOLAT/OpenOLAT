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
package org.olat.admin.sysinfo.manager;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import javax.management.Attribute;
import javax.management.AttributeList;
import javax.management.AttributeNotFoundException;
import javax.management.DynamicMBean;
import javax.management.MBeanAttributeInfo;
import javax.management.MBeanInfo;
import javax.management.MBeanServer;
import javax.management.MBeanServerFactory;
import javax.management.ObjectName;

import org.junit.Before;
import org.junit.Test;

/**
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class DatabaseStatsManagerTest {
	
	private MBeanServer mBeanServer;
	private final DatabaseStatsManager databaseStatsManager = new DatabaseStatsManager();
	
	@Before
	public void createMBeanServer() {
		mBeanServer = MBeanServerFactory.newMBeanServer();
	}
	
	@Test
	public void shouldReturnMinusOneWithoutPool() throws Exception {
		assertThat(databaseStatsManager.getMaxConnections(mBeanServer)).isEqualTo(-1);
	}
	
	@Test
	public void shouldReadMaxTotalOfDbcp2() throws Exception {
		register("Catalina:type=DataSource,name=dbcp", Map.of("numActive", 3, "numIdle", 2, "maxTotal", 20));
		
		assertThat(databaseStatsManager.getMaxConnections(mBeanServer)).isEqualTo(20);
	}
	
	@Test
	public void shouldReadMaxActiveOfTomcatJdbcPool() throws Exception {
		register("Catalina:type=DataSource,name=tomcat", Map.of("numActive", 3, "maxActive", 30));
		
		assertThat(databaseStatsManager.getMaxConnections(mBeanServer)).isEqualTo(30);
	}
	
	@Test
	public void shouldPreferHikari() throws Exception {
		register("com.zaxxer.hikari:type=PoolConfig (HikariPool-1)", Map.of("MaximumPoolSize", 15));
		register("com.zaxxer.hikari:type=Pool (HikariPool-1)", Map.of("ActiveConnections", 1));
		register("Catalina:type=DataSource,name=dbcp", Map.of("maxTotal", 20));
		
		assertThat(databaseStatsManager.getMaxConnections(mBeanServer)).isEqualTo(15);
	}
	
	private void register(String objectName, Map<String, Integer> attributes) throws Exception {
		mBeanServer.registerMBean(new TestPool(attributes), new ObjectName(objectName));
	}
	
	private record TestPool(Map<String, Integer> attributes) implements DynamicMBean {
		
		@Override
		public Object getAttribute(String attribute) throws AttributeNotFoundException {
			if (!attributes.containsKey(attribute)) {
				throw new AttributeNotFoundException(attribute);
			}
			return attributes.get(attribute);
		}
		
		@Override
		public void setAttribute(Attribute attribute) {
			//
		}
		
		@Override
		public AttributeList getAttributes(String[] names) {
			return new AttributeList();
		}
		
		@Override
		public AttributeList setAttributes(AttributeList list) {
			return new AttributeList();
		}
		
		@Override
		public Object invoke(String actionName, Object[] params, String[] signature) {
			return null;
		}
		
		@Override
		public MBeanInfo getMBeanInfo() {
			MBeanAttributeInfo[] infos = attributes.keySet().stream()
					.map(name -> new MBeanAttributeInfo(name, Integer.class.getName(), name, true, false, false))
					.toArray(MBeanAttributeInfo[]::new);
			return new MBeanInfo(TestPool.class.getName(), "Test pool", infos, null, null, null);
		}
	}
}
