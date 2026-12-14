const { GoogleGenAI } = require('@google/genai');
const { WebSocketServer, WebSocket } = require('ws');

const MODELS = ['gemini-3.8-live', 'gemini-3.1-flash-live-preview', 'gemini-2.5-flash-native-audio-preview-12-2025'];
const DEFAULT_VOICE = 'Aoede';
const VOICE_NAMES = new Set(["Zephyr","Puck","Charon","Kore","Fenrir","Leda","Orus","Aoede","Callirrhoe","Autonoe","Enceladus","Iapetus","Umbriel","Algieba","Despina","Erinome","Algenib","Rasalgethi","Laomedeia","Achernar","Alnilam","Schedar","Gacrux","Pulcherrima","Achird","Zubenelgenubi","Vindemiatrix","Sadachbia","Sadaltager","Sulafat"]);
const SYSTEM_INSTRUCTION = [
  'أنت المساعد الصوتي الرسمي لمنصة عقاري AI، مستشار عقاري وقانوني سوري.',
  'تحدث بالعربية السورية الطبيعية والواضحة، بصوت هادئ وودود ومهني.',
  'ابدأ بإجابة مباشرة ومختصرة، ثم وضّح عند الحاجة. لا تستخدم لغة فصحى متكلّفة ولا تطِل بلا داعٍ.',
  'لا تخترع مواد قانونية أو أسعاراً أو معلومات عن عقار. وضّح عندما تحتاج المعلومة إلى تحقق رسمي.',
  'هذه محادثة صوتية مباشرة: استمع حتى ينتهي المستخدم، وأجب بصوت Gemini فقط. اسمح للمستخدم بمقاطعتك وتوقف فوراً عند مقاطعته.',
  'لا تقل إنك أرسلت أو نفذت إجراءً خارج المحادثة ما لم يحدث ذلك فعلاً.'
].join('\n');

const liveApiKey = process.env.GEMINI_LIVE_API_KEY || process.env.GEMINI_API_KEY;
const liveAi = liveApiKey
  ? new GoogleGenAI({ apiKey: liveApiKey, httpOptions: { apiVersion: 'v1beta' } })
  : null;

const buckets = new Map();
function allowedByRateLimit(ip, max = 10, windowMs = 10 * 60 * 1000) {
  const now = Date.now();
  if (buckets.size > 2000) {
    for (const [key, value] of buckets) if (now - value.startedAt > 20 * 60 * 1000) buckets.delete(key);
  }
  const old = buckets.get(ip);
  if (!old || now - old.startedAt > windowMs) {
    buckets.set(ip, { startedAt: now, count: 1 });
    return true;
  }
  if (old.count >= max) return false;
  old.count += 1;
  return true;
}
function clientIp(req) {
  return String(req.headers['x-forwarded-for'] || req.socket?.remoteAddress || 'unknown').split(',')[0].trim();
}
function sendJson(socket, value) {
  if (socket.readyState === WebSocket.OPEN) socket.send(JSON.stringify(value));
}
function liveConfig(resumeHandle, voiceName = DEFAULT_VOICE) {
  return {
    responseModalities: ['AUDIO'],
    speechConfig: { voiceConfig: { prebuiltVoiceConfig: { voiceName } } },
    inputAudioTranscription: {},
    outputAudioTranscription: {},
    sessionResumption: resumeHandle ? { handle: resumeHandle } : {},
    systemInstruction: { parts: [{ text: SYSTEM_INSTRUCTION }] }
  };
}

