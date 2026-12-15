// پل اعلان هم‌گپ: پیام‌ها، اعلان عمومی مدیر و شبکه‌ی اطمینان.
//
// سه کار از این اسکریپت انجام می‌شود:
//   ۱. پیام: اپ بعد از هر پیام این اسکریپت را صدا می‌زند و اسکریپت برای گوشی طرف
//      مقابل پوش FCM می‌فرستد.
//   ۲. اعلان عمومی: اپ مدیریت متن اعلان را می‌فرستد و اسکریپت برای گوشی همه‌ی
//      کاربران پوش می‌فرستد (به‌صورت صفحه‌صفحه، تا با هر تعداد کاربر تمام شود).
//   ۳. شبکه‌ی اطمینان: یک تریگر هر دقیقه گفت‌وگوهای تازه را نگاه می‌کند و اگر پوش
//      پیامی از قلم افتاده باشد می‌فرستد؛ پس اعلان به تلفن فرستنده وابسته نیست.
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
// آدرس /exec همان می‌ماند، پس لازم نیست چیزی در اپ‌ها عوض شود.

var DEFAULT_PROJECT_ID = 'hamgap-bc35b';

// اعلان عمومی: هر بار چند کاربر خوانده شود و چند ثانیه اجازه‌ی کار باشد. Apps Script
// سقف ۶ دقیقه دارد؛ پس کار تکه‌تکه می‌شود و اپ مدیریت بقیه‌اش را ادامه می‌دهد.
var BROADCAST_PAGE = 100;
var BROADCAST_BUDGET_MS = 240000;

// شبکه‌ی اطمینان: در هر اجرا حداکثر چند گفت‌وگوی تازه بررسی شود.
var SWEEP_LIMIT = 100;

function doPost(e) {
  try {
    var body = JSON.parse(e.postData.contents);
    var secret = prop('PUSH_SECRET') || '';
    if (!secret || body.secret !== secret) {
      return json({ ok: false, error: 'unauthorized' });
    }

    var action = String(body.action || 'message');
    if (action === 'selftest') return selftest();
    if (action === 'broadcast') return broadcast(body);
    return notifyMessage(body);
  } catch (err) {
    return json({ ok: false, error: String(err) });
  }
}

function doGet() {
  return json({ ok: true, service: 'hamgap-push' });
}

// ---------- ۱. پوش پیام ----------

function notifyMessage(body) {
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
      } else if (isDeadToken(result.code)) {
        // توکن سوخته (اپ پاک شده یا گوشی عوض شده): از پروفایل پاکش می‌کنیم.
        deleteDevice(memberUid, token);
        removed++;
      }
    });
  });

  return json({ ok: true, sent: sent, removed: removed });
}

// ---------- ۲. اعلان عمومی مدیر ----------

/**
 * اعلان برای همه‌ی کاربران.
 *
 * ورودی: idToken مدیر، عنوان، متن، و یک شناسه‌ی اعلان. اسکریپت خودش بررسی می‌کند که
 * این شناسه در مجموعه‌ی admins باشد؛ پس دانستن آدرس اسکریپت برای کسی کافی نیست.
 *
 * کار صفحه‌صفحه انجام می‌شود: هر بار یک صفحه کاربر خوانده و برای گوشی‌هایشان پوش
 * فرستاده می‌شود. اگر وقت تمام شود، `done:false` و `cursor` برمی‌گردد و اپ مدیریت با
 * همان cursor ادامه می‌دهد؛ پس نه چیزی جا می‌ماند نه دوبار فرستاده می‌شود.
 */
