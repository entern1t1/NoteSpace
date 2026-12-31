package com.xz1.notespace;
import android.content.*;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
/** Native SQLite storage. All writes transactional; list rows only load a small preview. */
final class NoteStore extends SQLiteOpenHelper {
 static final String[] F={"id","t","b","book","tags","created","modified","pinned","trash","deleted","head","dirty"};
 NoteStore(Context c){super(c.getApplicationContext(),"notes-v1.db",null,1);}
 @Override public void onConfigure(SQLiteDatabase db){super.onConfigure(db);try(Cursor c=db.rawQuery("PRAGMA secure_delete=ON",null)){if(!c.moveToFirst()||c.getInt(0)!=1)throw new SQLiteException("无法配置本地存储");}}
 @Override public void onCreate(SQLiteDatabase db){
  db.execSQL("CREATE TABLE notes(id TEXT PRIMARY KEY,t TEXT NOT NULL,b TEXT NOT NULL,book TEXT NOT NULL,tags TEXT NOT NULL,created INTEGER NOT NULL,modified INTEGER NOT NULL,pinned INTEGER NOT NULL,trash INTEGER NOT NULL,deleted INTEGER NOT NULL,head TEXT NOT NULL,dirty INTEGER NOT NULL)");
  db.execSQL("CREATE INDEX note_list ON notes(deleted,trash,pinned,modified)");
  db.execSQL("CREATE TABLE revisions(rid TEXT PRIMARY KEY,nid TEXT NOT NULL,j TEXT NOT NULL)");db.execSQL("CREATE INDEX rev_note ON revisions(nid)");
 }
 @Override public void onUpgrade(SQLiteDatabase db,int old,int newer){throw new IllegalStateException("不支持的数据库版本");}
 static Note read(Cursor c){return new Note(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getLong(5),c.getLong(6),c.getInt(7)!=0,c.getInt(8)!=0,c.getInt(9)!=0,c.getString(10),c.getInt(11)!=0);}
 Note get(SQLiteDatabase db,String id){try(Cursor c=db.query("notes",F,"id=?",new String[]{id},null,null,null)){return c.moveToFirst()?read(c):null;}}
 synchronized Note get(String id){return get(getReadableDatabase(),id);}
 long count(SQLiteDatabase db,String table){return DatabaseUtils.queryNumEntries(db,table);}
 void put(SQLiteDatabase db,Note n){
  ContentValues v=new ContentValues();v.put("id",n.id);v.put("t",n.title);v.put("b",n.body);v.put("book",n.book);v.put("tags",n.tags);v.put("created",n.created);v.put("modified",n.modified);v.put("pinned",n.pinned?1:0);v.put("trash",n.trash?1:0);v.put("deleted",n.deleted?1:0);v.put("head",n.head);v.put("dirty",n.dirty?1:0);
  if(db.insertWithOnConflict("notes",null,v,SQLiteDatabase.CONFLICT_REPLACE)<0)throw new SQLiteException("笔记保存失败");
 }
 synchronized void save(Note n){SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{
  Note old=get(d,n.id);if(old==null&&count(d,"notes")>=Note.MAX_NOTES)throw new IllegalStateException("最多保存2000条笔记及删除记录");
  // A note never synced can be permanently removed without publishing a tombstone.
  if(n.deleted&&n.head.isEmpty())d.delete("notes","id=?",new String[]{n.id});else put(d,n);
  d.setTransactionSuccessful();
 }finally{d.endTransaction();}}
 synchronized List<Note> list(String q,String notebook,int filter){
  SQLiteDatabase d=getReadableDatabase();StringBuilder where=new StringBuilder("deleted=0 AND trash=?");ArrayList<String> args=new ArrayList<>();args.add(filter==2?"1":"0");
  if(filter==1)where.append(" AND pinned=1");
  if(!notebook.isEmpty()&&filter!=2){where.append(" AND book=?");args.add(notebook);}
  if(!q.trim().isEmpty()){String s=q.trim();where.append(" AND (instr(lower(t),lower(?))>0 OR instr(lower(b),lower(?))>0 OR instr(lower(book),lower(?))>0 OR instr(lower(tags),lower(?))>0)");for(int i=0;i<4;i++)args.add(s);}
  String[] f=F.clone();f[2]="substr(b,1,240)";ArrayList<Note> out=new ArrayList<>();try(Cursor c=d.query("notes",f,where.toString(),args.toArray(new String[0]),null,null,"pinned DESC,modified DESC,id")){while(c.moveToNext())out.add(read(c));}return out;
 }
 synchronized List<String> notebooks(){List<String> out=new ArrayList<>();try(Cursor c=getReadableDatabase().rawQuery("SELECT DISTINCT book FROM notes WHERE deleted=0 AND trash=0 AND book<>'' ORDER BY book",null)){while(c.moveToNext())out.add(c.getString(0));}return out;}
 synchronized List<Note> backup(){ArrayList<Note> out=new ArrayList<>();long bytes=0;try(Cursor c=getReadableDatabase().query("notes",F,"deleted=0",null,null,null,"modified DESC")){while(c.moveToNext()){Note n=read(c);bytes+=n.body.getBytes(StandardCharsets.UTF_8).length+n.title.getBytes(StandardCharsets.UTF_8).length+1024;if(bytes>NoteCodec.MAX_BACKUP_BYTES)throw new IllegalStateException("备份超过16MB");out.add(n);}}return out;}
 synchronized int importNotes(List<Note> incoming){SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{int added=0;for(Note n:incoming){
  Note old=get(d,n.id);if(old!=null&&old.sameContent(n))continue;if(count(d,"notes")>=Note.MAX_NOTES)throw new IllegalStateException("导入超过笔记数量上限");
  Note copy=old==null?n.copyAs(n.id,n.title):n.copyAs(Note.uuid(),Note.suffix(Note.safeTitle(n.title),"（导入副本）"));put(d,copy);added++;
 }d.setTransactionSuccessful();return added;}finally{d.endTransaction();}}
 void addRevision(SQLiteDatabase d,Revision r)throws Exception{
  String json=NoteCodec.revision(r);if(json.getBytes(StandardCharsets.UTF_8).length>NoteCodec.MAX_FILE_BYTES)throw new IllegalArgumentException("笔记版本超限");
  try(Cursor c=d.query("revisions",new String[]{"j"},"rid=?",new String[]{r.id},null,null,null)){if(c.moveToFirst()){if(!NoteCodec.parseRevision(c.getString(0)).same(r))throw new IllegalArgumentException("同步版本内容不匹配，已停止");return;}}
  if(count(d,"revisions")>=Note.MAX_REVS)throw new IllegalStateException("同步版本超过6000条，未删除任何数据");
  ContentValues v=new ContentValues();v.put("rid",r.id);v.put("nid",r.note.id);v.put("j",json);d.insertOrThrow("revisions",null,v);
 }
 synchronized void snapshotDirty()throws Exception{
  SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{
   List<Note> dirty=new ArrayList<>();long bytes=0;try(Cursor c=d.query("notes",F,"dirty=1",null,null,null,null)){while(c.moveToNext()){Note n=read(c);bytes+=n.body.getBytes(StandardCharsets.UTF_8).length+1024;if(bytes>NoteCodec.MAX_SYNC_BYTES)throw new IllegalStateException("同步内容超限");dirty.add(n);}}
   for(Note n:dirty){Revision r=Revision.snapshot(n);addRevision(d,r);put(d,r.note);}d.setTransactionSuccessful();
  }finally{d.endTransaction();}
 }
 List<Revision> revisions(SQLiteDatabase d)throws Exception{
  ArrayList<Revision> out=new ArrayList<>();long bytes=0;try(Cursor c=d.query("revisions",new String[]{"j"},null,null,null,null,"rid")){while(c.moveToNext()){String j=c.getString(0);bytes+=j.getBytes(StandardCharsets.UTF_8).length;if(bytes>NoteCodec.MAX_SYNC_BYTES||out.size()>=Note.MAX_REVS)throw new IllegalStateException("同步历史超过安全上限，未删除数据");out.add(NoteCodec.parseRevision(j));}}return out;
 }
 static final class Result {final List<Revision> revisions;final int conflicts;Result(List<Revision> r,int c){revisions=r;conflicts=c;}}
 synchronized Result merge(List<Revision> remote)throws Exception{
  SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{
   for(Revision r:remote)addRevision(d,r);
   List<Revision> all=revisions(d);MergePlan plan=MergePlan.make(all);
   for(Revision r:plan.created)addRevision(d,r);
   for(Revision r:plan.heads.values()){Note current=get(d,r.note.id);if(current==null||!current.dirty)put(d,r.note);}
   List<Revision> merged=revisions(d);d.setTransactionSuccessful();return new Result(merged,plan.conflicts);
  }finally{d.endTransaction();}
 }
}