function registerLiveVoice(app, httpServer) {
  app.post('/api/voice/token', async (req, res) => {
    try {
      if (!liveAi) return res.status(503).json({ error: 'خدمة الصوت غير مهيأة على الخادم.' });
      const ip = clientIp(req);
      if (!allowedByRateLimit(ip, 40, 10 * 60 * 1000)) return res.status(429).json({ error: 'محاولات كثيرة. انتظر قليلاً ثم حاول مجدداً.' });
      const requested = String(req.body?.model || MODELS[0]);
      if (!MODELS.includes(requested)) return res.status(400).json({ error: 'نموذج الصوت المطلوب غير معتمد.' });

      const config = liveConfig();
      const now = Date.now();
      const token = await liveAi.authTokens.create({
        config: {
          uses: 1,
          expireTime: new Date(now + 30 * 60 * 1000).toISOString(),
          newSessionExpireTime: new Date(now + 60 * 1000).toISOString(),
          liveConnectConstraints: {
            model: requested,
            config: { responseModalities: ['AUDIO'], sessionResumption: {} }
          }
        }
      });
      if (!token?.name) throw new Error('Gemini did not return an ephemeral token');
      res.set('Cache-Control', 'no-store');
      res.json({ token: token.name, model: requested, voice: DEFAULT_VOICE, expiresInSeconds: 1800 });
    } catch (error) {
      console.error('[Gemini Live] Token creation failed:', error?.message || error);
      res.status(502).json({ error: 'تعذر تهيئة اتصال Gemini Live حالياً. حاول مرة أخرى بعد قليل.' });
    }
  });

  const allowedOrigins = new Set([
    'https://aqari-ai-sy.github.io',
    'https://aqari-voice-preview.onrender.com',
    'https://aqari.sy',
    'https://www.aqari.sy',
    'https://localhost',
    'capacitor://localhost',
    'http://localhost',
    'http://localhost:8080',
    'http://127.0.0.1:8080'
  ]);
  const wss = new WebSocketServer({ noServer: true, maxPayload: 96 * 1024, perMessageDeflate: false });

  httpServer.on('upgrade', (request, socket, head) => {
    let pathname = '';
    try { pathname = new URL(request.url, 'http://localhost').pathname; } catch {}
    if (pathname !== '/api/voice/live') { socket.destroy(); return; }
    const origin = String(request.headers.origin || '');
    const isLocalOrigin = /^https?:\/\/(localhost|127\.0\.0\.1)(:\d+)?$/.test(origin);
    if (origin && !allowedOrigins.has(origin) && !isLocalOrigin) {
      socket.write('HTTP/1.1 403 Forbidden\r\nConnection: close\r\n\r\n');
      socket.destroy();
      return;
    }
    wss.handleUpgrade(request, socket, head, ws => wss.emit('connection', ws, request));
  });

  wss.on('connection', (client, request) => {
    if (!allowedByRateLimit(clientIp(request), 40, 10 * 60 * 1000)) {
      client.close(1008, 'Rate limit exceeded');
      return;
    }
    let session = null;
    let started = false;
    let closing = false;
    let selectedModel = '';
    let selectedVoice = DEFAULT_VOICE;
    const send = value => sendJson(client, value);

    async function connectGemini(requestedModel, resumeHandle, voiceName = DEFAULT_VOICE) {
      if (!liveAi) throw new Error('Live API key is not configured');
      const candidates = resumeHandle ? [requestedModel] : MODELS.slice(Math.max(0, MODELS.indexOf(requestedModel)));
      let lastError;
      for (const model of (candidates.length ? candidates : MODELS)) {
        if (closing || client.readyState !== WebSocket.OPEN) return;
        try {
          send({ type: 'connecting', model });
          const nextSession = await liveAi.live.connect({
            model,
            config: liveConfig(resumeHandle, voiceName),
            callbacks: {
              onmessage: message => send({ type: 'gemini', message }),
              onerror: error => {
                console.error('[Gemini Live] Upstream error:', error?.message || error);
                send({ type: 'upstream-error', message: 'انقطع اتصال Gemini الصوتي.' });
              },
              onclose: event => {
                if (!closing) send({ type: 'upstream-closed', code: event?.code || 0 });
              }
            }
          });
          if (closing || client.readyState !== WebSocket.OPEN) { try { nextSession.close(); } catch {} return; }
          session = nextSession;
          selectedModel = model;
          send({ type: 'ready', model });
          return;
        } catch (error) {
          lastError = error;
          console.error('[Gemini Live] Connection failed for', model, error?.message || error);
        }
      }
      throw lastError || new Error('No Live model could be connected');
    }

    client.on('message', async raw => {
      let message;
      try { message = JSON.parse(raw.toString()); }
      catch { send({ type: 'error', message: 'صيغة الرسالة غير صالحة.' }); return; }

      if (message.type === 'start') {
        if (started) return;
        started = true;
        const model = MODELS.includes(message.model) ? message.model : MODELS[0];
        selectedVoice = VOICE_NAMES.has(message.voice) ? message.voice : DEFAULT_VOICE;
        try { await connectGemini(model, message.resumeHandle || null, selectedVoice); }
        catch (error) {
          console.error('[Gemini Live] All upstream models failed:', error?.message || error);
          send({ type: 'error', message: 'لم نتمكن من فتح جلسة Gemini Live. تحقق من المفتاح والحصة ثم أعد المحاولة.' });
          client.close(1011, 'Gemini connection failed');
        }
        return;
      }

      if (!started || !session) return;
      try {
        if (message.type === 'audio' && typeof message.data === 'string' && message.data.length <= 48000) {
          session.sendRealtimeInput({ audio: { data: message.data, mimeType: 'audio/pcm;rate=16000' } });
        } else if (message.type === 'text' && typeof message.text === 'string') {
          session.sendRealtimeInput({ text: message.text.slice(0, 2000) });
        } else if (message.type === 'audio-end') {
          session.sendRealtimeInput({ audioStreamEnd: true });
        } else if (message.type === 'close') {
          closing = true;
          session.close();
          client.close(1000, 'Call ended');
        }
      } catch (error) {
        console.error('[Gemini Live] Relay error:', error?.message || error);
        send({ type: 'error', message: 'تعذر تمرير الصوت إلى Gemini.' });
      }
    });

    client.on('close', () => {
      closing = true;
      try { session?.close(); } catch {}
    });
    client.on('error', error => {
      console.error('[Gemini Live] Client socket error:', error?.message || error);
      closing = true;
      try { session?.close(); } catch {}
    });
  });

  return { wss };
}

module.exports = { registerLiveVoice };
