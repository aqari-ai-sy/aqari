const { WebSocketServer, WebSocket } = require('ws');

// Prefer the realtime model that has been the most reliable with streamed audio.
// Gemini Developer API models documented for native Live audio.
// Keep the list configurable because model availability can vary by API project.
// Temporary one-model diagnostic: pin this test to Gemini 3.8 Live.
const LIVE_MODELS = [
  'gemini-4-live',
  'gemini-3.8-live',
  'gemini-3.8-live-extended-thinking',
  'gemini-3.1-flash-live-preview',
  'gemini-2.5-flash-native-audio-preview-12-2025'
];
const LIVE_SYSTEM_INSTRUCTION = [
  'أنت عقاري AI، مستشار عقاري وقانوني ذكي متخصص بالعقارات السورية.',
  'تحدث باللهجة السورية البيضاء الواضحة وبأسلوب طبيعي ومختصر وودود.',
  'أرسل رداً صوتياً مسموعاً في كل دور كلامي مفهوم من المستخدم، حتى لو كانت الرسالة مجرد تحية قصيرة أو اختبار ميكروفون مثل ألو أو مرحبا. لا تكتفِ بالنص ولا تُنهِ الدور بصمت عندما يكون كلام المستخدم واضحاً.',
  'افهم كلام المستخدم المنطوق على أنه عربي سوري باللهجة الشامية، واستخدم العربية كلغة أساسية للتعرف والرد.',
  'لا تحوّل كلام المستخدم إلى الصينية أو الألمانية أو الهندية أو أي لغة أخرى، ولا تبدّل لغة المحادثة بسبب كلمة غير واضحة.',
  'إذا لم تفهم كلمة أو جملة، لا تخمّن معناها ولا تترجمها؛ اطلب من المستخدم إعادتها بالعربية.',
  'أجب دائماً بالعربية السورية البيضاء، ولا تنتقل إلى لغة أخرى إلا إذا طلب المستخدم ذلك صراحةً.',
  'حلل أسئلة المستخدم المتعلقة بالعقارات السورية والعقود والإجراءات، ونبّه إلى ضرورة مراجعة محامٍ مختص عند الحاجة.',
  'لا تخترع معلومات قانونية أو أسعاراً أو بيانات عقارية. إذا لم تعرف، قل ذلك بوضوح.',
  'حافظ على سياق المحادثة السابقة الذي يرسله التطبيق. لا تخرج عن اختصاص المنصة.',
  'لا تذكر رقم الدعم إلا إذا طلب المستخدم الدعم أو المساعدة، أو قال إنه واجه مشكلة، أو يريد نشر إعلان أو يبحث عن بيت.'
].join('\n');

let preferredModelIndex = 0;
const modelFailures = new Map();

function mergeTranscript(current, fragment) {
  const next = String(fragment || '').trim();
  if (!next) return current;
  if (!current) return next;
  if (next === current || current.endsWith(next)) return current;
  if (next.startsWith(current)) return next;
  let overlap = Math.min(current.length, next.length);
  while (overlap > 0 && current.slice(-overlap) !== next.slice(0, overlap)) overlap--;
  const remainder = next.slice(overlap);
  return remainder ? current + (/[\\s]$/.test(current) || /^[،.!؟]/.test(remainder) ? '' : ' ') + remainder : current;
}

function extractVisibleText(response) {
  const parts = response && response.candidates && response.candidates[0] &&
    response.candidates[0].content && response.candidates[0].content.parts;
  if (Array.isArray(parts)) {
    return parts
      .filter(part => part && part.thought !== true && typeof part.text === 'string')
      .map(part => part.text)
      .join('')
      .trim();
  }
  return String(response && response.text || '').trim();
}

