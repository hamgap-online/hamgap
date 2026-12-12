// پل آپلود عکس: اپ عکس را به این اسکریپت می‌فرستد، اسکریپت آن را در پوشه‌ی
// «Hamgap Photos» درایو خودت ذخیره می‌کند و لینک عمومی‌اش را برمی‌گرداند.
// فقط لینک در Firestore می‌ماند، نه خود عکس.

var SECRET = 'CHANGE_ME_TO_A_LONG_RANDOM_WORD';
var FOLDER_NAME = 'Hamgap Photos';

function doPost(e) {
  try {
    var body = JSON.parse(e.postData.contents);
    if (body.secret !== SECRET) {
      return json({ ok: false, error: 'unauthorized' });
    }
    if (!body.data) {
      return json({ ok: false, error: 'no data' });
    }
    var folder = getFolder();
    var bytes = Utilities.base64Decode(body.data);
    var name = (body.name || ('photo-' + Date.now())) + '.jpg';
    var file = folder.createFile(Utilities.newBlob(bytes, 'image/jpeg', name));
    file.setSharing(DriveApp.Access.ANYONE_WITH_LINK, DriveApp.Permission.VIEW);
    return json({
      ok: true,
      id: file.getId(),
      url: 'https://lh3.googleusercontent.com/d/' + file.getId() + '=w1200'
    });
  } catch (err) {
    return json({ ok: false, error: String(err) });
  }
}

function doGet() {
  return json({ ok: true, service: 'hamgap-photos' });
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
