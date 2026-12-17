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
package org.olat.modules.roommanagement.ui;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.olat.core.CoreSpringFactory;
import org.olat.core.commons.services.color.ColorService;
import org.olat.core.dispatcher.impl.StaticMediaDispatcher;
import org.olat.core.gui.components.form.flexible.FormItemContainer;
import org.olat.core.gui.components.form.flexible.elements.FormLink;
import org.olat.core.gui.components.form.flexible.impl.FormLayoutContainer;
import org.olat.core.gui.components.form.flexible.FormUIFactory;
import org.olat.core.gui.components.htmlheader.jscss.JSAndCSSComponent;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.components.util.SelectionValues;
import org.olat.core.gui.translator.Translator;
import org.olat.core.util.Formatter;
import org.olat.core.util.StringHelper;
import org.olat.core.util.filter.FilterFactory;
import org.olat.modules.lecture.LectureBlock;
import org.olat.modules.lecture.LectureService;
import org.olat.modules.roommanagement.Building;
import org.olat.modules.roommanagement.Room;
import org.olat.modules.roommanagement.RoomBooking;
import org.olat.modules.roommanagement.RoomStatus;

/**
 * Initial date: 19 Jun 2026<br>
 * @author cpfranger, christoph.pfranger@frentix.com, <a href="https://www.frentix.com">https://www.frentix.com</a>
 */
public class RoomUIHelper {

	private static final int MAX_COLUMN_INFO_TEXT_LENGTH = 250;
	private static final int MAX_DESC_LENGTH = 40;

	/**
	 * The default colour of a building as CSS class: the swatch class of
	 * {@link ColorService#DEFAULT_COLOR_KEY}, e.g. "o_swatch_blue".
	 */
	public static String getDefaultColorCss(ColorService colorService) {
		return colorService.toSwatchCssClass(ColorService.DEFAULT_COLOR_KEY);
	}

	/**
	 * The colour CSS class of the building, or the default colour CSS class if the
	 * building is null or has no valid colour, see {@link #toColorCss(String)}.
	 */
	public static String getColorCss(Building building, ColorService colorService) {
		String colorCss = building == null ? null : colorService.toStoredValueCssClass(building.getColorCss());
		return colorCss != null ? colorCss : getDefaultColorCss(colorService);
	}

	/**
	 * A building always has a colour: an empty or invalid value renders the
	 * default colour.
	 * 
	 * @param storedColor The stored colour of a building ({@link Building#getColorCss()}):
	 * 		a key of the colour set M (e.g. "blue") or an old CSS class (e.g. "o_color_lightblue")
	 * @return The CSS classes to render, e.g. "o_swatch_blue" or "o_color_lightblue",
	 * 		the default colour CSS class (see {@link #getDefaultColorCss(ColorService)})
	 * 		if the value is empty or invalid, never null
	 */
	public static String toColorCss(String storedColor) {
		ColorService colorService = CoreSpringFactory.getImpl(ColorService.class);
		String colorCss = StringHelper.containsNonWhitespace(storedColor)
				? colorService.toStoredValueCssClass(storedColor) : null;
		return colorCss != null ? colorCss : getDefaultColorCss(colorService);
	}

	/**
	 * Business path to the given lecture block in the curriculum admin "Events" list,
	 * opening and expanding its row detail view there.
	 */
	public static String getEventsBusinessPath(LectureBlock lb) {
		return "[CurriculumAdmin:0][Events:0][LectureBlock:" + lb.getKey() + "]";
	}

	/**
	 * Result of {@link #forgeRoomCard}, giving the caller the exact "open details"
	 * link instance so it can identify its own click by reference instead of by
	 * generic type/user object matching (several room cards can share one form).
	 */
	public record RoomCardResult(String cardId, FormLink detailsLink) {}

	public static RoomCardResult forgeRoomCard(FormItemContainer formLayout, FormUIFactory uifactory, Room room,
											   String velocityRoot, Translator translator) {
		return forgeRoomCard(formLayout, uifactory, room, velocityRoot, translator, null);
	}

