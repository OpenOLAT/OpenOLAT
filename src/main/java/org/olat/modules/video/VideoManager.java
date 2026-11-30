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
package org.olat.modules.video;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.apache.commons.lang3.tuple.Pair;
import org.olat.core.commons.services.image.Size;
import org.olat.core.commons.services.video.model.TranscoderJobStatus;
import org.olat.core.gui.translator.Translator;
import org.olat.core.id.Identity;
import org.olat.core.id.OLATResourceable;
import org.olat.core.id.Organisation;
import org.olat.core.util.event.GenericEventListener;
import org.olat.core.util.httpclient.ProtectionProfile;
import org.olat.core.util.resource.OresHelper;
import org.olat.core.util.vfs.VFSContainer;
import org.olat.core.util.vfs.VFSLeaf;
import org.olat.fileresource.types.ResourceEvaluation;
import org.olat.modules.video.manager.VideoExportMediaResource;
import org.olat.modules.video.model.SearchVideoInCollectionParams;
import org.olat.modules.video.model.TranscodingCount;
import org.olat.modules.video.ui.VideoChapterTableRow;
import org.olat.repository.RepositoryEntry;
import org.olat.repository.RepositoryEntryRef;
import org.olat.resource.OLATResource;

/**
 * The <code>VideoManager</code> singleton is responsible for dealing with video
 * resources.
 *
 * Initial date: 01.04.2015<br>
 * @author Dirk Furrer, dirk.furrer@frentix.com, http://www.frentix.com
 */
public interface VideoManager {
	
	static final ProtectionProfile PROTECTION_PROFILE = ProtectionProfile.USER_PROVIDED;
	
	OLATResourceable ores = OresHelper.lookupType(VideoManager.class);
	
	String FILETYPE_SRT = "srt";
	String FILETYPE_VTT = "vtt";
	String DOT = "." ;
	
	/**
	 * Checks for video file.
	 *
	 * @param videoResource the video resource
	 * @return true, if successful
	 */
	public boolean hasVideoFile(OLATResource videoResource);
	
	/**
	 * get Videofile as File representation
	 * @param videoResource
	 * @return File 
	 */
	public File getVideoFile(OLATResource videoResource);

	/**
	 * get actually configured posterframe as VFSLeaf representation
	 * @param videoResource
	 * @return VFSLeaf
	 */
	public VFSLeaf getPosterframe(OLATResource videoResource);
	
	/**
	 * set posterframe for given videoResource
	 * @param videoResource
	 * @param posterframe
	 * @param changedBy 
	 */
	public void setPosterframe(OLATResource videoResource, VFSLeaf posterframe, Identity changedBy);
	
	/**
	 * Sets the posterframe resize uploadfile.
	 *
	 * @param videoResource the video resource
	 * @param newPosterFile the new poster file
	 * @param changedBy 
	 */
	public void setPosterframeResizeUploadfile(OLATResource videoResource, VFSLeaf newPosterFile, Identity changedBy);
	
	public void deletePosterframe(OLATResource videoResource);
	
	
	public List<Organisation> getVideoOrganisations(RepositoryEntryRef re);
	
	public RepositoryEntry setVideoCollection(RepositoryEntry re, boolean videoCollection, List<Organisation> organisations);
	
	public int countVideosInCollection(SearchVideoInCollectionParams params);
	
	public List<RepositoryEntry> getVideosInCollection(SearchVideoInCollectionParams params, int firstResult, int maxResults);
	

	/**
	 * get all available Tracks of given videoResource
	 * @param videoResource
	 * @return HashMap<String, VFSLeaf>
	 */
	public Map<String, VFSLeaf> getAllTracks(OLATResource videoResource);

	/**
	 * get Track in given lang as VFSLeaf
	 * @param videoResource
	 * @param lang
	 * @return VFSLeaf
	 */
	public VFSLeaf getTrack(OLATResource videoResource, String lang);

	/**
	 * remove a track in given language in videoResource
	 * @param videoResource
	 * @param lang
	 */
	public void removeTrack(OLATResource videoResource, String lang);