function broadcast(body) {
  var idToken = String(body.idToken || '');
  var uid = uidOf(idToken);
  if (!uid) return json({ ok: false, error: 'unauthorized' });
  // توکن با خود Firestore بررسی می‌شود: خواندن سند مدیر با توکن کاربر فقط وقتی جواب
  // می‌دهد که توکن واقعی و امضاشده باشد و همین کاربر مدیر باشد. خواندن ادعای sub
  // به‌تنهایی کافی نیست، چون هر کسی می‌تواند یک JWT جعلی بسازد.
  if (!isAdmin(idToken, uid)) return json({ ok: false, error: 'not-admin' });

  var title = String(body.title || '').trim();
  var text = String(body.body || '').trim();
  if (!title && !text) return json({ ok: false, error: 'empty' });

  var announcementId = String(body.announcementId || '') || ('a' + Date.now());
  var pageToken = String(body.cursor || '');
  var start = Date.now();

  var users = 0;
  var tokens = 0;
  var sent = 0;
  var failed = 0;
  var removed = 0;
  var done = false;

  while (true) {
    var page = listUsers(pageToken, BROADCAST_PAGE);

    page.uids.forEach(function (targetUid) {
      users++;
      var devices;
      try {
        devices = deviceTokens(targetUid);
      } catch (err) {
        // یک کاربر خراب نباید کل اعلان را زمین بزند.
        failed++;
        return;
      }
      devices.forEach(function (token) {
        tokens++;
        var result = sendAnnouncement(token, {
          title: title,
          body: text,
          announcementId: announcementId
        });
        if (result.code === 200) {
          sent++;
        } else if (isDeadToken(result.code)) {
          deleteDevice(targetUid, token);
          removed++;
        } else {
          failed++;
        }
      });
    });

    pageToken = page.next;
    if (!pageToken) {
      done = true;
      break;
    }
    if (Date.now() - start > BROADCAST_BUDGET_MS) break;
  }

  if (done) {
    saveAnnouncement(announcementId, {
      title: title,
      body: text,
      sent: sent,
      failed: failed,
      by: uid
    });
  }

  return json({
    ok: true,
    done: done,
    cursor: pageToken,
    announcementId: announcementId,
    users: users,
    tokens: tokens,
    sent: sent,
    failed: failed,
    removed: removed
  });
}

function listUsers(pageToken, pageSize) {
  var url = fsBase() + 'users?pageSize=' + pageSize +
    (pageToken ? '&pageToken=' + encodeURIComponent(pageToken) : '');
  var res = UrlFetchApp.fetch(url, {
    headers: { Authorization: 'Bearer ' + adminToken() },
    muteHttpExceptions: true
  });
  if (res.getResponseCode() !== 200) {
    throw new Error('خواندن کاربران ناموفق بود (' + res.getResponseCode() + '): ' +
      res.getContentText());
  }
  var body = JSON.parse(res.getContentText());
  return {
    uids: (body.documents || []).map(function (doc) { return doc.name.split('/').pop(); }),
    next: body.nextPageToken || ''
  };
}

function isAdmin(idToken, uid) {
  if (!idToken || !uid) return false;
  // با توکن خود کاربر خوانده می‌شود تا Firestore امضایش را بررسی کند.
  return fsGet('admins/' + uid, idToken) !== null;
}

/** اعلان فرستاده‌شده در `announcements` می‌ماند تا پنل مدیریت تاریخچه داشته باشد. */
function saveAnnouncement(id, data) {
  var payload = {
    fields: {
      title: { stringValue: String(data.title || '') },
      body: { stringValue: String(data.body || '') },
      sent: { integerValue: String(data.sent || 0) },
      failed: { integerValue: String(data.failed || 0) },
      by: { stringValue: String(data.by || '') },
      sentAt: { timestampValue: new Date().toISOString() }
    }
  };
  return UrlFetchApp.fetch(fsBase() + 'announcements?documentId=' + encodeURIComponent(id), {
    method: 'post',
    contentType: 'application/json',
    headers: { Authorization: 'Bearer ' + adminToken() },
    payload: JSON.stringify(payload),
    muteHttpExceptions: true
  }).getResponseCode();
}

