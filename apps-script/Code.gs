/**************************************************
 * HAMGAP FILE STORAGE API
 * Google Drive + Hamgap
 *
 * نسخه‌ی چندحسابی: همین اسکریپت را در هر حساب گوگل جدا دیپلوی کن، آدرس /exec و
 * رمز مشترک همان حساب را در پنل مدیریت (بخش «حساب‌های ذخیره‌سازی») ثبت کن و
 * هرکدام را که خواستی فعال کن. فایل‌های تازه در همان حساب فعال ذخیره می‌شوند و
 * فایل‌های قبلی در حساب قبلی می‌مانند.
 *
 * مقدار SECRET هر حساب باید دقیقاً با رمزی که در پنل مدیریت برای همان حساب
 * گذاشته می‌شود یکی باشد، وگرنه هر آپلود «unauthorized» می‌گیرد.
 *
 * بعد از هر تغییر: Deploy → Manage deployments → ویرایش → New version → Deploy
 * (همان deployment، تا آدرس /exec عوض نشود).
 **************************************************/

/**
 * رمز مشترک این پل.
 *
 * جای «×××» رمز خودت را بگذار: فقط حروف و ارقام لاتین، حداقل ۲۰ نویسه.
 * همین رمز را در پنل مدیریت، برای همین حساب، در فیلد «رمز مشترک» بگذار.
 *
 * تا وقتی این خط همان HG-××× بماند، پل هیچ آپلودی را قبول نمی‌کند؛ این‌طور
 * یک دیپلوی فراموش‌شده پل باز و بی‌رمز نمی‌شود.
 */
var SECRET = 'HG-×××';

/**
 * نام پوشه‌ی درایو. اختیاری است:
 * - اگر در پنل مدیریت برای حساب نام پوشه بگذاری، همان استفاده می‌شود و این مقدار
 *   کنار گذاشته می‌شود.
 * - اگر هیچ‌جا نامی نباشد، همین «Hamgap Photos» به کار می‌رود.
 * - اگر پوشه وجود نداشته باشد، خودکار ساخته می‌شود؛ نام اشتباه هم خطا نمی‌دهد،
 *   فقط فایل‌ها در پوشه‌ی تازه‌ای با همان نام اشتباه ذخیره می‌شوند.
 */
var FOLDER_NAME = 'Hamgap Photos';

// نسخه‌ی پل؛ پنل مدیریت آن را در جواب تست اتصال نشان می‌دهد.
var VERSION = '2';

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
    if (!secretReady()) {
      return json({
        ok: false,
        error: 'secret not set'
      });
    }

    if (body.secret !== SECRET) {
      return json({
        ok: false,
        error: 'unauthorized'
      });
    }

    // تست اتصال از راه POST (اختیاری؛ doGet هم همین را جواب می‌دهد)
    if (body.action === 'ping') {
      var info = accountInfo();
      return json({
        ok: true,
        service: 'hamgap-files',
        status: 'running',
        version: VERSION,
        account: info.account,
        folder: info.folder,
        storageUsed: info.storageUsed,
        storageLimit: info.storageLimit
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

    var folder = getFolder(body.folder);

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
      account: accountEmail(),
      folder: folder.getName(),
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

/**
 * Health check.
 *
 * بدون secret فقط می‌گوید سرویس بالاست (مثل نسخه‌های قبلی). با secret همان
 * اطلاعاتی را می‌دهد که پنل مدیریت برای «تست اتصال» لازم دارد: کدام حساب، کدام
 * پوشه و چقدر از فضا پر شده است.
 */
function doGet(e) {
  var params = (e && e.parameter) || {};
  var secret = params.secret || '';

  if (!secretReady()) {
    return json({
      ok: false,
      error: 'secret not set'
    });
  }

  if (secret && secret !== SECRET) {
    return json({
      ok: false,
      error: 'unauthorized'
    });
  }

  if (!secret) {
    return json({
      ok: true,
      service: 'hamgap-files',
      status: 'running'
    });
  }

  var info = accountInfo();

  return json({
    ok: true,
    service: 'hamgap-files',
    status: 'running',
    version: VERSION,
    account: info.account,
    folder: info.folder,
    storageUsed: info.storageUsed,
    storageLimit: info.storageLimit
  });
}

/**
 * رمز واقعی گذاشته شده یا هنوز همان جای‌نگهدار (HG-××× / HG-xxx) است.
 * پل تا رمز عوض نشود هیچ کاری نمی‌کند.
 */
function secretReady() {
  if (typeof SECRET !== 'string') {
    return false;
  }
  var value = SECRET.trim();
  if (value.length < 8) {
    return false;
  }
  // «×» نشانه‌ی جای‌نگهدار است، نه رمز.
  if (value.indexOf('×') !== -1) {
    return false;
  }
  return value.toLowerCase() !== 'hg-xxx';
}

/** ایمیل حسابی که این اسکریپت با آن اجرا می‌شود (صاحب همان درایو). */
function accountEmail() {
  try {
    return Session.getEffectiveUser().getEmail()
      || Session.getActiveUser().getEmail()
      || '';
  } catch (err) {
    return '';
  }
}

/** اطلاعات حساب برای تست اتصال: ایمیل، نام پوشه و فضای مصرفی. */
function accountInfo() {
  var used = -1;
  var limit = -1;

  try {
    used = DriveApp.getStorageUsed();
    limit = DriveApp.getStorageLimit();
  } catch (err) {
    used = -1;
    limit = -1;
  }

  return {
    account: accountEmail(),
    folder: getFolder('').getName(),
    storageUsed: used,
    storageLimit: limit
  };
}

// Get or create folder
function getFolder(name) {

  var folderName = String(
    name || FOLDER_NAME
  ).replace(/[\\/:*?"<>|]/g, '_');

  if (!folderName) {
    folderName = FOLDER_NAME;
  }

  var folders = DriveApp.getFoldersByName(
    folderName
  );

  return folders.hasNext()
    ? folders.next()
    : DriveApp.createFolder(folderName);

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
