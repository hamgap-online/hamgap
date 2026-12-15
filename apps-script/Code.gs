// پل هم‌گپ: دو کار از این اسکریپت انجام می‌شود.
//
// ۱) آپلود فایل: اپ هر فایلی (عکس، PDF، زیپ، صدا و…) را می‌فرستد، اسکریپت آن را با نام
//    و نوع واقعی در پوشه‌ی «Hamgap Photos» درایو ذخیره می‌کند و لینک عمومی‌اش را
//    برمی‌گرداند. فقط لینک در Firestore می‌ماند، نه خود فایل.
// ۲) اعلان: با `action: 'notify'` همین آدرس یک اعلان هم می‌فرستد (فایل `notify.gs`).
//
// بعد از هر تغییر: Deploy → Manage deployments → ویرایش → New version → Deploy.
// آدرس /exec همان می‌ماند، پس لازم نیست چیزی در اپ عوض شود.

var SECRET = 'CHANGE_ME_TO_A_LONG_RANDOM_WORD';
var FOLDER_NAME = 'Hamgap Photos';

function doPost(e) {
  try {
    var body = JSON.parse(e.postData.contents);
    if (body.secret !== SECRET) {
      return json({ ok: false, error: 'unauthorized' });
    }
    // اعلان (OneSignal) مسیر جدا دارد و فایلش notify.gs است.
    if (String(body.action || '') === 'notify') {
      return json(handleNotify(body));
    }
    if (!body.data) {
      return json({ ok: false, error: 'no data' });
    }
    var folder = getFolder();
    var bytes = Utilities.base64Decode(body.data);
    var name = body.name || ('file-' + Date.now());
    var mime = body.mime || 'application/octet-stream';
    var file = folder.createFile(Utilities.newBlob(bytes, mime, name));
    file.setSharing(DriveApp.Access.ANYONE_WITH_LINK, DriveApp.Permission.VIEW);
    var id = file.getId();
    return json({
      ok: true,
      id: id,
      name: name,
      mime: mime,
      // لینک دانلود برای هر نوع فایل
      url: 'https://drive.google.com/uc?export=download&id=' + id,
      // برای عکس‌ها لینک CDN تصویر هم برمی‌گردد تا حباب عکس سریع باز شود
      imageUrl: mime.indexOf('image/') === 0
        ? ('https://lh3.googleusercontent.com/d/' + id + '=w1200')
        : ''
    });
  } catch (err) {
    return json({ ok: false, error: String(err) });
  }
}

function doGet() {
  return json({ ok: true, service: 'hamgap-bridge' });
}

function getFolder() {
  var folders = DriveApp.getFoldersByName(FOLDER_NAME);
  return folders.hasNext() ? folders.next() : DriveApp.createFolder(FOLDER_NAME);
}

function json(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