	public static RoomCardResult forgeRoomCard(FormItemContainer formLayout, FormUIFactory uifactory, Room room,
											   String velocityRoot, Translator translator, String warningText) {
		String cardId = "roomCard_" + room.getKey();
		FormLayoutContainer cardCont = FormLayoutContainer.createCustomFormLayout(
				cardId, translator, velocityRoot + "/room_card.html");
		formLayout.add(cardCont);

		if (StringHelper.containsNonWhitespace(warningText)) {
			cardCont.contextPut("warningText", warningText);
		}

		String detailsLinkId = "roomDetailsLink_" + room.getKey();
		FormLink detailsLink = uifactory.addFormLink(detailsLinkId, "openDetails", "", null, 
				cardCont, Link.BUTTON | Link.NONTRANSLATED);
		detailsLink.setIconLeftCSS("o_icon o_icon-fw o_icon_circle_info");
		detailsLink.setTitle(translator.translate("room.detail.open.details"));
		detailsLink.setUserObject(room);
		cardCont.contextPut("roomDetailsLinkId", detailsLinkId);

		if (StringHelper.containsNonWhitespace(room.getExternalRef())) {
			cardCont.contextPut("reference", room.getExternalRef());
		}
		String roomDesc = room.getDescription();
		if (StringHelper.containsNonWhitespace(roomDesc) && !roomDesc.equals(room.getExternalRef())) {
			cardCont.contextPut("description", roomDesc);
		}

		Building building = room.getBuilding();
		if (building != null) {
			if (StringHelper.containsNonWhitespace(building.getExternalRef())) {
				cardCont.contextPut("buildingRef", building.getExternalRef());
			}
			String buildingDesc = building.getDescription();
			if (StringHelper.containsNonWhitespace(buildingDesc) && !buildingDesc.equals(building.getExternalRef())) {
				cardCont.contextPut("buildingDesc", buildingDesc);
			}
			if (StringHelper.containsNonWhitespace(building.getAddress())) {
				cardCont.contextPut("address", building.getAddress());
			}
			// a key of the colour set M renders with the swatch class, an old class as it is
			String colorCssValue = toColorCss(building.getColorCss());
			if (colorCssValue != null) {
				cardCont.contextPut("colorCss", colorCssValue);
			}
			if (StringHelper.containsNonWhitespace(building.getInfoUrl())) {
				cardCont.contextPut("infoUrl", building.getInfoUrl());
			}

			if (building.getGeoLatitude() != null && building.getGeoLongitude() != null) {
				String mapId = "roomCardMap_" + room.getKey();
				FormLayoutContainer mapCont = FormLayoutContainer.createCustomFormLayout(
						mapId, translator, velocityRoot + "/building_detail_map.html");
				cardCont.add(mapCont);
				cardCont.contextPut("roomCardMapId", mapId);

				mapCont.contextPut("geoLat", building.getGeoLatitude());
				mapCont.contextPut("geoLon", building.getGeoLongitude());
				// a key of the colour set M renders with the swatch class, an old class as it is
				String mapColorCss = toColorCss(building.getColorCss());
				if (mapColorCss != null) {
					mapCont.contextPut("colorCss", mapColorCss);
				}
				String leafletCssUri = StaticMediaDispatcher.getStaticURI("js/leaflet/leaflet.css");
				JSAndCSSComponent leafletLoader = new JSAndCSSComponent("leafletLoader",
						new String[]{"js/leaflet/leaflet.min.js"},
						new String[]{leafletCssUri});
				mapCont.put("leafletLoader", leafletLoader);
			}
		}

		return new RoomCardResult(cardId, detailsLink);
	}

	/**
	 * Building filter options for a "Buildings" selection filter: sorted by status
	 * (active, inactive, deleted, in that order) then alphabetically by reference/description,
	 * each option labeled with reference, description and a status icon/label.
	 */
	public static SelectionValues buildBuildingFilterValues(List<Building> buildings, Translator translator) {
		List<Building> sorted = new ArrayList<>(buildings);
		sorted.sort(Comparator
				.<Building>comparingInt(b -> b.getStatus() == null ? Integer.MAX_VALUE : b.getStatus().ordinal())
				.thenComparing(b -> {
					String sortLabel = StringHelper.containsNonWhitespace(b.getExternalRef()) ? b.getExternalRef() : b.getDescription();
					return sortLabel != null ? sortLabel.toLowerCase() : "";
				}));

		SelectionValues buildingValues = new SelectionValues();
		for (Building b : sorted) {
			String html = buildFilterOptionHtml(b.getExternalRef(), b.getDescription(), b.getStatus(),
					"o_building_filter", translator);
			if (html != null) {
				buildingValues.add(SelectionValues.entry(b.getKey().toString(), html));
			}
		}
		return buildingValues;
	}

