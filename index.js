if (process.env.DEMO_BUSINESS_CODE) {
  require('./demo-preview-server');
} else {
const express = require('express');
const http = require('http');
const { registerLiveVoice } = require('./voice-live');
const cors = require('cors');
const { GoogleGenAI } = require('@google/genai');
const bcrypt = require('bcryptjs');
const axios = require('axios');
const { Pool } = require('pg');
const crypto = require('crypto');
const { SYRIAN_REAL_ESTATE_LEGAL_INSTRUCTION } = require('./assistant-instructions');
require('dotenv').config();

const app = express();
// Browser access is restricted to approved first-party origins.
const ALLOWED_ORIGINS = new Set([
  'https://aqari-ai-sy.github.io','https://aqari-voice-preview.onrender.com',
  'https://aqari.sy','https://www.aqari.sy','https://localhost','capacitor://localhost',
  'http://localhost','http://localhost:8080','http://127.0.0.1:8080'
]);
app.use(cors({
  origin: (origin, callback) => callback(null, !origin || ALLOWED_ORIGINS.has(origin)),
  methods: ['GET', 'POST', 'OPTIONS'],
  allowedHeaders: ['Content-Type', 'Authorization'],
  maxAge: 600
}));
app.use(express.json({ limit: '12mb' }));

// تأكد من وجود المفاتيح
if (!process.env.GEMINI_API_KEY) { console.error('❌ GEMINI_API_KEY مفقود'); process.exit(1); }
if (!process.env.DATABASE_URL) { console.error('❌ DATABASE_URL مفقود'); process.exit(1); }

// إعداد عميل Gemini
const ai = new GoogleGenAI({ apiKey: process.env.GEMINI_API_KEY });

// Signed, expiring account tokens for private chat-session endpoints.
const TOKEN_SECRET = process.env.SESSION_SECRET || process.env.DATABASE_URL;
function issueToken(phone) {
  const payload = Buffer.from(JSON.stringify({ phone, exp: Date.now() + 30 * 24 * 60 * 60 * 1000 })).toString('base64url');
  const signature = crypto.createHmac('sha256', TOKEN_SECRET).update(payload).digest('base64url');
  return payload + '.' + signature;
}
function requireSession(req, res, next) {
  const header = req.headers.authorization || '';
  const token = header.startsWith('Bearer ') ? header.slice(7) : '';
  const parts = token.split('.');
  if (parts.length !== 2) return res.status(401).json({ error: 'سجّل الدخول لمتابعة هذه العملية' });
  const expected = crypto.createHmac('sha256', TOKEN_SECRET).update(parts[0]).digest();
  let supplied;
  try { supplied = Buffer.from(parts[1], 'base64url'); } catch { return res.status(401).json({ error: 'جلسة غير صالحة' }); }
  if (expected.length !== supplied.length || !crypto.timingSafeEqual(expected, supplied)) return res.status(401).json({ error: 'جلسة غير صالحة' });
  try {
    const payload = JSON.parse(Buffer.from(parts[0], 'base64url').toString('utf8'));
    if (!payload.phone || !payload.exp || payload.exp < Date.now()) return res.status(401).json({ error: 'انتهت الجلسة، سجّل الدخول مجدداً' });
    req.authPhone = payload.phone;
    next();
  } catch { return res.status(401).json({ error: 'جلسة غير صالحة' }); }
}
function requireOwnPhone(req, res) {
  if (!req.body.phone || req.body.phone !== req.authPhone) {
    res.status(403).json({ error: 'غير مصرح بالوصول إلى هذه المحادثات' });
    return false;
  }
  return true;
}

function optionalSession(req, res, next) {
  const header = req.headers.authorization || '', token = header.startsWith('Bearer ') ? header.slice(7) : '';
  if (!token) {
    if (req.body?.phone) return res.status(401).json({ error: 'سجّل الدخول قبل إرسال رقم الحساب' });
    return next();
  }
  const parts = token.split('.');
  if (parts.length !== 2) return res.status(401).json({ error: 'جلسة غير صالحة' });
  const expected = crypto.createHmac('sha256', TOKEN_SECRET).update(parts[0]).digest();
  let supplied;
  try { supplied = Buffer.from(parts[1], 'base64url'); } catch { return res.status(401).json({ error: 'جلسة غير صالحة' }); }
  if (expected.length !== supplied.length || !crypto.timingSafeEqual(expected, supplied)) return res.status(401).json({ error: 'جلسة غير صالحة' });
  try {
    const payload = JSON.parse(Buffer.from(parts[0], 'base64url').toString('utf8'));
    if (!payload.phone || !payload.exp || payload.exp < Date.now()) return res.status(401).json({ error: 'انتهت الجلسة، سجّل الدخول مجدداً' });
    req.authPhone = payload.phone;
    if (req.body?.phone && req.body.phone !== req.authPhone) return res.status(403).json({ error: 'رقم الحساب لا يطابق الجلسة المسجلة' });
    next();
  } catch { return res.status(401).json({ error: 'جلسة غير صالحة' }); }
}

const requestBuckets = new Map();
function allowedByRateLimit(key, max, windowMs) {
  const now = Date.now();
  for (const [k, v] of requestBuckets) if (now - v.startedAt > windowMs * 2) requestBuckets.delete(k);
  const entry = requestBuckets.get(key);
  if (!entry || now - entry.startedAt >= windowMs) { requestBuckets.set(key, { startedAt: now, count: 1 }); return true; }
  if (entry.count >= max) return false;
  entry.count++;
  return true;
}
function requestIp(req) {
  return String(req.headers['x-forwarded-for'] || req.socket?.remoteAddress || 'unknown').split(',').pop().trim();
}
function normalizeOtpCode(value) {
  return String(value ?? '').trim()
    .replace(/[٠-٩۰-۹]/g, digit => {
      const code = digit.charCodeAt(0);
      return String(code >= 0x06F0 ? code - 0x06F0 : code - 0x0660);
    })
    .replace(/\s+/g, '');
}


// Stable Gemini models. Live Voice models are configured separately in voice-live.js.
const MODEL_TEXT = 'gemini-3.5-flash-lite';
const MODEL_IMAGE = 'gemini-3.5-flash';
const MODEL_TEXT_FALLBACKS = ['gemini-3.1-flash-lite', 'gemini-3.5-flash'];
const MODEL_MEDIA_FALLBACKS = ['gemini-3.5-flash-lite', 'gemini-3.1-flash-lite'];
const CHAT_MODEL_TIMEOUT_MS = 45000;
const CHAT_MODEL_COOLDOWN_MS = 30000;
const chatModelCooldowns = new Map();

function geminiHttpStatus(error) {
  const direct = Number(error?.status || error?.statusCode || error?.code);
  if (direct >= 400 && direct <= 599) return direct;
  const message = String(error?.message || error || '');
  if (/429|RESOURCE_EXHAUSTED|quota/i.test(message)) return 429;
  if (/503|UNAVAILABLE|high demand|overload|temporar/i.test(message)) return 503;
  if (/504|DEADLINE_EXCEEDED|timed? ?out|timeout/i.test(message)) return 504;
  if (/500|INTERNAL/i.test(message)) return 500;
  if (/529|overloaded/i.test(message)) return 529;
  return 502;
}

function isRetryableGeminiError(error) {
  return [408, 429, 500, 502, 503, 504, 529].includes(geminiHttpStatus(error));
}

const wait = ms => new Promise(resolve => setTimeout(resolve, ms));

async function generateContentWithRetries(model, contents, config, attempts = 3) {
  let lastError;
  for (let attempt = 0; attempt < attempts; attempt++) {
    try {
      return await ai.models.generateContent({ model, contents, config });
    } catch (error) {
      lastError = error;
      if (!isRetryableGeminiError(error) || attempt === attempts - 1) throw error;
      const delay = Math.min(4000, 700 * (2 ** attempt)) + Math.floor(Math.random() * 350);
      console.warn(`[Gemini] ${model} failed (HTTP ${geminiHttpStatus(error)}); retry ${attempt + 1}/${attempts - 1} in ${delay}ms.`);
      await wait(delay);
    }
  }
  throw lastError;
}

async function generateContentResilient(model, fallbackModel, contents, config) {
  try {
    return await generateContentWithRetries(model, contents, config, 3);
  } catch (primaryError) {
    if (!fallbackModel || fallbackModel === model || !isRetryableGeminiError(primaryError)) throw primaryError;
    console.warn(`[Gemini] Primary model ${model} unavailable (HTTP ${geminiHttpStatus(primaryError)}); switching to ${fallbackModel}.`);
    return await generateContentWithRetries(fallbackModel, contents, config, 2);
  }
}

// Chat-only router: one bounded attempt per model, short per-model deadline,
// and temporary cooldowns for models that are returning overload/quota errors.
async function generateChatContentRouted(primaryModel, fallbackModels, contents, config, requestKind) {
  const candidates = [...new Set([primaryModel, ...fallbackModels].filter(Boolean))];
  const now = Date.now();
  const available = candidates.filter(model => (chatModelCooldowns.get(model) || 0) <= now);
  const queue = available.length ? available : candidates.slice(0, 1);
  let lastError;

  for (const model of queue) {
    const startedAt = Date.now();
    try {
      const response = await ai.models.generateContent({
        model,
        contents,
        config: {
          ...config,
          httpOptions: {
            timeout: CHAT_MODEL_TIMEOUT_MS,
            retryOptions: { attempts: 1 }
          }
        }
      });
      chatModelCooldowns.delete(model);
      console.info(`[Chat] Gemini model=${model} kind=${requestKind} outcome=success duration_ms=${Date.now() - startedAt}`);
      return response;
    } catch (error) {
      lastError = error;
      const status = geminiHttpStatus(error);
      const duration = Date.now() - startedAt;
      console.warn(`[Chat] Gemini model=${model} kind=${requestKind} outcome=error status=${status} duration_ms=${duration}`);

      if (!isRetryableGeminiError(error)) throw error;
      chatModelCooldowns.set(model, Date.now() + CHAT_MODEL_COOLDOWN_MS);
    }
  }

  throw lastError || new Error('No Gemini chat model is currently available');
}

function sendGeminiError(res, error, fallbackMessage) {
  const status = geminiHttpStatus(error);
  const message = status === 429
    ? 'خدمة الذكاء الاصطناعي مزدحمة أو وصلت إلى حد الاستخدام المؤقت. انتظر قليلاً ثم حاول مجدداً.'
    : status === 503
      ? 'خدمة الذكاء الاصطناعي تحت ضغط مؤقت. حاول مجدداً بعد قليل.'
      : status === 504
        ? 'تأخر رد خدمة الذكاء الاصطناعي. حاول مجدداً.'
        : fallbackMessage;
  return res.status(status).json({ error: message });
}

const pool = new Pool({
  connectionString: process.env.DATABASE_URL,
  ssl: { rejectUnauthorized: false },
  max: 5,
  idleTimeoutMillis: 30000,
  connectionTimeoutMillis: 10000,
});

// Dedicated database for the demo marketplace; never falls back to production DATABASE_URL.
const demoPool = process.env.DEMO_DATABASE_URL ? new Pool({ connectionString: process.env.DEMO_DATABASE_URL, ssl: { rejectUnauthorized: false }, max: 5, idleTimeoutMillis: 30000, connectionTimeoutMillis: 10000 }) : null;
if (!demoPool) console.error('❌ DEMO_DATABASE_URL is missing; demo marketplace APIs will be unavailable');


pool.query('SELECT NOW()')
  .then(() => console.log('✅ تم الاتصال بقاعدة البيانات بنجاح'))
  .catch(err => console.error('❌ فشل الاتصال بقاعدة البيانات:', err.message));

pool.on('error', (err) => console.error('❌ خطأ في اتصال قاعدة البيانات:', err));

// OTP challenges must survive Render restarts and instance recycling.
const otpTableReady = pool.query(`
  CREATE TABLE IF NOT EXISTS otp_challenges (
    verification_id TEXT PRIMARY KEY,
    phone TEXT NOT NULL,
    purpose TEXT NOT NULL CHECK (purpose IN ('register','password_reset','phone_change')),
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
  )
`).then(() => console.log('✅ OTP challenge storage ready'))
  .catch(error => {
    console.error('❌ OTP challenge storage initialization failed:', error.message);
    throw error;
  });


// Isolated tables for the Render demo marketplace. No production users or tables are modified.
const demoMarketTablesReady = (async () => {
  if (!demoPool) throw new Error('DEMO_DATABASE_URL is required');
  await demoPool.query('CREATE SCHEMA IF NOT EXISTS aqari_demo');
  await demoPool.query(`CREATE TABLE IF NOT EXISTS aqari_demo.demo_users (
    phone TEXT PRIMARY KEY, name TEXT NOT NULL, password_hash TEXT NOT NULL,
    account_type TEXT NOT NULL DEFAULT 'personal' CHECK (account_type IN ('personal','business')),
    business_verified BOOLEAN NOT NULL DEFAULT FALSE, created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
  )`);
  await demoPool.query(`CREATE TABLE IF NOT EXISTS aqari_demo.demo_properties (
    id BIGSERIAL PRIMARY KEY,
    owner_phone TEXT NOT NULL REFERENCES aqari_demo.demo_users(phone) ON DELETE CASCADE,
    property_type TEXT NOT NULL CHECK (property_type IN ('apartment','shop','land_build','land_agri','office')),
    deal_type TEXT NOT NULL CHECK (deal_type IN ('sale','rent')),
    address TEXT NOT NULL, city TEXT NOT NULL, floor TEXT NOT NULL DEFAULT '',
    rooms TEXT NOT NULL DEFAULT '', area TEXT NOT NULL DEFAULT '', finish TEXT NOT NULL DEFAULT '',
    deed TEXT NOT NULL DEFAULT '', price NUMERIC(16,2) NOT NULL CHECK (price > 0),
    contact_phone TEXT NOT NULL, details TEXT NOT NULL DEFAULT '',
    images JSONB NOT NULL DEFAULT '[]'::jsonb, created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
  )`);
  await demoPool.query('CREATE INDEX IF NOT EXISTS demo_properties_filter_idx ON aqari_demo.demo_properties (deal_type, property_type, city, created_at DESC)');
  await demoPool.query(`CREATE TABLE IF NOT EXISTS aqari_demo.demo_chat_sessions (
    id TEXT PRIMARY KEY, user_phone TEXT NOT NULL REFERENCES aqari_demo.demo_users(phone) ON DELETE CASCADE,
    title TEXT NOT NULL DEFAULT 'محادثة جديدة', history JSONB NOT NULL DEFAULT '[]'::jsonb,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
  )`);

  console.log('✅ Demo marketplace schema ready');
})().catch(error => { console.error('❌ Demo marketplace schema error:', error.message); throw error; });

// Popup campaigns are managed from the private admin panel and stored in PostgreSQL.
const popupTableReady = pool.query(`
  CREATE TABLE IF NOT EXISTS site_popups (
    id BIGSERIAL PRIMARY KEY,
    title VARCHAR(140) NOT NULL,
    message TEXT NOT NULL DEFAULT '',
    image_url TEXT NOT NULL DEFAULT '',
    button_text VARCHAR(60) NOT NULL DEFAULT '',
    target_url TEXT NOT NULL DEFAULT '',
    page_scope VARCHAR(30) NOT NULL DEFAULT 'all',
    delay_seconds INTEGER NOT NULL DEFAULT 2 CHECK (delay_seconds BETWEEN 0 AND 120),
    duration_seconds INTEGER NOT NULL DEFAULT 10 CHECK (duration_seconds BETWEEN 1 AND 300),
    repeat_interval_seconds INTEGER NOT NULL DEFAULT 20 CHECK (repeat_interval_seconds BETWEEN 5 AND 3600),
    frequency VARCHAR(24) NOT NULL DEFAULT 'once_per_session'
      CHECK (frequency IN ('every_visit','once_per_session','once_per_day')),
    active BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
  )
`).then(async () => {
    await pool.query('ALTER TABLE site_popups ADD COLUMN IF NOT EXISTS duration_seconds INTEGER NOT NULL DEFAULT 10 CHECK (duration_seconds BETWEEN 1 AND 300)');
    await pool.query('ALTER TABLE site_popups ADD COLUMN IF NOT EXISTS repeat_interval_seconds INTEGER NOT NULL DEFAULT 20 CHECK (repeat_interval_seconds BETWEEN 5 AND 3600)');
    console.log('✅ Popup campaign storage ready');
  })
  .catch(error => {
    console.error('❌ Popup campaign storage initialization failed:', error.message);
    throw error;
  });

// دالة مساعدة لتحويل الصور من Base64 لـ Part
function base64ToGenerativePart(base64String, mimeType) {
  const raw = String(base64String || '');
  const match = raw.match(/^data:([^,]+),([\\s\\S]+)$/i);
  const headerMime = match ? match[1].split(';')[0] : null;
  const data = match ? match[2] : (raw.includes(',') ? raw.slice(raw.indexOf(',') + 1) : raw);
  // Providers expect the media type, not MediaRecorder codec parameters.
  const cleanMime = String(mimeType || headerMime || 'image/jpeg').split(';')[0].trim();
  return { inlineData: { data, mimeType: cleanMime } };
}

// A lightweight landing response makes service availability clear in a browser.
app.use((req,res,next)=>{if(/^\/(?:index\.js|package(?:-lock)?\.json|_private|database|\.git)(?:\/|$)/i.test(req.path))return res.sendStatus(404);next();});
app.use(require('express').static(__dirname,{index:'index.html',dotfiles:'deny'}));
app.get('/', (_req, res) => {
  res.json({ service: 'Aqari AI API', status: 'online', health: '/health' });
});

app.get('/health', (_req, res) => {
  res.set('Cache-Control', 'no-store');
  res.json({ status: 'ok', service: 'aqari-backend', timestamp: new Date().toISOString() });
});

app.post('/api/chat', optionalSession, async (req, res) => {
  try {
    const { message, image, audio, audioMimeType, history } = req.body;
    const ip = requestIp(req);
    if (!allowedByRateLimit('chat-ip:' + ip, 18, 10 * 60 * 1000) || (req.authPhone && !allowedByRateLimit('chat-user:' + req.authPhone, 30, 10 * 60 * 1000))) return res.status(429).json({ error: 'وصلت للحد المؤقت للمحادثات. انتظر قليلاً ثم حاول مجدداً.' });
    if (!message && !image && !audio) return res.status(400).json({ error: 'الرسالة فاضية' });

    // Return the official Android app link deterministically in both the website and native app.
    const normalizedQuestion = String(message || '')
      .toLowerCase()
      .replace(/[أإآ]/g, 'ا')
      .replace(/[ىي]/g, 'ي')
      .replace(/\s+/g, ' ');
    // Deterministic jurisdiction gate: do not rely on the model to obey the prompt.
    const legalRealEstateTopic = /(?:قانون|قوانين|تشريع|نظام|حقوق|ملكي|تسجيل|طابو|عقار|عقارات|عقاري|ايجار|إيجار|استئجار|بيع|شراء|رهن|فراغ|بناء|ترخيص|ارث|ميراث|عقد|مستأجر|مالك|ملكية)/i.test(normalizedQuestion);
    const nonSyrianJurisdiction = /(?:السعودي|السعودية|المملكة العربية السعودية|بنغلاديش|الاردن|الأردن|مصر|المصري|تركيا|التركي|الامارات|الإمارات|لبنان|العراق|الكويت|قطر|البحرين|عمان|سلطنة عمان|اليمن|ليبيا|تونس|الجزائر|المغرب|السودان|فلسطين|امريكا|أمريكا|الولايات المتحدة|بريطانيا|المملكة المتحدة|فرنسا|المانيا|ألمانيا|كندا|استراليا|أستراليا|الهند|باكستان|بنغلادش|المريخ|المريخي|كوكب المريخ|القمر|زحل)/i.test(normalizedQuestion);
    if (legalRealEstateTopic && nonSyrianJurisdiction) {
      return res.json({
        reply: 'أنا مستشارك القانوني العقاري المتخصص بالقوانين السورية فقط، وما بقدّم استشارات أو معلومات عن قوانين العقارات في دول أخرى.'
      });
    }

    const mentionsApp = /(?:عقاري\s*ai|aqari\s*ai|التطبيق|تطبيق|ابلكيشن|اندرويد|android|apk)/i.test(normalizedQuestion);
    const asksForDownload = /(?:تحميل|تنزيل|حمل|نزل|رابط|لينك|download|apk|من وين|وين)/i.test(normalizedQuestion);
    if (mentionsApp && asksForDownload) {
      return res.json({
        reply: 'تطبيق عقاري AI متاح حالياً لأجهزة Android فقط.\n\n📲 رابط التحميل المباشر:\nhttps://www.mediafire.com/file/mrti06dwrntjdho/Aqari%20AI%201.0.0.apk\n\nملاحظة: هذا ملف APK لأجهزة Android، ولا يتوفر إصدار iPhone حالياً.'
      });
    }

    let userName = null;
    if (req.authPhone) {
      const result = await pool.query('SELECT name FROM users WHERE phone = $1', [req.authPhone]);
      if (result.rows.length > 0 && result.rows[0].name) userName = result.rows[0].name;
    }

    const userNameLine = userName
      ? `\n\nمعلومة مهمة: اسم المستخدم الذي يتحدث معك الآن هو "${userName}". خاطبه باسمه بشكل طبيعي وودود.`
      : `\n\nمعلومة: المستخدم يتحدث معك بدون تسجيل دخول، فلا تعرف اسمه.`;

    const systemInstruction = SYRIAN_REAL_ESTATE_LEGAL_INSTRUCTION + userNameLine;

    // تجهيز المحتوى (Contents)
    const contents = [];
    
    // إضافة السجل (History)
    if (history && Array.isArray(history)) {
      history.slice(-20).forEach(msg => {
        contents.push({ role: msg.role === 'assistant' ? 'model' : 'user', parts: [{ text: msg.text }] });
      });
    }

    // إضافة الرسالة الحالية
    const currentParts = [];
    if (message) currentParts.push({ text: message });
    if (image) currentParts.push(base64ToGenerativePart(image));
    if (audio) currentParts.push(base64ToGenerativePart(audio, audioMimeType || 'audio/mp4'));
    if (currentParts.length === 0) currentParts.push({ text: "حلّل المرفق وأجب عن المستخدم." });

    contents.push({ role: 'user', parts: currentParts });

    // Route text and media requests independently; fallback models support the same input modalities.
    const isMediaRequest = Boolean(image || audio);
    const selectedModel = isMediaRequest ? MODEL_IMAGE : MODEL_TEXT;
    const fallbackModels = isMediaRequest ? MODEL_MEDIA_FALLBACKS : MODEL_TEXT_FALLBACKS;
    const requestKind = audio ? 'audio' : image ? 'image' : 'text';
    console.info(`[Chat] Gemini routing started kind=${requestKind} primary=${selectedModel} fallbacks=${fallbackModels.length}`);

    const generationConfig = {
      systemInstruction: systemInstruction,
      temperature: 0.7,
      maxOutputTokens: 1000,
    };

    const response = await generateChatContentRouted(selectedModel, fallbackModels, contents, generationConfig, requestKind);

    const reply = response.text || 'ما وصلني جواب';
    res.json({ reply });

  } catch (error) {
    console.error('Chat Error:', error?.message || error);
    sendGeminiError(res, error, 'حدث خطأ أثناء الاتصال بخدمة الذكاء الاصطناعي.');
  }
});

app.post('/api/generate-ad', async (req, res) => {
  const { area, specs, price } = req.body;
  if (!area || !specs) return res.status(400).json({ error: 'المنطقة والمواصفات مطلوبة' });

  try {
    const prompt = `أنت خبير تسويق عقاري سوري. اكتب 3 نسخ إعلانية احترافية ومختلفة الأسلوب لعقار بالمواصفات التالية:
- المنطقة: ${area}
- المواصفات: ${specs}
- السعر: ${price || 'غير محدد'}

الشروط:
- كل نسخة بين 40 و70 كلمة.
- استخدم إيموجي مناسبة.
- النسخة الأولى: رسمية احترافية.
- النسخة الثانية: ودية جذابة.
- النسخة الثالثة: مختصرة سريعة (مناسبة للستوري).
- افصل بين النسخ بـ "====" فقط في سطر منفصل.
- اكتب باللهجة السورية البيضاء الواضحة.
- لا تذكر أرقام دعم أو روابط في النسخ.`;

    const response = await generateContentResilient(MODEL_TEXT, MODEL_IMAGE, prompt);

    const text = response.text || '';
    const ads = text.split('====').map(a => a.trim()).filter(Boolean);
    res.json({ success: true, ads });
  } catch (e) {
    console.error('Generate Ad Error:', e?.message || e);
    sendGeminiError(res, e, 'فشل التوليد، جرب مرة تانية');
  }
});

app.post('/api/generate-contract', async (req, res) => {
  const type = String(req.body?.type || '').trim();
  const details = String(req.body?.details || '').trim();
  if (!type) return res.status(400).json({ error: 'يرجى اختيار نوع العقد' });

  try {
    const userDetails = details || 'لم يقدّم المستخدم تفاصيل إضافية. أنشئ نموذجاً عاماً ولا تفترض أسماء أو مبالغ أو تواريخ أو بيانات عقارية حقيقية.';
    const prompt = `أنت مساعد قانوني متخصص في صياغة مسودات استرشادية للعقارات في سوريا. اكتب مسودة "${type}" عربية واضحة وقابلة للتعبئة.

المعلومات المقدمة:
${userDetails}

تعليمات الصياغة:
- ابدأ بعنوان واضح يطابق نوع العقد.
- إذا لم تتوفر بيانات الأطراف، استخدم خانات فارغة مثل: الاسم الكامل: ................ ورقم الهوية: ................ والعنوان: ................
- لا تخترع أسماء أو أرقام هويات أو مبالغ أو تواريخ أو أوصاف عقارات.
- أدرج خانات قابلة للتعبئة للعقار وموقعه ومساحته ووصفه والوثائق المتصلة به.
- أدرج البنود الأساسية المناسبة لنوع العقد، مثل المدة والقيمة وطريقة الدفع والتسليم والالتزامات والفسخ وحل النزاعات، واترك غير المعروف فارغاً.
- إذا لم تتوفر شروط خاصة، اكتب البنود الأساسية بصيغة عامة واترك التفاصيل لتعبئتها لاحقاً.
- رقّم البنود واستخدم لغة قانونية عربية فصحى واضحة.
- اختم بتنويه واضح: "هذه مسودة استرشادية ولا تغني عن مراجعة محامٍ سوري مختص والتحقق من الملكية والوثائق قبل التوقيع".
- لا تذكر أرقام قوانين أو سنوات إصدارها، ولا تذكر أرقام دعم أو روابط داخل العقد.`;

    const response = await generateContentResilient(MODEL_TEXT, MODEL_IMAGE, prompt);

    const contract = response.text || '';
    if (!contract.trim()) return res.status(502).json({ error: 'لم يتمكن المساعد من إعداد المسودة، حاول مرة أخرى' });
    res.json({ success: true, contract });
  } catch (e) {
    console.error('Generate Contract Error:', e?.message || e);
    sendGeminiError(res, e, 'تعذر توليد المسودة حالياً. تحقق من اتصال الخدمة وحاول مجدداً.');
  }
});

app.post('/api/send-otp', async (req, res) => {
  const phone = String(req.body?.phone || '').trim(), purpose = String(req.body?.purpose || 'register');
  if (!/^\+?[0-9]{8,16}$/.test(phone)) return res.status(400).json({ error: 'رقم الهاتف غير صالح' });
  if (!['register','password_reset','phone_change'].includes(purpose)) return res.status(400).json({ error: 'نوع التحقق غير صالح' });
  const ip = requestIp(req);
  if (!allowedByRateLimit('otp-ip:' + ip, 5, 15 * 60 * 1000) || !allowedByRateLimit('otp-phone:' + phone, 3, 15 * 60 * 1000)) return res.status(429).json({ error: 'طلبات تحقق كثيرة. انتظر قليلاً ثم حاول مجدداً.' });
  try {
    if (purpose === 'password_reset') {
      const account = await demoPool.query('SELECT 1 FROM users WHERE phone = $1 LIMIT 1', [phone]);
      if (!account.rows.length) return res.status(404).json({ error: 'هذا الرقم غير مسجل في عقاري AI' });
    }
    if (purpose === 'register') {
      const account = await demoPool.query('SELECT 1 FROM users WHERE phone = $1 LIMIT 1', [phone]);
      if (account.rows.length) return res.status(409).json({ error: 'هذا الرقم مسجل مسبقاً' });
    }
    const response = await axios.post('https://otprun.com/v1/verifications', { to: phone }, {
      headers: { 'Authorization': `Bearer ${process.env.OTP_RUN_API_KEY}`, 'Content-Type': 'application/json' }, timeout: 12000
    });
    const verificationId = String(response.data?.id || '');
    if (!verificationId) throw new Error('OTP provider did not return a verification ID');
    await otpTableReady;
    await demoPool.query('DELETE FROM otp_challenges WHERE expires_at < NOW()');
    await demoPool.query(
      'INSERT INTO otp_challenges (verification_id, phone, purpose, expires_at) VALUES ($1, $2, $3, $4)',
      [verificationId, phone, purpose, new Date(Date.now() + 5 * 60 * 1000)]
    );
    res.set('Cache-Control', 'no-store');
    res.json({ success: true, verificationId });
  } catch (error) {
    console.error('OTP Send Error:', error.response?.data || error.message);
    res.status(502).json({ error: 'فشل إرسال رمز التحقق. تأكد من الرقم.' });
  }
});

async function verifyOtpChallenge(verificationId, phone, purpose, code) {
  const id = String(verificationId || '');
  const normalizedCode = normalizeOtpCode(code);
  if (!id || !normalizedCode) return false;

  await otpTableReady;
  const result = await demoPool.query(
    'SELECT phone, purpose, expires_at FROM otp_challenges WHERE verification_id = $1 LIMIT 1',
    [id]
  );
  const challenge = result.rows[0];
  if (!challenge) return false;
  if (new Date(challenge.expires_at).getTime() < Date.now()) {
    await demoPool.query('DELETE FROM otp_challenges WHERE verification_id = $1', [id]);
    return false;
  }
  if (challenge.phone !== phone || challenge.purpose !== purpose) return false;

  const response = await axios.post(`https://otprun.com/v1/verifications/${encodeURIComponent(id)}/check`, { code: normalizedCode }, {
    headers: { 'Authorization': `Bearer ${process.env.OTP_RUN_API_KEY}`, 'Content-Type': 'application/json' }, timeout: 12000
  });
  if (response.data?.status !== 'verified') return false;
  await demoPool.query('DELETE FROM otp_challenges WHERE verification_id = $1', [id]);
  return true;
}

app.post('/api/register', async (req, res) => {
  const { phone, verificationId, code, password, name } = req.body;
  if (!phone || !code || !password) return res.status(400).json({ error: 'البيانات ناقصة' });
  if (!name || !name.trim()) return res.status(400).json({ error: 'الاسم مطلوب' });

  try {
    if (!await verifyOtpChallenge(verificationId, phone, 'register', code)) return res.status(400).json({ error: 'رمز التحقق غير صحيح أو منتهي الصلاحية' });

    const checkUser = await demoPool.query('SELECT * FROM users WHERE phone = $1', [phone]);
    if (checkUser.rows.length > 0) return res.status(400).json({ error: 'هذا الرقم مسجل مسبقاً' });

    const hashedPassword = await bcrypt.hash(password, 10);
    await demoPool.query(
      'INSERT INTO users (phone, name, password_hash) VALUES ($1, $2, $3)',
      [phone, name.trim(), hashedPassword]
    );

    res.json({ success: true, message: 'تم إنشاء الحساب بنجاح', phone, name: name.trim(), token: issueToken(phone) });
  } catch (error) {
    console.error('Register Error:', error.response?.data || error.message);
    res.status(500).json({ error: 'حدث خطأ أثناء إنشاء الحساب. قد يكون الرمز خاطئاً.' });
  }
});

app.post('/api/login', async (req, res) => {
  const { phone, password } = req.body;
  const ip = requestIp(req);
  if (!allowedByRateLimit('login-ip:' + ip, 10, 15 * 60 * 1000) || !allowedByRateLimit('login-phone:' + String(phone || ''), 8, 15 * 60 * 1000)) return res.status(429).json({ error: 'محاولات تسجيل دخول كثيرة. انتظر قليلاً ثم حاول مجدداً.' });
  try {
    const result = await demoPool.query('SELECT * FROM users WHERE phone = $1', [phone]);
    const user = result.rows[0];

    if (!user) return res.status(404).json({ error: 'هذا الرقم غير مسجل في عقاري AI' });
    const match = await bcrypt.compare(password, user.password_hash);
    if (!match) return res.status(400).json({ error: 'رقم الهاتف أو كلمة المرور غير صحيحة' });

    res.json({ success: true, message: 'تم تسجيل الدخول', phone: user.phone, name: user.name || null, token: issueToken(user.phone) });
  } catch (error) {
    console.error('Login Error:', error);
    res.status(500).json({ error: 'حدث خطأ بالسيرفر' });
  }
});


function toDemoProperty(row) {
  return { id:row.id, property_type:row.property_type, deal_type:row.deal_type, address:row.address,
    city:row.city, floor:row.floor, rooms:row.rooms, area:row.area, finish:row.finish, deed:row.deed,
    price:Number(row.price), contact_phone:row.contact_phone, details:row.details, images:row.images||[], created_at:row.created_at };
}
app.post('/api/demo/register', async (req,res) => {
  const {phone,verificationId,code,password,name,accountType}=req.body||{};
  if(!phone||!code||!password||!name||String(name).trim().length<2)return res.status(400).json({error:'أكمل بيانات التسجيل بشكل صحيح'});
  if(!['personal','business'].includes(accountType))return res.status(400).json({error:'اختر نوع الحساب'});
  if(String(password).length<6)return res.status(400).json({error:'كلمة المرور يجب ألا تقل عن 6 أحرف'});
  try {
    await demoMarketTablesReady;
    if(!await verifyOtpChallenge(verificationId,phone,'register',code))return res.status(400).json({error:'رمز التحقق غير صحيح أو منتهي الصلاحية'});
    const exists=await demoPool.query('SELECT 1 FROM aqari_demo.demo_users WHERE phone=$1',[phone]);
    if(exists.rows.length)return res.status(409).json({error:'هذا الرقم مسجل مسبقاً في النسخة التجريبية'});
    const hash=await bcrypt.hash(password,10);
    await demoPool.query('INSERT INTO aqari_demo.demo_users(phone,name,password_hash,account_type) VALUES($1,$2,$3,$4)',[phone,String(name).trim(),hash,accountType]);
    res.json({success:true,phone,name:String(name).trim(),accountType,businessVerified:false,token:issueToken(phone)});
  } catch(error){console.error('Demo register error:',error.message);res.status(500).json({error:'تعذر إنشاء الحساب التجريبي'});}
});
app.post('/api/demo/login', async (req,res) => {
  const {phone,password}=req.body||{};if(!phone||!password)return res.status(400).json({error:'أدخل رقم الهاتف وكلمة المرور'});
  try {
    await demoMarketTablesReady;
    const q=await demoPool.query('SELECT phone,name,password_hash,account_type,business_verified FROM aqari_demo.demo_users WHERE phone=$1',[phone]);
    const u=q.rows[0];if(!u)return res.status(404).json({error:'هذا الرقم غير مسجل في النسخة التجريبية'});
    if(!await bcrypt.compare(password,u.password_hash))return res.status(400).json({error:'رقم الهاتف أو كلمة المرور غير صحيحة'});
    res.json({success:true,phone:u.phone,name:u.name,accountType:u.account_type,businessVerified:u.business_verified,token:issueToken(u.phone)});
  } catch(error){console.error('Demo login error:',error.message);res.status(500).json({error:'تعذر تسجيل الدخول إلى النسخة التجريبية'});}
});
app.get('/api/demo/account',requireSession,async(req,res)=>{
  try{await demoMarketTablesReady;const q=await demoPool.query('SELECT account_type,business_verified FROM aqari_demo.demo_users WHERE phone=$1',[req.authPhone]);if(!q.rows.length)return res.status(404).json({error:'الحساب التجريبي غير موجود'});res.json({success:true,accountType:q.rows[0].account_type,businessVerified:q.rows[0].business_verified});}
  catch(error){console.error('Demo account error:',error.message);res.status(500).json({error:'تعذر تحميل نوع الحساب'});}
});
app.post('/api/demo/account',requireSession,async(req,res)=>{
  const type=String(req.body?.accountType||'');if(!['personal','business'].includes(type))return res.status(400).json({error:'نوع الحساب غير صالح'});
  try{await demoMarketTablesReady;const q=await demoPool.query('UPDATE aqari_demo.demo_users SET account_type=$1 WHERE phone=$2 RETURNING account_type,business_verified',[type,req.authPhone]);if(!q.rows.length)return res.status(404).json({error:'الحساب التجريبي غير موجود'});res.json({success:true,accountType:q.rows[0].account_type,businessVerified:q.rows[0].business_verified});}
  catch(error){console.error('Demo account update error:',error.message);res.status(500).json({error:'تعذر تحديث نوع الحساب'});}
});
app.post('/api/demo/verify-business',requireSession,async(req,res)=>{
  const expected=String(process.env.DEMO_BUSINESS_CODE||''),provided=String(req.body?.code||'');
  if(!expected)return res.status(503).json({error:'كود توثيق الحساب غير مضبوط في إعدادات Render'});
  const a=Buffer.from(provided),b=Buffer.from(expected);
  if(a.length!==b.length||!crypto.timingSafeEqual(a,b))return res.status(400).json({error:'كود التوثيق غير صحيح'});
  try{await demoMarketTablesReady;const q=await demoPool.query("UPDATE aqari_demo.demo_users SET account_type='business',business_verified=TRUE WHERE phone=$1 RETURNING account_type,business_verified",[req.authPhone]);if(!q.rows.length)return res.status(404).json({error:'الحساب التجريبي غير موجود'});res.json({success:true,accountType:q.rows[0].account_type,businessVerified:q.rows[0].business_verified});}
  catch(error){console.error('Demo verification error:',error.message);res.status(500).json({error:'تعذر توثيق الحساب التجاري'});}
});
app.get('/api/demo/properties',async(req,res)=>{
  try{await demoMarketTablesReady;const q=await demoPool.query('SELECT * FROM aqari_demo.demo_properties ORDER BY created_at DESC LIMIT 200');res.set('Cache-Control','no-store');res.json({success:true,properties:q.rows.map(toDemoProperty)});}
  catch(error){console.error('Demo properties list error:',error.message);res.status(500).json({error:'تعذر تحميل العقارات'});}
});
app.post('/api/demo/properties',requireSession,async(req,res)=>{
  const b=req.body||{},type=String(b.property_type||''),deal=String(b.deal_type||''),v=k=>String(b[k]??'').trim();
  if(!['apartment','shop','land_build','land_agri','office'].includes(type)||!['sale','rent'].includes(deal))return res.status(400).json({error:'نوع العقار أو العملية غير صالح'});
  if(['land_build','land_agri'].includes(type)&&deal!=='sale')return res.status(400).json({error:'الأراضي متاحة للبيع فقط'});
  const required=['address','city','price','contact_phone'];
  if(type==='apartment'){required.push('floor','rooms','finish');if(deal==='sale')required.push('area','deed')}
  if(type==='shop'){required.push('area','finish');if(deal==='sale')required.push('deed')}
  if(['land_build','land_agri'].includes(type))required.push('area','deed');
  if(type==='office')required.push('floor','rooms','area','deed','finish');
  if(required.some(k=>!v(k)))return res.status(400).json({error:'يرجى تعبئة جميع الحقول المطلوبة لهذا النوع من العقارات'});
  const price=Number(v('price'));if(!Number.isFinite(price)||price<=0)return res.status(400).json({error:'أدخل سعراً صحيحاً أكبر من صفر'});
  const phone=v('contact_phone').replace(/[\s()-]/g,'');if(!/^\+?[0-9]{8,16}$/.test(phone))return res.status(400).json({error:'رقم التواصل غير صالح'});
  const imgs=Array.isArray(b.images)?b.images:[];if(imgs.length>8||imgs.some(x=>typeof x!=='string'||!/^data:image\/(jpeg|jpg|png|webp);base64,/i.test(x)))return res.status(400).json({error:'صور العقار غير صالحة'});
  if(imgs.reduce((n,x)=>n+x.length,0)>11*1024*1024)return res.status(413).json({error:'حجم الصور الإجمالي أكبر من المسموح'});
  try{
    await demoMarketTablesReady;
    const owner=await demoPool.query('SELECT account_type,business_verified FROM aqari_demo.demo_users WHERE phone=$1',[req.authPhone]);
    if(!owner.rows.length)return res.status(404).json({error:'الحساب التجريبي غير موجود'});
    if(owner.rows[0].account_type!=='business')return res.status(403).json({error:'النشر متاح للحساب التجاري فقط'});
    if(!owner.rows[0].business_verified)return res.status(403).json({error:'يجب توثيق الحساب التجاري قبل النشر'});
    const q=await demoPool.query(`INSERT INTO aqari_demo.demo_properties(owner_phone,property_type,deal_type,address,city,floor,rooms,area,finish,deed,price,contact_phone,details,images)
      VALUES($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14::jsonb) RETURNING *`,
      [req.authPhone,type,deal,v('address'),v('city'),v('floor'),v('rooms'),v('area'),v('finish'),v('deed'),price,phone,v('details'),JSON.stringify(imgs)]);
    res.status(201).json({success:true,property:toDemoProperty(q.rows[0])});
  }catch(error){console.error('Demo property create error:',error.message);res.status(500).json({error:'تعذر نشر العقار حالياً'});}
});

app.post('/api/update-name', async (req, res) => {
  const { phone, password, newName, newPhone, verificationId, code } = req.body;
  const ip = requestIp(req);
  if (!allowedByRateLimit('account-update-ip:' + ip, 8, 15 * 60 * 1000) || !allowedByRateLimit('account-update-phone:' + String(phone || ''), 8, 15 * 60 * 1000)) return res.status(429).json({ error: 'محاولات تحديث كثيرة. انتظر قليلاً ثم حاول مجدداً.' });
  if (!phone || !password || (!newName && !newPhone)) return res.status(400).json({ error: 'البيانات ناقصة' });

  try {
    const result = await pool.query('SELECT * FROM users WHERE phone = $1', [phone]);
    const user = result.rows[0];
    if (!user) return res.status(400).json({ error: 'المستخدم غير موجود' });

    const match = await bcrypt.compare(password, user.password_hash);
    if (!match) return res.status(400).json({ error: 'كلمة المرور غير صحيحة' });

    const updatedName = String(newName || user.name || '').trim();
    const updatedPhone = String(newPhone || phone).trim();
    if (updatedPhone !== phone && !await verifyOtpChallenge(verificationId, updatedPhone, 'phone_change', code)) return res.status(400).json({ error: 'تحقق من رقم الهاتف الجديد باستخدام رمز التحقق أولاً.' });
    if (updatedName.length < 2 || !updatedPhone) return res.status(400).json({ error: 'تحقق من الاسم ورقم الهاتف' });
    const updated = await pool.query('UPDATE users SET name = $1, phone = $2 WHERE phone = $3 RETURNING phone, name', [updatedName, updatedPhone, phone]);
    res.json({ success: true, message: 'تم تحديث بيانات الحساب بنجاح', name: updated.rows[0].name, phone: updated.rows[0].phone, token: issueToken(updated.rows[0].phone) });
  } catch (error) {
    if (error.code === '23505') return res.status(409).json({ error: 'رقم الهاتف مستخدم بالفعل لحساب آخر' });
    console.error('Update Account Error:', error);
    res.status(500).json({ error: 'حدث خطأ أثناء تحديث بيانات الحساب' });
  }
});

app.post('/api/reset-password', async (req, res) => {
  const ip = requestIp(req);
  if (!allowedByRateLimit('reset-ip:' + ip, 5, 15 * 60 * 1000) || !allowedByRateLimit('reset-phone:' + String(req.body?.phone || ''), 5, 15 * 60 * 1000)) return res.status(429).json({ error: 'محاولات كثيرة. انتظر قليلاً ثم حاول مجدداً.' });
  const { phone, verificationId, code, newPassword } = req.body;
  try {
    if (!phone) return res.status(400).json({ error: 'رقم الهاتف مطلوب' });
    if (!newPassword || newPassword.length < 6) return res.status(400).json({ error: 'كلمة المرور يجب ألا تقل عن 6 أحرف' });
    const checkUser = await pool.query('SELECT * FROM users WHERE phone = $1', [phone]);
    if (checkUser.rows.length === 0) return res.status(404).json({ error: 'هذا الرقم غير مسجل في عقاري AI' });
    if (!verificationId || !code) return res.status(400).json({ error: 'أدخل رمز التحقق' });
    if (!await verifyOtpChallenge(verificationId, phone, 'password_reset', code)) return res.status(400).json({ error: 'رمز التحقق غير صحيح' });

    const hashedPassword = await bcrypt.hash(newPassword, 10);
    await pool.query('UPDATE users SET password_hash = $1 WHERE phone = $2', [hashedPassword, phone]);

    res.json({ success: true, message: 'تم تغيير كلمة المرور بنجاح' });
  } catch (error) {
    console.error('Reset Password Error:', error.response?.data || error.message);
    res.status(500).json({ error: 'حدث خطأ أثناء تغيير كلمة المرور.' });
  }
});


app.post('/api/profile/get', requireSession, async (req, res) => {
  if (!requireOwnPhone(req, res)) return;
  try {
    const result = await pool.query(
      "SELECT phone, name, avatar_path, encode(avatar_data, 'base64') AS avatar_base64 FROM users WHERE phone = $1",
      [req.authPhone]
    );
    if (!result.rows.length) return res.status(404).json({ error: 'الحساب غير موجود' });
    const row = result.rows[0];
    res.json({ success: true, phone: row.phone, name: row.name || '', avatarSymbol: row.avatar_path || '', avatarData: row.avatar_base64 ? 'data:image/jpeg;base64,' + row.avatar_base64 : '' });
  } catch (error) {
    console.error('Get Profile Error:', error);
    res.status(500).json({ error: 'تعذر تحميل الملف الشخصي' });
  }
});

app.post('/api/profile/avatar', requireSession, async (req, res) => {
  if (!requireOwnPhone(req, res)) return;
  const avatar = String(req.body.avatar || '');
  try {
    if (avatar.startsWith('data:image/')) {
      const match = avatar.match(/^data:image\/(?:jpeg|jpg|png|webp);base64,([A-Za-z0-9+/=]+)$/i);
      if (!match) return res.status(400).json({ error: 'صيغة الصورة غير صالحة' });
      const bytes = Buffer.from(match[1], 'base64');
      if (!bytes.length || bytes.length > 5 * 1024 * 1024) return res.status(413).json({ error: 'حجم الصورة يجب أن يكون أقل من 5 ميغابايت' });
      await pool.query('UPDATE users SET avatar_data = $1, avatar_path = NULL WHERE phone = $2', [bytes, req.authPhone]);
    } else {
      if (!['م', '⌂', '⚖', '✦', '🏡'].includes(avatar)) return res.status(400).json({ error: 'الصورة الرمزية غير معتمدة' });
      await pool.query('UPDATE users SET avatar_data = NULL, avatar_path = $1 WHERE phone = $2', [avatar, req.authPhone]);
    }
    res.json({ success: true, message: 'تم حفظ الصورة الشخصية' });
  } catch (error) {
    console.error('Update Avatar Error:', error);
    res.status(500).json({ error: 'تعذر حفظ الصورة الشخصية' });
  }
});

app.post('/api/get-sessions', requireSession, async (req, res) => {
  if (!requireOwnPhone(req, res)) return;
  const { phone } = req.body;
  if (!phone) return res.status(400).json({ error: 'رقم الهاتف مطلوب' });
  try {
    const result = await demoPool.query(
      'SELECT id, title, updated_at FROM aqari_demo.demo_chat_sessions WHERE user_phone = $1 ORDER BY updated_at DESC',
      [phone]
    );
    const sessions = result.rows.map(s => ({
      id: s.id,
      title: s.title || 'محادثة جديدة',
      date: s.updated_at
    }));
    res.json({ success: true, sessions });
  } catch (error) {
    console.error('Get Sessions Error:', error);
    res.status(500).json({ error: 'حدث خطأ' });
  }
});

app.post('/api/get-chat', requireSession, async (req, res) => {
  if (!requireOwnPhone(req, res)) return;
  const { phone, sessionId } = req.body;
  if (!phone || !sessionId) return res.status(400).json({ error: 'بيانات ناقصة' });
  try {
    const result = await demoPool.query(
      'SELECT history FROM aqari_demo.demo_chat_sessions WHERE id = $1 AND user_phone = $2',
      [sessionId, phone]
    );
    if (result.rows.length === 0) return res.status(404).json({ error: 'المحادثة غير موجودة' });

    let history = result.rows[0].history;
    if (typeof history === 'string') {
      try { history = JSON.parse(history); } catch { history = []; }
    }

    res.json({ success: true, history: history || [] });
  } catch (error) {
    console.error('Get Chat Error:', error);
    res.status(500).json({ error: 'حدث خطأ' });
  }
});

app.post('/api/save-chat', requireSession, async (req, res) => {
  if (!requireOwnPhone(req, res)) return;
  const { phone, sessionId, history, title } = req.body;
  if (!phone || !sessionId || !Array.isArray(history)) return res.status(400).json({ error: 'بيانات ناقصة' });
  try {
    await demoPool.query(
      `INSERT INTO aqari_demo.demo_chat_sessions (id, user_phone, title, history, updated_at)
       VALUES ($1, $2, $3, $4::jsonb, NOW())
       ON CONFLICT (id) DO UPDATE
       SET title = EXCLUDED.title, history = EXCLUDED.history, updated_at = NOW()
       WHERE aqari_demo.demo_chat_sessions.user_phone = EXCLUDED.user_phone`,
      [sessionId, phone, title || 'محادثة جديدة', JSON.stringify(history.slice(-200))]
    );

    res.json({ success: true });
  } catch (error) {
    console.error('Save Chat Error:', error);
    res.status(500).json({ error: 'حدث خطأ' });
  }
});

app.post('/api/clear-chat', requireSession, async (req, res) => {
  if (!requireOwnPhone(req, res)) return;
  const { phone, sessionId } = req.body;
  if (!phone || !sessionId) return res.status(400).json({ error: 'بيانات ناقصة' });
  try {
    await demoPool.query('DELETE FROM aqari_demo.demo_chat_sessions WHERE id = $1 AND user_phone = $2', [sessionId, phone]);
    res.json({ success: true });
  } catch (error) {
    console.error('Clear Chat Error:', error);
    res.status(500).json({ error: 'حدث خطأ' });
  }
});

// Health endpoint: verifies the API process and database connectivity without exposing secrets.
app.get('/health', async (req, res) => {
  try {
    await pool.query('SELECT 1');
    if (!demoPool) throw new Error('DEMO_DATABASE_URL is missing');
    await demoPool.query('SELECT 1');
    res.json({ ok: true, api: 'online', database: 'online', demoDatabase: 'online' });
  } catch (error) {
    console.error('Health check failed:', error.message);
    res.status(503).json({ ok: false, api: 'online', database: 'unavailable', demoDatabase: 'unavailable' });
  }
});

let rateCache = { data: null, ts: 0 };
app.get('/api/get-rate', async (req, res) => {
  const now = Date.now();
  if (rateCache.data && now - rateCache.ts < 30000) {
    return res.json(rateCache.data);
  }
  try {
    const response = await axios.get('https://lirascope.syria-cloud.sy/api/v1/rates/latest', { timeout: 10000 });
    rateCache = { data: response.data, ts: now };
    res.json(response.data);
  } catch (error) {
    console.error('Rate fetch error:', error.message);
    if (rateCache.data) return res.json(rateCache.data);
    res.status(500).json({ error: 'فشل جلب السعر' });
  }
});

app.get('/api/agencies/:id/logo', async (req, res) => {
  const id = Number(req.params.id);
  if (!Number.isInteger(id) || id <= 0) return res.status(400).end();
  try {
    const result = await pool.query('SELECT image_data, content_type, updated_at FROM agency_logos WHERE agency_id=$1', [id]);
    if (!result.rowCount) return res.status(404).end();
    res.set({
      'Content-Type': result.rows[0].content_type,
      'Cache-Control': 'public, max-age=3600',
      'ETag': '"' + crypto.createHash('sha256').update(result.rows[0].image_data).digest('hex') + '"',
      'X-Content-Type-Options': 'nosniff'
    });
    return res.status(200).send(result.rows[0].image_data);
  } catch (error) {
    console.error('Agency Logo Read Error:', error.message);
    return res.status(500).end();
  }
});

app.get('/api/agencies', async (req, res) => {
  const { region } = req.query;
  try {
    const result = await pool.query(
      `SELECT id, name, region, description, logo_url, is_verified, is_featured,
              phone, alternate_phone, whatsapp, contact_person, address, email,
              website, facebook_url, instagram_url, map_url, working_hours
       FROM agencies
       WHERE ($1 = '' OR region = $1) AND is_verified = true
       ORDER BY is_featured DESC, name ASC`,
      [region || '']
    );
    res.set('Cache-Control', 'no-store, max-age=0');
    res.json({ success: true, agencies: result.rows });
  } catch (e) {
    console.error('Agencies Error:', e);
    res.status(500).json({ error: 'فشل جلب المكاتب' });
  }
});



/* Referral tracking: opaque browser installation IDs; never collect IMEI or raw IP. */
function makeReferralCode() { return crypto.randomBytes(5).toString('hex').toUpperCase(); }

app.get('/api/referrals/me', requireSession, async (req, res) => {
  try {
    let result = await pool.query('SELECT referral_code FROM users WHERE phone=$1', [req.authPhone]);
    if (!result.rows.length) return res.status(404).json({ error: 'الحساب غير موجود' });
    let code = result.rows[0].referral_code;
    if (!code) {
      for (let attempt=0; attempt<4 && !code; attempt++) {
        const candidate = makeReferralCode();
        try {
          const saved = await pool.query('UPDATE users SET referral_code=$1 WHERE phone=$2 AND referral_code IS NULL RETURNING referral_code', [candidate, req.authPhone]);
          code = saved.rows[0]?.referral_code || null;
          if (!code) {
            const current = await pool.query('SELECT referral_code FROM users WHERE phone=$1', [req.authPhone]);
            code = current.rows[0]?.referral_code || null;
          }
        } catch (e) { if (e.code !== '23505') throw e; }
      }
    }
    if (!code) return res.status(503).json({ error: 'تعذر إنشاء رابط الإحالة، حاول مجدداً' });
    const stats = await pool.query('SELECT count(*)::int AS unique_visits FROM referral_visits WHERE referral_code=$1', [code]);
    res.set('Cache-Control','no-store');
    res.json({ success:true, code, unique_visits:stats.rows[0].unique_visits });
  } catch (error) {
    console.error('Referral Profile Error:', error.message);
    res.status(500).json({ error: 'تعذر تحميل رابط الدعوة' });
  }
});

app.post('/api/referrals/share', requireSession, async (req, res) => {
  try {
    const result = await pool.query(
      'UPDATE users SET referral_code=COALESCE(referral_code,$1), referral_share_count=referral_share_count+1 WHERE phone=$2 RETURNING referral_code, referral_share_count',
      [makeReferralCode(), req.authPhone]
    );
    if (!result.rows.length) return res.status(404).json({ error:'الحساب غير موجود' });
    res.json({ success:true, share_count:result.rows[0].referral_share_count });
  } catch (error) {
    console.error('Referral Share Error:', error.message);
    res.status(500).json({ error:'تعذر تسجيل مشاركة الرابط' });
  }
});

app.post('/api/referrals/visit', async (req, res) => {
  const code = String(req.body?.code || '').trim().toUpperCase();
  const visitorId = String(req.body?.visitor_id || '');
  if (!/^[A-F0-9]{10}$/.test(code) || !/^[a-zA-Z0-9_-]{16,100}$/.test(visitorId)) {
    return res.status(400).json({ error:'بيانات الإحالة غير صالحة' });
  }
  try {
    const owner = await pool.query('SELECT 1 FROM users WHERE referral_code=$1', [code]);
    if (!owner.rowCount) return res.status(404).json({ error:'رابط الدعوة غير موجود' });
    const visitorHash = crypto.createHmac('sha256', TOKEN_SECRET).update(visitorId).digest('hex');
    await pool.query(
      `INSERT INTO referral_visits (referral_code,visitor_hash)
       VALUES ($1,$2)
       ON CONFLICT (visitor_hash) DO UPDATE
       SET last_seen=now(), visit_count=referral_visits.visit_count+1`,
      [code, visitorHash]
    );
    res.set('Cache-Control','no-store');
    res.json({ success:true });
  } catch (error) {
    console.error('Referral Visit Error:', error.message);
    res.status(500).json({ error:'تعذر تسجيل الزيارة' });
  }
});

/* Private site administration and dynamic homepage advertisements. */
const ADMIN_USERNAME = process.env.ADMIN_USERNAME || '';
const ADMIN_PASSWORD_HASH = process.env.ADMIN_PASSWORD_HASH || '';
const ADMIN_SESSION_SECRET = process.env.ADMIN_SESSION_SECRET || '';
const adminLoginAttempts = new Map();

function safeEqualText(a, b) {
  const aa = Buffer.from(String(a || ''));
  const bb = Buffer.from(String(b || ''));
  return aa.length === bb.length && crypto.timingSafeEqual(aa, bb);
}
function verifyAdminPassword(password) {
  try {
    const pieces = ADMIN_PASSWORD_HASH.split(String.fromCharCode(36));
    const scheme = pieces[0], n = pieces[1], r = pieces[2], p = pieces[3], saltHex = pieces[4], hashHex = pieces[5];
    if (scheme !== 'scrypt' || !saltHex || !hashHex) return false;
    const expected = Buffer.from(hashHex, 'hex');
    const actual = crypto.scryptSync(String(password || ''), Buffer.from(saltHex, 'hex'), expected.length,
      { N: Number(n), r: Number(r), p: Number(p), maxmem: 64 * 1024 * 1024 });
    return expected.length === actual.length && crypto.timingSafeEqual(expected, actual);
  } catch { return false; }
}
function issueAdminToken() {
  const payload = Buffer.from(JSON.stringify({ role: 'site-admin', exp: Date.now() + 8 * 60 * 60 * 1000 })).toString('base64url');
  const signature = crypto.createHmac('sha256', ADMIN_SESSION_SECRET).update(payload).digest('base64url');
  return payload + '.' + signature;
}
function requireAdmin(req, res, next) {
  if (!ADMIN_SESSION_SECRET || !ADMIN_USERNAME || !ADMIN_PASSWORD_HASH) {
    return res.status(503).json({ error: 'إعدادات لوحة الإدارة غير مكتملة' });
  }
  const token = (req.headers.authorization || '').replace(/^Bearer /, '');
  const [payload, signature, extra] = token.split('.');
  if (!payload || !signature || extra) return res.status(401).json({ error: 'سجّل الدخول إلى لوحة الإدارة' });
  const expected = crypto.createHmac('sha256', ADMIN_SESSION_SECRET).update(payload).digest();
  let supplied;
  try { supplied = Buffer.from(signature, 'base64url'); } catch { return res.status(401).json({ error: 'جلسة غير صالحة' }); }
  if (expected.length !== supplied.length || !crypto.timingSafeEqual(expected, supplied)) {
    return res.status(401).json({ error: 'جلسة غير صالحة' });
  }
  try {
    const data = JSON.parse(Buffer.from(payload, 'base64url').toString('utf8'));
    if (data.role !== 'site-admin' || !data.exp || data.exp < Date.now()) {
      return res.status(401).json({ error: 'انتهت الجلسة، سجّل الدخول مجدداً' });
    }
    next();
  } catch { return res.status(401).json({ error: 'جلسة غير صالحة' }); }
}

app.get('/ops-room-7f2a9c', (_req, res) => {
  res.set('X-Robots-Tag', 'noindex, nofollow, noarchive');
  res.set('Cache-Control', 'no-store');
  res.sendFile(__dirname + '/_private/ops-room-7f2a9c.html');
});

app.post('/api/admin/login', (req, res) => {
  const ip = req.ip || req.socket.remoteAddress || 'unknown';
  const now = Date.now();
  const entry = adminLoginAttempts.get(ip) || { count: 0, until: now + 15 * 60 * 1000 };
  if (entry.until < now) { entry.count = 0; entry.until = now + 15 * 60 * 1000; }
  if (entry.count >= 8) return res.status(429).json({ error: 'محاولات كثيرة. انتظر 15 دقيقة ثم حاول مجدداً.' });
  const { username, password } = req.body || {};
  const valid = safeEqualText(username, ADMIN_USERNAME) && verifyAdminPassword(password);
  if (!valid) {
    entry.count += 1; adminLoginAttempts.set(ip, entry);
    return res.status(401).json({ error: 'اسم المستخدم أو كلمة المرور غير صحيحة' });
  }
  adminLoginAttempts.delete(ip);
  res.json({ success: true, token: issueAdminToken(), expiresIn: 8 * 60 * 60 });
});


app.get('/api/admin/referrals', requireAdmin, async (_req, res) => {
  try {
    const result = await pool.query(`
      SELECT u.name, u.phone, u.referral_code,
             COALESCE(u.referral_share_count,0)::int AS share_count,
             COALESCE(v.unique_visits,0)::int AS unique_visits,
             COALESCE(v.total_visits,0)::int AS total_visits,
             v.last_visit
      FROM users u
      LEFT JOIN (
        SELECT referral_code, count(*) AS unique_visits,
               sum(visit_count) AS total_visits, max(last_seen) AS last_visit
        FROM referral_visits GROUP BY referral_code
      ) v ON v.referral_code=u.referral_code
      WHERE u.referral_code IS NOT NULL OR u.referral_share_count > 0
      ORDER BY COALESCE(v.unique_visits,0) DESC, u.created_at DESC
    `);
    const totals = await pool.query(`
      SELECT count(*)::int AS unique_visits,
             COALESCE(sum(visit_count),0)::int AS total_visits
      FROM referral_visits
    `);
    res.set('Cache-Control','no-store');
    res.json({success:true, referrals:result.rows, totals:totals.rows[0]});
  } catch (error) {
    console.error('Admin Referrals Error:', error.message);
    res.status(500).json({error:'تعذر جلب إحصائيات الإحالات'});
  }
});

/* Private agency directory management. Uses the same site-admin session as ads. */
app.post('/api/admin/agencies/:id/logo', requireAdmin, async (req, res) => {
  const agencyId = Number(req.params.id);
  const mimeType = String(req.body?.mimeType || '').toLowerCase();
  const encoded = String(req.body?.imageData || '');
  if (!Number.isInteger(agencyId) || agencyId <= 0) return res.status(400).json({ error: 'معرّف المكتب غير صحيح' });
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(mimeType)) return res.status(415).json({ error: 'الصيغ المدعومة: JPG وPNG وWebP فقط' });
  if (!encoded || encoded.length > 7 * 1024 * 1024 || !/^[A-Za-z0-9+/]+={0,2}$/.test(encoded)) return res.status(400).json({ error: 'الصورة غير صالحة أو حجمها كبير' });
  let imageData;
  try { imageData = Buffer.from(encoded, 'base64'); } catch { return res.status(400).json({ error: 'تعذر قراءة الصورة' }); }
  if (!imageData.length || imageData.length > 5 * 1024 * 1024) return res.status(413).json({ error: 'الحد الأقصى لحجم الشعار 5 ميغابايت' });
  const isJpeg = imageData.length > 3 && imageData[0] === 0xff && imageData[1] === 0xd8 && imageData[2] === 0xff;
  const isPng = imageData.length > 8 && imageData.subarray(0,8).equals(Buffer.from([137,80,78,71,13,10,26,10]));
  const isWebp = imageData.length > 12 && imageData.toString('ascii',0,4) === 'RIFF' && imageData.toString('ascii',8,12) === 'WEBP';
  if (!((mimeType === 'image/jpeg' && isJpeg) || (mimeType === 'image/png' && isPng) || (mimeType === 'image/webp' && isWebp))) {
    return res.status(400).json({ error: 'امتداد الصورة لا يطابق محتواها' });
  }
  try {
    const exists = await pool.query('SELECT 1 FROM agencies WHERE id=$1', [agencyId]);
    if (!exists.rowCount) return res.status(404).json({ error: 'المكتب غير موجود' });
    await pool.query(
      `INSERT INTO agency_logos (agency_id,image_data,content_type,updated_at)
       VALUES ($1,$2,$3,now())
       ON CONFLICT (agency_id) DO UPDATE SET image_data=EXCLUDED.image_data,content_type=EXCLUDED.content_type,updated_at=now()`,
      [agencyId, imageData, mimeType]
    );
    const logoUrl = 'https://aqari-backend-b6sk.onrender.com/api/agencies/' + agencyId + '/logo?v=' + Date.now();
    await pool.query('UPDATE agencies SET logo_url=$1 WHERE id=$2', [logoUrl, agencyId]);
    return res.json({ success: true, logo_url: logoUrl });
  } catch (error) {
    console.error('Admin Agency Logo Upload Error:', error.message);
    return res.status(500).json({ error: 'تعذر حفظ شعار المكتب' });
  }
});

