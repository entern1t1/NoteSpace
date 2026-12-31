from pathlib import Path
import xml.etree.ElementTree as ET
p=Path(__file__).resolve().parents[1]
src=p/'app/src/main/java/com/xz1/notespace'
m=ET.parse(p/'app/src/main/AndroidManifest.xml').getroot();ns='{http://schemas.android.com/apk/res/android}';app=m.find('application')
a=(src/'MainActivity.java').read_text(encoding='utf8');d=(src/'DavClient.java').read_text(encoding='utf8');s=(src/'Secrets.java').read_text(encoding='utf8');st=(src/'NoteStore.java').read_text(encoding='utf8');c=(src/'NoteCodec.java').read_text(encoding='utf8')
u=(src/'ReleaseUpdater.java').read_text(encoding='utf8')
checks=[
 {x.get(ns+'name') for x in m.findall('uses-permission')}=={'android.permission.INTERNET'},
 app.get(ns+'allowBackup')=='false',app.get(ns+'usesCleartextTraffic')=='false',
 not app.findall('service') and not app.findall('receiver'),
 'new ListView(this)' in a and 'BaseAdapter' in a,
 'main.postDelayed(pendingSave,550)' in a and 'onPause(){resumed=false;flush()' in a and 'onSaveInstanceState(Bundle b){flush()' in a,
 'SQLiteOpenHelper' in st and 'd.beginTransaction()' in st and 'd.setTransactionSuccessful()' in st,
 'substr(b,1,240)' in st and 'instr(lower(b),lower(?))' in st,
 'ACTION_CREATE_DOCUMENT' in a and 'ACTION_OPEN_DOCUMENT' in a,
 'NoteCodec.backup(store.backup())' in a and 'NoteCodec.parseBackup' in a,
 '导入副本' in st and 'old.sameContent(n)' in st,
 '永久删除这条笔记' in a and '回收站' in a and 'move.run()' in a,
 '不是安全擦除' in a and '已同步的历史版本文件可能仍保留' in a,
 'Markdown 预览' in a and 'SpannableStringBuilder' in a and 'WebView' not in a,
 'android.permission.INTERNET' in (p/'app/src/main/AndroidManifest.xml').read_text(encoding='utf8'),
 'AndroidKeyStore' in s and 'AES/GCM/NoPadding' in s and 'updateAAD' in s,
 'old.root.toString().equals(u)' in s and 'old.user.equals(name)' in s,
 'pw.setSaveEnabled(false)' in a and 'FLAG_SECURE' in a,
 'secrets.save(' in a and '保存连接不会联网' in a,
 '手动同步笔记？' in a and 'setPositiveButton("同步"' in a,
 'followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)' in d and 'OkHttpClient' in d and 'hostnameVerifier(' not in d and 'sslSocketFactory(' not in d,
 'If-None-Match' in d and 'request("PUT",target,body,"application/json; charset=utf-8","*"' in d,
 'visible.same(r)' in d and 'put.code!=412' in d,
 'present.containsAll(r.parents)' in d and 'store.snapshotDirty()' in d and 'store.merge(remote)' in d,
 'request("DELETE"' not in d and 'request("MOVE"' not in d,
 '<!DOCTYPE' in d and '<!ENTITY' in d,
 'MAX_SYNC_BYTES' in d and 'MAX_FILE_BYTES' in d and 'MAX_LIST_BYTES' in d,
 'MAX_BACKUP_BYTES' in c and 'format","notespace-backup-1"' in c and 'password' not in c and 'cipher' not in c,
 'https://github.com/entern1t1/NoteSpace/releases' in a and 'R.drawable.author_avatar' in a,
 (p/'app/src/main/res/drawable-nodpi/author_avatar.jpg').stat().st_size==3575,
  'com.squareup.okhttp3:okhttp:4.12.0' in (p/'app/build.gradle').read_text() and (p/'app/build.gradle').read_text().count('implementation ')==1,
 'method.equals("PUT")&&!collection&&"*".equals(condition)' in d and 'DavAddress.child(cfg.root,uri.toString())' in d,
 'body.hasFocus()&&root.getHeight()<dp(340)' in a and 'title.setVisibility(vis)' in a and 'editorMeta.setVisibility(vis)' in a,
 'updateEditorCompact()' in a and 'addOnGlobalLayoutListener' in a,
 'emptyHeading.setText(' in a and 'emptyDetail.setText(' in a,
 'screen.equals("home")&&(searchBox==null||!searchBox.hasFocus())' in a and 'resumed&&!closed&&!busy' in a,
 'ReleaseUpdater.schedule(this,"NoteSpace",this::mayAutoUpdate)' in a and 'ReleaseUpdater.check(this,"NoteSpace",true' in a,
 u.count('!allowed.getAsBoolean()')>=2 and 'a.hasWindowFocus()&&allowed.getAsBoolean()' in u,
 'https://api.github.com/repos/entern1t1/' in u and 'setInstanceFollowRedirects(false)' in u,
 'ACTION_VIEW' in u and 'REQUEST_INSTALL_PACKAGES' not in u and 'android.permission' not in u,
 '256*1024' in u and 'setConnectTimeout(5000)' in u and 'setReadTimeout(6000)' in u,
 'compare(tag,current)<=0' in u and 'page.equals(r.optString("html_url"))' in u and 'url.equals(root+"download/"+tag+"/"+name)' in u,
 'section(content,"版本更新");setting(content,"检查更新"' in a and a.count('setting(content,"检查更新"')==1 and a.index('setting(content,"检查更新"')<a.index('section(content,"外观")'),
]
assert all(checks),[i+1 for i,v in enumerate(checks) if not v]
print(len(checks),'native local persistence/privacy/cloud integration source guards passed')
