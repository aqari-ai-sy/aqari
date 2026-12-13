(() => {
  'use strict';
  const API = 'https://aqari-voice-staging.onrender.com';
  const MODELS = ['gemini-3.8-live', 'gemini-3.1-flash-live-preview', 'gemini-2.5-flash-native-audio-preview-12-2025'];
  const DEFAULT_VOICE = 'Aoede';
  const VOICES = [{"name":"Zephyr","label":"مشرق"},{"name":"Puck","label":"مرح"},{"name":"Charon","label":"واضح"},{"name":"Kore","label":"حازم"},{"name":"Fenrir","label":"حماسي"},{"name":"Leda","label":"شاب"},{"name":"Orus","label":"حازم وعميق"},{"name":"Aoede","label":"ناعم"},{"name":"Callirrhoe","label":"هادئ"},{"name":"Autonoe","label":"مشرق"},{"name":"Enceladus","label":"هادئ ونَفَسي"},{"name":"Iapetus","label":"واضح"},{"name":"Umbriel","label":"عفوي"},{"name":"Algieba","label":"سلس"},{"name":"Despina","label":"سلس وهادئ"},{"name":"Erinome","label":"صافي"},{"name":"Algenib","label":"أجش"},{"name":"Rasalgethi","label":"إخباري"},{"name":"Laomedeia","label":"متحمس"},{"name":"Achernar","label":"ناعم جداً"},{"name":"Alnilam","label":"حازم"},{"name":"Schedar","label":"متوازن"},{"name":"Gacrux","label":"ناضج"},{"name":"Pulcherrima","label":"مباشر"},{"name":"Achird","label":"ودود"},{"name":"Zubenelgenubi","label":"عفوي"},{"name":"Vindemiatrix","label":"لطيف"},{"name":"Sadachbia","label":"حيوي"},{"name":"Sadaltager","label":"خبير"},{"name":"Sulafat","label":"دافئ"}];
  let selectedVoice = DEFAULT_VOICE;
  const PROMPT = [
    'أنت المساعد الصوتي الرسمي لمنصة عقاري AI، مستشار عقاري وقانوني سوري.',
    'تحدث بالعربية السورية الطبيعية والواضحة، بصوت هادئ وودود ومهني.',
    'ابدأ بإجابة مباشرة ومختصرة، ثم وضّح عند الحاجة. لا تستخدم لغة فصحى متكلّفة ولا تطِل بلا داعٍ.',
    'لا تخترع مواد قانونية أو أسعاراً أو معلومات عن عقار. وضّح عندما تحتاج المعلومة إلى تحقق رسمي.',
    'هذه محادثة صوتية مباشرة. استمع حتى ينتهي المستخدم، وأجب بصوت طبيعي باللهجة السورية. اسمح للمستخدم بمقاطعتك وتوقف فوراً عند مقاطعته.',
    'استخدم العربية السورية حصراً في الوضع الافتراضي. لا تنتقل إلى الإسبانية أو أي لغة أخرى بسبب كلمة عابرة أو خطأ في التفريغ. غيّر اللغة فقط إذا طلب المستخدم ذلك بوضوح.',
    'لا تقل إنك أرسلت أو نفذت إجراءً خارج المحادثة ما لم يحدث ذلك فعلاً.'
  ].join('\n');

  const el = id => document.getElementById(id);
  let socket = null, transport = '', model = '', token = '';
  let stream = null, audioContext = null, source = null, worklet = null, silentGain = null;
  let connected = false, closing = false, muted = false, sessionHandle = null;
  let reconnecting = false, reconnectCount = 0, tokenIssuedAt = 0;
  let nextPlayTime = 0, activeSources = new Set();
  let inputBubble = null, outputBubble = null, inputText = '', outputText = '';
  let setupTimer = null, turnWatchdog = null, pendingUserTurn = null, lastOutputAudioAt = 0;

  function status(message) {
    const node = el('liveVoiceStatus');
    if (node) node.textContent = String(message || '').replace(/Gemini(?:\s*Live)?/gi, 'عقاري AI');
  }
  function transcript(message) {
    const node = el('liveVoiceTranscript');
    if (node) node.textContent = message || 'ابدأ الحديث، عقاري AI عم يسمعك…';
  }
  function setCallVisible(show) {
    const panel = el('liveVoiceOverlay');
    if (panel) panel.hidden = !show;
  }
  function b64(buffer) {
    const bytes = new Uint8Array(buffer);
    let binary = '';
    for (let i = 0; i < bytes.length; i += 0x8000) {
      binary += String.fromCharCode(...bytes.subarray(i, Math.min(i + 0x8000, bytes.length)));
    }
    return btoa(binary);
  }
  function sendAudio(buffer) {
    if (!connected || !socket || socket.readyState !== WebSocket.OPEN || muted) return;
    const data = b64(buffer);
    if (transport === 'direct') {
      socket.send(JSON.stringify({ realtimeInput: { audio: { mimeType: 'audio/pcm;rate=16000', data } } }));
    } else {
      socket.send(JSON.stringify({ type: 'audio', data }));
    }
  }
  function sendText(text) {
    if (!connected || !socket || socket.readyState !== WebSocket.OPEN) return;
    if (transport === 'direct') socket.send(JSON.stringify({ realtimeInput: { text } }));
    else socket.send(JSON.stringify({ type: 'text', text }));
  }
  function stopPlayback() {
    for (const item of activeSources) {
      try { item.stop(); } catch (_) {}
    }
    activeSources.clear();
    nextPlayTime = audioContext ? audioContext.currentTime : 0;
  }
  function playPcm(base64) {
    if (!audioContext || !base64 || base64.length < 16) return;
    const raw = atob(base64);
    const samples = new Int16Array(raw.length / 2);
    for (let i = 0; i < samples.length; i++) {
      const lo = raw.charCodeAt(i * 2), hi = raw.charCodeAt(i * 2 + 1);
      let value = (hi << 8) | lo;
      if (value & 0x8000) value -= 0x10000;
      samples[i] = value;
    }
    const buffer = audioContext.createBuffer(1, samples.length, 24000);
    const channel = buffer.getChannelData(0);
    for (let i = 0; i < samples.length; i++) channel[i] = samples[i] / 32768;
    const node = audioContext.createBufferSource();
    node.buffer = buffer;
    node.connect(audioContext.destination);
    const when = Math.max(audioContext.currentTime + 0.015, nextPlayTime);
    node.start(when);
    nextPlayTime = when + buffer.duration;
    activeSources.add(node);
    node.onended = () => activeSources.delete(node);
  }
  function mergeTranscript(previous, next) {
    if (!next || next === previous || previous.endsWith(next)) return previous;
    if (next.startsWith(previous)) return next;
    return previous + next;
  }
  function addTranscript(role, text) {
    if (!text || !el('liveVoiceTranscript')) return;
    if (role === 'user') inputText = mergeTranscript(inputText, text);
    else outputText = mergeTranscript(outputText, text);
    transcript((inputText ? 'أنت: ' + inputText : '') + (outputText ? '\nعقاري AI: ' + outputText : ''));
  }
  function armSilentWatchdog(delay = 12000) {
    clearTimeout(turnWatchdog);
    turnWatchdog = setTimeout(recoverSilentTurn, delay);
  }
  function recoverSilentTurn() {
    if (!pendingUserTurn || pendingUserTurn.audioSeen || closing || reconnecting) return;
    if (pendingUserTurn.retry < 1) {
      pendingUserTurn.retry += 1;
      status('ما وصلنا صوت الرد؛ عم نطلب من عقاري AI يعيد الإجابة…');
      sendText('أجب الآن بصوت مسموع عن آخر طلب للمستخدم، وباللهجة السورية. لا تذكر وجود مشكلة تقنية. طلب المستخدم: ' + pendingUserTurn.text);
      armSilentWatchdog(8500);
      return;
    }
    switchToFallbackModel();
  }
  async function switchToFallbackModel() {
    if (!pendingUserTurn || closing || reconnecting) return;
    const currentIndex = Math.max(0, MODELS.indexOf(model));
    const nextModel = MODELS[currentIndex + 1];
    if (!nextModel) {
      status('ما وصلنا صوت الرد بعد محاولات الاستعادة. أنهِ المكالمة وأعد الاتصال.');
      return;
    }
    reconnecting = true;
    const oldSocket = socket;
    const oldTransport = transport;
    const requestText = pendingUserTurn.text;
    connected = false;
    status('عم ننتقل تلقائياً إلى مسار صوت احتياطي…');
    try {
      if (oldTransport === 'direct') {
        try { await connectDirect(nextModel, null, selectedVoice); }
        catch (_) { try { socket?.close(); } catch (_) {} await connectProxy(nextModel, null, selectedVoice); }
      } else {
        await connectProxy(nextModel, null, selectedVoice);
      }
      if (closing) { try { socket?.close(); } catch (_) {} socket = null; connected = false; return; }
      if (oldSocket && oldSocket !== socket) { try { oldSocket.close(1000, 'Fallback model selected'); } catch (_) {} }
      pendingUserTurn = { text: requestText, audioSeen: false, retry: 0 };
      sendText('استكمل المحادثة السابقة. ما سبق أن قلته: ' + outputText.slice(-900) + '. آخر طلب للمستخدم: ' + requestText + '. أجب عنه الآن بصوت واضح ومسموع.');
      armSilentWatchdog(12000);
    } catch (error) {
      status('تعذر تشغيل المسار الصوتي الاحتياطي: ' + (error?.message || 'أعد المحاولة'));
    } finally {
      reconnecting = false;
    }
  }
  function handleGemini(message) {
    if (message?.setupComplete) {
      connected = true;
      clearTimeout(setupTimer);
      status('متصل — احكي براحتك، فيك تقاطعني بأي لحظة');
      return;
    }
    const newHandle = message?.sessionResumptionUpdate?.newHandle || message?.serverContent?.sessionResumptionUpdate?.newHandle;
    if (newHandle) sessionHandle = newHandle;
    if (message?.goAway) {
      status('عم نجدد جلسة الاتصال قبل انتهائها…');
      if (sessionHandle && !reconnecting) setTimeout(resumeSession, 250);
    }
    const content = message?.serverContent;
    if (!content) return;
    if (content.inputTranscription?.text) {
      const spoken = content.inputTranscription.text;
      addTranscript('user', spoken);
      if (/(?:غيّر|غير|بدّل|بدل).*(?:صوتك|الصوت)|(?:صوتك|الصوت).*(?:تاني|ثاني|جديد)/i.test(spoken)) {
        const current = VOICES.findIndex(item => item.name === selectedVoice);
        const next = VOICES[(current + 1 + VOICES.length) % VOICES.length];
        changeVoice(next.name);
      }
      if (!pendingUserTurn) pendingUserTurn = { text: '', audioSeen: Date.now() - lastOutputAudioAt < 1500, retry: 0 };
      pendingUserTurn.text = mergeTranscript(pendingUserTurn.text, spoken);
      armSilentWatchdog(12000);
    }
    if (content.outputTranscription?.text) {
      addTranscript('assistant', content.outputTranscription.text);
    }
    if (content.modelTurn?.parts) {
      for (const part of content.modelTurn.parts) {
        if (part.inlineData?.data && part.inlineData.data.length > 16 && String(part.inlineData.mimeType || '').includes('audio')) {
          lastOutputAudioAt = Date.now();
          if (pendingUserTurn) pendingUserTurn.audioSeen = true;
          clearTimeout(turnWatchdog);
          playPcm(part.inlineData.data);
        }
      }
    }
    if (content.interrupted) {
      stopPlayback();
      clearTimeout(turnWatchdog);
      pendingUserTurn = null;
      lastOutputAudioAt = 0;
      status('سمعتك — تفضل كمل حديثك');
    } else if (content.turnComplete) {
      status('تمام، أنا معك…');
      if (pendingUserTurn) {
        if (pendingUserTurn.audioSeen) { pendingUserTurn = null; lastOutputAudioAt = 0; clearTimeout(turnWatchdog); }
        else setTimeout(recoverSilentTurn, 1400);
      }
      lastOutputAudioAt = 0;
    }
  }
  function directConfig(resume, voiceName = selectedVoice) {
    return {
      generationConfig: {
        responseModalities: ['AUDIO'],
        speechConfig: { voiceConfig: { prebuiltVoiceConfig: { voiceName } } }
      },
      inputAudioTranscription: {},
      outputAudioTranscription: {},
      sessionResumption: resume ? { handle: resume } : {},
      systemInstruction: { parts: [{ text: PROMPT }] }
    };
  }
  async function getToken(requestedModel) {
    const response = await fetch(API + '/api/voice/token', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      cache: 'no-store',
      body: JSON.stringify({ model: requestedModel })
    });
    const data = await response.json().catch(() => ({}));
    if (!response.ok || !data.token) throw new Error(data.error || 'تعذر الحصول على تصريح اتصال آمن');
    return data;
  }
  function waitForDirect(ws, requestedModel, resumeHandle) {
    return new Promise((resolve, reject) => {
      let ready = false;
      setupTimer = setTimeout(() => {
        if (!ready) { try { ws.close(); } catch (_) {} reject(new Error('انتهت مهلة إعداد الاتصال الصوتي')); }
      }, 18000);
      ws.onopen = () => {
        ws.send(JSON.stringify({ setup: { model: 'models/' + requestedModel, ...directConfig(resumeHandle, voiceName) } }));
      };
      ws.onmessage = event => {
        let message;
        try { message = JSON.parse(event.data); } catch (_) { return; }
        handleGemini(message);
        if (message.setupComplete && !ready) { ready = true; clearTimeout(setupTimer); resolve(); }
        if (message.error && !ready) { clearTimeout(setupTimer); reject(new Error(message.error.message || 'تم رفض الاتصال الصوتي')); }
      };
      ws.onerror = () => {
        if (!ready) { clearTimeout(setupTimer); reject(new Error('تعذر فتح الاتصال الصوتي المباشر')); }
        else status('حدث خلل في اتصال الصوت');
      };
      ws.onclose = event => {
        if (!ready) { clearTimeout(setupTimer); reject(new Error('أُغلق الاتصال قبل بدء الجلسة (' + event.code + ')')); }
        else if (socket === ws && !closing && !reconnecting) { connected = false; status('انقطع الاتصال. أنهِ المكالمة ثم أعد المحاولة.'); }
      };
    });
  }
  async function connectDirect(requestedModel, resumeHandle = null, voiceName = selectedVoice) {
    const needsNewToken = !resumeHandle || !token || Date.now() - tokenIssuedAt > 25 * 60 * 1000;
    if (needsNewToken) {
      const issued = await getToken(requestedModel);
      token = issued.token;
      tokenIssuedAt = Date.now();
      model = issued.model;
    } else model = requestedModel;
    transport = 'direct';
    const url = 'wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContentConstrained?access_token=' + encodeURIComponent(token);
    const ws = new WebSocket(url);
    socket = ws;
    await waitForDirect(ws, model, resumeHandle);
  }
  function connectProxy(requestedModel = MODELS[0], resumeHandle = null, voiceName = selectedVoice) {
    return new Promise((resolve, reject) => {
      if (closing) { reject(new Error('تم إنهاء المكالمة')); return; }
      transport = 'proxy';
      model = requestedModel;
      const url = API.replace(/^https:/, 'wss:').replace(/^http:/, 'ws:') + '/api/voice/live';
      const ws = new WebSocket(url);
      socket = ws;
      let ready = false;
      setupTimer = setTimeout(() => {
        if (!ready) { try { ws.close(); } catch (_) {} reject(new Error('انتهت مهلة الاتصال بخادم الصوت')); }
      }, 45000);
      ws.onopen = () => ws.send(JSON.stringify({ type: 'start', model, resumeHandle, voice: voiceName }));
      ws.onmessage = event => {
        let message;
        try { message = JSON.parse(event.data); } catch (_) { return; }
        if (message.type === 'ready') {
          ready = true; connected = true; clearTimeout(setupTimer); model = message.model;
          status('متصل عبر خادم عقاري AI — احكي براحتك');
          resolve();
        } else if (message.type === 'gemini') {
          handleGemini(message.message);
        } else if (message.type === 'error') {
          if (!ready) { clearTimeout(setupTimer); reject(new Error(message.message || 'فشل الاتصال')); }
          else status(message.message || 'حدث خطأ في الصوت');
        } else if (message.type === 'upstream-error') {
          status(message.message || 'انقطع الاتصال بالخدمة الصوتية');
        }
      };
      ws.onerror = () => { if (!ready) { clearTimeout(setupTimer); reject(new Error('تعذر الاتصال بخادم عقاري AI')); } };
      ws.onclose = event => {
        if (!ready) { clearTimeout(setupTimer); reject(new Error('أغلق خادم الصوت الاتصال (' + event.code + ')')); }
        else if (socket === ws && !closing && !reconnecting) { connected = false; status('انقطع الاتصال بخادم الصوت.'); }
      };
    });
  }
  async function resumeSession() {
    if (reconnecting || closing || !sessionHandle || reconnectCount >= 4) return;
    reconnecting = true;
    reconnectCount += 1;
    const oldSocket = socket;
    const oldTransport = transport;
    const oldModel = model;
    const handle = sessionHandle;
    connected = false;
    try {
      if (oldTransport === 'direct') {
        try { await connectDirect(oldModel, handle, selectedVoice); }
        catch (_) { try { socket?.close(); } catch (_) {} await connectProxy(oldModel, handle, selectedVoice); }
      } else {
        await connectProxy(oldModel, handle, selectedVoice);
      }
      if (closing) { try { socket?.close(1000, 'Call ended'); } catch (_) {} socket = null; connected = false; return; }
      if (oldSocket && oldSocket !== socket) { try { oldSocket.close(1000, 'Session resumed'); } catch (_) {} }
      status('رجع الاتصال — كمل حديثك');
    } catch (error) {
      if (!closing) status('تعذر تجديد جلسة الاتصال تلقائياً: ' + (error?.message || 'أعد الاتصال يدوياً'));
    } finally {
      reconnecting = false;
    }
  }
  async function connectVoice() {
    let lastError;
    try { await connectDirect(MODELS[0], null, selectedVoice); return; }
    catch (error) { lastError = error; try { socket?.close(); } catch (_) {} socket = null; connected = false; }
    try { await connectProxy(MODELS[0], null, selectedVoice); }
    catch (error) { throw new Error((lastError?.message || 'الاتصال المباشر غير متاح') + ' — ' + (error?.message || 'الخادم غير متاح')); }
  }
  async function changeVoice(nextVoice) {
    if (!VOICES.some(item => item.name === nextVoice) || nextVoice === selectedVoice) return;
    const previousVoice = selectedVoice;
    selectedVoice = nextVoice;
    const selector = el('liveVoiceSelect');
    if (!connected || !stream) {
      status('الصوت المحدد: ' + nextVoice + ' — سيُستخدم عند بدء المكالمة');
      return;
    }
    const oldSocket = socket, oldTransport = transport, oldModel = model;
    const context = ('سياق المحادثة السابقة باختصار: ' + inputText.slice(-900) + '\nآخر رد للمساعد: ' + outputText.slice(-900)).slice(0, 1900);
    reconnecting = true; connected = false; sessionHandle = null; token = ''; tokenIssuedAt = 0;
    clearTimeout(turnWatchdog); pendingUserTurn = null; stopPlayback();
    status('عم نبدّل الصوت إلى ' + nextVoice + '…');
    try {
      try { oldSocket?.close(1000, 'Voice changed'); } catch (_) {}
      if (oldTransport === 'direct') {
        try { await connectDirect(oldModel || MODELS[0], null, nextVoice); }
        catch (_) { try { socket?.close(); } catch (_) {} await connectProxy(oldModel || MODELS[0], null, nextVoice); }
      } else {
        await connectProxy(oldModel || MODELS[0], null, nextVoice);
      }
      if (closing) { try { socket?.close(); } catch (_) {} return; }
      if (selector) selector.value = nextVoice;
      status('تم تبديل الصوت إلى ' + nextVoice + ' — جرّبه واحكي معي');
      sendText(context + '\nغيّرنا الصوت الآن. لا تبدأ بتحية ولا تكرر الكلام السابق؛ انتظر كلام المستخدم التالي وأجب عنه باللهجة السورية.');
    } catch (error) {
      selectedVoice = previousVoice;
      if (selector) selector.value = previousVoice;
      status('تعذر تبديل الصوت. بقي الاختيار السابق: ' + previousVoice);
      try {
        token = ''; tokenIssuedAt = 0;
        if (oldTransport === 'direct') {
          try { await connectDirect(oldModel || MODELS[0], null, previousVoice); }
          catch (_) { await connectProxy(oldModel || MODELS[0], null, previousVoice); }
        } else await connectProxy(oldModel || MODELS[0], null, previousVoice);
      } catch (_) {
        status('تعذر استعادة الاتصال بعد محاولة تغيير الصوت. أنهِ المكالمة وأعد الاتصال.');
      }
    } finally {
      reconnecting = false;
    }
  }
  async function startAudio() {
    audioContext = new (window.AudioContext || window.webkitAudioContext)();
    await audioContext.resume();
    stream = await navigator.mediaDevices.getUserMedia({
      audio: { channelCount: 1, echoCancellation: true, noiseSuppression: true, autoGainControl: true }
    });
    await audioContext.audioWorklet.addModule(new URL('./voice-worklet.js?v=20261214c', document.baseURI));
    source = audioContext.createMediaStreamSource(stream);
    worklet = new AudioWorkletNode(audioContext, 'aqari-pcm16-processor', { numberOfInputs: 1, numberOfOutputs: 1, outputChannelCount: [1] });
    silentGain = audioContext.createGain();
    silentGain.gain.value = 0;
    worklet.port.onmessage = event => sendAudio(event.data);
    source.connect(worklet);
    worklet.connect(silentGain);
    silentGain.connect(audioContext.destination);
  }
  async function startCall() {
    if (connected || stream) return;
    closing = false; muted = false; sessionHandle = null; reconnectCount = 0; tokenIssuedAt = 0; pendingUserTurn = null; clearTimeout(turnWatchdog);
    inputBubble = outputBubble = null; inputText = outputText = '';
    setCallVisible(true); status('جار الاتصال بخوادم عقاري AI…'); transcript('');
    try {
      if (!navigator.mediaDevices?.getUserMedia || !window.AudioWorkletNode) throw new Error('المتصفح لا يدعم المحادثة الصوتية المباشرة. حدّث Chrome أو استخدم التطبيق.');
      await startAudio();
      await connectVoice();
      if (!connected) throw new Error('اتصلنا لكن لم تكتمل جلسة الصوت.');
      sendText('ابدأ بتحية قصيرة باللهجة السورية، وقل للمستخدم إنك جاهز للاستماع.');
    } catch (error) {
      stopCall(false);
      status(error.message || 'تعذر تشغيل المحادثة الصوتية');
    }
  }
  function stopCall(hide = true) {
    closing = true; connected = false; reconnecting = false; clearTimeout(setupTimer); clearTimeout(turnWatchdog); pendingUserTurn = null;
    try {
      if (socket && socket.readyState === WebSocket.OPEN) {
        if (transport === 'proxy') socket.send(JSON.stringify({ type: 'close' }));
        else socket.close(1000, 'Call ended');
      } else if (socket) socket.close();
    } catch (_) {}
    socket = null;
    try { worklet?.disconnect(); source?.disconnect(); silentGain?.disconnect(); } catch (_) {}
    if (stream) stream.getTracks().forEach(track => track.stop());
    stream = source = worklet = silentGain = null;
    if (audioContext) { stopPlayback(); audioContext.close().catch(() => {}); }
    audioContext = null; activeSources.clear(); nextPlayTime = 0;
    if (hide) setCallVisible(false);
    status('انتهت المكالمة');
  }
  function toggleMute() {
    muted = !muted;
    if (stream) stream.getAudioTracks().forEach(track => track.enabled = !muted);
    const button = el('liveVoiceMuteBtn');
    if (button) button.textContent = muted ? 'إلغاء الكتم' : 'كتم الميكروفون';
    if (muted && socket?.readyState === WebSocket.OPEN) {
      if (transport === 'direct') socket.send(JSON.stringify({ realtimeInput: { audioStreamEnd: true } }));
      else socket.send(JSON.stringify({ type: 'audio-end' }));
    }
  }
  function init() {
    el('liveVoiceBtn')?.addEventListener('click', startCall);
    el('liveVoiceEndBtn')?.addEventListener('click', () => stopCall(true));
    el('liveVoiceMuteBtn')?.addEventListener('click', toggleMute);
    el('liveVoiceSelect')?.addEventListener('change', event => changeVoice(event.target.value));
    el('liveVoiceCloseBtn')?.addEventListener('click', () => stopCall(true));
    window.addEventListener('pagehide', () => stopCall(false));
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init, { once: true });
  else init();
})();
