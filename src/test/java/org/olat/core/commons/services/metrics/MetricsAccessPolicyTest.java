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
package org.olat.core.commons.services.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import org.junit.Test;
import org.olat.core.util.IPRange;
import org.springframework.mock.web.MockHttpServletRequest;

/**
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class MetricsAccessPolicyTest {
	
	private static final String DEFAULT_IPS = "127.0.0.1,::1";
	private static final String TOKEN = "s3cr3t-metrics";
	
	@Test
	public void shouldDenyMetricsIfDisabled() {
		assertThat(policy(false, true, DEFAULT_IPS, null).isAllowed(request("127.0.0.1"), false)).isFalse();
	}
	
	@Test
	public void shouldDenyConfigIfDisabled() {
		assertThat(policy(false, true, DEFAULT_IPS, null).isAllowed(request("127.0.0.1"), true)).isFalse();
	}
	
	@Test
	public void shouldAllowMetricsIfConfigDisabled() {
		assertThat(policy(true, false, DEFAULT_IPS, null).isAllowed(request("127.0.0.1"), false)).isTrue();
	}
	
	@Test
	public void shouldDenyConfigIfConfigDisabled() {
		assertThat(policy(true, false, DEFAULT_IPS, null).isAllowed(request("127.0.0.1"), true)).isFalse();
	}
	
	@Test
	public void shouldDenyXForwardedFor() {
		assertThat(isAllowed(request("127.0.0.1", "X-Forwarded-For", "127.0.0.1"))).isFalse();
	}
	
	@Test
	public void shouldDenyForwarded() {
		assertThat(isAllowed(request("127.0.0.1", "Forwarded", "for=127.0.0.1"))).isFalse();
	}
	
	@Test
	public void shouldDenyXRealIp() {
		assertThat(isAllowed(request("127.0.0.1", "X-Real-IP", "127.0.0.1"))).isFalse();
	}
	
	@Test
	public void shouldDenyLowerCaseForwardingHeader() {
		assertThat(isAllowed(request("127.0.0.1", "x-forwarded-for", "127.0.0.1"))).isFalse();
	}
	
	@Test
	public void shouldDenyEmptyForwardingHeader() {
		assertThat(isAllowed(request("127.0.0.1", "X-Forwarded-For", ""))).isFalse();
	}
	
	@Test
	public void shouldDenyXForwardedProto() {
		assertThat(isAllowed(request("127.0.0.1", "X-Forwarded-Proto", "https"))).isFalse();
	}
	
	@Test
	public void shouldDenyForwardingHeaderWithValidToken() {
		MockHttpServletRequest request = request("127.0.0.1", "X-Forwarded-For", "127.0.0.1");
		request.addHeader("Authorization", "Bearer " + TOKEN);
		
		assertThat(policy(true, true, DEFAULT_IPS, TOKEN).isAllowed(request, false)).isFalse();
	}
	
	@Test
	public void shouldAllowIPv4Loopback() {
		assertThat(isAllowed(request("127.0.0.1"))).isTrue();
	}
	
	@Test
	public void shouldAllowIPv6LoopbackOfTomcat() {
		assertThat(isAllowed(request("0:0:0:0:0:0:0:1"))).isTrue();
	}
	
	@Test
	public void shouldAllowIPv6LoopbackShort() {
		assertThat(isAllowed(request("::1"))).isTrue();
	}
	
	@Test
	public void shouldAllowIPv4MappedLoopback() {
		assertThat(isAllowed(request("::ffff:127.0.0.1"))).isTrue();
	}
	
	@Test
	public void shouldDenyAddressOutsideDefaultList() {
		assertThat(isAllowed(request("10.0.0.5"))).isFalse();
	}
	
	@Test
	public void shouldAllowAddressInIPv4Range() {
		assertThat(policy(true, true, "10.0.0.0/8", null).isAllowed(request("10.255.1.2"), false)).isTrue();
	}
	
	@Test
	public void shouldDenyAddressOutsideIPv4Range() {
		assertThat(policy(true, true, "10.0.0.0/8", null).isAllowed(request("11.0.0.1"), false)).isFalse();
	}
	
	@Test
	public void shouldDenyNeighbourOfSingleAddress() {
		assertThat(policy(true, true, "192.168.1.10/32", null).isAllowed(request("192.168.1.11"), false)).isFalse();
	}
	
	@Test
	public void shouldAllowAddressInIPv6Range() {
		assertThat(policy(true, true, "fd00::/8", null).isAllowed(request("fd12:3456::1"), false)).isTrue();
	}
	
	@Test
	public void shouldDenyAddressOutsideIPv6Range() {
		assertThat(policy(true, true, "fd00::/8", null).isAllowed(request("fe80::1"), false)).isFalse();
	}
	
	@Test
	public void shouldAllowRemoteAddressWithZoneId() {
		assertThat(policy(true, true, "fe80::/10", null).isAllowed(request("fe80::1%2"), false)).isTrue();
	}
	
	@Test
	public void shouldDenyOtherAddressFamily() {
		assertThat(policy(true, true, "10.0.0.0/8", null).isAllowed(request("fd00::1"), false)).isFalse();
	}
	
	@Test
	public void shouldIgnoreInvalidListEntries() {
		List<IPRange> ranges = MetricsAccessPolicy.parseAllowedRanges("localhost,10.0.0.256,10.0.0.0/33,127.1,fe80::1%en0,127.0.0.1");
		
		assertThat(ranges).containsExactly(IPRange.parse("127.0.0.1"));
	}
	
	@Test
	public void shouldDenyAllWithEmptyList() {
		assertThat(policy(true, true, "", null).isAllowed(request("127.0.0.1"), false)).isFalse();
		assertThat(policy(true, true, null, null).isAllowed(request("::1"), false)).isFalse();
	}
	
	@Test
	public void shouldDenyUnparsableRemoteAddress() {
		assertThat(isAllowed(request("unknown"))).isFalse();
	}
	
	@Test
	public void shouldDenyMissingToken() {
		assertThat(policy(true, true, DEFAULT_IPS, TOKEN).isAllowed(request("127.0.0.1"), false)).isFalse();
	}
	
	@Test
	public void shouldDenyWrongToken() {
		MockHttpServletRequest request = request("127.0.0.1", "Authorization", "Bearer wrong");
		
		assertThat(policy(true, true, DEFAULT_IPS, TOKEN).isAllowed(request, false)).isFalse();
	}
	
	@Test
	public void shouldAllowValidToken() {
		MockHttpServletRequest request = request("127.0.0.1", "Authorization", "Bearer " + TOKEN);
		
		assertThat(policy(true, true, DEFAULT_IPS, TOKEN).isAllowed(request, false)).isTrue();
	}
	
	@Test
	public void shouldAllowLowerCaseBearerScheme() {
		MockHttpServletRequest request = request("127.0.0.1", "Authorization", "bearer " + TOKEN);
		
		assertThat(policy(true, true, DEFAULT_IPS, TOKEN).isAllowed(request, false)).isTrue();
	}
	
	@Test
	public void shouldDenyBasicAuthentication() {
		String basic = Base64.getEncoder().encodeToString(("metrics:" + TOKEN).getBytes(StandardCharsets.UTF_8));
		MockHttpServletRequest request = request("127.0.0.1", "Authorization", "Basic " + basic);
		
		assertThat(policy(true, true, DEFAULT_IPS, TOKEN).isAllowed(request, false)).isFalse();
	}
	
	@Test
	public void shouldAllowWithoutHeaderIfNoToken() {
		assertThat(policy(true, true, DEFAULT_IPS, "").isAllowed(request("127.0.0.1"), false)).isTrue();
	}
	
	private static boolean isAllowed(MockHttpServletRequest request) {
		return policy(true, true, DEFAULT_IPS, null).isAllowed(request, false);
	}
	
	private static MetricsAccessPolicy policy(boolean enabled, boolean configEnabled, String ips, String token) {
		return new MetricsAccessPolicy(enabled, configEnabled, MetricsAccessPolicy.parseAllowedRanges(ips), token);
	}
	
	private static MockHttpServletRequest request(String remoteAddr) {
		MockHttpServletRequest request = new MockHttpServletRequest("GET", "/olat/metrics");
		request.setRemoteAddr(remoteAddr);
		return request;
	}
	
	private static MockHttpServletRequest request(String remoteAddr, String headerName, String headerValue) {
		MockHttpServletRequest request = request(remoteAddr);
		request.addHeader(headerName, headerValue);
		return request;
	}
}
