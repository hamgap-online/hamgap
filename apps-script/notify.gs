// پل اعلان هم‌گپ روی OneSignal.
//
// اپ بعد از هر پیام این آدرس را با `action: 'notify'` صدا می‌زند و اسکریپت با کلید
// OneSignal برای طرف مقابل اعلان می‌فرستد. اپ مدیریت هم برای «پیام عمومی» همین مسیر را
// با `kind: 'broadcast'` صدا می‌زند. هیچ کلید OneSignal در اپ نمی‌ماند.
//
// پیش‌نیازها (یک‌بار) در Project Settings → Script properties:
//   ONESIGNAL_APP_ID  → شناسه‌ی اپ در OneSignal
//   ONESIGNAL_KEY     → REST API Key از OneSignal
//   SECRET            → همان کلید مشترک پل که در `Code.gs` هم هست
//
// شناسه‌ی هر کاربر در OneSignal همان uid فایربیس است (OneSignal.login(uid))، پس برای
// فرستادن اعلان به یک نفر کافی است external_id او را بدهیم و به توکن گوشی کاری نداریم.

var FS_BASE = 'https://firestore.googleapis.com/v1/projects/hamgap-bc35b/databases/(default)/documents/';
var OS_API = 'https://api.onesignal.com/notifications';

/** ورودی `action: 'notify'`؛ مسیر پیام و اطلاعیه را جدا می‌کند. */
function handleNotify(body) {
  var idToken = String(body.idToken || '');
  if (!idToken) return { ok: false, error: 'missing' };
  if (String(body.kind || 'message') === 'broadcast') {
    return notifyBroadcast(body, idToken);
  }
  return notifyMessage(body, idToken);
}

/**
 * اعلان یک پیام تازه برای طرف مقابل.
 *
 * سند گفت‌وگو با توکن خود فرستنده خوانده می‌شود، پس اگر عضو گفت‌وگو نباشد قوانین
 * Firestore ردش می‌کنند. فقط کسی که آخرین پیام را فرستاده می‌تواند اعلان بخواهد، و هر
 * پیام با شناسه‌اش یک‌بار اعلان می‌شود.
 */
function notifyMessage(body, idToken) {
  var chatId = String(body.chatId || '');
  var messageId = String(body.messageId || '');
  if (!chatId) return { ok: false, error: 'missing' };

  var cache = CacheService.getScriptCache();
  if (messageId && cache.get('msg_' + messageId)) {
    return { ok: true, skipped: 'already' };
  }

  var doc = fsGet('chats/' + encodeURIComponent(chatId), idToken);
  if (!doc) return { ok: false, error: 'forbidden' };
  var chat = plain(doc.fields || {});

  var uid = uidOf(idToken);
  if (!uid || chat.lastSenderId !== uid) {
    return { ok: true, skipped: 'not-latest-sender' };
  }

  // کسانی که این گفت‌وگو را بی‌صدا کرده‌اند اعلان نمی‌گیرند.
  var muted = chat.mutedBy || [];
  var members = (chat.memberIds || []).filter(function (member) {
    return member && member !== uid && muted.indexOf(member) === -1;
  });
  if (!members.length) return { ok: true, skipped: 'no-recipient' };

  var senderName = displayName(uid, idToken) || 'هم‌گپ';
  var text = String(chat.lastText || '') || 'پیام تازه';
  if (messageId) cache.put('msg_' + messageId, '1', 21600);

  var sent = 0;
  var failed = 0;
  members.forEach(function (memberUid) {
    var result = sendOneSignal({
      target_channel: 'push',
      include_aliases: { external_id: [memberUid] },
      headings: { en: senderName, fa: senderName },
      contents: { en: text, fa: text },
      data: {
        type: 'message',
        chatId: chatId,
        peerUid: uid,
        senderName: senderName,
        text: text
      },
      // همه‌ی پیام‌های یک گفت‌وگو زیر هم جمع می‌شوند، نه یک اعلان برای هر پیام.
      // collapse_id عمداً نیست: اگر باشد، هر اعلان تازه جای قبلی را می‌گیرد و
      // شمارنده‌ی «N پیام تازه» هیچ‌وقت بالا نمی‌رود.
      android_group: chatId,
      android_group_message: {
        en: '$[notif_count] new messages',
        fa: '$[notif_count] پیام تازه'
      },
      idempotency_key: messageId ? idemKey('msg|' + messageId + '|' + memberUid) : undefined,
      ttl: 2419200,
      priority: 10
    });
    if (result.ok) sent++; else failed++;
  });

  return { ok: true, sent: sent, failed: failed };
}

