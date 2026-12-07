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

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetAddress;

import org.junit.Test;

/**
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class IPRangeTest {
	
	@Test
	public void shouldRejectInvalidText() {
		assertThat(IPRange.parse(null)).isNull();
		assertThat(IPRange.parse("")).isNull();
		assertThat(IPRange.parse("  ")).isNull();
		assertThat(IPRange.parse("localhost")).isNull();
		assertThat(IPRange.parse("abc")).isNull();
		assertThat(IPRange.parse("10.0.0.256")).isNull();
		assertThat(IPRange.parse("127.1")).isNull();
		assertThat(IPRange.parse("fe80::1%en0")).isNull();
		assertThat(IPRange.parse("10.0.0.0/33")).isNull();
		assertThat(IPRange.parse("::1/129")).isNull();
		assertThat(IPRange.parse("10.0.0.0/")).isNull();
		assertThat(IPRange.parse("10.0.0.0/-1")).isNull();
		assertThat(IPRange.parse("10.0.0.0/a")).isNull();
	}
	
	@Test
	public void shouldMatchSingleIPv4Address() {
		IPRange range = IPRange.parse("127.0.0.1");
		
		assertThat(range.contains(address("127.0.0.1"))).isTrue();
		assertThat(range.contains(address("127.0.0.2"))).isFalse();
		assertThat(range.contains(address("::ffff:127.0.0.1"))).isTrue();
		assertThat(range.contains(null)).isFalse();
	}
	
	@Test
	public void shouldMatchSingleIPv6Address() {
		assertThat(IPRange.parse("::1").contains(address("0:0:0:0:0:0:0:1"))).isTrue();
		assertThat(IPRange.parse("[::1]").contains(address("::1"))).isTrue();
		assertThat(IPRange.parse("::1").contains(address("::2"))).isFalse();
		assertThat(IPRange.parse("::1").contains(address("127.0.0.1"))).isFalse();
	}
	
	@Test
	public void shouldMatchIPv4Range() {
		IPRange range = IPRange.parse(" 10.0.0.0/8 ");
		
		assertThat(range.contains(address("10.1.2.3"))).isTrue();
		assertThat(range.contains(address("10.255.1.2"))).isTrue();
		assertThat(range.contains(address("11.0.0.1"))).isFalse();
		assertThat(range.contains(address("fd00::1"))).isFalse();
		assertThat(IPRange.parse("192.168.1.10/32").contains(address("192.168.1.11"))).isFalse();
	}
	
	@Test
	public void shouldMatchIPv6Range() {
		assertThat(IPRange.parse("fd00::/8").contains(address("fd12:3456::1"))).isTrue();
		assertThat(IPRange.parse("fd00::/8").contains(address("fe80::1"))).isFalse();
		assertThat(IPRange.parse("fe80::/10").contains(address("fe80::1"))).isTrue();
	}
	
	@Test
	public void shouldMatchWholeFamilyWithPrefixZero() {
		assertThat(IPRange.parse("0.0.0.0/0").contains(address("8.8.8.8"))).isTrue();
		assertThat(IPRange.parse("0.0.0.0/0").contains(address("::1"))).isFalse();
		assertThat(IPRange.parse("::/0").contains(address("2001:db8::1"))).isTrue();
	}
	
	@Test
	public void shouldBeEqualForSameRange() {
		assertThat(IPRange.parse("10.1.2.3/8"))
				.isEqualTo(IPRange.parse("10.0.0.0/8"))
				.hasSameHashCodeAs(IPRange.parse("10.0.0.0/8"))
				.isNotEqualTo(IPRange.parse("10.0.0.0/16"));
	}
	
	private static InetAddress address(String literal) {
		return InetAddress.ofLiteral(literal);
	}
}
