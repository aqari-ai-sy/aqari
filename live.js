const { WebSocketServer, WebSocket } = require('ws');

// Prefer the realtime model that has been the most reliable with streamed audio.
// Gemini Developer API models documented for native Live audio.
// Keep the list configurable because model availability can vary by API project.
const DEFAULT_LIVE_MODELS = [
  // Gemini 4 Live is the stable current Live endpoint; keep fast mode by omitting thinkingLevel.
  'gemini-4-live'
];
const LIVE_MODELS = [...new Set(
  String(process.env.GEMINI_LIVE_MODELS || DEFAULT_LIVE_MODELS.join(','))
    .split(',').map(value => value.trim()).filter(Boolean)
)];
const LIVE_SYSTEM_INSTRUCTION = [
  'أنت عقاري AI، مستشار عقاري وقانوني ذكي متخصص بالعقارات السورية.',
  'تحدث باللهجة السورية البيضاء الواضحة وبأسلوب طبيعي ومختصر وودود.',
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
    let pendingAudioChunks = [];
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
    async function sendFallbackSpeech(text) {
      // Gemini 3.8 TTS is served through the v1beta Interactions API.
      // liveAi is already configured for v1beta; the old generateContentStream
      // route rejected speechConfig with HTTP 400 (Unknown field).
      const ttsModel = process.env.GEMINI_LIVE_TTS_MODEL || 'gemini-3.8-flash-tts';
      const stream = await liveAi.interactions.create({
        model: ttsModel,
        input: [{
          type: 'user_input',
          content: [{
            type: 'text',
            text: String(text).slice(0, 2400),
            annotations: [{
              type: 'speech_metadata',
              style: 'اقرأ باللهجة العربية السورية بوضوح ودفء وبأسلوب حواري طبيعي'
            }]
          }]
        }],
        response_format: { type: 'audio', mime_type: 'audio/l16', sample_rate: 24000 },
        generation_config: { speech_config: [{ voice: 'Aoede' }] },
        stream: true
      });
      let chunks = 0;
      for await (const event of stream) {
        if (event && event.event_type === 'step.delta' &&
            event.delta && event.delta.type === 'audio' && event.delta.data) {
          chunks++;
          send({
            type: 'audio',
            data: event.delta.data,
            mimeType: 'audio/l16;rate=24000',
            source: 'tts-fallback'
          });
        }
      }
      if (!chunks) throw new Error('TTS returned no audio chunks');
      send({ type: 'fallback-audio-complete', model: ttsModel, chunks });
      return chunks;
    }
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
              // Arabic language hints reduce multilingual ASR mis-detection.
              inputAudioTranscription: { languageCodes: ['ar-EG'] },
              outputAudioTranscription: { languageCodes: ['ar-EG'] },
              speechConfig: {
                languageCode: 'ar-EG',
                voiceConfig: { prebuiltVoiceConfig: { voiceName: 'Aoede' } }
              },
              ...(history.length ? { historyConfig: { initialHistoryInClientContent: true } } : {})
            },
            callbacks: {
              onmessage: event => {
                if (retired) return;
                const data = event && event.data ? event.data : event;
                const content = data && data.serverContent;
                if (data && data.setupComplete) {
                  markModelSuccess(model);
                  console.log('[Live] setup complete:', model);
                }
                if (content && content.interrupted) send({ type: 'interrupted' });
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
                    at: new Date().toISOString()
                  }));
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
                    markModelFailure(model, 'empty audio response');
                    // Freeze forwarding immediately after the silent completed turn.
                    // Any new microphone frames are queued until the replacement session is ready.
                    turnFallbackInProgress = true;
                    switchingModels = true;
                    send({ type: 'fallback-start', model });

                    (async () => {
                      let fallbackAnswer = '';
                      let fallbackSpeechCompleted = false;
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
                        try {
                          const chunks = await sendFallbackSpeech(fallbackAnswer);
                          fallbackSpeechCompleted = chunks > 0;
                          console.log('[Live] fallback speech completed:', JSON.stringify({ model, ttsModel: process.env.GEMINI_LIVE_TTS_MODEL || 'gemini-2.5-flash-preview-tts', chunks, at: new Date().toISOString() }));
                        } catch (ttsError) {
                          console.error('[Live] fallback speech failed:', JSON.stringify({ model, ...safeErrorDetails(ttsError), at: new Date().toISOString() }));
                          send({ type: 'fallback-audio-error', message: 'تعذر توليد الصوت الاحتياطي لهذه الإجابة.' });
                        }
                      } catch (error) {
                        console.error('[Live] text fallback failed:', error && error.message ? error.message : error);
                        send({ type: 'diagnostic', message: 'وصل كلامك، لكن الرد الصوتي والرد الاحتياطي تعذّرَا. عم نجرّب نموذج صوت Gemini آخر.' });
                      }

                      let replacement = null;
                      try {
                        // Once the text+TTS fallback has spoken successfully, keep this
                        // browser call alive. Rotating immediately used sendClientContent
                        // on the replacement Live model; Gemini closed it with code 1007,
                        // which surfaced to the user as "انقطع الاتصال".
                        if (LIVE_MODELS.length > 1 && !closed && !fallbackSpeechCompleted) {
                          send({ type: 'model-switching' });
                          const nextHistory = [
                            ...history.slice(-10),
                            { role: 'user', text: input },
                            ...(fallbackAnswer ? [{ role: 'assistant', text: fallbackAnswer }] : [])
                          ];
                          // Establish the replacement before closing the working socket.
                          replacement = await buildSession(nextHistory);
                          if (closed) {
                            try { replacement.__aqariRetire && replacement.__aqariRetire(); } catch {}
                            try { replacement.close(); } catch {}
                            return;
                          }
                          const turns = nextHistory.map(item => ({
                            role: item.role === 'assistant' || item.role === 'model' ? 'model' : 'user',
                            parts: [{ text: String(item.text || '').slice(0, 4000) }]
                          })).filter(item => item.parts[0].text);
                          if (turns.length) replacement.sendClientContent({ turns, turnComplete: true });

                          const previousSession = session;
                          session = replacement;
                          replacement = null;
                          try { if (previousSession && previousSession.__aqariRetire) previousSession.__aqariRetire(); } catch {}
                          try { if (previousSession) previousSession.close(); } catch {}

                          const queued = pendingAudioChunks.splice(0);
                          switchingModels = false;
                          for (const chunk of queued) {
                            if (chunk === null) session.sendRealtimeInput({ audioStreamEnd: true });
                            else session.sendRealtimeInput({ audio: { data: chunk, mimeType: 'audio/pcm;rate=16000' } });
                          }
                          send({ type: 'model-switched', model: activeModel });
                        } else {
                          // No alternative configured: keep the current session alive
                          // and flush queued audio back to it rather than dropping input.
                          const queued = pendingAudioChunks.splice(0);
                          switchingModels = false;
                          if (session) {
                            for (const chunk of queued) {
                              if (chunk === null) session.sendRealtimeInput({ audioStreamEnd: true });
                              else session.sendRealtimeInput({ audio: { data: chunk, mimeType: 'audio/pcm;rate=16000' } });
                            }
                          }
                          send({
                            type: 'diagnostic',
                            message: fallbackSpeechCompleted
                              ? 'المحادثة مستمرة بالصوت الاحتياطي؛ فيك تكمل حكي.'
                              : 'لا يوجد نموذج صوت بديل مضبوط حالياً؛ بقي الاتصال الحالي متاحاً.'
                          });
                        }
                      } catch (switchError) {
                        if (replacement) {
                          try { replacement.__aqariRetire && replacement.__aqariRetire(); } catch {}
                          try { replacement.close(); } catch {}
                        }
                        switchingModels = false;
                        const queued = pendingAudioChunks.splice(0);
                        console.error('[Live] model rotation failed:', JSON.stringify({ model: activeModel, ...safeErrorDetails(switchError), at: new Date().toISOString() }));
                        // Preserve the old session if replacement setup failed.
                        if (session) {
                          for (const chunk of queued) {
                            try {
                              if (chunk === null) session.sendRealtimeInput({ audioStreamEnd: true });
                              else session.sendRealtimeInput({ audio: { data: chunk, mimeType: 'audio/pcm;rate=16000' } });
                            } catch {}
                          }
                        }
                        send({ type: 'diagnostic', message: 'تعذر تبديل نموذج الصوت تلقائياً. أبقينا الجلسة الحالية إن كانت ما تزال متاحة.' });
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
                console.error('[Live] websocket onerror:', JSON.stringify({ model, retired, switchingModels, activeModel, ...details, at: new Date().toISOString() }));
                if (retired) return;
                const reason = details.message || 'Live API error';
                markModelFailure(model, reason);
                send({ type: 'model-warning', model, message: 'تعذر استخدام النموذج الحالي، عم نجرب البديل تلقائياً.' });
              },
              onclose: event => {
                const details = safeCloseDetails(event);
                console.warn('[Live] websocket onclose:', JSON.stringify({ model, activeModel, retired, switchingModels, ...details, at: new Date().toISOString() }));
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
          if (switchingModels) {
            pendingAudioChunks.push(message.data);
            if (pendingAudioChunks.length > MAX_PENDING_AUDIO_CHUNKS) pendingAudioChunks.shift();
            return;
          }
          session.sendRealtimeInput({ audio: { data: message.data, mimeType: 'audio/pcm;rate=16000' } });
        } else if (message.type === 'audio-end') {
          if (switchingModels) pendingAudioChunks.push(null);
          else if (session) session.sendRealtimeInput({ audioStreamEnd: true });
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
