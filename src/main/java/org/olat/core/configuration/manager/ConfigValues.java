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

import java.util.regex.Pattern;

import org.olat.core.util.StringHelper;
import org.springframework.util.ClassUtils;

/**
 * Normalises the values of the configuration report: a text true, false,
 * enabled or disabled becomes a boolean, a number text in a number field
 * becomes a number, blank text becomes null and the user info of a URL is
 * removed.
 *
 * Initial date: 4 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public final class ConfigValues {
	
	private static final Pattern URL_USER_INFO = Pattern.compile("(?<=://)[^/?#\\s]*@");
	
	private ConfigValues() {
		//
	}
	
	public static Object normalize(Object value, Class<?> fieldType) {
		Class<?> type = ClassUtils.resolvePrimitiveIfNecessary(fieldType);
		if (value instanceof String text) {
			return normalizeText(text, type);
		}
		if (value instanceof Integer || value instanceof Long || value instanceof Short || value instanceof Byte) {
			return Long.valueOf(((Number)value).longValue());
		}
		if (value instanceof Float floatValue) {
			return Double.valueOf(floatValue.toString());
		}
		return value;
	}
	
	private static Object normalizeText(String text, Class<?> type) {
		if (!StringHelper.containsNonWhitespace(text)) {
			return null;
		}
		String trimmed = text.trim();
		if ("true".equalsIgnoreCase(trimmed) || "enabled".equalsIgnoreCase(trimmed)) {
			return Boolean.TRUE;
		}
		if ("false".equalsIgnoreCase(trimmed) || "disabled".equalsIgnoreCase(trimmed)) {
			return Boolean.FALSE;
		}
		try {
			if (type == Integer.class || type == Long.class || type == Short.class || type == Byte.class) {
				return Long.valueOf(trimmed);
			}
			if (type == Double.class || type == Float.class) {
				return Double.valueOf(trimmed);
			}
		} catch (NumberFormatException e) {
			//
		}
		return URL_USER_INFO.matcher(text).replaceAll("");
	}
	
	public static String type(Object value, Class<?> fieldType) {
		Class<?> type = value != null ? value.getClass() : ClassUtils.resolvePrimitiveIfNecessary(fieldType);
		if (type == Boolean.class) {
			return "boolean";
		}
		if (type == Long.class || type == Integer.class || type == Short.class || type == Byte.class) {
			return "integer";
		}
		if (Number.class.isAssignableFrom(type)) {
			return "number";
		}
		return "string";
	}
}