app.get('/api/admin/agencies', requireAdmin, async (_req, res) => {
  try {
    const result = await pool.query(
      `SELECT id, name, phone, alternate_phone, whatsapp, region, address, contact_person,
              email, website, facebook_url, instagram_url, map_url, working_hours,
              description, logo_url, is_verified, is_featured, subscription_ends, created_at
       FROM agencies ORDER BY is_featured DESC, created_at DESC NULLS LAST, name ASC`
    );
    res.json({ success: true, agencies: result.rows });
  } catch (error) {
    console.error('Admin Agencies List Error:', error.message);
    res.status(500).json({ error: 'تعذر جلب دليل المكاتب' });
  }
});

app.post('/api/admin/agencies', requireAdmin, async (req, res) => {
  const body = req.body || {};
  if (body.action === 'delete') {
    if (!Number.isInteger(Number(body.id))) return res.status(400).json({ error: 'معرّف المكتب غير صحيح' });
    try {
      await pool.query('DELETE FROM agencies WHERE id=$1', [Number(body.id)]);
      return res.json({ success: true });
    } catch (error) {
      console.error('Admin Agency Delete Error:', error.message);
      return res.status(500).json({ error: 'تعذر حذف المكتب' });
    }
  }
  if (body.action !== 'save') return res.status(400).json({ error: 'عملية غير معروفة' });
  const clean = {
    name: String(body.name || '').trim().slice(0, 160),
    phone: String(body.phone || '').trim().slice(0, 40),
    alternate_phone: String(body.alternate_phone || '').trim().slice(0, 40),
    whatsapp: String(body.whatsapp || '').trim().slice(0, 40),
    region: String(body.region || '').trim().slice(0, 100),
    address: String(body.address || '').trim().slice(0, 300),
    contact_person: String(body.contact_person || '').trim().slice(0, 120),
    email: String(body.email || '').trim().slice(0, 160),
    website: String(body.website || '').trim().slice(0, 500),
    facebook_url: String(body.facebook_url || '').trim().slice(0, 500),
    instagram_url: String(body.instagram_url || '').trim().slice(0, 500),
    map_url: String(body.map_url || '').trim().slice(0, 500),
    working_hours: String(body.working_hours || '').trim().slice(0, 200),
    description: String(body.description || '').trim().slice(0, 1000),
    logo_url: String(body.logo_url || '').trim().slice(0, 1000),
    is_verified: body.is_verified !== false,
    is_featured: body.is_featured === true
  };
  if (!clean.name || !clean.phone || !clean.region) {
    return res.status(400).json({ error: 'اسم المكتب ورقم التواصل والمحافظة مطلوبة' });
  }
  const urlFields = ['website','facebook_url','instagram_url','map_url','logo_url'];
  for (const field of urlFields) {
    if (clean[field] && !/^https?:\/\//i.test(clean[field])) {
      return res.status(400).json({ error: 'تأكد أن الروابط تبدأ بـ https://' });
    }
  }
  try {
    const values = [
      clean.name, clean.phone, clean.region, clean.description, clean.logo_url,
      clean.is_verified, clean.is_featured, clean.alternate_phone, clean.whatsapp,
      clean.contact_person, clean.address, clean.email, clean.website,
      clean.facebook_url, clean.instagram_url, clean.map_url, clean.working_hours
    ];
    let result;
    if (body.id) {
      result = await pool.query(
        `UPDATE agencies SET
          name=$1, phone=$2, region=$3, description=$4, logo_url=$5,
          is_verified=$6, is_featured=$7, alternate_phone=$8, whatsapp=$9,
          contact_person=$10, address=$11, email=$12, website=$13,
          facebook_url=$14, instagram_url=$15, map_url=$16, working_hours=$17
         WHERE id=$18 RETURNING *`,
        [...values, Number(body.id)]
      );
      if (!result.rowCount) return res.status(404).json({ error: 'المكتب غير موجود' });
    } else {
      result = await pool.query(
        `INSERT INTO agencies
          (name,phone,region,description,logo_url,is_verified,is_featured,alternate_phone,whatsapp,
           contact_person,address,email,website,facebook_url,instagram_url,map_url,working_hours)
         VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11,$12,$13,$14,$15,$16,$17)
         RETURNING *`,
        values
      );
    }
    res.json({ success: true, agency: result.rows[0] });
  } catch (error) {
    console.error('Admin Agency Save Error:', error.message);
    res.status(500).json({ error: 'تعذر حفظ بيانات المكتب' });
  }
});

