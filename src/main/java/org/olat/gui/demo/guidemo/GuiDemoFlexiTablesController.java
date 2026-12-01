/**
* OLAT - Online Learning and Training<br>
* http://www.olat.org
* <p>
* Licensed under the Apache License, Version 2.0 (the "License"); <br>
* you may not use this file except in compliance with the License.<br>
* You may obtain a copy of the License at
* <p>
* http://www.apache.org/licenses/LICENSE-2.0
* <p>
* Unless required by applicable law or agreed to in writing,<br>
* software distributed under the License is distributed on an "AS IS" BASIS, <br>
* WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. <br>
* See the License for the specific language governing permissions and <br>
* limitations under the License.
* <p>
* Copyright (c) since 2004 at Multimedia- & E-Learning Services (MELS),<br>
* University of Zurich, Switzerland.
* <hr>
* <a href="http://www.openolat.org">
* OpenOLAT - Online Learning and Training</a><br>
* This file has been modified by the OpenOLAT community. Changes are licensed
* under the Apache 2.0 license as the original file.
*/

package org.olat.gui.demo.guidemo;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import org.olat.core.commons.services.color.ColorService;
import org.olat.core.commons.services.color.ColorSet;
import org.olat.core.commons.services.color.ColorUIFactory;
import org.olat.core.commons.services.color.ColorValidator;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.form.flexible.FormItem;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.ColorPickerElement;
import org.olat.core.gui.components.form.flexible.elements.FlexiTableElement;
import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.core.gui.components.form.flexible.elements.MultipleSelectionElement;
import org.olat.core.gui.components.form.flexible.elements.MultipleSelectionElement.Layout;
import org.olat.core.gui.components.form.flexible.impl.FormBasicController;
import org.olat.core.gui.components.form.flexible.impl.FormEvent;
import org.olat.core.gui.components.form.flexible.impl.elements.FormLinkImpl;
import org.olat.core.gui.components.form.flexible.impl.elements.MultipleSelectionElementImpl;
import org.olat.core.gui.components.form.flexible.impl.elements.table.CircleCellRenderer;
import org.olat.core.gui.components.form.flexible.impl.elements.table.DefaultFlexiColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.DefaultFlexiTableCssDelegate;
import org.olat.core.gui.components.form.flexible.impl.elements.table.DefaultFlexiTableDataModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiCellRenderer;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableColumnModel;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableComponent;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableDataModelFactory;
import org.olat.core.gui.components.form.flexible.impl.elements.table.FlexiTableRendererType;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.render.Renderer;
import org.olat.core.gui.render.StringOutput;
import org.olat.core.gui.render.URLBuilder;
import org.olat.core.gui.translator.Translator;
import org.olat.core.util.StringHelper;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 
 * @author guretzki
 * @author srosse, stephane.rosse@frentix.com, http://www.frentix.com
 */
public class GuiDemoFlexiTablesController extends FormBasicController {
	
	/**
	 * The row classes of the theme, one row each: the Bootstrap row variants
	 * and the row classes of the modules. The module classes with a scoped
	 * rule need the wrapper classes of flexitable.html (o_curriculum_el_listing,
	 * o_course_edit_overview_table, o_sel_absence_lectures_table,
	 * o_im_supervised_list, o_curriculum_import).
	 */
	private static final List<String> ROW_CLASSES = List.of(
			"active", "success", "info", "warning", "danger",
			"fx_r_a_decision", "fx_r_b_decision", "fx_r_c_decision", "fx_r_onhold", "fx_r_onhold fx_r_a_decision",
			"fx_r_withdrawn", "fx_r_mail_disabled",
			"o_im_danger", "o_im_request", "o_im_unread",
			"o_lecture_warning",
			"o_curriculum_element_inactive", "o_curriculum_element_deleted", "o_curriculum_element_unfiltered",
			"o_entry_unpublished", "o_entry_closed", "o_deleted", "o_folder_muted_row",
			"o_import_new", "o_import_changed", "o_import_ignored", "o_import_error",
			"o_test_session_error", "o_test_session_cancelled", "o_manual_correction");
	/** The rows before the first row with a class: plain and striped rows */
	private static final int PLAIN_ROWS = 4;
	
	private SampleFlexiTableModel tableDataModel;
	
	@Autowired
	private ColorService colorService;
	
	public GuiDemoFlexiTablesController(UserRequest ureq, WindowControl wControl) {
		super(ureq, wControl, "flexitable");
		initForm(ureq);		
	}