/**
 * پیام عمومی مدیر: یک اعلان برای همه‌ی مشترک‌ها.
 *
 * فقط مدیر اجازه دارد؛ سند `admins/{uid}` با توکن خودش خوانده می‌شود و قوانین Firestore
 * به غیرمدیر جواب نمی‌دهند. سند اطلاعیه هم با همان توکن خوانده و مهر می‌شود.
 */
function notifyBroadcast(body, idToken) {
  var broadcastId = String(body.broadcastId || '');
  if (!broadcastId) return { ok: false, error: 'missing' };

  var uid = uidOf(idToken);
  if (!uid) return { ok: false, error: 'no-user' };
  if (!fsGet('admins/' + encodeURIComponent(uid), idToken)) {
    return { ok: false, error: 'not-admin' };
  }

  var cache = CacheService.getScriptCache();
  var lock = 'bcast_' + broadcastId;
  if (cache.get(lock)) return { ok: true, skipped: 'busy' };
  cache.put(lock, '1', 120);

  var doc = fsGet('broadcasts/' + encodeURIComponent(broadcastId), idToken);
  if (!doc) return { ok: false, error: 'not-found' };
  var data = plain(doc.fields || {});
  if (data.sentAt) return { ok: true, skipped: 'already' };

  var title = String(data.title || 'هم‌گپ');
  var text = String(data.body || '') || 'اطلاعیه‌ی تازه';
  var result = sendOneSignal({
    target_channel: 'push',
    included_segments: ['Subscribed Users'],
    headings: { en: title, fa: title },
    contents: { en: text, fa: text },
    data: {
      type: 'broadcast',
      broadcastId: broadcastId,
      title: title,
      body: text,
      link: String(data.link || '')
    },
    idempotency_key: idemKey('bcast|' + broadcastId),
    ttl: 86400
  });

  markBroadcastSent(broadcastId, idToken, result.ok ? (result.recipients || 0) : 0,
    result.ok ? 0 : 1);
  cache.remove(lock);
  return result.ok
    ? { ok: true, sent: result.recipients || 0 }
    : { ok: false, error: 'onesignal', detail: result.body };
}