	/**
	 * Room filter options for a "Rooms" selection filter: sorted by status
	 * (active, inactive, deleted, in that order) then alphabetically by reference/description,
	 * each option labeled with reference, description and a status icon/label.
	 */
	public static SelectionValues buildRoomFilterValues(List<Room> rooms, Translator translator) {
		List<Room> sorted = new ArrayList<>(rooms);
		sorted.sort(Comparator
				.<Room>comparingInt(r -> r.getStatus() == null ? Integer.MAX_VALUE : r.getStatus().ordinal())
				.thenComparing(r -> {
					String sortLabel = StringHelper.containsNonWhitespace(r.getExternalRef()) ? r.getExternalRef() : r.getDescription();
					return sortLabel != null ? sortLabel.toLowerCase() : "";
				}));

		SelectionValues roomValues = new SelectionValues();
		for (Room r : sorted) {
			String html = buildFilterOptionHtml(r.getExternalRef(), r.getDescription(), r.getStatus(),
					"o_room_filter", translator);
			if (html != null) {
				roomValues.add(SelectionValues.entry(r.getKey().toString(), html));
			}
		}
		return roomValues;
	}

	private static String buildFilterOptionHtml(String ref, String desc, RoomStatus status, String descCssClass,
												 Translator translator) {
		boolean hasRef = StringHelper.containsNonWhitespace(ref);
		boolean hasDesc = StringHelper.containsNonWhitespace(desc);
		if (!hasRef && !hasDesc) {
			return null;
		}
		
		boolean showDesc = hasDesc && !desc.equals(ref);
		
		StringBuilder html = new StringBuilder();
		if (hasRef) {
			html.append("<span>").append(StringHelper.escapeHtml(ref)).append("</span>");
		}
		if (hasDesc && showDesc) {
			html.append("<span class=\"").append(descCssClass).append(" text-muted\"> &middot; ")
					.append(StringHelper.escapeHtml(Formatter.truncate(desc, MAX_DESC_LENGTH))).append("</span>");
		}
		html.append(buildStatusSuffixHtml(status, translator));
		return html.toString();
	}

	/**
	 * The | separator followed by a colored status bullet and the translated
	 * status label (e.g. "Active"), as used in the buildings/rooms filter options.
	 */
	public static String buildStatusSuffixHtml(RoomStatus status, Translator translator) {
		if (status == null) {
			return "";
		}
		String statusName = status.name();
		String statusLabel = translator.translate("building.status." + statusName);
		StringBuilder html = new StringBuilder();
		html.append("&nbsp;|&nbsp;");
		html.append("<div class=\"o_building_room_status_icon\">");
		html.append("<i class=\"o_icon o_icon_circle_color o_building_room_status_").append(StringHelper.escapeHtml(statusName)).append("\"> </i>");
		html.append("</div>");
		html.append("&nbsp;");
		html.append("<span>").append(StringHelper.escapeHtml(statusLabel)).append("</span>");
		return html.toString();
	}

	static String formatNextEvent(RoomBooking booking, Locale locale) {
		Date startDate = booking.getStartDate();
		Date endDate = booking.getEndDate();

		String dayOfWeek = new SimpleDateFormat("EEE", locale).format(startDate);
		String date = DateFormat.getDateInstance(DateFormat.SHORT, locale).format(startDate);
		String time = DateFormat.getTimeInstance(DateFormat.SHORT, locale).format(startDate);

		long durationMinutes = (endDate.getTime() - startDate.getTime()) / 60000L;
		String duration = formatDuration(durationMinutes);

		return dayOfWeek + " " + date + ", " + time + " " + duration;
	}

	static String formatDuration(long minutes) {
		long hours = minutes / 60;
		long mins = minutes % 60;
		if (hours > 0 && mins > 0) {
			return hours + "h " + mins + "m";
		} else if (hours > 0) {
			return hours + "h";
		} else {
			return mins + "m";
		}
	}

