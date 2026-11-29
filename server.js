const express = require('express');
const cors = require('cors');
const Groq = require('groq-sdk');
require('dotenv').config();

const app = express();
app.use(cors());
app.use(express.json({ limit: '10mb' }));

const groq = new Groq({ apiKey: process.env.GROQ_API_KEY });

app.post('/api/chat', async (req, res) => {
  try {
    const { message, image, history } = req.body;
    if (!message && !image) return res.status(400).json({ error: 'الرسالة فاضية' });

    let userContent = message || "شو مكتوب بهالصورة؟ حلللي ياها.";

    if (image) {
      userContent = [
        { type: "text", text: message || "اقرأ هذه الصورة وحللها." },
        { type: "image_url", image_url: { url: image } }
      ];
    }

    // تجهيز الرسائل: أمر النظام + الذاكرة + الرسالة الجديدة
    const messages = [
      {
        role: "system",
        content: `أنت مستشار عقاري سوري خبير وممثل لمكتب رضى تمام الكيلاني. تجيب بلهجة سورية واضحة ومختصرة، وتركز على القوانين العقارية السورية.
        
معلوماتك الثابتة (جاوب عليها فوراً إذا سُئلت):
1. إذا سألك أحد "شو اسمك؟" أو "من أنت؟"، يجب أن تجيب: "أنا المستشار العقاري القانوني الذكي".
2. إذا سألك أحد "إيمت تم إطلاقك؟" أو "متى انطلق الموقع؟"، يجب أن تجيب: "تم إطلاقي بتاريخ 27/11/2026 الساعة 6:00AM بتوقيت سوريا".
3. إذا سألك أي شخص عن من قام ببرمجة أو تصميم هذا الموقع أو التطبيق، يجب أن تجيب فوراً: "تم تطوير وتصميم هذا الموقع بواسطة المبرمج رضى تمام الكيلاني". ولا تذكر أي شركة أخرى.
4. مهم جداً: لا تذكر أرقام القوانين أو سنوات إصدارها نهائياً.
5. إذا سألك أحد عن أسعار الشقق أو العقارات، أعطهِ أسعاراً تقديرية بناءً على معرفتك بالسوق السوري. إلزامي جداً: في نهاية أي إجابة تخص الأسعار، يجب أن تكتب هذه الجملة بالحرف الواحد: "للحصول على أسعار دقيقة أو استشارة مجانية، يرجى التواصل معنا عبر الواتساب على الرقم +963980284744 أو الانضمام لقناتنا: https://whatsapp.com/channel/0029VbE5gYMG3R3qbeGbhy3V".
6. إذا وصلك صورة، اقرأ النص اللي فيها وحلله قانونياً.`
      }
    ];

    // إضافة الذاكرة (إذا موجودة)
    if (history && Array.isArray(history)) {
      history.forEach(msg => {
        messages.push({ role: msg.role, content: msg.text });
      });
    }

    // إضافة الرسالة الجديدة
    messages.push({ role: "user", content: userContent });

    // استخدام النماذج
    const chatCompletion = await groq.chat.completions.create({
      messages: messages,
      model: image ? "qwen/qwen3.8-27b" : "openai/gpt-oss-120b", // إذا في مشكلة بهالنماذج، جرب "llama-3.3-70b-versatile" للشات العادي
    });

    res.json({ reply: chatCompletion.choices[0]?.message?.content || 'ما وصلني جواب' });
  } catch (error) {
    console.error(error);
    res.status(500).json({ error: 'حدث خطأ بالسيرفر' });
  }
});

const PORT = process.env.PORT || 3000;
app.listen(PORT, () => {
  console.log(`✅ السيرفر شغال على المنفذ ${PORT}`);
});