/** مهر ارسال و شمار گیرنده‌ها را روی سند اطلاعیه می‌گذارد (با توکن خود مدیر). */
function markBroadcastSent(broadcastId, idToken, sent, failed) {
  var url = FS_BASE + 'broadcasts/' + encodeURIComponent(broadcastId) +
    '?updateMask.fieldPaths=sentAt' +
    '&updateMask.fieldPaths=sentCount' +
    '&updateMask.fieldPaths=failCount';
  UrlFetchApp.fetch(url, {
    method: 'patch',
    contentType: 'application/json',
    headers: { Authorization: 'Bearer ' + idToken },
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

/**
 * کلید یکتای تکرارنشدنی به قالب UUID (نسخه ۴) از یک رشته.
 *
 * OneSignal کلید idempotency را فقط در قالب RFC 9562 UUID می‌پذیرد؛ شناسه‌ی پیام
 * فایربیس چنین قالبی ندارد، پس با هش آن یک UUID ثابت می‌سازیم: همان پیام همیشه
 * همان کلید را می‌دهد، پس تکرار درخواست اعلان دوباره فرستاده نمی‌شود.
 */
function idemKey(seed) {
  var digest = Utilities.computeDigest(
    Utilities.DigestAlgorithm.MD5, String(seed), Utilities.Charset.UTF_8);
  var hex = '';
  for (var i = 0; i < digest.length; i++) {
    var b = (digest[i] + 256) % 256;
    hex += (b < 16 ? '0' : '') + b.toString(16);
  }
  // بیت‌های نسخه (۴) و variant را طبق RFC ست می‌کنیم.
  hex = hex.slice(0, 12) + '4' + hex.slice(13, 16) + '8' + hex.slice(17);
  return hex.slice(0, 8) + '-' + hex.slice(8, 12) + '-' + hex.slice(12, 16) +
    '-' + hex.slice(16, 20) + '-' + hex.slice(20, 32);
}

// ---------- OneSignal ----------

/** یک درخواست به OneSignal. پاسخ ۲۰۰ یعنی پذیرفته شد. */
function sendOneSignal(payload) {
  var appId = prop('ONESIGNAL_APP_ID');
  var key = prop('ONESIGNAL_KEY');
  if (!appId || !key) {
    throw new Error('ONESIGNAL_APP_ID یا ONESIGNAL_KEY در Script properties تنظیم نشده');
  }
  payload.app_id = appId;
  Object.keys(payload).forEach(function (name) {
    if (payload[name] === undefined) delete payload[name];
  });

  var res = UrlFetchApp.fetch(OS_API, {
    method: 'post',
    contentType: 'application/json',
    headers: { Authorization: 'Key ' + key },
    payload: JSON.stringify(payload),
    muteHttpExceptions: true
  });
  var code = res.getResponseCode();
  var text = res.getContentText();
  if (code < 200 || code >= 300) return { ok: false, code: code, body: text };

  var parsed = {};
  try {
    parsed = JSON.parse(text);
  } catch (err) {
    parsed = {};
  }
  return { ok: true, id: parsed.id || '', recipients: Number(parsed.recipients || 0) };
}

/** آزمایش یک‌کلیکی از داخل ویرایشگر: یک اعلان آزمایشی به خودت می‌فرستد. */
function testOneSignal() {
  try {
    var result = sendOneSignal({
      target_channel: 'push',
      included_segments: ['Subscribed Users'],
      headings: { fa: 'آزمایش هم‌گپ', en: 'Hamgap test' },
      contents: { fa: 'اگر این را دیدی، پل اعلان درست کار می‌کند.', en: 'Bridge works.' }
    });
    Logger.log(result.ok ? 'فرستاده شد: ' + JSON.stringify(result) : 'خطا: ' + result.body);
  } catch (err) {
    Logger.log('خطا: ' + err);
  }
}

// ---------- Firestore و کمک‌ها ----------

function fsGet(path, token) {
  var res = UrlFetchApp.fetch(FS_BASE + path, {
    headers: { Authorization: 'Bearer ' + token },
    muteHttpExceptions: true
  });
  if (res.getResponseCode() !== 200) return null;
  return JSON.parse(res.getContentText());
}

function displayName(uid, idToken) {
  var doc = fsGet('users/' + encodeURIComponent(uid), idToken);
  return doc ? String(plain(doc.fields || {}).displayName || '') : '';
}

/** شناسه‌ی کاربر از توکن؛ امضایش این‌جا بررسی نمی‌شود و Firestore آن را بررسی می‌کند. */
function uidOf(idToken) {
  try {
    var payload = idToken.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    return String(JSON.parse(Utilities.newBlob(Utilities.base64Decode(payload)).getDataAsString()).sub || '');
  } catch (err) {
    return '';
  }
}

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
  Object.keys(fields || {}).forEach(function (key) {
    out[key] = valueOf(fields[key]);
  });
  return out;
}

function prop(name) {
  return PropertiesService.getScriptProperties().getProperty(name) || '';
}
