/**
 * Voice mode of the course element "Communication Trainer" (prototype).
 *
 * Records one Learner turn with MediaRecorder, uploads it to the mapper of
 * the run controller (the server transcribes it and adds it as a normal
 * Learner turn), and plays the synthesised audio of the newest reply of the
 * Simulated person. The page carries no key and no provider URL: the
 * mapper URL and the texts come from the element .o_comm_trainer_voice_conf.
 *
 * The speech input is there only with audio on and in the input mode
 * "Voice" of the run view. Without the element .o_comm_trainer_voice_conf
 * (audio off) the script stops the reply audio and releases the
 * microphone; in the input mode "Text" (data-input-mode="text") it
 * releases the microphone, the reply audio still plays.
 *
 * Manual mode: a click on "Record" opens the microphone and starts the
 * recording, a second click sends it, then the microphone closes.
 *
 * Automatic mode (switch "Auto", off by default, kept in this page only):
 * the microphone stays open. A level detection on the same stream (Web
 * Audio AnalyserNode) starts the recording when the Learner speaks and
 * sends it after a pause, through the same upload as the manual mode, with
 * the flag mode=auto. The flag is untrusted information for the server.
 * Detection is paused while a turn is processed and while the reply plays
 * (no barge-in). While the microphone of the automatic mode stays open, the
 * live region announces nothing: the microphone would record the screen
 * reader. It announces the request for the microphone and each message
 * after which the microphone is closed. The status text and the indicator
 * show each state.
 *
 * The reply audio and the replay of the end view (commtrainerreplay.js)
 * never play at the same time: each pauses the other before it plays.
 *
 * End while the last reply is spoken: when a turn ends the conversation with
 * a visible reply, the server keeps the view of the conversation and marks
 * the element of the texts with data-end-hold. The script reports the end
 * (window.o_commTrainerEndHold, a form event of the run template)
 * by the state of the reply audio of the held turn, see heldReplyState():
 * "pending" (the autoplay has not started yet) and "loading" and "playing"
 * wait; "done" (the clip has ended, was paused or stopped, failed to load or
 * was refused by the browser, or it played before this page: a reload) and
 * "none" (no player) report at once. The wait is bounded: the length of the
 * clip and END_HOLD_MARGIN_MS, at most data-end-hold-ms from the first view
 * of the wait. A refused report (the page is busy) is sent again until the
 * end view is shown. A view without a reply player (an abort hides the
 * reply) stops the reply audio.
 *
 * No clipped start: MediaRecorder writes a container (WebM, Ogg, MP4) whose
 * header is in the first chunk, thus a chunk can neither be dropped from the
 * start nor be put before a later recording. Instead a recorder runs while
 * the detection waits and is replaced by a new one every TUNING.prerollMs
 * when no speech came: a kept recording starts at most that long before the
 * speech, and the start of the speech is always in it.
 *
 * The level meter shows the level of the open microphone in both modes. All
 * tuning values are in TUNING; the console function
 * o_commTrainerVoice.levels() shows the current level, noise floor
 * and thresholds, o_commTrainerVoice.tune({...}) changes values
 * for this page.
 *
 * The run template re-renders the form often. The state lives in this
 * closure and bind() applies it to the new DOM after each render. Screen
 * reader announcements go to one live region outside the form, thus a
 * re-render does not repeat them.
 *
 * Initial date: 2026-11-19
 * @author gnaegi, https://www.frentix.com
 */
