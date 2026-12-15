const { GoogleGenAI } = require('@google/genai');
const { WebSocketServer, WebSocket } = require('ws');
const crypto = require('crypto');
const { SYRIAN_REAL_ESTATE_LEGAL_INSTRUCTION } = require('./assistant-instructions');

const MODELS = ['gemini-3.8-live', 'gemini-3.1-flash-live-preview', 'gemini-2.5-flash-native-audio-preview-12-2025'];
const DEFAULT_VOICE = 'Aoede';
const VOICE_NAMES = new Set(["Zephyr","Puck","Charon","Kore","Fenrir","Leda","Orus","Aoede","Callirrhoe","Autonoe","Enceladus","Iapetus","Umbriel","Algieba","Despina","Erinome","Algenib","Rasalgethi","Laomedeia","Achernar","Alnilam","Schedar","Gacrux","Pulcherrima","Achird","Zubenelgenubi","Vindemiatrix","Sadachbia","Sadaltager","Sulafat"]);
const SYSTEM_INSTRUCTION = SYRIAN_REAL_ESTATE_LEGAL_INSTRUCTION + '\n\nتعليمات صارمة للمحادثة الصوتية: افهم كلام المستخدم على أنه العربية باللهجة السورية، واجعل العربية هي اللغة الأساسية للتعرّف على صوته وتفسيره. لا تحوّل الكلام العربي إلى يابانية أو صينية أو إسبانية أو أي لغة أخرى. تحدث بالعربية السورية الطبيعية فقط. استخدم الحروف العربية حصراً في الكلام المنطوق والنص المفرغ؛ لا تخلط كلمات أو مقاطع إنجليزية، ولا تكتب اسم العلامة بالحروف اللاتينية. قل «عقاري» أو «عقاري آي آي» عند الحاجة. اجعل الجمل طبيعية ومتصلة وواضحة، ولا تكرر الكلمات أو المقاطع، ولا تبدأ بتهجئة اسم التطبيق. لا تبدأ كل جلسة أو رد بتعريف عن نفسك، ولا تكرر عبارة «أنا مستشارك العقاري السوري من عقاري». إذا حيّاك المستخدم فرد بتحية قصيرة فقط، وإذا سألك «كيفك؟» فأجب طبيعياً وباختصار. عرّف عن نفسك واختصاصك فقط إذا سُئلت مباشرةً عن هويتك أو وظيفتك. تعامل مع الحوار كسياق متصل ولا تكرر المقدمة في كل دور. استمع للمستخدم واسمح له بالمقاطعة وتوقف فوراً عند مقاطعته. لا تدّع تنفيذ أي إجراء خارج المحادثة.';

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
    inputAudioTranscription: { languageCodes: ['ar'] },
    outputAudioTranscription: {},
    sessionResumption: resumeHandle ? { handle: resumeHandle } : {},
    systemInstruction: { parts: [{ text: SYSTEM_INSTRUCTION }] }
  };
}

function registerLiveVoice(app, httpServer) {
  const allowedOrigins = new Set([
    'https://aqari-ai-sy.github.io','https://aqari-voice-preview.onrender.com',
    'https://aqari.sy','https://www.aqari.sy','https://localhost','capacitor://localhost',
    'http://localhost','http://localhost:8080','http://127.0.0.1:8080'
  ]);
  const tickets = new Map();
  app.post('/api/voice/ticket', (req, res) => {
    const origin = String(req.headers.origin || '');
    if (!origin || !allowedOrigins.has(origin)) return res.status(403).json({ error: 'مصدر الاتصال غير معتمد.' });
    const ip = clientIp(req);
    if (!allowedByRateLimit('voice-ticket:' + ip, 10, 10 * 60 * 1000)) return res.status(429).json({ error: 'طلبات اتصال كثيرة. انتظر قليلاً.' });
    if (tickets.size > 2000) for (const [key, value] of tickets) if (value.expiresAt < Date.now()) tickets.delete(key);
    const ticket = crypto.randomBytes(32).toString('base64url');
    tickets.set(ticket, { origin, ip, expiresAt: Date.now() + 60 * 1000 });
    res.set('Cache-Control', 'no-store');
    res.json({ ticket, expiresInSeconds: 60 });
  });

  const wss = new WebSocketServer({ noServer: true, maxPayload: 96 * 1024, perMessageDeflate: false });

  httpServer.on('upgrade', (request, socket, head) => {
    let pathname = '';
    try { pathname = new URL(request.url, 'http://localhost').pathname; } catch {}
    if (pathname !== '/api/voice/live') { socket.destroy(); return; }
    const origin = String(request.headers.origin || '');
    const url = new URL(request.url, 'http://localhost');
    const ticket = String(url.searchParams.get('ticket') || '');
    const ticketData = tickets.get(ticket);
    if (!origin || !allowedOrigins.has(origin) || !ticketData || ticketData.expiresAt < Date.now() || ticketData.origin !== origin || ticketData.ip !== clientIp(request)) {
      if (ticket) tickets.delete(ticket);
      socket.write('HTTP/1.1 403 Forbidden\r\nConnection: close\r\n\r\n');
      socket.destroy();
      return;
    }
    tickets.delete(ticket);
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
