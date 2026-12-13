(() => {
  const API_WS = 'wss://aqari-backend-b6sk.onrender.com/live';
  let socket = null, stream = null, audioContext = null, processor = null, source = null;
  let playingAt = 0, playingSources = [], connected = false;
  // PCM frames can arrive split on a byte boundary; retain one trailing byte.
  let pendingOddByte = null;
  let speechActive = false, silenceMs = 0;
  let overlay, statusEl, callBtn, micBtn, endBtn;

  function ensureUi() {
    if (overlay) return;
    overlay = document.createElement('div');
    overlay.id = 'aqariLiveOverlay';
    overlay.innerHTML = '<div class="aqari-live-panel" dir="rtl"><button class="aqari-live-close" aria-label="إغلاق">×</button><div class="aqari-live-orb">✧</div><h2>محادثة صوتية</h2><p class="aqari-live-status" aria-live="polite">جارٍ التجهيز…</p><div class="aqari-live-actions"><button class="aqari-live-mic">كتم الميكروفون</button><button class="aqari-live-end">إنهاء المكالمة</button></div><small>تقدر تحكي وتقاطع رد عقاري AI بأي لحظة.</small></div>';
    document.body.appendChild(overlay);
    statusEl = overlay.querySelector('.aqari-live-status');
    micBtn = overlay.querySelector('.aqari-live-mic');
    endBtn = overlay.querySelector('.aqari-live-end');
    overlay.querySelector('.aqari-live-close').onclick = stopCall;
    endBtn.onclick = stopCall;
    micBtn.onclick = toggleMic;
  }

  function setStatus(text) { if (statusEl) statusEl.textContent = text; }
  function setSpeaking(active) { if (overlay) overlay.classList.toggle('user-speaking', !!active); }
  function addTranscript(speaker, text) {
    if (!text) return;
    // Keep context for the next turn, but never render spoken words in the call UI or chat.
    const role = speaker === 'user' ? 'user' : 'assistant';
    if (typeof chatHistory !== 'undefined' && Array.isArray(chatHistory)) chatHistory.push({ role, text });
  }
  function send(data) { if (socket && socket.readyState === WebSocket.OPEN) socket.send(JSON.stringify(data)); }

  function resampleTo16k(input, sourceRate) {
    if (sourceRate === 16000) return input;
    const outputLength = Math.max(1, Math.round(input.length * 16000 / sourceRate));
    const output = new Float32Array(outputLength);
    const ratio = sourceRate / 16000;
    for (let i = 0; i < outputLength; i++) {
      const position = i * ratio;
      const left = Math.min(input.length - 1, Math.floor(position));
      const right = Math.min(input.length - 1, left + 1);
      const fraction = position - left;
      output[i] = input[left] * (1 - fraction) + input[right] * fraction;
    }
    return output;
  }

  async function startCall() {
    ensureUi();
    overlay.classList.add('open');
    setStatus('عم نطلب إذن الميكروفون…');
    try {
      stream = await navigator.mediaDevices.getUserMedia({ audio: { channelCount: 1, echoCancellation: true, noiseSuppression: true, autoGainControl: true } });
      audioContext = new (window.AudioContext || window.webkitAudioContext)({ sampleRate: 16000 });
      await audioContext.resume();
      source = audioContext.createMediaStreamSource(stream);
      processor = audioContext.createScriptProcessor(1024, 1, 1);
      processor.onaudioprocess = event => {
        if (!connected || !stream || !stream.getAudioTracks()[0].enabled) { setSpeaking(false); return; }
        const input = event.inputBuffer.getChannelData(0);
        let energy = 0;
        for (let i = 0; i < input.length; i++) energy += input[i] * input[i];
        const rms = Math.sqrt(energy / Math.max(1, input.length));
        const speakingNow = rms > 0.012;
        // Do not label audio as 16 kHz unless the samples really are 16 kHz.
        const audio16k = resampleTo16k(input, audioContext.sampleRate);
        const pcm = new Int16Array(audio16k.length);
        for (let i = 0; i < audio16k.length; i++) {
          const sample = Math.max(-1, Math.min(1, audio16k[i]));
          pcm[i] = sample < 0 ? sample * 32768 : sample * 32767;
        }
        let binary = '';
        const bytes = new Uint8Array(pcm.buffer);
        for (let i = 0; i < bytes.length; i++) binary += String.fromCharCode(bytes[i]);
        const audioData = btoa(binary);
        const frameMs = input.length / audioContext.sampleRate * 1000;

        // Manual VAD: mark the start before audio, include 600 ms trailing silence,
        // then close the activity. Ignore leading room noise while no speech is active.
        if (!speechActive) {
          if (!speakingNow) { setSpeaking(false); return; }
          speechActive = true;
          silenceMs = 0;
          send({ type: 'activity-start' });
          setSpeaking(true);
          send({ type: 'audio', data: audioData });
          return;
        }

        send({ type: 'audio', data: audioData });
        if (speakingNow) {
          silenceMs = 0;
          setSpeaking(true);
        } else {
          silenceMs += frameMs;
          if (silenceMs >= 600) {
            send({ type: 'audio-end' });
            speechActive = false;
            silenceMs = 0;
            setSpeaking(false);
          }
        }
      };
      source.connect(processor);
      processor.connect(audioContext.destination);
      socket = new WebSocket(API_WS);
      socket.onopen = () => {
        setStatus('عم يتصل بخوادم عقاري AI…');
        const history = (typeof chatHistory !== 'undefined' && Array.isArray(chatHistory)) ? chatHistory.slice(-12) : [];
        send({ type: 'start', history });
      };
      socket.onmessage = event => {
        let data; try { data = JSON.parse(event.data); } catch { return; }
        if (data.type === 'ready') { connected = true; setStatus('متصل — احكي، أنا عم اسمعك'); }
        else if (data.type === 'model-switching') setStatus('لحظة، عم نعيد تهيئة الاتصال الصوتي…');
        else if (data.type === 'model-switched') setStatus('رجع الاتصال — كمل حكي، أنا معك');
        else if (data.type === 'transcript') addTranscript(data.speaker, data.text);
        else if (data.type === 'diagnostic') setStatus(data.message || 'صار خلل مؤقت. جرّب تحكي مرة ثانية.')
        else if (data.type === 'model-warning') { setStatus('لحظة، عم نجهّز الاتصال الصوتي…'); }
        else if (data.type === 'fallback-start') { setStatus('عم حضّرلك الرد…'); }
        else if (data.type === 'fallback-response') {
          addTranscript('assistant', data.text);
          setStatus('عم جهّز الرد الصوتي من Gemini…');
        }
        else if (data.type === 'fallback-audio') playGeneratedAudio(data.data, data.mimeType);
        else if (data.type === 'audio') playPcm(data.data, data.mimeType);
        else if (data.type === 'interrupted') { stopPlayback(); setStatus('عم اسمعك…'); }
        else if (data.type === 'reconnect-soon') setStatus('الاتصال قرب ينتهي، أنهِ المكالمة وابدأ من جديد للحفاظ على الاستقرار.');
        else if (data.type === 'error') { setStatus('تعذر الاتصال حالياً. جرّب مرة ثانية.') }
        else if (data.type === 'closed') setStatus('انقطع الاتصال');
      };
      socket.onerror = () => setStatus('تعذر الاتصال بالخادم. جرّب مرة ثانية.');
      socket.onclose = () => {
        connected = false;
        stopPlayback();
        pendingOddByte = null;
        setSpeaking(false);
      };
    } catch (error) {
      setStatus(error && error.name === 'NotAllowedError' ? 'لازم تسمح باستخدام الميكروفون.' : 'تعذر تشغيل الصوت على هذا الجهاز.');
    }
  }

  function speakFallbackText(text) {
    if (!text) return;
    if (!('speechSynthesis' in window) || !('SpeechSynthesisUtterance' in window)) {
      setStatus('وصل الرد كتابةً، لكن القراءة الصوتية غير مدعومة على هذا الجهاز.');
      return;
    }
    try {
      window.speechSynthesis.cancel();
      const utterance = new SpeechSynthesisUtterance(String(text));
      const voices = window.speechSynthesis.getVoices();
      const arabicVoice = voices.find(voice => /^ar(-|_)/i.test(voice.lang || '')) ||
        voices.find(voice => /arabic|عربي/i.test(voice.name || ''));
      utterance.lang = arabicVoice ? arabicVoice.lang : 'ar';
      if (arabicVoice) utterance.voice = arabicVoice;
      utterance.rate = 1;
      utterance.pitch = 1;
      utterance.onstart = () => {
        if (overlay) overlay.classList.add('assistant-speaking');
        setStatus('عقاري AI عم يرد عليك…');
      };
      utterance.onend = () => {
        if (overlay) overlay.classList.remove('assistant-speaking');
        setStatus('الرد وصل — فيك تكمل حكي.');
      };
      utterance.onerror = () => {
        if (overlay) overlay.classList.remove('assistant-speaking');
        setStatus('وصل الرد كتابةً، لكن تعذّر تشغيل الصوت على هذا الجهاز.');
      };
      window.speechSynthesis.speak(utterance);
    } catch (error) {
      console.error('[Aqari Live] browser speech failed:', error);
      setStatus('وصل الرد كتابةً، لكن تعذّر تشغيل الصوت على هذا الجهاز.');
    }
  }

  function playGeneratedAudio(base64, mimeType) {
    try {
      const raw = atob(base64 || '');
      const bytes = new Uint8Array(raw.length);
      for (let i = 0; i < raw.length; i++) bytes[i] = raw.charCodeAt(i);
      const mime = String(mimeType || '').toLowerCase();
      if (mime.includes('wav') || (bytes.length > 44 && String.fromCharCode(...bytes.subarray(0, 4)) === 'RIFF')) {
        const view = new DataView(bytes.buffer, bytes.byteOffset, bytes.byteLength);
        if (String.fromCharCode(...bytes.subarray(0, 4)) !== 'RIFF' ||
            String.fromCharCode(...bytes.subarray(8, 12)) !== 'WAVE') throw new Error('Invalid WAV response');
        let offset = 12, dataOffset = -1, dataLength = 0, sampleRate = 24000, channels = 1, bits = 16, format = 1;
        while (offset + 8 <= bytes.length) {
          const id = String.fromCharCode(...bytes.subarray(offset, offset + 4));
          const size = view.getUint32(offset + 4, true);
          const body = offset + 8;
          if (id === 'fmt ' && size >= 16 && body + 16 <= bytes.length) {
            format = view.getUint16(body, true);
            channels = view.getUint16(body + 2, true);
            sampleRate = view.getUint32(body + 4, true);
            bits = view.getUint16(body + 14, true);
          } else if (id === 'data') {
            dataOffset = body;
            dataLength = Math.min(size, bytes.length - body);
            break;
          }
          offset = body + size + (size % 2);
        }
        if (format !== 1 || bits !== 16 || dataOffset < 0) throw new Error('Unsupported Gemini WAV encoding');
        const frames = Math.floor(dataLength / (2 * channels));
        const mono = new Int16Array(frames);
        const pcmView = new DataView(bytes.buffer, bytes.byteOffset + dataOffset, frames * channels * 2);
        for (let frame = 0; frame < frames; frame++) {
          let sum = 0;
          for (let channel = 0; channel < channels; channel++) sum += pcmView.getInt16((frame * channels + channel) * 2, true);
          mono[frame] = Math.round(sum / channels);
        }
        let binary = '';
        const monoBytes = new Uint8Array(mono.buffer);
        for (let i = 0; i < monoBytes.length; i++) binary += String.fromCharCode(monoBytes[i]);
        playPcm(btoa(binary), 'audio/pcm;rate=' + sampleRate);
        return;
      }
      playPcm(base64, mimeType || 'audio/pcm;rate=24000');
    } catch (error) {
      console.error('[Aqari Live] generated Gemini audio decode failed:', error);
      setStatus('وصل الرد، لكن تعذّر فك ملف الصوت.');
    }
  }

  function playPcm(base64, mimeType) {
    if (!audioContext) return;
    try {
      const raw = atob(base64);
      const incoming = new Uint8Array(raw.length);
      for (let i = 0; i < raw.length; i++) incoming[i] = raw.charCodeAt(i);

      // Join a leftover byte from the previous network chunk before decoding PCM16.
      let combined;
      if (pendingOddByte !== null) {
        combined = new Uint8Array(incoming.length + 1);
        combined[0] = pendingOddByte;
        combined.set(incoming, 1);
        pendingOddByte = null;
      } else {
        combined = incoming;
      }

      if (combined.byteLength % 2 !== 0) {
        pendingOddByte = combined[combined.byteLength - 1];
        combined = combined.subarray(0, combined.byteLength - 1);
      }
      if (combined.byteLength < 2) return;

      const pcm = new Int16Array(
        combined.buffer,
        combined.byteOffset,
        combined.byteLength / 2
      );
      const samples = new Float32Array(pcm.length);
      for (let i = 0; i < pcm.length; i++) samples[i] = pcm[i] / 32768;

      const rateMatch = String(mimeType || '').match(/rate=(\d+)/i);
      const sampleRate = rateMatch ? Number(rateMatch[1]) : 24000;
      if (!Number.isFinite(sampleRate) || sampleRate < 8000 || sampleRate > 96000) {
        throw new Error('Unsupported PCM sample rate');
      }

      const buffer = audioContext.createBuffer(1, samples.length, sampleRate);
      buffer.copyToChannel(samples, 0);
      const node = audioContext.createBufferSource();
      node.buffer = buffer;
      node.connect(audioContext.destination);

      const now = audioContext.currentTime;
      playingAt = Math.max(playingAt, now + 0.025);
      node.start(playingAt);
      playingAt += buffer.duration;
      playingSources.push(node);

      if (overlay) overlay.classList.add('assistant-speaking');
      setStatus('عقاري AI عم يرد عليك…');

      node.onended = () => {
        playingSources = playingSources.filter(sourceNode => sourceNode !== node);
        try { node.disconnect(); } catch {}
        if (!playingSources.length) {
          playingAt = audioContext ? audioContext.currentTime : 0;
          if (overlay) overlay.classList.remove('assistant-speaking');
        }
      };
    } catch (error) {
      console.error('[Aqari Live] audio playback failed:', error);
      setStatus('وصل الصوت لكن تعذر تشغيله على هذا الجهاز.');
    }
  }

  function stopPlayback() {
    if ('speechSynthesis' in window) window.speechSynthesis.cancel();
    if (overlay) overlay.classList.remove('assistant-speaking');
    const sourcesToStop = playingSources;
    playingSources = [];
    sourcesToStop.forEach(node => {
      node.onended = null;
      try { node.stop(); } catch {}
      try { node.disconnect(); } catch {}
    });
    playingAt = audioContext ? audioContext.currentTime : 0;
    // An interrupted PCM stream must not join its unfinished byte to a later turn.
    pendingOddByte = null;
  }

  function toggleMic() {
    if (!stream) return;
    const track = stream.getAudioTracks()[0]; track.enabled = !track.enabled;
    micBtn.textContent = track.enabled ? 'كتم الميكروفون' : 'تشغيل الميكروفون';
    if (!track.enabled) {
      if (speechActive) send({ type: 'audio-end' });
      speechActive = false;
      silenceMs = 0;
      setSpeaking(false);
    }
    else setStatus('الميكروفون شغال — تفضل احكي');
  }
  function stopCall() {
    connected = false;
    if (speechActive) send({ type: 'audio-end' });
    speechActive = false; silenceMs = 0;
    pendingOddByte = null;
    setSpeaking(false);
    if (processor) { processor.disconnect(); processor.onaudioprocess = null; processor = null; }
    if (source) { source.disconnect(); source = null; }
    if (stream) { stream.getTracks().forEach(track => track.stop()); stream = null; }
    stopPlayback();
    if (socket) { try { socket.close(); } catch {} socket = null; }
    if (audioContext) { audioContext.close().catch(() => {}); audioContext = null; }
    if (typeof saveChatHistory === 'function') Promise.resolve(saveChatHistory()).catch(() => {});
    if (overlay) overlay.classList.remove('open');
  }

  function installButton() {
    const head = document.querySelector('.chat-layout .chat-head');
    if (!head) return;
    callBtn = head.querySelector('#aqariLiveStartBtn') || head.querySelector('.aqari-live-start');
    if (!callBtn) {
      callBtn = document.createElement('button');
      callBtn.type = 'button';
      callBtn.id = 'aqariLiveStartBtn';
      callBtn.className = 'aqari-live-start';
      callBtn.innerHTML = '<span aria-hidden="true">☎</span> مكالمة صوتية';
      callBtn.title = 'تحدث مباشرة مع عقاري AI';
      head.appendChild(callBtn);
    }
    if (callBtn.dataset.aqariLiveBound === '1') return;
    callBtn.dataset.aqariLiveBound = '1';
    callBtn.addEventListener('click', startCall);
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', installButton, { once: true });
  else installButton();
  new MutationObserver(installButton).observe(document.documentElement, { childList: true, subtree: true });
  window.aqariLiveStart = startCall;
  window.aqariLiveStop = stopCall;
})();