	/**
	 * get Frame at given frameNumber in video and save it in the VFSLeaf 'frame'
	 * @param videoResource
	 * @param frameNumber
	 * @param frame
	 * @return true if successfull or false
	 * @throws IOException
	 */
	public boolean getFrame(VFSLeaf video, int frameNumber, VFSLeaf frame) throws IOException;

	/**
	 * Returns the HandBrakeCLI executable.

	 * @return Either the name of the executable as a full path or just the file name
	 *         (if the executable is on the PATH of the process).
	 */
	public String getHandBrakeCliExecutable();

	/**
	 * Trigger the transcoding process to generate versions of the video
	 * 
	 * @param video
	 * @return
	 */
	public void startTranscodingProcess(OLATResource video);
	
	/**
	 * Get all video transcodings for a specific video resource, sorted by
	 * resolution, highes resolution first
	 * 
	 * @param video
	 * @return
	 */
	public List<VideoTranscoding> getVideoTranscodings(OLATResource video);
	
	public VideoTranscoding getVideoTranscoding(Long key);
	
	/**
	 * Gets the all vidoe transcodings.
	 *
	 * @return the all vidoe transcodings
	 */
	public List<VideoTranscoding> getAllVideoTranscodings();
	
	/**
	 * Gets the one video resolution.
	 *
	 * @return the one video resolution
	 */
	public List<VideoTranscoding> getOneVideoResolution(int resolution);
	
	/**
	 * Gets the all video transcodings.
	 *
	 * @return the all video transcodings
	 */
	public List<TranscodingCount> getAllVideoTranscodingsCount();
	
	/**
	 * Gets the all video transcodings count success.
	 *
	 * @param errorcode the errorcode
	 * @return the all video transcodings count success
	 */
	public List<TranscodingCount> getAllVideoTranscodingsCountSuccess(int errorcode);

	/**
	 * Gets the all video transcodings count fails.
	 *
	 * @param errorcode the errorcode
	 * @return the all video transcodings count fails
	 */
	public List<TranscodingCount> getAllVideoTranscodingsCountFails(int errorcode);

	/**
	 * Get a human readable aspect ratio from the given video size. Recognizes
	 * the most common aspect ratios
	 * 
	 * @param width
	 * @param height
	 * @return String containing a displayable aspect ratio
	 */
	public String getAspectRatio(int width, int height);

	/**
	 * Create a display title for the given resolution. The title uses the i18n
	 * keys for standard resolutions. For non standard resolutions, the
	 * "original" translation is used
	 * 
	 * @param resolution The resolution of the video
	 * @param translator The translator to be used
	 * @return The display title for this resolution
	 */
	public String getDisplayTitleForResolution(int resolution, Translator translator);

	/**
	 * Get the master container for this resource where the actual video is stored
	 * @param videoResource
	 * @return VFSContainer
	 */
	public VFSContainer getMasterContainer(OLATResource videoResource);

	/**
	 * Get the container holding thumbnails for this video resource
	 * @param videoResource The video resource
	 * @return VFSContainer
	 */
	VFSContainer getThumbnailsContainer(OLATResource videoResource);

	/**
	 * Delete the container holding thumbnails for this video resource.
	 *
	 * @param videoResource The video resource
	 */
	void deleteThumbnails(OLATResource videoResource);

	/**
	 * Get the container that contains media files from video comments.
	 *
	 * @param videoResource The video resource
	 * @return VFSContainer
	 */
	VFSContainer getCommentMediaContainer(OLATResource videoResource);

	/**
	 * Get the container where all the transcoded videos are stored
	 * @param videoResource
	 * @return VFSContainer
	 */
	public VFSContainer getTranscodingContainer(OLATResource videoResource);

	/**
	 * Get the master video file
	 * @param videoResource
	 * @return VFSLeaf or NULL if it does not exist
	 */
	public VFSLeaf getMasterVideoFile(OLATResource videoResource);

	/**
	 * Get a media resource which represents an export of a video resource
	 * @param repoEntry
	 * @return VideoExportMediaResource which generates a ZIP file on the fly
	 */
	public VideoExportMediaResource getVideoExportMediaResource(RepositoryEntry repoEntry);

