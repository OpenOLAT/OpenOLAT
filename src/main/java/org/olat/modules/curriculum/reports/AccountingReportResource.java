/**
 * <a href="https://www.openolat.org">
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
 * frentix GmbH, https://www.frentix.com
 * <p>
 */
package org.olat.modules.curriculum.reports;

import java.io.OutputStream;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import org.olat.core.id.Identity;
import org.olat.core.util.openxml.OpenXMLWorkbookResource;
import org.olat.modules.curriculum.CurriculumElement;
import org.olat.modules.curriculum.CurriculumElementRef;
import org.olat.modules.curriculum.CurriculumRef;
import org.olat.modules.curriculum.CurriculumService;
import org.olat.modules.curriculum.model.CurriculumAccountingSearchParams;
import org.olat.resource.OLATResource;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 
 * Initial date: 12 févr. 2025<br>
 * @author srosse, stephane.rosse@frentix.com, http://www.frentix.com
 *
 */
public class AccountingReportResource extends OpenXMLWorkbookResource {
	
	private final String url;
	private final Locale locale;
	private final Identity manager;
	private final OLATResource resource;
	private final AccountingReportConfiguration config;
	
	@Autowired
	private CurriculumService curriculumService;

	public AccountingReportResource(AccountingReportConfiguration config, String filename, OLATResource resource, String url, Locale locale) {
		super(filename);
		this.config = config;
		this.locale = locale;
		this.resource = resource;
		this.manager = null;
		this.url = url;
	}
	
	public AccountingReportResource(AccountingReportConfiguration config, Identity manager, String url, Locale locale) {
		super("AccountBooking");
		this.config = config;
		this.locale = locale;
		this.resource = null;
		this.manager = manager;
		this.url = url;
	}

	@Override
	protected void generate(OutputStream out) {
		Set<CurriculumRef> curriculums = new HashSet<>();
		Set<CurriculumElementRef> implementations = new HashSet<>();
		if(resource != null) {
			CurriculumElement element = curriculumService.getCurriculumElement(resource);
			if(element != null) {
				CurriculumAccountingSearchParams searchParams = new CurriculumAccountingSearchParams();
				searchParams.setCurriculum(element.getCurriculum());
				searchParams.setCurriculumElement(element);
				config.generateReport(manager, searchParams, curriculums, implementations, locale, out, url);
			}
		} else {
			CurriculumAccountingSearchParams searchParams = new CurriculumAccountingSearchParams();
			searchParams.setIdentity(manager);
			config.generateReport(manager, searchParams, curriculums, implementations, locale, out, url);
		}
	}
}
