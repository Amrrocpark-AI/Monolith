
/* MONOLITH AUDIO ENGINE
 * Independent audio capture, storage and playback.
 * Maximum duration: exactly 60 seconds.
 * Playback: sequential, fixed 1x, no seeking.
 */
(function (root) {
  'use strict';

  const MAX_SECONDS = 60;
  const DB_NAME = 'MONOLITH_VOICE_STORE';
  const STORE = 'recordings';
  const BUFFER_SIZE = 4096;

  class AudioEngineError extends Error {
    constructor(code, message, cause) {
      super(message);
      this.name = 'AudioEngineError';
      this.code = code;
      if (cause) this.cause = cause;
    }
  }

  function emit(type, detail = {}) {
    engine.dispatchEvent(
      new CustomEvent(type, { detail })
    );
  }

  function createId() {
    return crypto.randomUUID
      ? crypto.randomUUID()
      : 'audio-' + Date.now() + '-' +
        Math.random().toString(16).slice(2);
  }

  function openDB() {
    return new Promise((resolve, reject) => {
      const request = indexedDB.open(DB_NAME, 1);

      request.onupgradeneeded = () => {
        if (!request.result.objectStoreNames.contains(STORE)) {
          request.result.createObjectStore(STORE, {
            keyPath: 'id'
          });
        }
      };

      request.onsuccess = () => resolve(request.result);
      request.onerror = () => reject(request.error);
    });
  }

    async function databaseOperation(mode, operation) {
    const db = await openDB();

    try {
      return await new Promise((resolve, reject) => {
        const tx = db.transaction(STORE, mode);
        const store = tx.objectStore(STORE);

        let request;
        let requestResult;
        let settled = false;

        const fail = error => {
          if (settled) return;
          settled = true;
          reject(error || new Error('IndexedDB transaction failed.'));
        };

        tx.oncomplete = () => {
          if (settled) return;
          settled = true;
          resolve(request ? requestResult : undefined);
        };

        tx.onerror = () => fail(tx.error);
        tx.onabort = () => fail(tx.error);

        try {
          request = operation(store);

          if (request) {
            request.onsuccess = () => {
              requestResult = request.result;
            };

            request.onerror = () => {
              fail(request.error);
            };
          }
        } catch (error) {
          try { tx.abort(); } catch (_) {}
          fail(error);
        }
      });
    } finally {
      db.close();
    }
    }
  function encodeWav(samples, sampleRate) {
    const dataSize = samples.length * 2;
    const buffer = new ArrayBuffer(44 + dataSize);
    const view = new DataView(buffer);
    let offset = 0;

    const text = value => {
      for (let i = 0; i < value.length; i++) {
        view.setUint8(offset++, value.charCodeAt(i));
      }
    };

    const u16 = value => {
      view.setUint16(offset, value, true);
      offset += 2;
    };

    const u32 = value => {
      view.setUint32(offset, value, true);
      offset += 4;
    };

    text('RIFF');
    u32(36 + dataSize);
    text('WAVE');
    text('fmt ');
    u32(16);
    u16(1);
    u16(1);
    u32(sampleRate);
    u32(sampleRate * 2);
    u16(2);
    u16(16);
    text('data');
    u32(dataSize);

    for (const value of samples) {
      const sample = Math.max(-1, Math.min(1, value));
      view.setInt16(
        offset,
        sample < 0 ? sample * 32768 : sample * 32767,
        true
      );
      offset += 2;
    }

    return new Blob([buffer], { type: 'audio/wav' });
  }

  class Engine extends EventTarget {
    constructor() {
      super();
      this.session = null;
      this.starting = false;
      this.cancelStarting = false;
      this.player = null;
      this.playbackUrl = null;
      this.lastPlaybackTime = 0;
    }

    get maxDurationSeconds() {
      return MAX_SECONDS;
    }

    get state() {
      if (this.session) return this.session.state;
      if (this.player && !this.player.paused) return 'playing';
      return 'idle';
    }

    async startRecording() {
      if (this.session || this.starting) {
        throw new AudioEngineError(
          'BUSY', 'A recording is already active.'
        );
      }

      if (!navigator.mediaDevices?.getUserMedia) {
        throw new AudioEngineError(
          'MIC_UNAVAILABLE', 'Microphone is unavailable.'
        );
      }

      this.starting = true;
      this.cancelStarting = false;
      let stream;
      let context;

      try {
       stream = await navigator.mediaDevices.getUserMedia({
          audio: {
            channelCount: 1,
            echoCancellation: true,
            noiseSuppression: true,
            autoGainControl: true
          }
        });

        if (this.cancelStarting) {
          stream.getTracks().forEach(track => track.stop());
          this.cancelStarting = false;
          this.starting = false;
          emit('recordingcancelled', {});
          return null;
        }

        const AudioContextClass =
          window.AudioContext || window.webkitAudioContext;

        if (!AudioContextClass) {
          throw new Error('Web Audio is unavailable.');
        }

                context = new AudioContext();

        if (context.state === 'suspended') {
          await context.resume();
        }

        if (this.cancelStarting) {
          stream.getTracks().forEach(track => track.stop());
          if (context.state !== 'closed') {
            await context.close();
          }
          this.cancelStarting = false;
          this.starting = false;
          emit('recordingcancelled', {});
          return null;
        }

        const source = context.createMediaStreamSource(stream);
        const processor = context.createScriptProcessor(
          BUFFER_SIZE, 1, 1
        );
        const mute = context.createGain();
        mute.gain.value = 0;

        const sampleRate = context.sampleRate;
        const maxSamples = sampleRate * MAX_SECONDS;
        const chunks = [];

        const session = {
          id: createId(),
          state: 'recording',
          stream,
          context,
          source,
          processor,
          mute,
          sampleRate,
          maxSamples,
          captured: 0,
          chunks,
          finishing: false,
          finish: null
        };

        this.session = session;

        session.finish = async cancelled => {
          if (session.finishing) return null;

          session.finishing = true;
          session.state = cancelled ? 'cancelled' : 'finalizing';

          processor.onaudioprocess = null;

          try { source.disconnect(); } catch (_) {}
          try { processor.disconnect(); } catch (_) {}
          try { mute.disconnect(); } catch (_) {}

          try {
            stream.getTracks().forEach(track => {
              try { track.stop(); } catch (_) {}
            });
          } catch (_) {}

          if (context.state !== 'closed') {
            try { await context.close(); } catch (_) {}
          }

          try {
            if (cancelled || session.captured === 0) {
              emit('recordingcancelled', { id: session.id });
              return null;
            }

            const count = Math.min(
              session.captured, session.maxSamples
            );

            const samples = new Float32Array(count);
            let offset = 0;

            for (const chunk of chunks) {
              const remaining = count - offset;
              if (remaining <= 0) break;

              const length = Math.min(
                chunk.length, remaining
              );

              samples.set(chunk.subarray(0, length), offset);
              offset += length;
            }

            if (offset !== count) {
              throw new AudioEngineError(
                'INVALID_SAMPLE_DATA',
                'Audio sample data is incomplete.'
              );
            }

            const blob = encodeWav(samples, sampleRate);
            const duration = count / sampleRate;

            if (duration <= 0 || duration > MAX_SECONDS) {
              throw new AudioEngineError(
                'INVALID_DURATION',
                'Audio duration validation failed.'
              );
            }

            const record = {
              id: session.id,
              blob,
              mimeType: 'audio/wav',
              duration,
              sampleRate,
              sampleCount: count,
              createdAt: Date.now()
            };

            await databaseOperation('readwrite', store =>
              store.put(record)
            );

            emit('recordingcomplete', { record });
            return record;

          } finally {
            if (this.session === session) {
              this.session = null;
            }
          }
        };

                const finishAutomatically = () => {
          session.finish(false).catch(error => {
            emit('recordingerror', {
              id: session.id,
              code: error.code || 'RECORDING_FINALIZATION_FAILED',
              message: error.message || 'Recording could not be saved.'
            });
          });
        };

        processor.onaudioprocess = event => {
          if (this.session !== session || session.finishing) {
            return;
          }

          const input = event.inputBuffer.getChannelData(0);
          const remaining = maxSamples - session.captured;

          if (remaining <= 0) {
            finishAutomatically();
            return;
          }

          const count = Math.min(input.length, remaining);

          chunks.push(new Float32Array(
            input.subarray(0, count)
          ));

          session.captured += count;

          const elapsed = session.captured / sampleRate;

          emit('recordingprogress', {
            id: session.id,
            elapsedSeconds: elapsed,
            remainingSeconds: Math.max(0, MAX_SECONDS - elapsed)
          });

          if (session.captured >= maxSamples) {
            finishAutomatically();
          }
        };

        source.connect(processor);
        processor.connect(mute);
        mute.connect(context.destination);

        emit('recordingstart', {
          id: session.id,
          maxDurationSeconds: MAX_SECONDS
        });

       this.starting = false;
        return { id: session.id };
            } catch (error) {
        const failedSession = this.session;

        if (failedSession) {
          failedSession.processor.onaudioprocess = null;

          try { failedSession.source.disconnect(); } catch (_) {}
          try { failedSession.processor.disconnect(); } catch (_) {}
          try { failedSession.mute.disconnect(); } catch (_) {}
        }

        if (stream) {
          try {
            stream.getTracks().forEach(track => {
              try { track.stop(); } catch (_) {}
            });
          } catch (_) {}
        }

        if (context && context.state !== 'closed') {
          try { await context.close(); } catch (_) {}
        }

        if (this.session === failedSession) {
          this.session = null;
        }

                this.starting = false;

        if (this.cancelStarting) {
          this.cancelStarting = false;
          emit('recordingcancelled', {});
          return null;
        }

        throw new AudioEngineError(
          'START_FAILED', 'Could not start recording.', error
        );
      }
    }

    stopRecording() {
      return this.session
        ? this.session.finish(false)
        : Promise.resolve(null);
    }

        cancelRecording() {
      if (this.session) {
        return this.session.finish(true);
      }

      if (this.starting) {
        this.cancelStarting = true;
      }

      return Promise.resolve(null);
        }

    listRecordings() {
      return databaseOperation('readonly', store =>
        store.getAll()
      );
    }

    getRecording(id) {
      return databaseOperation('readonly', store =>
        store.get(id)
      );
    }

    deleteRecording(id) {
      return databaseOperation('readwrite', store =>
        store.delete(id)
      );
    }

    async playRecording(id) {
      const record = await this.getRecording(id);

      if (!record || !(record.blob instanceof Blob)) {
        throw new AudioEngineError(
          'NOT_FOUND', 'Recording not found.'
        );
      }

      this.stopPlayback();

      this.playbackUrl = URL.createObjectURL(record.blob);
      const player = new Audio(this.playbackUrl);

      this.player = player;
      this.lastPlaybackTime = 0;

      player.playbackRate = 1;
      player.defaultPlaybackRate = 1;

      player.addEventListener('ratechange', () => {
        if (player.playbackRate !== 1) {
          player.playbackRate = 1;
        }
      });

      player.addEventListener('seeking', () => {
        player.currentTime = this.lastPlaybackTime;
      });

      player.addEventListener('timeupdate', () => {
        this.lastPlaybackTime = player.currentTime;
        emit('playbackprogress', {
          id,
          currentTime: player.currentTime,
          duration: player.duration
        });
      });

      player.addEventListener('ended', () => {
        emit('playbackended', { id });
        this.stopPlayback();
      }, { once: true });

      try {
        await player.play();
        emit('playbackstart', { id, duration: record.duration });
      } catch (error) {
        this.stopPlayback();
        throw new AudioEngineError(
          'PLAYBACK_FAILED', 'Could not play recording.', error
        );
      }
    }

    pausePlayback() {
      if (this.player) this.player.pause();
    }

    resumePlayback() {
      if (!this.player) return Promise.resolve();
      this.player.playbackRate = 1;
      return this.player.play();
    }

    stopPlayback() {
      if (this.player) {
        this.player.pause();
        this.player.removeAttribute('src');
        this.player.load();
        this.player = null;
      }

      if (this.playbackUrl) {
        URL.revokeObjectURL(this.playbackUrl);
        this.playbackUrl = null;
      }

      this.lastPlaybackTime = 0;
    }

    destroy() {
     if (this.session || this.starting) this.cancelRecording();
      this.stopPlayback();
    }
  }

  const engine = new Engine();

  Object.defineProperty(window, 'MonolithAudioEngine', {
    value: engine,
    writable: false,
    configurable: false
  });

})(window);
