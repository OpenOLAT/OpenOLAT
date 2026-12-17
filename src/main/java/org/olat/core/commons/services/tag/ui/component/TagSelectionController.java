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
package org.olat.core.commons.services.tag.ui.component;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.olat.core.commons.services.tag.TagInfo;
import org.olat.core.commons.services.tag.ui.TagUIFactory;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.core.gui.components.form.flexible.elements.FormToggle;
import org.olat.core.gui.components.form.flexible.elements.FormToggle.Presentation;
import org.olat.core.gui.components.form.flexible.elements.SearchElement;
import org.olat.core.gui.components.form.flexible.elements.SearchVariant;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.form.flexible.impl.FormLayoutContainer;
import org.olat.core.gui.components.form.flexible.impl.elements.ObjectSelectionController;
import org.olat.core.gui.components.form.flexible.impl.elements.SearchFormEvent;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.render.Renderer;
import org.olat.core.util.StringHelper;
import org.olat.core.util.Util;

/**
 * 
 * Initial date: 6 Mar 2023<br>
 * 
 * @author uhensler, urs.hensler@frentix.com, http://www.frentix.com
 *
 */
public class TagSelectionController extends FormBasicController {
	
	private static final String CMD_CREATE = "create";

	private final Comparator<TagItem> comparator;
	private SearchElement searchEl;
	private FormLink createLink;
	private FormLayoutContainer tagsCont;
	
	private final List<? extends TagInfo> allTags;
	private final Set<Long> currentSelectionKeys;
	private final Set<String> initialNewTags;
	private final boolean canCreateNewTags;
	private List<TagItem> tagItems;
	private int counter;

	public TagSelectionController(UserRequest ureq, WindowControl wControl, List<? extends TagInfo> allTags,
			Set<Long> currentSelectionKeys, Set<String> initialNewTags, boolean canCreateNewTags) {
		super(ureq, wControl, "tag_selection", Util.createPackageTranslator(TagUIFactory.class, ureq.getLocale()));
		setTranslator(Util.createPackageTranslator(ObjectSelectionController.class, ureq.getLocale(), getTranslator()));
		this.allTags = allTags;
		this.currentSelectionKeys = currentSelectionKeys;
		this.canCreateNewTags = canCreateNewTags;
		this.initialNewTags = initialNewTags;
		this.comparator = createComparator();
		
		initForm(ureq);
		doResetSearch();
	}
	
	private Comparator<TagItem> createComparator() {
		Collator collator = Collator.getInstance(getLocale());
		return Comparator
				.comparing(
						TagItem::isSelected,
						Comparator.reverseOrder())
				.thenComparing(Comparator.comparing(
						TagItem::getCount,
						Comparator.reverseOrder())
				.thenComparing((i1, i2) -> collator.compare(i1.getDisplayValue(), i2.getDisplayValue()))
				);
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		searchEl = uifactory.addSearchElement("quicksearch", SearchVariant.TYPEAHEAD, formLayout);
		searchEl.setPlaceholderKey("tag.search.placeholder");

		tagsCont = FormLayoutContainer.createCustomFormLayout("tags", getTranslator(), velocity_root + "/tag_selection_tags.html");
		tagsCont.setRootForm(mainForm);
		formLayout.add("tags", tagsCont);
		tagsCont.contextPut("emptyText", translate("tags.empty"));
		searchEl.setAriaControls(Renderer.getComponentPrefix(tagsCont.getComponent()));
		
		createLink = uifactory.addFormLink("create", CMD_CREATE, "", null, tagsCont, Link.NONTRANSLATED);
		createLink.setIconLeftCSS("o_icon o_icon_tag_create");
		createLink.setAriaRole(Link.ARIA_ROLE_BUTTON);
		createLink.setDomReplacementWrapperRequired(true);
		createLink.setVisible(false);
		
		initTagLinks();
	}
	
	private void initTagLinks() {
		tagItems = new ArrayList<>(allTags.size() + initialNewTags.size());
		
		for (TagInfo tagInfo : allTags) {
			TagItem tagItem = createTagItem(tagInfo);
			tagItems.add(tagItem);
		}
		for (String newTag : initialNewTags) {
			TagItem tagItem = createNewTagItem(newTag);
			tagItems.add(tagItem);
		}
		
		tagItems.sort(comparator);
		tagsCont.contextPut("tags", tagItems);
	}
	
	private TagItem createTagItem(TagInfo tagInfo) {
		TagItem tagItem = new TagItem();
		tagItem.setKey(tagInfo.getKey());
		tagItem.setDisplayValue(tagInfo.getDisplayName());
		tagItem.setCount(tagInfo.getCount() != null? tagInfo.getCount().longValue(): 0l);
		tagItem.setCountVisible(tagInfo.getCount() != null);
		tagItem.setSelected(currentSelectionKeys.contains(tagInfo.getKey()));
		tagItem.setEditable(tagInfo.isEditable());
		tagItem.setColor(tagInfo.getColor());
		tagItem.setIconCssClass(tagInfo.getIconCssClass());
		
		createToggle(tagItem);
		
		return tagItem;
	}
	
	private TagItem createNewTagItem(String tag) {
		TagItem tagItem = new TagItem();
		tagItem.setDisplayValue(tag);
		tagItem.setCount(1l);
		// No counter for new tags if the existing tags have no usage information
		tagItem.setCountVisible(allTags.isEmpty() || allTags.stream().anyMatch(tagInfo -> tagInfo.getCount() != null));
		tagItem.setSelected(true);
		tagItem.setEditable(true);
		
		createToggle(tagItem);
		
		return tagItem;
	}

