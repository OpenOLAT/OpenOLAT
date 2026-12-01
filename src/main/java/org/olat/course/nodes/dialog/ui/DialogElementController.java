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
package org.olat.course.nodes.dialog.ui;

import java.util.Collections;
import java.util.Date;
import java.util.List;

import org.olat.core.commons.editor.htmleditor.HTMLEditorConfig;
import org.olat.core.commons.modules.bc.FolderModule;
import org.olat.core.commons.services.doceditor.DocEditor;
import org.olat.core.commons.services.doceditor.DocEditorConfigs;
import org.olat.core.commons.services.doceditor.DocEditorDisplayInfo;
import org.olat.core.commons.services.doceditor.DocEditorService;
import org.olat.core.commons.services.doceditor.ui.DocEditorController;
import org.olat.core.commons.services.notifications.SubscriptionContext;
import org.olat.core.commons.services.vfs.VFSRepositoryService;
import org.olat.core.gui.UserRequest;
import org.olat.core.gui.components.Component;
import org.olat.core.gui.components.link.Link;
import org.olat.core.gui.components.link.LinkFactory;
import org.olat.core.gui.components.velocity.VelocityContainer;
import org.olat.core.gui.control.Controller;
import org.olat.core.gui.control.Event;
import org.olat.core.gui.control.WindowControl;
import org.olat.core.gui.control.controller.BasicController;
import org.olat.core.gui.control.generic.closablewrapper.CloseableModalController;
import org.olat.core.gui.control.generic.dtabs.Activateable2;
import org.olat.core.gui.media.NotFoundMediaResource;
import org.olat.core.id.context.ContextEntry;
import org.olat.core.id.context.StateEntry;
import org.olat.core.logging.activity.CourseLoggingAction;
import org.olat.core.logging.activity.ThreadLocalUserActivityLogger;
import org.olat.core.util.Formatter;
import org.olat.core.util.StringHelper;
import org.olat.core.util.Util;
import org.olat.core.util.resource.OresHelper;
import org.olat.core.util.vfs.VFSContainer;
import org.olat.core.util.vfs.VFSItem;
import org.olat.core.util.vfs.VFSLeaf;
import org.olat.core.util.vfs.VFSMediaMapper;
import org.olat.core.util.vfs.VFSMediaResource;
import org.olat.course.CourseModule;
import org.olat.course.nodes.CourseNode;
import org.olat.course.nodes.dialog.DialogElement;
import org.olat.course.nodes.dialog.DialogElementsManager;
import org.olat.course.nodes.dialog.DialogSecurityCallback;
import org.olat.course.nodes.dialog.model.DialogElementImpl;
import org.olat.course.nodes.dialog.security.SecurityCallbackFactory;
import org.olat.course.run.userview.UserCourseEnvironment;
import org.olat.modules.fo.Forum;
import org.olat.modules.fo.MessageLight;
import org.olat.modules.fo.manager.ForumManager;
import org.olat.modules.fo.ui.ForumContext;
import org.olat.modules.fo.ui.ForumController;
import org.olat.repository.RepositoryEntry;
import org.olat.user.UserManager;
import org.olat.util.logging.activity.LoggingResourceable;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 
 * Initial date: 3 janv. 2018<br>
 * @author srosse, stephane.rosse@frentix.com, https://www.frentix.com
 *
 */
public class DialogElementController extends BasicController implements Activateable2 {

	
	private final Link downloadLink;
	private final Link editMetadataLink;
	private Link openFileLink;
	private final VelocityContainer mainVC;
	
	private final ForumController forumCtr;
	private CloseableModalController cmc;
	private DialogFileEditMetadataController dialogFileEditMetadataCtrl;
	private Controller docEditorCtrl;
	
	private DialogElement element;
	
	@Autowired
	private UserManager userManager;
	@Autowired
	private FolderModule folderModule;
	@Autowired
	private ForumManager forumManager;
	@Autowired
	private DialogElementsManager dialogElmsMgr;
	@Autowired
	private DocEditorService docEditorService;
	@Autowired
	private VFSRepositoryService vfsRepositoryService;
	
