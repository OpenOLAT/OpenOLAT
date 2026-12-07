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
package org.olat.core.util;

import java.net.InetAddress;
import java.util.Arrays;

/**
 * An IPv4 or IPv6 address or CIDR range, parsed without DNS lookup.
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public final class IPRange {
	
	private final byte[] network;
	private final int prefix;
	
	private IPRange(byte[] network, int prefix) {
		this.network = network;
		this.prefix = prefix;
	}
	
	/**
	 * @param text An address or a CIDR range, for example 127.0.0.1, ::1 or 10.0.0.0/8
	 * @return The range or null if the text is not an IP literal or a valid CIDR range
	 */
	public static IPRange parse(String text) {
		if (!StringHelper.containsNonWhitespace(text)) {
			return null;
		}
		
		String trimmed = text.trim();
		int slash = trimmed.indexOf('/');
		String addressText = slash < 0 ? trimmed : trimmed.substring(0, slash);
		if (addressText.startsWith("[") && addressText.endsWith("]")) {
			addressText = addressText.substring(1, addressText.length() - 1);
		}
		if (addressText.indexOf('%') >= 0) {
			return null;
		}
		if (addressText.indexOf(':') < 0 && addressText.split("\\.", -1).length != 4) {
			return null;
		}
		
		byte[] bytes;
		try {
			bytes = InetAddress.ofLiteral(addressText).getAddress();
		} catch (IllegalArgumentException e) {
			return null;
		}
		
		int maxPrefix = bytes.length * 8;
		int rangePrefix = maxPrefix;
		if (slash >= 0) {
			String prefixText = trimmed.substring(slash + 1);
			if (!prefixText.matches("\\d{1,3}")) {
				return null;
			}
			rangePrefix = Integer.parseInt(prefixText);
			if (rangePrefix > maxPrefix) {
				return null;
			}
		}
		return new IPRange(mask(bytes, rangePrefix), rangePrefix);
	}
	
	public boolean contains(InetAddress address) {
		return address != null && Arrays.equals(network, mask(address.getAddress(), prefix));
	}
	
	private static byte[] mask(byte[] bytes, int prefix) {
		byte[] masked = new byte[bytes.length];
		for (int i = 0; i < bytes.length; i++) {
			int bits = Math.min(8, Math.max(0, prefix - i * 8));
			masked[i] = (byte)(bytes[i] & (0xFF << (8 - bits)));
		}
		return masked;
	}
	
	@Override
	public int hashCode() {
		return 31 * Arrays.hashCode(network) + prefix;
	}
	
	@Override
	public boolean equals(Object obj) {
		if (this == obj) {
			return true;
		}
		if (obj instanceof IPRange range) {
			return prefix == range.prefix && Arrays.equals(network, range.network);
		}
		return false;
	}
}
