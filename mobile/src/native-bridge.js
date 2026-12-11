import { Capacitor } from '@capacitor/core';
import { Camera, CameraResultType, CameraSource } from '@capacitor/camera';
import { SpeechRecognition } from '@capacitor-community/speech-recognition';

if (Capacitor.isNativePlatform()) {
  const notify = (message) => {
    if (typeof window.toast === 'function') window.toast(message);
    else console.warn(message);
  };
  const setMicState = (active) => {
    const button = document.getElementById('micBtn');
    if (!button) return;
    button.classList.toggle('is-listening', active);
    button.setAttribute('aria-label', active ? 'إيقاف الإملاء الصوتي' : 'إملاء صوتي');
    button.title = active ? 'إيقاف الإملاء الصوتي' : 'إملاء صوتي';
  };
  const boot = () => {
    const imageButton = document.getElementById('attachImageBtn');
    const micButton = document.getElementById('micBtn');
    let listening = false;
    let partialListener = null;
    if (imageButton) imageButton.onclick = async (event) => {
      event.preventDefault();
      try {
        const photo = await Camera.getPhoto({
          quality: 88, allowEditing: false, resultType: CameraResultType.Base64,
          source: CameraSource.Prompt, promptLabelHeader: 'إرفاق صورة',
          promptLabelPhoto: 'اختيار من المعرض', promptLabelPicture: 'التقاط صورة',
        });
        if (!photo.base64String) throw new Error('لم تصل بيانات الصورة');
        const format = (photo.format || 'jpeg').toLowerCase().replace('jpg', 'jpeg');
        const dataUrl = 'data:image/' + format + ';base64,' + photo.base64String;
        window.dispatchEvent(new CustomEvent('aqari:native-image', { detail: { dataUrl, fileName: 'aqari-image.' + format } }));
      } catch (error) {
        const message = String(error?.message || error);
        if (!/cancel|cancelled|canceled/i.test(message)) notify('تعذر إرفاق الصورة: ' + message);
      }
    };
    if (micButton) micButton.onclick = async (event) => {
      event.preventDefault();
      if (listening) { try { await SpeechRecognition.stop(); } catch (_) {} listening = false; setMicState(false); return; }
      try {
        const permission = await SpeechRecognition.requestPermissions();
        if (permission?.speechRecognition !== 'granted') { notify('اسمح لعقاري AI باستخدام الميكروفون والتعرف على الكلام.'); return; }
        const available = await SpeechRecognition.available();
        if (!available?.available) { notify('التعرف على الكلام غير متاح على هذا الجهاز.'); return; }
        const field = document.getElementById('chatText'), startingText = field?.value?.trim();
        if (partialListener) { try { await partialListener.remove(); } catch (_) {} partialListener = null; }
        partialListener = await SpeechRecognition.addListener('partialResults', (result) => {
          const transcript = result?.matches?.[0];
          if (field && transcript) { field.value = [startingText, transcript].filter(Boolean).join(startingText ? ' ' : ''); field.dispatchEvent(new Event('input', { bubbles: true })); }
        });
        listening = true; setMicState(true);
        const result = await SpeechRecognition.start({ language: 'ar-SY', maxResults: 3, prompt: 'تحدث الآن', popup: false, partialResults: true });
        const transcript = result?.matches?.[0];
        if (field && transcript) { field.value = [startingText, transcript].filter(Boolean).join(startingText ? ' ' : ''); field.dispatchEvent(new Event('input', { bubbles: true })); field.focus(); }
      } catch (error) { notify('تعذر تشغيل الإملاء الصوتي: ' + (error?.message || 'حاول مرة أخرى')); }
      finally {
        listening = false; setMicState(false);
        if (partialListener) { try { await partialListener.remove(); } catch (_) {} partialListener = null; }
      }
    };
  };
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', boot, { once: true });
  else boot();
}