	public DialogElementController(UserRequest ureq, WindowControl wControl, DialogElement element,
			UserCourseEnvironment userCourseEnv, CourseNode courseNode, DialogSecurityCallback secCallback) {
		super(ureq, wControl);
		setTranslator(Util.createPackageTranslator(DocEditorController.class, getLocale(), getTranslator()));
		this.element = element;
		Forum forum = element.getForum();

		boolean isGuestOnly = ureq.getUserSession().getRoles().isGuestOnly();
		
		if (!isGuestOnly) {
			SubscriptionContext subsContext = CourseModule.createSubscriptionContext(
					userCourseEnv.getCourseEnvironment(), courseNode, forum.getKey().toString());
			secCallback = SecurityCallbackFactory.create(secCallback, subsContext);
		}
		
		RepositoryEntry courseEntry = userCourseEnv.getCourseEnvironment()
				.getCourseGroupManager().getCourseEntry();
		ForumContext context = ForumContext.valueOf(courseEntry, courseNode.getIdent());
		forumCtr = new ForumController(ureq, wControl, context, forum, secCallback, !isGuestOnly);
		listenTo(forumCtr);
		
		mainVC = createVelocityContainer("discussion");
		boolean isCurrentUserCreator = element.getAuthor().equals(getIdentity());
		
		downloadLink = LinkFactory.createButton("download", mainVC, this);
		downloadLink.setCustomDisplayText(translate("dialog.download.file"));
		downloadLink.setIconLeftCSS("o_icon o_icon-fw o_icon_download");
		downloadLink.setTarget("_blank");
		downloadLink.setGhost(true);

		boolean canEditDialog = isCurrentUserCreator || secCallback.mayEditMessageAsModerator();
		mainVC.contextPut("isOwner", canEditDialog);
		editMetadataLink = LinkFactory.createButton("editMetadata", mainVC, this);
		editMetadataLink.setCustomDisplayText(translate("dialog.metadata.edit"));
		editMetadataLink.setIconLeftCSS("o_icon o_icon-fw o_icon_edit");
		editMetadataLink.setGhost(true);
		
		VFSLeaf vfsLeaf = dialogElmsMgr.getDialogLeaf(element);
		if (vfsLeaf != null) {
			DocEditorDisplayInfo editorInfo = docEditorService.getEditorInfo(getIdentity(),
					ureq.getUserSession().getRoles(), vfsLeaf, vfsLeaf.getMetaInfo(), true, DocEditorService.MODES_VIEW);
			if (editorInfo.isEditorAvailable()) {
				openFileLink = LinkFactory.createLink("openFile", "openFile", getTranslator(), mainVC, this, Link.BUTTON + Link.NONTRANSLATED);
				openFileLink.setCustomDisplayText(editorInfo.getModeButtonLabel(getTranslator()));
				openFileLink.setIconLeftCSS("o_icon o_icon-fw " + editorInfo.getModeIcon());
				openFileLink.setGhost(true);
				if (editorInfo.isNewWindow()) {
					openFileLink.setNewWindow(true, true);
				}
				mainVC.contextPut("editorAvailable", editorInfo.isEditorAvailable());
				mainVC.contextPut("editorInNewWindow", editorInfo.isNewWindow());
			}
			
			boolean thumbnailAvailable = vfsRepositoryService.isThumbnailAvailable(vfsLeaf);
			if (thumbnailAvailable) {
				VFSLeaf thumbnail = vfsRepositoryService.getThumbnail(vfsLeaf, 650, 1000, false);
				if (thumbnail != null) {
					mainVC.contextPut("isThumbnailAvailable", Boolean.TRUE);
					VFSMediaMapper thumbnailMapper = new VFSMediaMapper(thumbnail);
					String thumbnailUrl = registerCacheableMapper(null, null, thumbnailMapper);
					mainVC.contextPut("thumbnailUrl", thumbnailUrl);
				}
			}
		}

		loadForumCount();

		String authoredBy = StringHelper.escapeHtml(element.getAuthoredBy());
		Date lastActivity;
		List<Date> lastActivities = forumManager.getMessagesByForum(forum).stream().map(MessageLight::getLastModified).toList();
		if (lastActivities.isEmpty()) {
			lastActivity = element.getCreationDate();
		} else if (Collections.max(lastActivities).before(element.getLastModified())) {
			lastActivity = element.getLastModified();
		} else {
			lastActivity = Collections.max(lastActivities);
		}
		mainVC.contextPut("authoredBy", authoredBy != null ? authoredBy : "");
		mainVC.contextPut("lastActivity", Formatter.getInstance(getLocale()).formatDateAndTime(lastActivity));

		mainVC.contextPut("filename", StringHelper.escapeHtml(element.getFilename()));
		if(element.getSize() != null && element.getSize().longValue() > 0) {
			mainVC.contextPut("size", Formatter.formatBytes(element.getSize().longValue()));
		}
		String author = userManager.getUserDisplayName(element.getAuthor());
		mainVC.contextPut("author", StringHelper.escapeHtml(author));
		
		mainVC.put("forum", forumCtr.getInitialComponent());
		putInitialPanel(mainVC);
		
		addToHistory(ureq, OresHelper.createOLATResourceableInstance("Element", element.getKey()), null);
	}
	
	public DialogElement getElement() {
		return element;
	}

	private void loadForumCount() {
		int messageCount = forumManager.countMessagesByForumID(element.getForum().getKey());
		int threadCount = forumManager.countThreadsByForumID(element.getForum().getKey());
		mainVC.contextPut("messageCount", messageCount);
		mainVC.contextPut("threadCount", threadCount);
	}
	
