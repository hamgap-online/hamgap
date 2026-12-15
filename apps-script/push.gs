// پل اعلان: اپ بعد از هر پیام این اسکریپت را صدا می‌زند و اسکریپت برای گوشی طرف
// مقابل پوش FCM می‌فرستد. هیچ سروری و هیچ پلن پولی لازم نیست؛ همین اسکریپت کافی است.
//
// پیش‌نیازها (یک‌بار): Project Settings → Script properties
//   SA_JSON         → کل محتوای فایل JSON حساب سرویس (ساده‌ترین و مطمئن‌ترین راه)
//   PUSH_SECRET     → یک واژه‌ی طولانی و تصادفی، همان که در PushConfig.kt می‌آید
//   PROJECT_ID      → اختیاری؛ پیش‌فرض همان شناسه‌ی پروژه‌ی Firebase است
//
// راه قدیمی هم کار می‌کند: SA_EMAIL و SA_PRIVATE_KEY به‌جای SA_JSON. اگر کلید را
// دستی می‌چسبانی باید با پنج خط تیره BEGIN PRIVATE KEY شروع شود و خط‌هایش نشکسته
// باشد؛ وگرنه همان SA_JSON را بگذار.
//
// آزمایش بی‌دردسر: در ویرایشگر همین اسکریپت تابع testServiceAccount را یک‌بار اجرا
// کن؛ اگر «حساب سرویس درست است» را در Execution log دیدی، دسترسی‌ها اوکی است.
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
  if (res.getResponseCode() !== 200) {
    // سکوت نکن: بدون این، «هیچ اعلانی نرفت» بی‌دلیل به نظر می‌رسد.
    throw new Error('خواندن توکن‌های گوشی ناموفق بود (' + res.getResponseCode() + '): ' +
      res.getContentText());
  }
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

  var account = serviceAccount();
  var email = account.client_email;
  var key = pemKey(account.private_key);
  if (!email) throw new Error('SA_JSON (یا SA_EMAIL) تنظیم نشده');
  if (!key) throw new Error('کلید خصوصی حساب سرویس خالی است');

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
  var signature;
  try {
    signature = Utilities.base64EncodeWebSafe(
      Utilities.computeRsaSha256Signature(unsigned, key)
    ).replace(/=+$/, '');
  } catch (err) {
    throw new Error('کلید خصوصی حساب سرویس معتبر نیست (SA_JSON را کامل بگذار): ' + err);
  }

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

/**
 * حساب سرویس.
 *
 * راه اصلی SA_JSON است: کل فایل JSON را همان‌طور که از Firebase دانلود شده بچسبان؛
 * JSON.parse خودش \n ها را به خط تازه تبدیل می‌کند و دیگر هیچ شکستنی نمی‌ماند.
 */
function serviceAccount() {
  var raw = prop('SA_JSON');
  if (raw) {
    var parsed;
    try {
      parsed = JSON.parse(raw);
    } catch (err) {
      throw new Error('SA_JSON یک JSON معتبر نیست: ' + err);
    }
    if (!parsed.private_key) throw new Error('SA_JSON کلید private_key ندارد');
    return parsed;
  }
  return {
    client_email: prop('SA_EMAIL'),
    private_key: prop('SA_PRIVATE_KEY'),
    project_id: prop('PROJECT_ID')
  };
}

/** هر شکلی از کلید را به PEM درست تبدیل می‌کند: با گیومه، با \n نوشتاری، یا فقط بدنه. */
function pemKey(raw) {
  var key = String(raw || '').trim();
  if (!key) return '';
  if (key.charAt(0) === '{') {
    try {
      key = String(JSON.parse(key).private_key || '');
    } catch (err) {
      // نه JSON بود، همان‌طور ادامه می‌دهیم.
    }
  }
  key = key.replace(/^"+|"+$/g, '').replace(/\\n/g, '\n').trim();
  if (key.indexOf('-----BEGIN') !== -1) return key;
  // بدنه‌ی خالی بدون سرصفحه: سرصفحه‌ی PKCS#8 را خودمان می‌گذاریم.
  var body = key.replace(/\s+/g, '');
  if (!body) return '';
  var wrapped = body.match(/.{1,64}/g) || [];
  return '-----BEGIN PRIVATE KEY-----\n' + wrapped.join('\n') +
    '\n-----END PRIVATE KEY-----\n';
}

/** آزمایش یک‌کلیکی از داخل ویرایشگر: فقط دسترسی حساب سرویس را بررسی می‌کند. */
function testServiceAccount() {
  try {
    var token = adminToken();
    Logger.log('حساب سرویس درست است. طول توکن: ' + token.length);
  } catch (err) {
    Logger.log('خطا: ' + err);
  }
}

function projectId() {
  var fromJson = '';
  try {
    fromJson = serviceAccount().project_id || '';
  } catch (err) {
    fromJson = '';
  }
  return prop('PROJECT_ID') || fromJson || DEFAULT_PROJECT_ID;
}

function prop(name) {
  return PropertiesService.getScriptProperties().getProperty(name) || '';
}

function json(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