	private void createToggle(TagItem tagItem) {
		FormToggle toggle = uifactory.addToggleButton("tag_" + counter++, null, null, null, tagsCont);
		toggle.setPresentation(Presentation.CHECK_CUSTOM);
		toggle.setColor(tagItem.getColor());
		toggle.setIconCssClass(tagItem.getIconCssClass());
		toggle.setEnabled(tagItem.isEditable());
		tagItem.setToggle(toggle);
		toggle.setUserObject(tagItem);
		updateToggleUI(toggle, tagItem);
	}
	
	private void updateToggleUI(FormToggle toggle, TagItem tagItem) {
		toggle.toggle(tagItem.isSelected());
		
		String displayTag = getDisplayTag(tagItem);
		toggle.setToggleOnText(displayTag);
		toggle.setToggleOffText(displayTag);
		toggle.setElementCssClass(getTagLinkCss(tagItem.isSelected()));
	}
	
	private String getDisplayTag(TagItem tagItem) {
		if (!tagItem.isCountVisible()) {
			return StringHelper.escapeHtml(tagItem.getDisplayValue());
		}
		return translate("tag.num.count", StringHelper.escapeHtml(tagItem.getDisplayValue()), String.valueOf(tagItem.getCount()));
	}
	
	private String getTagLinkCss(boolean selected) {
		return selected? "o_tag o_selection_tag o_tag_clickable o_tag_selected": "o_tag o_selection_tag o_tag_clickable";
	}
	
	@Override
	protected void propagateDirtinessToContainer(FormItem source, FormEvent fe) {
		if (source == createLink) {
 			super.propagateDirtinessToContainer(source, fe);
 		}
	}
	
	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		if (searchEl == source && event instanceof SearchFormEvent sfe) {
			if (SearchFormEvent.RESET.equals(sfe.getCommand())) {
				doResetSearch();
			} else {
				doSearch();
			}
			announceSearchResult();
		} else if (source instanceof FormToggle toggle) {
			doToggleTag(ureq, toggle);
		} else if (source instanceof FormLink link) {
			if (CMD_CREATE.equals(link.getCmd())) {
				doCreateTag(ureq);
			}
		}
		super.formInnerEvent(ureq, source, event);
	}

	@Override
	protected void formOK(UserRequest ureq) {
		if (canCreateNewTags && createLink.isVisible()) {
			doCreateTag(ureq);
		}
	}
	
	private void fireSelectionEvent(UserRequest ureq) {
		Set<Long> selectionKeys = tagItems.stream()
				.filter(item -> item.getKey() != null && item.isSelected())
				.map(TagItem::getKey)
				.collect(Collectors.toSet());
		Set<String> newTags = tagItems.stream()
				.filter(item -> item.getKey() == null && item.isSelected())
				.map(TagItem::getDisplayValue)
				.collect(Collectors.toSet());
		fireEvent(ureq, new TagSelectionEvent(selectionKeys, newTags));
	}
	
	private void doCreateTag(UserRequest ureq) {
		TagItem tagItem = createNewTagItem(searchEl.getValue());
		tagItems.add(tagItem);
		tagItems.sort(comparator);
		createLink.setVisible(false);
		searchEl.reset();
		doSearch();
		getWindowControl().announce(translate("tag.announce.created", tagItem.getDisplayValue()));
		fireSelectionEvent(ureq);
	}
	
	private void doToggleTag(UserRequest ureq, FormToggle toggle) {
		if (toggle.getUserObject() instanceof TagItem tagItem) {
			boolean selected = !tagItem.isSelected();
			tagItem.setSelected(selected);
			if (selected) {
				tagItem.setCount(tagItem.getCount() + 1);
			} else {
				tagItem.setCount(tagItem.getCount() - 1);
			}
			updateToggleUI(toggle, tagItem);
			fireSelectionEvent(ureq);
			
		}
	}

	private void doSearch() {
		String searchText = searchEl.getValue().toLowerCase();

		if (StringHelper.containsNonWhitespace(searchText)) {
			tagItems.forEach(item -> item.getToggle().setVisible(item.getDisplayValue().toLowerCase().contains(searchText)));
			if (isTagExists(searchText)) {
				createLink.setVisible(false);
			} else if(canCreateNewTags) {
				createLink.setI18nKey(translate("create.new.tag", StringHelper.escapeHtml(searchEl.getValue())));
				createLink.setVisible(true);
			}
		} else {
			tagItems.forEach(item -> item.getToggle().setVisible(true));
			createLink.setVisible(false);
		}

		tagsCont.setDirty(true);
	}
	
	private void announceSearchResult() {
		long count = tagItems.stream().filter(item -> item.getToggle().isVisible()).count();
		String text;
		if (count == 0) {
			text = translate("tag.announce.none");
		} else if (count == 1) {
			text = translate("tag.announce.found.one");
		} else {
			text = translate("tag.announce.found", Long.toString(count));
		}
		if (createLink.isVisible()) {
			text += ". " + translate("tag.announce.create", searchEl.getValue());
		}
		getWindowControl().announce(text);
	}
	
	private boolean isTagExists(String searchText) {
		return tagItems.stream().anyMatch(item -> searchText.equals(item.getDisplayValue().toLowerCase()));
	}

	private void doResetSearch() {
		searchEl.setValue("");
		doSearch();
	}

	public static final class TagSelectionEvent extends Event {
		
		private static final long serialVersionUID = -3344663878305209936L;
		
		private final Set<Long> keys;
		private final Set<String> newTags;
		
		public TagSelectionEvent(Set<Long> keys, Set<String> newTags) {
			super("tag-selection");
			this.keys = keys;
			this.newTags = newTags;
		}
		
		public Set<Long> getKeys() {
			return keys;
		}

		public Set<String> getNewTags() {
			return newTags;
		}
	}
	
}