	@Override
	protected void initForm(FormItemContainer formLayout, Controller listener, UserRequest ureq) {
		FlexiTableColumnModel tableColumnModel = FlexiTableDataModelFactory.createFlexiTableColumnModel();
		tableColumnModel.addFlexiColumnModel(new DefaultFlexiColumnModel("guidemo.table.header1", 0));
		tableColumnModel.addFlexiColumnModel(new DefaultFlexiColumnModel("guidemo.table.header2", 1));
		tableColumnModel.addFlexiColumnModel(new DefaultFlexiColumnModel("guidemo.table.header3", 2));
		tableColumnModel.addFlexiColumnModel(new DefaultFlexiColumnModel("guidemo.table.header4", 3));
		tableColumnModel.addFlexiColumnModel(new DefaultFlexiColumnModel("guidemo.table.header5", 4));
		// column 6 : Image depending on True/False value / center alignment
		FlexiColumnModel exampleCustomColumnModel = new DefaultFlexiColumnModel("guidemo.table.header6", 5);
		exampleCustomColumnModel.setCellRenderer(new ExampleCustomFlexiCellRenderer() );
		exampleCustomColumnModel.setAlignment(FlexiColumnModel.ALIGNMENT_CENTER);
		tableColumnModel.addFlexiColumnModel(exampleCustomColumnModel);
    // column 7 : Link
		tableColumnModel.addFlexiColumnModel(new DefaultFlexiColumnModel("guidemo.table.header7", 6));
		// column 8 : color circle, as the color categories of the administration
		tableColumnModel.addFlexiColumnModel(new DefaultFlexiColumnModel("guidemo.table.header8", 7, new CircleCellRenderer()));
		// column 9 : colored label with the name of the color
		tableColumnModel.addFlexiColumnModel(new DefaultFlexiColumnModel("guidemo.table.header9", 8, new ColorLabelCellRenderer()));
		// column 10 : the row class of the theme that colours the row
		tableColumnModel.addFlexiColumnModel(new DefaultFlexiColumnModel("guidemo.table.row.class", 9));

		tableDataModel = new SampleFlexiTableModel(tableColumnModel);
		int iEntries = 50;
		List<ColorCell> colors = initColors();
		List<Row> entries = new ArrayList<>(iEntries);
		for (int i=0; i < iEntries; i++) {
			int classIndex = i - PLAIN_ROWS;
			String rowClass = classIndex >= 0 && classIndex < ROW_CLASSES.size() ? ROW_CLASSES.get(classIndex) : null;
			entries.add(new Row(i, formLayout, colors.get(i % colors.size()), rowClass));
		}
		tableDataModel.setObjects(entries);
		
		FlexiTableElement tableEl = uifactory.addTableElement(getWindowControl(), "gui-demo", tableDataModel, iEntries, true, getTranslator(), formLayout);
		tableEl.setMultiSelect(true);
		tableEl.setSelectAllEnable(true);
		tableEl.setCssDelegate(new RowClassCssDelegate());
		uifactory.addFormSubmitButton("ok", formLayout);
	}
	
	/**
	 * @return The colors of the rows: the keys of the set M (the 14 hues and the
	 * 		theme colors of the active theme), every key once, then an old value
	 * 		that renders through the aliases of the theme
	 */
	private List<ColorCell> initColors() {
		List<ColorCell> colors = new ArrayList<>();
		for (ColorPickerElement.Color color : ColorUIFactory.createColors(ColorSet.M, getLocale())) {
			colors.add(new ColorCell("o_colcat_bg " + color.cssClass(), color.translatedName()));
		}
		// an old key of the color.list
		colors.add(new ColorCell("o_color_background " + colorService.toCssClass("lightblue"), "lightblue (old)"));
		return colors;
	}
	
	@Override
	protected void formInnerEvent(UserRequest ureq, FormItem source, FormEvent event) {
		logInfo("TEST formInnerEvent");
	}
	
	@Override
	protected void formOK(UserRequest ureq) {
		Object obj = tableDataModel.getValueAt(0, 2);
		if(obj instanceof MultipleSelectionElement) {
			MultipleSelectionElement selection = (MultipleSelectionElement)obj;
			logInfo(selection.getSelectedKeys().toString());
			
		}
		fireEvent(ureq, Event.DONE_EVENT);  
	}
	
	@Override
	protected void formResetted(UserRequest ureq) {
		fireEvent(ureq, Event.CANCELLED_EVENT);      
	}	
	
	/**
	 * Example legacy (non-flexi-table) table-model.
	 * @author guretzki
	 */
	private class SampleFlexiTableModel extends DefaultFlexiTableDataModel<Row> {

		public SampleFlexiTableModel(FlexiTableColumnModel tableColumnModel) {
			super(tableColumnModel);
		}