	/**
	 * Check if the given file is an archive generated by the export (and thus
	 * can be imported again). The validation callback is set to true if valid
	 * and the title and description are extracted
	 *
	 * @param file
	 *            The zip file handle
	 * @param eva
	 *            the resource validation callback
	 * @return true: recognized as video resource; false: not recognized
	 */
	public void validateVideoExportArchive(File file,  ResourceEvaluation eval);

	/**
	 * Import the given file to the resource on disk
	 * @param repoEntry
	 *            The repository entry that represents the video in the repository
	 * @param masterVideo The video file to be added to the repository. Must be an mp4 file.
	 */
	public VideoMeta importFromMasterFile(RepositoryEntry repoEntry, VFSLeaf masterVideo, Identity initialAuthor);

	/**
	 * Import the given export archive to the resource on disk
	 *
	 * @param repoEntry
	 *            The repository entry that represents the video in the repository
	 * @param exportArchive
	 *            The archive to be added to the repository. The archive must be
	 *            created by the video export feature.
	 */
	public VideoMeta importFromExportArchive(RepositoryEntry repoEntry, VFSLeaf exportArchive, Identity initialAuthor);

	/**
	 * Update video transcoding
	 *
	 * @param videoTranscoding
	 * @return VideoTranscoding the updated transcoding object
	 */
	public VideoTranscoding updateVideoTranscoding(VideoTranscoding videoTranscoding);

	/**
	 * Copy video resource to identical new video resource.
	 * @param sourceResource the existing video resource
	 * @param targetResource the empty new resource
	 */
	public void copyVideo(RepositoryEntry sourceEntry, RepositoryEntry targetEntry);

	/**
	 * Delete the video transcodings on disk an in database
	 * @param videoResource
	 * @return true: success; false: failed
	 */
	public boolean deleteVideoTranscodings(OLATResource videoResource);

	/**
	 * Returns an extra info string that should be displayed when importing a video resource.
	 *
	 *  @return An extra info string for the video resource regarding optimization, or null.
	 */
	public String getImportInfoString(Locale locale);

	/**
	 * Returns the number of video master files that are ready for optimization.
	 *
	 * @return The number of video master files that can be optimized.
	 */
	public long numberOfVideoMasterFilesReadyForOptimization();

	/**
	 * Attempts to optimize memory usage for a video resource. If possible and
	 * reasonable, the master file is replaced with the largest transcoded file, and
	 * the transcoded file is removed.
	 */
	public void optimizeMemoryForVideo(OLATResource videoResource);


	/**
	 * Optimizes memory usage for video resources that can be optimized by replacing the master file by a
	 * matching transcoded file.
	 */
	public void optimizeMemoryForVideos();

	/**
	 * Delete single transcoding of resource
	 * @param videoTranscoding
	 * @return
	 */
	public void deleteVideoTranscoding(VideoTranscoding videoTranscoding);

	/**
	 * @return List of video transcodings which have not yet been done
	 */
	public List<VideoTranscoding> getVideoTranscodingsPendingAndInProgress();

	/**
	 * Gets the failed video transcodings.
	 *
	 * @return list of failed VideoTranscoding
	 */
	public List<VideoTranscoding> getFailedVideoTranscodings();

	/**
	 * Returns a list with
	 * @param videoResource
	 * @return List with versions of videos which are
	 */
	public List<Integer> getMissingTranscodings(OLATResource videoResource, boolean checkForOptimization);

	/**
	 * create a VideoTransconding with the given configuration.
	 * @param video
	 * @param resolution
	 * @param format
	 * @return
	 */
	public VideoTranscoding createTranscoding(OLATResource video, int resolution,String format);

	/**
	 * Checks for chapters.
	 *
	 * @param videoResource the video resource
	 * @return true, if successful
	 */
	public boolean hasChapters(OLATResource videoResource);

	/**
	 * Load chapters.
	 *
	 * @param chapters the chapters
	 * @param olatResource the video resource
	 */
	public List<VideoChapterTableRow> loadChapters(OLATResource olatResource);

