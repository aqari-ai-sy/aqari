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
    const { message, image } = req.body;
    if (!message && !image) return res.status(400).json({ error: 'الرسالة فاضية' });

    let userContent = message || "شو مكتوب بهالصورة؟ حلللي ياها.";

    if (image) {
      userContent = [
        { type: "text", text: message || "اقرأ هذه الصورة وحللها." },
        { type: "image_url", image_url: { url: image } }
      ];
    }

    const chatCompletion = await groq.chat.completions.create({
      messages: [
        {
          role: "system",
          content: "أنت مستشار عقاري سوري خبير وممثل لمكتب رضى تمام الكيلاني. تجيب بلهجة سورية واضحة ومختصرة، وتركز على القوانين العقارية السورية. مهم جداً: لا تذكر أرقام القوانين أو سنوات إصدارها نهائياً. إذا سألك أحد عن أسعار الشقق أو العقارات، أعطهِ أسعاراً تقديرية بناءً على معرفتك بالسوق السوري. **إلزامي جداً: في نهاية أي إجابة تخص الأسعار، يجب أن تكتب هذه الجملة بالحرف الواحد: 'للحصول على أسعار دقيقة أو استشارة مجانية، يرجى التواصل معنا عبر الواتساب على الرقم +963980284744 أو الانضمام لقناتنا: https://whatsapp.com/channel/0029VbE5gYMG3R3qbeGbhy3V'.** إذا وصلك صورة، اقرأ النص اللي فيها وحلله."
        },
        { role: "user", content: userContent }
      ],
      model: image ? "qwen/qwen3.8-27b" : "openai/gpt-oss-120b",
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
