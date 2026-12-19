'use strict';
self.addEventListener('push', event => {
 let payload = {};
 try { payload = event.data ? event.data.json() : {}; } catch (_) {}
 const title = String(payload.title || 'عقاري AI');
 const options = {
  body: String(payload.body || 'لديك إشعار جديد.'),
  icon: payload.icon || 'https://aqari-ai-sy.github.io/aqari/logo.jpg',
  badge: payload.badge || 'https://aqari-ai-sy.github.io/aqari/logo.jpg',
  dir: 'rtl',
  lang: 'ar',
  tag: payload.data && payload.data.notification_id ? 'aqari-' + payload.data.notification_id : 'aqari-notification',
  renotify: false,
  data: payload.data || { target_page: 'notifications', url: 'https://aqari-ai-sy.github.io/aqari/?aqari_notification_target=notifications' }
 };
 event.waitUntil(self.registration.showNotification(title, options));
});
self.addEventListener('notificationclick', event => {
 event.notification.close();
 const fallback = new URL('./?aqari_notification_target=notifications', self.registration.scope).href;
 const data = event.notification.data || {};
 let target = fallback;
 if (typeof data.url === 'string' && data.url) {
  try { const candidate = new URL(data.url, self.registration.scope); if (candidate.origin === self.location.origin) target = candidate.href; } catch (_) {}
 } else if (typeof data.target_page === 'string' && /^[A-Za-z][A-Za-z0-9]*$/.test(data.target_page)) {
  target = new URL('./?aqari_notification_target=' + encodeURIComponent(data.target_page), self.registration.scope).href;
 }
 event.waitUntil(clients.matchAll({ type: 'window', includeUncontrolled: true }).then(list => {
  for (const client of list) {
   if ('focus' in client) {
    client.navigate(target);
    return client.focus();
   }
  }
  return clients.openWindow(target);
 }));
});