	/**
	 * Save chapters.
	 *
	 * @param chapters the chapters
	 * @param olatResource the video resource
	 */
	public void saveChapters(List<VideoChapterTableRow> chapters, OLATResource olatResource);


	public VideoMarkers loadMarkers(OLATResource olatResource);

	public void saveMarkers(VideoMarkers markers, OLATResource olatResource);

	VideoSegments loadSegments(OLATResource olatResource);

	void saveSegments(VideoSegments segments, OLATResource olatResource);

	VideoComments loadComments(OLATResource olatResource);

	void saveComments(VideoComments comments, OLATResource olatResource);

	void deleteUnusedCommentFiles(VideoComments comments, OLATResource olatResource);

	public VideoQuestions loadQuestions(OLATResource videoResource);

	public void saveQuestions(VideoQuestions questions, OLATResource videoResource);


	public File getAssessmentDirectory(OLATResource videoResource);

	public File getQuestionDirectory(OLATResource videoResource, VideoQuestion question);

	public VFSContainer getQuestionContainer(OLATResource videoResource, VideoQuestion question);

	/**
	 * @param videoResource The video resource
	 * @param question The question
	 * @return The file of the question item, in its directory (see
	 * 		{@link #getQuestionDirectory(OLATResource, VideoQuestion)})
	 * @throws org.olat.core.logging.AssertException if the file name of the
	 * 		question is not a relative path staying in the directory of the
	 * 		questions
	 */
	public File getQuestionFile(OLATResource videoResource, VideoQuestion question);


	/**
	 * Gets the video duration.
	 *
	 * @param OLATResource videoResource
	 * @return the video duration
	 */
	public long getVideoDuration(OLATResource videoResource);

	public long getVideoFrameCount(VFSLeaf videoFile);

	public VFSLeaf downloadTmpVideo(OLATResource videoResource, VideoMeta videoMetadata);

	/**
	 * Gets the video resolution from olat resource.
	 *
	 * @param videoResource the video resource
	 * @return the video resolution from olat resource
	 */
	public Size getVideoResolutionFromOLATResource (OLATResource videoResource);

	/**
	 * Gets the video resources metadata.
	 * @param searchParams
	 *
	 * @return the video resources metadata
	 */
	public List<VideoMeta> getVideoMetadata(VideoMetadataSearchParams searchParams);

	/**
	 * Gets the video meta data.
	 *
	 * @param videoResource the video resource
	 * @return the video meta data
	 */
	public VideoMeta getVideoMetadata(OLATResource videoResource);

	/**
	 * Exchange poster of the new resource.
	 *
	 * @param videoResource the OLATResource
	 * @param changedBy
	 */
	public void exchangePoster(OLATResource videoResource, Identity changedBy);

	/**
	 * Update video metadata.
	 *
	 * @param videoResource the OLATResource
	 * @param uploadVideo the upload video
	 * @param changedBy
	 */
	public VideoMeta updateVideoMetadata(OLATResource videoResource, VFSLeaf uploadVideo, Identity changedBy);

	/**
	 * This method can repair old formats like zip, mov...
	 * @param meta
	 * @return
	 */
	public VideoMeta checkUnkownVideoFormat(VideoMeta meta);

	/**
	 * Only for downloadable URL.
	 * @param url
	 * @param changedBy
	 * @param videoResource
	 */
	public RepositoryEntry updateVideoMetadata(RepositoryEntry entry, String url, VideoFormat format, Identity changedBy);

	/**
	 * Update the duration of the video, in repository entry as expenditure of work
	 * and in video metadata.
	 *
	 * @param entry The resource
	 * @param durationInSeconds The duration in seconds.
	 * @param changedBy
	 * @return The updated repository entry
	 */
	public RepositoryEntry updateVideoMetadata(RepositoryEntry entry, Long durationInSeconds, Identity changedBy);

	public VideoMeta updateVideoMetadata(VideoMeta meta);

	/**
	 * Gets the all video repo entries.
	 *
	 * @param typename of a type
	 * @return repo entries
	 */
	public List<RepositoryEntry> getAllVideoRepoEntries (String typename);

