const { WebSocketServer, WebSocket } = require('ws');

// Use the GA native-audio Live model as the default. The 3.8 Live model
// has shown intermittent audio-output omissions in real-world sessions.
const LIVE_MODEL = process.env.GEMINI_LIVE_MODEL || 'gemini-3.1-flash-live-preview';
const LIVE_SYSTEM_INSTRUCTION = [
  'أنت عقاري AI، مستشار عقاري وقانوني ذكي متخصص بالعقارات السورية.',
  'تحدث باللهجة السورية البيضاء الواضحة وبأسلوب طبيعي ومختصر وودود.',
  'حلل أسئلة المستخدم المتعلقة بالعقارات السورية والعقود والإجراءات، ونبّه إلى ضرورة مراجعة محامٍ مختص عند الحاجة.',
  'لا تخترع معلومات قانونية أو أسعاراً أو بيانات عقارية. إذا لم تعرف، قل ذلك بوضوح.',
  'حافظ على سياق المحادثة السابقة الذي يرسله التطبيق. لا تخرج عن اختصاص المنصة.',
  'لا تذكر رقم الدعم إلا إذا طلب المستخدم الدعم أو المساعدة، أو قال إنه واجه مشكلة، أو يريد نشر إعلان أو يبحث عن بيت.'
].join('\n');

function attachLiveWebSocket(server, ai) {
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
    let turnInputSeen = false;
    let turnOutputSeen = false;
    const send = payload => {
      if (!closed && client.readyState === WebSocket.OPEN) client.send(JSON.stringify(payload));
    };

    client.on('message', async raw => {
      let message;
      try { message = JSON.parse(raw.toString()); } catch { return send({ type: 'error', message: 'صيغة رسالة غير صالحة' }); }

      try {
        if (message.type === 'start') {
          if (session) return;
          console.log('[Live] session start requested');
          const history = Array.isArray(message.history) ? message.history.slice(-16) : [];
          session = await ai.live.connect({
            model: LIVE_MODEL,
            config: {
              responseModalities: ['AUDIO'],
              systemInstruction: LIVE_SYSTEM_INSTRUCTION,
              inputAudioTranscription: {},
              outputAudioTranscription: {},
              // Let Gemini detect speech boundaries automatically.
              // Manual activity signaling was causing empty model turns.
              speechConfig: {
                voiceConfig: { prebuiltVoiceConfig: { voiceName: 'Aoede' } }
              }
            },
            callbacks: {
              onmessage: event => {
                const data = event && event.data ? event.data : event;
                const content = data && data.serverContent;
                if (data && !client.__aqariFirstMessageShapeLogged) {
                  client.__aqariFirstMessageShapeLogged = true;
                  console.log('[Live] first Gemini message fields:', Object.keys(data).join(','));
                }
                if (data && data.setupComplete) console.log('[Live] Gemini setup complete');
                if (content && !client.__aqariResponseShapeLogged) {
                  client.__aqariResponseShapeLogged = true;
                  console.log('[Live] first server content fields:', Object.keys(content).join(','));
                }
                if (content && content.interrupted) send({ type: 'interrupted' });
                // Gemini Live places transcription inside serverContent.
                if (content && content.inputTranscription) {
                  const text = content.inputTranscription.text || '';
                  if (text) { turnInputSeen = true; turnOutputSeen = false; }
                  if (text) {
                    console.log('[Live] input transcription received');
                    send({ type: 'transcript', speaker: 'user', text });
                  }
                }
                if (content && content.outputTranscription) {
                  const text = content.outputTranscription.text || '';
                  if (text) turnOutputSeen = true;
                  if (text) {
                    console.log('[Live] output transcription received');
                    send({ type: 'transcript', speaker: 'assistant', text });
                  }
                }
                if (content && content.modelTurn) {
                  const parts = content.modelTurn.parts || [];
                  if (parts.length) turnOutputSeen = true;
                  console.log('[Live] model turn parts:', parts.length, parts.map(part => Object.keys(part || {}).join('/')).join(','));
                  let audioParts = 0;
                  for (const part of parts) {
                    const inline = part.inlineData || part.inline_data;
                    if (inline && inline.data) {
                      audioParts++;
                      send({ type: 'audio', data: inline.data, mimeType: inline.mimeType || inline.mime_type || 'audio/pcm;rate=24000' });
                    }
                  }
                  if (audioParts) console.log('[Live] audio output parts forwarded:', audioParts);
                }
                if (content && content.turnComplete) {
                  console.log('[Live] model turn complete; input seen:', turnInputSeen, 'output seen:', turnOutputSeen);
                  if (turnInputSeen && !turnOutputSeen) {
                    const diagnostic = 'وصل كلامك لعقاري AI وتم تحويله إلى نص، لكن Gemini أنهى المعالجة من دون أن يولّد رداً صوتياً أو نصياً. هذا يعني أن الميكروفون والاتصال يعملان، والمشكلة في توليد الرد من خدمة Gemini Live. النموذج الحالي: ' + LIVE_MODEL + '. راجع سجلات Render لمعرفة سبب عدم التوليد.';
                    console.error('[Live] EMPTY_MODEL_TURN:', diagnostic);
                    send({ type: 'diagnostic', message: diagnostic });
                  }
                  turnInputSeen = false;
                  turnOutputSeen = false;
                }
                if (data && data.goAway) send({ type: 'reconnect-soon' });
              },
              onerror: error => send({ type: 'error', message: error && error.message ? error.message : 'تعذر الاتصال بخدمة الصوت' }),
              onclose: event => send({ type: 'closed', reason: event && event.reason ? event.reason : '' })
            }
          });

          if (closed) { session.close(); return; }
          if (history.length) {
            const turns = history.map(item => ({
              role: item.role === 'assistant' || item.role === 'model' ? 'model' : 'user',
              parts: [{ text: String(item.text || '').slice(0, 4000) }]
            })).filter(item => item.parts[0].text);
            if (turns.length) session.sendClientContent({ turns, turnComplete: false });
          }
          send({ type: 'ready', model: LIVE_MODEL });
          return;
        }

        if (!session) return send({ type: 'error', message: 'ابدأ الاتصال أولاً' });
        if (message.type === 'audio' && typeof message.data === 'string' && message.data.length <= 90000) {
          if (!client.__aqariFirstAudioLogged) {
            client.__aqariFirstAudioLogged = true;
            console.log('[Live] first microphone audio chunk received');
          }
          session.sendRealtimeInput({ audio: { data: message.data, mimeType: 'audio/pcm;rate=16000' } });
        } else if (message.type === 'audio-end') {
          session.sendRealtimeInput({ audioStreamEnd: true });
        } else if (message.type === 'text' && typeof message.text === 'string') {
          session.sendClientContent({ turns: [{ role: 'user', parts: [{ text: message.text.slice(0, 4000) }] }], turnComplete: true });
        }
      } catch (error) {
        console.error('[Live] session error:', error && error.message ? error.message : error);
        send({ type: 'error', message: 'تعذر بدء المحادثة الصوتية حالياً. تحقق من صلاحية نموذج Gemini Live ومفتاح الخدمة.' });
      }
    });

    const cleanup = () => {
      if (closed) return;
      closed = true;
      if (session) { try { session.close(); } catch {} }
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
