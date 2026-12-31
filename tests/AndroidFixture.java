package com.xz1.notespace;
import android.app.Activity;import android.os.Bundle;import android.widget.TextView;import android.content.*;
import java.util.*;import java.net.*;import okhttp3.*;import java.nio.charset.StandardCharsets;import java.util.concurrent.atomic.AtomicBoolean;import org.json.*;
/** Test-only app, separate application ID and UID. No Internet permission or network calls. */
public final class AndroidFixture extends Activity{
 int n;TextView result;void ck(boolean b,String m){if(!b)throw new AssertionError(m);n++;}
 interface Checked{void run()throws Exception;}
 void reject(Checked run,String label)throws Exception{try{run.run();throw new AssertionError(label);}catch(AssertionError e){throw e;}catch(Exception ok){n++;}}
 @Override public void onCreate(Bundle b){super.onCreate(b);result=new TextView(this);result.setText("Running synthetic checks");result.setTextSize(22);setContentView(result);new Thread(()->{try{run();runOnUiThread(()->result.setText("PASS "+n+" Android fixture checks"));android.util.Log.i("NoteFixture","PASS "+n+" Android fixture checks");}catch(Throwable e){android.util.Log.e("NoteFixture","FAIL "+n,e);runOnUiThread(()->result.setText("FAIL "+n+" "+e.getClass().getSimpleName()+": "+e.getMessage()));}}).start();}
 void run()throws Exception{
  if(!getPackageName().equals("com.xz1.notespace.fixture"))throw new AssertionError("not fixture UID");deleteDatabase("notes-v1.db");
  NoteStore s=new NoteStore(this);Note n=Note.fresh("Read notes","alpha body","Reading","fiction");s.save(n);ck(s.get(n.id).sameSnapshot(n),"save & reload");
  Note e=s.get(n.id).edit("Read notes","edited body","Reading","fiction",true,false,false);s.save(e);ck(s.list("", "",1).size()==1,"pin filter");ck(s.list("edited","Reading",0).size()==1,"body notebook search");ck(s.list("fiction","",0).size()==1,"tag search");ck(s.list("notfound","",0).isEmpty(),"empty search");ck(s.notebooks().equals(Collections.singletonList("Reading")),"book list");
  Note tr=e.edit(e.title,e.body,e.book,e.tags,true,true,false);s.save(tr);ck(s.list("","",0).isEmpty()&&s.list("","",2).size()==1,"trash filter");s.save(tr.edit(tr.title,tr.body,tr.book,tr.tags,true,false,false));ck(s.list("","",0).size()==1,"restore");
  Note uns=Note.fresh("temp","","","");s.save(uns);s.save(uns.edit("","","","",false,false,true));ck(s.get(uns.id)==null,"unsynced permanent deletion");
  String backup=NoteCodec.backup(s.backup());ck(!backup.contains("password")&&!backup.contains("cipher")&&!backup.contains("head"),"backup contains no credentials or revision metadata");List<Note> parsed=NoteCodec.parseBackup(backup);ck(parsed.size()==1&&parsed.get(0).body.equals("edited body"),"JSON roundtrip");ck(s.importNotes(parsed)==0,"identical import skip");
  Note different=parsed.get(0).edit("different","incoming","Reading","tag",false,false,false);ck(s.importNotes(Collections.singletonList(different))==1,"conflicting import copies");ck(s.get(n.id).body.equals("edited body"),"import never overwrite");ck(s.list("incoming","",0).size()==1,"import copy discoverable");
  reject(()->NoteCodec.parseBackup("{\"format\":\"wrong\",\"notes\":[]}"),"bad backup format rejected");reject(()->NoteCodec.parseBackup("{\"format\":\"notespace-backup-1\",\"notes\":[{}]}"),"bad note rejected");
  s.snapshotDirty();Note base=s.get(n.id);ck(Note.uuid(base.head)&&!base.dirty,"snapshot remembers ancestry");Note local=base.edit(base.title,"local branch",base.book,base.tags,true,false,false);s.save(local);s.snapshotDirty();Note current=s.get(n.id);ck(!current.head.equals(base.head),"new local revision");
  Note other=new Note(base.id,base.title,"remote branch",base.book,base.tags,base.created,current.modified+1000,false,false,false,"",false);Revision r=new Revision(Note.uuid(),Collections.singletonList(base.head),other);String raw=NoteCodec.revision(r);ck(NoteCodec.parseRevision(raw).same(r),"revision JSON");
  NoteStore.Result merged=s.merge(Collections.singletonList(r));ck(merged.conflicts==1,"conflict detected");ck(s.list("local branch","",0).size()==1&&s.list("remote branch","",0).size()==1,"both edits present");ck(s.get(n.id).body.equals("remote branch"),"primary deterministic");ck(s.merge(Collections.singletonList(r)).conflicts==0,"idempotent sync");
  int before=s.list("","",0).size();Revision bad=new Revision(Note.uuid(),Collections.singletonList(Note.uuid()),Note.fresh("invalid","","",""));reject(()->s.merge(Collections.singletonList(bad)),"missing ancestry rejected");ck(s.list("","",0).size()==before&&s.get(n.id).body.equals("remote branch"),"failed merge rollback");
  Note main=s.get(n.id);s.save(main.edit("","","","",false,false,true));s.snapshotDirty();s.merge(Collections.emptyList());ck(s.get(n.id).deleted&&s.get(n.id).body.isEmpty(),"tombstone survives merge");ck(s.list("remote branch","",0).isEmpty(),"deleted hidden");
  s.close();NoteStore reopened=new NoteStore(this);ck(reopened.list("local branch","",0).size()==1,"SQLite reopen persists");reopened.close();
  URI root=DavAddress.collection("https://fixture.invalid/dav/NoteSpace/");String href=root.getPath()+r.filename();String xml="<d:multistatus xmlns:d=\"DAV:\"><d:response><d:href>"+href+"</d:href></d:response><d:response><d:href>https://other.invalid"+href+"</d:href></d:response><d:response><d:href>/dav/NoteSpace/other.txt</d:href></d:response></d:multistatus>";
  ck(DavClient.parseDirectory(root,xml.getBytes(StandardCharsets.UTF_8),new AtomicBoolean(false)).equals(Collections.singletonList(r.filename())),"safe PROPFIND href parse");
  reject(()->DavClient.parseDirectory(root,"<!DOCTYPE r [<!ENTITY x SYSTEM 'file:///etc/passwd'>]><r>&x;</r>".getBytes(StandardCharsets.UTF_8),new AtomicBoolean(false)),"DTD rejected");
  reject(()->DavClient.parseDirectory(root,"<html/>".getBytes(StandardCharsets.UTF_8),new AtomicBoolean(false)),"non-DAV rejected");
  reject(()->DavClient.parseDirectory(root,xml.getBytes(StandardCharsets.UTF_8),new AtomicBoolean(true)),"canceled parsing");
  // Verify actual OkHttp WebDAV requests without network or credentials outside this fixture.
  Secrets.Config fake=new Secrets.Config(root,"fixture-user","fixture-password");byte[] prop="<propfind/>".getBytes(StandardCharsets.UTF_8);
  Request propfind=DavClient.makeRequest(fake,"PROPFIND",root,prop,"application/xml",null);
  ck(propfind.method().equals("PROPFIND")&&"1".equals(propfind.header("Depth")),"actual WebDAV request supports PROPFIND");
  Request mk=DavClient.makeRequest(fake,"MKCOL",root,null,null,null);ck(mk.method().equals("MKCOL"),"actual WebDAV request supports MKCOL");
  URI child=URI.create(root.toString()+r.filename());Request put=DavClient.makeRequest(fake,"PUT",child,raw.getBytes(StandardCharsets.UTF_8),"application/json","*");ck("*".equals(put.header("If-None-Match")),"conditional immutable put");
  reject(()->DavClient.makeRequest(fake,"PUT",child,raw.getBytes(StandardCharsets.UTF_8),"application/json",null),"unconditional put refused");
  reject(()->DavClient.makeRequest(fake,"DELETE",child,null,null,null),"delete refused");
  reject(()->DavClient.makeRequest(fake,"GET",URI.create("https://other.invalid/dav/NoteSpace/"+r.filename()),null,null,null),"off origin refused");
  reject(()->DavClient.makeRequest(fake,"GET",URI.create("https://fixture.invalid/other/"+r.filename()),null,null,null),"off folder refused");
  OkHttpClient http=DavClient.client();ck(!http.followRedirects()&&!http.followSslRedirects()&&!http.retryOnConnectionFailure(),"no redirects or automatic retries");
  Secrets sec=new Secrets(this);sec.clear();ck(sec.read()==null,"no default connection");sec.save(root.toString(),"fixture-user","fixture-password-01");ck(sec.read().password.equals("fixture-password-01"),"Keystore roundtrip");ck(!sec.p.getString("cipher","").contains("fixture-password-01")&&sec.p.getString("iv","").length()>8,"encrypted storage");
  sec.save(root.toString(),"fixture-user","");ck(sec.read().password.equals("fixture-password-01"),"blank same identity retains");reject(()->sec.save("https://fixture.invalid/other/","fixture-user",""),"changed URL requires password");ck(sec.read().root.equals(root),"failed identity change preserves old config");
  reject(()->sec.save(root.toString(),"fixture-other",""),"changed user requires password");ck(sec.read().user.equals("fixture-user"),"original user preserved");Secrets second=new Secrets(this);ck(second.read().password.equals("fixture-password-01"),"new store reads encrypted state");ck(second.clear()&&second.read()==null,"clear connection");
 }
}
