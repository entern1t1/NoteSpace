package com.xz1.notespace;
import org.json.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
final class NoteCodec {
 static final int MAX_FILE_BYTES=768*1024,MAX_BACKUP_BYTES=16*1024*1024,MAX_SYNC_BYTES=32*1024*1024;
 static String str(JSONObject j,String k)throws JSONException{Object v=j.get(k);if(!(v instanceof String))throw new JSONException("无效文本");return (String)v;}
 static boolean bool(JSONObject j,String k)throws JSONException{Object v=j.get(k);if(!(v instanceof Boolean))throw new JSONException("无效状态");return (Boolean)v;}
 static long num(JSONObject j,String k)throws JSONException{Object v=j.get(k);if(!(v instanceof Number))throw new JSONException("无效数字");long n=((Number)v).longValue();if(((Number)v).doubleValue()!=n)throw new JSONException("无效数字");return n;}
 static JSONObject note(Note n)throws JSONException{return new JSONObject().put("id",n.id).put("title",n.title).put("body",n.body).put("notebook",n.book).put("tags",n.tags).put("created",n.created).put("modified",n.modified).put("pinned",n.pinned).put("trash",n.trash).put("deleted",n.deleted);}
 static Note parseNote(JSONObject j)throws JSONException{return new Note(str(j,"id"),str(j,"title"),str(j,"body"),str(j,"notebook"),str(j,"tags"),num(j,"created"),num(j,"modified"),bool(j,"pinned"),bool(j,"trash"),bool(j,"deleted"),"",false);}
 static String revision(Revision r)throws JSONException{
  JSONArray a=new JSONArray();for(String p:r.parents)a.put(p);
  return new JSONObject().put("format","notespace-revision-1").put("revision",r.id).put("parents",a).put("note",note(r.note)).toString();
 }
 static Revision parseRevision(String s)throws JSONException{
  if(s.getBytes(StandardCharsets.UTF_8).length>MAX_FILE_BYTES)throw new JSONException("同步文件超限");
  JSONObject j=new JSONObject(s);if(!str(j,"format").equals("notespace-revision-1"))throw new JSONException("同步文件格式错误");JSONArray a=j.getJSONArray("parents");if(a.length()>Revision.MAX_PARENTS)throw new JSONException("父版本超限");
  ArrayList<String> p=new ArrayList<>();for(int i=0;i<a.length();i++){Object v=a.get(i);if(!(v instanceof String))throw new JSONException("父版本格式错误");p.add((String)v);}
  return new Revision(str(j,"revision"),p,parseNote(j.getJSONObject("note")));
 }
 static String backup(List<Note> notes)throws JSONException{
  JSONArray a=new JSONArray();for(Note n:notes)if(!n.deleted)a.put(note(n));
  String s=new JSONObject().put("format","notespace-backup-1").put("notes",a).toString();if(s.getBytes(StandardCharsets.UTF_8).length>MAX_BACKUP_BYTES)throw new JSONException("备份超过16MB");return s;
 }
 static List<Note> parseBackup(String s)throws JSONException{
  JSONObject j=new JSONObject(s);if(!str(j,"format").equals("notespace-backup-1"))throw new JSONException("不是笺间备份文件");
  JSONArray a=j.getJSONArray("notes");if(a.length()>Note.MAX_NOTES)throw new JSONException("笔记数量超限");List<Note> out=new ArrayList<>();Set<String> ids=new HashSet<>();
  for(int i=0;i<a.length();i++){Note n=parseNote(a.getJSONObject(i));if(n.deleted||!ids.add(n.id))throw new JSONException("备份含重复或删除记录");out.add(n);}
  return out;
 }
}