		@Override
		public Object getValueAt(int row, int col) {
			Row entry = getObject(row);
			switch(col) {
				case 0: return entry.getCol1();
				case 1: return entry.getCol2();
				case 2: return entry.getSelection3();
				case 3: return entry.getCol4();
				case 4: return entry.getCol5();
				case 5: return entry.getCol6();
				case 6: return entry.getCol7();
				case 7: return entry.getColor().cssClass();
				case 8: return entry.getColor();
				case 9: return entry.getRowClass();
				default: return entry;
			}
		}
	}
	
	private class Row {
		private final String col1;
		private final String col2;
		private final MultipleSelectionElement selection3;
		private final String col4;
		private final Date col5;
		private final Boolean col6;
		private final FormLink col7;
		private final ColorCell color;
		private final String rowClass;
		
		public Row(int i, FormItemContainer formContainer, ColorCell color, String rowClass) {
			this.color = color;
			this.rowClass = rowClass;
			// column 1 : string
			col1 = "Flexi Lorem" + i;
			// column 2 : string
			col2 = "Ipsum" + i;
			// column 3 : checkbox
			
			selection3 = new MultipleSelectionElementImpl("checkbox", Layout.vertical);
			String[] keys = new String[] { "ison", "isOff" };
			String[] values = new String[] { "on", "off" };
			selection3.setKeysAndValues(keys, values);
			selection3.select("ison", true);
			
			formContainer.add(UUID.randomUUID().toString(), selection3);
			
			// column 4 : Integer
			col4 = Integer.toString(i);
			// column 5 : Date
			col5 = new Date();
			// column 6 : Boolean value => custom rendered with two images
			col6 = ((i % 2 == 0) ? Boolean.TRUE : Boolean.FALSE);
			// column 7: Action Link
			FormLinkImpl link = new FormLinkImpl("choose");
			link.setUserObject(Integer.valueOf(i));
			link.addActionListener(FormEvent.ONCLICK);
			col7 = link;
		}

		public String getCol1() {
			return col1;
		}

		public String getCol2() {
			return col2;
		}

		public MultipleSelectionElement getSelection3() {
			return selection3;
		}

		public String getCol4() {
			return col4;
		}

		public Date getCol5() {
			return col5;
		}

		public Boolean getCol6() {
			return col6;
		}

		public FormLink getCol7() {
			return col7;
		}

		public ColorCell getColor() {
			return color;
		}

		/**
		 * @return The row class of the theme, or null for a plain row
		 */
		public String getRowClass() {
			return rowClass;
		}
	}

	/**
	 * Gives a row the row class of the theme, as the data model or the CSS
	 * delegate of a real table does.
	 */
	private class RowClassCssDelegate extends DefaultFlexiTableCssDelegate {
		@Override
		public String getRowCssClass(FlexiTableRendererType type, int pos) {
			return tableDataModel.getObject(pos).getRowClass();
		}
	}

	/**
	 * @param cssClass The classes of the fill, e.g. "o_colcat_bg o_swatch_blue"
	 * @param name The name of the color
	 */
	private record ColorCell(String cssClass, String name) {
		//
	}

	/**
	 * A colored label with the name of the color.
	 */
	private static class ColorLabelCellRenderer implements FlexiCellRenderer {
		@Override
		public void render(Renderer renderer, StringOutput target, Object cellValue, int row,
				FlexiTableComponent source, URLBuilder ubu, Translator translator) {
			if (cellValue instanceof ColorCell color) {
				String cssClass = ColorValidator.validCssClasses(color.cssClass(), "gui demo");
				target.append("<span class='o_labeled");
				if (cssClass != null) {
					target.append(" ").append(cssClass);
				}
				target.append("'>").append(StringHelper.escapeHtml(color.name())).append("</span>");
			}
		}
	}

	/**
	 * Example for custom cell renderer. Add one of two images depending on a 
	 * boolean value.
	 * @author guretzki
	 */
	private class ExampleCustomFlexiCellRenderer implements FlexiCellRenderer {
		@Override
		public void render(Renderer renderer, StringOutput target, Object cellValue, int row,
				FlexiTableComponent source, URLBuilder ubu, Translator translator) {
			if (cellValue instanceof Boolean) {
				if ( ((Boolean)cellValue).booleanValue() ) {
					target.append("<img src=\"");
					Renderer.renderStaticURI(target, "images/openolat/openolat_logo_16.png");
					target.append("\" alt=\"An image within a table...\" />");				
				} else {
					target.append("<img src=\"");
					Renderer.renderStaticURI(target, "images/openolat/bug.png");
					target.append("\" alt=\"An image within a table...\" />");				
				}
			}
		}
	}
}