/** اعلان عمومی: بخش notification تا در پس‌زمینه هم خود اندروید نشانش بدهد. */
function sendAnnouncement(token, data) {
  var title = String(data.title || '') || 'هم‌گپ';
  var text = String(data.body || '');
  var note = { title: title };
  // بدنه‌ی خالی را FCM دوست ندارد؛ اگر متنی نیست فقط عنوان می‌رود.
  if (text) note.body = text;
  var res = UrlFetchApp.fetch(
    'https://fcm.googleapis.com/v1/projects/' + projectId() + '/messages:send',
    {
      method: 'post',
      contentType: 'application/json',
      headers: { Authorization: 'Bearer ' + adminToken() },
      payload: JSON.stringify({
        message: {
          token: token,
          notification: note,
          data: {
            type: 'broadcast',
            announcementId: String(data.announcementId || ''),
            title: title,
            body: text
          },
          android: {
            priority: 'high',
            notification: {
              channel_id: 'announcements',
              icon: 'ic_notification',
              default_vibrate_timings: true
            }
          }
        }
      }),
      muteHttpExceptions: true
    }
  );
  return { code: res.getResponseCode(), body: res.getContentText() };
}

// ---------- ۳. شبکه‌ی اطمینان ----------

/**
 * هر دقیقه یک‌بار صدا زده می‌شود (تریگرش را `setupSweepTrigger` می‌سازد).
 *
 * گفت‌وگوهایی که در این فاصله تازه شده‌اند را می‌بیند و اگر پوش آخرین پیامشان هنوز
 * نرفته باشد می‌فرستد. کلید ضدتکرار همان کلید مسیر پیام است، پس پیامی که اپ فرستنده
 * پوشش را فرستاده دوباره اعلان نمی‌گیرد.
 */
function sweepNewMessages() {
  var props = PropertiesService.getScriptProperties();
  var nowIso = new Date().toISOString();
  var since = props.getProperty('SWEEP_SINCE') || '';
  if (!since) {
    // اولین اجرا فقط نقطه‌ی شروع را می‌گذارد تا پیام‌های قدیمی ناگهان اعلان نشوند.
    props.setProperty('SWEEP_SINCE', nowIso);
    return;
  }

  var chats;
  try {
    chats = recentChats(since);
  } catch (err) {
    Logger.log('sweep: خواندن گفت‌وگوها ناموفق بود: ' + err);
    return;
  }
  if (!chats.length) {
    props.setProperty('SWEEP_SINCE', nowIso);
    return;
  }

  var cache = CacheService.getScriptCache();
  var newest = since;

  chats.forEach(function (chat) {
    try {
      if (chat.updatedAt && chat.updatedAt > newest) newest = chat.updatedAt;

      var sender = String(chat.lastSenderId || '');
      if (!sender) return;
      var members = (chat.memberIds || []).filter(function (m) { return m && m !== sender; });
      if (!members.length) return;

      var messageId = lastMessageId(chat.chatId);
      if (!messageId) return;
      if (cache.get('pushed_' + messageId)) return;

      var senderName = displayNameAdmin(sender) || 'هم‌گپ';
      var text = String(chat.lastText || '') || 'پیام تازه';

      members.forEach(function (memberUid) {
        deviceTokens(memberUid).forEach(function (token) {
          sendPush(token, {
            chatId: chat.chatId,
            peerUid: sender,
            senderName: senderName,
            text: text,
            messageId: messageId
          });
        });
      });
      cache.put('pushed_' + messageId, '1', 21600);
    } catch (err) {
      Logger.log('sweep: ' + chat.chatId + ' → ' + err);
    }
  });

  props.setProperty('SWEEP_SINCE', newest);
}

/** یک‌بار از ویرایشگر اجرا کن تا شبکه‌ی اطمینان هر دقیقه روشن شود. */
function setupSweepTrigger() {
  ScriptApp.getProjectTriggers().forEach(function (trigger) {
    if (trigger.getHandlerFunction() === 'sweepNewMessages') {
      ScriptApp.deleteTrigger(trigger);
    }
  });
  ScriptApp.newTrigger('sweepNewMessages').timeBased().everyMinutes(1).create();
  PropertiesService.getScriptProperties().setProperty('SWEEP_SINCE', new Date().toISOString());
  Logger.log('شبکه‌ی اطمینان روشن شد: هر دقیقه.');
}

