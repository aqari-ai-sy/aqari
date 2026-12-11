import { Capacitor } from '@capacitor/core';
import { Camera, CameraResultType, CameraSource } from '@capacitor/camera';
import { SpeechRecognition } from '@capacitor-community/speech-recognition';

if (Capacitor.isNativePlatform()) {
  const notify = (message) => {
    if (typeof window.toast === 'function') window.toast(message);
    else window.alert(message);
  };

  const boot = () => {
    const imageButton = document.querySelector('.chat-tools button');
    const imageInput = document.getElementById('chatImageInput');
    const micButton = document.getElementById('micBtn');

    if (imageButton && imageInput) {
      imageButton.onclick = async () => {
        try {
          const photo = await Camera.getPhoto({
            quality: 85,
            allowEditing: false,
            resultType: CameraResultType.Base64,
            source: CameraSource.Photos,
          });
          if (!photo.base64String) throw new Error('لم تصل بيانات الصورة');
          const binary = atob(photo.base64String);
          const bytes = new Uint8Array(binary.length);
          for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
          const mime = 'image/' + (photo.format || 'jpeg').replace('jpg', 'jpeg');
          const file = new File([bytes], 'aqari-image.' + (photo.format || 'jpg'), { type: mime });
          const transfer = new DataTransfer();
          transfer.items.add(file);
          imageInput.files = transfer.files;
          imageInput.dispatchEvent(new Event('change', { bubbles: true }));
        } catch (error) {
          if (!String(error?.message || error).toLowerCase().includes('cancel')) {
            notify('تعذر فتح المعرض: ' + (error?.message || 'حاول مرة أخرى'));
          }
        }
      };
    }

    if (micButton) {
      let listening = false;
      micButton.onclick = async () => {
        try {
          if (listening) {
            await SpeechRecognition.stop();
            listening = false;
            micButton.textContent = '🎙 صوت';
            return;
          }
          const permission = await SpeechRecognition.requestPermissions();
          if (permission.speechRecognition !== 'granted') {
            notify('يلزم السماح باستخدام الميكروفون للتحدث');
            return;
          }
          const available = await SpeechRecognition.available();
          if (!available.available) {
            notify('ميزة تحويل الصوت إلى نص غير متاحة على هذا الجهاز');
            return;
          }
          listening = true;
          micButton.textContent = '⏹ إيقاف';
          const result = await SpeechRecognition.start({
            language: 'ar-SY',
            maxResults: 1,
            prompt: 'تحدث الآن',
            popup: true,
            partialResults: false,
          });
          const transcript = result.matches?.[0];
          if (transcript) {
            const field = document.getElementById('chatText');
            if (field) {
              field.value = transcript;
              field.focus();
            }
          }
        } catch (error) {
          notify('تعذر التقاط الصوت: ' + (error?.message || 'حاول مرة أخرى'));
        } finally {
          listening = false;
          micButton.textContent = '🎙 صوت';
        }
      };
    }
  };

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', boot, { once: true });
  } else {
    boot();
  }
}
