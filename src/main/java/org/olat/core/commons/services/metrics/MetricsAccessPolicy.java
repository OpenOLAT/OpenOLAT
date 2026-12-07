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

import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.apache.logging.log4j.Logger;
import org.olat.core.logging.Tracing;
import org.olat.core.util.IPRange;
import org.olat.core.util.StringHelper;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Access rules of the metrics endpoints, in this order: endpoint enabled,
 * no forwarding header, remote address in the allowed ranges, bearer token if configured.
 *
 * Initial date: 3 Dec 2026<br>
 * @author uhensler, urs.hensler@frentix.com, https://www.frentix.com
 *
 */
public class MetricsAccessPolicy {
	
	private static final Logger log = Tracing.createLoggerFor(MetricsAccessPolicy.class);
	
	private static final Set<String> FORWARDING_HEADERS = Set.of("forwarded", "x-real-ip");
	private static final String FORWARDING_HEADER_PREFIX = "x-forwarded-";
	private static final String BEARER = "Bearer ";
	
	private final boolean enabled;
	private final boolean configEnabled;
	private final List<IPRange> allowedRanges;
	private final byte[] token;
	
	public MetricsAccessPolicy(boolean enabled, boolean configEnabled, List<IPRange> allowedRanges, String token) {
		this.enabled = enabled;
		this.configEnabled = configEnabled;
		this.allowedRanges = List.copyOf(allowedRanges);
		this.token = StringHelper.containsNonWhitespace(token)? token.trim().getBytes(StandardCharsets.UTF_8): null;
	}
	
	public static List<IPRange> parseAllowedRanges(String ips) {
		List<IPRange> ranges = new ArrayList<>();
		if (!StringHelper.containsNonWhitespace(ips)) {
			return ranges;
		}
		
		for (String entry : ips.split(",")) {
			if (StringHelper.containsNonWhitespace(entry)) {
				IPRange range = IPRange.parse(entry);
				if (range == null) {
					log.warn("Invalid entry in metrics.allowed.ips ignored: {}", entry.trim());
				} else {
					ranges.add(range);
				}
			}
		}
		return ranges;
	}
	
	public boolean isAllowed(HttpServletRequest request, boolean configResource) {
		return enabled
				&& (!configResource || configEnabled)
				&& !isForwarded(request)
				&& isAllowedAddress(request.getRemoteAddr())
				&& hasValidToken(request.getHeader("Authorization"));
	}
	
	private boolean isForwarded(HttpServletRequest request) {
		Enumeration<String> headerNames = request.getHeaderNames();
		if (headerNames == null) {
			return false;
		}
		
		for (String headerName : Collections.list(headerNames)) {
			String name = headerName.toLowerCase(Locale.ROOT);
			if (FORWARDING_HEADERS.contains(name) || name.startsWith(FORWARDING_HEADER_PREFIX)) {
				return true;
			}
		}
		return false;
	}
	
	private boolean isAllowedAddress(String remoteAddr) {
		if (!StringHelper.containsNonWhitespace(remoteAddr)) {
			return false;
		}
		
		InetAddress address;
		try {
			address = InetAddress.ofLiteral(remoteAddr);
		} catch (IllegalArgumentException e) {
			return false;
		}
		return allowedRanges.stream().anyMatch(range -> range.contains(address));
	}
	
	private boolean hasValidToken(String authorization) {
		if (token == null) {
			return true;
		}
		if (!StringHelper.containsNonWhitespace(authorization) || authorization.length() <= BEARER.length()
				|| !authorization.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
			return false;
		}
		
		byte[] givenToken = authorization.substring(BEARER.length()).trim().getBytes(StandardCharsets.UTF_8);
		return MessageDigest.isEqual(token, givenToken);
	}
}
