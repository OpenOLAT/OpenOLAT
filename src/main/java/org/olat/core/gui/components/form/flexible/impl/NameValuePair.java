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
package org.olat.core.gui.components.form.flexible.impl;

import org.olat.core.util.StringHelper;

/**
 * 
 * Initial date: 12.02.2013<br>
 * @author srosse, stephane.rosse@frentix.com, http://www.frentix.com
 *
 */
public class NameValuePair {
	
	private final String name;
	private final String value;
	
	public NameValuePair(String name, String value) {
		this.name = name;
		this.value = value;
	}
	
	public NameValuePair(String name, int value) {
		this(name, Integer.toString(value));
	}
	
	public NameValuePair(String name, long value) {
		this(name, Long.toString(value));
	}
	
	/**
	 * The latest version of Tomcat (11.0.30) drops request where the parameter
	 * name is empty.
	 * 
	 * @return true if name is empty
	 */
	public boolean hasName() {
		return StringHelper.containsNonWhitespace(name);
	}

	public String getName() {
		return name;
	}

	public String getValue() {
		return value;
	}
}