/** گفت‌وگوهای تازه‌تر از `since`، به ترتیب زمان. */
function recentChats(since) {
  var res = UrlFetchApp.fetch(fsRunQueryUrl(''), {
    method: 'post',
    contentType: 'application/json',
    headers: { Authorization: 'Bearer ' + adminToken() },
    payload: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: 'chats' }],
        where: {
          fieldFilter: {
            field: { fieldPath: 'updatedAt' },
            op: 'GREATER_THAN',
            value: { timestampValue: since }
          }
        },
        orderBy: [{ field: { fieldPath: 'updatedAt' }, direction: 'ASCENDING' }],
        limit: SWEEP_LIMIT
      }
    }),
    muteHttpExceptions: true
  });
  if (res.getResponseCode() !== 200) {
    throw new Error(res.getResponseCode() + ' ' + res.getContentText());
  }
  var out = [];
  JSON.parse(res.getContentText()).forEach(function (row) {
    if (!row.document) return;
    var fields = plain(row.document.fields || {});
    out.push({
      chatId: row.document.name.split('/').pop(),
      updatedAt: String(fields.updatedAt || ''),
      lastSenderId: String(fields.lastSenderId || ''),
      lastText: String(fields.lastText || ''),
      memberIds: fields.memberIds || []
    });
  });
  return out;
}

/** شناسه‌ی آخرین پیام یک گفت‌وگو؛ برای ضدتکرار لازم است. */
function lastMessageId(chatId) {
  var res = UrlFetchApp.fetch(fsRunQueryUrl('chats/' + chatId), {
    method: 'post',
    contentType: 'application/json',
    headers: { Authorization: 'Bearer ' + adminToken() },
    payload: JSON.stringify({
      structuredQuery: {
        from: [{ collectionId: 'messages' }],
        orderBy: [{ field: { fieldPath: 'createdAt' }, direction: 'DESCENDING' }],
        limit: 1
      }
    }),
    muteHttpExceptions: true
  });
  if (res.getResponseCode() !== 200) return '';
  var rows = JSON.parse(res.getContentText());
  for (var i = 0; i < rows.length; i++) {
    if (rows[i].document) return rows[i].document.name.split('/').pop();
  }
  return '';
}

// ---------- Firestore ----------

function fsBase() {
  return 'https://firestore.googleapis.com/v1/projects/' + projectId() +
    '/databases/(default)/documents/';
}

/** آدرس runQuery؛ با مسیر خالی روی ریشه‌ی پایگاه داده کار می‌کند. */
function fsRunQueryUrl(parentPath) {
  return 'https://firestore.googleapis.com/v1/projects/' + projectId() +
    '/databases/(default)/documents' +
    (parentPath ? '/' + parentPath : '') + ':runQuery';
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

function displayNameAdmin(uid) {
  var doc = fsGet('users/' + uid, adminToken());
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

/** توکنی که دیگر معتبر نیست: اپ پاک شده یا گوشی عوض شده. */
function isDeadToken(code) {
  return code === 404 || code === 400;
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

/**
 * بررسی کامل از راه HTTP (همان مسیری که اپ‌ها می‌روند):
 *   POST {secret, action:'selftest'}
 * جواب می‌گوید کلید حساب سرویس و خواندن کاربران اوکی است یا نه.
 */
function selftest() {
  var out = { ok: true };
  try {
    out.serviceAccount = adminToken().length > 20 ? 'ok' : 'short';
  } catch (err) {
    out.ok = false;
    out.serviceAccountError = String(err);
  }
  try {
    out.usersReadable = listUsers('', 1).uids.length >= 0;
  } catch (err) {
    out.ok = false;
    out.usersError = String(err);
  }
  return json(out);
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
