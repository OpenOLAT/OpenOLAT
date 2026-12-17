/**
 * Replay and audio download of an ended conversation of the course element
 * "Communication Trainer" (prototype).
 *
 * The server offers both only when a spoken Learner turn counts. The element
 * .o_comm_trainer_replay carries the URL of the playlist of the
 * voice mapper (extended M3U, one relative URL per part) and the texts. Each
 * row of the transcript that the replay plays has data-replay-turn, a row
 * with audio also data-audio-index, the index of its part in the playlist.
 *
 * Replay: one audio element plays the parts in the order of the rows. The
 * row that is spoken has an outline, an icon and aria-current; a row without
 * audio (a typed turn) is highlighted for TYPED_MS. A click on a row starts
 * the replay at that row. A part that cannot be loaded or played is
 * skipped; one message at the end names it. The controls are in the footer
 * of the conversation panel: the start opens the panel and scrolls to its
 * top, then each played row scrolls into view.
 *
 * Playback that the browser does not allow (NotAllowedError, for example
 * Safari after the wait for the audio) is no skipped part: the replay pauses
 * at that row and the message asks for "Resume", a click that the browser
 * allows. The click on "Replay" plays a short silent sound on the audio
 * element first: then the browser allows its later parts.
 *
 * Download: the script fetches the parts of the playlist, decodes them with
 * Web Audio, mixes each to mono at 16 kHz (OfflineAudioContext), puts a
 * pause of PAUSE_SECONDS between them and writes one WAV file (16 bit PCM).
 * A part that cannot be decoded is skipped and the message says that the
 * file is incomplete. More than MAX_SECONDS of audio is refused.
 *
 * The reply audio of the voice mode (commtrainervoice.js) and the
 * replay never play at the same time: each pauses the other before it plays.
 *
 * The run template re-renders the view: the state lives in this closure,
 * bind() applies it to the new DOM after each render.
 *
 * Initial date: 2026-12-01
 * @author gnaegi, https://www.frentix.com
 */