	static Set<Long> computeBookingKeysWithWarnings(List<RoomBooking> bookings, LectureService lectureService) {
		Set<Long> warningKeys = new HashSet<>();

		// Inactive room
		for (RoomBooking booking : bookings) {
			Room room = booking.getRoom();
			if (room != null && RoomStatus.inactive == room.getStatus()) {
				warningKeys.add(booking.getKey());
			}
		}

		// Double-booking: same room, overlapping time periods
		Map<Long, List<RoomBooking>> byRoom = bookings.stream()
				.filter(b -> b.getRoom() != null)
				.collect(Collectors.groupingBy(b -> b.getRoom().getKey()));
		for (List<RoomBooking> roomBookings : byRoom.values()) {
			for (int i = 0; i < roomBookings.size(); i++) {
				for (int j = i + 1; j < roomBookings.size(); j++) {
					RoomBooking a = roomBookings.get(i);
					RoomBooking b = roomBookings.get(j);
					if (bookingsOverlap(a, b)) {
						warningKeys.add(a.getKey());
						warningKeys.add(b.getKey());
					}
				}
			}
		}

		// Overbooked: participants exceed total seats for the lecture block
		Map<Long, List<RoomBooking>> byLectureBlock = bookings.stream()
				.filter(b -> b.getLectureBlock() != null)
				.collect(Collectors.groupingBy(b -> b.getLectureBlock().getKey()));
		for (Map.Entry<Long, List<RoomBooking>> entry : byLectureBlock.entrySet()) {
			LectureBlock lb = entry.getValue().get(0).getLectureBlock();
			int participants = lectureService.getParticipants(lb).size();
			int totalSeats = entry.getValue().stream()
					.filter(b -> b.getRoom() != null && b.getRoom().getSeats() != null)
					.mapToInt(b -> b.getRoom().getSeats())
					.sum();
			if (participants > totalSeats) {
				entry.getValue().forEach(b -> warningKeys.add(b.getKey()));
			}
		}

		return warningKeys;
	}

	static boolean bookingsOverlap(RoomBooking a, RoomBooking b) {
		if (a.getStartDate() == null || a.getEndDate() == null) return false;
		if (b.getStartDate() == null || b.getEndDate() == null) return false;
		return a.getStartDate().before(b.getEndDate()) && a.getEndDate().after(b.getStartDate());
	}
	
	static String truncateColumnInfoText(String text) {
		if (!StringHelper.containsNonWhitespace(text)) return "";
		String processedText = FilterFactory.getHtmlTagsFilter().filter(text);
		processedText = Formatter.truncate(processedText, MAX_COLUMN_INFO_TEXT_LENGTH);
		return processedText;
	}

	static boolean isColumnInfoTextTruncated(String text) {
		if (!StringHelper.containsNonWhitespace(text)) return false;
		return FilterFactory.getHtmlTagsFilter().filter(text).length() > MAX_COLUMN_INFO_TEXT_LENGTH;
	}

	static String truncateColumnInfoTextNoEllipsis(String text) {
		if (!StringHelper.containsNonWhitespace(text)) return "";
		String processedText = FilterFactory.getHtmlTagsFilter().filter(text);
		if (processedText.length() > MAX_COLUMN_INFO_TEXT_LENGTH && MAX_COLUMN_INFO_TEXT_LENGTH > 3) {
			return processedText.substring(0, MAX_COLUMN_INFO_TEXT_LENGTH - 3);
		}
		return processedText;
	}

	/**
	 * The activity log "Object" column value for a building: its reference,
	 * or reference and description combined when they differ.
	 */
	static String getBuildingObject(Building building) {
		if (building == null) return null;
		return combineReferenceAndDescription(building.getExternalRef(), building.getDescription());
	}

	/**
	 * The activity log "Object" column value for a room: its reference,
	 * or reference and description combined when they differ.
	 */
	static String getRoomObject(Room room) {
		if (room == null) return null;
		return combineReferenceAndDescription(room.getExternalRef(), room.getDescription());
	}

	/**
	 * The activity log "Object" column value for a room scheduling event: the
	 * linked lecture block's title and external reference combined when they differ.
	 */
	static String getBookingObject(LectureBlock lectureBlock) {
		if (lectureBlock == null) return null;
		return combineReferenceAndDescription(lectureBlock.getTitle(), lectureBlock.getExternalRef());
	}

	private static String combineReferenceAndDescription(String reference, String description) {
		if (StringHelper.containsNonWhitespace(description) && !description.equals(reference)) {
			return StringHelper.containsNonWhitespace(reference) ? reference + " · " + description : description;
		}
		return reference;
	}

	static String getLogContextIconCss(RoomActivityLogContext context) {
		if (context != null) {
			return switch (context) {
			case building -> "o_icon_location";
			case room -> "o_icon_room_management";
			case booking -> "o_icon_calendar";
			};
		}
		return null;
	}

	static String getTranslatedLogContext(Translator translator, RoomActivityLogContext context) {
		if (context != null) {
			return switch (context) {
			case building -> translator.translate("activity.log.context.building");
			case room -> translator.translate("activity.log.context.room");
			case booking -> translator.translate("activity.log.context.booking");
			};
		}
		return null;
	}
}