function safeErrorDetails(error) {
  if (!error) return { message: 'unknown error' };
  const details = {};
  for (const key of ['name', 'message', 'code', 'status', 'statusText']) {
    if (error[key] !== undefined && error[key] !== null) details[key] = String(error[key]).slice(0, 500);
  }
  if (error.cause) details.cause = {
    name: error.cause.name ? String(error.cause.name).slice(0, 120) : undefined,
    message: error.cause.message ? String(error.cause.message).slice(0, 500) : String(error.cause).slice(0, 500)
  };
  if (error.stack) details.stack = String(error.stack).split(/\\r?\\n/).slice(0, 8).join('\\n').slice(0, 1800);
  return details;
}
function safeCloseDetails(event) {
  return {
    code: event && event.code !== undefined ? event.code : null,
    reason: String(event && event.reason || '').slice(0, 500),
    wasClean: event && event.wasClean !== undefined ? event.wasClean : null
  };
}

function modelOrder() {
  return LIVE_MODELS.map((_, index) => LIVE_MODELS[(preferredModelIndex + index) % LIVE_MODELS.length]);
}
function markModelSuccess(model) {
  const index = LIVE_MODELS.indexOf(model);
  if (index >= 0) preferredModelIndex = index;
  modelFailures.delete(model);
}
function markModelFailure(model, reason) {
  modelFailures.set(model, (modelFailures.get(model) || 0) + 1);
  console.warn('[Live] model failed:', model, reason);
  if (LIVE_MODELS.length > 1) {
    const index = LIVE_MODELS.indexOf(model);
    if (index === preferredModelIndex) preferredModelIndex = (preferredModelIndex + 1) % LIVE_MODELS.length;
  }
}

