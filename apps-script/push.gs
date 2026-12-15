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

    // پیام عمومی مدیریت مسیر جدا دارد: ارسال به همه‌ی گوشی‌ها.
    if (String(body.action || '') === 'broadcast') {
      return json(sendBroadcastNow(body));
    }

    var idToken = String(body.idToken || '');
    var chatId = String(body.chatId || '');
    var messageId = String(body.messageId || '');
    if (!idToken || !chatId) return json({ ok: false, error: 'missing' });

    // یک پیام فقط یک‌بار پوش می‌شود، حتی اگر اپ چند بار زنگ بزند.
    // مهر «فرستاده شد» بعد از بررسی‌ها زده می‌شود؛ وگرنه پیامی که همین حالا رد شود
    // برای همیشه از پولر هم پنهان می‌ماند.
    var cache = CacheService.getScriptCache();
    if (messageId && cache.get('pushed_' + messageId)) {
      return json({ ok: true, skipped: 'already' });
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
    if (messageId) cache.put('pushed_' + messageId, '1', 21600);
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

function sendPush(token, data, ttl) {
  var android = { priority: 'high' };
  // پیام عمومی می‌تواند یک روز در صف بماند تا گوشی خاموش هم آن را بگیرد.
  if (ttl) android.ttl = ttl;
  var res = UrlFetchApp.fetch(
    'https://fcm.googleapis.com/v1/projects/' + projectId() + '/messages:send',
    {
      method: 'post',
      contentType: 'application/json',
      headers: { Authorization: 'Bearer ' + adminToken() },
      payload: JSON.stringify({
        message: { token: token, data: data, android: android }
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

// =====================================================================
// پیام عمومی مدیریت (اطلاعیه) + پولر پشتیبان
// =====================================================================
//
// دو چیز این‌جا هست:
//   ۱) پیام عمومی: مدیر از اپ مدیریت یک سند در `broadcasts` می‌نویسد؛ اپ مدیریت
//      همین لحظه این اسکریپت را صدا می‌زند (action=broadcast) تا پوش فوری برود.
//   ۲) پولر: یک تریگر یک‌دقیقه‌ای (`pollAll`) هم پیام‌های تازه‌ای را که پوش فوری‌شان
//      از دست رفته پوش می‌کند و هم پیام عمومی‌ای را که ارسالش نیمه‌کاره مانده.
//      بدون این، اگر گوشی فرستنده همان لحظه بسته شود، آن پیام هیچ اعلانی نمی‌گرفت.

var BROADCASTS = 'broadcasts';

/** درخواست فوری از اپ مدیریت: فقط مدیر اجازه دارد. */
function sendBroadcastNow(body) {
  var idToken = String(body.idToken || '');
  var broadcastId = String(body.broadcastId || '');
  if (!idToken || !broadcastId) return { ok: false, error: 'missing' };
  var uid = uidOf(idToken);
  if (!uid) return { ok: false, error: 'no-user' };
  // سند مدیر با توکن خودش خوانده می‌شود؛ قوانین Firestore به غیرمدیر اجازه نمی‌دهد.
  if (!fsGet('admins/' + uid, idToken)) return { ok: false, error: 'not-admin' };
  return deliverBroadcast(broadcastId);
}

/**
 * یک اطلاعیه را برای همه‌ی گوشی‌ها می‌فرستد و سندش را مهر می‌زند.
 *
 * اگر سند `sentAt` داشته باشد دوباره فرستاده نمی‌شود، پس درخواست فوری اپ مدیریت و
 * پولر می‌توانند هر دو صدایش بزنند بدون اینکه کاربر دو اعلان بگیرد.
 */
function deliverBroadcast(broadcastId) {
  var cache = CacheService.getScriptCache();
  var lock = 'bcast_lock_' + broadcastId;
  if (cache.get(lock)) return { ok: true, skipped: 'busy' };

  var doc = fsGetDocument(BROADCASTS + '/' + encodeURIComponent(broadcastId));
  if (!doc) return { ok: false, error: 'not-found' };
  var data = plain(doc.fields || {});
  if (data.sentAt) return { ok: true, skipped: 'already' };

  cache.put(lock, '1', 120);

  var title = String(data.title || 'هم‌گپ');
  var text = String(data.body || '');
  var link = String(data.link || '');

  var sent = 0;
  var failed = 0;
  var removed = 0;
  allDevices().forEach(function (device) {
    var result = sendPush(device.token, {
      type: 'broadcast',
      broadcastId: broadcastId,
      title: title,
      body: text,
      link: link
    }, '86400s');
    if (result.code === 200) {
      sent++;
    } else {
      failed++;
      if (result.code === 404 || result.code === 400) {
        // توکن سوخته (اپ پاک شده یا گوشی عوض شده).
        deleteDocName(device.name);
        removed++;
      }
    }
  });

  markBroadcastSent(broadcastId, sent, failed);
  cache.remove(lock);
  return { ok: true, sent: sent, failed: failed, removed: removed };
}

/** شمار گوشی‌ها و مهر زمان ارسال را روی سند اطلاعیه می‌گذارد. */
function markBroadcastSent(broadcastId, sent, failed) {
  var url = fsBase() + BROADCASTS + '/' + encodeURIComponent(broadcastId) +
    '?updateMask.fieldPaths=sentAt' +
    '&updateMask.fieldPaths=sentCount' +
    '&updateMask.fieldPaths=failCount';
  UrlFetchApp.fetch(url, {
    method: 'patch',
    contentType: 'application/json',
    headers: { Authorization: 'Bearer ' + adminToken() },
    payload: JSON.stringify({
      fields: {
        sentAt: { timestampValue: new Date().toISOString() },
        sentCount: { integerValue: String(sent) },
        failCount: { integerValue: String(failed) }
      }
    }),
    muteHttpExceptions: true
  });
}

/** همه‌ی توکن‌های گوشی همه‌ی کاربران، صفحه‌به‌صفحه (هر صفحه ۳۰۰ سند). */
function allDevices() {
  var devices = [];
  var offset = 0;
  while (true) {
    var rows = runQuery({
      from: [{ collectionId: 'devices', allDescendants: true }],
      offset: offset,
      limit: 300
    });
    if (!rows.length) break;
    rows.forEach(function (row) {
      var fields = plain(row.document.fields || {});
      var token = String(fields.token || '');
      if (token) devices.push({ token: token, name: row.document.name });
    });
    if (rows.length < 300) break;
    offset += rows.length;
    if (offset > 20000) break;
  }
  return devices;
}

// ---------- پولر پشتیبان ----------

/** تریگر یک‌دقیقه‌ای این را صدا می‌زند: اول پیام‌ها، بعد اطلاعیه‌های در صف. */
function pollAll() {
  try {
    pollMessages();
  } catch (err) {
    Logger.log('pollMessages: ' + err);
  }
  try {
    pollBroadcasts();
  } catch (err) {
    Logger.log('pollBroadcasts: ' + err);
  }
}

/**
 * پیام‌های تازه‌ای که پوش فوری‌شان نرفته را می‌فرستد.
 *
 * نشانگر زمان آخرین بررسی در Script properties می‌ماند، پس هر اجرا فقط پیام‌های
 * تازه را می‌خواند (نه کل مجموعه). پیامی که پوش فوری‌اش رفته با همان کلید کش
 * رد می‌شود و دوباره اعلان نمی‌گیرد.
 */
function pollMessages() {
  var last = Number(prop('LAST_MESSAGE_MS') || 0);
  var now = Date.now();
  if (!last) {
    // اولین اجرا: از همین حالا شروع کن تا پیام‌های قدیمی یک‌جا نریزند.
    setProp('LAST_MESSAGE_MS', now);
    return;
  }

  var rows = runQuery({
    from: [{ collectionId: 'messages', allDescendants: true }],
    where: {
      fieldFilter: {
        field: { fieldPath: 'createdAt' },
        op: 'GREATER_THAN_OR_EQUAL',
        value: { timestampValue: new Date(last).toISOString() }
      }
    },
    orderBy: [{ field: { fieldPath: 'createdAt' }, direction: 'ASCENDING' }],
    limit: 20
  });

  var cache = CacheService.getScriptCache();
  var newest = last;
  rows.forEach(function (row) {
    var fields = plain(row.document.fields || {});
    var createdAt = fields.createdAt ? Date.parse(fields.createdAt) : 0;
    if (createdAt > newest) newest = createdAt;
    // قدیمی‌تر از نیم ساعت را پوش نکن؛ بعد از یک وقفه‌ی طولانی سیل اعلان راه نیفتد.
    if (!createdAt || now - createdAt > 30 * 60 * 1000) return;

    var messageId = String(row.document.name.split('/').pop());
    if (cache.get('pushed_' + messageId)) return;

    var parts = row.document.name.split('/');
    var chatId = parts[parts.length - 3];
    var senderId = String(fields.senderId || '');
    if (!chatId || !senderId) return;

    var chatDoc = fsGetDocument('chats/' + encodeURIComponent(chatId));
    if (!chatDoc) return;
    var chat = plain(chatDoc.fields || {});
    var members = (chat.memberIds || []).filter(function (m) { return m && m !== senderId; });
    if (!members.length) return;

    var senderName = cachedName(senderId);
    var text = previewOf(fields);
    var delivered = false;
    members.forEach(function (memberUid) {
      var tokens = [];
      try {
        tokens = deviceTokens(memberUid);
      } catch (err) {
        // یک کاربر خراب نباید بقیه‌ی پیام‌ها را بخواباند.
        Logger.log('deviceTokens(' + memberUid + '): ' + err);
      }
      tokens.forEach(function (token) {
        var result = sendPush(token, {
          chatId: chatId,
          peerUid: senderId,
          senderName: senderName,
          text: text,
          messageId: messageId
        });
        if (result.code === 200) delivered = true;
        if (result.code === 404 || result.code === 400) deleteDevice(memberUid, token);
      });
    });
    // مهر تکرارپذیری فقط وقتی زده می‌شود که واقعاً چیزی فرستاده باشیم.
    if (delivered) cache.put('pushed_' + messageId, '1', 21600);
  });

  if (newest > last) setProp('LAST_MESSAGE_MS', newest);
}

/** اطلاعیه‌هایی که سندشان هست ولی پوششان نرفته را می‌فرستد. */
function pollBroadcasts() {
  var last = Number(prop('LAST_BROADCAST_MS') || 0);
  if (!last) {
    setProp('LAST_BROADCAST_MS', Date.now());
    return;
  }

  var rows = runQuery({
    from: [{ collectionId: BROADCASTS }],
    where: {
      fieldFilter: {
        field: { fieldPath: 'createdAt' },
        op: 'GREATER_THAN_OR_EQUAL',
        value: { timestampValue: new Date(last).toISOString() }
      }
    },
    orderBy: [{ field: { fieldPath: 'createdAt' }, direction: 'ASCENDING' }],
    limit: 10
  });

  var newest = last;
  rows.forEach(function (row) {
    var fields = plain(row.document.fields || {});
    var createdAt = fields.createdAt ? Date.parse(fields.createdAt) : 0;
    if (createdAt > newest) newest = createdAt;
    if (fields.sentAt) return;
    try {
      deliverBroadcast(String(row.document.name.split('/').pop()));
    } catch (err) {
      Logger.log('deliverBroadcast: ' + err);
    }
  });

  if (newest > last) setProp('LAST_BROADCAST_MS', newest);
}

/**
 * نصب یک‌باره‌ی تریگر یک‌دقیقه‌ای.
 *
 * در ویرایشگر اسکریپت یک‌بار اجرایش کن (اولین بار اجازه می‌خواهد). بعد از آن
 * pollAll هر دقیقه خودش اجرا می‌شود.
 */
function installTriggers() {
  ScriptApp.getProjectTriggers().forEach(function (trigger) {
    if (trigger.getHandlerFunction() === 'pollAll') ScriptApp.deleteTrigger(trigger);
  });
  ScriptApp.newTrigger('pollAll').timeBased().everyMinutes(1).create();
  Logger.log('تریگر یک‌دقیقه‌ای نصب شد.');
}

/** آزمایش دستی پولر از داخل ویرایشگر. */
function testPoll() {
  pollAll();
  Logger.log('آخرین پیام: ' + prop('LAST_MESSAGE_MS') +
    ' | آخرین اطلاعیه: ' + prop('LAST_BROADCAST_MS'));
}

// ---------- کمک‌های تازه ----------

/** یک پرس‌وجوی Firestore با دسترسی سرور. */
function runQuery(query) {
  var res = UrlFetchApp.fetch(fsBase() + ':runQuery', {
    method: 'post',
    contentType: 'application/json',
    headers: { Authorization: 'Bearer ' + adminToken() },
    payload: JSON.stringify({ structuredQuery: query }),
    muteHttpExceptions: true
  });
  if (res.getResponseCode() !== 200) {
    throw new Error('runQuery ' + res.getResponseCode() + ': ' + res.getContentText());
  }
  return JSON.parse(res.getContentText()).filter(function (row) {
    return row && row.document;
  });
}

/** خواندن یک سند با دسترسی سرور (بدون توکن کاربر). */
function fsGetDocument(path) {
  var res = UrlFetchApp.fetch(fsBase() + path, {
    headers: { Authorization: 'Bearer ' + adminToken() },
    muteHttpExceptions: true
  });
  if (res.getResponseCode() !== 200) return null;
  return JSON.parse(res.getContentText());
}

/** حذف سند با نام کامل منابع (همان چیزی که runQuery برمی‌گرداند). */
function deleteDocName(name) {
  if (!name) return;
  UrlFetchApp.fetch('https://firestore.googleapis.com/v1/' + name, {
    method: 'delete',
    headers: { Authorization: 'Bearer ' + adminToken() },
    muteHttpExceptions: true
  });
}

/** نام نمایشی فرستنده، یک ساعت کش می‌شود تا هر پیام یک خواندن اضافه نبرد. */
function cachedName(uid) {
  var cache = CacheService.getScriptCache();
  var hit = cache.get('name_' + uid);
  if (hit) return hit;
  var doc = fsGetDocument('users/' + encodeURIComponent(uid));
  var name = doc ? String(plain(doc.fields || {}).displayName || '') : '';
  if (!name) name = 'هم‌گپ';
  cache.put('name_' + uid, name, 3600);
  return name;
}

/** پیش‌نمایش پیام برای اعلان، بر اساس نوعش. */
function previewOf(fields) {
  var type = String(fields.type || 'text');
  if (type === 'text') return String(fields.text || '') || 'پیام تازه';
  if (type === 'image') return '📷 عکس';
  var mime = String(fields.mime || '');
  var fileName = String(fields.fileName || '');
  if (mime.indexOf('audio') === 0) return '🎤 پیام صوتی';
  if (fileName) return '📎 ' + fileName;
  return '📎 فایل';
}

function setProp(name, value) {
  PropertiesService.getScriptProperties().setProperty(name, String(value));
}