(function() {
	"use strict";

	if (window.o_commTrainerVoice) {
		window.o_commTrainerVoice.bind();
		return;
	}

	// ----- tuning values of the automatic mode and of the level meter -----
	var TUNING = {
		/** The interval of the level measurement, ms */
		levelIntervalMs: 50,
		/** Speech starts this many dB above the noise floor */
		startMarginDb: 12,
		/** Speech goes on while the level stays this many dB above the noise floor (hysteresis) */
		continueMarginDb: 6,
		/** The lowest start threshold, also in a very quiet room, dBFS */
		startMinDb: -55,
		/** The level must stay above the start threshold this long: a click or a knock is no speech, ms */
		startHoldMs: 150,
		/** A pause of this length below the continue threshold ends the speech, ms */
		endPauseMs: 1800,
		/** Shorter speech is not sent, ms */
		minSpeechMs: 600,
		/** The time in which a click on "Cancel sending" discards the recording, ms */
		cancelWindowMs: 1000,
		/** A waiting recorder is replaced after this time without speech: the most silence before the speech, ms */
		prerollMs: 3000,
		/** After the microphone opens and after each pause: no speech start, the noise floor settles, ms */
		settleMs: 500,
		/** The noise floor at the start and its limits, dBFS */
		noiseFloorStartDb: -60,
		noiseFloorMinDb: -80,
		noiseFloorMaxDb: -30,
		/** How fast the noise floor follows a lower level, share per measurement */
		noiseFloorFall: 0.3,
		/** How fast the noise floor follows a higher level, share per measurement */
		noiseFloorRise: 0.01,
		/** The same while the detection settles */
		noiseFloorSettleRise: 0.05,
		/** The range of the level meter, dBFS */
		meterMinDb: -70,
		meterMaxDb: -10,
		/** With prefers-reduced-motion the meter changes at most this often, ms */
		meterReducedMs: 250
	};

	var MIME_TYPES = ['audio/webm;codecs=opus', 'audio/webm', 'audio/ogg;codecs=opus', 'audio/ogg', 'audio/mp4'];
	var MIN_RECORDING_MS = 600;
	// an unanswered microphone prompt of the browser does not lock the button for longer
	var PERMISSION_TIMEOUT_MS = 15000;
	// after an accepted upload the detection waits at most this long for the page to show the turn
	var AWAIT_TURN_MS = 10000;
	// the recorder reports its stop within this time, or the recording goes on without the report
	var RECORDER_STOP_MS = 2000;
	// the server answers an upload within this time (its transcription deadline is 20 s)
	var UPLOAD_TIMEOUT_MS = 40000;
	var SILENCE_DB = -120;
	var STORAGE_KEY = 'o_comm_trainer_voice_played';
	// the end waits for the clip and this margin
	var END_HOLD_MARGIN_MS = 2000;
	// a report of the end that the page refused is sent again after this time
	var END_HOLD_RETRY_MS = 1500;
	var LIVE_REGION_ID = 'o_comm_trainer_voice_live';

	// idle, starting, recording, pending (send window), processing, listening (automatic, waits for speech),
	// paused (automatic, detection paused)
	var state = 'idle';
	// true while the switch "Auto" is on
	var auto = false;
	var message = null;
	// the open microphone: {stream, context, analyser, data, timer}
	var mic = null;
	// the running recording: {recorder, chunks, startedAt, stoppedAt, done}
	var rec = null;
	var stopTimer = null;
	var sendTimer = null;
	// the number of the current microphone request: a later or timed out request changes it
	var permissionRequest = 0;
	var permissionTimer = null;
	// the AudioContext of an open microphone request
	var pendingContext = null;
	// the upload URL of the element where the microphone opened
	var recordingUrl = null;
	// the upload URL of the element of the last bind(), changes with a new controller
	var boundUrl = null;

	// the level detection
	var level = SILENCE_DB;
	var noiseFloor = TUNING.noiseFloorStartDb;
	var settleUntil = 0;
	var aboveSince = 0;
	var speechStartedAt = 0;
	var lastSpeechAt = 0;
	var awaitTurnUntil = 0;
	var awaitTurnReplyKey = null;
	var meterUpdatedAt = 0;
	var reducedMotion = false;
	var lastAnnounced = null;
	var lastAnnouncedAt = 0;

	var audio = null;
	var unlocked = false;
	var listeners = false;
	var watchTimer = null;
	var blobKey = null;
	var blobUrl = null;
	var loadingKey = null;
	var failedKeys = {};
	var lastPlayedKey = readPlayed();
	// the wait of the end view for the last reply
	var endHoldStarted = 0;
	var endHoldClipEnd = 0;
	var endHoldSentAt = 0;
	var endHoldTimer = null;

	function noop() {
		// nothing
	}

	function conf() {
		var el = document.querySelector('.o_comm_trainer_voice_conf');
		return el ? el.dataset : null;
	}

	function recordButton() {
		return document.querySelector('.o_comm_trainer_voice_record');
	}

	function autoToggle() {
		return document.querySelector('.o_comm_trainer_voice_auto');
	}

	// the waiting row of a running turn, not the one of the evaluation
	function waitingRow() {
		return document.querySelector('.o_comm_trainer_transcript .o_comm_trainer_waiting');
	}

	// the input mode "Text": the Learner writes, the microphone is released
	function textMode() {
		return !!document.querySelector('.o_comm_trainer [data-input-mode="text"]');
	}

	// localStorage: a second tab of the same conversation does not play the reply again
	function readPlayed() {
		try {
			return window.localStorage.getItem(STORAGE_KEY);
		} catch (e) {
			return null;
		}
	}

	function writePlayed(key) {
		lastPlayedKey = key;
		try {
			window.localStorage.setItem(STORAGE_KEY, key);
		} catch (e) {
			// private mode: the reply may play again after a reload
		}
	}

	function announce(text) {
		if (!text) {
			return;
		}
		var now = Date.now();
		if (text === lastAnnounced && now - lastAnnouncedAt < 3000) {
			// the detection can pause and listen again within a moment
			return;
		}
		lastAnnounced = text;
		lastAnnouncedAt = now;
		var region = document.getElementById(LIVE_REGION_ID);
		if (!region) {
			region = document.createElement('div');
			region.id = LIVE_REGION_ID;
			region.className = 'sr-only';
			region.setAttribute('role', 'status');
			region.setAttribute('aria-live', 'polite');
			document.body.appendChild(region);
		}
		region.textContent = '';
		setTimeout(function() {
			region.textContent = text;
		}, 50);
	}

	function supported() {
		return !!(navigator.mediaDevices && navigator.mediaDevices.getUserMedia && window.MediaRecorder);
	}

	function autoSupported() {
		return supported() && !!(window.AudioContext || window.webkitAudioContext);
	}

	function pickMimeType() {
		if (!window.MediaRecorder || typeof window.MediaRecorder.isTypeSupported !== 'function') {
			return '';
		}
		for (var i = 0; i < MIME_TYPES.length; i++) {
			if (window.MediaRecorder.isTypeSupported(MIME_TYPES[i])) {
				return MIME_TYPES[i];
			}
		}
		return '';
	}

	// MediaRecorder can report video/webm for an audio-only stream
	function uploadType(type) {
		var t = (type || '').toLowerCase();
		if (t.indexOf('video/') === 0) {
			t = 'audio/' + t.substring(6);
		}
		return t || 'audio/webm';
	}

	function maxRecordingMs() {
		var c = conf();
		var max = c ? parseInt(c.maxSeconds, 10) : 0;
		return (max > 0 ? max : 60) * 1000;
	}

	function setState(newState, announcement) {
		state = newState;
		render();
		announce(announcement);
	}

	function setMessage(text, error) {
		message = text ? { text: text, error: !!error } : null;
		render();
		announce(text);
	}

	// a message while the microphone of the automatic mode stays open: shown, not announced
	function showQuietly(text, error) {
		message = text ? { text: text, error: !!error } : null;
		render();
	}

	// ----- rendering -----

	function render() {
		var c = conf();
		if (!c) {
			return;
		}
		var recording = state === 'recording';
		var pending = state === 'pending';
		var busy = state === 'starting' || state === 'processing' || (state === 'paused' && turnRuns());
		var btn = recordButton();
		if (btn) {
			var icon = btn.querySelector('i');
			if (icon) {
				// while the browser asks for the microphone, the status text explains the wait;
				// while the recording is transcribed, the AI animation next to the button
				var iconCss = 'o_icon o_icon_audio_record';
				if (pending) {
					iconCss = 'o_icon o_icon_ban';
				} else if (recording) {
					iconCss = 'o_icon o_icon_square';
				}
				icon.className = iconCss;
			}
			// "Record", "Submit" while the recording runs, "Cancel sending" in the send window
			var label = btn.querySelector('span');
			var labelText = pending ? c.labelCancel : (recording ? c.labelSubmit : c.labelRecord);
			if (label && labelText && label.textContent !== labelText) {
				label.textContent = labelText;
			}
			btn.classList.toggle('btn-danger', recording || pending);
			btn.classList.toggle('btn-default', !recording && !pending);
			btn.classList.toggle('active', recording);
			btn.classList.toggle('disabled', busy);
			btn.setAttribute('aria-disabled', busy ? 'true' : 'false');
		}
		var ai = document.querySelector('.o_comm_trainer_voice_record + .o_comm_trainer_voice_ai');
		if (ai) {
			ai.hidden = state !== 'processing';
		}
		renderIndicator(c, recording, pending);
		renderAutoToggle();
		renderStatus(c, recording, pending);
		renderLevel(Date.now(), true);
	}

	// the state as icon and text next to the button, never as colour only
	function renderIndicator(c, recording, pending) {
		var el = document.querySelector('.o_comm_trainer_voice_indicator');
		if (!el) {
			return;
		}
		var text = null;
		var iconCss = '';
		var css = '';
		if (recording || pending) {
			text = recording ? c.stateRecording : c.stateSending;
			iconCss = 'o_icon o_icon_circle_color';
			css = 'text-danger';
		} else if (state === 'listening') {
			text = c.stateListening;
			iconCss = 'o_icon o_icon_audio_record';
			css = 'text-info';
		} else if (auto && mic && (state === 'paused' || state === 'processing')) {
			// only the automatic mode pauses with an open microphone; the manual
			// mode closes it with the send
			text = c.statePaused;
			iconCss = isPlaying() ? 'o_icon o_icon_audio' : 'o_icon o_icon_audio_record';
			css = 'text-muted';
		}
		el.hidden = !text;
		el.classList.toggle('text-danger', css === 'text-danger');
		el.classList.toggle('text-info', css === 'text-info');
		el.classList.toggle('text-muted', css === 'text-muted');
		var icon = el.querySelector('i');
		if (icon) {
			icon.className = iconCss;
		}
		var span = el.querySelector('span');
		if (span && span.textContent !== (text || '')) {
			span.textContent = text || '';
		}
	}

	// the toggle switch of OpenOlat (FormToggleRenderer, SWITCH): the handle is
	// left when off and right when on
	function renderAutoToggle() {
		var btn = autoToggle();
		if (!btn) {
			return;
		}
		btn.setAttribute('aria-checked', auto ? 'true' : 'false');
		btn.classList.toggle('o_toggle_on', auto);
		btn.classList.toggle('o_toggle_off', !auto);
		var handle = btn.querySelector('.o_icon_toggle');
		if (handle && (auto ? btn.lastChild !== handle : btn.firstChild !== handle)) {
			// one space between the handle and the texts, as the renderer writes it
			Array.prototype.slice.call(btn.childNodes).forEach(function(node) {
				if (node.nodeType === 3 && !node.nodeValue.trim()) {
					btn.removeChild(node);
				}
			});
			if (auto) {
				btn.appendChild(document.createTextNode(' '));
				btn.appendChild(handle);
			} else {
				btn.insertBefore(handle, btn.firstChild);
				btn.insertBefore(document.createTextNode(' '), handle.nextSibling);
			}
		}
		// switching on needs the microphone: only when nothing else uses it
		var disabled = !auto && state !== 'idle';
		btn.disabled = disabled;
		btn.classList.toggle('o_toggle_disabled', disabled);
	}

	function renderStatus(c, recording, pending) {
		var status = document.querySelector('.o_comm_trainer_voice_status');
		if (!status) {
			return;
		}
		var text = '';
		var error = false;
		if (state === 'starting') {
			text = c.msgPermission;
		} else if (recording) {
			text = c.msgRecording;
		} else if (pending) {
			text = c.msgPending;
		} else if (state === 'processing') {
			text = c.msgProcessing;
		} else if (message) {
			text = message.text;
			error = message.error;
		} else if (state === 'listening') {
			text = c.msgListening;
		} else if (state === 'paused' && mic) {
			text = c.msgPaused;
		}
		if (status.textContent !== text) {
			status.textContent = text;
		}
		status.classList.toggle('text-danger', error);
	}

	// only the width changes: no decorative animation, also with prefers-reduced-motion
	function renderLevel(now, force) {
		var meter = document.querySelector('.o_comm_trainer_voice_meter');
		if (!meter) {
			return;
		}
		// the manual mode sends and closes the microphone: no meter while it sends
		var show = !!(mic && mic.analyser) && (auto || state !== 'processing');
		if (meter.hidden === show) {
			meter.hidden = !show;
		}
		if (!show) {
			return;
		}
		if (!force && reducedMotion && now - meterUpdatedAt < TUNING.meterReducedMs) {
			return;
		}
		meterUpdatedAt = now;
		var bar = meter.firstElementChild;
		if (!bar) {
			return;
		}
		var share = (level - TUNING.meterMinDb) / (TUNING.meterMaxDb - TUNING.meterMinDb);
		var width = Math.round(Math.max(0, Math.min(1, share)) * 20) * 5 + '%';
		if (bar.style.width !== width) {
			bar.style.width = width;
		}
		var red = state === 'recording' || state === 'pending';
		bar.classList.toggle('progress-bar-danger', red);
		bar.classList.toggle('progress-bar-info', state === 'listening');
		meter.classList.toggle('o_comm_trainer_voice_meter_paused', !red && state !== 'listening');
	}

	// ----- microphone and level -----

	// created in the click: some browsers start an AudioContext only in a user gesture
	function createAudioContext() {
		var Ctx = window.AudioContext || window.webkitAudioContext;
		if (!Ctx) {
			return null;
		}
		try {
			var context = new Ctx();
			resumeContext(context);
			return context;
		} catch (e) {
			return null;
		}
	}

	function resumeContext(context) {
		try {
			var p = context && context.resume ? context.resume() : null;
			if (p && typeof p.catch === 'function') {
				p.catch(noop);
			}
		} catch (e) {
			// the meter stays at zero
		}
	}

	function closeContext(context) {
		if (!context) {
			return;
		}
		try {
			var p = context.close();
			if (p && typeof p.catch === 'function') {
				p.catch(noop);
			}
		} catch (e) {
			// already closed
		}
	}

	/**
	 * Asks for the microphone (at most PERMISSION_TIMEOUT_MS) and calls
	 * onOpen when it is open. A denied or failed microphone switches the
	 * automatic mode off with the message of the manual mode.
	 */
	function openMic(onOpen) {
		var c = conf();
		recordingUrl = c.uploadUrl;
		clearPermissionTimer();
		var request = ++permissionRequest;
		permissionTimer = setTimeout(function() {
			onPermissionTimeout(request);
		}, PERMISSION_TIMEOUT_MS);
		closeContext(pendingContext);
		var context = createAudioContext();
		pendingContext = context;
		setState('starting', c.msgPermission);
		navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: true, noiseSuppression: true } })
			.then(function(stream) {
				if (pendingContext === context) {
					pendingContext = null;
				}
				if (request !== permissionRequest) {
					// granted after the timeout or after the switch off: nobody waits for it
					stopTracks(stream);
					closeContext(context);
					return;
				}
				clearPermissionTimer();
				closeMic();
				mic = { stream: stream, context: context, analyser: null, data: null, timer: null };
				startLevel(mic);
				onOpen();
			})
			.catch(function(err) {
				if (pendingContext === context) {
					pendingContext = null;
				}
				closeContext(context);
				if (request !== permissionRequest) {
					return;
				}
				clearPermissionTimer();
				var name = err && err.name;
				var microphone = name === 'NotAllowedError' || name === 'SecurityError' || name === 'NotFoundError'
					|| name === 'NotReadableError' || name === 'OverconstrainedError';
				var cc = conf();
				failMicrophone(cc ? (microphone ? cc.msgMicrophone : cc.msgUnsupported) : null);
			});
	}

	function failMicrophone(text) {
		auto = false;
		closeMic();
		state = 'idle';
		setMessage(text, true);
	}

	function clearPermissionTimer() {
		if (permissionTimer) {
			clearTimeout(permissionTimer);
			permissionTimer = null;
		}
	}

	// The browser prompt is still open: free the button, a late answer is ignored
	function onPermissionTimeout(request) {
		permissionTimer = null;
		if (request !== permissionRequest || state !== 'starting') {
			return;
		}
		permissionRequest++;
		closeContext(pendingContext);
		pendingContext = null;
		var wasAuto = auto;
		auto = false;
		state = 'idle';
		var c = conf();
		var text = c ? ((wasAuto ? c.msgPermissionTimeoutAuto : c.msgPermissionTimeout) || c.msgMicrophone) : null;
		setMessage(text, false);
	}

	// one measurement on the stream of the recording serves the meter and the detection
	function startLevel(m) {
		reducedMotion = !!(window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches);
		level = SILENCE_DB;
		noiseFloor = TUNING.noiseFloorStartDb;
		if (!m.context) {
			return;
		}
		try {
			var source = m.context.createMediaStreamSource(m.stream);
			var analyser = m.context.createAnalyser();
			analyser.fftSize = 1024;
			// some browsers process a node only on a path to the output: a muted path, no sound
			var mute = m.context.createGain();
			mute.gain.value = 0;
			source.connect(analyser);
			analyser.connect(mute);
			mute.connect(m.context.destination);
			m.analyser = analyser;
			m.data = analyser.getFloatTimeDomainData ? new Float32Array(analyser.fftSize) : new Uint8Array(analyser.fftSize);
			resumeContext(m.context);
			m.timer = setInterval(tick, TUNING.levelIntervalMs);
		} catch (e) {
			m.analyser = null;
		}
	}

	function closeMic() {
		if (!mic) {
			return;
		}
		var m = mic;
		mic = null;
		if (m.timer) {
			clearInterval(m.timer);
		}
		stopTracks(m.stream);
		closeContext(m.context);
		level = SILENCE_DB;
		aboveSince = 0;
		renderLevel(Date.now(), true);
	}

	// the level of the last measurement in dBFS (RMS)
	function measure() {
		var a = mic && mic.analyser;
		if (!a) {
			return SILENCE_DB;
		}
		var data = mic.data;
		var sum = 0;
		var i;
		if (data instanceof Float32Array) {
			a.getFloatTimeDomainData(data);
			for (i = 0; i < data.length; i++) {
				sum += data[i] * data[i];
			}
		} else {
			a.getByteTimeDomainData(data);
			for (i = 0; i < data.length; i++) {
				var v = (data[i] - 128) / 128;
				sum += v * v;
			}
		}
		var rms = Math.sqrt(sum / data.length);
		return rms > 0.000001 ? 20 * Math.log(rms) / Math.LN10 : SILENCE_DB;
	}

	function startThreshold() {
		return Math.max(noiseFloor + TUNING.startMarginDb, TUNING.startMinDb);
	}

	function continueThreshold() {
		return Math.max(noiseFloor + TUNING.continueMarginDb, TUNING.startMinDb - (TUNING.startMarginDb - TUNING.continueMarginDb));
	}

	// the noise floor follows a lower level fast and a higher level slowly
	function adaptNoise(rise) {
		var share = level < noiseFloor ? TUNING.noiseFloorFall : rise;
		noiseFloor += (level - noiseFloor) * share;
		noiseFloor = Math.max(TUNING.noiseFloorMinDb, Math.min(TUNING.noiseFloorMaxDb, noiseFloor));
	}

	function tick() {
		if (!mic) {
			return;
		}
		var now = Date.now();
		level = measure();
		renderLevel(now, false);
		if (auto) {
			detect(now);
		}
	}

	// ----- recorder -----

	function startRecorder() {
		if (!mic) {
			return null;
		}
		var type = pickMimeType();
		var options = { audioBitsPerSecond: 64000 };
		if (type) {
			options.mimeType = type;
		}
		var r = { recorder: null, chunks: [], startedAt: Date.now(), stoppedAt: 0, done: null };
		try {
			r.recorder = new window.MediaRecorder(mic.stream, options);
			r.recorder.ondataavailable = function(ev) {
				if (ev.data && ev.data.size > 0) {
					r.chunks.push(ev.data);
				}
			};
			r.recorder.onstop = function() {
				var done = r.done;
				r.done = null;
				r.stoppedAt = r.stoppedAt || Date.now();
				if (done) {
					done();
				}
			};
			r.recorder.onerror = function() {
				if (rec === r) {
					rec = null;
					onRecorderFailure();
				}
			};
			r.recorder.start();
		} catch (e) {
			return null;
		}
		return r;
	}

	// stops a recorder and throws its data away
	function dropRecorder(r) {
		if (!r || !r.recorder) {
			return;
		}
		r.done = null;
		r.chunks = [];
		try {
			if (r.recorder.state !== 'inactive') {
				r.recorder.stop();
			}
		} catch (e) {
			// already stopped
		}
	}

	// stops a recorder and calls done when its data is complete
	function finishRecorder(r, done) {
		r.stoppedAt = Date.now();
		if (!r.recorder || r.recorder.state === 'inactive') {
			done();
			return;
		}
		r.done = done;
		try {
			r.recorder.stop();
		} catch (e) {
			r.done = null;
			done();
			return;
		}
		// a recorder that never reports its stop must not leave the Learner in "processing"
		window.setTimeout(function() {
			if (r.done === done) {
				r.done = null;
				done();
			}
		}, RECORDER_STOP_MS);
	}

	function restartRecorder() {
		var old = rec;
		rec = startRecorder();
		dropRecorder(old);
		if (!rec) {
			onRecorderFailure();
		}
	}

	function onRecorderFailure() {
		clearStopTimer();
		clearSendTimer();
		dropRecorder(rec);
		rec = null;
		var c = conf();
		if (auto) {
			stopAuto(c ? c.msgUnsupported : null, true);
		} else {
			closeMic();
			state = 'idle';
			setMessage(c ? c.msgUnsupported : null, true);
		}
	}

	function clearStopTimer() {
		if (stopTimer) {
			clearTimeout(stopTimer);
			stopTimer = null;
		}
	}

	function clearSendTimer() {
		if (sendTimer) {
			clearTimeout(sendTimer);
			sendTimer = null;
		}
	}

	// the longest recording counts from the start of the recorder, also its silence before the speech
	function armStopTimer() {
		if (stopTimer || !rec) {
			return;
		}
		var rest = Math.max(0, maxRecordingMs() - (Date.now() - rec.startedAt));
		stopTimer = setTimeout(function() {
			stopTimer = null;
			if (state === 'recording' || state === 'pending') {
				sendRecording();
			}
		}, rest);
	}

	// ----- manual mode and the button -----

	function onRecordClick(e) {
		e.preventDefault();
		unlockAudio();
		var c = conf();
		if (!c) {
			return;
		}
		if (state === 'recording') {
			// manual stop, also in the automatic mode: send now
			sendRecording();
			return;
		}
		if (state === 'pending') {
			cancelSend();
			return;
		}
		if (state === 'listening' || state === 'paused') {
			if (turnRuns()) {
				return;
			}
			// speak now, also during the reply audio
			stopPlayback();
			if (!rec) {
				rec = startRecorder();
			}
			if (!rec) {
				onRecorderFailure();
				return;
			}
			startSpeech(Date.now());
			return;
		}
		if (state !== 'idle') {
			return;
		}
		if (!supported()) {
			setMessage(c.msgUnsupported, true);
			return;
		}
		// never record the reply of the Simulated person
		stopPlayback();
		message = null;
		openMic(beginManualRecording);
	}

	function beginManualRecording() {
		var c = conf();
		if (!recordButton() || !c || state !== 'starting' || c.uploadUrl !== recordingUrl) {
			// the input area is gone meanwhile
			closeMic();
			state = 'idle';
			render();
			return;
		}
		rec = startRecorder();
		if (!rec) {
			onRecorderFailure();
			return;
		}
		speechStartedAt = Date.now();
		lastSpeechAt = speechStartedAt;
		armStopTimer();
		setState('recording', c.msgRecording);
		ensureWatch();
	}

	// drops a manual recording: a typed turn, the end of the conversation or another element
	function abortManual() {
		clearStopTimer();
		clearSendTimer();
		clearPermissionTimer();
		if (state === 'starting') {
			permissionRequest++;
			closeContext(pendingContext);
			pendingContext = null;
		}
		dropRecorder(rec);
		rec = null;
		closeMic();
		if (state !== 'processing') {
			state = 'idle';
		}
		render();
	}

	function sendRecording() {
		clearStopTimer();
		clearSendTimer();
		var r = rec;
		rec = null;
		var automatic = auto;
		if (!r) {
			if (!automatic) {
				closeMic();
				state = 'idle';
				render();
			}
			return;
		}
		var c = conf();
		setState('processing', c ? c.msgProcessing : null);
		finishRecorder(r, function() {
			if (!automatic) {
				// the manual mode closes the microphone with the recording
				closeMic();
			}
			onRecorded(r, automatic);
		});
	}

	function onRecorded(r, automatic) {
		var type = (r.recorder && r.recorder.mimeType) || (r.chunks.length ? r.chunks[0].type : '');
		var duration = (r.stoppedAt || Date.now()) - r.startedAt;
		var blob = new Blob(r.chunks, { type: uploadType(type) });
		var c = conf();
		if (!c || c.uploadUrl !== recordingUrl) {
			// the Learner is in another Communication Trainer element now
			if (auto) {
				stopAuto(null);
			} else {
				state = 'idle';
				render();
			}
			return;
		}
		if (duration < MIN_RECORDING_MS || blob.size === 0) {
			recoverAfterFailure(c.msgShort, true);
			return;
		}
		upload(blob, uploadType(type), c, automatic);
	}

	/**
	 * After a failed or refused recording: the manual mode shows the message.
	 * The automatic mode listens again after a recording without speech
	 * (keepListening), and switches off after any other failure: the Learner
	 * decides, the manual button and typing still work.
	 */
	function recoverAfterFailure(text, keepListening) {
		if (auto && keepListening && mic) {
			state = 'paused';
			showQuietly(text, true);
		} else if (auto) {
			stopAuto(text, true);
		} else {
			state = 'idle';
			setMessage(text, true);
		}
	}

	function upload(blob, type, c, automatic) {
		state = 'processing';
		render();
		// the server treats the flag as untrusted information
		var url = c.uploadUrl + (automatic ? '?mode=auto' : '');
		// no answer within UPLOAD_TIMEOUT_MS: the request is given up, the Learner gets the
		// upload message and can speak again or type
		var abort = typeof window.AbortController === 'function' ? new window.AbortController() : null;
		var abortTimer = abort ? window.setTimeout(function() {
			abort.abort();
		}, UPLOAD_TIMEOUT_MS) : null;
		fetch(url, {
				method: 'POST',
				body: blob,
				headers: { 'Content-Type': type },
				credentials: 'same-origin',
				signal: abort ? abort.signal : undefined
			})
			.then(function(response) {
				window.clearTimeout(abortTimer);
				return response.json()
					.catch(function() {
						return {};
					})
					.then(function(json) {
						if (response.ok && json && json.ok) {
							message = null;
							if (auto) {
								// the turn runs: no detection until the page shows it
								state = 'paused';
								awaitTurnUntil = Date.now() + AWAIT_TURN_MS;
								awaitTurnReplyKey = currentReplyKey();
							} else {
								state = 'idle';
							}
							render();
							poll();
						} else {
							var cc = conf();
							// 422: no speech, too long or too many characters; the next recording may work
							recoverAfterFailure((json && json.message) || (cc ? cc.msgUpload : ''), response.status === 422);
						}
					});
			})
			.catch(function() {
				window.clearTimeout(abortTimer);
				var cc = conf();
				recoverAfterFailure(cc ? cc.msgUpload : '', false);
			});
	}

	// the server pushes a redraw; if the push gets lost, this resets the poll growth
	function poll() {
		if (typeof window.initPolling === 'function') {
			try {
				window.initPolling();
			} catch (e) {
				// ignore
			}
		}
	}

	// ----- automatic mode -----

	function onAutoClick(e) {
		e.preventDefault();
		var c = conf();
		if (auto) {
			stopAuto(null);
			return;
		}
		if (!c || state !== 'idle') {
			render();
			return;
		}
		if (!autoSupported()) {
			setMessage(c.msgUnsupported, true);
			return;
		}
		unlockAudio();
		auto = true;
		message = null;
		openMic(function() {
			if (!mic.analyser) {
				// no level, no detection
				stopAuto(c.msgUnsupported, true);
				return;
			}
			// the next measurement starts the detection, unless a turn runs or the reply plays
			state = 'paused';
			render();
			ensureWatch();
		});
	}

	/**
	 * Switches the automatic mode off: drops a recording that is not sent
	 * yet and closes the microphone. An upload that runs goes on.
	 */
	function stopAuto(text, error) {
		auto = false;
		clearSendTimer();
		if (state !== 'processing') {
			clearStopTimer();
			if (state === 'starting') {
				clearPermissionTimer();
				permissionRequest++;
				closeContext(pendingContext);
				pendingContext = null;
			}
			dropRecorder(rec);
			rec = null;
			state = 'idle';
		}
		awaitTurnUntil = 0;
		closeMic();
		if (text) {
			setMessage(text, error);
		} else {
			render();
		}
	}

	// a turn runs: the upload, the time until the page shows the turn, or the waiting row
	function turnRuns() {
		return state === 'processing' || Date.now() < awaitTurnUntil || !!waitingRow();
	}

	function detectionBlocked() {
		return turnRuns() || isPlaying() || loadingKey !== null || document.hidden;
	}

	function detect(now) {
		if (state === 'paused') {
			if (!detectionBlocked()) {
				startListening(now);
			}
		} else if (state === 'listening') {
			if (detectionBlocked()) {
				pauseListening();
			} else if (now < settleUntil) {
				aboveSince = 0;
				adaptNoise(TUNING.noiseFloorSettleRise);
			} else if (level >= startThreshold()) {
				if (!aboveSince) {
					aboveSince = now;
				}
				if (now - aboveSince >= TUNING.startHoldMs) {
					startSpeech(aboveSince);
				}
			} else {
				aboveSince = 0;
				adaptNoise(TUNING.noiseFloorRise);
				if (!rec || (now - rec.startedAt >= TUNING.prerollMs && level < continueThreshold())) {
					// at most prerollMs of silence before the speech
					restartRecorder();
				}
			}
		} else if (state === 'recording') {
			if (level >= continueThreshold()) {
				lastSpeechAt = now;
			} else if (now - lastSpeechAt >= TUNING.endPauseMs) {
				endSpeech();
			}
		} else if (state === 'pending' && level >= startThreshold()) {
			// the Learner speaks again: no send yet
			clearSendTimer();
			lastSpeechAt = now;
			setState('recording', null);
		}
	}

	function startListening(now) {
		dropRecorder(rec);
		rec = startRecorder();
		if (!rec) {
			onRecorderFailure();
			return;
		}
		settleUntil = now + TUNING.settleMs;
		aboveSince = 0;
		// no announcement while the microphone is open: it would record the screen reader
		setState('listening', null);
	}

	function pauseListening() {
		dropRecorder(rec);
		rec = null;
		aboveSince = 0;
		state = 'paused';
		render();
	}

	function startSpeech(startedAt) {
		speechStartedAt = startedAt;
		lastSpeechAt = Date.now();
		aboveSince = 0;
		message = null;
		armStopTimer();
		var c = conf();
		setState('recording', auto ? null : (c ? c.msgRecording : null));
	}

	function endSpeech() {
		var c = conf();
		if (lastSpeechAt - speechStartedAt < TUNING.minSpeechMs) {
			// a short noise, no speech: nothing is sent, the detection goes on
			clearStopTimer();
			restartRecorder();
			if (rec) {
				setState('listening', null);
			}
			return;
		}
		setState('pending', null);
		sendTimer = setTimeout(function() {
			sendTimer = null;
			if (state === 'pending') {
				sendRecording();
			}
		}, TUNING.cancelWindowMs);
	}

	// a click in the send window: the recording is not sent
	function cancelSend() {
		clearSendTimer();
		clearStopTimer();
		dropRecorder(rec);
		rec = null;
		state = 'paused';
		var c = conf();
		showQuietly(c ? c.msgCancelled : null, false);
	}

	/**
	 * The element, the conversation and the input area must still be there:
	 * else the recording is dropped and the automatic mode switches off. In
	 * the automatic mode the input area is missing while a turn runs.
	 */
	function checkContext() {
		var c = conf();
		if (!c) {
			// the Communication Trainer element is gone (other course element, other page
			// part) or audio is off: no audio, no microphone
			stopPlayback();
			if (auto) {
				stopAuto(null);
			} else if (rec || mic || state === 'starting') {
				abortManual();
			}
			return;
		}
		if (!auto && !rec && !mic && state !== 'starting') {
			return;
		}
		if (textMode()) {
			// the input mode "Text": the microphone is released at once
			if (auto) {
				stopAuto(null);
			} else {
				abortManual();
			}
			return;
		}
		if (c.uploadUrl !== recordingUrl) {
			// another Communication Trainer element or a new conversation
			if (auto) {
				stopAuto(null);
			} else {
				abortManual();
			}
		} else if (!recordButton()) {
			if (auto && turnRuns()) {
				return;
			}
			// a typed turn, a failed turn or the end of the conversation
			if (auto) {
				stopAuto(null);
			} else {
				abortManual();
			}
		}
	}

	function currentReplyKey() {
		var el = document.querySelector('.o_comm_trainer_voice_reply');
		return el ? el.getAttribute('data-audio-key') : null;
	}

	// for the tuning with a real microphone, in the console of the browser
	function tune(values) {
		if (values) {
			Object.keys(values).forEach(function(key) {
				var v = values[key];
				if (Object.prototype.hasOwnProperty.call(TUNING, key) && typeof v === 'number' && isFinite(v)) {
					TUNING[key] = v;
				}
			});
		}
		return JSON.parse(JSON.stringify(TUNING));
	}

	function levels() {
		return {
			state: state,
			level: Math.round(level),
			noiseFloor: Math.round(noiseFloor),
			startThreshold: Math.round(startThreshold()),
			continueThreshold: Math.round(continueThreshold())
		};
	}

	function stopTracks(mediaStream) {
		if (!mediaStream) {
			return;
		}
		mediaStream.getTracks().forEach(function(track) {
			try {
				track.stop();
			} catch (e) {
				// already stopped
			}
		});
	}

	// ----- watch: leaving the element stops the microphone and the audio -----

	function isPlaying() {
		return !!(audio && !audio.paused && !audio.ended);
	}

	// Some browsers fire no "ended" or "pause" (blocked or suspended autoplay,
	// a MP3 blob whose estimated duration is longer than its data): a clip that
	// does not advance for 3 s, or stands at its end, counts as stopped.
	var lastTime = -1;
	var stuckTicks = 0;

	function checkStalled() {
		if (!isPlaying()) {
			lastTime = -1;
			stuckTicks = 0;
			return;
		}
		var t = audio.currentTime;
		var d = audio.duration;
		if (isFinite(d) && d > 0 && t >= d - 0.05) {
			audio.pause();
		} else if (t === lastTime) {
			stuckTicks++;
			if (stuckTicks >= 3) {
				audio.pause();
			}
		} else {
			lastTime = t;
			stuckTicks = 0;
		}
		if (!isPlaying()) {
			lastTime = -1;
			stuckTicks = 0;
		}
	}

	function ensureWatch() {
		if (watchTimer) {
			return;
		}
		watchTimer = setInterval(function() {
			checkContext();
			checkStalled();
			renderReply();
			if (!rec && !mic && state !== 'starting' && !isPlaying()) {
				clearInterval(watchTimer);
				watchTimer = null;
			}
		}, 1000);
	}

	// ----- reply audio -----

	function onAudioEvent() {
		renderReply();
		// the indicator shows that the Simulated person speaks
		render();
	}

	function ensureAudio() {
		if (!audio) {
			audio = new Audio();
			audio.preload = 'auto';
			audio.addEventListener('play', function() {
				onAudioEvent();
				ensureWatch();
			});
			['pause', 'ended', 'playing', 'emptied', 'error', 'abort'].forEach(function(name) {
				audio.addEventListener(name, onAudioEvent);
			});
		}
		return audio;
	}

	// A tiny silent WAV. A blob URL, because the CSP allows media from blob: but not from data:
	function silentWav() {
		var samples = 800;
		var buffer = new ArrayBuffer(44 + samples * 2);
		var v = new DataView(buffer);
		var str = function(offset, s) {
			for (var i = 0; i < s.length; i++) {
				v.setUint8(offset + i, s.charCodeAt(i));
			}
		};
		str(0, 'RIFF');
		v.setUint32(4, 36 + samples * 2, true);
		str(8, 'WAVE');
		str(12, 'fmt ');
		v.setUint32(16, 16, true);
		v.setUint16(20, 1, true);
		v.setUint16(22, 1, true);
		v.setUint32(24, 8000, true);
		v.setUint32(28, 16000, true);
		v.setUint16(32, 2, true);
		v.setUint16(34, 16, true);
		str(36, 'data');
		v.setUint32(40, samples * 2, true);
		return new Blob([buffer], { type: 'audio/wav' });
	}

	// Safari plays an audio element without a click only after it played once in a click
	function unlockAudio() {
		if (unlocked || blobUrl) {
			return;
		}
		var a = ensureAudio();
		unlocked = true;
		try {
			a.src = URL.createObjectURL(silentWav());
			var p = a.play();
			if (p && typeof p.then === 'function') {
				p.then(function() {
					a.pause();
				}).catch(function() {
					unlocked = false;
				});
			}
		} catch (e) {
			unlocked = false;
		}
	}

	function installListeners() {
		if (listeners) {
			return;
		}
		listeners = true;
		var onGesture = function(e) {
			if (e.target && e.target.closest && e.target.closest('.o_comm_trainer')) {
				unlockAudio();
			}
		};
		document.addEventListener('click', onGesture, true);
		document.addEventListener('keydown', onGesture, true);
		window.addEventListener('pagehide', function() {
			stopPlayback();
			if (auto) {
				stopAuto(null);
			} else {
				abortManual();
			}
		});
		// privacy: a hidden tab never keeps the microphone of the automatic mode open
		document.addEventListener('visibilitychange', function() {
			if (document.hidden && auto) {
				var c = conf();
				stopAuto(c ? c.msgHidden : null, false);
			}
		});
	}

	function stopPlayback() {
		if (audio && !audio.paused) {
			audio.pause();
		}
	}

	// the replay of the end view pauses: only one of the two plays
	function pauseReplay() {
		var replay = window.o_commTrainerReplay;
		if (replay && replay.pause) {
			replay.pause();
		}
	}

	function playCurrent() {
		pauseReplay();
		var a = ensureAudio();
		try {
			a.currentTime = 0;
		} catch (e) {
			// not loaded yet
		}
		var p = a.play();
		if (p && typeof p.catch === 'function') {
			// autoplay blocked: the button is not pressed and plays on click
			p.catch(function() {
				if (!a.paused) {
					a.pause();
				}
				renderReply();
			});
		}
		renderReply();
		ensureWatch();
	}

	function load(key, url, play) {
		if (loadingKey === key) {
			return;
		}
		loadingKey = key;
		renderReply();
		fetch(url, { credentials: 'same-origin' })
			.then(function(response) {
				if (!response.ok) {
					throw new Error('HTTP ' + response.status);
				}
				return response.blob();
			})
			.then(function(blob) {
				if (loadingKey !== key || currentReplyKey() !== key) {
					// a newer reply has appeared meanwhile: never play this one
					if (loadingKey === key) {
						loadingKey = null;
					}
					renderReply();
					return;
				}
				loadingKey = null;
				if (blobUrl) {
					URL.revokeObjectURL(blobUrl);
				}
				blobUrl = URL.createObjectURL(blob);
				blobKey = key;
				var a = ensureAudio();
				a.src = blobUrl;
				if (play && state !== 'recording' && state !== 'pending' && state !== 'starting') {
					playCurrent();
				}
				renderReply();
			})
			.catch(function() {
				// no audio for this reply: the text stays, the note replaces the button
				if (loadingKey === key) {
					loadingKey = null;
				}
				replyFailed(key);
			});
	}

	function onPlayClick(e) {
		e.preventDefault();
		var el = e.currentTarget.closest('.o_comm_trainer_voice_reply');
		if (!el) {
			return;
		}
		var key = el.getAttribute('data-audio-key');
		ensureAudio();
		unlocked = true;
		if (blobKey === key && blobUrl) {
			if (isPlaying()) {
				audio.pause();
				renderReply();
			} else {
				playCurrent();
			}
			return;
		}
		load(key, el.getAttribute('data-audio-url'), true);
	}

	// ----- the end while the last reply is spoken -----

	function resetEndHold() {
		if (endHoldTimer) {
			clearTimeout(endHoldTimer);
			endHoldTimer = null;
		}
		endHoldStarted = 0;
		endHoldClipEnd = 0;
		endHoldSentAt = 0;
	}

	/**
	 * The state of the reply audio that the end waits for:
	 * none: no player, or its audio failed to load;
	 * loading: the audio is fetched (the synthesis runs);
	 * playing: the clip plays;
	 * done: the clip was loaded and does not play (ended, paused, stopped,
	 * refused by the browser), or it played before this page (a reload);
	 * pending: none of these yet, the autoplay starts it. Not finished.
	 */
	function heldReplyState(key) {
		if (key === null || failedKeys[key]) {
			return 'none';
		}
		if (loadingKey === key) {
			return 'loading';
		}
		if (blobKey === key) {
			return isPlaying() ? 'playing' : 'done';
		}
		return key === lastPlayedKey ? 'done' : 'pending';
	}

	function checkEndHold() {
		var c = conf();
		if (!c || c.endHold !== 'true') {
			resetEndHold();
			return;
		}
		if (endHoldTimer) {
			clearTimeout(endHoldTimer);
			endHoldTimer = null;
		}
		var now = Date.now();
		if (!endHoldStarted) {
			endHoldStarted = now;
		}
		var max = parseInt(c.endHoldMs, 10);
		var deadline = endHoldStarted + (max > 0 ? max : 60000);
		var replyState = heldReplyState(currentReplyKey());
		var playing = replyState === 'playing';
		if (playing && isFinite(audio.duration) && audio.duration > 0) {
			if (!endHoldClipEnd) {
				endHoldClipEnd = now + Math.max(0, audio.duration - audio.currentTime) * 1000 + END_HOLD_MARGIN_MS;
			}
			deadline = Math.min(deadline, endHoldClipEnd);
		}
		if ((replyState === 'pending' || replyState === 'loading' || playing) && now < deadline) {
			endHoldTimer = setTimeout(checkEndHold, Math.min(1000, deadline - now));
			return;
		}
		if (playing) {
			// the bound has passed: the end view replaces the conversation
			stopPlayback();
		}
		if (now - endHoldSentAt >= END_HOLD_RETRY_MS && typeof window.o_commTrainerEndHold === 'function') {
			endHoldSentAt = now;
			try {
				window.o_commTrainerEndHold();
			} catch (e) {
				// sent again below
			}
		}
		endHoldTimer = setTimeout(checkEndHold, END_HOLD_RETRY_MS);
	}

	/**
	 * The audio of a reply cannot be loaded (the synthesis failed, the server
	 * keeps the failure and answers 404): no second request. The note
	 * replaces the button; the status line of the speech input shows the
	 * message once, without an announcement while the microphone of the
	 * automatic mode is open.
	 */
	function replyFailed(key) {
		var first = !failedKeys[key];
		failedKeys[key] = true;
		renderReply();
		var c = conf();
		if (first && c && c.msgSynthesis && currentReplyKey() === key) {
			if (auto && mic) {
				showQuietly(c.msgSynthesis, true);
			} else {
				setMessage(c.msgSynthesis, true);
			}
		}
	}

	function renderReply() {
		checkEndHold();
		var el = document.querySelector('.o_comm_trainer_voice_reply');
		if (!el || !conf()) {
			return;
		}
		var key = el.getAttribute('data-audio-key');
		var failed = !!failedKeys[key];
		var note = el.querySelector('.o_comm_trainer_voice_failed');
		if (note) {
			note.hidden = !failed;
		}
		var btn = el.querySelector('.o_comm_trainer_voice_play');
		if (failed) {
			if (btn) {
				btn.hidden = true;
			}
			var failedAi = el.querySelector('.o_comm_trainer_voice_ai');
			if (failedAi) {
				failedAi.hidden = true;
			}
			return;
		}
		if (!btn) {
			return;
		}
		var playing = blobKey === key && isPlaying();
		btn.classList.toggle('active', playing);
		btn.setAttribute('aria-pressed', playing ? 'true' : 'false');
		// the AI animation while the audio of the reply is synthesised
		var ai = el.querySelector('.o_comm_trainer_voice_ai');
		if (ai) {
			ai.hidden = loadingKey !== key;
		}
	}

	function bindReply() {
		var el = document.querySelector('.o_comm_trainer_voice_reply');
		if (!el || !conf()) {
			if (!el) {
				// no reply to speak: an abort hides the reply, nothing plays on
				stopPlayback();
			}
			return;
		}
		var key = el.getAttribute('data-audio-key');
		if (el.getAttribute('data-audio-failed') === 'true') {
			// the server knows that the synthesis failed: no request, no autoplay
			failedKeys[key] = true;
		}
		if (blobKey && blobKey !== key) {
			// a newer reply: the older one must not go on
			stopPlayback();
		}
		var btn = el.querySelector('.o_comm_trainer_voice_play');
		if (btn && !btn.getAttribute('data-bound')) {
			btn.setAttribute('data-bound', '1');
			btn.addEventListener('click', onPlayClick);
		}
		if (key && key !== lastPlayedKey && !failedKeys[key]) {
			// autoplay once per reply, also after a re-render or a reload;
			// load() marks the reply as loading before the state is checked
			writePlayed(key);
			load(key, el.getAttribute('data-audio-url'), true);
		}
		renderReply();
	}

	function bind() {
		var c = conf();
		if (!c) {
			stopPlayback();
			resetEndHold();
			if (auto || rec || mic) {
				checkContext();
			}
			return;
		}
		if (boundUrl !== c.uploadUrl) {
			// a new controller: earlier failures may have been a disposed mapper
			boundUrl = c.uploadUrl;
			failedKeys = {};
		}
		installListeners();
		var btn = recordButton();
		if (btn && !btn.getAttribute('data-bound')) {
			btn.setAttribute('data-bound', '1');
			btn.addEventListener('click', onRecordClick);
		}
		var toggle = autoToggle();
		if (toggle && !toggle.getAttribute('data-bound')) {
			toggle.setAttribute('data-bound', '1');
			toggle.addEventListener('click', onAutoClick);
		}
		if (awaitTurnUntil && (waitingRow() || !btn || currentReplyKey() !== awaitTurnReplyKey)) {
			// the page shows the running turn or its result
			awaitTurnUntil = 0;
		}
		checkContext();
		render();
		bindReply();
		checkEndHold();
		if (mic) {
			ensureWatch();
		}
	}

	// stop: the replay of the end view pauses the reply audio (commtrainerreplay.js)
	window.o_commTrainerVoice = { bind: bind, tune: tune, levels: levels, stop: stopPlayback };
	bind();
})();