(function() {
	"use strict";

	if (window.o_commTrainerReplay) {
		window.o_commTrainerReplay.bind();
		return;
	}

	/** A typed turn has no audio: its row is highlighted this long, ms */
	var TYPED_MS = 1500;
	/** The rate and the pause of the WAV file */
	var SAMPLE_RATE = 16000;
	var PAUSE_SECONDS = 0.4;
	/** The longest WAV file: 30 minutes, about 58 MB */
	var MAX_SECONDS = 30 * 60;
	var CURRENT_CSS = 'o_comm_trainer_replay_current';
	/** The pause icon of OpenOlat, the one of the button "Suspend" of a test */
	var PAUSE_ICON = 'o_icon_qti_suspend';
	var MARK_CSS = 'o_comm_trainer_replay_mark';

	var audio = null;
	var blobUrl = null;
	// idle, playing, paused
	var state = 'idle';
	// the rows of the run: [{turn, index}], and the position in it
	var queue = [];
	var position = -1;
	var currentTurn = null;
	// the part URLs of the playlist of the bound element
	var urls = null;
	var urlsOf = null;
	var timer = null;
	var timerRest = 0;
	var timerStarted = 0;
	var skipped = 0;
	// true when the browser refused the playback: the status asks for "Resume"
	var blocked = false;
	// the URL of the silent sound that unlocks the audio element in a click
	var unlockUrl = null;
	// a new run, a stop or another element: older callbacks do nothing
	var runId = 0;
	var building = false;
	var boundUrl = null;

	function conf() {
		return document.querySelector('.o_comm_trainer_replay');
	}

	function text(key) {
		var c = conf();
		return c ? (c.getAttribute('data-' + key) || '') : '';
	}

	function rows() {
		return document.querySelectorAll('.o_comm_trainer_messages [data-replay-turn]');
	}

	function rowOf(turn) {
		return document.querySelector('.o_comm_trainer_messages [data-replay-turn="' + turn + '"]');
	}

	function reducedMotion() {
		return !!(window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches);
	}

	function setStatus(message) {
		var el = document.querySelector('.o_comm_trainer_replay_status');
		if (el && el.textContent !== (message || '')) {
			el.textContent = message || '';
		}
	}

	function setDownloadStatus(message) {
		var el = document.querySelector('.o_comm_trainer_download_status');
		if (el) {
			el.textContent = message || '';
		}
	}

	// ----- playlist -----

	/** The part URLs of the playlist: only URLs of this server */
	function parsePlaylist(body, base) {
		var list = [];
		body.split(/\r?\n/).forEach(function(line) {
			var l = line.trim();
			if (!l || l.charAt(0) === '#') {
				return;
			}
			try {
				var u = new URL(l, base);
				if (u.origin === window.location.origin) {
					list.push(u.href);
				}
			} catch (e) {
				// not a URL
			}
		});
		return list;
	}

	function loadPlaylist() {
		var c = conf();
		var url = c ? c.getAttribute('data-playlist-url') : null;
		if (!url) {
			return Promise.reject(new Error('no playlist'));
		}
		if (urls && urlsOf === url) {
			return Promise.resolve(urls);
		}
		var base = new URL(url, window.location.href).href;
		return fetch(base, { credentials: 'same-origin' })
			.then(function(response) {
				if (!response.ok) {
					throw new Error('HTTP ' + response.status);
				}
				return response.text();
			})
			.then(function(body) {
				urls = parsePlaylist(body, base);
				urlsOf = url;
				return urls;
			});
	}

	function fetchPart(url) {
		return fetch(url, { credentials: 'same-origin' }).then(function(response) {
			if (!response.ok) {
				throw new Error('HTTP ' + response.status);
			}
			return response.blob();
		});
	}

	// ----- replay -----

	function ensureAudio() {
		if (!audio) {
			audio = new Audio();
			audio.preload = 'auto';
			audio.addEventListener('ended', function() {
				if (state === 'playing' && !isUnlockSound()) {
					next(runId);
				}
			});
			audio.addEventListener('error', function() {
				if (state === 'playing' && audio.getAttribute('src') && !isUnlockSound()) {
					skipped++;
					next(runId);
				}
			});
		}
		return audio;
	}

	function isUnlockSound() {
		return !!(audio && unlockUrl && audio.getAttribute('src') === unlockUrl);
	}

	/** A tiny silent WAV. A blob URL: the CSP allows media from blob: but not from data: */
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

	/**
	 * In the click: the audio element plays once, then the browser lets it
	 * play the parts that come after the wait for the playlist. The next part
	 * replaces the sound; its interrupted play promise is ignored.
	 */
	function unlock() {
		var a = ensureAudio();
		try {
			if (!unlockUrl) {
				unlockUrl = URL.createObjectURL(silentWav());
			}
			a.src = unlockUrl;
			var p = a.play();
			if (p && typeof p.catch === 'function') {
				p.catch(function() {
					// replaced by the first part, or not allowed: the part handles it
				});
			}
		} catch (e) {
			// no unlock: the part asks for a click if needed
		}
	}

	/**
	 * A refused or interrupted play() of a part. Refused by the browser
	 * (NotAllowedError): the replay pauses at this part and asks for a click.
	 * Interrupted by a pause or a new part (AbortError): nothing to do. Any
	 * other failure: the part is skipped.
	 */
	function onPlayFailed(id, error) {
		if (id !== runId || state !== 'playing') {
			return;
		}
		var name = error && error.name;
		if (name === 'NotAllowedError') {
			state = 'paused';
			blocked = true;
			render();
		} else if (name !== 'AbortError') {
			skipped++;
			next(id);
		}
	}

	function releaseBlob() {
		if (blobUrl) {
			URL.revokeObjectURL(blobUrl);
			blobUrl = null;
		}
	}

	function highlight(turn) {
		currentTurn = turn;
		applyHighlight(true);
	}

	/** The mark of the row that is spoken: outline, icon and aria-current, never a colour only */
	function applyHighlight(scroll) {
		document.querySelectorAll('.o_comm_trainer_messages .' + CURRENT_CSS).forEach(function(el) {
			if (el.getAttribute('data-replay-turn') !== String(currentTurn)) {
				el.classList.remove(CURRENT_CSS);
				el.removeAttribute('aria-current');
				var old = el.querySelector('.' + MARK_CSS);
				if (old) {
					old.parentNode.removeChild(old);
				}
			}
		});
		if (currentTurn === null) {
			return;
		}
		var row = rowOf(currentTurn);
		if (!row) {
			return;
		}
		if (!row.classList.contains(CURRENT_CSS)) {
			row.classList.add(CURRENT_CSS);
			row.setAttribute('aria-current', 'true');
			var from = row.querySelector('.o_im_from');
			if (from && !from.querySelector('.' + MARK_CSS)) {
				// the icon and a space before the name, removed together
				var mark = document.createElement('span');
				mark.className = MARK_CSS;
				mark.setAttribute('aria-hidden', 'true');
				var icon = document.createElement('i');
				icon.className = 'o_icon o_icon-fw o_icon_audio';
				mark.appendChild(icon);
				mark.appendChild(document.createTextNode(' '));
				from.insertBefore(mark, from.firstChild);
			}
		}
		if (scroll && row.scrollIntoView) {
			row.scrollIntoView({ block: 'nearest', behavior: reducedMotion() ? 'auto' : 'smooth' });
		}
	}

	function clearTimer() {
		if (timer) {
			clearTimeout(timer);
			timer = null;
		}
	}

	/** Opens the body of the conversation panel and scrolls to the top of the panel */
	function openTranscript() {
		var c = conf();
		var id = c ? c.getAttribute('data-transcript-id') : null;
		var body = id ? document.getElementById(id) : null;
		if (body && body.classList.contains('collapse') && !body.classList.contains('in') && window.jQuery) {
			window.jQuery(body).collapse('show');
		}
		var panel = c && c.closest ? c.closest('.o_comm_trainer_transcript') : null;
		if (panel && panel.scrollIntoView) {
			panel.scrollIntoView({ block: 'start', behavior: reducedMotion() ? 'auto' : 'smooth' });
		}
	}

	// the reply of the voice mode never plays at the same time
	function stopReply() {
		if (window.o_commTrainerVoice && window.o_commTrainerVoice.stop) {
			window.o_commTrainerVoice.stop();
		}
	}

	function start(fromTurn) {
		stop(false);
		var list = [];
		rows().forEach(function(row) {
			var index = row.getAttribute('data-audio-index');
			list.push({ turn: row.getAttribute('data-replay-turn'), index: index === null ? -1 : parseInt(index, 10) });
		});
		position = -1;
		if (fromTurn !== null && fromTurn !== undefined) {
			for (var i = 0; i < list.length; i++) {
				if (list[i].turn === String(fromTurn)) {
					position = i - 1;
					break;
				}
			}
		}
		queue = list;
		skipped = 0;
		blocked = false;
		state = 'playing';
		var id = ++runId;
		stopReply();
		unlock();
		openTranscript();
		render();
		loadPlaylist()
			.then(function() {
				if (id === runId) {
					next(id);
				}
			})
			.catch(function() {
				if (id === runId) {
					stop(false);
					setStatus(text('msg-failed'));
				}
			});
	}

	function next(id) {
		if (id !== runId || state !== 'playing') {
			return;
		}
		clearTimer();
		position++;
		if (position >= queue.length) {
			finish();
			return;
		}
		var item = queue[position];
		highlight(item.turn);
		render();
		var url = item.index >= 0 && urls ? urls[item.index] : null;
		if (!url) {
			// a typed turn: highlighted for a moment, then on
			typedPause(id, TYPED_MS);
			return;
		}
		fetchPart(url)
			.then(function(blob) {
				if (id !== runId) {
					return;
				}
				releaseBlob();
				blobUrl = URL.createObjectURL(blob);
				var a = ensureAudio();
				a.src = blobUrl;
				if (state === 'playing') {
					var p = a.play();
					if (p && typeof p.catch === 'function') {
						p.catch(function(error) {
							onPlayFailed(id, error);
						});
					}
				}
			})
			.catch(function() {
				if (id === runId) {
					skipped++;
					next(id);
				}
			});
	}

	function typedPause(id, ms) {
		timerRest = ms;
		timerStarted = Date.now();
		timer = setTimeout(function() {
			timer = null;
			next(id);
		}, ms);
	}

	function finish() {
		var failed = skipped;
		stop(false);
		setStatus(failed > 0 ? text('msg-skipped') : '');
	}

	function pause() {
		if (state !== 'playing') {
			return;
		}
		state = 'paused';
		if (timer) {
			clearTimer();
			timerRest = Math.max(0, timerRest - (Date.now() - timerStarted));
		} else if (audio && !audio.paused) {
			audio.pause();
		}
		render();
	}

	function resume() {
		if (state !== 'paused') {
			return;
		}
		stopReply();
		blocked = false;
		state = 'playing';
		var item = queue[position];
		if (item && (item.index < 0 || !urls || !urls[item.index])) {
			typedPause(runId, timerRest);
		} else if (audio && audio.getAttribute('src') && !isUnlockSound()) {
			var id = runId;
			var p = audio.play();
			if (p && typeof p.catch === 'function') {
				p.catch(function(error) {
					onPlayFailed(id, error);
				});
			}
		} else {
			next(runId);
		}
		render();
	}

	function stop(keepStatus) {
		runId++;
		clearTimer();
		if (audio) {
			audio.pause();
			audio.removeAttribute('src');
		}
		releaseBlob();
		state = 'idle';
		blocked = false;
		queue = [];
		position = -1;
		currentTurn = null;
		applyHighlight(false);
		if (!keepStatus) {
			setStatus('');
		}
		render();
	}

	function render() {
		var c = conf();
		if (!c) {
			return;
		}
		var play = c.querySelector('.o_comm_trainer_replay_play');
		if (play) {
			var label = play.querySelector('span');
			var icon = play.querySelector('i');
			var playing = state === 'playing';
			var labelText = playing ? text('label-pause') : (state === 'paused' ? text('label-resume') : text('label-play'));
			if (label && label.textContent !== labelText) {
				label.textContent = labelText;
			}
			if (icon) {
				icon.className = 'o_icon o_icon-fw ' + (playing ? PAUSE_ICON : 'o_icon_play');
			}
			play.setAttribute('aria-pressed', playing ? 'true' : 'false');
			play.classList.toggle('active', playing);
		}
		var stopBtn = c.querySelector('.o_comm_trainer_replay_stop');
		if (stopBtn) {
			stopBtn.disabled = state === 'idle';
		}
		if (state === 'playing') {
			setStatus(text('msg-playing'));
		} else if (state === 'paused') {
			setStatus(text(blocked ? 'msg-blocked' : 'msg-paused'));
		}
	}

	function onPlayClick(e) {
		e.preventDefault();
		if (state === 'playing') {
			pause();
		} else if (state === 'paused') {
			resume();
		} else {
			start(null);
		}
	}

	function onStopClick(e) {
		e.preventDefault();
		stop(false);
	}

	function onRowActivate(e) {
		if (e.type === 'keydown' && e.key !== 'Enter') {
			return;
		}
		if (e.target && e.target.closest && e.target.closest('a, button, input, textarea, select')) {
			return;
		}
		var row = e.currentTarget;
		e.preventDefault();
		start(row.getAttribute('data-replay-turn'));
	}

	// ----- download of one WAV file -----

	function decode(context, buffer) {
		return new Promise(function(resolve, reject) {
			try {
				var p = context.decodeAudioData(buffer, resolve, reject);
				if (p && typeof p.then === 'function') {
					p.then(resolve, reject);
				}
			} catch (e) {
				reject(e);
			}
		});
	}

	/** One decoded part as mono at SAMPLE_RATE */
	function toMono(Offline, decoded) {
		var length = Math.max(1, Math.ceil(decoded.duration * SAMPLE_RATE));
		var context = new Offline(1, length, SAMPLE_RATE);
		var source = context.createBufferSource();
		source.buffer = decoded;
		source.connect(context.destination);
		source.start(0);
		return new Promise(function(resolve, reject) {
			var p = context.startRendering();
			if (p && typeof p.then === 'function') {
				p.then(resolve, reject);
			} else {
				context.oncomplete = function(ev) {
					resolve(ev.renderedBuffer);
				};
			}
		}).then(function(rendered) {
			return rendered.getChannelData(0).slice(0);
		});
	}

	function wav(parts) {
		var pause = Math.round(PAUSE_SECONDS * SAMPLE_RATE);
		var samples = 0;
		parts.forEach(function(p, i) {
			samples += p.length + (i > 0 ? pause : 0);
		});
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
		v.setUint32(24, SAMPLE_RATE, true);
		v.setUint32(28, SAMPLE_RATE * 2, true);
		v.setUint16(32, 2, true);
		v.setUint16(34, 16, true);
		str(36, 'data');
		v.setUint32(40, samples * 2, true);
		var offset = 44;
		parts.forEach(function(p, i) {
			if (i > 0) {
				// the pause: zero samples, the buffer is zero already
				offset += pause * 2;
			}
			for (var j = 0; j < p.length; j++) {
				var s = Math.max(-1, Math.min(1, p[j]));
				v.setInt16(offset, s < 0 ? s * 0x8000 : s * 0x7FFF, true);
				offset += 2;
			}
		});
		return new Blob([buffer], { type: 'audio/wav' });
	}

	function save(blob, fileName) {
		var url = URL.createObjectURL(blob);
		var a = document.createElement('a');
		a.href = url;
		a.download = fileName || 'conversation.wav';
		a.style.display = 'none';
		document.body.appendChild(a);
		a.click();
		setTimeout(function() {
			document.body.removeChild(a);
			URL.revokeObjectURL(url);
		}, 1000);
	}

	function busy(on) {
		try {
			if (on && typeof window.showAjaxSpinner === 'function') {
				window.showAjaxSpinner();
			} else if (!on && typeof window.removeAjaxBusy === 'function') {
				window.removeAjaxBusy();
			}
		} catch (e) {
			// no busy box on this page
		}
	}

	function onDownloadClick(e) {
		e.preventDefault();
		var c = conf();
		if (building || !c) {
			return;
		}
		var Offline = window.OfflineAudioContext || window.webkitOfflineAudioContext;
		if (!Offline || !window.fetch) {
			setDownloadStatus(text('msg-unsupported'));
			return;
		}
		var fileName = c.getAttribute('data-file-name');
		building = true;
		setDownloadStatus('');
		busy(true);
		var decoder = new Offline(1, 1, SAMPLE_RATE);
		var parts = [];
		var failed = 0;
		var seconds = 0;
		var tooLong = false;
		loadPlaylist()
			.then(function(list) {
				// one part after the other: only one decoded part in memory besides the result
				return list.reduce(function(chain, url) {
					return chain.then(function() {
						if (tooLong) {
							return null;
						}
						return fetch(url, { credentials: 'same-origin' })
							.then(function(response) {
								if (!response.ok) {
									throw new Error('HTTP ' + response.status);
								}
								return response.arrayBuffer();
							})
							.then(function(data) {
								return decode(decoder, data);
							})
							.then(function(decoded) {
								seconds += decoded.duration + PAUSE_SECONDS;
								if (seconds > MAX_SECONDS) {
									tooLong = true;
									return null;
								}
								return toMono(Offline, decoded).then(function(mono) {
									parts.push(mono);
								});
							})
							.catch(function() {
								failed++;
							});
					});
				}, Promise.resolve());
			})
			.then(function() {
				if (tooLong) {
					setDownloadStatus(text('msg-too-long'));
				} else if (parts.length === 0) {
					setDownloadStatus(text('msg-failed'));
				} else {
					save(wav(parts), fileName);
					setDownloadStatus(failed > 0 ? text('msg-incomplete') : '');
				}
			})
			.catch(function() {
				setDownloadStatus(text('msg-failed'));
			})
			.then(function() {
				building = false;
				busy(false);
			});
	}

	// ----- binding -----

	function bind() {
		var c = conf();
		if (!c) {
			// the end view is gone: a new conversation or another element
			if (state !== 'idle') {
				stop(false);
			}
			urls = null;
			urlsOf = null;
			boundUrl = null;
			return;
		}
		var url = c.getAttribute('data-playlist-url');
		if (boundUrl !== url) {
			// another conversation or a new controller
			if (state !== 'idle') {
				stop(false);
			}
			urls = null;
			urlsOf = null;
			boundUrl = url;
		}
		var play = c.querySelector('.o_comm_trainer_replay_play');
		if (play && !play.getAttribute('data-bound')) {
			play.setAttribute('data-bound', '1');
			play.addEventListener('click', onPlayClick);
		}
		var stopBtn = c.querySelector('.o_comm_trainer_replay_stop');
		if (stopBtn && !stopBtn.getAttribute('data-bound')) {
			stopBtn.setAttribute('data-bound', '1');
			stopBtn.addEventListener('click', onStopClick);
		}
		rows().forEach(function(row) {
			if (!row.getAttribute('data-bound')) {
				row.setAttribute('data-bound', '1');
				row.setAttribute('tabindex', '0');
				row.addEventListener('click', onRowActivate);
				row.addEventListener('keydown', onRowActivate);
			}
		});
		var download = document.querySelector('.o_comm_trainer_audio_download');
		if (download && !download.getAttribute('data-bound')) {
			download.setAttribute('data-bound', '1');
			download.setAttribute('href', '#');
			download.addEventListener('click', onDownloadClick);
		}
		applyHighlight(false);
		render();
	}

	window.addEventListener('pagehide', function() {
		stop(false);
	});

	// pause: the reply audio of the voice mode pauses the replay before it plays
	window.o_commTrainerReplay = { bind: bind, pause: pause, stop: function() { stop(false); } };
	bind();
})();