	/**
	 * Delete video metadata.
	 *
	 * @param videoResource the video resource
	 */
	public boolean deleteVideoMetadata(OLATResource videoResource);

	/**
	 * Creates the video metadata.
	 *
	 * @param repoEntry the repo entry
	 * @param size the size
	 * @param fileName the file name
	 * @return the video meta
	 */
	public VideoMeta createVideoMetadata(RepositoryEntry repoEntry, long size, String fileName);

	public VideoMeta createVideoMetadata(RepositoryEntry repoEntry, String url, VideoFormat type);

	/**
	 * Rewrite a Panopto video URL to a useable mp4 URL.
	 *
	 * @param url
	 * @return
	 */
	public String toPodcastVideoUrl(String url);

	/**
	 * Start transcoding process if enabled.
	 *
	 * @param video the video
	 */
	public void startTranscodingProcessIfEnabled(OLATResource video);

	/**
	 * Retranscode failed video transcoding.
	 *
	 * @param videoTranscoding
	 * @return
	 */
	public VideoTranscoding retranscodeFailedVideoTranscoding(VideoTranscoding videoTranscoding);

	/**
	 * Post video transcoding jobs to the configured transcoder.
	 */
	public void postVideoTranscodingJobs();

	/**
	 * Handle a video transcoding job status.

	 * @param status The job status object.
	 */
	public void handleVideoTranscodingJobStatus(TranscoderJobStatus status);

	/**
	 * Trigger a status event for a video resource.

	 * @param resourceKey The key of a video resource.
	 */
	public void fireVideoTranscodingStatusEvent(Long resourceKey);

	/**
	 * Delete generated files in service.
	 *
	 * @param uuid Of the job that generated the files.
	 */
	public void deleteGeneratedInService(String uuid);

	public void registerForStatusEvent(GenericEventListener listener);

	public void deregisterForStatusEvent(GenericEventListener listener);
	
	/**
	 * Checks for master container.
	 *
	 * @param videoResource
	 * @return true, if master container can be resolved
	 */
	public boolean hasMasterContainer(OLATResource videoResource);

	/**
	 * Checks if meta data is available for the given resource
	 *
	 * @param videoResource
	 * @return true, if meta data can be resolved
	 */
	public boolean hasVideoMetadata(OLATResource videoResource);

	/**
 	 * get Frame at given frameNumber in video and save it in the VFSLeaf 'frame' if the image is not mostly black
 	 *
	 * @param videoResource
	 * @param frameNumber
	 * @param duration
	 * @param frame resource
	 * @return true if image proposal is mostly black
	 */
	public boolean getFrameWithFilter(VFSLeaf video, Size movieSize, int frameNumber, long duration, VFSLeaf frame);

	/**
	 * Checks if a video repository entry is in use by a course node.
	 *
	 * @param videoEntry The video repository entry
	 * @return true if the video repository entry is in use
	 */
	public boolean isInUse(RepositoryEntry videoEntry);

	/**
	 * Uses the oEmbed API to look up the title and description of a streaming video identified by the given 'url'.
	 *
	 * @param url                The url of the streaming video. Currently supports youtube and vimeo. If 'forRepositoryEntry' is false, it also supports nanoo.tv.
	 * @param forRepositoryEntry This tells the method that the lookup is for a repository entry.
	 * @return A pair consisting of a title and a description. If no data can be found for one of the elements, a null
	 * objects is returned.
	 */
	public Pair<String, String> lookUpTitleAndDescription(String url, boolean forRepositoryEntry);

	/**
	 * Uses the oEmbed API to look up the thumbnail of a streaming video identified by the given 'url'.
	 *
	 * @param url The url of the streaming video. Currently supports youtube and vimeo.
	 * @param targetContainer The place where the thumbnail file should be stored.
	 * @param targetUuid A unique ID that is used to give the thumbnail file a unique name.
	 * @return The name of the file that the downloaded file was stored in, null if unsuccessful.
	 */
	public String lookUpThumbnail(String url, VFSContainer targetContainer, String targetUuid);

	public boolean isRestrictedDomain(RepositoryEntry videoEntry);
}