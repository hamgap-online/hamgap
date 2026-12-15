/**************************************************
 * HAMGAP FILE STORAGE API
 * Google Drive + Hamgap
 *
 * نسخه‌ی مستقر (deployment) همین است. مقدار SECRET باید دقیقاً با
 * DriveUploader.SECRET در اپ یکی باشد، وگرنه هر آپلود «unauthorized» می‌گیرد.
 * بعد از هر تغییر: Deploy → Manage deployments → ویرایش → New version → Deploy
 * (همان deployment، تا آدرس /exec عوض نشود).
 **************************************************/

var SECRET = 'HG-7xP9mQ2vL8kR4wN6zT1aB5cY3uF0jD8';

var FOLDER_NAME = 'Hamgap Photos';

function doPost(e) {
  try {

    if (!e || !e.postData || !e.postData.contents) {
      return json({
        ok: false,
        error: 'empty request'
      });
    }

    var body = JSON.parse(e.postData.contents);

    // Authentication
    if (body.secret !== SECRET) {
      return json({
        ok: false,
        error: 'unauthorized'
      });
    }

    // Validate file data
    if (!body.data) {
      return json({
        ok: false,
        error: 'no data'
      });
    }

    // Maximum Base64 size: 8 MB (یعنی فایل واقعی حداکثر ۶ مگابایت)
    if (body.data.length > 8 * 1024 * 1024) {
      return json({
        ok: false,
        error: 'file too large'
      });
    }

    var folder = getFolder();

    var bytes = Utilities.base64Decode(body.data);

    var name = String(
      body.name || ('file-' + Date.now())
    ).replace(/[\\/:*?"<>|]/g, '_');

    var mime = String(
      body.mime || 'application/octet-stream'
    );

    var blob = Utilities.newBlob(
      bytes,
      mime,
      name
    );

    var file = folder.createFile(blob);

    // Public link access
    file.setSharing(
      DriveApp.Access.ANYONE_WITH_LINK,
      DriveApp.Permission.VIEW
    );

    var id = file.getId();

    return json({
      ok: true,
      id: id,
      name: file.getName(),
      mime: mime,
      url: 'https://drive.google.com/uc?export=download&id=' + id,
      imageUrl: mime.indexOf('image/') === 0
        ? 'https://lh3.googleusercontent.com/d/' + id + '=w1200'
        : ''
    });

  } catch (err) {

    return json({
      ok: false,
      error: String(err)
    });

  }
}

// Health check
function doGet() {
  return json({
    ok: true,
    service: 'hamgap-files',
    status: 'running'
  });
}

// Get or create folder
function getFolder() {

  var folders = DriveApp.getFoldersByName(
    FOLDER_NAME
  );

  return folders.hasNext()
    ? folders.next()
    : DriveApp.createFolder(FOLDER_NAME);

}

// JSON response
function json(obj) {

  return ContentService
    .createTextOutput(
      JSON.stringify(obj)
    )
    .setMimeType(
      ContentService.MimeType.JSON
    );

}