app.get('/api/ads', async (_req, res) => {
  try {
    const result = await pool.query(
      'SELECT id, tag, title, description, button_text, target_url, expires_at FROM site_ads WHERE active = true AND (expires_at IS NULL OR expires_at > now()) ORDER BY sort_order ASC, id DESC'
    );
    res.set('Cache-Control', 'public, max-age=60');
    res.json({ success: true, ads: result.rows });
  } catch (error) {
    console.error('Public Ads Error:', error.message);
    res.status(500).json({ error: 'تعذر تحميل الإعلانات حالياً' });
  }
});

app.get('/api/admin/ads', requireAdmin, async (_req, res) => {
  try {
    const result = await pool.query(
      'SELECT id, tag, title, description, button_text, target_url, active, sort_order, duration_days, expires_at, created_at FROM site_ads ORDER BY sort_order ASC, id DESC'
    );
    res.json({ success: true, ads: result.rows });
  } catch (error) {
    console.error('Admin Ads List Error:', error.message);
    res.status(500).json({ error: 'تعذر جلب الإعلانات' });
  }
});

app.post('/api/admin/ads', requireAdmin, async (req, res) => {
  const { action, id, tag, title, description, button_text, target_url, active, sort_order, duration_days, reset_expiration } = req.body || {};
  try {
    if (action === 'delete') {
      if (!Number.isInteger(Number(id))) return res.status(400).json({ error: 'معرّف الإعلان غير صحيح' });
      await pool.query('DELETE FROM site_ads WHERE id = $1', [Number(id)]);
      return res.json({ success: true });
    }
    if (action !== 'save') return res.status(400).json({ error: 'عملية غير معروفة' });
    const clean = {
      tag: String(tag || 'إعلان').trim().slice(0, 60),
      title: String(title || '').trim().slice(0, 120),
      description: String(description || '').trim().slice(0, 500),
      button_text: String(button_text || 'اعرف المزيد').trim().slice(0, 60),
      target_url: String(target_url || '').trim(),
      active: active !== false,
      sort_order: Math.max(0, Math.min(10000, Number(sort_order) || 0)),
      duration_days: Number(duration_days)
    };
    if (!clean.title || !/^https?:\/\//i.test(clean.target_url)) {
      return res.status(400).json({ error: 'العنوان ورابط يبدأ بـ https:// أو http:// مطلوبان' });
    }
    if (!Number.isInteger(clean.duration_days) || clean.duration_days < 1 || clean.duration_days > 3650) {
      return res.status(400).json({ error: 'مدة الإعلان يجب أن تكون بين يوم واحد و3650 يوماً' });
    }
    let result;
    if (id) {
      result = await pool.query(
        'UPDATE site_ads SET tag=$1,title=$2,description=$3,button_text=$4,target_url=$5,active=$6,sort_order=$7,duration_days=$8,expires_at=CASE WHEN $9 THEN now() + ($8::int * interval \'1 day\') ELSE expires_at END,updated_at=now() WHERE id=$10 RETURNING *',
        [clean.tag,clean.title,clean.description,clean.button_text,clean.target_url,clean.active,clean.sort_order,clean.duration_days,reset_expiration === true,Number(id)]
      );
    } else {
      result = await pool.query(
        'INSERT INTO site_ads (tag,title,description,button_text,target_url,active,sort_order,duration_days,expires_at) VALUES ($1,$2,$3,$4,$5,$6,$7,$8,now() + ($8::int * interval \'1 day\')) RETURNING *',
        [clean.tag,clean.title,clean.description,clean.button_text,clean.target_url,clean.active,clean.sort_order,clean.duration_days]
      );
    }
    res.json({ success: true, ad: result.rows[0] });
  } catch (error) {
    console.error('Admin Ads Save Error:', error.message);
    res.status(500).json({ error: 'تعذر حفظ الإعلان' });
  }
});