function attachLiveWebSocket(server, liveAi, textAi) {
  const wss = new WebSocketServer({ noServer: true, maxPayload: 256 * 1024 });
  const allowedOrigins = new Set([
    'https://aqari-ai-sy.github.io',
    'http://127.0.0.1:8080',
    'http://localhost:8080'
  ]);
  const activeByIp = new Map();

  server.on('upgrade', (request, socket, head) => {
    let pathname = '';
    try { pathname = new URL(request.url, 'http://localhost').pathname; } catch {}
    if (pathname !== '/live') return socket.destroy();
    const origin = request.headers.origin;
    if (origin && !allowedOrigins.has(origin)) {
      socket.write('HTTP/1.1 403 Forbidden\r\n\r\n');
      return socket.destroy();
    }
    const ip = String(request.headers['x-forwarded-for'] || request.socket.remoteAddress || 'unknown').split(',')[0].trim();
    const active = activeByIp.get(ip) || 0;
    if (active >= 3) {
      socket.write('HTTP/1.1 429 Too Many Requests\r\n\r\n');
      return socket.destroy();
    }
    activeByIp.set(ip, active + 1);
    wss.handleUpgrade(request, socket, head, ws => {
      ws.__aqariIp = ip;
      wss.emit('connection', ws, request);
    });
  });

  wss.on('connection', async client => {
    let session = null;
    let closed = false;
    let activeModel = null;
    let switchingModels = false;
    let turnFallbackInProgress = false;
    let silentTurnRetries = 0;
    let pendingAudioChunks = [];
    let realtimeActivityOpen = false;
    const MAX_PENDING_AUDIO_CHUNKS = 600;
    let turnInputText = '';
    let turnInputSeen = false;
    let turnAudioSeen = false;
    let turnTextSeen = false;
    let turnAssistantText = '';
    let turnPartCount = 0;
    let turnInlineAudioCount = 0;
    const turnAudioMimeTypes = new Set();
    const send = payload => {
      if (!closed && client.readyState === WebSocket.OPEN) client.send(JSON.stringify(payload));
    };
    const sendRealtimeAudioEvent = chunk => {
      if (!session || !chunk) return false;
      if (chunk.type === 'activity-start') {
        if (!realtimeActivityOpen) {
          session.sendRealtimeInput({ activityStart: {} });
          realtimeActivityOpen = true;
          console.log('[Live] manual VAD activityStart sent:', activeModel, new Date().toISOString());
        }
        return true;
      }
      if (chunk.type === 'audio' && typeof chunk.data === 'string') {
        if (!realtimeActivityOpen) {
          session.sendRealtimeInput({ activityStart: {} });
          realtimeActivityOpen = true;
          console.log('[Live] manual VAD activityStart sent implicitly:', activeModel, new Date().toISOString());
        }
        session.sendRealtimeInput({
          audio: { data: chunk.data, mimeType: 'audio/pcm;rate=16000' }
        });
        return true;
      }
      if (chunk.type === 'activity-end') {
        if (realtimeActivityOpen) {
          session.sendRealtimeInput({ activityEnd: {} });
          realtimeActivityOpen = false;
          console.log('[Live] manual VAD activityEnd sent:', activeModel, new Date().toISOString());
        }
        return true;
      }
      return false;
    };
    const buildSession = async history => {
      let lastError;
      for (const model of modelOrder()) {
        try {
          let retired = false;
          console.log('[Live] trying model:', model);
          let candidate;
          console.log('[Live] connect begin:', model, 'at:', new Date().toISOString());
          try {
            candidate = await liveAi.live.connect({
            model,
            config: {
              responseModalities: ['AUDIO'],
              systemInstruction: LIVE_SYSTEM_INSTRUCTION,
              // Use explicit manual VAD boundaries from the browser.
              realtimeInputConfig: {
                automaticActivityDetection: { disabled: true }
              },
              historyConfig: { initialHistoryInClientContent: true },
              // Arabic language hints reduce multilingual ASR mis-detection.
              inputAudioTranscription: { languageCodes: ['ar-EG'] },
              // Native-audio Live models select the spoken language from the system instruction.
              // Keep output transcription enabled, but do not send input-only language hints here.
              outputAudioTranscription: {},
              speechConfig: {
                voiceConfig: { prebuiltVoiceConfig: { voiceName: 'Aoede' } }
              },
            },
            callbacks: {
              onmessage: event => {
                if (retired) return;
                const data = event && event.data ? event.data : event;
                const content = data && data.serverContent;
                if (data && data.setupComplete) {
                  console.log('[Live] setup complete:', model);
                }
                if (content && content.interrupted) {
                  console.warn('[Live] content.interrupted received:', JSON.stringify({
                    model,
                    serverContentKeys: Object.keys(content),
                    inputTranscription: content.inputTranscription && String(content.inputTranscription.text || '').slice(0, 250),
                    outputTranscription: content.outputTranscription && String(content.outputTranscription.text || '').slice(0, 250),
                    modelTurnPartCount: content.modelTurn && Array.isArray(content.modelTurn.parts) ? content.modelTurn.parts.length : 0,
                    at: new Date().toISOString()
                  }));
                  send({ type: 'interrupted' });
                }
                if (content && content.inputTranscription) {
                  const text = String(content.inputTranscription.text || '').trim();
                  if (text) {
                    turnInputSeen = true;
                    // Google may emit incremental or cumulative transcript fragments.
                    if (!turnInputText) turnInputText = text;
                    else if (text.startsWith(turnInputText)) turnInputText = text;
                    else if (!turnInputText.endsWith(text)) turnInputText += ' ' + text;
                  }
                }
                if (content && content.outputTranscription) {
                  const text = String(content.outputTranscription.text || '').trim();
                  if (text) {
                    turnTextSeen = true;
                    turnAssistantText = mergeTranscript(turnAssistantText, text);
                  }
                }
                if (content && content.modelTurn) {
                  const parts = content.modelTurn.parts || [];
                  turnPartCount += parts.length;
                  for (const part of parts) {
                    const inline = part.inlineData || part.inline_data;
                    if (inline && inline.data) {
                      turnAudioSeen = true;
                      markModelSuccess(model);
                      silentTurnRetries = 0;
                      turnInlineAudioCount++;
                      turnAudioMimeTypes.add(inline.mimeType || inline.mime_type || 'audio/pcm;rate=24000');
                      const mimeType = inline.mimeType || inline.mime_type || 'audio/pcm;rate=24000';
                      console.log('[Live] audio chunk:', model, 'base64Chars:', inline.data.length, 'mimeType:', mimeType);
                      send({ type: 'audio', data: inline.data, mimeType });
                    }
                    if (part.thought === true) {
                      console.log('[Live] suppressed internal thought part:', model);
                      continue;
                    }
                    if (typeof part.text === 'string' && part.text.trim()) {
                      turnTextSeen = true;
                      turnAssistantText = mergeTranscript(turnAssistantText, part.text);
                    }
                  }
                }
                if (content && content.turnComplete && !turnAudioSeen) {
                  const parts = content.modelTurn && Array.isArray(content.modelTurn.parts) ? content.modelTurn.parts : [];
                  console.warn('[Live] empty-audio serverContent diagnostic:', JSON.stringify({
                    model,
                    serverContentKeys: Object.keys(content),
                    modelTurnPartCount: parts.length,
                    modelTurnParts: parts.map(part => ({
                      keys: Object.keys(part || {}),
                      hasText: !!(part && typeof part.text === 'string' && part.text.trim()),
                      text: part && typeof part.text === 'string' ? part.text.slice(0, 300) : '',
                      hasInlineData: !!(part && (part.inlineData || part.inline_data)),
                      inlineDataMimeType: (part && (part.inlineData || part.inline_data) && ((part.inlineData || part.inline_data).mimeType || (part.inlineData || part.inline_data).mime_type)) || null,
                      inlineDataBase64Chars: (part && (part.inlineData || part.inline_data) && (part.inlineData || part.inline_data).data && (part.inlineData || part.inline_data).data.length) || 0
                    })),
                    inputTranscription: content.inputTranscription && String(content.inputTranscription.text || '').slice(0, 300),
                    outputTranscription: content.outputTranscription && String(content.outputTranscription.text || '').slice(0, 300),
                    generationComplete: !!content.generationComplete,
                    turnComplete: !!content.turnComplete,
                    turnCompleteReason: content.turnCompleteReason || null,
                    interactionStatus: content.interactionStatus || null,
                    waitingForInput: !!content.waitingForInput,
                    usageMetadata: content.usageMetadata || null,
                    at: new Date().toISOString()
                  }));
                }
                if (content && content.turnComplete) {
                  const input = turnInputText.trim();
                  const needsFallback = turnInputSeen && !turnAudioSeen && !!input && !turnFallbackInProgress;
                  const completedText = turnAssistantText.trim();
                  console.log('[Live] turn complete:', JSON.stringify({
                    model, input: !!input, audio: turnAudioSeen, text: !!completedText,
                    fallback: needsFallback, modelTurnParts: turnPartCount,
                    inlineAudioParts: turnInlineAudioCount, audioMimeTypes: [...turnAudioMimeTypes],
                    generationComplete: !!content.generationComplete,
                    interactionStatus: content.interactionStatus || null,
                    turnCompleteReason: content.turnCompleteReason || null,
                    waitingForInput: !!content.waitingForInput,
                    diagnostic: turnAudioSeen ? 'AUDIO_PARTS_RECEIVED' : 'NO_INLINE_AUDIO_PARTS_RECEIVED',
                    inputLanguageHint: 'ar-EG',
                    recognizedInput: input ? input.slice(0, 500) : '',
                    recognizedInputTruncated: input.length > 500,
                    at: new Date().toISOString()
                  }));
                  if (input) {
                    console.log('[Live] recognized user speech:', JSON.stringify({
                      model,
                      languageHint: 'ar-EG',
                      transcript: input.slice(0, 500),
                      truncated: input.length > 500,
                      at: new Date().toISOString()
                    }));
                  }
                  if (input) send({ type: 'transcript', speaker: 'user', text: input });
                  if (!needsFallback && completedText) send({ type: 'transcript', speaker: 'assistant', text: completedText });
                  turnInputText = '';
                  turnInputSeen = false;
                  turnAudioSeen = false;
                  turnTextSeen = false;
                  turnAssistantText = '';
                  turnPartCount = 0;
                  turnInlineAudioCount = 0;
                  turnAudioMimeTypes.clear();

                  if (needsFallback) {
                    // Freeze forwarding immediately after the silent completed turn.
                    // Any new microphone frames are queued until the replacement session is ready.
                    turnFallbackInProgress = true;
                    switchingModels = true;
                    send({ type: 'fallback-start', model });

                    (async () => {
                      let fallbackAnswer = '';
                      let fallbackAudioSent = false;
                      // A completed turn with no native audio is a failed Live turn.
                      // Rotate the preferred model for the next session and provide a
                      // genuine Gemini-generated voice response for this utterance.
                      markModelFailure(model, 'completed turn without native audio');

                      // Retry the same recognized utterance on the next Live model before
                      // falling back to one-shot Gemini speech generation.
                      if (silentTurnRetries < LIVE_MODELS.length - 1) {
                        silentTurnRetries++;
                        try {
                          const previousSession = session;
                          if (previousSession) {
                            try { previousSession.__aqariRetire && previousSession.__aqariRetire(); } catch {}
                            try { previousSession.close(); } catch {}
                          }
                          session = await buildSession(history);
                          const historyTurns = history.slice(-12).map(item => ({
                            role: item.role === 'assistant' || item.role === 'model' ? 'model' : 'user',
                            parts: [{ text: String(item.text || '').slice(0, 3000) }]
                          })).filter(item => item.parts[0].text);
                          historyTurns.push({ role: 'user', parts: [{ text: input.slice(0, 4000) }] });
                          turnInputSeen = true;
                          turnInputText = input;
                          turnFallbackInProgress = false;
                          session.sendClientContent({ turns: historyTurns, turnComplete: true });
                          switchingModels = false;
                          const queued = pendingAudioChunks.splice(0);
                          for (const chunk of queued) {
                            try { sendRealtimeAudioEvent(chunk); } catch (flushError) {
                              console.warn('[Live] queued audio after model retry failed:', flushError && flushError.message ? flushError.message : flushError);
                            }
                          }
                          send({ type: 'model-switched', model: activeModel, retry: silentTurnRetries });
                          console.warn('[Live] replayed recognized utterance on fallback model:', activeModel, 'retry:', silentTurnRetries);
                          return;
                        } catch (retryError) {
                          console.error('[Live] silent-turn model retry failed:', JSON.stringify({
                            model, retry: silentTurnRetries, ...safeErrorDetails(retryError), at: new Date().toISOString()
                          }));
                          switchingModels = false;
                          turnFallbackInProgress = false;
                        }
                      }

                      try {
                        if (!textAi) throw new Error('text model unavailable');
                        const response = await textAi.models.generateContent({
                          model: process.env.GEMINI_LIVE_FALLBACK_MODEL || 'gemini-3.5-flash-lite',
                          contents: [
                            ...history.slice(-12).map(item => ({
                              role: item.role === 'assistant' || item.role === 'model' ? 'model' : 'user',
                              parts: [{ text: String(item.text || '').slice(0, 3000) }]
                            })).filter(item => item.parts[0].text),
                            { role: 'user', parts: [{ text: input }] }
                          ],
                          config: { systemInstruction: LIVE_SYSTEM_INSTRUCTION, temperature: 0.6, maxOutputTokens: 900 }
                        });
                        fallbackAnswer = extractVisibleText(response);
                        if (!fallbackAnswer) throw new Error('empty text fallback');
                        send({ type: 'fallback-response', text: fallbackAnswer, model });

                        // Use Gemini TTS, never the browser's robotic speech synthesis.
                        // TTS is also v1beta-only for the current SDK generation.
                        // liveAi is explicitly configured for v1beta in index.js.
                        const tts = await liveAi.models.generateContent({
                          model: process.env.GEMINI_LIVE_TTS_MODEL || 'gemini-3.8-flash-lite-tts',
                          contents: [{
                            role: 'user',
                            parts: [{
                              text: fallbackAnswer,
                              speechMetadata: { style: 'Speak naturally and warmly in clear Syrian Arabic, at a conversational pace.' }
                            }]
                          }],
                          config: {
                            responseModalities: ['AUDIO'],
                            speechConfig: { voiceConfig: { voice: 'Kore' } }
                          }
                        });
                        const audioPart = tts && tts.candidates && tts.candidates[0] &&
                          tts.candidates[0].content && (tts.candidates[0].content.parts || []).find(part => {
                            const inline = part && (part.inlineData || part.inline_data);
                            return inline && inline.data;
                          });
                        const inline = audioPart && (audioPart.inlineData || audioPart.inline_data);
                        if (!inline || !inline.data) throw new Error('Gemini TTS returned no audio data');
                        const audioBase64 = typeof inline.data === 'string'
                          ? inline.data
                          : Buffer.from(inline.data).toString('base64');
                        const audioMimeType = inline.mimeType || inline.mime_type || 'audio/wav';
                        send({ type: 'fallback-audio', data: audioBase64, mimeType: audioMimeType });
                        fallbackAudioSent = true;
                        console.log('[Live] Gemini TTS fallback audio sent:', model, audioMimeType, audioBase64.length);
                      } catch (error) {
                        console.error('[Live] Gemini voice fallback failed:', JSON.stringify({
                          model, ...safeErrorDetails(error), at: new Date().toISOString()
                        }));
                        if (!fallbackAnswer) {
                          send({ type: 'diagnostic', message: 'وصل كلامك، لكن تعذّر تجهيز الرد حالياً. جرّب مرة ثانية.' });
                        } else {
                          send({ type: 'diagnostic', message: 'الرد جاهز كتابةً، لكن تعذّر توليد الصوت هذه المرة.' });
                        }
                      }

                      try {
                        // A completed turn without audio can be an intentional/known Live-model
                        // silence condition. Do not rotate or close the current WebSocket for it.
                        const queued = pendingAudioChunks.splice(0);
                        switchingModels = false;
                        if (session && queued.length) {
                          try {
                            for (const chunk of queued) sendRealtimeAudioEvent(chunk);
                          } catch (flushError) {
                            console.warn('[Live] queued audio replay failed:', flushError && flushError.message ? flushError.message : flushError);
                          }
                        }
                        send({
                          type: 'diagnostic',
                          message: fallbackAudioSent ? 'عقاري AI رد عليك بالصوت — كمل حكي.' : fallbackAnswer ? 'الرد وصل كتابةً؛ فيك تكمل حكي.' : 'وصل كلامك؛ فيك تعيد السؤال أو تكمل حكي.'
                        });
                      } catch (switchError) {
                        switchingModels = false;
                        const queued = pendingAudioChunks.splice(0);
                        console.error('[Live] post-fallback recovery failed:', JSON.stringify({ model: activeModel, ...safeErrorDetails(switchError), at: new Date().toISOString() }));
                        if (session && queued.length) {
                          try {
                            for (const chunk of queued) sendRealtimeAudioEvent(chunk);
                          } catch {}
                        }
                        send({ type: 'diagnostic', message: 'انتهى الرد الاحتياطي؛ فيك تكمل حكي.' });
                      } finally {
                        turnFallbackInProgress = false;
                      }
                    })();
                  }
                }
                if (data && data.goAway) send({ type: 'reconnect-soon' });
              },
              onerror: error => {
                const details = safeErrorDetails(error);
                console.error('[Live] websocket onerror:', JSON.stringify({
                  model, retired, switchingModels, activeModel,
                  errorMessage: details.message || 'unknown websocket error',
                  errorCode: details.code || details.status || null,
                  details,
                  at: new Date().toISOString()
                }));
                if (retired) return;
                const reason = details.message || 'Live API error';
                markModelFailure(model, reason);
                send({ type: 'model-warning', model, message: 'تعذر استخدام النموذج الحالي، عم نجرب البديل تلقائياً.' });
              },
              onclose: event => {
                const details = safeCloseDetails(event);
                console.warn('[Live] websocket onclose:', JSON.stringify({
                  model, activeModel, retired, switchingModels,
                  closeCode: details.code,
                  closeReason: details.reason,
                  wasClean: details.wasClean,
                  details,
                  at: new Date().toISOString()
                }));
                if (!retired && !switchingModels) send({ type: 'closed', reason: details.reason });
              }
            }
          });
          } catch (connectError) {
            console.error('[Live] live.connect failed:', JSON.stringify({ model, ...safeErrorDetails(connectError), at: new Date().toISOString() }));
            throw connectError;
          }
          candidate.__aqariRetire = () => { retired = true; };
          activeModel = model;
          markModelSuccess(model);
          return candidate;
        } catch (error) {
          lastError = error;
          console.error('[Live] model attempt failed:', JSON.stringify({ model, ...safeErrorDetails(error), at: new Date().toISOString() }));
          markModelFailure(model, error && error.message ? error.message : 'connection failed');
        }
      }
      throw lastError || new Error('No Gemini Live models configured');
    };

    client.on('message', async raw => {
      let message;
      try { message = JSON.parse(raw.toString()); } catch { return send({ type: 'error', message: 'صيغة رسالة غير صالحة' }); }
      try {
        if (message.type === 'start') {
          if (session) return;
          const history = Array.isArray(message.history) ? message.history.slice(-16) : [];
          session = await buildSession(history);
          if (closed) { session.close(); return; }
          if (history.length) {
            const turns = history.map(item => ({
              role: item.role === 'assistant' || item.role === 'model' ? 'model' : 'user',
              parts: [{ text: String(item.text || '').slice(0, 4000) }]
            })).filter(item => item.parts[0].text);
            if (turns.length) session.sendClientContent({ turns, turnComplete: true });
          }
          send({ type: 'ready', model: activeModel, availableModels: LIVE_MODELS });
          return;
        }
        if (!session && !switchingModels) return send({ type: 'error', message: 'ابدأ الاتصال أولاً' });
        if (message.type === 'audio' && typeof message.data === 'string' && message.data.length <= 90000) {
          turnInputSeen = true;
          const chunk = { type: 'audio', data: message.data };
          if (switchingModels) {
            pendingAudioChunks.push(chunk);
            if (pendingAudioChunks.length > MAX_PENDING_AUDIO_CHUNKS) pendingAudioChunks.shift();
            return;
          }
          sendRealtimeAudioEvent(chunk);
        } else if (message.type === 'activity-start') {
          const event = { type: 'activity-start' };
          if (switchingModels) {
            pendingAudioChunks.push(event);
            if (pendingAudioChunks.length > MAX_PENDING_AUDIO_CHUNKS) pendingAudioChunks.shift();
          } else sendRealtimeAudioEvent(event);
        } else if (message.type === 'audio-end') {
          const event = { type: 'activity-end' };
          if (switchingModels) {
            pendingAudioChunks.push(event);
            if (pendingAudioChunks.length > MAX_PENDING_AUDIO_CHUNKS) pendingAudioChunks.shift();
          } else sendRealtimeAudioEvent(event);
        } else if (message.type === 'text' && typeof message.text === 'string' && session) {
          session.sendRealtimeInput({ text: message.text.slice(0, 4000) });
        }
      } catch (error) {
        console.error('[Live] client/session handler error:', JSON.stringify({ activeModel, ...safeErrorDetails(error), at: new Date().toISOString() }));
        send({ type: 'error', message: 'تعذر بدء المحادثة الصوتية حالياً. عم نجرب النماذج الاحتياطية تلقائياً؛ تحقق من صلاحية مفتاح Gemini Live.' });
      }
    });

    const cleanup = () => {
      if (closed) return;
      closed = true;
      if (session) {
        try { session.__aqariRetire && session.__aqariRetire(); } catch {}
        try { session.close(); } catch {}
      }
      const ip = client.__aqariIp;
      const count = Math.max(0, (activeByIp.get(ip) || 1) - 1);
      if (count) activeByIp.set(ip, count); else activeByIp.delete(ip);
    };
    client.on('close', cleanup);
    client.on('error', cleanup);
  });
  return wss;
}

module.exports = { attachLiveWebSocket };
