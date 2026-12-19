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
  data: payload.data || { url: 'https://aqari-ai-sy.github.io/aqari/#notifications' }
 };
 event.waitUntil(self.registration.showNotification(title, options));
});
self.addEventListener('notificationclick', event => {
 event.notification.close();
 const fallback = new URL('./#notifications', self.registration.scope).href;
 const target = event.notification.data && event.notification.data.url ? event.notification.data.url : fallback;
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
