// پل اعلان: اپ بعد از هر پیام این اسکریپت را صدا می‌زند و اسکریپت برای گوشی طرف
// مقابل پوش FCM می‌فرستد. هیچ سروری و هیچ پلن پولی لازم نیست؛ همین اسکریپت کافی است.
//
// پیش‌نیازها (یک‌بار): Project Settings → Script properties
//   SA_EMAIL        → client_email از فایل JSON حساب سرویس
//   SA_PRIVATE_KEY  → private_key از همان فایل (با \n ها همان‌طور که هست)
//   PUSH_SECRET     → یک واژه‌ی طولانی و تصادفی، همان که در PushConfig.kt می‌آید
//   PROJECT_ID      → اختیاری؛ پیش‌فرض همان شناسه‌ی پروژه‌ی Firebase است
//
// بعد از هر تغییر: Deploy → Manage deployments → ویرایش → New version → Deploy.
// آدرس /exec همان می‌ماند، پس لازم نیست چیزی در اپ عوض شود.

var DEFAULT_PROJECT_ID = 'hamgap-bc35b';

function doPost(e) {
  try {
    var body = JSON.parse(e.postData.contents);
    var secret = prop('PUSH_SECRET') || '';
    if (!secret || body.secret !== secret) {
      return json({ ok: false, error: 'unauthorized' });
    }

    var idToken = String(body.idToken || '');
    var chatId = String(body.chatId || '');
    var messageId = String(body.messageId || '');
    if (!idToken || !chatId) return json({ ok: false, error: 'missing' });

    // یک پیام فقط یک‌بار پوش می‌شود، حتی اگر اپ چند بار زنگ بزند.
    if (messageId) {
      var cache = CacheService.getScriptCache();
      if (cache.get('pushed_' + messageId)) return json({ ok: true, skipped: 'already' });
      cache.put('pushed_' + messageId, '1', 21600);
    }

    // خواندن سند گفت‌وگو با توکن خود کاربر: اگر عضو نباشد، قوانین Firestore رد می‌کنند.
    var chatDoc = fsGet('chats/' + chatId, idToken);
    if (!chatDoc) return json({ ok: false, error: 'forbidden' });
    var chat = plain(chatDoc.fields || {});

    var uid = uidOf(idToken);
    // فقط فرستنده‌ی آخرین پیام می‌تواند برای همان پیام پوش بخواهد.
    if (!uid || chat.lastSenderId !== uid) {
      return json({ ok: true, skipped: 'not-latest-sender' });
    }

    var members = (chat.memberIds || []).filter(function (m) { return m && m !== uid; });
    if (!members.length) return json({ ok: true, skipped: 'no-recipient' });

    var senderName = displayName(uid, idToken) || 'هم‌گپ';
    var text = String(chat.lastText || '');
    if (!text) text = 'پیام تازه';

    var sent = 0;
    var removed = 0;
    members.forEach(function (memberUid) {
      deviceTokens(memberUid).forEach(function (token) {
        var result = sendPush(token, {
          chatId: chatId,
          peerUid: uid,
          senderName: senderName,
          text: text,
          messageId: messageId
        });
        if (result.code === 200) {
          sent++;
        } else if (result.code === 404 || result.code === 400) {
          // توکن سوخته (اپ پاک شده یا گوشی عوض شده): از پروفایل پاکش می‌کنیم.
          deleteDevice(memberUid, token);
          removed++;
        }
      });
    });

    return json({ ok: true, sent: sent, removed: removed });
  } catch (err) {
    return json({ ok: false, error: String(err) });
  }
}

function doGet() {
  return json({ ok: true, service: 'hamgap-push' });
}

// ---------- Firestore ----------

function fsBase() {
  return 'https://firestore.googleapis.com/v1/projects/' + projectId() +
    '/databases/(default)/documents/';
}

function fsGet(path, token) {
  var res = UrlFetchApp.fetch(fsBase() + path, {
    headers: { Authorization: 'Bearer ' + token },
    muteHttpExceptions: true
  });
  if (res.getResponseCode() !== 200) return null;
  return JSON.parse(res.getContentText());
}