	@Override
	protected void event(UserRequest ureq, Component source, Event event) {
		if ("open".equals(event.getCommand())) {
			doOpenFile(ureq);
		} else if(downloadLink == source) {
			doDownload(ureq);
		} else if (editMetadataLink == source) {
			doEditMetadata(ureq);
		} else if (openFileLink == source) {
			doOpenFile(ureq);
		}
	}

	@Override
	protected void event(UserRequest ureq, Controller source, Event event) {
		if (source == dialogFileEditMetadataCtrl) {
			if (event == Event.DONE_EVENT) {
				doUpdateFileDialog();
				fireEvent(ureq, Event.DONE_EVENT);
			}
			cmc.deactivate();
			cleanUp();
		} else if (source == cmc) {
			cleanUp();
		} else if (source == docEditorCtrl) {
			cleanUp();
		} else if (event == Event.CHANGED_EVENT) {
			loadForumCount();
		}
		super.event(ureq, source, event);
	}
	
	private void cleanUp() {
		removeAsListenerAndDispose(dialogFileEditMetadataCtrl);
		removeAsListenerAndDispose(docEditorCtrl);
		removeAsListenerAndDispose(cmc);
		dialogFileEditMetadataCtrl = null;
		docEditorCtrl = null;
		cmc = null;
	}

	@Override
	public void activate(UserRequest ureq, List<ContextEntry> entries, StateEntry state) {
		if(entries == null || entries.isEmpty()) return;
		
		String name = entries.get(0).getOLATResourceable().getResourceableTypeName();
		if("Message".equals(name)) {
			forumCtr.activate(ureq, entries, state);
		}
	}

	private void doUpdateFileDialog() {
		VFSContainer dialogContainer = dialogElmsMgr.getDialogContainer(element);
		String updatedFileName = dialogFileEditMetadataCtrl.getFileName();
		String updatedAuthoredBy = dialogFileEditMetadataCtrl.getAuthoredBy();
		VFSItem existingVFSItem = dialogContainer.resolve(element.getFilename());
		existingVFSItem.rename(updatedFileName);
		element = dialogElmsMgr.updateDialogElement((DialogElementImpl) element, updatedFileName, updatedAuthoredBy);
		mainVC.contextPut("filename", StringHelper.escapeHtml(existingVFSItem.getName()));
		mainVC.contextPut("authoredBy", StringHelper.escapeHtml(updatedAuthoredBy));
	}

	private void doDownload(UserRequest ureq) {
		VFSLeaf file = dialogElmsMgr.getDialogLeaf(element);
		if(file != null) {
			doDownload(ureq, file);
		} else {
			ureq.getDispatchResult().setResultingMediaResource(new NotFoundMediaResource());
			logError("No file to discuss: " + element, null);
		}
	}
	
	private void doDownload(UserRequest ureq, VFSLeaf file) {
		VFSMediaResource mediaResource = new VFSMediaResource(file);
		mediaResource.setDownloadable(true);
		ureq.getDispatchResult().setResultingMediaResource(mediaResource);
		ThreadLocalUserActivityLogger.log(CourseLoggingAction.DIALOG_ELEMENT_FILE_DOWNLOADED, getClass(),
				LoggingResourceable.wrapBCFile(element.getFilename()));
	}

	private void doEditMetadata(UserRequest ureq) {
		removeAsListenerAndDispose(dialogFileEditMetadataCtrl);
		dialogFileEditMetadataCtrl =
				new DialogFileEditMetadataController(ureq, getWindowControl(), element, element.getSubIdent(), element.getEntry());
		listenTo(dialogFileEditMetadataCtrl);

		cmc = new CloseableModalController(getWindowControl(), translate("close"), dialogFileEditMetadataCtrl.getInitialComponent(),
				true, translate("dialog.metadata.edit"));
		listenTo(cmc);
		cmc.activate();
	}
	
	private void doOpenFile(UserRequest ureq) {
		VFSContainer dialogContainer = dialogElmsMgr.getDialogContainer(element);
		VFSItem vfsItem = dialogContainer.resolve(element.getFilename());
		if(vfsItem instanceof VFSLeaf file) {
			if(folderModule.isForceDownload(file)) {
				doDownload(ureq, file);
			} else {
				HTMLEditorConfig htmlEditorConfig = HTMLEditorConfig.builder(dialogContainer, file.getName())
						.withAllowCustomMediaFactory(false)
						.withDisableMedia(true)
						.build();
				
				DocEditorConfigs configs = DocEditorConfigs.builder()
						.withMode(DocEditor.Mode.VIEW)
						.withDownloadEnabled(true)
						.addConfig(htmlEditorConfig)
						.build(file);
				docEditorCtrl = docEditorService.openDocument(ureq, getWindowControl(), configs, DocEditorService.MODES_VIEW).getController();
				listenTo(docEditorCtrl);
			}
		}
	}
}