/* Public active popups + private popup campaign management. */
const POPUP_PAGE_SCOPES = new Set(['all','home','chat','agencies','tools','myads','exchange']);
const POPUP_FREQUENCIES = new Set(['every_visit','once_per_session','once_per_day']);
app.get('/api/popups', async (_req, res) => {
  try {
    await popupTableReady;
    const result = await pool.query(
      `SELECT id,title,message,image_url,button_text,target_url,page_scope,delay_seconds,duration_seconds,repeat_interval_seconds,frequency,active
       FROM site_popups WHERE active=true ORDER BY id DESC`
    );
    res.set('Cache-Control', 'no-store, max-age=0');
    res.json({ success: true, popups: result.rows });
  } catch (error) {
    console.error('Public Popups Error:', error.message);
    res.status(503).json({ error: 'تعذر تحميل النوافذ المنبثقة حالياً' });
  }
});
app.get('/api/admin/popups', requireAdmin, async (_req, res) => {
  try {
    await popupTableReady;
    const result = await pool.query(
      'SELECT id,title,message,image_url,button_text,target_url,page_scope,delay_seconds,duration_seconds,repeat_interval_seconds,frequency,active,created_at,updated_at FROM site_popups ORDER BY id DESC'
    );
    res.json({ success: true, popups: result.rows });
  } catch (error) {
    console.error('Admin Popups List Error:', error.message);
    res.status(500).json({ error: 'تعذر جلب النوافذ المنبثقة' });
  }
});
app.post('/api/admin/popups', requireAdmin, async (req, res) => {
  const body = req.body || {};
  try {
    await popupTableReady;
    if (body.action === 'delete') {
      const id = Number(body.id);
      if (!Number.isInteger(id) || id < 1) return res.status(400).json({ error: 'معرّف النافذة غير صحيح' });
      await pool.query('DELETE FROM site_popups WHERE id=$1', [id]);
      return res.json({ success: true });
    }
    if (body.action !== 'save') return res.status(400).json({ error: 'عملية غير معروفة' });
    const clean = {
      title: String(body.title || '').trim().slice(0,140),
      message: String(body.message || '').trim().slice(0,1600),
      image_url: String(body.image_url || '').trim().slice(0,1000),
      button_text: String(body.button_text || '').trim().slice(0,60),
      target_url: String(body.target_url || '').trim().slice(0,1000),
      page_scope: String(body.page_scope || 'all'),
      delay_seconds: Number(body.delay_seconds ?? 2),
      duration_seconds: Number(body.duration_seconds ?? 10),
      repeat_interval_seconds: Number(body.repeat_interval_seconds ?? 20),
      frequency: String(body.frequency || 'once_per_session'),
      active: body.active === true
    };
    if (!clean.title) return res.status(400).json({ error: 'عنوان النافذة مطلوب' });
    if (!POPUP_PAGE_SCOPES.has(clean.page_scope)) return res.status(400).json({ error: 'اختر صفحة ظهور صحيحة' });
    if (!POPUP_FREQUENCIES.has(clean.frequency)) return res.status(400).json({ error: 'اختر تكرار ظهور صحيحاً' });
    if (!Number.isInteger(clean.delay_seconds) || clean.delay_seconds < 0 || clean.delay_seconds > 120) return res.status(400).json({ error: 'التأخير يجب أن يكون بين 0 و120 ثانية' });
    if (!Number.isInteger(clean.duration_seconds) || clean.duration_seconds < 1 || clean.duration_seconds > 300) return res.status(400).json({ error: 'مدة الظهور يجب أن تكون بين 1 و300 ثانية' });
    if (!Number.isInteger(clean.repeat_interval_seconds) || clean.repeat_interval_seconds < 5 || clean.repeat_interval_seconds > 3600) return res.status(400).json({ error: 'الفاصل بين مرات التكرار يجب أن يكون بين 5 و3600 ثانية' });
    if (clean.image_url && !/^https:\/\//i.test(clean.image_url)) return res.status(400).json({ error: 'رابط الصورة يجب أن يبدأ بـ https://' });
    if (clean.button_text && !/^https?:\/\//i.test(clean.target_url)) return res.status(400).json({ error: 'رابط الزر يجب أن يبدأ بـ https:// أو http://' });
    if (!clean.button_text) clean.target_url = '';
    let result;
    if (body.id) {
      const id = Number(body.id);
      if (!Number.isInteger(id) || id < 1) return res.status(400).json({ error: 'معرّف النافذة غير صحيح' });
      result = await pool.query(
        `UPDATE site_popups SET title=$1,message=$2,image_url=$3,button_text=$4,target_url=$5,
         page_scope=$6,delay_seconds=$7,duration_seconds=$8,repeat_interval_seconds=$9,frequency=$10,active=$11,updated_at=now()
         WHERE id=$12 RETURNING *`,
        [clean.title,clean.message,clean.image_url,clean.button_text,clean.target_url,clean.page_scope,clean.delay_seconds,clean.duration_seconds,clean.repeat_interval_seconds,clean.frequency,clean.active,id]
      );
      if (!result.rowCount) return res.status(404).json({ error: 'النافذة غير موجودة' });
    } else {
      result = await pool.query(
        `INSERT INTO site_popups
         (title,message,image_url,button_text,target_url,page_scope,delay_seconds,duration_seconds,repeat_interval_seconds,frequency,active)
         VALUES ($1,$2,$3,$4,$5,$6,$7,$8,$9,$10,$11) RETURNING *`,
        [clean.title,clean.message,clean.image_url,clean.button_text,clean.target_url,clean.page_scope,clean.delay_seconds,clean.duration_seconds,clean.repeat_interval_seconds,clean.frequency,clean.active]
      );
    }
    res.set('Cache-Control','no-store');
    res.json({ success: true, popup: result.rows[0] });
  } catch (error) {
    console.error('Admin Popup Save Error:', error.message);
    res.status(500).json({ error: 'تعذر حفظ النافذة المنبثقة' });
  }
});


/* Public read-only homepage ticker + private admin controls. */
const DEFAULT_SITE_BANNER = { message: '🎅🎄 Happy New Year 🎅🎄', enabled: true, speed_seconds: 20, background_color: '#251b11', text_color: '#f4d99e' };
app.get('/api/banner', async (_req, res) => {
  try {
    const result = await pool.query('SELECT message, enabled, speed_seconds, background_color, text_color FROM private.site_banner_settings WHERE id = 1');
    res.set('Cache-Control', 'no-store, max-age=0');
    res.json({ success: true, banner: result.rows[0] || DEFAULT_SITE_BANNER });
  } catch (error) {
    console.error('Public Banner Error:', error.message);
    res.status(503).json({ error: 'تعذر تحميل الشريط المتحرك حالياً' });
  }
});
app.get('/api/admin/banner', requireAdmin, async (_req, res) => {
  try {
    const result = await pool.query('SELECT message, enabled, speed_seconds, background_color, text_color, updated_at FROM private.site_banner_settings WHERE id = 1');
    res.json({ success: true, banner: result.rows[0] || DEFAULT_SITE_BANNER });
  } catch (error) {
    console.error('Admin Banner List Error:', error.message);
    res.status(500).json({ error: 'تعذر جلب إعدادات الشريط المتحرك' });
  }
});
app.post('/api/admin/banner', requireAdmin, async (req, res) => {
  const body = req.body || {}, message = String(body.message || '').trim(), speed = Number(body.speed_seconds);
  const background = String(body.background_color || ''), textColor = String(body.text_color || '');
  if (!message || message.length > 240) return res.status(400).json({ error: 'اكتب نصاً من 1 إلى 240 حرفاً' });
  if (!Number.isInteger(speed) || speed < 5 || speed > 120) return res.status(400).json({ error: 'سرعة الحركة يجب أن تكون بين 5 و120 ثانية' });
  if (!(background === 'transparent' || /^#[0-9a-fA-F]{6}$/.test(background)) || !/^#[0-9a-fA-F]{6}$/.test(textColor)) return res.status(400).json({ error: 'اختر لون خلفية صحيحاً (أو شفافاً) ولون نص بصيغة HEX' });
  try {
    const result = await pool.query(
      `INSERT INTO private.site_banner_settings (id,message,enabled,speed_seconds,background_color,text_color,updated_at)
       VALUES (1,$1,$2,$3,$4,$5,now())
       ON CONFLICT (id) DO UPDATE SET message=EXCLUDED.message, enabled=EXCLUDED.enabled,
         speed_seconds=EXCLUDED.speed_seconds, background_color=EXCLUDED.background_color,
         text_color=EXCLUDED.text_color, updated_at=now()
       RETURNING message,enabled,speed_seconds,background_color,text_color,updated_at`,
      [message, body.enabled === true, speed, background, textColor]
    );
    res.set('Cache-Control', 'no-store');
    res.json({ success: true, banner: result.rows[0] });
  } catch (error) {
    console.error('Admin Banner Save Error:', error.message);
    res.status(500).json({ error: 'تعذر حفظ إعدادات الشريط المتحرك' });
  }
});

const PORT = process.env.PORT || 3000;
const httpServer = http.createServer(app);
registerLiveVoice(app, httpServer);
httpServer.listen(PORT, '0.0.0.0', () => {
  console.log(`✅ السيرفر شغال على المنفذ ${PORT}`);
});

}