function displayName(uid, idToken) {
  var doc = fsGet('users/' + uid, idToken);
  return doc ? String(plain(doc.fields || {}).displayName || '') : '';
}

function deviceTokens(uid) {
  var res = UrlFetchApp.fetch(fsBase() + 'users/' + uid + '/devices?pageSize=100', {
    headers: { Authorization: 'Bearer ' + adminToken() },
    muteHttpExceptions: true
  });
  if (res.getResponseCode() !== 200) return [];
  var body = JSON.parse(res.getContentText());
  return (body.documents || [])
    .map(function (doc) { return String(plain(doc.fields || {}).token || ''); })
    .filter(function (token) { return token; });
}

function deleteDevice(uid, token) {
  UrlFetchApp.fetch(fsBase() + 'users/' + uid + '/devices/' + encodeURIComponent(token), {
    method: 'delete',
    headers: { Authorization: 'Bearer ' + adminToken() },
    muteHttpExceptions: true
  });
}

// ---------- FCM ----------

function sendPush(token, data) {
  var res = UrlFetchApp.fetch(
    'https://fcm.googleapis.com/v1/projects/' + projectId() + '/messages:send',
    {
      method: 'post',
      contentType: 'application/json',
      headers: { Authorization: 'Bearer ' + adminToken() },
      payload: JSON.stringify({
        message: { token: token, data: data, android: { priority: 'high' } }
      }),
      muteHttpExceptions: true
    }
  );
  return { code: res.getResponseCode(), body: res.getContentText() };
}

// ---------- حساب سرویس ----------

function adminToken() {
  var cache = CacheService.getScriptCache();
  var hit = cache.get('sa_access_token');
  if (hit) return hit;

  var email = prop('SA_EMAIL');
  var key = (prop('SA_PRIVATE_KEY') || '').replace(/\\n/g, '\n');
  if (!email || !key) throw new Error('SA_EMAIL یا SA_PRIVATE_KEY تنظیم نشده');

  var now = Math.floor(Date.now() / 1000);
  var header = b64url(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
  var claims = b64url(JSON.stringify({
    iss: email,
    scope: 'https://www.googleapis.com/auth/datastore ' +
      'https://www.googleapis.com/auth/firebase.messaging',
    aud: 'https://oauth2.googleapis.com/token',
    iat: now,
    exp: now + 3600
  }));
  var unsigned = header + '.' + claims;
  var signature = Utilities.base64EncodeWebSafe(
    Utilities.computeRsaSha256Signature(unsigned, key)
  ).replace(/=+$/, '');

  var res = UrlFetchApp.fetch('https://oauth2.googleapis.com/token', {
    method: 'post',
    contentType: 'application/x-www-form-urlencoded',
    payload: {
      grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
      assertion: unsigned + '.' + signature
    },
    muteHttpExceptions: true
  });
  var answer = JSON.parse(res.getContentText());
  if (!answer.access_token) throw new Error('token: ' + res.getContentText());
  cache.put('sa_access_token', answer.access_token, 3000);
  return answer.access_token;
}

function uidOf(idToken) {
  try {
    var payload = idToken.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    return String(JSON.parse(Utilities.newBlob(Utilities.base64Decode(payload)).getDataAsString()).sub || '');
  } catch (err) {
    return '';
  }
}

// ---------- کمک‌ها ----------

function valueOf(v) {
  if (v == null) return null;
  if ('stringValue' in v) return v.stringValue;
  if ('integerValue' in v) return Number(v.integerValue);
  if ('booleanValue' in v) return v.booleanValue;
  if ('timestampValue' in v) return v.timestampValue;
  if ('arrayValue' in v) return (v.arrayValue.values || []).map(valueOf);
  if ('mapValue' in v) return plain(v.mapValue.fields || {});
  return null;
}

function plain(fields) {
  var out = {};
  Object.keys(fields || {}).forEach(function (key) { out[key] = valueOf(fields[key]); });
  return out;
}

function b64url(text) {
  return Utilities.base64EncodeWebSafe(text).replace(/=+$/, '');
}

function projectId() {
  return prop('PROJECT_ID') || DEFAULT_PROJECT_ID;
}

function prop(name) {
  return PropertiesService.getScriptProperties().getProperty(name) || '';
}

function json(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
